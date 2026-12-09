package io.github.maxigp0.openbook.data

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.maxigp0.openbook.TestAssetStore
import io.github.maxigp0.openbook.TestDatabase
import io.github.maxigp0.openbook.data.backup.BackupArchive
import io.github.maxigp0.openbook.data.backup.BackupAsset
import io.github.maxigp0.openbook.data.backup.BackupCounts
import io.github.maxigp0.openbook.data.backup.BackupManager
import io.github.maxigp0.openbook.data.backup.BackupManifest
import io.github.maxigp0.openbook.data.backup.Checksums
import io.github.maxigp0.openbook.data.backup.RestoreVerifier
import io.github.maxigp0.openbook.data.db.AssetDao
import io.github.maxigp0.openbook.data.db.AssetRecord
import io.github.maxigp0.openbook.data.db.NotebookDao
import io.github.maxigp0.openbook.data.db.PageDao
import io.github.maxigp0.openbook.data.db.Schema
import io.github.maxigp0.openbook.data.db.TransactionRunner
import io.github.maxigp0.openbook.data.db.WriteBarrier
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
import io.github.maxigp0.openbook.domain.port.ClockPort
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.ByteArrayInputStream
import java.io.File
import java.util.UUID
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

@RunWith(AndroidJUnit4::class)
class BackupRestoreTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val clock = object : ClockPort {
        override fun now(): Long = 1_700_000_000_000L
    }

    private lateinit var testDb: TestDatabase
    private lateinit var assetStore: TestAssetStore
    private lateinit var backupDir: File
    private lateinit var runner: TransactionRunner

    @Before
    fun setUp() {
        testDb = TestDatabase(context)
        assetStore = TestAssetStore(context)
        backupDir = File(context.cacheDir, "backups-${UUID.randomUUID()}")
        runner = TransactionRunner(testDb.helper, clock)
    }

    @After
    fun tearDown() {
        testDb.cleanup()
        assetStore.cleanup()
        backupDir.deleteRecursively()
    }

    @Test
    fun backupAndRestoreRoundTrip() {
        runBlocking {
            val seeded = seed()
            val manager = manager()
            val backup = manager.backup().getOrThrow()
            val verification = RestoreVerifier.verify(File(backup.path), Schema.VERSION)
            assertTrue(verification.issues.toString(), verification.ok)
            assertEquals(1, verification.manifest?.counts?.pages)

            NotebookDao(testDb.helper.writableDatabase).upsert(
                seeded.notebook.copy(title = "changed")
            )
            assertTrue(assetStore.store.resolve(seeded.assetHash).delete())

            val restored = manager.restore(backup.path).getOrThrow()
            assertTrue(restored.message, restored.success)
            assertEquals(
                seeded.notebook.title,
                NotebookDao(testDb.helper.writableDatabase).byId(seeded.notebook.id)?.title
            )
            assertTrue(assetStore.store.verify(seeded.assetHash))
            assertEquals(1, PageDao(testDb.helper.writableDatabase).all(seeded.notebook.id).size)
        }
    }

    @Test
    fun restoreRejectsChecksumMismatch() {
        runBlocking {
            val bytes = "bad-checksum".toByteArray()
            val hash = Checksums.sha256(bytes)
            val dbFile = File(backupDir, "library.db").apply {
                parentFile?.mkdirs()
                writeBytes("db".toByteArray())
            }
            val assetFile = File(backupDir, hash).apply { writeBytes(bytes) }
            val manifest = BackupManifest(
                schemaVersion = Schema.VERSION,
                appBuild = "test",
                createdAt = 1,
                assets = listOf(
                    BackupAsset(hash, "text/plain", bytes.size.toLong(), "0".repeat(64))
                ),
                counts = BackupCounts(assets = 1)
            )
            val archive = File(backupDir, "bad.openbook")
            BackupArchive.write(archive, manifest, dbFile, listOf(assetFile))

            val restored = manager().restore(archive.path).getOrThrow()
            assertFalse(restored.success)
            assertTrue(restored.message.contains("checksum"))
        }
    }

    @Test
    fun restoreRejectsZipSlip() {
        runBlocking {
            val zip = File(backupDir, "slip.openbook")
            zip.parentFile?.mkdirs()
            ZipOutputStream(zip.outputStream()).use { output ->
                output.putNextEntry(ZipEntry("../evil.txt"))
                output.write("x".toByteArray())
                output.closeEntry()
            }
            val restored = manager().restore(zip.path).getOrThrow()
            assertFalse(restored.success)
            assertTrue(restored.message.contains("entry_not_allowed"))
        }
    }

    @Test
    fun recoverIfNeededRollsBackInterruptedRestore() {
        runBlocking {
            val seeded = seed()
            val dbFile = testDb.helper.databaseFile()
            val appDir = dbFile.parentFile!!
            val pre = File(appDir, "restore-pre")
            pre.deleteRecursively()
            pre.mkdirs()
            testDb.helper.checkpointFull()
            dbFile.copyTo(File(pre, "library.db"), overwrite = true)
            assetStore.store.root.copyRecursively(File(pre, "assets"), overwrite = true)

            val marker = File(appDir, "restore.marker")
            marker.writeText("new_moved\n${clock.now()}\n", Charsets.UTF_8)
            NotebookDao(testDb.helper.writableDatabase).upsert(
                seeded.notebook.copy(title = "changed")
            )
            assetStore.store.resolve(seeded.assetHash).delete()

            assertTrue(manager().recoverIfNeeded())
            assertEquals(
                seeded.notebook.title,
                NotebookDao(testDb.helper.writableDatabase).byId(seeded.notebook.id)?.title
            )
            assertTrue(assetStore.store.verify(seeded.assetHash))
            assertFalse(marker.exists())
        }
    }

    private fun manager(): BackupManager = BackupManager(
        database = testDb.helper,
        assetStore = assetStore.store,
        outputDir = backupDir,
        appBuild = "test",
        barrier = WriteBarrier(),
        clock = clock
    )

    private suspend fun seed(): Seeded {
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
        runner.transaction {
            insertFolder(folder)
            insertNotebook(notebook)
            insertPage(page)
            insertLayer(layer)
            insertElement(stroke)
        }

        val bytes = "asset-bytes".toByteArray()
        val hash = assetStore.store.import(ByteArrayInputStream(bytes), "text/plain")
        val assetDao = AssetDao(testDb.helper.writableDatabase)
        assetDao.insert(AssetRecord(hash, "text/plain", bytes.size.toLong(), clock.now()))
        assetDao.addRef(hash, "page_background", page.id.value)
        return Seeded(notebook, page, hash)
    }

    private data class Seeded(
        val notebook: Notebook,
        val page: Page,
        val assetHash: io.github.maxigp0.openbook.domain.model.AssetHash
    )
}
