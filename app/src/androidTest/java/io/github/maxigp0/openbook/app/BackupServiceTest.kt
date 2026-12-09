package io.github.maxigp0.openbook.app

import android.content.Context
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.maxigp0.openbook.AppContainer
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class BackupServiceTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val databaseName = "openbook-backup-service-${UUID.randomUUID()}.db"
    private val assets = File(context.cacheDir, "backup-service-assets-${UUID.randomUUID()}")
    private val backups = File(context.cacheDir, "backup-service-backups-${UUID.randomUUID()}")
    private val container = AppContainer(context, databaseName, assets, backups)

    @After
    fun tearDown() {
        container.close()
        context.deleteDatabase(databaseName)
        assets.deleteRecursively()
        backups.deleteRecursively()
    }

    @Test
    fun backupPrepareRestoreRoundTrip() = runBlocking {
        val notebook = container.notebookService.createNotebook(
            folderId = null,
            title = "Antes",
            color = 0xFF2456A6.toInt()
        ).getOrThrow()
        val backup = container.backupService.backup().getOrThrow()
        assertTrue(File(backup.path).isFile)

        container.notebookService.renameNotebook(notebook.id, "Después")
        assertEquals("Después", container.notebookPort.notebook(notebook.id)?.title)

        val preparation = container.backupService.prepareRestore(Uri.fromFile(File(backup.path))).getOrThrow()
        assertTrue(preparation.verification.ok)
        val restored = container.backupService.restore(preparation).getOrThrow()
        assertTrue(restored.success)
        assertEquals("Antes", container.notebookPort.notebook(notebook.id)?.title)
    }
}
