package io.github.maxigp0.openbook.render

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import io.github.maxigp0.openbook.domain.model.Element
import io.github.maxigp0.openbook.domain.model.ImageElement
import io.github.maxigp0.openbook.domain.model.Layer
import io.github.maxigp0.openbook.domain.model.LayerId
import io.github.maxigp0.openbook.domain.model.PdfCropElement
import io.github.maxigp0.openbook.domain.model.ShapeElement
import io.github.maxigp0.openbook.domain.model.StrokeElement
import io.github.maxigp0.openbook.domain.model.StrokeStyle
import io.github.maxigp0.openbook.domain.model.TextElement

/**
 * Composes page caches. `below` is opaque (page background plus lower layers);
 * `active` holds the active layer without highlighters; `above` holds upper
 * layers. Highlighters in the active layer are drawn by the canvas as a bounded
 * multiply pass over the already-composited page, so they blend with PDF or
 * paper instead of with a transparent bitmap.
 */
class PageRenderer(
    context: Context,
    private val budget: BitmapBudget
) {
    private enum class HighlighterMode { PRECOMPOSE, SKIP, TRANSLUCENT }

    private val ink = InkRenderer(StrokePathCache())
    private val underlay = UnderlayRenderer()
    private val shapes = ShapeRenderer()
    private val text = TextLayoutRenderer(context)
    private val images = ImageRenderer()
    private val bitmapPaint = Paint(Paint.FILTER_BITMAP_FLAG)
    private val strokeRun = ArrayList<StrokeElement>(64)

    fun clearPathCache() {
        ink.clearPathCache()
    }

    fun buildFull(
        data: PageRenderData,
        activeLayerId: LayerId?,
        scalePercent: Int
    ): PageRenderCache? {
        val width = pageWidth(scalePercent)
        val height = pageHeight(data, scalePercent)
        val cache = PageRenderCache.createFull(data.page.id, scalePercent, width, height, budget)
            ?: return null
        val activePosition = activeLayerPosition(data, activeLayerId)
        val grouped = groupElements(data)
        val activeLayer = data.layers.firstOrNull { it.position == activePosition }

        val below = cache.below!!
        below.eraseColor(Color.TRANSPARENT)
        val belowCanvas = Canvas(below)
        underlay.drawBackground(belowCanvas, data, width, height, scalePercent)
        drawLayers(
            belowCanvas, data, grouped, Int.MIN_VALUE, activePosition, width, height,
            HighlighterMode.PRECOMPOSE
        )

        cache.active!!.eraseColor(Color.TRANSPARENT)
        drawLayers(
            Canvas(cache.active!!), data, grouped, activePosition, activePosition + 1, width, height,
            HighlighterMode.SKIP
        )

        cache.above!!.eraseColor(Color.TRANSPARENT)
        drawLayers(
            Canvas(cache.above!!), data, grouped, activePosition + 1, Int.MAX_VALUE, width, height,
            HighlighterMode.TRANSLUCENT
        )
        cache.activeHighlighter = if (activeLayer?.visible == true) {
            activeLayer.id.let { id ->
                grouped[id]
                    ?.asSequence()
                    ?.filterIsInstance<StrokeElement>()
                    ?.filter { it.style.blend == io.github.maxigp0.openbook.domain.model.Blend.MULTIPLY }
                    ?.toList()
            } ?: emptyList()
        } else {
            emptyList()
        }
        cache.activeLayerOpacity = activeLayer?.opacity?.coerceIn(0f, 1f) ?: 1f
        return cache
    }

    fun buildFlat(data: PageRenderData, scalePercent: Int): PageRenderCache? {
        val width = pageWidth(scalePercent)
        val height = pageHeight(data, scalePercent)
        val cache = PageRenderCache.createFlat(data.page.id, scalePercent, width, height, budget)
            ?: return null
        val bitmap = cache.flat!!
        bitmap.eraseColor(Color.TRANSPARENT)
        val canvas = Canvas(bitmap)
        drawFlatInto(canvas, data, width, height, scalePercent)
        return cache
    }

    /**
     * Draws a full page directly into a caller-owned canvas. Export uses this
     * with a transient bitmap so it never touches the on-screen page cache.
     */
    fun drawFlatInto(
        canvas: Canvas,
        data: PageRenderData,
        width: Int,
        height: Int,
        scalePercent: Int
    ) {
        underlay.drawBackground(canvas, data, width, height, scalePercent)
        drawLayers(
            canvas, data, groupElements(data), Int.MIN_VALUE, Int.MAX_VALUE, width, height,
            HighlighterMode.PRECOMPOSE
        )
    }

    fun drawCache(canvas: Canvas, cache: PageRenderCache, dest: RectF) {
        if (cache.mode == PageRenderCache.Mode.FLAT) {
            cache.flat?.let { canvas.drawBitmap(it, null, dest, bitmapPaint) }
            return
        }
        drawBelow(canvas, cache, dest)
        drawActive(canvas, cache, dest)
        drawAbove(canvas, cache, dest)
    }

    fun drawBelow(canvas: Canvas, cache: PageRenderCache, dest: RectF) {
        if (cache.mode == PageRenderCache.Mode.FLAT) {
            cache.flat?.let { canvas.drawBitmap(it, null, dest, bitmapPaint) }
            return
        }
        cache.below?.let { canvas.drawBitmap(it, null, dest, bitmapPaint) }
    }

    fun drawActive(canvas: Canvas, cache: PageRenderCache, dest: RectF) {
        if (cache.mode == PageRenderCache.Mode.FLAT) return
        cache.active?.let { canvas.drawBitmap(it, null, dest, bitmapPaint) }
    }

    fun drawAbove(canvas: Canvas, cache: PageRenderCache, dest: RectF) {
        if (cache.mode == PageRenderCache.Mode.FLAT) return
        cache.above?.let { canvas.drawBitmap(it, null, dest, bitmapPaint) }
    }

    /**
     * Bounded multiply pass for highlighters that live in the active layer. It
     * must run after [drawBelow] and [drawActive] and before [drawAbove]. The
     * stroke list is precomputed with the cache, so onDraw does not allocate.
     */
    fun drawActiveHighlighter(
        canvas: Canvas,
        cache: PageRenderCache,
        pageSize: io.github.maxigp0.openbook.domain.model.PageSize,
        dest: RectF
    ) {
        if (cache.mode != PageRenderCache.Mode.FULL) return
        val strokes = cache.activeHighlighter
        if (strokes.isEmpty()) return
        val save = canvas.save()
        canvas.translate(dest.left, dest.top)
        ink.drawStrokes(
            canvas,
            strokes,
            pageSize,
            dest.width().toInt().coerceAtLeast(1),
            dest.height().toInt().coerceAtLeast(1),
            (cache.activeLayerOpacity * 255f).toInt()
        )
        canvas.restoreToCount(save)
    }

    fun drawLive(
        canvas: Canvas,
        data: PageRenderData,
        points: List<io.github.maxigp0.openbook.domain.model.Point>,
        style: StrokeStyle,
        dest: RectF,
        extension: io.github.maxigp0.openbook.domain.model.Point? = null
    ) {
        if (points.isEmpty()) return
        val save = canvas.save()
        canvas.translate(dest.left, dest.top)
        ink.drawLive(
            canvas,
            points,
            style,
            data.pageSize,
            dest.width().toInt().coerceAtLeast(1),
            dest.height().toInt().coerceAtLeast(1),
            extension = extension
        )
        canvas.restoreToCount(save)
    }

    /**
     * Appends one committed pen/shape stroke to the active cache without a full
     * rebuild. Highlighters are skipped; the transient pass draws them.
     */
    fun appendStroke(
        cache: PageRenderCache,
        stroke: StrokeElement,
        pageSize: io.github.maxigp0.openbook.domain.model.PageSize,
        layerOpacity: Float
    ) {
        if (cache.mode != PageRenderCache.Mode.FULL) return
        if (stroke.style.blend != io.github.maxigp0.openbook.domain.model.Blend.SRC_OVER) {
            if (stroke.style.blend == io.github.maxigp0.openbook.domain.model.Blend.MULTIPLY) {
                cache.activeHighlighter = cache.activeHighlighter + stroke
                cache.activeLayerOpacity = layerOpacity.coerceIn(0f, 1f)
            }
            return
        }
        val bitmap = cache.active ?: return
        ink.drawSingle(
            Canvas(bitmap),
            stroke,
            pageSize,
            bitmap.width,
            bitmap.height,
            (layerOpacity.coerceIn(0f, 1f) * 255f).toInt()
        )
    }

    private fun drawLayers(
        canvas: Canvas,
        data: PageRenderData,
        grouped: Map<LayerId, List<Element>>,
        fromPosition: Int,
        toPositionExclusive: Int,
        width: Int,
        height: Int,
        highlighterMode: HighlighterMode
    ) {
        val visibleLayers = data.layers
            .asSequence()
            .filter { it.visible && it.position >= fromPosition && it.position < toPositionExclusive }
            .sortedBy { it.position }
            .toList()
        for (layer in visibleLayers) {
            val alpha = (layer.opacity.coerceIn(0f, 1f) * 255f).toInt()
            drawLayer(canvas, data, layer, grouped[layer.id].orEmpty(), width, height, alpha, highlighterMode)
        }
    }

    private fun drawLayer(
        canvas: Canvas,
        data: PageRenderData,
        layer: Layer,
        elements: List<Element>,
        width: Int,
        height: Int,
        alpha: Int,
        highlighterMode: HighlighterMode
    ) {
        var index = 0
        while (index < elements.size) {
            val element = elements[index]
            if (element is StrokeElement) {
                strokeRun.clear()
                while (index < elements.size) {
                    val stroke = elements[index] as? StrokeElement ?: break
                    if (highlighterMode == HighlighterMode.SKIP &&
                        stroke.style.blend == io.github.maxigp0.openbook.domain.model.Blend.MULTIPLY
                    ) {
                        index++
                        continue
                    }
                    strokeRun.add(stroke)
                    index++
                }
                if (strokeRun.isNotEmpty()) {
                    ink.drawStrokes(
                        canvas,
                        strokeRun,
                        data.pageSize,
                        width,
                        height,
                        alpha,
                        allowMultiply = highlighterMode == HighlighterMode.PRECOMPOSE
                    )
                }
            } else {
                drawElement(canvas, data, element, width, height, alpha)
                index++
            }
        }
    }

    private fun groupElements(data: PageRenderData): Map<LayerId, List<Element>> {
        val sorted = data.elements.sortedBy { it.position }
        val grouped = LinkedHashMap<LayerId, MutableList<Element>>()
        for (element in sorted) {
            grouped.getOrPut(element.layerId) { ArrayList() }.add(element)
        }
        return grouped
    }

    private fun drawElement(
        canvas: Canvas,
        data: PageRenderData,
        element: Element,
        width: Int,
        height: Int,
        alpha: Int
    ) {
        when (element) {
            is ShapeElement -> shapes.draw(canvas, element, data.pageSize, width, height, alpha)
            is TextElement -> text.draw(canvas, element, data.pageSize, width, height, alpha)
            is ImageElement -> images.draw(canvas, element, data, width, height, alpha)
            is PdfCropElement -> images.draw(canvas, element, data, width, height, alpha)
            is StrokeElement -> Unit
        }
    }

    private fun activeLayerPosition(data: PageRenderData, activeLayerId: LayerId?): Int {
        if (activeLayerId != null) {
            data.layers.firstOrNull { it.id == activeLayerId }?.let { return it.position }
        }
        return data.layers.minByOrNull { it.position }?.position ?: 0
    }

    private fun pageWidth(scalePercent: Int): Int =
        (PageRibbonLayout.BASE_PAGE_WIDTH * scalePercent / 100f).toInt()

    private fun pageHeight(data: PageRenderData, scalePercent: Int): Int =
        (pageWidth(scalePercent) * (data.pageSize.heightPt / data.pageSize.widthPt)).toInt()
}
