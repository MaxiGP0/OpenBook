package io.github.maxigp0.openbook.ui.settings

import io.github.maxigp0.openbook.AppContainer
import io.github.maxigp0.openbook.R
import io.github.maxigp0.openbook.app.service.RestorePreparation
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
import android.net.Uri
import android.os.Build
import android.os.LocaleList
import android.app.LocaleManager

data class SettingsUiState(
    val loading: Boolean = true,
    val settings: AppSettings = AppSettings(),
    val calibration: CalibrationRecord? = null,
    val message: String? = null,
    val error: String? = null,
    val pendingRestore: RestorePreparation? = null,
    val restoring: Boolean = false,
    val backupPath: String? = null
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

    fun setPalmFilterEnabled(enabled: Boolean) {
        scope.launch(container.dispatchers.io) {
            container.settingsRepository.setPalmFilterEnabled(enabled)
            mutableState.update { it.copy(settings = it.settings.copy(palmFilterEnabled = enabled)) }
        }
    }

    fun setLanguage(language: AppLanguage) {        scope.launch(container.dispatchers.io) {
            container.settingsRepository.setLanguage(language)
            mutableState.update { it.copy(settings = it.settings.copy(language = language)) }
            kotlinx.coroutines.withContext(container.dispatchers.main) {
                applyLocale(language)
            }
        }
    }

    private fun applyLocale(language: AppLanguage) {
        if (Build.VERSION.SDK_INT < 33) return
        val manager = container.context.getSystemService(LocaleManager::class.java) ?: return
        manager.applicationLocales = when (language) {
            AppLanguage.SYSTEM -> LocaleList.getEmptyLocaleList()
            AppLanguage.SPANISH -> LocaleList.forLanguageTags("es")
            AppLanguage.ENGLISH -> LocaleList.forLanguageTags("en")
        }
    }

    fun backup() {
        scope.launch(container.dispatchers.io) {
            mutableState.update { it.copy(message = container.context.getString(R.string.settings_backup_creating), error = null) }
            val result = container.backupService.backup()
            result.onSuccess { artifact ->
                container.counters.backups.incrementAndGet()
                mutableState.update {
                    it.copy(
                        message = container.context.getString(
                            R.string.settings_backup_ready,
                            artifact.path,
                            artifact.byteSize
                        ),
                        backupPath = artifact.path
                    )
                }
            }.onFailure { throwable ->
                mutableState.update { it.copy(message = null, error = throwable.message) }
            }
        }
    }

    fun prepareRestore(uri: Uri) {
        scope.launch(container.dispatchers.io) {
            mutableState.update { it.copy(restoring = true, error = null, message = container.context.getString(R.string.settings_restore_verifying)) }
            val result = container.backupService.prepareRestore(uri)
            result.onSuccess { preparation ->
                mutableState.update {
                    it.copy(restoring = false, pendingRestore = preparation, message = null)
                }
            }.onFailure { throwable ->
                mutableState.update {
                    it.copy(restoring = false, message = null, error = throwable.message)
                }
            }
        }
    }

    fun confirmRestore() {
        val preparation = mutableState.value.pendingRestore ?: return
        scope.launch(container.dispatchers.io) {
            mutableState.update { it.copy(restoring = true, message = container.context.getString(R.string.settings_restore_running), error = null) }
            val result = container.backupService.restore(preparation)
            result.onSuccess { restore ->
                container.counters.restores.incrementAndGet()
                mutableState.update {
                    it.copy(
                        restoring = false,
                        pendingRestore = null,
                        message = if (restore.success) container.context.getString(R.string.settings_restore_done) else restore.message
                    )
                }
                refresh()
            }.onFailure { throwable ->
                mutableState.update {
                    it.copy(restoring = false, pendingRestore = null, error = throwable.message)
                }
            }
        }
    }

    fun cancelRestore() {
        mutableState.value.pendingRestore?.let { container.backupService.discard(it) }
        mutableState.update { it.copy(pendingRestore = null) }
    }

    fun resetCalibration() {
        scope.launch(container.dispatchers.io) {
            val result = container.calibrationService.reset()
            if (result.isSuccess) {
                mutableState.update { it.copy(calibration = null, message = container.context.getString(R.string.settings_calibration_cleared)) }
            } else {
                mutableState.update { it.copy(error = result.exceptionOrNull()?.message) }
            }
        }
    }

    fun clearMessage() = mutableState.update { it.copy(message = null, error = null) }

    fun close() = scope.cancel()
}
