package io.github.maxigp0.openbook

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import io.github.maxigp0.openbook.domain.model.NotebookId
import io.github.maxigp0.openbook.navigation.AppRoute
import io.github.maxigp0.openbook.ui.components.InAppToasts
import io.github.maxigp0.openbook.ui.editor.EditorControllerImpl
import io.github.maxigp0.openbook.ui.editor.EditorScreen
import io.github.maxigp0.openbook.ui.editor.EditorViewModel
import io.github.maxigp0.openbook.ui.editor.PageManagerScreen
import io.github.maxigp0.openbook.ui.library.LibraryScreen
import io.github.maxigp0.openbook.ui.library.LibraryViewModel
import io.github.maxigp0.openbook.ui.settings.AboutScreen
import io.github.maxigp0.openbook.ui.settings.CalibrationScreen
import io.github.maxigp0.openbook.ui.settings.DiagnosticsScreen
import io.github.maxigp0.openbook.ui.settings.DiagnosticsViewModel
import io.github.maxigp0.openbook.ui.settings.RecoveryScreen
import io.github.maxigp0.openbook.ui.settings.RecoveryViewModel
import io.github.maxigp0.openbook.ui.settings.SettingsScreen
import io.github.maxigp0.openbook.ui.settings.SettingsViewModel
import io.github.maxigp0.openbook.ui.settings.StylusCalibrationScreen
import kotlinx.coroutines.delay

private val LightColors = lightColorScheme(
    primary = Color(0xFF2456A6),
    secondary = Color(0xFF4A6572),
    tertiary = Color(0xFF8A5A12)
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFFA9C7FF),
    secondary = Color(0xFFB8C7D1),
    tertiary = Color(0xFFE0C080)
)

@Composable
fun OpenBookApp(container: AppContainer) {
    val startupReady by container.startupReady.collectAsState()
    var route by remember { mutableStateOf<AppRoute>(AppRoute.Library) }
    var recoveryRouteSet by remember { mutableStateOf(false) }

    val libraryViewModel = remember(container) { LibraryViewModel(container) }
    val libraryState by libraryViewModel.state.collectAsState()
    val settingsViewModel = remember(container) { SettingsViewModel(container) }
    val settingsState by settingsViewModel.state.collectAsState()
    val recoveryViewModel = remember(container) { RecoveryViewModel(container) }
    val recoveryState by recoveryViewModel.state.collectAsState()
    var toastMessage by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(Unit) {
        InAppToasts.messages.collect { toastMessage = it }
    }
    LaunchedEffect(toastMessage) {
        if (toastMessage != null) {
            delay(2400)
            toastMessage = null
        }
    }

    var editorViewModel by remember { mutableStateOf<EditorViewModel?>(null) }
    var editorNotebookId by remember { mutableStateOf<NotebookId?>(null) }

    LaunchedEffect(startupReady) {
        if (startupReady && !recoveryRouteSet) {
            recoveryRouteSet = true
            if (container.recoveryInfo.value?.unclean == true) route = AppRoute.Recovery
        }
    }
    LaunchedEffect(route) {
        when (route) {
            AppRoute.Library -> libraryViewModel.refresh()
            AppRoute.Settings -> settingsViewModel.refresh()
            AppRoute.Calibration -> settingsViewModel.refresh()
            AppRoute.Diagnostics -> Unit
            AppRoute.Recovery -> recoveryViewModel.refresh()
            else -> Unit
        }
    }
    DisposableEffect(Unit) {
        onDispose {
            libraryViewModel.close()
            settingsViewModel.close()
            recoveryViewModel.close()
            editorViewModel?.close()
        }
    }

    val openNotebook: (NotebookId) -> Unit = { id ->
        if (editorNotebookId != id || editorViewModel == null) {
            editorViewModel?.close()
            val vm = EditorViewModel(container)
            vm.openNotebook(id)
            editorViewModel = vm
            editorNotebookId = id
        }
        route = AppRoute.Editor(id)
    }
    val closeEditor = {
        editorViewModel?.close()
        editorViewModel = null
        editorNotebookId = null
        route = AppRoute.Library
    }

    BackHandler(enabled = route != AppRoute.Library) {
        route = when (val current = route) {
            is AppRoute.PageManager -> AppRoute.Editor(current.notebookId)
            is AppRoute.Editor -> {
                closeEditor()
                AppRoute.Library
            }

            else -> AppRoute.Library
        }
    }

    MaterialTheme(
        colorScheme = if (resolveDark(settingsState.settings.theme)) DarkColors else LightColors
    ) {
        Surface(modifier = Modifier.fillMaxSize()) {
            Box(modifier = Modifier.fillMaxSize()) {
            if (!startupReady) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            } else {
            when (val current = route) {
                AppRoute.Library -> LibraryScreen(
                    state = libraryState,
                    onOpenNotebook = openNotebook,
                    onSelectFolder = { libraryViewModel.selectFolder(it?.id) },
                    onCreateFolder = libraryViewModel::createFolder,
                    onCreateNotebook = libraryViewModel::createNotebook,
                    onRenameNotebook = libraryViewModel::renameNotebook,
                    onRenameFolder = libraryViewModel::renameFolder,
                    onDeleteNotebook = libraryViewModel::deleteNotebook,
                    onDeleteFolder = libraryViewModel::deleteFolder,
                    onSettings = { route = AppRoute.Settings },
                    onRecovery = { route = AppRoute.Recovery }
                )

                is AppRoute.Editor -> {
                    val vm = editorViewModel
                    if (vm == null) {
                        LoadingBox()
                    } else {
                        val state by vm.state.collectAsState()
                        val controller = remember(vm) { EditorControllerImpl(vm) }
                        EditorScreen(
                            state = state,
                            viewModel = vm,
                            controller = controller,
                            onBack = closeEditor,
                            onPageManager = { route = AppRoute.PageManager(current.notebookId) }
                        )
                    }
                }

                is AppRoute.PageManager -> {
                    val vm = editorViewModel
                    if (vm == null) {
                        LoadingBox()
                    } else {
                        val state by vm.state.collectAsState()
                        val controller = remember(vm) { EditorControllerImpl(vm) }
                        PageManagerScreen(
                            state = state,
                            onBack = { route = AppRoute.Editor(current.notebookId) },
                            onSelectPage = {
                                controller.requestPage(it)
                                route = AppRoute.Editor(current.notebookId)
                            },
                            onAddPage = { vm.addPage() },
                            onMovePage = vm::movePage,
                            onDeletePage = vm::deletePage
                        )
                    }
                }

                AppRoute.Settings -> SettingsScreen(
                    state = settingsState,
                    onBack = { route = AppRoute.Library },
                    onHandedness = settingsViewModel::setHandedness,
                    onTheme = settingsViewModel::setTheme,
                    onLanguage = settingsViewModel::setLanguage,
                    onCalibration = { route = AppRoute.Calibration },
                    onStylusCalibration = { route = AppRoute.StylusCalibration },
                    onPalmFilter = settingsViewModel::setPalmFilterEnabled,
                    onDiagnostics = { route = AppRoute.Diagnostics },
                    onAbout = { route = AppRoute.About },
                    onRecovery = { route = AppRoute.Recovery },
                    onBackup = settingsViewModel::backup,
                    onRestore = settingsViewModel::prepareRestore,
                    onConfirmRestore = settingsViewModel::confirmRestore,
                    onCancelRestore = settingsViewModel::cancelRestore,
                    onResetCalibration = settingsViewModel::resetCalibration
                )

                AppRoute.Calibration -> CalibrationScreen(
                    state = settingsState,
                    onBack = { route = AppRoute.Settings },
                    onReset = settingsViewModel::resetCalibration
                )

                AppRoute.StylusCalibration -> StylusCalibrationScreen(
                    container = container,
                    onBack = { route = AppRoute.Settings }
                )

                AppRoute.Diagnostics -> {
                    val diagnostics = remember(container) { DiagnosticsViewModel(container) }
                    val diagnosticsState by diagnostics.state.collectAsState()
                    LaunchedEffect(Unit) { diagnostics.refresh() }
                    DiagnosticsScreen(
                        state = diagnosticsState,
                        onBack = { route = AppRoute.Settings },
                        onExportBundle = diagnostics::exportBundle,
                        onDismissBundle = diagnostics::clearBundle
                    )
                }

                AppRoute.About -> AboutScreen(onBack = { route = AppRoute.Settings })

                AppRoute.Recovery -> RecoveryScreen(
                    state = recoveryState,
                    onBack = { route = AppRoute.Library },
                    onPromote = recoveryViewModel::promote,
                    onDiscard = recoveryViewModel::discard
                )
            }
            }
            toastMessage?.let { text ->
                Surface(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(24.dp),
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.inverseSurface,
                    contentColor = MaterialTheme.colorScheme.inverseOnSurface
                ) {
                    Text(
                        text = text,
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp),
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            }
            }
        }
    }
}

@Composable
private fun LoadingBox() {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        CircularProgressIndicator()
    }
}

@Composable
private fun resolveDark(mode: io.github.maxigp0.openbook.data.settings.ThemeMode): Boolean =
    when (mode) {
        io.github.maxigp0.openbook.data.settings.ThemeMode.SYSTEM -> isSystemInDarkTheme()
        io.github.maxigp0.openbook.data.settings.ThemeMode.LIGHT -> false
        io.github.maxigp0.openbook.data.settings.ThemeMode.DARK -> true
    }
