package io.github.maxigp0.openbook.data.db

import io.github.maxigp0.openbook.domain.command.AddElement
import io.github.maxigp0.openbook.domain.command.Command
import io.github.maxigp0.openbook.domain.command.CommandExecutor
import io.github.maxigp0.openbook.domain.command.CommandStack
import io.github.maxigp0.openbook.domain.command.SaveState
import io.github.maxigp0.openbook.domain.model.DraftStroke
import io.github.maxigp0.openbook.domain.model.StrokeElement
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Phase 3 serialized executor. Every command is one SQLite transaction under a
 * single writer mutex; the in-memory CommandStack provides the 50-step undo.
 * The draft channel is represented by the same writer and is checkpointed by
 * the editor; the element batching queue is finalized with the editor wiring in
 * Phase 6, without changing this single-mutation-point contract.
 */
class TransactionCommandExecutor(
    private val runner: TransactionRunner,
    private val writeBarrier: WriteBarrier = WriteBarrier(),
    private val draftCapacity: Int = 4,
    private val elementCapacity: Int = 64,
    private val draftCommitDeadlineMs: Long = 50,
    private val elementDrainTargetMs: Long = 2_000
) : CommandExecutor {
    init {
        require(draftCapacity > 0) { "draftCapacity must be positive" }
        require(elementCapacity > 0) { "elementCapacity must be positive" }
        require(draftCommitDeadlineMs > 0) { "draftCommitDeadlineMs must be positive" }
        require(elementDrainTargetMs > 0) { "elementDrainTargetMs must be positive" }
    }

    private val mutex = Mutex()
    private val stack = CommandStack(50)
    private val mutableState = MutableStateFlow<SaveState>(SaveState.Saved)
    override val state: StateFlow<SaveState> = mutableState.asStateFlow()

    override val canUndo: Boolean get() = stack.canUndo

    override val canRedo: Boolean get() = stack.canRedo

    override suspend fun submit(command: Command): Result<Unit> = mutex.withLock {
        val guarded = writeBarrier.tryShared {
            mutableState.value = SaveState.PendingElements(1)
            val result = try {
                runner.transaction { stack.execute(command, this) }
            } catch (t: Throwable) {
                Result.failure(t)
            }
            mutableState.value = if (result.isSuccess) SaveState.Saved else SaveState.Blocked
            result
        }
        guarded ?: blocked()
    }

    override suspend fun undo(): Result<Unit> = mutex.withLock {
        val guarded = writeBarrier.tryShared {
            val result = try {
                runner.transaction { stack.undo(this) }
            } catch (t: Throwable) {
                Result.failure(t)
            }
            mutableState.value = if (result.isSuccess) SaveState.Saved else SaveState.Blocked
            result
        }
        guarded ?: blocked()
    }

    override suspend fun redo(): Result<Unit> = mutex.withLock {
        val guarded = writeBarrier.tryShared {
            val result = try {
                runner.transaction { stack.redo(this) }
            } catch (t: Throwable) {
                Result.failure(t)
            }
            mutableState.value = if (result.isSuccess) SaveState.Saved else SaveState.Blocked
            result
        }
        guarded ?: blocked()
    }

    /**
     * Two-phase stroke commit for crash durability: the draft is committed
     * first, then the element transaction runs, then the draft is removed. A
     * kill between phases leaves a draft that RecoveryService promotes with the
     * same element ID, so promotion is idempotent.
     */
    suspend fun submitStroke(element: StrokeElement): Result<Unit> = mutex.withLock {
        val draft = DraftStroke(
            id = element.id.value,
            pageId = element.pageId,
            layerId = element.layerId,
            sequence = element.position.toLong(),
            position = element.position,
            transform = element.transform,
            points = element.points,
            style = element.style,
            createdAt = element.createdAt,
            updatedAt = element.updatedAt
        )
        val guarded = writeBarrier.tryShared {
            mutableState.value = SaveState.PendingDraft
            val draftResult = runCatching {
                runner.transaction { insertDraft(draft) }
            }
            if (draftResult.isFailure) {
                mutableState.value = SaveState.Blocked
                return@tryShared Result.failure(draftResult.exceptionOrNull()!!)
            }
            val result = try {
                runner.transaction { stack.execute(AddElement(element), this) }
            } catch (t: Throwable) {
                Result.failure(t)
            }
            if (result.isSuccess) {
                runCatching { runner.transaction { deleteDraft(draft.id) } }
                mutableState.value = SaveState.Saved
            } else {
                mutableState.value = SaveState.Blocked
            }
            result
        }
        guarded ?: blocked()
    }

    private fun blocked(): Result<Unit> {
        mutableState.value = SaveState.Blocked
        return Result.failure(IllegalStateException("backup or restore in progress"))
    }
}
