package io.github.maxigp0.openbook.app.service

import android.content.Context
import android.net.Uri
import io.github.maxigp0.openbook.data.backup.BackupManager
import io.github.maxigp0.openbook.data.backup.RestoreVerification
import io.github.maxigp0.openbook.data.backup.RestoreVerifier
import io.github.maxigp0.openbook.data.db.Schema
import io.github.maxigp0.openbook.domain.port.BackupResult
import io.github.maxigp0.openbook.domain.port.RestoreResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

data class RestorePreparation(
    val file: File,
    val verification: RestoreVerification
)

/**
 * Backup/restore facade. Restore always copies the selected document to a
 * private temporary file and runs the verifier before any write.
 */
class BackupService(
    private val context: Context,
    private val backupManager: BackupManager
) {
    suspend fun backup(): Result<BackupResult> = backupManager.backup()

    suspend fun prepareRestore(uri: Uri): Result<RestorePreparation> =
        withContext(Dispatchers.IO) {
            runCatching {
                val temp = File(context.cacheDir, "restore-${UUID.randomUUID()}.openbook")
                try {
                    context.contentResolver.openInputStream(uri)?.use { input ->
                        temp.outputStream().use { output -> input.copyTo(output) }
                    } ?: error("No se pudo abrir el backup")
                    val verification = RestoreVerifier.verify(temp, Schema.VERSION)
                    require(verification.ok) {
                        verification.issues.joinToString("; ") { it.message }
                            .ifBlank { "Backup inválido" }
                    }
                    RestorePreparation(temp, verification)
                } catch (t: Throwable) {
                    temp.delete()
                    throw t
                }
            }
        }

    suspend fun restore(preparation: RestorePreparation): Result<RestoreResult> =
        withContext(Dispatchers.IO) {
            try {
                backupManager.restore(preparation.file.path)
            } finally {
                preparation.file.delete()
            }
        }

    fun discard(preparation: RestorePreparation) {
        preparation.file.delete()
    }
}
