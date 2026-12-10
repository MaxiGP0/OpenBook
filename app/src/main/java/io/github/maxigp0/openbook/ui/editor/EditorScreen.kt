package io.github.maxigp0.openbook.ui.editor

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.res.stringResource
import io.github.maxigp0.openbook.R
import androidx.compose.ui.viewinterop.AndroidView
import io.github.maxigp0.openbook.domain.model.Tool
import io.github.maxigp0.openbook.export.ShareFileProvider
import io.github.maxigp0.openbook.render.PageCanvasView
import io.github.maxigp0.openbook.render.input.RootInputGate
import io.github.maxigp0.openbook.ui.components.AppAlertDialog
import io.github.maxigp0.openbook.ui.components.showToast

@Composable
fun EditorScreen(
    state: EditorUiState,
    viewModel: EditorViewModel,
    controller: EditorControllerImpl,
    onBack: () -> Unit,
    onPageManager: () -> Unit
) {
    val context = LocalContext.current
    LaunchedEffect(state.error, state.exportMessage) {
        showToast(context, state.error ?: state.exportMessage)
    }
    var textDialog by remember { mutableStateOf(false) }
    LaunchedEffect(state.cacheEpoch, state.loading, state.pages.size) {
        if (!state.loading) controller.refreshView()
    }
    LaunchedEffect(state.palmFilterEnabled) {
        controller.refreshView()
    }
    LaunchedEffect(state.loading) {
        if (!state.loading) {
            state.activePage?.let { controller.requestPage(it.id) }
        }
    }
    DisposableEffect(Unit) {
        onDispose { controller.detach() }
    }
    AttachInputGate(state.palmFilterEnabled)

    Scaffold(
        topBar = {
            EditorChrome(
                state = state,
                onBack = onBack,
                onPageManager = onPageManager,
                onUndo = viewModel::undo,
                onRedo = viewModel::redo,
                onTool = { tool: Tool -> controller.setTool(tool) },
                onText = { textDialog = true },
                onExport = { png ->
                    if (png) viewModel.exportPagePng() else viewModel.exportNotebookPdf()
                },
                onLayer = controller::setActiveLayer
            )
        }
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { viewContext ->
                    PageCanvasView(viewContext).also { view ->
                        view.onPageChanged = viewModel::onPageChanged
                        controller.attach(view)
                    }
                },
                update = { view ->
                    controller.attach(view)
                }
            )
            if (state.loading || state.document == null) {
                CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
            }
            state.error?.let { message ->
                Text(
                    text = message,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(16.dp)
                )
            }
            if (textDialog) {
                TextEditorOverlay(
                    initialText = "",
                    onConfirm = { text ->
                        state.activePage?.id?.let { viewModel.addText(it, text) }
                    },
                    onDismiss = { textDialog = false }
                )
            }
            if (state.exporting) {
                CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
            }
            state.exportPath?.let { path ->
                AppAlertDialog(
                    onDismissRequest = viewModel::clearExport,
                    title = { Text(stringResource(R.string.editor_export_ready)) },
                    text = { Text(state.exportMessage ?: stringResource(R.string.editor_export_ready)) },
                    confirmButton = {
                        TextButton(onClick = {
                            runCatching {
                                val uri = ShareFileProvider.uri(context, java.io.File(path))
                                context.startActivity(
                                    Intent.createChooser(
                                        ShareLauncher.shareIntent(uri, state.exportMime),
                                        context.getString(R.string.editor_export_share_title)
                                    )
                                )
                            }
                            viewModel.clearExport()
                        }) { Text(stringResource(R.string.action_share)) }
                    },
                    dismissButton = {
                        TextButton(onClick = viewModel::clearExport) { Text(stringResource(R.string.action_close)) }
                    }
                )
            }
        }
    }
}

@Composable
private fun AttachInputGate(palmFilterEnabled: Boolean) {
    val context = LocalContext.current
    val activity = context.findActivity()
    val density = LocalDensity.current
    DisposableEffect(activity, palmFilterEnabled) {
        if (activity == null) return@DisposableEffect onDispose { }
        val gate = RootInputGate()
        gate.palmFilterEnabled = palmFilterEnabled
        gate.attach(
            activity = activity,
            chromeBounds = {
                // The UI is rotated -90° inside the landscape window, so the
                // editor chrome (content top) is the left strip on screen.
                val chrome = with(density) { 176.dp.toPx() }
                val height = activity.window.decorView.height.toFloat()
                io.github.maxigp0.openbook.domain.model.Rect(0f, 0f, chrome, height)
            },
            canvasBounds = {
                val chrome = with(density) { 176.dp.toPx() }
                val width = activity.window.decorView.width.toFloat()
                val height = activity.window.decorView.height.toFloat()
                io.github.maxigp0.openbook.domain.model.Rect(chrome, 0f, width, height)
            }
        )
        onDispose { gate.detach(activity) }
    }
}

private fun Context.findActivity(): Activity? {
    var current: Context? = this
    while (current is ContextWrapper) {
        if (current is Activity) return current
        current = current.baseContext
    }
    return current as? Activity
}
