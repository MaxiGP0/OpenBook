package io.github.maxigp0.openbook.ui.settings

import io.github.maxigp0.openbook.AppContainer
import io.github.maxigp0.openbook.data.settings.AppLanguage
import io.github.maxigp0.openbook.data.settings.AppSettings
import io.github.maxigp0.openbook.data.settings.ThemeMode
import io.github.maxigp0.openbook.domain.model.CalibrationRecord
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class SettingsUiState(
    val loading: Boolean = true,
    val settings: AppSettings = AppSettings(),
    val calibration: CalibrationRecord? = null,
    val message: String? = null,
    val error: String? = null
)

class SettingsViewModel(private val container: AppContainer) {
    private val scope = CoroutineScope(SupervisorJob() + container.dispatchers.main)
    private val mutableState = MutableStateFlow(SettingsUiState())
    val state: StateFlow<SettingsUiState> = mutableState.asStateFlow()

    init {
        refresh()
    }

    fun refresh() {
        scope.launch(container.dispatchers.io) {
            mutableState.update { it.copy(loading = true, error = null) }
            val settings = container.settingsRepository.load()
            val calibration = runCatching { container.calibrationRepository.active() }.getOrNull()
            mutableState.update {
                it.copy(loading = false, settings = settings, calibration = calibration)
            }
        }
    }

    fun setHandedness(left: Boolean) {
        scope.launch(container.dispatchers.io) {
            container.settingsRepository.setHandednessLeft(left)
            mutableState.update { it.copy(settings = it.settings.copy(handednessLeft = left)) }
        }
    }

    fun setTheme(theme: ThemeMode) {
        scope.launch(container.dispatchers.io) {
            container.settingsRepository.setTheme(theme)
            mutableState.update { it.copy(settings = it.settings.copy(theme = theme)) }
        }
    }

    fun setLanguage(language: AppLanguage) {
        scope.launch(container.dispatchers.io) {
            container.settingsRepository.setLanguage(language)
            mutableState.update { it.copy(settings = it.settings.copy(language = language)) }
        }
    }

    fun backup() {
        scope.launch(container.dispatchers.io) {
            mutableState.update { it.copy(message = "Creando backup…", error = null) }
            val result = container.backupManager.backup()
            result.onSuccess { artifact ->
                mutableState.update { it.copy(message = "Backup: ${artifact.path} (${artifact.byteSize} B)") }
            }.onFailure { throwable ->
                mutableState.update { it.copy(message = null, error = throwable.message) }
            }
        }
    }

    fun resetCalibration() {
        scope.launch(container.dispatchers.io) {
            val result = container.calibrationService.reset()
            if (result.isSuccess) {
                mutableState.update { it.copy(calibration = null, message = "Calibración borrada") }
            } else {
                mutableState.update { it.copy(error = result.exceptionOrNull()?.message) }
            }
        }
    }

    fun clearMessage() = mutableState.update { it.copy(message = null, error = null) }

    fun close() = scope.cancel()
}
