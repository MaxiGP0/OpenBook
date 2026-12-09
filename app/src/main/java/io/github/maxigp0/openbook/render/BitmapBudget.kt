package io.github.maxigp0.openbook.render

import android.graphics.Bitmap

/**
 * Single content/transient bitmap budget. Content is 72 MiB (page caches, PDF,
 * images); transient is 20 MiB (export, thumbnails, highlighter layers).
 */
class BitmapBudget(
    val contentLimitBytes: Long = 72L * 1024 * 1024,
    val transientLimitBytes: Long = 20L * 1024 * 1024
) {
    enum class Priority { Draft, Active, Neighbor, Pdf, Image, Transient }

    private var contentUsed = 0L
    private var transientUsed = 0L
    private var contentPeak = 0L
    private var transientPeak = 0L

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

    @Synchronized
    fun trimTo(bytes: Long, priority: Priority) {
        if (priority == Priority.Transient) {
            transientUsed = minOf(transientUsed, bytes)
        } else {
            contentUsed = minOf(contentUsed, bytes)
        }
    }

    @Synchronized
    fun peakBytes(priority: Priority): Long =
        if (priority == Priority.Transient) transientPeak else contentPeak

    @Synchronized
    fun usedBytes(priority: Priority): Long =
        if (priority == Priority.Transient) transientUsed else contentUsed

    fun allocateBitmap(width: Int, height: Int, priority: Priority): Bitmap? {
        if (width <= 0 || height <= 0) return null
        val bytes = width.toLong() * height.toLong() * 4L
        if (bytes > Int.MAX_VALUE) return null
        if (!tryReserve(bytes.toInt(), priority)) return null
        return try {
            Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        } catch (t: Throwable) {
            release(bytes.toInt(), priority)
            null
        }
    }

    fun releaseBitmap(bitmap: Bitmap, priority: Priority) {
        val bytes = bitmap.allocationByteCount
        bitmap.recycle()
        release(bytes, priority)
    }
}
