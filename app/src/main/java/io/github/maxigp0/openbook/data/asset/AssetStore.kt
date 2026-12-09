package io.github.maxigp0.openbook.data.asset

import io.github.maxigp0.openbook.data.backup.Checksums
import io.github.maxigp0.openbook.domain.model.AssetHash
import io.github.maxigp0.openbook.domain.port.AssetPort
import java.io.File
import java.io.InputStream
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.MessageDigest
import java.util.UUID

/**
 * Content-addressed files under files/assets/<prefix>/<hash>. Imports write a
 * temp file, fsync, hash while streaming and atomically rename; the DB asset_refs
 * table remains the authority for GC.
 */
class AssetStore(
    val root: File,
    private val referencedHashes: suspend () -> Set<AssetHash> = { emptySet() }
) : AssetPort {
    private val tempDir = File(root, "tmp")

    init {
        root.mkdirs()
        tempDir.mkdirs()
    }

    override suspend fun import(stream: InputStream, mime: String): AssetHash {
        tempDir.mkdirs()
        val temp = File(tempDir, "import-${UUID.randomUUID()}")
        val digest = MessageDigest.getInstance("SHA-256")
        var total = 0L
        try {
            temp.outputStream().use { output ->
                val buffer = ByteArray(64 * 1024)
                while (true) {
                    val read = stream.read(buffer)
                    if (read <= 0) break
                    digest.update(buffer, 0, read)
                    output.write(buffer, 0, read)
                    total += read
                    require(total <= MAX_ASSET_BYTES) { "asset exceeds ${MAX_ASSET_BYTES} bytes" }
                }
                output.flush()
                (output as? java.io.FileOutputStream)?.fd?.sync()
            }
            val hash = AssetHash(digest.digest().toHex())
            val target = resolve(hash)
            if (target.exists()) {
                temp.delete()
            } else {
                target.parentFile?.mkdirs()
                moveAtomically(temp, target)
            }
            return hash
        } catch (t: Throwable) {
            temp.delete()
            throw t
        }
    }

    override fun resolve(hash: AssetHash): File {
        require(hash.value.length >= 3) { "invalid asset hash" }
        return File(File(root, hash.value.substring(0, 2)), hash.value)
    }

    override suspend fun gc() {
        val referenced = referencedHashes()
        forEachAsset { file ->
            val hash = AssetHash(file.name)
            if (hash !in referenced) file.delete()
        }
        tempDir.listFiles()?.forEach { it.delete() }
    }

    override fun freeSpaceBytes(): Long = root.usableSpace

    fun exists(hash: AssetHash): Boolean = resolve(hash).isFile

    fun verify(hash: AssetHash): Boolean {
        val file = resolve(hash)
        return file.isFile && Checksums.sha256(file) == hash.value
    }

    fun allAssets(): List<File> {
        val files = ArrayList<File>()
        forEachAsset { files.add(it) }
        return files
    }

    private inline fun forEachAsset(block: (File) -> Unit) {
        val directories = root.listFiles { file -> file.isDirectory && file.name != "tmp" } ?: return
        for (directory in directories) {
            directory.listFiles { file -> file.isFile }?.forEach(block)
        }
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

    private fun ByteArray.toHex(): String {
        val out = StringBuilder(size * 2)
        for (byte in this) {
            val value = byte.toInt() and 0xFF
            out.append(HEX[value ushr 4]).append(HEX[value and 0x0F])
        }
        return out.toString()
    }

    private companion object {
        const val MAX_ASSET_BYTES = 500L * 1024 * 1024
        const val HEX = "0123456789abcdef"
    }
}
