package io.github.maxigp0.openbook.domain.command

import io.github.maxigp0.openbook.domain.model.Element
import io.github.maxigp0.openbook.domain.model.ElementId
import io.github.maxigp0.openbook.domain.model.Folder
import io.github.maxigp0.openbook.domain.model.FolderId
import io.github.maxigp0.openbook.domain.model.Layer
import io.github.maxigp0.openbook.domain.model.Notebook
import io.github.maxigp0.openbook.domain.model.NotebookId
import io.github.maxigp0.openbook.domain.model.Page
import io.github.maxigp0.openbook.domain.model.PageId
import io.github.maxigp0.openbook.domain.port.TransactionPort
import java.util.UUID

interface Command {
    val id: String
    suspend fun execute(tx: TransactionPort): Result<Unit>
    suspend fun undo(tx: TransactionPort): Result<Unit>
}

internal fun newCommandId(): String = UUID.randomUUID().toString()

internal suspend fun runTx(block: suspend () -> Unit): Result<Unit> = try {
    block()
    Result.success(Unit)
} catch (t: Throwable) {
    Result.failure(t)
}

/**
 * One undo step for a group of commands. Commands execute in list order and
 * undo in reverse order; a failed execute rolls back the commands that already
 * ran.
 */
class CompositeCommand(
    override val id: String = newCommandId(),
    val commands: List<Command>
) : Command {
    init {
        require(commands.isNotEmpty()) { "a composite command cannot be empty" }
    }

    override suspend fun execute(tx: TransactionPort): Result<Unit> {
        val executed = ArrayList<Command>(commands.size)
        for (command in commands) {
            val result = command.execute(tx)
            if (result.isFailure) {
                for (done in executed.asReversed()) {
                    done.undo(tx)
                }
                return result
            }
            executed.add(command)
        }
        return Result.success(Unit)
    }

    override suspend fun undo(tx: TransactionPort): Result<Unit> {
        for (command in commands.asReversed()) {
            val result = command.undo(tx)
            if (result.isFailure) return result
        }
        return Result.success(Unit)
    }
}

data class InsertFolder(
    val folder: Folder,
    override val id: String = newCommandId()
) : Command {
    override suspend fun execute(tx: TransactionPort): Result<Unit> = runTx {
        tx.insertFolder(folder)
    }

    override suspend fun undo(tx: TransactionPort): Result<Unit> = runTx {
        tx.deleteFolder(folder.id)
    }
}

data class UpdateFolder(
    val before: Folder,
    val after: Folder,
    override val id: String = newCommandId()
) : Command {
    init {
        require(before.id == after.id) { "folder IDs must match" }
    }

    override suspend fun execute(tx: TransactionPort): Result<Unit> = runTx {
        tx.updateFolder(after)
    }

    override suspend fun undo(tx: TransactionPort): Result<Unit> = runTx {
        tx.updateFolder(before)
    }
}

data class DeleteFolder(
    val folder: Folder,
    override val id: String = newCommandId()
) : Command {
    override suspend fun execute(tx: TransactionPort): Result<Unit> = runTx {
        tx.deleteFolder(folder.id)
    }

    override suspend fun undo(tx: TransactionPort): Result<Unit> = runTx {
        tx.insertFolder(folder)
    }
}

data class InsertNotebook(
    val notebook: Notebook,
    override val id: String = newCommandId()
) : Command {
    override suspend fun execute(tx: TransactionPort): Result<Unit> = runTx {
        tx.insertNotebook(notebook)
    }

    override suspend fun undo(tx: TransactionPort): Result<Unit> = runTx {
        tx.deleteNotebook(notebook.id)
    }
}

data class UpdateNotebook(
    val before: Notebook,
    val after: Notebook,
    override val id: String = newCommandId()
) : Command {
    init {
        require(before.id == after.id) { "notebook IDs must match" }
    }

    override suspend fun execute(tx: TransactionPort): Result<Unit> = runTx {
        tx.updateNotebook(after)
    }

    override suspend fun undo(tx: TransactionPort): Result<Unit> = runTx {
        tx.updateNotebook(before)
    }
}

data class DeleteNotebook(
    val notebook: Notebook,
    override val id: String = newCommandId()
) : Command {
    override suspend fun execute(tx: TransactionPort): Result<Unit> = runTx {
        tx.deleteNotebook(notebook.id)
    }

    override suspend fun undo(tx: TransactionPort): Result<Unit> = runTx {
        tx.insertNotebook(notebook)
    }
}

data class SetNotebookOrder(
    val folderId: FolderId?,
    val before: List<NotebookId>,
    val after: List<NotebookId>,
    override val id: String = newCommandId()
) : Command {
    override suspend fun execute(tx: TransactionPort): Result<Unit> = runTx {
        tx.setNotebookOrder(folderId, after)
    }

    override suspend fun undo(tx: TransactionPort): Result<Unit> = runTx {
        tx.setNotebookOrder(folderId, before)
    }
}

data class InsertPage(
    val notebookId: NotebookId,
    val page: Page,
    val orderBefore: List<PageId>,
    val orderAfter: List<PageId>,
    override val id: String = newCommandId()
) : Command {
    init {
        require(page.notebookId == notebookId) { "page belongs to another notebook" }
        require(page.id in orderAfter) { "orderAfter must contain the new page" }
    }

    override suspend fun execute(tx: TransactionPort): Result<Unit> = runTx {
        tx.insertPage(page)
        tx.setPageOrder(notebookId, orderAfter)
    }

    override suspend fun undo(tx: TransactionPort): Result<Unit> = runTx {
        tx.deletePage(page.id)
        tx.setPageOrder(notebookId, orderBefore)
    }
}

data class UpdatePage(
    val before: Page,
    val after: Page,
    override val id: String = newCommandId()
) : Command {
    init {
        require(before.id == after.id) { "page IDs must match" }
    }

    override suspend fun execute(tx: TransactionPort): Result<Unit> = runTx {
        tx.updatePage(after)
    }

    override suspend fun undo(tx: TransactionPort): Result<Unit> = runTx {
        tx.updatePage(before)
    }
}

data class DeletePage(
    val page: Page,
    val layers: List<Layer>,
    val elements: List<Element>,
    val orderBefore: List<PageId>,
    val orderAfter: List<PageId>,
    override val id: String = newCommandId()
) : Command {
    init {
        require(page.id in orderBefore) { "orderBefore must contain the page" }
        require(page.id !in orderAfter) { "orderAfter must not contain the page" }
        require(layers.all { it.pageId == page.id }) { "layers must belong to the page" }
        require(elements.all { it.pageId == page.id }) { "elements must belong to the page" }
    }

    override suspend fun execute(tx: TransactionPort): Result<Unit> = runTx {
        tx.deletePage(page.id)
        tx.setPageOrder(page.notebookId, orderAfter)
    }

    override suspend fun undo(tx: TransactionPort): Result<Unit> = runTx {
        tx.insertPage(page)
        layers.sortedBy { it.position }.forEach { tx.insertLayer(it) }
        elements.sortedBy { it.position }.forEach { tx.insertElement(it) }
        tx.setPageOrder(page.notebookId, orderBefore)
    }
}

data class ReorderPages(
    val notebookId: NotebookId,
    val before: List<PageId>,
    val after: List<PageId>,
    override val id: String = newCommandId()
) : Command {
    init {
        require(before.toSet() == after.toSet()) { "reorder must keep the same page IDs" }
    }

    override suspend fun execute(tx: TransactionPort): Result<Unit> = runTx {
        tx.setPageOrder(notebookId, after)
    }

    override suspend fun undo(tx: TransactionPort): Result<Unit> = runTx {
        tx.setPageOrder(notebookId, before)
    }
}

data class DuplicatePage(
    val page: Page,
    val layers: List<Layer>,
    val elements: List<Element>,
    val orderBefore: List<PageId>,
    val orderAfter: List<PageId>,
    override val id: String = newCommandId()
) : Command {
    init {
        require(page.id in orderAfter) { "orderAfter must contain the duplicate" }
        require(layers.all { it.pageId == page.id }) { "layers must belong to the page" }
        require(elements.all { it.pageId == page.id }) { "elements must belong to the page" }
    }

    override suspend fun execute(tx: TransactionPort): Result<Unit> = runTx {
        tx.insertPage(page)
        layers.forEach { tx.insertLayer(it) }
        elements.forEach { tx.insertElement(it) }
        tx.setPageOrder(page.notebookId, orderAfter)
    }

    override suspend fun undo(tx: TransactionPort): Result<Unit> = runTx {
        tx.deletePage(page.id)
        tx.setPageOrder(page.notebookId, orderBefore)
    }
}

data class InsertLayer(
    val layer: Layer,
    override val id: String = newCommandId()
) : Command {
    override suspend fun execute(tx: TransactionPort): Result<Unit> = runTx {
        tx.insertLayer(layer)
    }

    override suspend fun undo(tx: TransactionPort): Result<Unit> = runTx {
        tx.deleteLayer(layer.id)
    }
}

data class UpdateLayer(
    val before: Layer,
    val after: Layer,
    override val id: String = newCommandId()
) : Command {
    init {
        require(before.id == after.id) { "layer IDs must match" }
    }

    override suspend fun execute(tx: TransactionPort): Result<Unit> = runTx {
        tx.updateLayer(after)
    }

    override suspend fun undo(tx: TransactionPort): Result<Unit> = runTx {
        tx.updateLayer(before)
    }
}

data class DeleteLayer(
    val layer: Layer,
    val elements: List<Element> = emptyList(),
    override val id: String = newCommandId()
) : Command {
    init {
        require(elements.all { it.layerId == layer.id }) { "elements must belong to the layer" }
    }

    override suspend fun execute(tx: TransactionPort): Result<Unit> = runTx {
        tx.deleteLayer(layer.id)
    }

    override suspend fun undo(tx: TransactionPort): Result<Unit> = runTx {
        tx.insertLayer(layer)
        elements.sortedBy { it.position }.forEach { tx.insertElement(it) }
    }
}

data class AddElement(
    val element: Element,
    override val id: String = newCommandId()
) : Command {
    override suspend fun execute(tx: TransactionPort): Result<Unit> = runTx {
        tx.insertElement(element)
    }

    override suspend fun undo(tx: TransactionPort): Result<Unit> = runTx {
        tx.deleteElement(element.id)
    }
}

data class DeleteElement(
    val element: Element,
    override val id: String = newCommandId()
) : Command {
    override suspend fun execute(tx: TransactionPort): Result<Unit> = runTx {
        tx.deleteElement(element.id)
    }

    override suspend fun undo(tx: TransactionPort): Result<Unit> = runTx {
        tx.insertElement(element)
    }
}

data class UpdateElement(
    val before: Element,
    val after: Element,
    override val id: String = newCommandId()
) : Command {
    init {
        require(before.id == after.id) { "element IDs must match" }
    }

    override suspend fun execute(tx: TransactionPort): Result<Unit> = runTx {
        tx.updateElement(after)
    }

    override suspend fun undo(tx: TransactionPort): Result<Unit> = runTx {
        tx.updateElement(before)
    }
}

data class TransformElements(
    val before: Map<ElementId, Element>,
    val after: Map<ElementId, Element>,
    override val id: String = newCommandId()
) : Command {
    init {
        require(before.keys == after.keys) { "before and after must contain the same element IDs" }
        require(after.all { (id, element) -> before[id]?.id == element.id }) {
            "element IDs must match"
        }
    }

    override suspend fun execute(tx: TransactionPort): Result<Unit> = runTx {
        after.values.sortedBy { it.id.value }.forEach { tx.updateElement(it) }
    }

    override suspend fun undo(tx: TransactionPort): Result<Unit> = runTx {
        before.values.sortedBy { it.id.value }.forEach { tx.updateElement(it) }
    }
}
