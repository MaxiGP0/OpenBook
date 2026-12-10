package io.github.maxigp0.openbook.ui.editor

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LocalContentColor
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.maxigp0.openbook.R
import io.github.maxigp0.openbook.domain.command.SaveState
import io.github.maxigp0.openbook.domain.model.Tool

private val InkColors = listOf(
    0xFF1A1A24.toInt(),
    0xFF2456A6.toInt(),
    0xFFC0392B.toInt(),
    0xFF1F7A4D.toInt(),
    0xFFB45A00.toInt(),
    0xFF6A3FB5.toInt(),
    0xFFFFC93C.toInt()
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditorChrome(
    state: EditorUiState,
    onBack: () -> Unit,
    onPageManager: () -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onTool: (Tool) -> Unit,
    onInkColor: (Int) -> Unit,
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
                Box {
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
                Box {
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
                .background(MaterialTheme.colorScheme.surface)
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 12.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            ToolButton(Tool.PEN, state.tool == Tool.PEN) { onTool(Tool.PEN) }
            ToolButton(Tool.HIGHLIGHTER, state.tool == Tool.HIGHLIGHTER) { onTool(Tool.HIGHLIGHTER) }
            ToolButton(Tool.ERASER, state.tool == Tool.ERASER) { onTool(Tool.ERASER) }
            ToolButton(Tool.TEXT, state.tool == Tool.TEXT) { onText() }
            ToolButton(Tool.HAND, state.tool == Tool.HAND) { onTool(Tool.HAND) }
            Spacer(
                modifier = Modifier
                    .width(1.dp)
                    .height(24.dp)
                    .background(MaterialTheme.colorScheme.outlineVariant)
            )
            InkColors.forEach { color ->
                ColorDot(color, selected = state.inkColor == color) { onInkColor(color) }
            }
        }
    }
}

@Composable
private fun ToolButton(tool: Tool, selected: Boolean, onClick: () -> Unit) {
    val label = stringResource(
        when (tool) {
            Tool.PEN -> R.string.editor_tool_pen
            Tool.HIGHLIGHTER -> R.string.editor_tool_highlighter
            Tool.ERASER -> R.string.editor_tool_eraser
            Tool.TEXT -> R.string.editor_tool_text
            Tool.HAND -> R.string.editor_tool_hand
            else -> R.string.editor_tool_pen
        }
    )
    val shape = RoundedCornerShape(10.dp)
    Box(
        modifier = Modifier
            .size(40.dp)
            .clip(shape)
            .background(
                if (selected) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent
            )
            .border(
                1.dp,
                if (selected) Color.Transparent else MaterialTheme.colorScheme.outlineVariant,
                shape
            )
            .clickable(onClick = onClick)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center
    ) {
        ToolIcon(tool)
    }
}

@Composable
private fun ToolIcon(tool: Tool) {
    val tint = LocalContentColor.current
    Canvas(modifier = Modifier.size(20.dp)) {
        val w = size.width
        val h = size.height
        val stroke = w * 0.14f
        when (tool) {
            Tool.PEN -> {
                drawLine(
                    color = tint,
                    start = Offset(w * 0.2f, h * 0.8f),
                    end = Offset(w * 0.74f, h * 0.22f),
                    strokeWidth = stroke,
                    cap = StrokeCap.Round
                )
                val nib = Path().apply {
                    moveTo(w * 0.1f, h * 0.9f)
                    lineTo(w * 0.24f, h * 0.62f)
                    lineTo(w * 0.38f, h * 0.74f)
                    close()
                }
                drawPath(nib, tint)
            }

            Tool.HIGHLIGHTER -> {
                drawLine(
                    color = tint,
                    start = Offset(w * 0.3f, h * 0.72f),
                    end = Offset(w * 0.76f, h * 0.24f),
                    strokeWidth = w * 0.3f,
                    cap = StrokeCap.Round
                )
                drawLine(
                    color = tint,
                    start = Offset(w * 0.12f, h * 0.88f),
                    end = Offset(w * 0.3f, h * 0.7f),
                    strokeWidth = w * 0.16f,
                    cap = StrokeCap.Round
                )
            }

            Tool.ERASER -> {
                rotate(degrees = -35f) {
                    drawRoundRect(
                        color = tint,
                        topLeft = Offset(w * 0.2f, h * 0.36f),
                        size = Size(w * 0.64f, h * 0.28f),
                        cornerRadius = CornerRadius(w * 0.06f),
                        style = Stroke(width = stroke)
                    )
                }
            }

            Tool.TEXT -> {
                drawLine(
                    color = tint,
                    start = Offset(w * 0.2f, h * 0.24f),
                    end = Offset(w * 0.8f, h * 0.24f),
                    strokeWidth = stroke,
                    cap = StrokeCap.Round
                )
                drawLine(
                    color = tint,
                    start = Offset(w * 0.5f, h * 0.24f),
                    end = Offset(w * 0.5f, h * 0.82f),
                    strokeWidth = stroke,
                    cap = StrokeCap.Round
                )
            }

            Tool.HAND -> {
                val cx = w / 2f
                val cy = h / 2f
                val arm = w * 0.3f
                drawLine(tint, Offset(cx, cy - arm), Offset(cx, cy + arm), stroke, StrokeCap.Round)
                drawLine(tint, Offset(cx - arm, cy), Offset(cx + arm, cy), stroke, StrokeCap.Round)
                drawLine(tint, Offset(cx, cy - arm), Offset(cx - w * 0.1f, cy - arm + h * 0.12f), stroke, StrokeCap.Round)
                drawLine(tint, Offset(cx, cy - arm), Offset(cx + w * 0.1f, cy - arm + h * 0.12f), stroke, StrokeCap.Round)
                drawLine(tint, Offset(cx, cy + arm), Offset(cx - w * 0.1f, cy + arm - h * 0.12f), stroke, StrokeCap.Round)
                drawLine(tint, Offset(cx, cy + arm), Offset(cx + w * 0.1f, cy + arm - h * 0.12f), stroke, StrokeCap.Round)
            }

            else -> drawCircle(tint, radius = w * 0.18f)
        }
    }
}

@Composable
private fun ColorDot(color: Int, selected: Boolean, onClick: () -> Unit) {
    val ring = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
    Box(
        modifier = Modifier
            .size(30.dp)
            .clip(CircleShape)
            .border(if (selected) 2.dp else 1.dp, ring, CircleShape)
            .padding(5.dp)
            .clip(CircleShape)
            .background(Color(color))
            .clickable(onClick = onClick)
    )
}

@Composable
private fun saveLabel(state: SaveState): String = when (state) {
    SaveState.Saved -> stringResource(R.string.editor_saved)
    SaveState.PendingDraft -> stringResource(R.string.editor_saving_draft)
    is SaveState.PendingElements -> stringResource(R.string.editor_saving_elements, state.count)
    SaveState.Blocked -> stringResource(R.string.editor_write_blocked)
}
