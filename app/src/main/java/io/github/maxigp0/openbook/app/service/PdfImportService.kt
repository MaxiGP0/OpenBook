package io.github.maxigp0.openbook.app.service

import io.github.maxigp0.openbook.data.asset.AssetStore
import io.github.maxigp0.openbook.domain.model.AssetHash
import io.github.maxigp0.openbook.pdf.MuPdfDocument
import io.github.maxigp0.openbook.pdf.PdfError
import io.github.maxigp0.openbook.pdf.PdfLimits
import io.github.maxigp0.openbook.pdf.PdfPageInfo
import java.io.File
import java.io.InputStream
import java.util.UUID

data class ImportedPdf(
    val assetHash: AssetHash,
    val pageCount: Int,
    val pages: List<PdfPageInfo>
)

/**
 * Copies the PDF into the private AssetStore while validating it with MuPDF.
 * The original stream/file is never modified. Rejects >500 pages or pages over
 * the point/pixel cap before any library row is created.
 */
class PdfImportService(private val assetStore: AssetStore) {
    suspend fun import(
        stream: InputStream,
        mime: String = "application/pdf"
    ): Result<ImportedPdf> {
        if (mime != "application/pdf") {
            return Result.failure(IllegalArgumentException("unsupported mime $mime"))
        }
        val tempDir = File(assetStore.root, "tmp").apply { mkdirs() }
        val temp = File(tempDir, "import-${UUID.randomUUID()}.pdf")
        return try {
            var total = 0L
            temp.outputStream().use { output ->
                val buffer = ByteArray(64 * 1024)
                while (true) {
                    val read = stream.read(buffer)
                    if (read <= 0) break
                    total += read
                    require(total <= PdfLimits.MAX_ASSET_BYTES) { "PDF exceeds 500 MB" }
                    output.write(buffer, 0, read)
                }
            }

            val document = MuPdfDocument.open(temp).getOrElse {
                return Result.failure(it)
            }
            val pages: List<PdfPageInfo>
            val pageCount: Int
            try {
                pages = document.pageInfos.toList()
                pageCount = document.pageCount
            } finally {
                document.close()
            }

            val input = temp.inputStream()
            val hash = try {
                assetStore.import(input, "application/pdf")
            } finally {
                input.close()
            }
            Result.success(ImportedPdf(hash, pageCount, pages))
        } catch (t: Throwable) {
            Result.failure(
                when (t) {
                    is PdfError -> t
                    else -> PdfError.Corrupt(t)
                }
            )
        } finally {
            temp.delete()
        }
    }
}
