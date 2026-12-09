package io.github.maxigp0.openbook.ui.settings

import io.github.maxigp0.openbook.AppContainer
import io.github.maxigp0.openbook.R
import io.github.maxigp0.openbook.data.db.RecoveryInfo
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class RecoveryUiState(
    val info: RecoveryInfo? = null,
    val busy: Boolean = false,
    val message: String? = null,
    val error: String? = null
)

class RecoveryViewModel(private val container: AppContainer) {
    private val scope = CoroutineScope(SupervisorJob() + container.dispatchers.main)
    private val mutableState = MutableStateFlow(RecoveryUiState())
    val state: StateFlow<RecoveryUiState> = mutableState.asStateFlow()

    init {
        refresh()
    }

    fun refresh() {
        scope.launch(container.dispatchers.io) {
            mutableState.update { it.copy(busy = true) }
            val info = runCatching { container.recoveryService.inspect() }.getOrNull()
            mutableState.update { it.copy(info = info, busy = false) }
        }
    }

    fun promote() {
        scope.launch(container.dispatchers.io) {
            mutableState.update { it.copy(busy = true, error = null) }
            val result = container.recoveryService.promoteDrafts()
            result.onSuccess { count ->
                container.crashMarker.markCleanExit()
                mutableState.update {
                    it.copy(busy = false, message = container.context.getString(R.string.recovery_promoted, count), info = null)
                }
                refresh()
            }.onFailure { throwable ->
                mutableState.update { it.copy(busy = false, error = throwable.message) }
            }
        }
    }

    fun discard() {
        scope.launch(container.dispatchers.io) {
            mutableState.update { it.copy(busy = true, error = null) }
            val result = container.recoveryService.discardDrafts()
            result.onSuccess { count ->
                container.crashMarker.markCleanExit()
                mutableState.update {
                    it.copy(busy = false, message = container.context.getString(R.string.recovery_discarded, count), info = null)
                }
                refresh()
            }.onFailure { throwable ->
                mutableState.update { it.copy(busy = false, error = throwable.message) }
            }
        }
    }

    fun close() = scope.cancel()
}
