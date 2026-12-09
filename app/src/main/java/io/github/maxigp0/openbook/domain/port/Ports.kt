package io.github.maxigp0.openbook.domain.port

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
import java.io.File
import java.io.InputStream

/**
 * Single mutation port used by commands. Implementations run inside a SQLite
 * transaction; the domain does not know about Android or SQLite.
 */
interface TransactionPort {
    suspend fun insertFolder(folder: Folder)
    suspend fun updateFolder(folder: Folder)
    suspend fun deleteFolder(id: FolderId)

    suspend fun insertNotebook(notebook: Notebook)
    suspend fun updateNotebook(notebook: Notebook)
    suspend fun deleteNotebook(id: NotebookId)
    suspend fun setNotebookOrder(folderId: FolderId?, order: List<NotebookId>)

    suspend fun insertPage(page: Page)
    suspend fun updatePage(page: Page)
    suspend fun deletePage(id: PageId)
    suspend fun setPageOrder(notebookId: NotebookId, order: List<PageId>)

    suspend fun insertLayer(layer: Layer)
    suspend fun updateLayer(layer: Layer)
    suspend fun deleteLayer(id: LayerId)

    suspend fun insertElement(element: Element)
    suspend fun updateElement(element: Element)
    suspend fun deleteElement(id: ElementId)

    suspend fun insertDraft(draft: DraftStroke)
    suspend fun updateDraft(draft: DraftStroke)
    suspend fun deleteDraft(id: String)

    suspend fun saveCalibration(record: CalibrationRecord, samples: List<CalibrationSample>)
    suspend fun addAssetRef(hash: AssetHash, ownerType: String, ownerId: String)
    suspend fun clearAssetRefs(ownerType: String, ownerId: String)
    suspend fun setMeta(key: String, value: String)
}

interface NotebookPort {
    suspend fun folders(): List<Folder>
    suspend fun folder(id: FolderId): Folder?
    suspend fun notebooks(folderId: FolderId?): List<Notebook>
    suspend fun notebook(id: NotebookId): Notebook?
    suspend fun saveFolder(folder: Folder)
    suspend fun saveNotebook(notebook: Notebook)
    suspend fun deleteFolder(id: FolderId)
    suspend fun deleteNotebook(id: NotebookId)
}

interface CalibrationPort {
    suspend fun save(record: CalibrationRecord, samples: List<CalibrationSample>)
    suspend fun active(): CalibrationRecord?
    suspend fun clear()
}

interface AssetPort {
    suspend fun import(stream: InputStream, mime: String): AssetHash
    fun resolve(hash: AssetHash): File
    suspend fun gc()
    fun freeSpaceBytes(): Long
}

/**
 * Domain-level export result. Android adapters convert [path] to a content Uri
 * and grant read permission through FileProvider.
 */
data class ExportArtifact(val path: String, val mime: String)

interface ExportPort {
    suspend fun png(pageId: PageId): ExportArtifact
    suspend fun pdf(pageIds: List<PageId>): ExportArtifact
}

data class BackupResult(val path: String, val byteSize: Long)

data class RestoreResult(val success: Boolean, val message: String)

interface BackupPort {
    suspend fun backup(): Result<BackupResult>
    suspend fun restore(sourcePath: String): Result<RestoreResult>
}

interface ClockPort {
    fun now(): Long
}
