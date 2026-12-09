package io.github.maxigp0.openbook.data

import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.maxigp0.openbook.TestDatabase
import io.github.maxigp0.openbook.data.db.DraftStrokeDao
import io.github.maxigp0.openbook.data.db.ElementDao
import io.github.maxigp0.openbook.data.db.MetaDao
import io.github.maxigp0.openbook.data.db.NotebookDao
import io.github.maxigp0.openbook.data.db.PageDao
import io.github.maxigp0.openbook.data.db.RecoveryService
import io.github.maxigp0.openbook.data.db.TransactionRunner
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
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class CrashRecoveryTest {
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
    fun uncleanExitPromotesDrafts() {
        runBlocking {
            seedDraft()
            MetaDao(testDb.helper.writableDatabase).put("clean_exit", "0")
            val service = RecoveryService(testDb.helper)

            val info = service.inspect()
            assertTrue(info.unclean)
            assertEquals(1, info.drafts.size)
            assertEquals(1, info.confirmedElements)

            assertEquals(1, service.promoteDrafts().getOrThrow())
            assertEquals(0, DraftStrokeDao(testDb.helper.writableDatabase).count())
            assertEquals(2, ElementDao(testDb.helper.writableDatabase).count())

            service.markCleanExit()
            assertFalse(service.inspect().unclean)
        }
    }

    @Test
    fun discardDraftsKeepsConfirmedElements() {
        runBlocking {
            seedDraft()
            val service = RecoveryService(testDb.helper)

            assertEquals(1, service.discardDrafts().getOrThrow())
            assertEquals(0, DraftStrokeDao(testDb.helper.writableDatabase).count())
            assertEquals(1, ElementDao(testDb.helper.writableDatabase).count())
        }
    }

    private suspend fun seedDraft() {
        val folder = Folder(FolderId("f1"), "Folder", 0, 0, 1, 1)
        val notebook = Notebook(
            NotebookId("nb1"), folder.id, "Notebook", 0, null, 0,
            PaperTemplate.RULED, PageSize.A4, 1, 1
        )
        val page = Page(
            PageId("p1"), notebook.id, 0, PaperTemplate.RULED,
            0xFFFFFBF0.toInt(), null, 1, 1
        )
        val layer = Layer(LayerId("l1"), page.id, 0, "Layer", true, 1f, 1, 1)
        val stroke = StrokeElement(
            io.github.maxigp0.openbook.domain.model.ElementId("e1"),
            page.id, layer.id, 0, StrokeStyle(0xFF000000.toInt(), 2f),
            Transform.IDENTITY, listOf(Point(1f, 1f), Point(2f, 2f)), 1, 1
        )
        val draft = DraftStroke(
            "d1", page.id, layer.id, 1, 1, Transform.IDENTITY,
            listOf(Point(3f, 3f), Point(4f, 4f)),
            StrokeStyle(0xFF000000.toInt(), 2f), 1, 1
        )
        runner.transaction {
            insertFolder(folder)
            insertNotebook(notebook)
            insertPage(page)
            insertLayer(layer)
            insertElement(stroke)
            insertDraft(draft)
        }
    }
}
