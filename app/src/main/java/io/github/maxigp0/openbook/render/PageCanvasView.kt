package io.github.maxigp0.openbook.render

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.os.Handler
import android.os.Looper
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import io.github.maxigp0.openbook.FeatureFlags
import io.github.maxigp0.openbook.domain.model.LayerId
import io.github.maxigp0.openbook.domain.model.PageId
import io.github.maxigp0.openbook.domain.model.PageSize
import io.github.maxigp0.openbook.domain.model.Point
import io.github.maxigp0.openbook.domain.model.StrokeStyle
import io.github.maxigp0.openbook.domain.model.Tool
import io.github.maxigp0.openbook.domain.policy.PalmPolicy
import io.github.maxigp0.openbook.offsetInRotatedContent
import io.github.maxigp0.openbook.render.input.PalmArbiter
import io.github.maxigp0.openbook.render.input.RoutingDecision
import io.github.maxigp0.openbook.render.input.Surface
import java.util.concurrent.Executors
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

/**
 * Production page canvas. It virtualizes the vertical page ribbon, keeps
 * below/active/above caches under BitmapBudget, draws the live stroke, and
 * routes touches through PalmArbiter before committing strokes through
 * EditorController.
 */
class PageCanvasView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    private enum class Mode { IDLE, DRAW, NAVIGATE }

    var controller: EditorController? = null
        private set
    var palmPolicy: PalmPolicy = PalmPolicy()

    /** Tests disable async builds; production always renders caches off the UI thread. */
    var asyncRendering = true

    private val budget = BitmapBudget()
    private val ribbon = PageRibbonLayout()
    private val cacheStore = PageCacheStore(budget)
    private val renderer = PageRenderer(context, budget)
    private val backgroundRenderer = PageRenderer(context, budget)
    private val buildExecutor = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "openbook-page-build").apply {
            priority = Thread.NORM_PRIORITY - 1
            isDaemon = true
        }
    }
    private val mainHandler = Handler(Looper.getMainLooper())
    private val pendingBuilds = HashSet<PageCacheStore.Key>()
    private var buildGeneration = 0
    private val selectionOverlay = SelectionOverlay()

    private val pageRect = RectF()
    private val dirtyRect = RectF()
    private val contentOffset = android.graphics.PointF()
    private val visibleIndices = IntArray(3)
    private val bitmapPaint = Paint(Paint.FILTER_BITMAP_FLAG)
    private val borderPaint = Paint().apply {
        style = Paint.Style.STROKE
        strokeWidth = 1.5f
        color = 0x55000000
    }
    private val pageNumberPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0x66000000
        textAlign = Paint.Align.CENTER
        textSize = 20f * resources.displayMetrics.density
    }
    private val placeholderPaint = Paint().apply { color = 0xFF2B2F36.toInt() }

    private var pageLabels: Array<String> = emptyArray()
    private var mode = Mode.IDLE
    private var drawingPointerId = -1
    private val livePoints = ArrayList<Point>(256)
    private var liveStyle = StrokeStyle(0xFF1A1A24.toInt(), 2.2f)
    private val filterX = OneEuroFilter(minCutoff = 7f, beta = 0.03f)
    private val filterY = OneEuroFilter(minCutoff = 7f, beta = 0.03f)
    private var activeData: PageRenderData? = null
    private var arbiter = PalmArbiter(palmPolicy, Surface.CANVAS)
    private var lastNavX = 0f
    private var lastNavY = 0f
    private var lastNavSpan = 0f
    private var navStarted = false
    private var lastFrameAt = 0L
    private var lastInkX = 0f
    private var lastInkY = 0f
    private var hasLastInk = false
    private var liveRadius = 4f

    var zoom = 1f
        private set
    var renderScalePercent = (FeatureFlags.renderScale * 100f).toInt().coerceIn(50, 200)
        private set
    var onPageChanged: ((Int) -> Unit)? = null
    var onRequestAppendPage: (() -> Unit)? = null
    private var lastReportedPage = -1
    private var appendRequested = false
    private var bottomOverscroll = 0f
    private val appendThreshold = 56f * resources.displayMetrics.density

    fun setController(controller: EditorController) {
        this.controller = controller
        refresh()
    }

    fun refresh() {
        val document = controller?.document
        val pageCount = document?.pageOrder?.size ?: 0
        val aspect = document?.notebook?.pageSize?.let {
            it.heightPt / it.widthPt
        } ?: (842f / 595f)
        ribbon.configure(width.toFloat(), height.toFloat(), pageCount, aspect)
        ribbon.zoom = zoom
        ribbon.clamp()
        pageLabels = Array(pageCount + 1) { (it + 1).toString() }
        lastReportedPage = -1
        invalidateBuilds()
        renderer.clearPathCache()
        backgroundRenderer.clearPathCache()
        val c = controller
        arbiter = PalmArbiter(
            palmPolicy,
            Surface.CANVAS,
            c?.palmFilterEnabled ?: true
        )
        invalidate()
    }

    fun scrollToPage(index: Int) {
        ribbon.scrollToPage(index)
        invalidate()
    }

    fun setZoom(value: Float) {        val oldScale = scaleForZoom()
        zoom = value.coerceIn(1f, FeatureFlags.maxZoom)
        ribbon.zoom = zoom
        if (zoom <= 1.01f) ribbon.panX = 0f
        ribbon.clamp()
        if (scaleForZoom() != oldScale) {
            invalidateBuilds()
            renderer.clearPathCache()
        }
        invalidate()
    }

    fun cacheEntries(): Int = cacheStore.size()

    fun budget(): BitmapBudget = budget

    private fun invalidateBuilds() {
        buildGeneration++
        pendingBuilds.clear()
        cacheStore.clear()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        refresh()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        canvas.drawColor(0xFF202124.toInt())
        val c = controller ?: return
        val document = c.document ?: return
        if (ribbon.pageCount != document.pageOrder.size) refresh()

        val active = ribbon.activeIndex()
        if (active != lastReportedPage) {
            lastReportedPage = active
            onPageChanged?.invoke(active)
        }
        val count = ribbon.visibleIndices(visibleIndices)
        for (position in 0 until count) {
            val index = visibleIndices[position]
            val page = document.pageAt(index) ?: continue
            val data = c.pageData(page.id) ?: continue
            ribbon.pageRect(index, pageRect)
            if (index == active) {
                val cache = fullCache(data, c.activeLayerId)
                if (cache != null) {
                    renderer.drawBelow(canvas, cache, pageRect)
                    renderer.drawActive(canvas, cache, pageRect)
                    renderer.drawActiveHighlighter(canvas, cache, data.pageSize, pageRect)
                    renderer.drawAbove(canvas, cache, pageRect)
                } else {
                    drawPlaceholder(canvas)
                }
                activeData = data
            } else {
                val cache = flatCache(data)
                if (cache != null) renderer.drawCache(canvas, cache, pageRect) else drawPlaceholder(canvas)
            }
            canvas.drawRect(pageRect, borderPaint)
            if (index < pageLabels.size) {
                canvas.drawText(
                    pageLabels[index],
                    pageRect.centerX(),
                    pageRect.bottom - 10f * resources.displayMetrics.density,
                    pageNumberPaint
                )
            }
        }

        val data = activeData
        if (data != null) {
            ribbon.pageRect(active, pageRect)
            if (mode == Mode.DRAW && livePoints.isNotEmpty()) {
                renderer.drawLive(
                    canvas,
                    data,
                    livePoints,
                    liveStyle,
                    pageRect,
                    extension = predictedExtension(livePoints, data.pageSize)
                )
            }
            selectionOverlay.draw(
                canvas,
                c.selection.value,
                pageRect,
                data.pageSize
            )
        }

        val now = android.os.SystemClock.uptimeMillis()
        if (lastFrameAt != 0L && mode != Mode.IDLE) {
            val delta = (now - lastFrameAt).toFloat()
            if (delta in 1f..100f) frameSink?.invoke(delta)
        }
        lastFrameAt = now
    }

    var frameSink: ((Float) -> Unit)? = null

    override fun onTouchEvent(event: MotionEvent): Boolean {
        val c = controller ?: return false
        if (event.actionMasked == MotionEvent.ACTION_DOWN) {
            requestUnbufferedDispatch(event)
        }
        val decision = arbiter.onTouch(event, c.tool)
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                if (decision == RoutingDecision.DISCARD) return true
                if (c.tool == Tool.HAND || decision == RoutingDecision.NAVIGATE) {
                    startNavigation(event)
                } else {
                    startStroke(event, c)
                }
            }

            MotionEvent.ACTION_POINTER_DOWN -> {
                if (mode == Mode.DRAW && decision == RoutingDecision.CANVAS) {
                    switchToPenIfPresent(event, c)
                } else {
                    if (mode == Mode.DRAW) cancelStroke()
                    startNavigation(event)
                }
            }

            MotionEvent.ACTION_MOVE -> {
                when (mode) {
                    Mode.DRAW -> addMovePoints(event)
                    Mode.NAVIGATE -> navigate(event)
                    Mode.IDLE -> Unit
                }
            }

            MotionEvent.ACTION_POINTER_UP -> {
                val lifted = event.getPointerId(event.actionIndex)
                if (mode == Mode.DRAW && lifted == drawingPointerId) {
                    finishStroke(c)
                } else if (mode == Mode.NAVIGATE && event.pointerCount - 1 < 2) {
                    mode = Mode.IDLE
                }
            }

            MotionEvent.ACTION_UP -> {
                if (mode == Mode.DRAW) finishStroke(c) else mode = Mode.IDLE
            }

            MotionEvent.ACTION_CANCEL -> {
                cancelStroke()
                mode = Mode.IDLE
            }
        }
        return true
    }

    private fun startStroke(event: MotionEvent, c: EditorController) {
        val document = c.document ?: return
        val index = ribbon.activeIndex()
        val page = document.pageAt(index) ?: return
        val data = c.pageData(page.id) ?: return
        mode = Mode.DRAW
        drawingPointerId = event.getPointerId(0)
        filterX.reset()
        filterY.reset()
        livePoints.clear()
        dirtyRect.setEmpty()
        hasLastInk = false
        liveStyle = if (c.tool == Tool.HIGHLIGHTER) {
            StrokeStyle.highlighter(c.inkColor)
        } else if (c.tool == Tool.ERASER) {
            StrokeStyle(0x551A1A24, 14f)
        } else {
            StrokeStyle(c.inkColor, 2.2f)
        }
        ribbon.pageRect(index, pageRect)
        liveRadius = (liveStyle.widthPt / data.pageSize.widthPt * pageRect.width() / 2f)
            .coerceAtLeast(1.5f) + 2f
        addPoint(calibratedX(event, 0), calibratedY(event, 0), data, event.eventTime)
        invalidateDirty()
    }

    /**
     * Palm-first then pen: when a smaller contact arrives during a provisional
     * stroke, the palm points are discarded and the pen takes over the stroke
     * without waiting for the next gesture.
     */
    private fun switchToPenIfPresent(event: MotionEvent, c: EditorController) {
        val data = activeData ?: return
        var bestIndex = -1
        var bestSize = Float.MAX_VALUE
        var bestIsStylus = false
        for (index in 0 until event.pointerCount) {
            if (event.getToolType(index) == MotionEvent.TOOL_TYPE_STYLUS) {
                bestIndex = index
                bestSize = 0f
                bestIsStylus = true
                break
            }
            val size = event.getSize(index)
            if (size < bestSize) {
                bestSize = size
                bestIndex = index
            }
        }
        if (bestIndex < 0 || (!bestIsStylus && bestSize > palmPolicy.acceptThreshold)) {
            cancelStroke()
            startNavigation(event)
            return
        }
        val pointerId = event.getPointerId(bestIndex)
        if (pointerId != drawingPointerId) {
            drawingPointerId = pointerId
            filterX.reset()
            filterY.reset()
            livePoints.clear()
            hasLastInk = false
            dirtyRect.setEmpty()
            liveStyle = if (c.tool == Tool.HIGHLIGHTER) {
                StrokeStyle.highlighter(c.inkColor)
            } else if (c.tool == Tool.ERASER) {
                StrokeStyle(0x551A1A24, 14f)
            } else {
                StrokeStyle(c.inkColor, 2.2f)
            }
            liveRadius = (liveStyle.widthPt / data.pageSize.widthPt * pageRect.width() / 2f)
                .coerceAtLeast(1.5f) + 2f
        }
        ribbon.pageRect(ribbon.activeIndex(), pageRect)
        addPoint(calibratedX(event, bestIndex), calibratedY(event, bestIndex), data, event.eventTime)
        invalidateDirty()
    }

    private fun addMovePoints(event: MotionEvent) {
        val index = event.findPointerIndex(drawingPointerId)
        if (index < 0) return
        val data = activeData ?: return
        for (history in 0 until event.historySize) {
            addPoint(
                calibratedHistoricalX(event, index, history),
                calibratedHistoricalY(event, index, history),
                data,
                event.getHistoricalEventTime(history)
            )
        }
        addPoint(calibratedX(event, index), calibratedY(event, index), data, event.eventTime)
        invalidateDirty()
    }

    private fun addPoint(x: Float, y: Float, data: PageRenderData, timeMs: Long) {
        if (pageRect.width() <= 0f || pageRect.height() <= 0f) return
        val fx = filterX.filter(x, timeMs)
        val fy = filterY.filter(y, timeMs)
        val nx = ((fx - pageRect.left) / pageRect.width()).coerceIn(0f, 1f)
        val ny = ((fy - pageRect.top) / pageRect.height()).coerceIn(0f, 1f)
        livePoints.add(Point(nx * data.pageSize.widthPt, ny * data.pageSize.heightPt))
        if (hasLastInk) {
            expandDirty(lastInkX, lastInkY, fx, fy)
        } else {
            expandDirty(fx, fy, fx, fy)
            hasLastInk = true
        }
        lastInkX = fx
        lastInkY = fy
    }

    private fun predictedExtension(points: List<Point>, pageSize: PageSize): Point? {
        if (points.size < 2) return null
        val last = points.last()
        val previous = points[points.size - 2]
        val dx = last.x - previous.x
        val dy = last.y - previous.y
        if (hypot(dx, dy) > 40f) return null
        return Point(
            (last.x + dx * 0.5f).coerceIn(0f, pageSize.widthPt),
            (last.y + dy * 0.5f).coerceIn(0f, pageSize.heightPt)
        )
    }

    private fun expandDirty(x0: Float, y0: Float, x1: Float, y1: Float) {
        val left = minOf(x0, x1) - liveRadius
        val top = minOf(y0, y1) - liveRadius
        val right = maxOf(x0, x1) + liveRadius
        val bottom = maxOf(y0, y1) + liveRadius
        if (dirtyRect.isEmpty) {
            dirtyRect.set(left, top, right, bottom)
        } else {
            dirtyRect.union(left, top, right, bottom)
        }
    }

    private fun invalidateDirty() {
        if (dirtyRect.isEmpty) {
            invalidate()
            return
        }
        val left = (dirtyRect.left - 36f).toInt().coerceIn(0, width)
        val top = (dirtyRect.top - 36f).toInt().coerceIn(0, height)
        val right = (dirtyRect.right + 36f).toInt().coerceIn(0, width)
        val bottom = (dirtyRect.bottom + 36f).toInt().coerceIn(0, height)
        if (right > left && bottom > top) invalidate(left, top, right, bottom) else invalidate()
    }

    private fun finishStroke(c: EditorController) {
        val data = activeData
        if (data != null && livePoints.isNotEmpty()) {
            if (c.tool != Tool.ERASER) {
                predictedExtension(livePoints, data.pageSize)?.let { livePoints.add(it) }
            }
            val layerId = c.activeLayerId
                ?: data.layers.minByOrNull { it.position }?.id
            if (layerId != null) {
                if (c.tool == Tool.ERASER) {
                    c.erase(data.page.id, livePoints.toList(), 8f)
                    livePoints.clear()
                    mode = Mode.IDLE
                    hasLastInk = false
                    invalidateDirty()
                    return
                }
                val stroke = c.commitStroke(data.page.id, layerId, livePoints.toList(), liveStyle)
                val cache = cacheStore.get(
                    PageCacheStore.Key(
                        data.page.id, scaleForZoom(), PageRenderCache.Mode.FULL,
                        c.activeLayerId, data.layers.size
                    )
                )
                val layer = data.layers.firstOrNull { it.id == stroke.layerId }
                if (cache != null && layer != null) {
                    ribbon.pageRect(ribbon.activeIndex(), pageRect)
                    renderer.appendStroke(cache, stroke, data.pageSize, layer.opacity)
                } else {
                    invalidateBuilds()
                }
            }
        }
        livePoints.clear()
        mode = Mode.IDLE
        hasLastInk = false
        invalidateDirty()
    }

    private fun cancelStroke() {
        livePoints.clear()
        mode = Mode.IDLE
        hasLastInk = false
        invalidateDirty()
    }

    private fun startNavigation(event: MotionEvent) {
        mode = Mode.NAVIGATE
        navStarted = false
        appendRequested = false
        bottomOverscroll = 0f
        lastNavX = centroidX(event)
        lastNavY = centroidY(event)
    }

    private fun navigate(event: MotionEvent) {
        val cx = centroidX(event)
        val cy = centroidY(event)
        if (!navStarted) {
            lastNavX = cx
            lastNavY = cy
            lastNavSpan = span(event)
            navStarted = true
        }
        val dx = cx - lastNavX
        val dy = cy - lastNavY
        if (abs(dx) > 0.5f || abs(dy) > 0.5f) {
            if (dy < 0f) {
                val maxScroll = ribbon.maxScroll()
                val target = ribbon.scrollY - dy
                if (ribbon.activeIndex() >= ribbon.pageCount - 1 && target > maxScroll) {
                    bottomOverscroll += target - maxScroll
                    if (!appendRequested && bottomOverscroll >= appendThreshold) {
                        appendRequested = true
                        onRequestAppendPage?.invoke()
                    }
                } else if (target <= maxScroll) {
                    bottomOverscroll = 0f
                }
            }
            ribbon.panX += dx
            ribbon.scrollY -= dy
            if (event.pointerCount >= 2) {
                val currentSpan = span(event)
                if (lastNavSpan > 1f && currentSpan > 1f) {
                    val newZoom = (zoom * currentSpan / lastNavSpan)
                        .coerceIn(1f, FeatureFlags.maxZoom)
                    if (abs(newZoom - zoom) > 0.001f) {
                        val oldScale = scaleForZoom()
                        zoom = newZoom
                        ribbon.zoom = zoom
                        if (scaleForZoom() != oldScale) {
                            invalidateBuilds()
                            renderer.clearPathCache()
                        }
                    }
                }
                lastNavSpan = currentSpan
            }
            lastNavX = cx
            lastNavY = cy
            ribbon.clamp()
            invalidate()
        }
    }

    private fun fullCache(data: PageRenderData, activeLayerId: LayerId?): PageRenderCache? {
        val scale = scaleForZoom()
        val key = PageCacheStore.Key(
            data.page.id, scale, PageRenderCache.Mode.FULL,
            activeLayerId, data.layers.size
        )
        cacheStore.get(key)?.let { return it }
        if (!asyncRendering) {
            val built = renderer.buildFull(data, activeLayerId, scale) ?: return null
            cacheStore.put(key, built)
            return built
        }
        requestFullBuild(key, data, activeLayerId)
        return null
    }

    private fun flatCache(data: PageRenderData): PageRenderCache? {
        val scale = scaleForZoom()
        val key = PageCacheStore.Key(
            data.page.id, scale, PageRenderCache.Mode.FLAT, null, data.layers.size
        )
        cacheStore.get(key)?.let { return it }
        if (!asyncRendering) {
            val built = renderer.buildFlat(data, scale) ?: return null
            cacheStore.put(key, built)
            return built
        }
        requestFlatBuild(key, data)
        return null
    }

    private fun requestFullBuild(
        key: PageCacheStore.Key,
        data: PageRenderData,
        activeLayerId: LayerId?
    ) {
        if (!pendingBuilds.add(key)) return
        val generation = buildGeneration
        buildExecutor.execute {
            val built = runCatching {
                backgroundRenderer.buildFull(data, activeLayerId, key.scalePercent)
            }.getOrNull()
            mainHandler.post {
                pendingBuilds.remove(key)
                if (generation != buildGeneration || !isAttachedToWindow) {
                    built?.recycle()
                    return@post
                }
                if (built != null) {
                    cacheStore.put(key, built)
                } else {
                    cacheStore.clear()
                    backgroundRenderer.clearPathCache()
                }
                invalidate()
            }
        }
    }

    private fun requestFlatBuild(key: PageCacheStore.Key, data: PageRenderData) {
        if (!pendingBuilds.add(key)) return
        val generation = buildGeneration
        buildExecutor.execute {
            val built = runCatching {
                backgroundRenderer.buildFlat(data, key.scalePercent)
            }.getOrNull()
            mainHandler.post {
                pendingBuilds.remove(key)
                if (generation != buildGeneration || !isAttachedToWindow) {
                    built?.recycle()
                    return@post
                }
                if (built != null) cacheStore.put(key, built)
                invalidate()
            }
        }
    }

    private fun scaleForZoom(): Int = if (zoom >= 1.5f) 200 else renderScalePercent

    private fun drawPlaceholder(canvas: Canvas) {
        canvas.drawRect(pageRect, placeholderPaint)
    }

    private fun calibratedX(event: MotionEvent, index: Int): Float =
        calibratedPoint(event.getX(index), event.getY(index)).x

    private fun calibratedY(event: MotionEvent, index: Int): Float =
        calibratedPoint(event.getX(index), event.getY(index)).y

    private fun calibratedHistoricalX(event: MotionEvent, index: Int, history: Int): Float =
        calibratedPoint(
            event.getHistoricalX(index, history),
            event.getHistoricalY(index, history)
        ).x

    private fun calibratedHistoricalY(event: MotionEvent, index: Int, history: Int): Float =
        calibratedPoint(
            event.getHistoricalX(index, history),
            event.getHistoricalY(index, history)
        ).y

    private fun calibratedPoint(localX: Float, localY: Float): Point {
        val calibration = controller?.stylusCalibration ?: return Point(localX, localY)
        val offset = offsetInRotatedContent(contentOffset)
        val mapped = calibration.map(
            Point(localX + offset.x, localY + offset.y)
        )
        return Point(mapped.x - offset.x, mapped.y - offset.y)
    }

    private fun centroidX(event: MotionEvent): Float {
        if (event.pointerCount == 0) return 0f
        var sum = 0f
        for (index in 0 until event.pointerCount) sum += calibratedX(event, index)
        return sum / event.pointerCount
    }

    private fun centroidY(event: MotionEvent): Float {
        if (event.pointerCount == 0) return 0f
        var sum = 0f
        for (index in 0 until event.pointerCount) sum += calibratedY(event, index)
        return sum / event.pointerCount
    }

    private fun span(event: MotionEvent): Float {
        if (event.pointerCount < 2) return 0f
        val dx = calibratedX(event, 0) - calibratedX(event, 1)
        val dy = calibratedY(event, 0) - calibratedY(event, 1)
        return kotlin.math.sqrt(dx * dx + dy * dy)
    }
}
