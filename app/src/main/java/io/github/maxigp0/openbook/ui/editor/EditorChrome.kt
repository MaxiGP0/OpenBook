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
                    Text(state.notebook?.title ?: "Cuaderno", style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = "Página ${state.activePageIndex + 1}/${state.pages.size.coerceAtLeast(1)} · " +
                            saveLabel(state.saveState),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            navigationIcon = { TextButton(onClick = onBack) { Text("←") } },
            actions = {
                TextButton(onClick = onUndo, enabled = state.canUndo) { Text("Deshacer") }
                TextButton(onClick = onRedo, enabled = state.canRedo) { Text("Rehacer") }
                androidx.compose.foundation.layout.Box {
                    TextButton(onClick = { exportOpen = true }) { Text("Exportar") }
                    DropdownMenu(expanded = exportOpen, onDismissRequest = { exportOpen = false }) {
                        DropdownMenuItem(
                            text = { Text("Página a PNG") },
                            onClick = { exportOpen = false; onExport(true) }
                        )
                        DropdownMenuItem(
                            text = { Text("Cuaderno a PDF") },
                            onClick = { exportOpen = false; onExport(false) }
                        )
                    }
                }
                TextButton(onClick = onPageManager) { Text("Páginas") }
                androidx.compose.foundation.layout.Box {
                    TextButton(onClick = { layersOpen = true }) {
                        Text(state.activeLayers.firstOrNull { it.id == state.activeLayerId }?.name ?: "Capa")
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
            ToolChip("Bolígrafo", state.tool == Tool.PEN) { onTool(Tool.PEN) }
            ToolChip("Resaltador", state.tool == Tool.HIGHLIGHTER) { onTool(Tool.HIGHLIGHTER) }
            ToolChip("Borrador", state.tool == Tool.ERASER) { onTool(Tool.ERASER) }
            ToolChip("Texto", state.tool == Tool.TEXT) { onText() }
            ToolChip("Mano", state.tool == Tool.HAND) { onTool(Tool.HAND) }
        }
    }
}

@Composable
private fun ToolChip(label: String, selected: Boolean, onClick: () -> Unit) {
    FilterChip(selected = selected, onClick = onClick, label = { Text(label) })
}

private fun saveLabel(state: SaveState): String = when (state) {
    SaveState.Saved -> "guardado"
    SaveState.PendingDraft -> "guardando trazo"
    is SaveState.PendingElements -> "guardando ${state.count}"
    SaveState.Blocked -> "escritura bloqueada"
}
