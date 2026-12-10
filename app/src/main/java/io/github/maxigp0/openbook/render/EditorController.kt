package io.github.maxigp0.openbook.render

import android.graphics.Bitmap
import io.github.maxigp0.openbook.domain.command.Command
import io.github.maxigp0.openbook.domain.model.AssetHash
import io.github.maxigp0.openbook.domain.model.Element
import io.github.maxigp0.openbook.domain.model.Layer
import io.github.maxigp0.openbook.domain.model.LayerId
import io.github.maxigp0.openbook.domain.model.NotebookDocument
import io.github.maxigp0.openbook.domain.model.Page
import io.github.maxigp0.openbook.domain.model.PageId
import io.github.maxigp0.openbook.domain.model.PageSize
import io.github.maxigp0.openbook.domain.model.Point
import io.github.maxigp0.openbook.domain.model.Selection
import io.github.maxigp0.openbook.domain.model.StrokeElement
import io.github.maxigp0.openbook.domain.model.StrokeStyle
import io.github.maxigp0.openbook.domain.model.Tool
import kotlinx.coroutines.flow.StateFlow

data class PageRenderData(
    val page: Page,
    val pageSize: PageSize,
    val layers: List<Layer>,
    val elements: List<Element>,
    val background: Bitmap? = null,
    val imageBitmaps: Map<AssetHash, Bitmap> = emptyMap(),
    val version: Long = 0L
)

/**
 * Canonical boundary between PageCanvasView and the editor/ViewModel. The
 * production implementation lives in ui/editor (Phase 6); Phase 5 uses fakes
 * for render/input tests.
 */
interface EditorController {
    val selection: StateFlow<Selection>
    val document: NotebookDocument?
    val activePageId: PageId?
    val activeLayerId: LayerId?
    val tool: Tool
    /** Ink colour used by the pen and highlighter tools. */
    val inkColor: Int get() = 0xFF1A1A24.toInt()
    val palmFilterEnabled: Boolean
    val stylusCalibration: io.github.maxigp0.openbook.domain.model.StylusCalibration?

    fun setDocument(document: NotebookDocument)
    fun setTool(tool: Tool)
    fun setActiveLayer(layerId: LayerId)
    fun requestPage(pageId: PageId)
    suspend fun submit(command: Command): Result<Unit>

    fun pageData(pageId: PageId): PageRenderData?
    fun erase(pageId: PageId, points: List<Point>, radiusPt: Float): Int
    fun commitStroke(
        pageId: PageId,
        layerId: LayerId,
        points: List<Point>,
        style: StrokeStyle
    ): StrokeElement
}
