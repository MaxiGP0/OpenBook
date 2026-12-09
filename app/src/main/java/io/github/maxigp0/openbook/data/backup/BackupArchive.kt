package io.github.maxigp0.openbook.data.backup

import java.io.BufferedOutputStream
import java.io.File
import java.io.FileOutputStream
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream

/**
 * Writes/reads the .openbook ZIP. The final file only appears after a complete
 * temp archive is flushed and fsynced; readers never see a partial backup.
 */
object BackupArchive {
    const val MANIFEST_ENTRY = "manifest.json"
    const val DATABASE_ENTRY = "library.db"

    fun write(
        output: File,
        manifest: BackupManifest,
        databaseFile: File,
        assetFiles: List<File>,
        onPhase: (() -> Unit)? = null
    ) {
        output.parentFile?.mkdirs()
        val temp = File(output.parentFile, "${output.name}.tmp")
        if (temp.exists()) temp.delete()
        try {
            val fileOutput = FileOutputStream(temp)
            val zip = ZipOutputStream(BufferedOutputStream(fileOutput))
            try {
                zip.putNextEntry(ZipEntry(MANIFEST_ENTRY))
                zip.write(manifest.encode().toByteArray(Charsets.UTF_8))
                zip.closeEntry()

                zip.putNextEntry(ZipEntry(DATABASE_ENTRY))
                databaseFile.inputStream().use { it.copyTo(zip) }
                zip.closeEntry()

                onPhase?.invoke()

                for (asset in assetFiles) {
                    val hash = asset.name
                    require(hash.length >= 3) { "invalid asset name $hash" }
                    val entryName = "assets/${hash.substring(0, 2)}/$hash"
                    zip.putNextEntry(ZipEntry(entryName))
                    asset.inputStream().use { it.copyTo(zip) }
                    zip.closeEntry()
                }
                zip.finish()
                zip.flush()
                fileOutput.fd.sync()
            } finally {
                zip.close()
            }
            moveAtomically(temp, output)
        } catch (t: Throwable) {
            temp.delete()
            throw t
        }
    }

    fun readManifest(zip: File): BackupManifest = ZipFile(zip).use { archive ->
        val entry = archive.getEntry(MANIFEST_ENTRY)
            ?: error("manifest.json missing")
        archive.getInputStream(entry).use { input ->
            BackupManifest.decode(input.readBytes().toString(Charsets.UTF_8))
        }
    }

    fun entries(zip: File): List<ZipEntry> = ZipFile(zip).use { archive ->
        archive.entries().asSequence().toList()
    }

    fun extractTo(zip: File, staging: File) {
        staging.mkdirs()
        val canonicalStaging = staging.canonicalFile
        ZipFile(zip).use { archive ->
            for (entry in archive.entries()) {
                if (entry.isDirectory) continue
                val name = entry.name
                require(isAllowedEntry(name)) { "entry not allowed: $name" }
                val target = File(canonicalStaging, name)
                val canonicalTarget = target.canonicalFile
                require(canonicalTarget.path.startsWith(canonicalStaging.path + File.separator)) {
                    "entry escapes staging: $name"
                }
                canonicalTarget.parentFile?.mkdirs()
                archive.getInputStream(entry).use { input ->
                    canonicalTarget.outputStream().use { output -> input.copyTo(output) }
                }
            }
        }
    }

    fun isAllowedEntry(name: String): Boolean {
        if (name == MANIFEST_ENTRY || name == DATABASE_ENTRY) return true
        if (!name.startsWith("assets/")) return false
        if (name.contains("..") || name.startsWith('/') || name.contains('\\')) return false
        val parts = name.split('/')
        return parts.size == 3 && parts[1].length == 2 && parts[2].isNotBlank()
    }

    private fun moveAtomically(source: File, target: File) {
        try {
            Files.move(
                source.toPath(),
                target.toPath(),
                StandardCopyOption.ATOMIC_MOVE,
                StandardCopyOption.REPLACE_EXISTING
            )
        } catch (_: Exception) {
            Files.move(source.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING)
        }
    }
}
