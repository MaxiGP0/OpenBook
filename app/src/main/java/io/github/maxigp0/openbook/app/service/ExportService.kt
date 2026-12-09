package io.github.maxigp0.openbook.app.service

import android.content.Context
import android.net.Uri
import io.github.maxigp0.openbook.data.db.ElementDao
import io.github.maxigp0.openbook.data.db.LayerDao
import io.github.maxigp0.openbook.data.db.NotebookDao
import io.github.maxigp0.openbook.data.db.OpenBookDatabase
import io.github.maxigp0.openbook.data.db.PageDao
import io.github.maxigp0.openbook.domain.model.NotebookId
import io.github.maxigp0.openbook.domain.model.PageId
import io.github.maxigp0.openbook.domain.port.ExportArtifact
import io.github.maxigp0.openbook.export.PdfExporter
import io.github.maxigp0.openbook.export.PngExporter
import io.github.maxigp0.openbook.export.ShareFileProvider
import io.github.maxigp0.openbook.render.PageRenderData
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Platform export facade. PNG exports one page at a time; PDF reuses the same
 * one-bitmap-at-a-time pipeline. Export never doubles as backup.
 */
class ExportService(
    private val context: Context,
    private val database: OpenBookDatabase
) {
    private val outputDir = File(context.filesDir, "exports").apply { mkdirs() }
    private val pngExporter = PngExporter(context, outputDir)
    private val pdfExporter = PdfExporter(context)

    suspend fun exportPagePng(pageId: PageId): Result<ExportArtifact> =
        withContext(Dispatchers.IO) {
            runCatching {
                val data = loadPage(pageId) ?: error("Página no encontrada")
                val pages = PageDao(database.writableDatabase).all(data.page.notebookId)
                val index = pages.indexOfFirst { it.id == pageId }.coerceAtLeast(0)
                val notebook = NotebookDao(database.writableDatabase)
                    .byId(data.page.notebookId, includeDeleted = false)
                    ?: error("Cuaderno no encontrado")
                val name = "${safeName(notebook.title)}-pagina-${index + 1}-${stamp()}.png"
                val file = pngExporter.export(data, File(outputDir, name)).getOrThrow()
                ExportArtifact(file.path, "image/png")
            }.onFailure { pngExporter.close() }
        }

    suspend fun exportNotebookPdf(
        notebookId: NotebookId,
        pageIds: List<PageId>? = null
    ): Result<ExportArtifact> = withContext(Dispatchers.IO) {
        runCatching {
            val notebook = NotebookDao(database.writableDatabase)
                .byId(notebookId, includeDeleted = false)
                ?: error("Cuaderno no encontrado")
            val ordered = PageDao(database.writableDatabase).all(notebookId)
            val selected = pageIds?.toSet()
            val pages = ordered
                .filter { selected == null || it.id in selected }
                .mapNotNull { loadPage(it.id) }
            require(pages.isNotEmpty()) { "El cuaderno no tiene páginas para exportar" }
            val file = File(outputDir, "${safeName(notebook.title)}-${stamp()}.pdf")
            pdfExporter.export(pages, file).getOrThrow()
            ExportArtifact(file.path, "application/pdf")
        }.onFailure { pdfExporter.close() }
    }

    fun shareUri(path: String): Uri = ShareFileProvider.uri(context, File(path))

    fun close() {
        pngExporter.close()
        pdfExporter.close()
    }

    private suspend fun loadPage(pageId: PageId): PageRenderData? {
        val db = database.writableDatabase
        val page = PageDao(db).byId(pageId, includeDeleted = false) ?: return null
        val notebook = NotebookDao(db).byId(page.notebookId, includeDeleted = false) ?: return null
        return PageRenderData(
            page = page,
            pageSize = notebook.pageSize,
            layers = LayerDao(db).byPage(pageId),
            elements = ElementDao(db).byPage(pageId),
            background = null,
            version = 0L
        )
    }

    private fun safeName(value: String): String =
        value.trim().ifBlank { "cuaderno" }
            .replace(Regex("[^A-Za-z0-9ÁÉÍÓÚáéíóúÑñ_-]+"), "-")
            .take(48)

    private fun stamp(): String =
        SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(Date())
}
