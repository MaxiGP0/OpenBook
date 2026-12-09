package io.github.maxigp0.openbook.spike

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.os.SystemClock
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * Phase 0A prototype of the page canvas. It renders the active page with
 * below/active/above caches and neighbours as a single flattened bitmap, keeps
 * all caches under [BitmapBudget], and measures frames, rebuilds, commits and
 * first-ink latency. Input collection feeds the palm-calibration protocol.
 */
class PageCanvasView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    private enum class Mode { IDLE, DRAW, NAVIGATE }

    val budget = BitmapBudget()
    val cacheStore = PageCacheStore(budget)

    private val ribbon = PageRibbonLayout()
    private val ink = InkRenderer()
    private var controller: EditorController? = null
    private var metrics: SpikeMetrics? = null

    private val pageRect = RectF()
    private val segmentRect = RectF()
    private val liveBounds = RectF()
    private val visibleIndices = IntArray(3)
    private val bitmapPaint = Paint(Paint.FILTER_BITMAP_FLAG)
    private val borderPaint = Paint().apply {
        style = Paint.Style.STROKE
        strokeWidth = 1.5f
        color = BORDER_COLOR
    }
    private val templatePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        color = TEMPLATE_COLOR
    }
    private val pageNumberPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0x66000000
        textAlign = Paint.Align.CENTER
        textSize = 20f * resources.displayMetrics.density
    }
    private val placeholderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFF6B7280.toInt()
        textAlign = Paint.Align.CENTER
        textSize = 24f * resources.displayMetrics.density
    }
    private val placeholderFill = Paint().apply { color = 0xFF2B2F36.toInt() }

    private var pageLabels: Array<String> = emptyArray()
    private var mode = Mode.IDLE
    private var drawingPointerId = -1
    private val livePoints = ArrayList<StrokePoint>(256)
    private var liveStyle = PEN_STYLE
    private var pendingInkStartMs = 0L
    private var prevLiveX = 0f
    private var prevLiveY = 0f
    private var lastFrameAt = 0L
    private var lastMoveSampleAt = 0L
    private var lastNavX = 0f
    private var lastNavY = 0f
    private var lastNavSpan = 0f
    private var navStarted = false

    private var currentFullKey: PageCacheStore.CacheKey? = null

    private var autoWriteActive = false
    private var autoWriteEndAt = 0L
    private var autoWriteStrokeStart = 0L
    private var autoWriteStrokesAtStart = 0L
    private var autoScrollActive = false
    private var autoScrollStartAt = 0L
    private var autoScrollDurationMs = 0L
    private var autoScrollFrom = 0f
    private var autoScrollTo = 0f

    var zoom = 1f
        private set
    var palmThreshold = 0.12f
    val isAutoWriteActive: Boolean
        get() = autoWriteActive
    val isAutoScrollActive: Boolean
        get() = autoScrollActive
    var onAutoWriteComplete: ((String) -> Unit)? = null

    fun bind(controller: EditorController, metrics: SpikeMetrics) {
        this.controller = controller
        this.metrics = metrics
        rebuildLabels()
        ribbon.configure(width.toFloat(), height.toFloat(), controller.pageCount)
        ribbon.zoom = zoom
        ribbon.clamp()
        cacheStore.clear()
        currentFullKey = null
        invalidate()
    }

    fun onHarnessChanged() {
        rebuildLabels()
        ribbon.configure(width.toFloat(), height.toFloat(), controller?.pageCount ?: 0)
        ribbon.zoom = zoom
        ribbon.clamp()
        cacheStore.clear()
        currentFullKey = null
        invalidate()
    }

    fun currentPageIndex(): Int = ribbon.activeIndex()

    fun cacheEntries(): Int = cacheStore.size()

    fun setZoom(value: Float) {
        zoom = value.coerceIn(1f, 4f)
        ribbon.zoom = zoom
        if (zoom <= 1.01f) ribbon.panX = 0f
        ribbon.clamp()
        invalidate()
    }

    fun scrollToPage(index: Int) {
        ribbon.scrollToPage(index)
        invalidate()
    }

    fun appendPage() {
        val harness = controller as? SpikeHarness ?: return
        val start = System.nanoTime()
        val index = harness.appendPage()
        rebuildLabels()
        ribbon.configure(width.toFloat(), height.toFloat(), harness.pageCount)
        ribbon.zoom = zoom
        ribbon.scrollToPage(index)
        val m = metrics
        if (m != null) m.recordAppend((System.nanoTime() - start) / 1_000_000f)
        invalidate()
    }

    fun runRebuildTest() {
        val c = controller ?: return
        val page = c.pageAt(ribbon.activeIndex()) ?: return
        val scale = if (zoom >= 1.5f) 2 else 1
        cacheStore.clear()
        currentFullKey = null
        val start = System.nanoTime()
        val cache = buildFull(page, c, scale)
        val ms = (System.nanoTime() - start) / 1_000_000f
        val m = metrics
        if (m != null) m.manualRebuildMs = ms
        if (cache != null) {
            val key = PageCacheStore.CacheKey(
                page.id,
                scale,
                PageRenderCache.Mode.FULL,
                c.activeLayerIndex,
                c.layers.size
            )
            cacheStore.put(key, cache)
            currentFullKey = key
        }
        invalidate()
    }

    fun runHighlighterTest() {
        val c = controller ?: return
        val page = c.pageAt(ribbon.activeIndex()) ?: return
        val highlighterStrokes = ArrayList<Stroke>()
        for (stroke in c.strokesFor(page.id)) {
            if (stroke.style.kind == StrokeKind.HIGHLIGHTER) highlighterStrokes.add(stroke)
        }
        val m = metrics
        if (highlighterStrokes.isEmpty()) {
            if (m != null) m.highlighterMs = -2L
            invalidate()
            return
        }
        val width = SpikeConfig.BASE_PAGE_WIDTH.toInt()
        val height = SpikeConfig.BASE_PAGE_HEIGHT.toInt()
        val bitmap = budget.allocateBitmap(width, height, BitmapBudget.Priority.Transient)
        if (bitmap == null) {
            if (m != null) m.highlighterMs = -3L
            invalidate()
            return
        }
        val canvas = Canvas(bitmap)
        canvas.drawColor(PAPER_COLOR)
        val start = System.nanoTime()
        repeat(10) {
            ink.drawStrokes(canvas, highlighterStrokes, width, height, 255)
        }
        val elapsedMs = (System.nanoTime() - start) / 1_000_000L
        budget.releaseBitmap(bitmap, BitmapBudget.Priority.Transient)
        if (m != null) m.highlighterMs = elapsedMs
        invalidate()
    }

    fun runStressTest() {
        val start = System.nanoTime()
        val contentBitmaps = ArrayList<Bitmap>(8)
        val transientBitmaps = ArrayList<Bitmap>(6)
        val contentDummy = longArrayOf(0L)
        val transientDummy = longArrayOf(0L)
        var success = true

        val contentTarget = (SpikeConfig.CONTENT_BUDGET_BYTES - budget.contentUsedBytes()).coerceAtLeast(0L)
        if (!fillPool(contentTarget, BitmapBudget.Priority.Active, contentBitmaps, contentDummy)) {
            success = false
        }
        val transientTarget = (SpikeConfig.TRANSIENT_BUDGET_BYTES - budget.transientUsedBytes()).coerceAtLeast(0L)
        if (!fillPool(transientTarget, BitmapBudget.Priority.Transient, transientBitmaps, transientDummy)) {
            success = false
        }

        val contentRejected = !budget.tryReserve(1, BitmapBudget.Priority.Active)
        val transientRejected = !budget.tryReserve(1, BitmapBudget.Priority.Transient)
        if (!contentRejected || !transientRejected) success = false

        for (bitmap in contentBitmaps) budget.releaseBitmap(bitmap, BitmapBudget.Priority.Active)
        for (bitmap in transientBitmaps) budget.releaseBitmap(bitmap, BitmapBudget.Priority.Transient)
        budget.release(contentDummy[0].toInt(), BitmapBudget.Priority.Active)
        budget.release(transientDummy[0].toInt(), BitmapBudget.Priority.Transient)

        val elapsedMs = (System.nanoTime() - start) / 1_000_000L
        val result = StressResult(
            contentPeakBytes = budget.contentPeakBytes(),
            transientPeakBytes = budget.transientPeakBytes(),
            contentRejected = contentRejected,
            transientRejected = transientRejected,
            durationMs = elapsedMs,
            success = success,
            message = if (success) "92MB OK" else "92MB FAIL"
        )
        val m = metrics
        if (m != null) m.stress = result
        invalidate()
    }

    fun startAutoWrite(durationMs: Long = 60_000L) {
        if (autoWriteActive) return
        autoWriteActive = true
        autoWriteEndAt = SystemClock.uptimeMillis() + durationMs.coerceAtLeast(1_000L)
        autoWriteStrokeStart = 0L
        autoWriteStrokesAtStart = metrics?.committedStrokes ?: 0L
        postOnAnimation(autoWriteRunnable)
    }

    fun stopAutoWrite() {
        if (!autoWriteActive) return
        val c = controller
        if (c != null && mode == Mode.DRAW) finishLiveStroke(c)
        autoWriteActive = false
        val m = metrics
        if (m != null) m.autoWriteLabel = "auto-write stopped"
        invalidate()
    }

    fun startAutoScroll(durationMs: Long = 20_000L) {
        if (autoScrollActive) return
        autoScrollActive = true
        autoScrollStartAt = SystemClock.uptimeMillis()
        autoScrollDurationMs = durationMs.coerceAtLeast(1_000L)
        autoScrollFrom = ribbon.scrollY
        autoScrollTo = ribbon.maxScroll()
        postOnAnimation(autoScrollRunnable)
    }

    fun stopAutoScroll() {
        autoScrollActive = false
        removeCallbacks(autoScrollRunnable)
    }

    fun release() {
        autoWriteActive = false
        autoScrollActive = false
        removeCallbacks(autoWriteRunnable)
        removeCallbacks(autoScrollRunnable)
        cacheStore.clear()
        currentFullKey = null
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        ribbon.configure(w.toFloat(), h.toFloat(), controller?.pageCount ?: 0)
        ribbon.zoom = zoom
        ribbon.clamp()
        cacheStore.clear()
        currentFullKey = null
    }

    override fun onDetachedFromWindow() {
        release()
        super.onDetachedFromWindow()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val drawStart = System.nanoTime()
        canvas.drawColor(BACKGROUND_COLOR)

        val c = controller
        if (c != null && c.pageCount > 0) {
            if (ribbon.viewportWidth.toInt() != width) {
                ribbon.configure(width.toFloat(), height.toFloat(), c.pageCount)
                ribbon.zoom = zoom
                ribbon.clamp()
            }
            val active = ribbon.activeIndex()
            val count = ribbon.visibleIndices(visibleIndices)
            for (position in 0 until count) {
                val index = visibleIndices[position]
                val page = c.pageAt(index) ?: continue
                ribbon.pageRect(index, pageRect)
                if (index == active) {
                    drawFullPage(canvas, page, c)
                } else {
                    drawFlatPage(canvas, page, c)
                }
                canvas.drawRect(pageRect, borderPaint)
                drawPageNumber(canvas, index)
            }

            if (mode == Mode.DRAW && livePoints.isNotEmpty()) {
                ribbon.pageRect(active, pageRect)
                ink.drawLive(
                    canvas,
                    livePoints,
                    liveStyle,
                    pageRect.width().toInt(),
                    pageRect.height().toInt(),
                    255
                )
                if (pendingInkStartMs > 0L) {
                    metrics?.recordFirstInk((SystemClock.uptimeMillis() - pendingInkStartMs).toFloat())
                    pendingInkStartMs = 0L
                }
            }
        }

        val drawMs = (System.nanoTime() - drawStart) / 1_000_000f
        metrics?.recordDraw(drawMs)

        val now = SystemClock.uptimeMillis()
        if (lastFrameAt != 0L && isSampling()) {
            val delta = (now - lastFrameAt).toFloat()
            if (delta in 1f..100f) metrics?.recordFrame(delta)
        }
        lastFrameAt = now
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        val c = controller ?: return false
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> handleDown(event, c)
            MotionEvent.ACTION_POINTER_DOWN -> handlePointerDown(event, c)
            MotionEvent.ACTION_MOVE -> handleMove(event, c)
            MotionEvent.ACTION_POINTER_UP -> handlePointerUp(event, c)
            MotionEvent.ACTION_UP -> handleUp(event, c)
            MotionEvent.ACTION_CANCEL -> handleCancel()
        }
        return true
    }

    private fun handleDown(event: MotionEvent, c: EditorController) {
        val index = 0
        val rejected = c.palmFilterEnabled && event.getSize(index) > palmThreshold
        val decision = when {
            rejected -> RoutingDecision.REJECT
            c.currentTool == Tool.HAND -> RoutingDecision.NAVIGATE
            else -> RoutingDecision.INK
        }
        report(event, index, decision, c)
        if (rejected) return
        if (c.currentTool == Tool.HAND) {
            startNavigation(event)
        } else {
            startDrawing(event, index, c)
        }
    }

    private fun handlePointerDown(event: MotionEvent, c: EditorController) {
        val index = event.actionIndex
        val size = event.getSize(index)
        val rejected = c.palmFilterEnabled && size > palmThreshold

        if (mode == Mode.DRAW) {
            val drawIndex = event.findPointerIndex(drawingPointerId)
            val drawSize = if (drawIndex >= 0) event.getSize(drawIndex) else 1f
            if (!rejected && size < drawSize * 0.65f) {
                cancelLiveStroke()
                startDrawing(event, index, c)
                report(event, index, RoutingDecision.INK, c)
            } else {
                cancelLiveStroke()
                startNavigation(event)
                report(event, index, RoutingDecision.NAVIGATE, c)
            }
            return
        }

        if (mode == Mode.IDLE) {
            if (rejected) {
                report(event, index, RoutingDecision.REJECT, c)
                return
            }
            var best = 0
            for (pointer in 0 until event.pointerCount) {
                if (event.getSize(pointer) < event.getSize(best)) best = pointer
            }
            if (c.palmFilterEnabled && event.getSize(best) > palmThreshold) {
                startNavigation(event)
                report(event, best, RoutingDecision.NAVIGATE, c)
            } else {
                startDrawing(event, best, c)
                report(event, best, RoutingDecision.INK, c)
            }
            return
        }

        navStarted = false
        lastNavSpan = 0f
        report(event, index, RoutingDecision.INERT, c)
    }

    private fun handleMove(event: MotionEvent, c: EditorController) {
        when (mode) {
            Mode.DRAW -> {
                val index = event.findPointerIndex(drawingPointerId)
                if (index < 0) return
                ribbon.pageRect(ribbon.activeIndex(), pageRect)
                for (history in 0 until event.historySize) {
                    addLivePoint(
                        event.getHistoricalX(index, history),
                        event.getHistoricalY(index, history),
                        event.getHistoricalPressure(index, history)
                    )
                }
                addLivePoint(event.getX(index), event.getY(index), event.getPressure(index))
                if (c.inputLogEnabled) {
                    val now = SystemClock.uptimeMillis()
                    if (now - lastMoveSampleAt > 8L) {
                        report(event, index, RoutingDecision.INK, c)
                        lastMoveSampleAt = now
                    }
                }
            }

            Mode.NAVIGATE -> {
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
                ribbon.panX += dx
                ribbon.scrollY -= dy
                if (event.pointerCount >= 2) {
                    val currentSpan = span(event)
                    if (lastNavSpan > 1f && currentSpan > 1f) {
                        applyZoom((zoom * (currentSpan / lastNavSpan)).coerceIn(1f, 4f))
                    }
                    lastNavSpan = currentSpan
                }
                lastNavX = cx
                lastNavY = cy
                ribbon.clamp()
                invalidate()
            }

            Mode.IDLE -> {
                if (c.inputLogEnabled) {
                    val now = SystemClock.uptimeMillis()
                    if (now - lastMoveSampleAt > 8L) {
                        for (pointer in 0 until event.pointerCount) {
                            report(event, pointer, RoutingDecision.INERT, c)
                        }
                        lastMoveSampleAt = now
                    }
                }
            }
        }
    }

    private fun handlePointerUp(event: MotionEvent, c: EditorController) {
        report(event, event.actionIndex, RoutingDecision.INERT, c)
        if (mode == Mode.DRAW && event.getPointerId(event.actionIndex) == drawingPointerId) {
            finishLiveStroke(c)
            return
        }
        if (mode == Mode.NAVIGATE && event.pointerCount - 1 < 2) {
            mode = Mode.IDLE
        }
    }

    private fun handleUp(event: MotionEvent, c: EditorController) {
        val index = event.actionIndex
        if (mode == Mode.DRAW) {
            report(event, index, RoutingDecision.INK, c)
            finishLiveStroke(c)
        } else {
            report(event, index, RoutingDecision.INERT, c)
            mode = Mode.IDLE
        }
    }

    private fun handleCancel() {
        cancelLiveStroke()
        mode = Mode.IDLE
        invalidate()
    }

    private fun startDrawing(event: MotionEvent, index: Int, c: EditorController) {
        if (c.pageAt(ribbon.activeIndex()) == null) return
        mode = Mode.DRAW
        drawingPointerId = event.getPointerId(index)
        livePoints.clear()
        liveBounds.setEmpty()
        ribbon.pageRect(ribbon.activeIndex(), pageRect)
        liveStyle = if (c.currentTool == Tool.HIGHLIGHTER) HIGHLIGHTER_STYLE else PEN_STYLE
        pendingInkStartMs = SystemClock.uptimeMillis()
        addLivePoint(event.getX(index), event.getY(index), event.getPressure(index))
    }

    private fun startNavigation(event: MotionEvent) {
        mode = Mode.NAVIGATE
        navStarted = false
        lastNavSpan = 0f
        lastNavX = centroidX(event)
        lastNavY = centroidY(event)
    }

    private fun addLivePoint(x: Float, y: Float, pressure: Float) {
        val width = pageRect.width()
        val height = pageRect.height()
        if (width <= 0f || height <= 0f) return
        val nx = ((x - pageRect.left) / width).coerceIn(0f, 1f)
        val ny = ((y - pageRect.top) / height).coerceIn(0f, 1f)
        val px = pageRect.left + nx * width
        val py = pageRect.top + ny * height
        val pad = (liveStyle.widthPt / 595f * width * 2f).coerceAtLeast(10f)

        if (livePoints.isEmpty()) {
            liveBounds.set(px, py, px, py)
            segmentRect.set(px - pad, py - pad, px + pad, py + pad)
        } else {
            liveBounds.left = min(liveBounds.left, px)
            liveBounds.top = min(liveBounds.top, py)
            liveBounds.right = max(liveBounds.right, px)
            liveBounds.bottom = max(liveBounds.bottom, py)
            segmentRect.set(
                min(prevLiveX, px) - pad,
                min(prevLiveY, py) - pad,
                max(prevLiveX, px) + pad,
                max(prevLiveY, py) + pad
            )
        }
        prevLiveX = px
        prevLiveY = py
        livePoints.add(StrokePoint(nx, ny, pressure.coerceIn(0.05f, 1f)))
        invalidate(
            segmentRect.left.toInt(),
            segmentRect.top.toInt(),
            segmentRect.right.toInt(),
            segmentRect.bottom.toInt()
        )
    }

    private fun finishLiveStroke(c: EditorController) {
        if (livePoints.isEmpty()) {
            resetDrawing()
            return
        }
        val page = c.pageAt(ribbon.activeIndex())
        if (page == null) {
            resetDrawing()
            return
        }
        val points = ArrayList(livePoints)
        val start = System.nanoTime()
        val stroke = c.createStroke(page.id, c.activeLayerIndex, liveStyle, points)
        c.onStrokeFinished(stroke)
        appendToFullCache(stroke, c)
        val m = metrics
        if (m != null) {
            m.recordCommit((System.nanoTime() - start) / 1_000_000f)
            m.committedStrokes++
        }
        invalidateLiveBounds()
        resetDrawing()
    }

    private fun appendToFullCache(stroke: Stroke, c: EditorController) {
        val key = currentFullKey ?: return
        if (key.pageId != stroke.pageId || key.activeLayer != stroke.layerIndex) return
        val cache = cacheStore.get(key) ?: return
        val bitmap = cache.active ?: return
        val alpha = (((c.layers.getOrNull(stroke.layerIndex)?.opacity ?: 1f) * 255f).toInt()).coerceIn(0, 255)
        ink.drawSingle(Canvas(bitmap), stroke, bitmap.width, bitmap.height, alpha)
    }

    private fun cancelLiveStroke() {
        if (livePoints.isEmpty() && mode != Mode.DRAW) return
        invalidateLiveBounds()
        resetDrawing()
    }

    private fun resetDrawing() {
        mode = Mode.IDLE
        drawingPointerId = -1
        livePoints.clear()
        liveBounds.setEmpty()
        pendingInkStartMs = 0L
    }

    private fun invalidateLiveBounds() {
        if (liveBounds.isEmpty) return
        val pad = (liveStyle.widthPt / 595f * pageRect.width()).coerceAtLeast(12f)
        invalidate(
            (liveBounds.left - pad).toInt(),
            (liveBounds.top - pad).toInt(),
            (liveBounds.right + pad).toInt(),
            (liveBounds.bottom + pad).toInt()
        )
    }

    private fun drawFullPage(canvas: Canvas, page: PageMetadata, c: EditorController) {
        val scale = if (zoom >= 1.5f) 2 else 1
        val key = PageCacheStore.CacheKey(
            page.id,
            scale,
            PageRenderCache.Mode.FULL,
            c.activeLayerIndex,
            c.layers.size
        )
        var cache = cacheStore.get(key)
        if (cache == null) {
            cache = buildFull(page, c, scale)
            if (cache == null) {
                cacheStore.clear()
                currentFullKey = null
                cache = buildFull(page, c, scale)
            }
            if (cache != null) {
                cacheStore.put(key, cache)
            } else {
                val m = metrics
                if (m != null) m.cacheMisses++
            }
        }
        if (cache != null) {
            currentFullKey = key
        } else {
            currentFullKey = null
        }
        if (cache != null && cache.mode == PageRenderCache.Mode.FULL) {
            cache.below?.let { canvas.drawBitmap(it, null, pageRect, bitmapPaint) }
            cache.active?.let { canvas.drawBitmap(it, null, pageRect, bitmapPaint) }
            cache.above?.let { canvas.drawBitmap(it, null, pageRect, bitmapPaint) }
        } else {
            drawPlaceholder(canvas)
        }
    }

    private fun drawFlatPage(canvas: Canvas, page: PageMetadata, c: EditorController) {
        val key = PageCacheStore.CacheKey(
            page.id,
            1,
            PageRenderCache.Mode.FLAT,
            -1,
            c.layers.size
        )
        var cache = cacheStore.get(key)
        if (cache == null) {
            cache = buildFlat(page, c)
            if (cache == null) {
                cacheStore.clear()
                currentFullKey = null
                cache = buildFlat(page, c)
            }
            if (cache != null) {
                cacheStore.put(key, cache)
            } else {
                val m = metrics
                if (m != null) m.cacheMisses++
            }
        }
        val bitmap = cache?.flat
        if (bitmap != null) {
            canvas.drawBitmap(bitmap, null, pageRect, bitmapPaint)
        } else {
            drawPlaceholder(canvas)
        }
    }

    private fun buildFull(page: PageMetadata, c: EditorController, scale: Int): PageRenderCache? {
        val start = System.nanoTime()
        val width = (SpikeConfig.BASE_PAGE_WIDTH * scale).toInt()
        val height = (SpikeConfig.BASE_PAGE_HEIGHT * scale).toInt()
        val cache = PageRenderCache.createFull(page.id, scale, width, height, budget) ?: return null
        val strokes = c.strokesFor(page.id)
        val layers = c.layers

        val below = cache.below!!
        below.eraseColor(PAPER_COLOR)
        val belowCanvas = Canvas(below)
        drawTemplate(belowCanvas, page.template, width, height, scale)
        drawLayers(belowCanvas, strokes, 0, c.activeLayerIndex, layers, width, height)

        cache.active!!.eraseColor(Color.TRANSPARENT)
        drawLayers(Canvas(cache.active!!), strokes, c.activeLayerIndex, c.activeLayerIndex + 1, layers, width, height)

        cache.above!!.eraseColor(Color.TRANSPARENT)
        drawLayers(Canvas(cache.above!!), strokes, c.activeLayerIndex + 1, layers.size, layers, width, height)

        val m = metrics
        if (m != null) m.recordRebuild((System.nanoTime() - start) / 1_000_000f)
        return cache
    }

    private fun buildFlat(page: PageMetadata, c: EditorController): PageRenderCache? {
        val start = System.nanoTime()
        val width = SpikeConfig.BASE_PAGE_WIDTH.toInt()
        val height = SpikeConfig.BASE_PAGE_HEIGHT.toInt()
        val cache = PageRenderCache.createFlat(page.id, 1, width, height, budget) ?: return null
        val bitmap = cache.flat!!
        bitmap.eraseColor(PAPER_COLOR)
        val canvas = Canvas(bitmap)
        drawTemplate(canvas, page.template, width, height, 1)
        drawLayers(canvas, c.strokesFor(page.id), 0, c.layers.size, c.layers, width, height)
        val m = metrics
        if (m != null) m.recordRebuild((System.nanoTime() - start) / 1_000_000f)
        return cache
    }

    private fun drawLayers(
        canvas: Canvas,
        strokes: List<Stroke>,
        fromLayer: Int,
        toLayerExclusive: Int,
        layers: List<LayerInfo>,
        width: Int,
        height: Int
    ) {
        for (layerIndex in fromLayer until toLayerExclusive) {
            if (layerIndex < 0 || layerIndex >= layers.size) continue
            val layer = layers[layerIndex]
            if (!layer.visible) continue
            val alpha = (layer.opacity.coerceIn(0f, 1f) * 255f).toInt()
            val layerStrokes = ArrayList<Stroke>()
            for (stroke in strokes) {
                if (stroke.layerIndex == layerIndex) layerStrokes.add(stroke)
            }
            if (layerStrokes.isNotEmpty()) {
                ink.drawStrokes(canvas, layerStrokes, width, height, alpha)
            }
        }
    }

    private fun drawTemplate(canvas: Canvas, template: PageTemplate, width: Int, height: Int, scale: Int) {
        templatePaint.strokeWidth = 1.2f * scale
        when (template) {
            PageTemplate.PLAIN -> Unit
            PageTemplate.RULED -> {
                val spacing = height * 0.05f
                var y = height * 0.08f
                while (y < height * 0.96f) {
                    canvas.drawLine(width * 0.08f, y, width * 0.92f, y, templatePaint)
                    y += spacing
                }
            }

            PageTemplate.GRID -> {
                val spacing = width * 0.075f
                var x = width * 0.08f
                while (x < width * 0.92f) {
                    canvas.drawLine(x, height * 0.06f, x, height * 0.94f, templatePaint)
                    x += spacing
                }
                var y = height * 0.06f
                while (y < height * 0.94f) {
                    canvas.drawLine(width * 0.08f, y, width * 0.92f, y, templatePaint)
                    y += spacing
                }
            }
        }
    }

    private fun drawPageNumber(canvas: Canvas, index: Int) {
        if (index < 0 || index >= pageLabels.size) return
        canvas.drawText(
            pageLabels[index],
            pageRect.centerX(),
            pageRect.bottom - 10f * resources.displayMetrics.density,
            pageNumberPaint
        )
    }

    private fun drawPlaceholder(canvas: Canvas) {
        canvas.drawRect(pageRect, placeholderFill)
        canvas.drawText(
            "cache?",
            pageRect.centerX(),
            pageRect.centerY(),
            placeholderPaint
        )
    }

    private fun rebuildLabels() {
        val count = controller?.pageCount ?: 0
        pageLabels = Array(count + 1) { (it + 1).toString() }
    }

    private fun report(
        event: MotionEvent,
        index: Int,
        decision: RoutingDecision,
        c: EditorController
    ) {
        if (index < 0 || index >= event.pointerCount) return
        c.onContactSample(
            ContactSample(
                eventTimeMs = event.eventTime,
                action = event.actionMasked,
                actionName = actionName(event.actionMasked),
                pointerId = event.getPointerId(index),
                order = index,
                size = event.getSize(index),
                major = event.getTouchMajor(index),
                minor = event.getTouchMinor(index),
                pressure = event.getPressure(index),
                toolType = event.getToolType(index),
                x = event.getX(index),
                y = event.getY(index),
                pointerCount = event.pointerCount,
                decision = decision,
                palmFilterOn = c.palmFilterEnabled
            )
        )
    }

    private fun actionName(action: Int): String = when (action) {
        MotionEvent.ACTION_DOWN -> "DOWN"
        MotionEvent.ACTION_UP -> "UP"
        MotionEvent.ACTION_MOVE -> "MOVE"
        MotionEvent.ACTION_CANCEL -> "CANCEL"
        MotionEvent.ACTION_POINTER_DOWN -> "POINTER_DOWN"
        MotionEvent.ACTION_POINTER_UP -> "POINTER_UP"
        else -> "OTHER"
    }

    private fun centroidX(event: MotionEvent): Float {
        if (event.pointerCount == 0) return 0f
        var sum = 0f
        for (index in 0 until event.pointerCount) sum += event.getX(index)
        return sum / event.pointerCount
    }

    private fun centroidY(event: MotionEvent): Float {
        if (event.pointerCount == 0) return 0f
        var sum = 0f
        for (index in 0 until event.pointerCount) sum += event.getY(index)
        return sum / event.pointerCount
    }

    private fun span(event: MotionEvent): Float {
        if (event.pointerCount < 2) return 0f
        val dx = event.getX(0) - event.getX(1)
        val dy = event.getY(0) - event.getY(1)
        return kotlin.math.sqrt(dx * dx + dy * dy)
    }

    private fun applyZoom(value: Float) {
        if (abs(value - zoom) < 0.001f) return
        zoom = value.coerceIn(1f, 4f)
        ribbon.zoom = zoom
        if (zoom <= 1.01f) ribbon.panX = 0f
        ribbon.clamp()
    }

    private fun isSampling(): Boolean {
        return mode == Mode.DRAW || mode == Mode.NAVIGATE || autoWriteActive || autoScrollActive
    }

    private fun fillPool(
        targetBytes: Long,
        priority: BitmapBudget.Priority,
        out: MutableList<Bitmap>,
        dummy: LongArray
    ): Boolean {
        var remaining = targetBytes
        val sides = intArrayOf(1024, 512, 256, 128, 64)
        for (side in sides) {
            val chunkBytes = side.toLong() * side.toLong() * 4L
            while (remaining >= chunkBytes) {
                val bitmap = budget.allocateBitmap(side, side, priority) ?: return false
                out.add(bitmap)
                remaining -= chunkBytes
            }
        }
        if (remaining > 0L) {
            if (!budget.tryReserve(remaining.toInt(), priority)) return false
            dummy[0] = remaining
        }
        return true
    }

    private val autoWriteRunnable = object : Runnable {
        override fun run() {
            if (!autoWriteActive) return
            val c = controller
            if (c == null) {
                autoWriteActive = false
                return
            }
            val now = SystemClock.uptimeMillis()
            if (now >= autoWriteEndAt) {
                completeAutoWrite(c)
                return
            }
            if (mode != Mode.DRAW || now - autoWriteStrokeStart >= 900L) {
                if (mode == Mode.DRAW) finishLiveStroke(c)
                startSyntheticStroke(c)
                autoWriteStrokeStart = now
            }
            val t = ((now - autoWriteStrokeStart) / 900f).coerceIn(0f, 1f)
            val nx = 0.08f + 0.84f * t
            val ny = 0.30f + 0.16f * sin(t * 6.28318f) + 0.05f * sin(t * 31.4159f)
            addSyntheticPoint(nx, ny)
            postOnAnimation(this)
        }
    }

    private fun startSyntheticStroke(c: EditorController) {
        if (c.pageAt(ribbon.activeIndex()) == null) return
        mode = Mode.DRAW
        drawingPointerId = -99
        livePoints.clear()
        liveBounds.setEmpty()
        ribbon.pageRect(ribbon.activeIndex(), pageRect)
        liveStyle = PEN_STYLE
        pendingInkStartMs = SystemClock.uptimeMillis()
        addLivePoint(
            pageRect.left + 0.08f * pageRect.width(),
            pageRect.top + 0.30f * pageRect.height(),
            0.6f
        )
    }

    private fun addSyntheticPoint(nx: Float, ny: Float) {
        ribbon.pageRect(ribbon.activeIndex(), pageRect)
        addLivePoint(
            pageRect.left + nx * pageRect.width(),
            pageRect.top + ny * pageRect.height(),
            0.6f
        )
    }

    private fun completeAutoWrite(c: EditorController) {
        if (mode == Mode.DRAW) finishLiveStroke(c)
        autoWriteActive = false
        val m = metrics
        val count = (m?.committedStrokes ?: 0L) - autoWriteStrokesAtStart
        val label = "auto-write finished: $count strokes"
        if (m != null) m.autoWriteLabel = label
        onAutoWriteComplete?.invoke(label)
        invalidate()
    }

    private val autoScrollRunnable = object : Runnable {
        override fun run() {
            if (!autoScrollActive) return
            val elapsed = SystemClock.uptimeMillis() - autoScrollStartAt
            val t = (elapsed.toFloat() / autoScrollDurationMs).coerceIn(0f, 1f)
            ribbon.scrollY = autoScrollFrom + (autoScrollTo - autoScrollFrom) * t
            ribbon.clamp()
            invalidate()
            if (t < 1f) {
                postOnAnimation(this)
            } else {
                autoScrollActive = false
            }
        }
    }

    private companion object {
        val BACKGROUND_COLOR = 0xFF202124.toInt()
        val PAPER_COLOR = 0xFFFFFBF0.toInt()
        val TEMPLATE_COLOR = 0x336F8FB8
        val BORDER_COLOR = 0x55000000
        val PEN_STYLE = StrokeStyle(StrokeKind.PEN, 0xFF1A1A24.toInt(), 2.2f)
        val HIGHLIGHTER_STYLE = StrokeStyle(StrokeKind.HIGHLIGHTER, 0x66F7D154, 14f)
    }
}
