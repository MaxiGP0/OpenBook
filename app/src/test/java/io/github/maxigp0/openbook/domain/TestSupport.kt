package io.github.maxigp0.openbook.domain

import io.github.maxigp0.openbook.domain.model.AssetHash
import io.github.maxigp0.openbook.domain.model.CalibrationRecord
import io.github.maxigp0.openbook.domain.model.CalibrationSample
import io.github.maxigp0.openbook.domain.model.DraftStroke
import io.github.maxigp0.openbook.domain.model.Element
import io.github.maxigp0.openbook.domain.model.ElementId
import io.github.maxigp0.openbook.domain.model.Folder
import io.github.maxigp0.openbook.domain.model.FolderId
import io.github.maxigp0.openbook.domain.model.Layer
import io.github.maxigp0.openbook.domain.model.LayerId
import io.github.maxigp0.openbook.domain.model.Notebook
import io.github.maxigp0.openbook.domain.model.NotebookDocument
import io.github.maxigp0.openbook.domain.model.NotebookId
import io.github.maxigp0.openbook.domain.model.Page
import io.github.maxigp0.openbook.domain.model.PageId
import io.github.maxigp0.openbook.domain.model.PageSize
import io.github.maxigp0.openbook.domain.model.PaperTemplate
import io.github.maxigp0.openbook.domain.model.SentinelPage
import io.github.maxigp0.openbook.domain.port.CalibrationPort
import io.github.maxigp0.openbook.domain.port.ClockPort
import io.github.maxigp0.openbook.domain.port.TransactionPort

object NoopTransactionPort : TransactionPort {
    override suspend fun insertFolder(folder: Folder) = Unit
    override suspend fun updateFolder(folder: Folder) = Unit
    override suspend fun deleteFolder(id: FolderId) = Unit
    override suspend fun insertNotebook(notebook: Notebook) = Unit
    override suspend fun updateNotebook(notebook: Notebook) = Unit
    override suspend fun deleteNotebook(id: NotebookId) = Unit
    override suspend fun setNotebookOrder(folderId: FolderId?, order: List<NotebookId>) = Unit
    override suspend fun insertPage(page: Page) = Unit
    override suspend fun updatePage(page: Page) = Unit
    override suspend fun deletePage(id: PageId) = Unit
    override suspend fun setPageOrder(notebookId: NotebookId, order: List<PageId>) = Unit
    override suspend fun insertLayer(layer: Layer) = Unit
    override suspend fun updateLayer(layer: Layer) = Unit
    override suspend fun deleteLayer(id: LayerId) = Unit
    override suspend fun insertElement(element: Element) = Unit
    override suspend fun updateElement(element: Element) = Unit
    override suspend fun deleteElement(id: ElementId) = Unit
    override suspend fun insertDraft(draft: DraftStroke) = Unit
    override suspend fun updateDraft(draft: DraftStroke) = Unit
    override suspend fun deleteDraft(id: String) = Unit
    override suspend fun saveCalibration(record: CalibrationRecord, samples: List<CalibrationSample>) = Unit
    override suspend fun addAssetRef(hash: AssetHash, ownerType: String, ownerId: String) = Unit
    override suspend fun clearAssetRefs(ownerType: String, ownerId: String) = Unit
    override suspend fun setMeta(key: String, value: String) = Unit
}

class FakeCalibrationPort : CalibrationPort {
    var record: CalibrationRecord? = null
    var samples: List<CalibrationSample> = emptyList()
    var saveCount: Int = 0

    override suspend fun save(record: CalibrationRecord, samples: List<CalibrationSample>) {
        this.record = record
        this.samples = samples
        saveCount++
    }

    override suspend fun active(): CalibrationRecord? = record

    override suspend fun clear() {
        record = null
        samples = emptyList()
    }
}

class FixedClock(private val value: Long) : ClockPort {
    override fun now(): Long = value
}

fun testNotebook(
    id: String = "nb1",
    folderId: FolderId? = null,
    title: String = "Notebook",
    position: Int = 0,
    template: PaperTemplate = PaperTemplate.RULED,
    pageSize: PageSize = PageSize.A4,
    now: Long = 1_000L
): Notebook = Notebook(
    id = NotebookId(id),
    folderId = folderId,
    title = title,
    color = 0xFF1D4ED8.toInt(),
    cover = null,
    position = position,
    defaultTemplate = template,
    pageSize = pageSize,
    createdAt = now,
    updatedAt = now
)

fun testPage(
    id: String,
    notebookId: String = "nb1",
    position: Int = 0,
    template: PaperTemplate = PaperTemplate.RULED,
    now: Long = 1_000L
): Page = Page(
    id = PageId(id),
    notebookId = NotebookId(notebookId),
    position = position,
    template = template,
    paperColor = 0xFFFFFBF0.toInt(),
    background = null,
    createdAt = now,
    updatedAt = now
)

fun testDocument(
    pages: List<Page> = listOf(testPage("p1", position = 0), testPage("p2", position = 1), testPage("p3", position = 2)),
    sentinel: SentinelPage? = SentinelPage(PaperTemplate.RULED, 0xFFFFFBF0.toInt())
): NotebookDocument {
    val notebookId = pages.firstOrNull()?.notebookId?.value ?: "nb1"
    return NotebookDocument(
        notebook = testNotebook(id = notebookId),
        pages = pages.associateBy { it.id },
        pageOrder = pages.map { it.id },
        sentinel = sentinel
    )
}

fun testLayer(
    id: String,
    pageId: String,
    position: Int = 0,
    visible: Boolean = true,
    opacity: Float = 1f,
    now: Long = 1_000L
): Layer = Layer(
    id = LayerId(id),
    pageId = PageId(pageId),
    position = position,
    name = "Layer $position",
    visible = visible,
    opacity = opacity,
    createdAt = now,
    updatedAt = now
)
