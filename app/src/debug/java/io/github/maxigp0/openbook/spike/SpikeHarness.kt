package io.github.maxigp0.openbook.spike

import android.graphics.RectF
import android.util.Log
import java.util.Random

/**
 * Synthetic 10,000-stroke, 100-page, five-layer document used by the Phase 0A
 * render and input harness. No PDFs, database or production UI take part.
 */
class SpikeHarness : EditorController {
    private val pageList = ArrayList<PageMetadata>(SpikeConfig.PAGE_COUNT + 16)
    private val strokesByPage = HashMap<PageId, MutableList<Stroke>>(SpikeConfig.PAGE_COUNT + 16)
    private val allLayers = List(SpikeConfig.LAYER_COUNT) { LayerInfo(it, "Capa ${it + 1}") }
    private var random = Random(42L)
    private var nextStrokeId = 1L

    private var layerLimitValue = SpikeConfig.LAYER_COUNT
    var layerLimit: Int
        get() = layerLimitValue
        set(value) {
            layerLimitValue = value.coerceIn(1, SpikeConfig.LAYER_COUNT)
            revision++
        }

    var tool = Tool.PEN
    override var palmFilterEnabled = true
        private set
    private var inputLogValue = false

    var revision = 0L
        private set

    var acceptedContacts = 0L
        private set
    var rejectedContacts = 0L
        private set
    var navigateContacts = 0L
        private set
    var lastSample: ContactSample? = null
        private set

    override val pageCount: Int
        get() = pageList.size
    override val pageSize: PageSize = PageSize.A4
    override val layers: List<LayerInfo>
        get() = allLayers.subList(0, layerLimitValue)
    override val activeLayerIndex: Int = 2
    override val currentTool: Tool
        get() = tool
    override val inputLogEnabled: Boolean
        get() = inputLogValue

    init {
        regenerate(42L)
    }

    fun regenerate(seed: Long) {
        pageList.clear()
        strokesByPage.clear()
        random = Random(seed)
        nextStrokeId = 1L
        for (pageIndex in 0 until SpikeConfig.PAGE_COUNT) {
            val id = pageId(pageIndex)
            val template = PageTemplate.entries[pageIndex % PageTemplate.entries.size]
            pageList.add(PageMetadata(id, pageIndex, template, PageSize.A4))
            val strokes = ArrayList<Stroke>(SpikeConfig.STROKES_PER_PAGE)
            for (strokeIndex in 0 until SpikeConfig.STROKES_PER_PAGE) {
                strokes.add(generateStroke(id, strokeIndex))
            }
            strokesByPage[id] = strokes
        }
        revision++
    }

    fun appendPage(): Int {
        val index = pageList.size
        val id = pageId(index)
        val page = PageMetadata(id, index, PageTemplate.entries[index % PageTemplate.entries.size], PageSize.A4)
        pageList.add(page)
        strokesByPage[id] = ArrayList()
        revision++
        return index
    }

    fun setPalmFilter(enabled: Boolean) {
        palmFilterEnabled = enabled
    }

    fun setInputLog(enabled: Boolean) {
        inputLogValue = enabled
        if (enabled) Log.i(TAG_INPUT, SpikeConfig.INPUT_HEADER)
    }

    fun totalStrokeCount(): Int {
        var count = 0
        for (list in strokesByPage.values) count += list.size
        return count
    }

    override fun pageAt(index: Int): PageMetadata? = pageList.getOrNull(index)

    override fun strokesFor(pageId: PageId): List<Stroke> = strokesByPage[pageId] ?: emptyList()

    override fun createStroke(
        pageId: PageId,
        layerIndex: Int,
        style: StrokeStyle,
        points: List<StrokePoint>
    ): Stroke {
        val bounds = RectF()
        if (points.isNotEmpty()) {
            var minX = 1f
            var minY = 1f
            var maxX = 0f
            var maxY = 0f
            for (point in points) {
                if (point.x < minX) minX = point.x
                if (point.y < minY) minY = point.y
                if (point.x > maxX) maxX = point.x
                if (point.y > maxY) maxY = point.y
            }
            bounds.set(minX, minY, maxX, maxY)
        }
        return Stroke(
            id = nextStrokeId++,
            pageId = pageId,
            layerIndex = layerIndex,
            style = style,
            points = points,
            bounds = bounds
        )
    }

    override fun onStrokeFinished(stroke: Stroke) {
        strokesByPage.getOrPut(stroke.pageId) { ArrayList() }.add(stroke)
        revision++
    }

    override fun onContactSample(sample: ContactSample) {
        lastSample = sample
        when (sample.decision) {
            RoutingDecision.INK -> acceptedContacts++
            RoutingDecision.REJECT -> rejectedContacts++
            RoutingDecision.NAVIGATE -> navigateContacts++
            RoutingDecision.INERT -> Unit
        }
        if (inputLogValue) {
            Log.i(TAG_INPUT, sample.toCsv())
        }
    }

    private fun generateStroke(pageId: PageId, strokeIndex: Int): Stroke {
        val kind = if (strokeIndex % 9 == 0) StrokeKind.HIGHLIGHTER else StrokeKind.PEN
        val style = if (kind == StrokeKind.HIGHLIGHTER) {
            StrokeStyle(StrokeKind.HIGHLIGHTER, HIGHLIGHTER_COLOR, 13f + (strokeIndex % 3))
        } else {
            StrokeStyle(kind, PEN_COLORS[strokeIndex % PEN_COLORS.size], 1.8f + (strokeIndex % 4) * 0.35f)
        }
        val points = ArrayList<StrokePoint>(16)
        var x = 0.08f + random.nextFloat() * 0.84f
        var y = 0.08f + random.nextFloat() * 0.84f
        val drift = (random.nextFloat() - 0.5f) * 0.04f
        for (pointIndex in 0 until 16) {
            points.add(
                StrokePoint(
                    x = x.coerceIn(0.02f, 0.98f),
                    y = y.coerceIn(0.02f, 0.98f),
                    pressure = 0.35f + random.nextFloat() * 0.6f
                )
            )
            x += drift + (random.nextFloat() - 0.5f) * 0.018f
            y += (random.nextFloat() - 0.15f) * 0.035f
        }
        return createStroke(pageId, strokeIndex % SpikeConfig.LAYER_COUNT, style, points)
    }

    private fun pageId(index: Int): PageId = String.format(java.util.Locale.US, "p%03d", index)

    private companion object {
        const val TAG_INPUT = "OpenBookSpikeInput"
        val PEN_COLORS = intArrayOf(
            0xFF1F2937.toInt(),
            0xFF1D4ED8.toInt(),
            0xFFB91C1C.toInt(),
            0xFF047857.toInt()
        )
        val HIGHLIGHTER_COLOR = 0x66F7D154
    }
}
