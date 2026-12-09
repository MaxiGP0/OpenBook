package io.github.maxigp0.openbook.spike

import android.graphics.RectF

/**
 * Local, throwaway stand-ins for the production domain types. Phase 0A must
 * compile and run without the real domain/data/UI layers; Phase 2/5 replaces
 * these with the canonical contracts from the design document.
 */

typealias PageId = String

enum class PageTemplate { PLAIN, RULED, GRID }

enum class StrokeKind { PEN, HIGHLIGHTER }

enum class Tool { PEN, HIGHLIGHTER, HAND }

enum class RoutingDecision { INK, REJECT, NAVIGATE, INERT }

data class PageSize(val widthPt: Float, val heightPt: Float) {
    companion object {
        val A4 = PageSize(595f, 842f)
    }
}

data class StrokeStyle(
    val kind: StrokeKind,
    val color: Int,
    val widthPt: Float
)

data class StrokePoint(
    val x: Float,
    val y: Float,
    val pressure: Float
)

data class Stroke(
    val id: Long,
    val pageId: PageId,
    val layerIndex: Int,
    val style: StrokeStyle,
    val points: List<StrokePoint>,
    val bounds: RectF
)

data class LayerInfo(
    val index: Int,
    val name: String,
    val visible: Boolean = true,
    val opacity: Float = 1f
)

data class PageMetadata(
    val id: PageId,
    val index: Int,
    val template: PageTemplate,
    val size: PageSize
)

data class ContactSample(
    val eventTimeMs: Long,
    val action: Int,
    val actionName: String,
    val pointerId: Int,
    val order: Int,
    val size: Float,
    val major: Float,
    val minor: Float,
    val pressure: Float,
    val toolType: Int,
    val x: Float,
    val y: Float,
    val pointerCount: Int,
    val decision: RoutingDecision,
    val palmFilterOn: Boolean
) {
    fun toCsv(): String = buildString(160) {
        append("INPUT,")
        append(eventTimeMs).append(',')
        append(actionName).append(',')
        append(pointerId).append(',')
        append(order).append(',')
        append(fmt(size)).append(',')
        append(fmt(major)).append(',')
        append(fmt(minor)).append(',')
        append(fmt(pressure)).append(',')
        append(toolType).append(',')
        append(fmt(x)).append(',')
        append(fmt(y)).append(',')
        append(pointerCount).append(',')
        append(decision.name).append(',')
        append(if (palmFilterOn) 1 else 0)
    }

    private fun fmt(value: Float): String = String.format(java.util.Locale.US, "%.4f", value)
}

interface EditorController {
    val pageCount: Int
    val pageSize: PageSize
    val layers: List<LayerInfo>
    val activeLayerIndex: Int
    val currentTool: Tool
    val palmFilterEnabled: Boolean
    val inputLogEnabled: Boolean

    fun pageAt(index: Int): PageMetadata?
    fun strokesFor(pageId: PageId): List<Stroke>
    fun createStroke(
        pageId: PageId,
        layerIndex: Int,
        style: StrokeStyle,
        points: List<StrokePoint>
    ): Stroke

    fun onStrokeFinished(stroke: Stroke)
    fun onContactSample(sample: ContactSample)
}

object SpikeConfig {
    const val BASE_PAGE_WIDTH = 800f
    const val A4_ASPECT = 842f / 595f
    const val BASE_PAGE_HEIGHT = BASE_PAGE_WIDTH * A4_ASPECT

    const val PAGE_COUNT = 100
    const val STROKES_PER_PAGE = 100
    const val LAYER_COUNT = 5

    const val CONTENT_BUDGET_BYTES = 72L * 1024 * 1024
    const val TRANSIENT_BUDGET_BYTES = 20L * 1024 * 1024

    const val INPUT_HEADER =
        "INPUT_HEADER,ts,action,pointerId,order,size,major,minor,pressure,toolType,x,y,pointerCount,decision,palmFilter"
}
