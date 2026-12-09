package io.github.maxigp0.openbook.export

import android.content.Context
import android.graphics.Bitmap
import io.github.maxigp0.openbook.render.PageRenderData
import java.io.File
import java.io.FileOutputStream

class PngExporter(
    context: Context,
    private val outputDir: File
) {
    private val renderer = ExportPageRenderer(context)

    fun export(data: PageRenderData, file: File): Result<File> = runCatching {
        file.parentFile?.mkdirs()
        val bitmap = renderer.render(data, 200)
            ?: error("No se pudo reservar el bitmap de exportación")
        try {
            writeAtomically(file) { output ->
                check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, output)) {
                    "PNG compression failed"
                }
            }
        } finally {
            renderer.release(bitmap)
        }
        require(file.isFile && file.length() > 0) { "PNG file is empty" }
        file
    }

    fun close() = renderer.clearPathCache()

    private fun writeAtomically(target: File, block: (FileOutputStream) -> Unit) {
        val temp = File(target.parentFile, target.name + ".tmp")
        temp.delete()
        FileOutputStream(temp).use { output ->
            block(output)
            output.flush()
            output.fd.sync()
        }
        if (!temp.renameTo(target)) {
            target.delete()
            check(temp.renameTo(target)) { "No se pudo mover ${target.name}" }
        }
    }
}
