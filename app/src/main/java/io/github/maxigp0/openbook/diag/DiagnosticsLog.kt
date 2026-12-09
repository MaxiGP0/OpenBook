package io.github.maxigp0.openbook.diag

import android.content.Context
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Append-only local diagnostics log. It rotates at ~1.5 MB and keeps five
 * generations; it never receives ink coordinates or PDF text.
 */
class DiagnosticsLog(context: Context) {
    private val directory = File(context.filesDir, "diagnostics").apply { mkdirs() }
    private val current = File(directory, "diagnostics.log")
    private val lock = Any()

    fun append(tag: String, message: String) {
        synchronized(lock) {
            rotateIfNeeded()
            val line = "${stamp()} [$tag] ${message.take(2_000)}\n"
            current.appendText(line, Charsets.UTF_8)
        }
    }

    fun snapshot(): String {
        synchronized(lock) {
            return current.takeIf { it.isFile }?.readText(Charsets.UTF_8).orEmpty()
        }
    }

    fun directory(): File = directory

    private fun rotateIfNeeded() {
        if (!current.isFile || current.length() < MAX_BYTES) return
        for (index in MAX_FILES - 1 downTo 1) {
            val from = File(directory, "diagnostics.$index.log")
            val to = File(directory, "diagnostics.${index + 1}.log")
            if (from.isFile) {
                to.delete()
                from.renameTo(to)
            }
        }
        val first = File(directory, "diagnostics.1.log")
        first.delete()
        current.renameTo(first)
    }

    private fun stamp(): String =
        SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.US).format(Date())

    private companion object {
        const val MAX_BYTES = 1_500_000L
        const val MAX_FILES = 5
    }
}
