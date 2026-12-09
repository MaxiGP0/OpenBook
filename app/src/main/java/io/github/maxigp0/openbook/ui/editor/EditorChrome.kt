package io.github.maxigp0.openbook.ui.editor

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.res.stringResource
import io.github.maxigp0.openbook.R
import io.github.maxigp0.openbook.domain.command.SaveState
import io.github.maxigp0.openbook.domain.model.Tool

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditorChrome(
    state: EditorUiState,
    onBack: () -> Unit,
    onPageManager: () -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onTool: (Tool) -> Unit,
    onText: () -> Unit,
    onExport: (Boolean) -> Unit,
    onLayer: (io.github.maxigp0.openbook.domain.model.LayerId) -> Unit
) {
    var layersOpen by remember { mutableStateOf(false) }
    var exportOpen by remember { mutableStateOf(false) }
    Column {
        TopAppBar(
            title = {
                Column {
                    Text(state.notebook?.title ?: stringResource(R.string.default_notebook_name), style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = stringResource(
                            R.string.editor_page_status,
                            state.activePageIndex + 1,
                            state.pages.size.coerceAtLeast(1),
                            saveLabel(state.saveState)
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            navigationIcon = { TextButton(onClick = onBack) { Text("←") } },
            actions = {
                TextButton(onClick = onUndo, enabled = state.canUndo) { Text(stringResource(R.string.action_undo)) }
                TextButton(onClick = onRedo, enabled = state.canRedo) { Text(stringResource(R.string.action_redo)) }
                androidx.compose.foundation.layout.Box {
                    TextButton(onClick = { exportOpen = true }) { Text(stringResource(R.string.action_export)) }
                    DropdownMenu(expanded = exportOpen, onDismissRequest = { exportOpen = false }) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.editor_page_to_png)) },
                            onClick = { exportOpen = false; onExport(true) }
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.editor_notebook_to_pdf)) },
                            onClick = { exportOpen = false; onExport(false) }
                        )
                    }
                }
                TextButton(onClick = onPageManager) { Text(stringResource(R.string.editor_pages)) }
                androidx.compose.foundation.layout.Box {
                    TextButton(onClick = { layersOpen = true }) {
                        Text(state.activeLayers.firstOrNull { it.id == state.activeLayerId }?.name ?: stringResource(R.string.editor_layer))
                    }
                    DropdownMenu(expanded = layersOpen, onDismissRequest = { layersOpen = false }) {
                        state.activeLayers.asReversed().forEach { layer ->
                            DropdownMenuItem(
                                text = { Text(layer.name + if (layer.id == state.activeLayerId) " ✓" else "") },
                                onClick = {
                                    layersOpen = false
                                    onLayer(layer.id)
                                }
                            )
                        }
                    }
                }
            }
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 12.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            ToolChip(stringResource(R.string.editor_tool_pen), state.tool == Tool.PEN) { onTool(Tool.PEN) }
            ToolChip(stringResource(R.string.editor_tool_highlighter), state.tool == Tool.HIGHLIGHTER) { onTool(Tool.HIGHLIGHTER) }
            ToolChip(stringResource(R.string.editor_tool_eraser), state.tool == Tool.ERASER) { onTool(Tool.ERASER) }
            ToolChip(stringResource(R.string.editor_tool_text), state.tool == Tool.TEXT) { onText() }
            ToolChip(stringResource(R.string.editor_tool_hand), state.tool == Tool.HAND) { onTool(Tool.HAND) }
        }
    }
}

@Composable
private fun ToolChip(label: String, selected: Boolean, onClick: () -> Unit) {
    FilterChip(selected = selected, onClick = onClick, label = { Text(label) })
}

@Composable
private fun saveLabel(state: SaveState): String = when (state) {
    SaveState.Saved -> stringResource(R.string.editor_saved)
    SaveState.PendingDraft -> stringResource(R.string.editor_saving_draft)
    is SaveState.PendingElements -> stringResource(R.string.editor_saving_elements, state.count)
    SaveState.Blocked -> stringResource(R.string.editor_write_blocked)
}
