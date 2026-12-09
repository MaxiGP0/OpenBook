package io.github.maxigp0.openbook.data.db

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
import io.github.maxigp0.openbook.domain.model.NotebookId
import io.github.maxigp0.openbook.domain.model.Page
import io.github.maxigp0.openbook.domain.model.PageId
import io.github.maxigp0.openbook.domain.port.ClockPort
import io.github.maxigp0.openbook.domain.port.TransactionPort

object SystemClockPort : ClockPort {
    override fun now(): Long = System.currentTimeMillis()
}

/**
 * Single TransactionPort implementation over SQLite. All mutations happen in
 * one writer; nested transactions are collapsed so commands can call each
 * other without starting a second SQLite transaction.
 */
class TransactionRunner(
    private val database: OpenBookDatabase,
    private val clock: ClockPort = SystemClockPort
) : TransactionPort {

    private val inTransaction = ThreadLocal.withInitial { false }

    suspend fun <T> transaction(block: suspend TransactionPort.() -> T): T {
        if (inTransaction.get()) return block()
        val db = database.writableDatabase
        db.beginTransaction()
        inTransaction.set(true)
        try {
            val result = block()
            db.setTransactionSuccessful()
            return result
        } finally {
            inTransaction.set(false)
            db.endTransaction()
        }
    }

    private fun db() = database.writableDatabase
    private fun folders() = FolderDao(db())
    private fun notebooks() = NotebookDao(db())
    private fun pages() = PageDao(db())
    private fun layers() = LayerDao(db())
    private fun elements() = ElementDao(db())
    private fun drafts() = DraftStrokeDao(db())
    private fun assets() = AssetDao(db())
    private fun calibration() = CalibrationDao(db())
    private fun settings() = SettingsDao(db())
    private fun meta() = MetaDao(db())

    override suspend fun insertFolder(folder: Folder) = folders().insert(folder)
    override suspend fun updateFolder(folder: Folder) = folders().update(folder)
    override suspend fun deleteFolder(id: FolderId) = folders().delete(id)

    override suspend fun insertNotebook(notebook: Notebook) = notebooks().upsert(notebook)
    override suspend fun updateNotebook(notebook: Notebook) = notebooks().upsert(notebook)
    override suspend fun deleteNotebook(id: NotebookId) {
        notebooks().delete(id, clock.now())
    }

    override suspend fun setNotebookOrder(folderId: FolderId?, order: List<NotebookId>) {
        notebooks().setOrder(folderId, order)
    }

    override suspend fun insertPage(page: Page) = pages().upsert(page)
    override suspend fun updatePage(page: Page) = pages().upsert(page)
    override suspend fun deletePage(id: PageId) {
        pages().delete(id, clock.now())
    }

    override suspend fun setPageOrder(notebookId: NotebookId, order: List<PageId>) {
        pages().setOrder(notebookId, order)
    }

    override suspend fun insertLayer(layer: Layer) = layers().upsert(layer)
    override suspend fun updateLayer(layer: Layer) = layers().upsert(layer)
    override suspend fun deleteLayer(id: LayerId) {
        layers().delete(id, clock.now())
    }

    override suspend fun insertElement(element: Element) = elements().upsert(element)
    override suspend fun updateElement(element: Element) = elements().upsert(element)
    override suspend fun deleteElement(id: ElementId) {
        elements().delete(id, clock.now())
    }

    override suspend fun insertDraft(draft: DraftStroke) = drafts().upsert(draft)
    override suspend fun updateDraft(draft: DraftStroke) = drafts().upsert(draft)
    override suspend fun deleteDraft(id: String) = drafts().delete(id)

    override suspend fun saveCalibration(record: CalibrationRecord, samples: List<CalibrationSample>) {
        calibration().save(record, samples)
    }

    override suspend fun addAssetRef(hash: AssetHash, ownerType: String, ownerId: String) {
        assets().addRef(hash, ownerType, ownerId)
    }

    override suspend fun clearAssetRefs(ownerType: String, ownerId: String) {
        assets().clearRefs(ownerType, ownerId)
    }

    override suspend fun setMeta(key: String, value: String) {
        meta().put(key, value)
    }

    // Exposed for read-only services/tests that need settings within a transaction.
    suspend fun getSetting(key: String): String? = settings().get(key)

    suspend fun putSetting(key: String, value: String) = settings().put(key, value)

    suspend fun getMeta(key: String): String? = meta().get(key)

    suspend fun countPages(notebookId: NotebookId? = null): Int = pages().count(notebookId)

    suspend fun countLayers(pageId: PageId? = null): Int = layers().count(pageId)

    suspend fun countElements(pageId: PageId? = null): Int = elements().count(pageId)

    suspend fun countAssets(): Int = assets().count()
}
