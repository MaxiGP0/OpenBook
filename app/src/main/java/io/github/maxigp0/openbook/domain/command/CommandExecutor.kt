package io.github.maxigp0.openbook.domain.command

import kotlinx.coroutines.flow.StateFlow

sealed interface SaveState {
    data object Saved : SaveState
    data object PendingDraft : SaveState
    data class PendingElements(val count: Int) : SaveState
    data object Blocked : SaveState
}

/**
 * Boundary used by the editor to submit commands and read the write state.
 * The durable implementation lives in data/db (Phase 3); Phase 2 only defines
 * the contract and the in-memory stack.
 */
interface CommandExecutor {
    val state: StateFlow<SaveState>
    val canUndo: Boolean
    val canRedo: Boolean

    suspend fun submit(command: Command): Result<Unit>
    suspend fun undo(): Result<Unit>
    suspend fun redo(): Result<Unit>
}
