package io.github.maxigp0.openbook.pdf

import android.graphics.Bitmap
import io.github.maxigp0.openbook.domain.model.PdfCrop

/**
 * Render facade with a 12 MB LRU cache. 1x bitmaps are cached; 2x bitmaps are
 * transient for the current frame because they exceed the persistent quota.
 */
class MuPdfPageRenderer(
    private val document: MuPdfDocument,
    private val cache: PdfBitmapCache = PdfBitmapCache()
) {
    suspend fun render(
        assetHash: String,
        pageIndex: Int,
        scalePercent: Int = 100,
        crop: PdfCrop? = null
    ): Result<Bitmap> {
        val key = PdfPageKey.of(assetHash, pageIndex, scalePercent, crop)
        if (scalePercent <= 100) {
            cache.get(key)?.let { return Result.success(it) }
        }
        val result = document.renderPage(pageIndex, scalePercent, crop)
        if (scalePercent <= 100) {
            result.onSuccess { cache.put(key, it) }
        }
        return result
    }

    fun clearCache() = cache.clear()

    fun cacheBytes(): Int = cache.sizeBytes()
}
