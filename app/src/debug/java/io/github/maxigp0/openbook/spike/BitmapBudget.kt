package io.github.maxigp0.openbook.spike

import android.graphics.Bitmap

/**
 * Spike-local memory budget. Two pools mirror the production contract:
 * 72 MiB of content bitmaps (page caches, PDF, images) plus 20 MiB of
 * transient bitmaps (export, thumbnails, highlighter multiply layers).
 *
 * Reservations happen before allocating a bitmap; a failed reservation means
 * the caller must evict or degrade instead of risking the process limit.
 */
class BitmapBudget(
    val contentLimitBytes: Long = SpikeConfig.CONTENT_BUDGET_BYTES,
    val transientLimitBytes: Long = SpikeConfig.TRANSIENT_BUDGET_BYTES
) {
    enum class Priority { Draft, Active, Neighbor, Pdf, Image, Transient }

    private var contentUsed = 0L
    private var transientUsed = 0L
    private var contentPeak = 0L
    private var transientPeak = 0L

    @Synchronized
    fun contentUsedBytes(): Long = contentUsed

    @Synchronized
    fun transientUsedBytes(): Long = transientUsed

    @Synchronized
    fun contentPeakBytes(): Long = contentPeak

    @Synchronized
    fun transientPeakBytes(): Long = transientPeak

    @Synchronized
    fun tryReserve(bytes: Int, priority: Priority): Boolean {
        if (bytes <= 0) return true
        return if (priority == Priority.Transient) {
            if (transientUsed + bytes > transientLimitBytes) {
                false
            } else {
                transientUsed += bytes
                if (transientUsed > transientPeak) transientPeak = transientUsed
                true
            }
        } else {
            if (contentUsed + bytes > contentLimitBytes) {
                false
            } else {
                contentUsed += bytes
                if (contentUsed > contentPeak) contentPeak = contentUsed
                true
            }
        }
    }

    @Synchronized
    fun release(bytes: Int, priority: Priority) {
        if (bytes <= 0) return
        if (priority == Priority.Transient) {
            transientUsed = (transientUsed - bytes).coerceAtLeast(0L)
        } else {
            contentUsed = (contentUsed - bytes).coerceAtLeast(0L)
        }
    }

    /**
     * Reserves and creates an ARGB_8888 bitmap. The reservation uses the exact
     * allocation size for ARGB_8888 (width * height * 4). Returns null when the
     * budget is exhausted or the platform refuses the allocation.
     */
    fun allocateBitmap(width: Int, height: Int, priority: Priority): Bitmap? {
        if (width <= 0 || height <= 0) return null
        val bytesLong = width.toLong() * height.toLong() * 4L
        if (bytesLong > Int.MAX_VALUE) return null
        val bytes = bytesLong.toInt()
        if (!tryReserve(bytes, priority)) return null
        return try {
            Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        } catch (t: Throwable) {
            release(bytes, priority)
            null
        }
    }

    fun releaseBitmap(bitmap: Bitmap, priority: Priority) {
        val bytes = bitmap.allocationByteCount
        bitmap.recycle()
        release(bytes, priority)
    }

    @Synchronized
    fun resetPeaksToUsed() {
        contentPeak = contentUsed
        transientPeak = transientUsed
    }
}
