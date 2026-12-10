package io.github.maxigp0.openbook.ui.editor

import io.github.maxigp0.openbook.domain.command.Command
import io.github.maxigp0.openbook.domain.model.LayerId
import io.github.maxigp0.openbook.domain.model.NotebookDocument
import io.github.maxigp0.openbook.domain.model.PageId
import io.github.maxigp0.openbook.domain.model.Point
import io.github.maxigp0.openbook.domain.model.Selection
import io.github.maxigp0.openbook.domain.model.StrokeElement
import io.github.maxigp0.openbook.domain.model.StrokeStyle
import io.github.maxigp0.openbook.domain.model.Tool
import io.github.maxigp0.openbook.render.EditorController
import io.github.maxigp0.openbook.render.PageCanvasView
import io.github.maxigp0.openbook.render.PageRenderData
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * Bridges the custom canvas to the editor state holder. The canvas owns its
 * bitmap caches; this controller only resolves data and forwards mutations.
 */
class EditorControllerImpl(private val viewModel: EditorViewModel) : EditorController {
    private val mutableSelection = MutableStateFlow(Selection())
    override val selection: StateFlow<Selection> = mutableSelection

    private var view: PageCanvasView? = null

    override val document: NotebookDocument? get() = viewModel.state.value.document
    override val activePageId: PageId? get() = viewModel.state.value.activePage?.id
    override val activeLayerId: LayerId? get() = viewModel.state.value.activeLayerId
    override val tool: Tool get() = viewModel.state.value.tool
    override val inkColor: Int get() = viewModel.state.value.inkColor
    override val palmFilterEnabled: Boolean get() = viewModel.state.value.palmFilterEnabled
    override val stylusCalibration: io.github.maxigp0.openbook.domain.model.StylusCalibration?
        get() = viewModel.state.value.stylusCalibration

    fun attach(view: PageCanvasView) {
        this.view = view
        if (view.controller !== this) view.setController(this)
    }

    fun detach() {
        view = null
    }

    fun refreshView() {
        view?.refresh()
    }

    override fun setDocument(document: NotebookDocument) = Unit

    override fun setTool(tool: Tool) {
        viewModel.setTool(tool)
    }

    override fun setActiveLayer(layerId: LayerId) {
        viewModel.setActiveLayer(layerId)
        refreshView()
    }

    override fun requestPage(pageId: PageId) {
        viewModel.requestPage(pageId)
        viewModel.state.value.pages.indexOfFirst { it.id == pageId }
            .takeIf { it >= 0 }
            ?.let { view?.scrollToPage(it) }
    }

    override suspend fun submit(command: Command): Result<Unit> = viewModel.submit(command)

    override fun pageData(pageId: PageId): PageRenderData? = viewModel.pageData(pageId)

    override fun erase(pageId: PageId, points: List<Point>, radiusPt: Float): Int =
        viewModel.erase(pageId, points, radiusPt)

    override fun commitStroke(
        pageId: PageId,
        layerId: LayerId,
        points: List<Point>,
        style: StrokeStyle
    ): StrokeElement = viewModel.createStroke(pageId, layerId, points, style)
}
