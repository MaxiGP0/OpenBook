package io.github.maxigp0.openbook.export

import android.content.Context
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.pdf.PdfDocument
import io.github.maxigp0.openbook.render.PageRenderData
import java.io.File
import java.io.FileOutputStream

class PdfExporter(
    context: Context
) {
    private val renderer = ExportPageRenderer(context)

    fun export(pages: List<PageRenderData>, file: File): Result<File> = runCatching {
        require(pages.isNotEmpty()) { "no pages to export" }
        file.parentFile?.mkdirs()
        val document = PdfDocument()
        try {
            pages.forEachIndexed { index, data ->
                val widthPt = data.pageSize.widthPt.coerceAtLeast(1f)
                val heightPt = data.pageSize.heightPt.coerceAtLeast(1f)
                val pageInfo = PdfDocument.PageInfo.Builder(
                    widthPt.toInt(),
                    heightPt.toInt(),
                    index + 1
                ).create()
                val page = document.startPage(pageInfo)
                val bitmap = renderer.render(data, 200)
                    ?: error("No se pudo reservar el bitmap de exportación")
                try {
                    page.canvas.drawBitmap(
                        bitmap,
                        null,
                        RectF(0f, 0f, widthPt, heightPt),
                        Paint(Paint.FILTER_BITMAP_FLAG)
                    )
                } finally {
                    renderer.release(bitmap)
                }
                document.finishPage(page)
            }
            val temp = File(file.parentFile, file.name + ".tmp")
            temp.delete()
            FileOutputStream(temp).use { output ->
                document.writeTo(output)
                output.flush()
                output.fd.sync()
            }
            if (!temp.renameTo(file)) {
                file.delete()
                check(temp.renameTo(file)) { "No se pudo mover ${file.name}" }
            }
        } finally {
            document.close()
        }
        require(file.isFile && file.length() > 0) { "PDF file is empty" }
        file
    }

    fun close() = renderer.clearPathCache()
}
