package io.github.maxigp0.openbook.pdf

import android.graphics.Bitmap
import com.artifex.mupdf.fitz.ColorSpace
import com.artifex.mupdf.fitz.Document
import com.artifex.mupdf.fitz.Matrix
import com.artifex.mupdf.fitz.Page
import com.artifex.mupdf.fitz.Pixmap
import io.github.maxigp0.openbook.domain.model.PdfCrop
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.Closeable
import java.io.File
import kotlin.math.roundToInt

/**
 * Owns one MuPDF document. MuPDF is not thread-safe, so every page load/render
 * is serialized by a Mutex. The original file is opened read-only.
 */
class MuPdfDocument private constructor(
    private val document: Document,
    val pageInfos: List<PdfPageInfo>,
    val sourceFile: File
) : Closeable {

    private val renderMutex = Mutex()
    @Volatile
    private var closed = false

    val pageCount: Int get() = pageInfos.size

    fun pageInfo(index: Int): PdfPageInfo? = pageInfos.getOrNull(index)

    suspend fun renderPage(
        pageIndex: Int,
        scalePercent: Int = 100,
        crop: PdfCrop? = null
    ): Result<Bitmap> {
        if (closed) return Result.failure(PdfError.RenderFailed(IllegalStateException("document closed")))
        val info = pageInfos.getOrNull(pageIndex)
            ?: return Result.failure(PdfError.NotFound)
        if (!info.isSupported) {
            return Result.failure(PdfError.PageTooLarge(pageIndex, info.widthPt, info.heightPt))
        }
        val scale = scalePercent.coerceIn(25, 200)
        val renderedWidth = info.pixelWidth(scale)
        val renderedHeight = info.pixelHeight(scale)
        if (renderedWidth.toLong() * renderedHeight.toLong() > PdfLimits.MAX_RENDER_PIXELS) {
            return Result.failure(PdfError.RenderTooLarge(pageIndex, renderedWidth, renderedHeight))
        }

        return renderMutex.withLock {
            withContext(Dispatchers.IO) {
                ensureActive()
                renderLocked(pageIndex, scale, crop)
            }
        }
    }

    private fun renderLocked(pageIndex: Int, scalePercent: Int, crop: PdfCrop?): Result<Bitmap> {
        var page: Page? = null
        var pixmap: Pixmap? = null
        return try {
            page = document.loadPage(pageIndex)
            val bounds = page.bounds
            val baseScale = PdfLimits.BASE_PAGE_WIDTH_PX / bounds.width()
            val matrixScale = baseScale * scalePercent / 100f
            val matrix = Matrix.Scale(matrixScale).translate(-bounds.x0, -bounds.y0)

            pixmap = page.toPixmap(matrix, ColorSpace.DeviceRGB, true, true)
            val rendered = pixmap
                ?: throw PdfError.RenderFailed(IllegalStateException("null pixmap"))
            val width = rendered.width
            val height = rendered.height
            if (width <= 0 || height <= 0) {
                throw PdfError.RenderFailed(IllegalStateException("empty pixmap"))
            }
            val pixels = rendered.pixels
            if (pixels == null || pixels.size < width * height) {
                throw PdfError.RenderFailed(IllegalStateException("pixmap has no ARGB pixels"))
            }
            val full = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
            full.setPixels(pixels, 0, width, 0, 0, width, height)

            val result = if (crop == null) {
                full
            } else {
                cropBitmap(full, crop, bounds.x0, bounds.y0, matrixScale)
            }
            Result.success(result)
        } catch (t: Throwable) {
            when (t) {
                is PdfError -> Result.failure(t)
                else -> Result.failure(PdfError.RenderFailed(t))
            }
        } finally {
            pixmap?.destroy()
            page?.destroy()
        }
    }

    private fun cropBitmap(
        full: Bitmap,
        crop: PdfCrop,
        pageX0: Float,
        pageY0: Float,
        scale: Float
    ): Bitmap {
        val left = ((crop.left - pageX0) * scale).roundToInt().coerceIn(0, full.width - 1)
        val top = ((crop.top - pageY0) * scale).roundToInt().coerceIn(0, full.height - 1)
        val right = ((crop.right - pageX0) * scale).roundToInt().coerceIn(left + 1, full.width)
        val bottom = ((crop.bottom - pageY0) * scale).roundToInt().coerceIn(top + 1, full.height)
        val cropped = Bitmap.createBitmap(full, left, top, right - left, bottom - top)
        if (cropped !== full) full.recycle()
        return cropped
    }

    override fun close() {
        if (!closed) {
            closed = true
            document.destroy()
        }
    }

    private fun com.artifex.mupdf.fitz.Rect.width(): Float = x1 - x0

    companion object {
        fun open(file: File, maxPages: Int = PdfLimits.MAX_PAGES): Result<MuPdfDocument> {
            if (!file.isFile) return Result.failure(PdfError.NotFound)
            val document = try {
                Document.openDocument(file.absolutePath)
            } catch (t: Throwable) {
                return Result.failure(PdfError.Corrupt(t))
            }

            return try {
                if (document.needsPassword()) throw PdfError.PasswordRequired
                val count = document.countPages()
                if (count > maxPages) throw PdfError.TooManyPages(count)
                val infos = ArrayList<PdfPageInfo>(count)
                for (index in 0 until count) {
                    val page = document.loadPage(index)
                    try {
                        val bounds = page.bounds
                        val info = PdfPageInfo(
                            pageIndex = index,
                            widthPt = bounds.x1 - bounds.x0,
                            heightPt = bounds.y1 - bounds.y0
                        )
                        if (!info.isSupported) {
                            throw PdfError.PageTooLarge(index, info.widthPt, info.heightPt)
                        }
                        infos.add(info)
                    } finally {
                        page.destroy()
                    }
                }
                Result.success(MuPdfDocument(document, infos, file))
            } catch (t: Throwable) {
                document.destroy()
                Result.failure(
                    when (t) {
                        is PdfError -> t
                        else -> PdfError.Corrupt(t)
                    }
                )
            }
        }
    }
}
