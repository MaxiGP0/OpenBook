package io.github.maxigp0.openbook.render

import android.graphics.Bitmap
import io.github.maxigp0.openbook.domain.model.LayerId
import io.github.maxigp0.openbook.domain.model.PageId
import io.github.maxigp0.openbook.domain.model.StrokeElement

class PageRenderCache private constructor(
    val pageId: PageId,
    val scalePercent: Int,
    val mode: Mode,
    val width: Int,
    val height: Int,
    val below: Bitmap?,
    val active: Bitmap?,
    val above: Bitmap?,
    val flat: Bitmap?,
    val reservedBytes: Long,
    private val budget: BitmapBudget,
    private val priority: BitmapBudget.Priority
) {
    enum class Mode { FULL, FLAT }

    var activeHighlighter: List<StrokeElement> = emptyList()
    var activeLayerOpacity: Float = 1f

    fun recycle() {
        below?.let { budget.releaseBitmap(it, priority) }
        active?.let { budget.releaseBitmap(it, priority) }
        above?.let { budget.releaseBitmap(it, priority) }
        flat?.let { budget.releaseBitmap(it, priority) }
    }

    companion object {
        fun createFull(
            pageId: PageId,
            scalePercent: Int,
            width: Int,
            height: Int,
            budget: BitmapBudget
        ): PageRenderCache? {
            val priority = BitmapBudget.Priority.Active
            val bytesPer = width.toLong() * height.toLong() * 4L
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
                pageId, scalePercent, Mode.FULL, width, height,
                below, active, above, null, reserved, budget, priority
            )
        }

        fun createFlat(
            pageId: PageId,
            scalePercent: Int,
            width: Int,
            height: Int,
            budget: BitmapBudget
        ): PageRenderCache? {
            val priority = BitmapBudget.Priority.Neighbor
            val bytes = width.toLong() * height.toLong() * 4L
            val flat = budget.allocateBitmap(width, height, priority) ?: return null
            return PageRenderCache(
                pageId, scalePercent, Mode.FLAT, width, height,
                null, null, null, flat, bytes, budget, priority
            )
        }
    }
}

class PageCacheStore(
    private val budget: BitmapBudget,
    private val maxEntries: Int = 5
) {
    data class Key(
        val pageId: PageId,
        val scalePercent: Int,
        val mode: PageRenderCache.Mode,
        val activeLayerId: LayerId?,
        val layerMask: Int
    )

    private val entries = object : LinkedHashMap<Key, PageRenderCache>(8, 0.75f, true) {}

    fun get(key: Key): PageRenderCache? = entries[key]

    fun put(key: Key, cache: PageRenderCache) {
        entries.put(key, cache)?.recycle()
        evict()
    }

    fun size(): Int = entries.size

    fun totalBytes(): Long = entries.values.sumOf { it.reservedBytes }

    fun clear() {
        entries.values.forEach { it.recycle() }
        entries.clear()
    }

    private fun evict() {
        while (entries.size > maxEntries) {
            val iterator = entries.entries.iterator()
            if (!iterator.hasNext()) return
            val eldest = iterator.next()
            iterator.remove()
            eldest.value.recycle()
        }
    }
}
