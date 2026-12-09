package io.github.maxigp0.openbook.spike

import android.graphics.Bitmap

/**
 * Owns the below/active/above bitmaps of one page version, or a single
 * flattened bitmap for neighbours. All allocations go through [BitmapBudget]
 * so eviction is deterministic and the 72 MiB content cap is enforced.
 */
class PageRenderCache private constructor(
    val pageId: PageId,
    val scale: Int,
    val mode: Mode,
    val width: Int,
    val height: Int,
    val below: Bitmap?,
    val active: Bitmap?,
    val above: Bitmap?,
    val flat: Bitmap?,
    val reservedBytes: Long,
    private val priority: BitmapBudget.Priority
) {
    enum class Mode { FULL, FLAT }

    fun recycle(budget: BitmapBudget) {
        below?.let { budget.releaseBitmap(it, priority) }
        active?.let { budget.releaseBitmap(it, priority) }
        above?.let { budget.releaseBitmap(it, priority) }
        flat?.let { budget.releaseBitmap(it, priority) }
    }

    companion object {
        fun createFull(
            pageId: PageId,
            scale: Int,
            width: Int,
            height: Int,
            budget: BitmapBudget
        ): PageRenderCache? {
            val priority = BitmapBudget.Priority.Active
            val bytesPer = width.toLong() * height.toLong() * 4L
            if (bytesPer * 3L > Int.MAX_VALUE) return null
            var reserved = 0L

            val below = budget.allocateBitmap(width, height, priority) ?: return null
            reserved += bytesPer

            val active = budget.allocateBitmap(width, height, priority)
            if (active == null) {
                budget.releaseBitmap(below, priority)
                return null
            }
            reserved += bytesPer

            val above = budget.allocateBitmap(width, height, priority)
            if (above == null) {
                budget.releaseBitmap(below, priority)
                budget.releaseBitmap(active, priority)
                return null
            }
            reserved += bytesPer

            return PageRenderCache(
                pageId = pageId,
                scale = scale,
                mode = Mode.FULL,
                width = width,
                height = height,
                below = below,
                active = active,
                above = above,
                flat = null,
                reservedBytes = reserved,
                priority = priority
            )
        }

        fun createFlat(
            pageId: PageId,
            scale: Int,
            width: Int,
            height: Int,
            budget: BitmapBudget
        ): PageRenderCache? {
            val priority = BitmapBudget.Priority.Neighbor
            val bytesPer = width.toLong() * height.toLong() * 4L
            if (bytesPer > Int.MAX_VALUE) return null
            val flat = budget.allocateBitmap(width, height, priority) ?: return null
            return PageRenderCache(
                pageId = pageId,
                scale = scale,
                mode = Mode.FLAT,
                width = width,
                height = height,
                below = null,
                active = null,
                above = null,
                flat = flat,
                reservedBytes = bytesPer,
                priority = priority
            )
        }
    }
}

class PageCacheStore(
    private val budget: BitmapBudget,
    private val maxEntries: Int = 5
) {
    data class CacheKey(
        val pageId: PageId,
        val scale: Int,
        val mode: PageRenderCache.Mode,
        val activeLayer: Int,
        val layerLimit: Int
    )

    private val entries = object : LinkedHashMap<CacheKey, PageRenderCache>(8, 0.75f, true) {}

    fun get(key: CacheKey): PageRenderCache? = entries[key]

    fun put(key: CacheKey, cache: PageRenderCache) {
        entries.put(key, cache)?.recycle(budget)
        evict()
    }

    fun size(): Int = entries.size

    fun totalBytes(): Long {
        var bytes = 0L
        for (cache in entries.values) bytes += cache.reservedBytes
        return bytes
    }

    fun clear() {
        for (cache in entries.values) cache.recycle(budget)
        entries.clear()
    }

    private fun evict() {
        while (entries.size > maxEntries) {
            val iterator = entries.entries.iterator()
            if (!iterator.hasNext()) return
            val eldest = iterator.next()
            iterator.remove()
            eldest.value.recycle(budget)
        }
    }
}
