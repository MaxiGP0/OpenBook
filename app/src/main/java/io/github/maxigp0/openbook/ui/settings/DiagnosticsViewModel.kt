package io.github.maxigp0.openbook.ui.settings

import io.github.maxigp0.openbook.AppContainer
import io.github.maxigp0.openbook.data.db.AssetDao
import io.github.maxigp0.openbook.data.db.ElementDao
import io.github.maxigp0.openbook.data.db.FolderDao
import io.github.maxigp0.openbook.data.db.NotebookDao
import io.github.maxigp0.openbook.data.db.PageDao
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class DiagnosticsUiState(
    val loading: Boolean = true,
    val build: String = "",
    val device: String = "",
    val schema: Int = -1,
    val quickCheck: Boolean? = null,
    val journalMode: String = "",
    val folders: Int = 0,
    val notebooks: Int = 0,
    val pages: Int = 0,
    val elements: Int = 0,
    val assets: Int = 0,
    val unclean: Boolean = false,
    val acceptThreshold: Float? = null,
    val rejectThreshold: Float? = null,
    val bundleBusy: Boolean = false,
    val bundlePath: String? = null,
    val error: String? = null
)

class DiagnosticsViewModel(private val container: AppContainer) {
    private val scope = CoroutineScope(SupervisorJob() + container.dispatchers.main)
    private val mutableState = MutableStateFlow(DiagnosticsUiState())
    val state: StateFlow<DiagnosticsUiState> = mutableState.asStateFlow()

    init {
        refresh()
    }

    fun refresh() {
        scope.launch(container.dispatchers.io) {
            mutableState.update { it.copy(loading = true, error = null) }
            runCatching {
                val db = container.database
                val writable = db.writableDatabase
                val calibration = container.calibrationRepository.active()
                val info = container.recoveryService.inspect()
                val quick = runCatching { db.quickCheck() }.getOrNull()
                mutableState.update {
                    it.copy(
                        loading = false,
                        build = "${io.github.maxigp0.openbook.BuildConfig.VERSION_NAME} " +
                            "(${io.github.maxigp0.openbook.BuildConfig.VERSION_CODE})",
                        device = "${android.os.Build.MANUFACTURER} ${android.os.Build.MODEL} · " +
                            "Android ${android.os.Build.VERSION.RELEASE}",
                        schema = db.userVersion(),
                        quickCheck = quick,
                        journalMode = db.journalMode(),
                        folders = FolderDao(writable).count(),
                        notebooks = NotebookDao(writable).count(),
                        pages = PageDao(writable).count(),
                        elements = ElementDao(writable).count(),
                        assets = AssetDao(writable).count(),
                        unclean = info.unclean,
                        acceptThreshold = calibration?.acceptThreshold,
                        rejectThreshold = calibration?.rejectThreshold
                    )
                }
            }.onFailure { throwable ->
                mutableState.update { it.copy(loading = false, error = throwable.message) }
            }
        }
    }

    fun close() = scope.cancel()

    fun exportBundle() {
        scope.launch(container.dispatchers.io) {
            mutableState.update { it.copy(bundleBusy = true, error = null) }
            val result = container.supportBundle.create()
            result.onSuccess { file ->
                mutableState.update {
                    it.copy(bundleBusy = false, bundlePath = file.path)
                }
            }.onFailure { throwable ->
                mutableState.update {
                    it.copy(bundleBusy = false, error = throwable.message)
                }
            }
        }
    }

    fun clearBundle() {
        mutableState.update { it.copy(bundlePath = null) }
    }
}
