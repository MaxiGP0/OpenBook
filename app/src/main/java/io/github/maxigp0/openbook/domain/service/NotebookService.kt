package io.github.maxigp0.openbook.domain.service

import io.github.maxigp0.openbook.domain.command.Command
import io.github.maxigp0.openbook.domain.command.CommandExecutor
import io.github.maxigp0.openbook.domain.command.DeleteFolder
import io.github.maxigp0.openbook.domain.command.DeleteNotebook
import io.github.maxigp0.openbook.domain.command.InsertFolder
import io.github.maxigp0.openbook.domain.command.InsertNotebook
import io.github.maxigp0.openbook.domain.command.SetNotebookOrder
import io.github.maxigp0.openbook.domain.command.UpdateFolder
import io.github.maxigp0.openbook.domain.command.UpdateNotebook
import io.github.maxigp0.openbook.domain.model.Folder
import io.github.maxigp0.openbook.domain.model.FolderId
import io.github.maxigp0.openbook.domain.model.Notebook
import io.github.maxigp0.openbook.domain.model.NotebookId
import io.github.maxigp0.openbook.domain.model.PageSize
import io.github.maxigp0.openbook.domain.model.PaperTemplate
import io.github.maxigp0.openbook.domain.port.ClockPort
import io.github.maxigp0.openbook.domain.port.NotebookPort
import java.util.UUID

/**
 * Pure orchestration for folders and notebooks. Mutations go through the
 * command executor so they are undoable; queries go through NotebookPort.
 */
class NotebookService(
    private val notebooks: NotebookPort,
    private val executor: CommandExecutor,
    private val clock: ClockPort,
    private val newId: () -> String = { UUID.randomUUID().toString() }
) {
    suspend fun listFolders(): Result<List<Folder>> = runCatching { notebooks.folders() }

    suspend fun listNotebooks(folderId: FolderId?): Result<List<Notebook>> =
        runCatching { notebooks.notebooks(folderId) }

    suspend fun openNotebook(id: NotebookId): Result<Notebook?> =
        runCatching { notebooks.notebook(id) }

    suspend fun createFolder(name: String, color: Int): Result<Folder> {
        require(name.isNotBlank()) { "folder name must not be blank" }
        val position = runCatching { notebooks.folders().size }
            .getOrElse { return Result.failure(it) }
        val now = clock.now()
        val folder = Folder(
            id = FolderId(newId()),
            name = name.trim(),
            color = color,
            position = position,
            createdAt = now,
            updatedAt = now
        )
        return submit(InsertFolder(folder), folder)
    }

    suspend fun renameFolder(id: FolderId, name: String): Result<Folder> {
        require(name.isNotBlank()) { "folder name must not be blank" }
        val current = runCatching { notebooks.folder(id) }
            .getOrElse { return Result.failure(it) }
            ?: return Result.failure(NoSuchElementException("folder ${id.value} not found"))
        val updated = current.copy(name = name.trim(), updatedAt = clock.now())
        return submit(UpdateFolder(current, updated), updated)
    }

    suspend fun deleteFolder(id: FolderId): Result<Unit> {
        val current = runCatching { notebooks.folder(id) }
            .getOrElse { return Result.failure(it) }
            ?: return Result.failure(NoSuchElementException("folder ${id.value} not found"))
        return executor.submit(DeleteFolder(current))
    }

    suspend fun createNotebook(
        folderId: FolderId?,
        title: String,
        color: Int,
        defaultTemplate: PaperTemplate = PaperTemplate.RULED,
        pageSize: PageSize = PageSize.A4,
        cover: String? = null
    ): Result<Notebook> {
        require(title.isNotBlank()) { "notebook title must not be blank" }
        val position = runCatching { notebooks.notebooks(folderId).size }
            .getOrElse { return Result.failure(it) }
        val now = clock.now()
        val notebook = Notebook(
            id = NotebookId(newId()),
            folderId = folderId,
            title = title.trim(),
            color = color,
            cover = cover,
            position = position,
            defaultTemplate = defaultTemplate,
            pageSize = pageSize,
            createdAt = now,
            updatedAt = now
        )
        return submit(InsertNotebook(notebook), notebook)
    }

    suspend fun renameNotebook(id: NotebookId, title: String): Result<Notebook> {
        require(title.isNotBlank()) { "notebook title must not be blank" }
        val current = runCatching { notebooks.notebook(id) }
            .getOrElse { return Result.failure(it) }
            ?: return Result.failure(NoSuchElementException("notebook ${id.value} not found"))
        val updated = current.copy(title = title.trim(), updatedAt = clock.now())
        return submit(UpdateNotebook(current, updated), updated)
    }

    suspend fun deleteNotebook(id: NotebookId): Result<Unit> {
        val current = runCatching { notebooks.notebook(id) }
            .getOrElse { return Result.failure(it) }
            ?: return Result.failure(NoSuchElementException("notebook ${id.value} not found"))
        return executor.submit(DeleteNotebook(current))
    }

    suspend fun setNotebookOrder(folderId: FolderId?, order: List<NotebookId>): Result<Unit> {
        val before = runCatching { notebooks.notebooks(folderId).map { it.id } }
            .getOrElse { return Result.failure(it) }
        require(before.toSet() == order.toSet()) { "order must contain the same notebooks" }
        return executor.submit(SetNotebookOrder(folderId, before, order))
    }

    private suspend fun <T> submit(command: Command, value: T): Result<T> =
        executor.submit(command).map { value }
}
