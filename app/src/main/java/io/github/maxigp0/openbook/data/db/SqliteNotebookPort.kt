package io.github.maxigp0.openbook.data.db

import io.github.maxigp0.openbook.domain.model.Folder
import io.github.maxigp0.openbook.domain.model.FolderId
import io.github.maxigp0.openbook.domain.model.Notebook
import io.github.maxigp0.openbook.domain.model.NotebookId
import io.github.maxigp0.openbook.domain.port.ClockPort
import io.github.maxigp0.openbook.domain.port.NotebookPort

/**
 * Read/write adapter for the library projections. Writes normally go through
 * TransactionRunner commands; this port is the query side plus the few direct
 * saves used by tests and migrations.
 */
class SqliteNotebookPort(
    private val database: OpenBookDatabase,
    private val clock: ClockPort = SystemClockPort
) : NotebookPort {
    private fun db() = database.writableDatabase

    override suspend fun folders(): List<Folder> = FolderDao(db()).all()

    override suspend fun folder(id: FolderId): Folder? = FolderDao(db()).byId(id)

    override suspend fun notebooks(folderId: FolderId?): List<Notebook> =
        NotebookDao(db()).all(folderId)

    override suspend fun notebook(id: NotebookId): Notebook? =
        NotebookDao(db()).byId(id, includeDeleted = false)

    override suspend fun saveFolder(folder: Folder) = FolderDao(db()).update(folder)

    override suspend fun saveNotebook(notebook: Notebook) = NotebookDao(db()).upsert(notebook)

    override suspend fun deleteFolder(id: FolderId) = FolderDao(db()).delete(id)

    override suspend fun deleteNotebook(id: NotebookId) {
        NotebookDao(db()).delete(id, clock.now())
    }
}
