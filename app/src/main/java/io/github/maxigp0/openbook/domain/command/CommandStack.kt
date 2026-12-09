package io.github.maxigp0.openbook.domain.command

import io.github.maxigp0.openbook.domain.port.TransactionPort

/**
 * In-memory undo/redo stack, capped at 50 commands. It is not persisted across
 * restarts; the durable history lives in drafts/elements. Commands are executed
 * against the supplied [TransactionPort]; the stack only orders them.
 */
class CommandStack(private val maxSize: Int = 50) {
    init {
        require(maxSize > 0) { "maxSize must be positive" }
    }

    private val undoStack = ArrayDeque<Command>(maxSize)
    private val redoStack = ArrayDeque<Command>(maxSize)

    val canUndo: Boolean get() = undoStack.isNotEmpty()
    val canRedo: Boolean get() = redoStack.isNotEmpty()
    val size: Int get() = undoStack.size
    val redoSize: Int get() = redoStack.size

    suspend fun execute(command: Command, tx: TransactionPort): Result<Unit> {
        val result = command.execute(tx)
        if (result.isSuccess) {
            undoStack.addLast(command)
            while (undoStack.size > maxSize) {
                undoStack.removeFirst()
            }
            redoStack.clear()
        }
        return result
    }

    suspend fun undo(tx: TransactionPort): Result<Unit> {
        val command = undoStack.removeLastOrNull()
            ?: return Result.failure(NoSuchElementException("nothing to undo"))
        val result = command.undo(tx)
        if (result.isSuccess) {
            redoStack.addLast(command)
        } else {
            undoStack.addLast(command)
        }
        return result
    }

    suspend fun redo(tx: TransactionPort): Result<Unit> {
        val command = redoStack.removeLastOrNull()
            ?: return Result.failure(NoSuchElementException("nothing to redo"))
        val result = command.execute(tx)
        if (result.isSuccess) {
            undoStack.addLast(command)
            while (undoStack.size > maxSize) {
                undoStack.removeFirst()
            }
        } else {
            redoStack.addLast(command)
        }
        return result
    }

    fun clear() {
        undoStack.clear()
        redoStack.clear()
    }
}
