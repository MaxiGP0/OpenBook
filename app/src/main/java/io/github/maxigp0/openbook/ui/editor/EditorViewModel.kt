package io.github.maxigp0.openbook.ui.editor

import io.github.maxigp0.openbook.AppContainer
import io.github.maxigp0.openbook.R
import io.github.maxigp0.openbook.data.db.ElementDao
import io.github.maxigp0.openbook.data.db.LayerDao
import io.github.maxigp0.openbook.data.db.PageDao
import io.github.maxigp0.openbook.domain.command.CompositeCommand
import io.github.maxigp0.openbook.domain.command.DeletePage
import io.github.maxigp0.openbook.domain.command.InsertLayer
import io.github.maxigp0.openbook.domain.command.InsertPage
import io.github.maxigp0.openbook.domain.command.ReorderPages
import io.github.maxigp0.openbook.domain.command.SaveState
import io.github.maxigp0.openbook.domain.model.Element
import io.github.maxigp0.openbook.domain.model.ElementId
import io.github.maxigp0.openbook.domain.model.Layer
import io.github.maxigp0.openbook.domain.model.LayerId
import io.github.maxigp0.openbook.domain.model.Notebook
import io.github.maxigp0.openbook.domain.model.NotebookDocument
import io.github.maxigp0.openbook.domain.model.NotebookId
import io.github.maxigp0.openbook.domain.model.Page
import io.github.maxigp0.openbook.domain.model.PageId
import io.github.maxigp0.openbook.domain.model.PaperTemplate
import io.github.maxigp0.openbook.domain.model.Point
import io.github.maxigp0.openbook.domain.model.SentinelPage
import io.github.maxigp0.openbook.domain.model.StrokeElement
import io.github.maxigp0.openbook.domain.model.StrokeStyle
import io.github.maxigp0.openbook.domain.model.Tool
import io.github.maxigp0.openbook.domain.model.Transform
import io.github.maxigp0.openbook.render.PageRenderData
import java.util.UUID
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class EditorUiState(
    val loading: Boolean = true,
    val notebook: Notebook? = null,
    val pages: List<Page> = emptyList(),
    val layers: Map<PageId, List<Layer>> = emptyMap(),
    val elements: Map<PageId, List<Element>> = emptyMap(),
    val activePageIndex: Int = 0,
    val activeLayerId: LayerId? = null,
    val tool: Tool = Tool.PEN,
    val inkColor: Int = 0xFF1A1A24.toInt(),
    val stylusCalibration: io.github.maxigp0.openbook.domain.model.StylusCalibration? = null,
    val palmFilterEnabled: Boolean = true,
    val saveState: SaveState = SaveState.Saved,    val canUndo: Boolean = false,
    val canRedo: Boolean = false,
    val cacheEpoch: Int = 0,
    val exporting: Boolean = false,
    val exportPath: String? = null,
    val exportMime: String = "",
    val exportMessage: String? = null,
    val error: String? = null
) {
    val activePage: Page? get() = pages.getOrNull(activePageIndex)

    val activeLayers: List<Layer> get() = activePage?.let { layers[it.id] }.orEmpty()

    val document: NotebookDocument?
        get() = notebook?.let { book ->
            NotebookDocument(
                notebook = book,
                pages = pages.associateBy { it.id },
                pageOrder = pages.map { it.id },
                sentinel = null
            )
        }
}

class EditorViewModel(private val container: AppContainer) {
    private val scope = CoroutineScope(SupervisorJob() + container.dispatchers.main)
    private val mutableState = MutableStateFlow(EditorUiState())
    val state: StateFlow<EditorUiState> = mutableState.asStateFlow()
    private var elementVersions = mutableMapOf<PageId, Long>()
    private val addingPage = java.util.concurrent.atomic.AtomicBoolean(false)

    init {
        scope.launch(container.dispatchers.io) {
            container.commandExecutor.state.collect { save ->
                mutableState.update {
                    it.copy(
                        saveState = save,
                        canUndo = container.commandExecutor.canUndo,
                        canRedo = container.commandExecutor.canRedo
                    )
                }
            }
        }
    }

    fun openNotebook(id: NotebookId) {
        scope.launch(container.dispatchers.io) {
            mutableState.update { it.copy(loading = true, error = null) }
            val notebook = container.notebookPort.notebook(id)
            if (notebook == null) {
                mutableState.update { it.copy(loading = false, error = container.context.getString(R.string.error_notebook_missing)) }
                return@launch
            }
            var pages = container.notebookPort.let { PageDao(container.database.writableDatabase).all(id) }
            if (pages.isEmpty()) {
                createInitialPage(notebook).onFailure {
                    mutableState.update { state ->
                        state.copy(loading = false, error = it.message ?: container.context.getString(R.string.error_create_page))
                    }
                    return@launch
                }
                pages = PageDao(container.database.writableDatabase).all(id)
            }
            val loaded = load(notebook, pages)
            val settings = runCatching { container.settingsRepository.load() }.getOrNull()
            mutableState.value = loaded.copy(
                loading = false,
                activePageIndex = 0,
                stylusCalibration = settings?.stylusCalibration?.takeIf {
                    it.coordinateSpace ==
                        io.github.maxigp0.openbook.domain.model.StylusCalibration.CONTENT_SPACE &&
                        it.orientation == container.context.resources.configuration.orientation
                },
                palmFilterEnabled = settings?.palmFilterEnabled ?: true
            )
            pickActiveLayer(0)
        }
    }

    fun pageData(pageId: PageId): PageRenderData? {
        val state = mutableState.value
        val notebook = state.notebook ?: return null
        val page = state.pages.firstOrNull { it.id == pageId } ?: return null
        return PageRenderData(
            page = page,
            pageSize = notebook.pageSize,
            layers = state.layers[pageId].orEmpty(),
            elements = state.elements[pageId].orEmpty(),
            background = null,
            version = elementVersions[pageId] ?: 0L
        )
    }

    fun setTool(tool: Tool) {
        mutableState.update { it.copy(tool = tool) }
    }

    fun setInkColor(color: Int) {
        mutableState.update { it.copy(inkColor = color) }
    }

    fun setActiveLayer(layerId: LayerId) {
        mutableState.update { it.copy(activeLayerId = layerId) }
    }

    fun onPageChanged(index: Int) {
        if (index == mutableState.value.activePageIndex) return
        mutableState.update { it.copy(activePageIndex = index) }
        pickActiveLayer(index)
    }

    fun requestPage(pageId: PageId) {
        val index = mutableState.value.pages.indexOfFirst { it.id == pageId }
        if (index >= 0) {
            mutableState.update { it.copy(activePageIndex = index) }
            pickActiveLayer(index)
        }
    }

    private fun pickActiveLayer(index: Int) {
        val page = mutableState.value.pages.getOrNull(index) ?: return
        val layers = mutableState.value.layers[page.id].orEmpty()
        val current = mutableState.value.activeLayerId
        val active = layers.firstOrNull { it.id == current }?.id ?: layers.lastOrNull()?.id
        mutableState.update { it.copy(activeLayerId = active) }
    }

    fun createStroke(
        pageId: PageId,
        layerId: LayerId,
        points: List<Point>,
        style: StrokeStyle
    ): StrokeElement {
        val now = System.currentTimeMillis()
        val current = mutableState.value.elements[pageId].orEmpty()
        val position = current
            .filter { it.layerId == layerId }
            .maxOfOrNull { it.position }
            ?.plus(1) ?: 0
        val element = StrokeElement(
            id = ElementId(UUID.randomUUID().toString()),
            pageId = pageId,
            layerId = layerId,
            position = position,
            style = style,
            transform = Transform.IDENTITY,
            points = points,
            createdAt = now,
            updatedAt = now
        )
        mutableState.update { state ->
            state.copy(elements = state.elements + (pageId to (state.elements[pageId].orEmpty() + element)))
        }
        scope.launch(container.dispatchers.io) {
            val result = container.commandExecutor.submitStroke(element)
            if (result.isFailure) {
                mutableState.update { state ->
                    state.copy(
                        error = result.exceptionOrNull()?.message ?: container.context.getString(R.string.error_stroke_save),
                        elements = state.elements + (
                            pageId to state.elements[pageId].orEmpty().filterNot { it.id == element.id }
                            )
                    )
                }
                elementVersions[pageId] = (elementVersions[pageId] ?: 0) + 1
                mutableState.update { it.copy(cacheEpoch = it.cacheEpoch + 1) }
            } else {
                mutableState.update {
                    it.copy(canUndo = container.commandExecutor.canUndo, canRedo = container.commandExecutor.canRedo)
                }
                container.counters.strokesConfirmed.incrementAndGet()
            }
        }
        return element
    }

    suspend fun submit(command: io.github.maxigp0.openbook.domain.command.Command): Result<Unit> {
        val result = container.commandExecutor.submit(command)
        if (result.isSuccess) reloadFromDatabase()
        return result
    }

    fun addText(pageId: PageId, text: String) {
        if (text.isBlank()) return
        val state = mutableState.value
        val notebook = state.notebook ?: return
        val page = state.pages.firstOrNull { it.id == pageId } ?: return
        val layerId = state.activeLayerId
            ?: state.layers[pageId]?.firstOrNull()?.id
            ?: return
        val now = System.currentTimeMillis()
        val position = state.elements[pageId].orEmpty()
            .filter { it.layerId == layerId }
            .maxOfOrNull { it.position }
            ?.plus(1) ?: 0
        val element = io.github.maxigp0.openbook.domain.model.TextElement(
            id = ElementId(UUID.randomUUID().toString()),
            pageId = pageId,
            layerId = layerId,
            position = position,
            text = text.trim(),
            style = io.github.maxigp0.openbook.domain.model.TextStyle(
                sizePt = 12f,
                color = 0xFF1A1A24.toInt()
            ),
            box = io.github.maxigp0.openbook.domain.model.Rect(
                60f,
                80f,
                notebook.pageSize.widthPt - 60f,
                260f
            ),
            transform = Transform.IDENTITY,
            createdAt = now,
            updatedAt = now
        )
        mutableState.update {
            it.copy(elements = it.elements + (pageId to (it.elements[pageId].orEmpty() + element)))
        }
        scope.launch(container.dispatchers.io) {
            val result = container.commandExecutor.submit(
                io.github.maxigp0.openbook.domain.command.AddElement(element)
            )
            if (result.isSuccess) {
                mutableState.update { it.copy(cacheEpoch = it.cacheEpoch + 1) }
            } else {
                mutableState.update {
                    it.copy(
                        error = result.exceptionOrNull()?.message ?: container.context.getString(R.string.error_text_save),
                        elements = it.elements + (
                            pageId to it.elements[pageId].orEmpty().filterNot { e -> e.id == element.id }
                            )
                    )
                }
            }
        }
    }

    fun erase(pageId: PageId, points: List<Point>, radiusPt: Float): Int {        if (points.isEmpty()) return 0
        val candidates = mutableState.value.elements[pageId].orEmpty().filter { element ->
            val bounds = element.bounds.expanded(radiusPt)
            points.any { bounds.contains(it) }
        }
        if (candidates.isEmpty()) return 0
        val ids = candidates.map { it.id }.toSet()
        mutableState.update { state ->
            state.copy(
                elements = state.elements + (
                    pageId to state.elements[pageId].orEmpty().filterNot { it.id in ids }
                    ),
                cacheEpoch = state.cacheEpoch + 1
            )
        }
        scope.launch(container.dispatchers.io) {
            val command = CompositeCommand(
                commands = candidates.map { io.github.maxigp0.openbook.domain.command.DeleteElement(it) }
            )
            val result = container.commandExecutor.submit(command)
            if (result.isFailure) {
                mutableState.update {
                    it.copy(error = result.exceptionOrNull()?.message ?: container.context.getString(R.string.error_erase))
                }
                reloadFromDatabase()
            } else {
                mutableState.update {
                    it.copy(canUndo = container.commandExecutor.canUndo, canRedo = container.commandExecutor.canRedo)
                }
            }
        }
        return candidates.size
    }

    fun undo() {
        scope.launch(container.dispatchers.io) {
            val result = container.commandExecutor.undo()
            if (result.isSuccess) reloadFromDatabase() else report(result)
        }
    }

    fun redo() {
        scope.launch(container.dispatchers.io) {
            val result = container.commandExecutor.redo()
            if (result.isSuccess) reloadFromDatabase() else report(result)
        }
    }

    fun addPage(focusNewPage: Boolean = true) {
        if (!addingPage.compareAndSet(false, true)) return
        val state = mutableState.value
        val notebook = state.notebook
        if (notebook == null) {
            addingPage.set(false)
            return
        }
        val now = System.currentTimeMillis()
        val page = Page(
            id = PageId(UUID.randomUUID().toString()),
            notebookId = notebook.id,
            position = state.pages.size,
            template = notebook.defaultTemplate,
            paperColor = PAPER_COLOR,
            background = null,
            createdAt = now,
            updatedAt = now
        )
        val layers = defaultLayers(page, now)
        val command = CompositeCommand(
            commands = listOf(
                InsertPage(notebook.id, page, state.pages.map { it.id }, state.pages.map { it.id } + page.id)
            ) + layers.map { InsertLayer(it) }
        )
        scope.launch(container.dispatchers.io) {
            try {
                val result = container.commandExecutor.submit(command)
                if (result.isSuccess) {
                    reloadFromDatabase()
                    if (focusNewPage) {
                        mutableState.update { it.copy(activePageIndex = it.pages.lastIndex) }
                        pickActiveLayer(mutableState.value.pages.lastIndex)
                    }
                } else {
                    report(result)
                }
            } finally {
                addingPage.set(false)
            }
        }
    }

    fun deletePage(index: Int) {
        val state = mutableState.value
        val page = state.pages.getOrNull(index) ?: return
        if (state.pages.size <= 1) {
            mutableState.update { it.copy(error = container.context.getString(R.string.page_manager_minimum)) }
            return
        }
        val command = DeletePage(
            page = page,
            layers = state.layers[page.id].orEmpty(),
            elements = state.elements[page.id].orEmpty(),
            orderBefore = state.pages.map { it.id },
            orderAfter = state.pages.filterNot { it.id == page.id }.map { it.id }
        )
        scope.launch(container.dispatchers.io) {
            val result = container.commandExecutor.submit(command)
            if (result.isSuccess) {
                reloadFromDatabase()
                mutableState.update { it.copy(activePageIndex = index.coerceAtMost(it.pages.lastIndex)) }
                pickActiveLayer(mutableState.value.activePageIndex)
            } else {
                report(result)
            }
        }
    }

    fun movePage(index: Int, delta: Int) {
        val state = mutableState.value
        val target = index + delta
        if (index !in state.pages.indices || target !in state.pages.indices) return
        val order = state.pages.map { it.id }.toMutableList()
        val moved = order.removeAt(index)
        order.add(target, moved)
        scope.launch(container.dispatchers.io) {
            val result = container.commandExecutor.submit(
                ReorderPages(state.notebook?.id ?: return@launch, state.pages.map { it.id }, order)
            )
            if (result.isSuccess) {
                reloadFromDatabase()
                mutableState.update { it.copy(activePageIndex = target) }
                pickActiveLayer(target)
            } else {
                report(result)
            }
        }
    }

    fun clearError() {
        mutableState.update { it.copy(error = null) }
    }

    fun exportPagePng() {
        val page = mutableState.value.activePage ?: return
        scope.launch(container.dispatchers.io) {
            mutableState.update { it.copy(exporting = true, exportMessage = container.context.getString(R.string.editor_exporting_png)) }
            val result = container.exportService.exportPagePng(page.id)
            result.onSuccess { artifact ->
                container.counters.exports.incrementAndGet()
                mutableState.update {
                    it.copy(
                        exporting = false,
                        exportPath = artifact.path,
                        exportMime = artifact.mime,
                        exportMessage = container.context.getString(R.string.editor_export_png_ready)
                    )
                }
            }.onFailure { throwable ->
                mutableState.update {
                    it.copy(
                        exporting = false,
                        exportMessage = null,
                        error = throwable.message ?: container.context.getString(R.string.error_export_png)
                    )
                }
            }
        }
    }

    fun exportNotebookPdf() {
        val notebook = mutableState.value.notebook ?: return
        scope.launch(container.dispatchers.io) {
            mutableState.update { it.copy(exporting = true, exportMessage = container.context.getString(R.string.editor_exporting_pdf)) }
            val result = container.exportService.exportNotebookPdf(notebook.id)
            result.onSuccess { artifact ->
                container.counters.exports.incrementAndGet()
                mutableState.update {
                    it.copy(
                        exporting = false,
                        exportPath = artifact.path,
                        exportMime = artifact.mime,
                        exportMessage = container.context.getString(R.string.editor_export_pdf_ready)
                    )
                }
            }.onFailure { throwable ->
                mutableState.update {
                    it.copy(
                        exporting = false,
                        exportMessage = null,
                        error = throwable.message ?: container.context.getString(R.string.error_export_pdf)
                    )
                }
            }
        }
    }

    fun clearExport() {
        mutableState.update { it.copy(exportPath = null, exportMime = "", exportMessage = null) }
    }

    fun close() = scope.cancel()

    private suspend fun reloadFromDatabase() {
        val state = mutableState.value
        val notebook = state.notebook ?: return
        val pages = PageDao(container.database.writableDatabase).all(notebook.id)
        val loaded = load(notebook, pages)
        val index = state.activePageIndex.coerceIn(0, (loaded.pages.size - 1).coerceAtLeast(0))
        mutableState.value = loaded.copy(
            loading = false,
            activePageIndex = index,
            tool = state.tool,
            inkColor = state.inkColor,
            stylusCalibration = state.stylusCalibration,
            palmFilterEnabled = state.palmFilterEnabled,
            saveState = state.saveState,
            canUndo = state.canUndo,
            canRedo = state.canRedo,
            exporting = state.exporting,
            exportPath = state.exportPath,
            exportMime = state.exportMime,
            exportMessage = state.exportMessage,
            cacheEpoch = state.cacheEpoch + 1,
            error = null
        )
        pickActiveLayer(index)
    }

    private suspend fun load(notebook: Notebook, pages: List<Page>): EditorUiState {
        val db = container.database.writableDatabase
        val pageDao = PageDao(db)
        val layerDao = LayerDao(db)
        val elementDao = ElementDao(db)
        val layers = pages.associate { page -> page.id to layerDao.byPage(page.id) }
        val elements = pages.associate { page -> page.id to elementDao.byPage(page.id) }
        return EditorUiState(
            loading = false,
            notebook = notebook,
            pages = pages,
            layers = layers,
            elements = elements,
            activeLayerId = pages.firstOrNull()?.let { layers[it.id] }?.lastOrNull()?.id
        )
    }

    private suspend fun createInitialPage(notebook: Notebook): Result<Unit> {
        val now = System.currentTimeMillis()
        val page = Page(
            id = PageId(UUID.randomUUID().toString()),
            notebookId = notebook.id,
            position = 0,
            template = notebook.defaultTemplate,
            paperColor = PAPER_COLOR,
            background = null,
            createdAt = now,
            updatedAt = now
        )
        val layers = defaultLayers(page, now)
        return container.commandExecutor.submit(
            CompositeCommand(
                commands = listOf(InsertPage(notebook.id, page, emptyList(), listOf(page.id))) +
                    layers.map { InsertLayer(it) }
            )
        )
    }

    private fun defaultLayers(page: Page, now: Long): List<Layer> = (0 until LAYER_COUNT).map { index ->
        Layer(
            id = LayerId(UUID.randomUUID().toString()),
            pageId = page.id,
            position = index,
            name = container.context.getString(R.string.layer_default_name, index + 1),
            visible = true,
            opacity = 1f,
            createdAt = now,
            updatedAt = now
        )
    }

    private fun report(result: Result<Unit>) {
        mutableState.update {
            it.copy(error = result.exceptionOrNull()?.message ?: container.context.getString(R.string.error_operations))
        }
    }

    private companion object {
        const val LAYER_COUNT = 5
        const val PAPER_COLOR = 0xFFFFFBF0.toInt()
    }
}
