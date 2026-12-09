package io.github.maxigp0.openbook.pdf

import android.graphics.Bitmap
import android.util.LruCache

/**
 * PDF cache with a 12 MB quota inside the future 72 MB content budget. 2x
 * bitmaps are transient and are not cached.
 */
class PdfBitmapCache(private val maxBytes: Int = PdfLimits.CACHE_BYTES.toInt()) {
    init {
        require(maxBytes > 0) { "maxBytes must be positive" }
    }

    private val cache = object : LruCache<PdfPageKey, Bitmap>(maxBytes) {
        override fun sizeOf(key: PdfPageKey, value: Bitmap): Int = value.allocationByteCount
    }

    fun get(key: PdfPageKey): Bitmap? = cache.get(key)

    fun put(key: PdfPageKey, bitmap: Bitmap) {
        if (bitmap.allocationByteCount <= maxBytes) {
            cache.put(key, bitmap)
        }
    }

    fun clear() {
        cache.evictAll()
    }

    fun sizeBytes(): Int = cache.size()

    fun maxBytes(): Int = maxBytes
}
