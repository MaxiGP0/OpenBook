package io.github.maxigp0.openbook.spike

import android.graphics.RectF

/**
 * Page-ribbon geometry for the spike. Calculates visible page rectangles from
 * the viewport, zoom, pan and scroll offset. Only the active page and one
 * neighbour on each side are materialized by the canvas.
 */
class PageRibbonLayout {
    var viewportWidth = 0f
        private set
    var viewportHeight = 0f
        private set

    var pageCount = 0
    var zoom = 1f
    var scrollY = 0f
    var panX = 0f

    private var margin = 24f
    private var gap = 28f

    val fitScale: Float
        get() = if (viewportWidth > 0f) {
            ((viewportWidth - 2f * margin) / SpikeConfig.BASE_PAGE_WIDTH).coerceAtLeast(0.1f)
        } else {
            1f
        }

    val displayWidth: Float
        get() = SpikeConfig.BASE_PAGE_WIDTH * fitScale * zoom

    val displayHeight: Float
        get() = SpikeConfig.BASE_PAGE_HEIGHT * fitScale * zoom

    val stride: Float
        get() = displayHeight + gap

    val contentHeight: Float
        get() = margin * 2f +
            pageCount * displayHeight +
            (pageCount - 1).coerceAtLeast(0) * gap

    fun configure(width: Float, height: Float, count: Int, marginPx: Float = 24f, gapPx: Float = 28f) {
        viewportWidth = width
        viewportHeight = height
        pageCount = count
        margin = marginPx
        gap = gapPx
        clamp()
    }

    fun pageLeft(): Float = (viewportWidth - displayWidth) / 2f + panX

    fun pageTop(index: Int): Float = margin + index * stride - scrollY

    fun pageRect(index: Int, out: RectF) {
        val left = pageLeft()
        val top = pageTop(index)
        out.set(left, top, left + displayWidth, top + displayHeight)
    }

    fun activeIndex(): Int {
        if (pageCount <= 0 || viewportHeight <= 0f) return 0
        val center = scrollY + viewportHeight / 2f - margin
        return (center / stride).toInt().coerceIn(0, pageCount - 1)
    }

    /**
     * Writes active-1, active and active+1 (clamped) into [out] and returns the
     * number of entries. Callers must pass an array of at least three ints.
     */
    fun visibleIndices(out: IntArray): Int {
        if (pageCount <= 0) return 0
        val active = activeIndex()
        val first = (active - 1).coerceAtLeast(0)
        val last = (active + 1).coerceAtMost(pageCount - 1)
        var count = 0
        for (index in first..last) {
            if (count < out.size) out[count++] = index
        }
        return count
    }

    fun scrollToPage(index: Int) {
        if (pageCount <= 0) return
        val target = index.coerceIn(0, pageCount - 1)
        scrollY = margin + target * stride + displayHeight / 2f - viewportHeight / 2f
        clamp()
    }

    fun maxScroll(): Float = (contentHeight - viewportHeight).coerceAtLeast(0f)

    fun clamp() {
        scrollY = scrollY.coerceIn(0f, maxScroll())
        val maxPan = ((displayWidth - viewportWidth) / 2f + margin).coerceAtLeast(0f)
        panX = panX.coerceIn(-maxPan, maxPan)
    }
}
