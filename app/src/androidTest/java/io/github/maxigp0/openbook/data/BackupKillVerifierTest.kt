package io.github.maxigp0.openbook.data

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.maxigp0.openbook.data.asset.AssetStore
import io.github.maxigp0.openbook.data.backup.BackupManager
import io.github.maxigp0.openbook.data.backup.Checksums
import io.github.maxigp0.openbook.data.db.NotebookDao
import io.github.maxigp0.openbook.data.db.OpenBookDatabase
import io.github.maxigp0.openbook.data.db.WriteBarrier
import io.github.maxigp0.openbook.domain.model.NotebookId
import io.github.maxigp0.openbook.domain.port.ClockPort
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class BackupKillVerifierTest {
    private val context: Context = ApplicationProvider.getApplicationContext()

    @Test
    fun verifiesStateAfterKill() {
        val scenario = InstrumentationRegistry.getArguments()
            .getString(BackupKillHarnessTest.SCENARIO_ARG)
        assumeTrue(scenario != null)

        val helper = OpenBookDatabase(context, BackupKillHarnessTest.KILL_DB)
        val assetDir = File(context.cacheDir, BackupKillHarnessTest.ASSET_DIR)
        val backupDir = File(context.cacheDir, BackupKillHarnessTest.BACKUP_DIR)
        try {
            runBlocking {
                assertTrue(helper.quickCheck())
                val manager = BackupManager(
                    database = helper,
                    assetStore = AssetStore(assetDir),
                    outputDir = backupDir,
                    appBuild = "backup-kill-test",
                    barrier = WriteBarrier(),
                    clock = object : ClockPort { override fun now() = BackupKillHarnessTest.FIXED_NOW }
                )
                val title = NotebookDao(helper.writableDatabase)
                    .byId(NotebookId("nb1"))?.title

                if (scenario == BackupKillHarnessTest.SCENARIO_BACKUP) {
                    assertEquals(BackupKillHarnessTest.ORIGINAL_TITLE, title)
                    val finals = backupDir.listFiles { file -> file.extension == "openbook" } ?: emptyArray()
                    assertTrue("partial final archive exists", finals.isEmpty())
                    val retry = manager.backup().getOrThrow()
                    assertTrue(File(retry.path).isFile)
                } else {
                    val marker = File(helper.databaseFile().parentFile, "restore.marker")
                    assertTrue("restore.marker missing", marker.isFile)
                    assertTrue(manager.recoverIfNeeded())
                    assertFalse(marker.exists())
                    assertEquals(BackupKillHarnessTest.CHANGED_TITLE, NotebookDao(helper.writableDatabase).byId(NotebookId("nb1"))?.title)
                }

                val store = AssetStore(assetDir)
                val assets = store.allAssets()
                assertTrue(assets.isNotEmpty())
                assets.forEach { asset ->
                    assertEquals(asset.name, Checksums.sha256(asset))
                }
                assertTrue(helper.quickCheck())
            }
        } finally {
            helper.close()
            context.deleteDatabase(BackupKillHarnessTest.KILL_DB)
            File(context.cacheDir, BackupKillHarnessTest.ASSET_DIR).deleteRecursively()
            File(context.cacheDir, BackupKillHarnessTest.BACKUP_DIR).deleteRecursively()
        }
    }
}
