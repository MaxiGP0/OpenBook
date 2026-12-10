package io.github.maxigp0.openbook.data

import android.database.sqlite.SQLiteConstraintException
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.maxigp0.openbook.TestDatabase
import io.github.maxigp0.openbook.data.db.CalibrationDao
import io.github.maxigp0.openbook.data.db.ElementCorruptionException
import io.github.maxigp0.openbook.data.db.ElementDao
import io.github.maxigp0.openbook.data.db.LayerDao
import io.github.maxigp0.openbook.data.db.MetaDao
import io.github.maxigp0.openbook.data.db.Migrations
import io.github.maxigp0.openbook.data.db.NotebookDao
import io.github.maxigp0.openbook.data.db.PageDao
import io.github.maxigp0.openbook.data.db.SettingsDao
import io.github.maxigp0.openbook.data.db.TransactionRunner
import io.github.maxigp0.openbook.data.settings.AppLanguage
import io.github.maxigp0.openbook.data.settings.CalibrationRepository
import io.github.maxigp0.openbook.data.settings.SettingsRepository
import io.github.maxigp0.openbook.data.settings.ThemeMode
import io.github.maxigp0.openbook.domain.model.CalibrationRecord
import io.github.maxigp0.openbook.domain.model.CalibrationSample
import io.github.maxigp0.openbook.domain.model.ClassProtector
import io.github.maxigp0.openbook.domain.model.ContactClass
import io.github.maxigp0.openbook.domain.model.DraftStroke
import io.github.maxigp0.openbook.domain.model.Folder
import io.github.maxigp0.openbook.domain.model.FolderId
import io.github.maxigp0.openbook.domain.model.Layer
import io.github.maxigp0.openbook.domain.model.LayerId
import io.github.maxigp0.openbook.domain.model.Notebook
import io.github.maxigp0.openbook.domain.model.NotebookId
import io.github.maxigp0.openbook.domain.model.Page
import io.github.maxigp0.openbook.domain.model.PageId
import io.github.maxigp0.openbook.domain.model.PageSize
import io.github.maxigp0.openbook.domain.model.PaperTemplate
import io.github.maxigp0.openbook.domain.model.Point
import io.github.maxigp0.openbook.domain.model.StrokeElement
import io.github.maxigp0.openbook.domain.model.StrokeStyle
import io.github.maxigp0.openbook.domain.model.Transform
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class DatabaseTest {
    private lateinit var testDb: TestDatabase
    private lateinit var runner: TransactionRunner

    @Before
    fun setUp() {
        testDb = TestDatabase(ApplicationProvider.getApplicationContext())
        runner = TransactionRunner(testDb.helper)
    }

    @After
    fun tearDown() {
        testDb.cleanup()
    }

    @Test
    fun opensWalAndCreatesV1Schema() = runBlocking {
        assertEquals("wal", testDb.helper.journalMode().lowercase())
        assertEquals(1, testDb.helper.userVersion())
        assertEquals("1", MetaDao(testDb.helper.writableDatabase).get("schema_version"))
        assertTrue(testDb.helper.quickCheck())
    }

    @Test
    fun insertsReadsReordersAndSoftDeletesPages() = runBlocking {
        val folder = folder("f1")
        val notebook = notebook("nb1", folder.id)
        val p1 = page("p1", notebook.id, 0)
        val p2 = page("p2", notebook.id, 1)
        val p3 = page("p3", notebook.id, 2)
        val layer = layer("l1", p1.id)
        val stroke = stroke("e1", p1.id, layer.id)

        runner.transaction {
            insertFolder(folder)
            insertNotebook(notebook)
            insertPage(p1)
            insertPage(p2)
            insertPage(p3)
            insertLayer(layer)
            insertElement(stroke)
        }

        val pageDao = PageDao(testDb.helper.writableDatabase)
        assertEquals(listOf("p1", "p2", "p3"), pageDao.all(notebook.id).map { it.id.value })
        assertEquals(1, ElementDao(testDb.helper.writableDatabase).byPage(p1.id).size)

        runner.setPageOrder(notebook.id, listOf(p2.id, p3.id, p1.id))
        assertEquals(listOf("p2", "p3", "p1"), pageDao.all(notebook.id).map { it.id.value })
        assertEquals(0, pageDao.byId(p2.id)?.position)

        runner.deletePage(p2.id)
        assertEquals(listOf("p3", "p1"), pageDao.all(notebook.id).map { it.id.value })
        assertNotNull(pageDao.byId(p2.id))
    }

    @Test
    fun foreignKeysRejectOrphanLayer() {
        val layer = layer("orphan", PageId("missing"))
        assertThrows(SQLiteConstraintException::class.java) {
            runBlocking {
                LayerDao(testDb.helper.writableDatabase).upsert(layer)
            }
        }
    }

    @Test
    fun crcDetectsCorruptedElement() {
        runBlocking {
            val folder = folder("f1")
            val notebook = notebook("nb1", folder.id)
            val page = page("p1", notebook.id, 0)
            val layer = layer("l1", page.id)
            val stroke = stroke("e1", page.id, layer.id)
            runner.transaction {
                insertFolder(folder)
                insertNotebook(notebook)
                insertPage(page)
                insertLayer(layer)
                insertElement(stroke)
            }

            val db = testDb.helper.writableDatabase
            db.execSQL(
                "UPDATE elements SET payload = X'00' WHERE id = ?",
                arrayOf(stroke.id.value)
            )
            assertThrows(ElementCorruptionException::class.java) {
                runBlocking { ElementDao(db).byId(stroke.id) }
            }
        }
    }

    @Test
    fun draftCheckpointRoundTrip() = runBlocking {
        val folder = folder("f1")
        val notebook = notebook("nb1", folder.id)
        val page = page("p1", notebook.id, 0)
        val layer = layer("l1", page.id)
        val draft = DraftStroke(
            id = "d1",
            pageId = page.id,
            layerId = layer.id,
            sequence = 1,
            position = 0,
            transform = Transform.IDENTITY,
            points = listOf(Point(1f, 2f), Point(3f, 4f)),
            style = StrokeStyle(0xFF000000.toInt(), 2f),
            createdAt = 1_000,
            updatedAt = 1_000
        )
        runner.transaction {
            insertFolder(folder)
            insertNotebook(notebook)
            insertPage(page)
            insertLayer(layer)
            insertDraft(draft)
        }

        val dao = io.github.maxigp0.openbook.data.db.DraftStrokeDao(testDb.helper.writableDatabase)
        assertEquals(1, dao.byPage(page.id).size)
        assertEquals(2, dao.byPage(page.id).first().points.size)
        runner.updateDraft(draft.copy(points = listOf(Point(5f, 6f)), updatedAt = 2_000))
        assertEquals(1, dao.byId("d1")?.points?.size)
        runner.deleteDraft("d1")
        assertNull(dao.byId("d1"))
    }

    @Test
    fun migratesV1ToV2() = runBlocking {
        val db = testDb.helper.writableDatabase
        NotebookDao(db).upsert(notebook("nb1", null))

        Migrations.migrateAndSetVersion(db, 1, 2)

        assertEquals(2, testDb.helper.userVersion())
        val columns = db.rawQuery("PRAGMA table_info(notebooks)", null).use { cursor ->
            buildList {
                while (cursor.moveToNext()) add(cursor.getString(cursor.getColumnIndexOrThrow("name")))
            }
        }
        assertTrue("archived_at" in columns)
        val archived = db.rawQuery(
            "SELECT archived_at FROM notebooks WHERE id = 'nb1'",
            null
        ).use { cursor ->
            assertTrue(cursor.moveToFirst())
            if (cursor.isNull(0)) null else cursor.getLong(0)
        }
        assertNull(archived)
    }

    @Test
    fun settingsAndCalibrationPersist() = runBlocking {
        val settings = SettingsRepository(
            SettingsDao(testDb.helper.writableDatabase),
            ApplicationProvider.getApplicationContext()
        )
        assertEquals(false, settings.load().handednessLeft)
        settings.setHandednessLeft(true)
        settings.setTheme(ThemeMode.DARK)
        settings.setLanguage(AppLanguage.SPANISH)
        settings.setLastPage(PageId("p1"))
        assertEquals(true, settings.load().handednessLeft)
        assertEquals(ThemeMode.DARK, settings.load().theme)
        assertEquals(AppLanguage.SPANISH, settings.load().language)
        assertEquals("p1", settings.load().lastPageId?.value)

        val calibration = CalibrationRepository(testDb.helper)
        val record = CalibrationRecord(
            id = 0,
            sessionId = "s1",
            createdAt = 1,
            deviceModel = "IT-801B",
            penDesc = "passive",
            sampleCount = 1,
            classStats = mapOf(
                ClassProtector(ContactClass.PEN_TIP, false) to
                    io.github.maxigp0.openbook.domain.model.ClassStats(1, 0.04f, 0.04f, 0.04f, 0.04f)
            ),
            acceptThreshold = 0.08f,
            rejectThreshold = 0.23f,
            gap = 0.15f,
            gloveMode = false,
            appBuild = "test"
        )
        val sample = CalibrationSample(
            id = 0,
            sessionId = "s1",
            contactClass = ContactClass.PEN_TIP,
            size = 0.04f,
            major = null,
            minor = null,
            protector = false,
            timestamp = 1
        )
        calibration.save(record, listOf(sample))
        assertEquals(1, calibration.active()?.sampleCount)
        assertEquals(1, calibration.samples("s1").size)
        calibration.clear()
        assertNull(calibration.active())
    }

    private fun folder(id: String) = Folder(
        id = FolderId(id),
        name = "Folder",
        color = 0xFF000000.toInt(),
        position = 0,
        createdAt = 1,
        updatedAt = 1
    )

    private fun notebook(id: String, folderId: FolderId?) = Notebook(
        id = NotebookId(id),
        folderId = folderId,
        title = "Notebook",
        color = 0xFF000000.toInt(),
        cover = null,
        position = 0,
        defaultTemplate = PaperTemplate.RULED,
        pageSize = PageSize.A4,
        createdAt = 1,
        updatedAt = 1
    )

    private fun page(id: String, notebookId: NotebookId, position: Int) = Page(
        id = PageId(id),
        notebookId = notebookId,
        position = position,
        template = PaperTemplate.RULED,
        paperColor = 0xFFFFFBF0.toInt(),
        background = null,
        createdAt = 1,
        updatedAt = 1
    )

    private fun layer(id: String, pageId: PageId) = Layer(
        id = LayerId(id),
        pageId = pageId,
        position = 0,
        name = "Layer",
        visible = true,
        opacity = 1f,
        createdAt = 1,
        updatedAt = 1
    )

    private fun stroke(id: String, pageId: PageId, layerId: LayerId) = StrokeElement(
        id = io.github.maxigp0.openbook.domain.model.ElementId(id),
        pageId = pageId,
        layerId = layerId,
        position = 0,
        style = StrokeStyle(0xFF000000.toInt(), 2f),
        transform = Transform.IDENTITY,
        points = listOf(Point(1f, 2f), Point(3f, 4f)),
        createdAt = 1,
        updatedAt = 1
    )
}
