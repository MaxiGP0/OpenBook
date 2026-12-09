package io.github.maxigp0.openbook.data.backup

import io.github.maxigp0.openbook.data.asset.AssetStore
import io.github.maxigp0.openbook.data.db.AssetDao
import io.github.maxigp0.openbook.data.db.NotebookDao
import io.github.maxigp0.openbook.data.db.OpenBookDatabase
import io.github.maxigp0.openbook.data.db.PageDao
import io.github.maxigp0.openbook.data.db.Schema
import io.github.maxigp0.openbook.data.db.SystemClockPort
import io.github.maxigp0.openbook.data.db.TransactionRunner
import io.github.maxigp0.openbook.data.db.WriteBarrier
import io.github.maxigp0.openbook.domain.model.AssetHash
import io.github.maxigp0.openbook.domain.port.BackupPort
import io.github.maxigp0.openbook.domain.port.BackupResult
import io.github.maxigp0.openbook.domain.port.ClockPort
import io.github.maxigp0.openbook.domain.port.RestoreResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

/**
 * Backup uses a write barrier, a FULL WAL checkpoint, verified asset refs and
 * an atomic ZIP. Restore verifies the ZIP in staging, copies a pre-restore
 * snapshot and rolls back on failure.
 */
class BackupManager(
    private val database: OpenBookDatabase,
    private val assetStore: AssetStore,
    private val outputDir: File,
    private val appBuild: String,
    private val barrier: WriteBarrier = WriteBarrier(),
    private val clock: ClockPort = SystemClockPort,
    private val phaseHook: BackupPhaseHook = BackupPhaseHook.NONE
) : BackupPort {

    override suspend fun backup(): Result<BackupResult> = withContext(Dispatchers.IO) {
        runCatching {
            barrier.exclusive {
                database.checkpointFull()
                require(database.quickCheck()) { "quick_check failed" }
                val db = database.writableDatabase
                val runner = TransactionRunner(database, clock)
                val pageDao = PageDao(db)
                val notebookDao = NotebookDao(db)
                val assetDao = AssetDao(db)

                val notebooks = notebookDao.allLive()
                val notebookEntries = notebooks.map {
                    BackupNotebook(
                        id = it.id.value,
                        title = it.title,
                        folderId = it.folderId?.value,
                        pageCount = pageDao.count(it.id)
                    )
                }
                val pages = pageDao.count()
                val layers = runner.countLayers()
                val elements = runner.countElements()
                val assets = assetDao.all().map { record ->
                    val file = assetStore.resolve(record.hash)
                    require(file.isFile) { "missing asset ${record.hash.value}" }
                    val sha = Checksums.sha256(file)
                    require(sha == record.hash.value) {
                        "asset checksum mismatch ${record.hash.value}"
                    }
                    BackupAsset(record.hash.value, record.mime, file.length(), sha)
                }

                val now = clock.now()
                val manifest = BackupManifest(
                    schemaVersion = Schema.VERSION,
                    appBuild = appBuild,
                    createdAt = now,
                    notebooks = notebookEntries,
                    assets = assets,
                    counts = BackupCounts(
                        notebooks = notebooks.size,
                        pages = pages,
                        layers = layers,
                        elements = elements,
                        assets = assets.size
                    )
                )
                outputDir.mkdirs()
                val output = File(outputDir, "openbook-$now.openbook")
                BackupArchive.write(
                    output = output,
                    manifest = manifest,
                    databaseFile = database.databaseFile(),
                    assetFiles = assets.map { assetStore.resolve(AssetHash(it.hash)) },
                    onPhase = { phaseHook.onPhase(BackupPhase.BACKUP_TEMP) }
                )
                BackupResult(output.absolutePath, output.length())
            }
        }
    }

    override suspend fun restore(sourcePath: String): Result<RestoreResult> =
        withContext(Dispatchers.IO) {
            val source = File(sourcePath)
            val verification = RestoreVerifier.verify(source, Schema.VERSION)
            if (!verification.ok) {
                return@withContext Result.success(
                    RestoreResult(
                        success = false,
                        message = verification.issues.joinToString("; ") {
                            "${it.code}: ${it.message}"
                        }
                    )
                )
            }
            runCatching {
                barrier.exclusive { restoreExclusive(source) }
            }.getOrElse {
                RestoreResult(false, it.message ?: "restore failed")
            }.let { Result.success(it) }
        }

    fun recoverIfNeeded(): Boolean {
        val dbFile = database.databaseFile()
        val appDir = dbFile.parentFile ?: return false
        val pre = File(appDir, "restore-pre")
        val marker = File(appDir, "restore.marker")
        if (!marker.isFile) return false
        return runCatching {
            database.close()
            deleteDatabaseFiles(dbFile)
            copyFile(File(pre, "library.db"), dbFile)
            assetStore.root.deleteRecursively()
            assetStore.root.mkdirs()
            copyDirectory(File(pre, "assets"), assetStore.root)
            marker.delete()
            pre.deleteRecursively()
            true
        }.getOrElse {
            false
        }
    }

    private fun restoreExclusive(source: File): RestoreResult {
        val dbFile = database.databaseFile()
        val appDir = dbFile.parentFile ?: error("database directory missing")
        val staging = File(appDir, "restore-staging")
        val pre = File(appDir, "restore-pre")
        val marker = File(appDir, "restore.marker")
        staging.deleteRecursively()
        pre.deleteRecursively()
        marker.delete()
        staging.mkdirs()
        pre.mkdirs()

        return try {
            BackupArchive.extractTo(source, staging)
            database.checkpointFull()
            copyFile(dbFile, File(pre, "library.db"))
            copyDirectory(assetStore.root, File(pre, "assets"))
            writeMarker(marker, "staging_verified")
            phaseHook.onPhase(BackupPhase.RESTORE_STAGING_VERIFIED)

            database.close()
            deleteDatabaseFiles(dbFile)
            copyFile(File(staging, "library.db"), dbFile)
            assetStore.root.deleteRecursively()
            assetStore.root.mkdirs()
            copyDirectory(File(staging, "assets"), assetStore.root)
            writeMarker(marker, "new_moved")
            phaseHook.onPhase(BackupPhase.RESTORE_NEW_MOVED)

            database.writableDatabase
            require(database.quickCheck()) { "restored database failed quick_check" }
            marker.delete()
            staging.deleteRecursively()
            pre.deleteRecursively()
            RestoreResult(true, "restore ok")
        } catch (t: Throwable) {
            database.close()
            runCatching {
                deleteDatabaseFiles(dbFile)
                copyFile(File(pre, "library.db"), dbFile)
                assetStore.root.deleteRecursively()
                assetStore.root.mkdirs()
                copyDirectory(File(pre, "assets"), assetStore.root)
            }
            marker.delete()
            RestoreResult(false, "restore failed: ${t.message}")
        }
    }

    private fun writeMarker(marker: File, phase: String) {
        FileOutputStream(marker).use { output ->
            output.write("$phase\n${clock.now()}\n".toByteArray(Charsets.UTF_8))
            output.fd.sync()
        }
    }

    private fun deleteDatabaseFiles(dbFile: File) {
        dbFile.delete()
        File(dbFile.path + "-wal").delete()
        File(dbFile.path + "-shm").delete()
    }

    private fun copyFile(source: File, target: File) {
        if (!source.isFile) return
        target.parentFile?.mkdirs()
        source.copyTo(target, overwrite = true)
    }

    private fun copyDirectory(source: File, target: File) {
        if (!source.exists()) return
        if (source.isDirectory) {
            target.mkdirs()
            source.listFiles()?.forEach { child ->
                copyDirectory(child, File(target, child.name))
            }
        } else {
            copyFile(source, target)
        }
    }
}
