package io.github.maxigp0.openbook.data

import android.content.Context
import android.os.Process
import android.util.Log
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.maxigp0.openbook.data.asset.AssetStore
import io.github.maxigp0.openbook.data.backup.BackupManager
import io.github.maxigp0.openbook.data.backup.BackupPhase
import io.github.maxigp0.openbook.data.backup.BackupPhaseHook
import io.github.maxigp0.openbook.data.db.AssetDao
import io.github.maxigp0.openbook.data.db.AssetRecord
import io.github.maxigp0.openbook.data.db.OpenBookDatabase
import io.github.maxigp0.openbook.data.db.NotebookDao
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
import org.junit.Assert.fail
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.ByteArrayInputStream
import java.io.File

@RunWith(AndroidJUnit4::class)
class BackupKillHarnessTest {
    private val context: Context = ApplicationProvider.getApplicationContext()

    @Test
    fun diesAtRequestedBackupOrRestorePhase() {
        val scenario = InstrumentationRegistry.getArguments().getString(SCENARIO_ARG)
        assumeTrue(scenario != null)
        val phase = when (scenario) {
            SCENARIO_BACKUP -> BackupPhase.BACKUP_TEMP
            SCENARIO_RESTORE_STAGING -> BackupPhase.RESTORE_STAGING_VERIFIED
            SCENARIO_RESTORE_NEW -> BackupPhase.RESTORE_NEW_MOVED
            else -> error("unknown scenario $scenario")
        }

        cleanup()
        val helper = OpenBookDatabase(context, KILL_DB)
        val assetDir = File(context.cacheDir, ASSET_DIR)
        val backupDir = File(context.cacheDir, BACKUP_DIR)
        val store = AssetStore(assetDir)
        val runner = TransactionRunner(helper)

        runBlocking {
            val notebook = seed(runner, helper, store)
            if (scenario != SCENARIO_BACKUP) {
                val backup = manager(helper, store, backupDir).backup().getOrThrow()
                NotebookDao(helper.writableDatabase).upsert(
                    notebook.copy(title = CHANGED_TITLE)
                )
                manager(helper, store, backupDir, KillingHook(phase))
                    .restore(backup.path)
                    .getOrThrow()
            } else {
                manager(helper, store, backupDir, KillingHook(phase))
                    .backup()
                    .getOrThrow()
            }
            fail("operation completed without process kill at $phase")
        }
    }

    private class KillingHook(private val target: BackupPhase) : BackupPhaseHook {
        override fun onPhase(phase: BackupPhase) {
            if (phase != target) return
            Log.i(TAG, "KILLING_AT:${phase.name}")
            Thread.sleep(500)
            Process.killProcess(Process.myPid())
        }
    }

    private suspend fun seed(
        runner: TransactionRunner,
        helper: OpenBookDatabase,
        store: AssetStore
    ): Notebook {
        val folder = Folder(FolderId("f1"), "Folder", 0, 0, FIXED_NOW, FIXED_NOW)
        val notebook = Notebook(
            NotebookId("nb1"), folder.id, ORIGINAL_TITLE, 0, null, 0,
            PaperTemplate.RULED, PageSize.A4, FIXED_NOW, FIXED_NOW
        )
        val page = Page(
            PageId("p1"), notebook.id, 0, PaperTemplate.RULED,
            0xFFFFFBF0.toInt(), null, FIXED_NOW, FIXED_NOW
        )
        val layer = Layer(LayerId("l1"), page.id, 0, "Layer", true, 1f, FIXED_NOW, FIXED_NOW)
        val stroke = StrokeElement(
            io.github.maxigp0.openbook.domain.model.ElementId("e1"),
            page.id, layer.id, 0, StrokeStyle(0xFF000000.toInt(), 2f),
            Transform.IDENTITY, listOf(Point(1f, 1f), Point(2f, 2f)), FIXED_NOW, FIXED_NOW
        )
        runner.transaction {
            insertFolder(folder)
            insertNotebook(notebook)
            insertPage(page)
            insertLayer(layer)
            insertElement(stroke)
        }
        val bytes = "backup-kill-asset".toByteArray()
        val hash = store.import(ByteArrayInputStream(bytes), "text/plain")
        val dao = AssetDao(helper.writableDatabase)
        dao.insert(AssetRecord(hash, "text/plain", bytes.size.toLong(), FIXED_NOW))
        dao.addRef(hash, "page_background", page.id.value)
        return notebook
    }

    private fun manager(
        helper: OpenBookDatabase,
        store: AssetStore,
        outputDir: File,
        hook: BackupPhaseHook = BackupPhaseHook.NONE
    ): BackupManager = BackupManager(
        database = helper,
        assetStore = store,
        outputDir = outputDir,
        appBuild = "backup-kill-test",
        barrier = WriteBarrier(),
        clock = object : ClockPort { override fun now() = FIXED_NOW },
        phaseHook = hook
    )

    private fun cleanup() {
        context.deleteDatabase(KILL_DB)
        File(context.cacheDir, ASSET_DIR).deleteRecursively()
        File(context.cacheDir, BACKUP_DIR).deleteRecursively()
    }

    companion object {
        const val TAG = "BackupKill"
        const val SCENARIO_ARG = "backupKillScenario"
        const val SCENARIO_BACKUP = "backup"
        const val SCENARIO_RESTORE_STAGING = "restore-staging"
        const val SCENARIO_RESTORE_NEW = "restore-new"
        const val KILL_DB = "openbook-backup-kill.db"
        const val ASSET_DIR = "backup-kill-assets"
        const val BACKUP_DIR = "backup-kill-archives"
        const val ORIGINAL_TITLE = "original"
        const val CHANGED_TITLE = "changed"
        const val FIXED_NOW = 1_700_000_000_000L
    }
}
