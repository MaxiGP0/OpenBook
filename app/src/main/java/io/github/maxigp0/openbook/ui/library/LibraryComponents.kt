package io.github.maxigp0.openbook.ui.library

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.res.stringResource
import io.github.maxigp0.openbook.R
import io.github.maxigp0.openbook.domain.model.Folder
import io.github.maxigp0.openbook.domain.model.Notebook
import io.github.maxigp0.openbook.ui.components.AppAlertDialog
import io.github.maxigp0.openbook.ui.components.ColorSwatch
import io.github.maxigp0.openbook.ui.components.NotebookPalette

@Composable
fun FolderCard(
    folder: Folder,
    selected: Boolean,
    onOpen: () -> Unit,
    onRename: () -> Unit,
    onDelete: () -> Unit
) {
    var menu by remember { mutableStateOf(false) }
    Card(
        onClick = onOpen,
        colors = CardDefaults.cardColors(
            containerColor = if (selected) {
                Color(folder.color).copy(alpha = 0.22f)
            } else {
                MaterialTheme.colorScheme.surfaceVariant
            }
        ),
        modifier = Modifier
            .fillMaxWidth()
            .height(104.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(18.dp)
                        .padding(end = 6.dp)
                ) {
                    ColorSwatch(folder.color, selected = false, onClick = {})
                }
                Text(
                    text = folder.name,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Box {
                    TextButton(onClick = { menu = true }) { Text("⋯") }
                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                        DropdownMenuItem(text = { Text(stringResource(R.string.action_rename)) }, onClick = {
                            menu = false
                            onRename()
                        })
                        DropdownMenuItem(text = { Text(stringResource(R.string.action_delete)) }, onClick = {
                            menu = false
                            onDelete()
                        })
                    }
                }
            }
            Text(
                text = if (selected) stringResource(R.string.library_folder_selected)
                else stringResource(R.string.library_folder),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
fun NotebookCard(
    notebook: Notebook,
    onOpen: () -> Unit,
    onRename: () -> Unit,
    onDelete: () -> Unit
) {
    var menu by remember { mutableStateOf(false) }
    Card(
        onClick = onOpen,
        modifier = Modifier
            .fillMaxWidth()
            .height(156.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(26.dp)
                        .padding(end = 8.dp)
                ) {
                    ColorSwatch(notebook.color, selected = false, onClick = {})
                }
                Text(
                    text = notebook.title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Box {
                    TextButton(onClick = { menu = true }) { Text("⋯") }
                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                        DropdownMenuItem(text = { Text(stringResource(R.string.action_rename)) }, onClick = {
                            menu = false
                            onRename()
                        })
                        DropdownMenuItem(text = { Text(stringResource(R.string.action_delete)) }, onClick = {
                            menu = false
                            onDelete()
                        })
                    }
                }
            }
            Text(
                text = stringResource(
                    R.string.library_notebook_dimensions,
                    if (notebook.pageSize.orientation == io.github.maxigp0.openbook.domain.model.Orientation.LANDSCAPE) {
                        notebook.pageSize.heightMm.toInt()
                    } else {
                        notebook.pageSize.widthMm.toInt()
                    },
                    if (notebook.pageSize.orientation == io.github.maxigp0.openbook.domain.model.Orientation.LANDSCAPE) {
                        notebook.pageSize.widthMm.toInt()
                    } else {
                        notebook.pageSize.heightMm.toInt()
                    },
                    templateLabel(notebook.defaultTemplate)
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
fun CreateNotebookDialog(onCreate: (String, Int) -> Unit, onDismiss: () -> Unit) {
    NameColorDialog(
        title = stringResource(R.string.library_new_notebook_title),
        initialName = stringResource(R.string.default_notebook_name),
        confirmLabel = stringResource(R.string.action_create),
        onConfirm = onCreate,
        onDismiss = onDismiss
    )
}

@Composable
fun CreateFolderDialog(onCreate: (String, Int) -> Unit, onDismiss: () -> Unit) {
    NameColorDialog(
        title = stringResource(R.string.library_new_folder_title),
        initialName = stringResource(R.string.default_folder_name),
        confirmLabel = stringResource(R.string.action_create),
        onConfirm = onCreate,
        onDismiss = onDismiss
    )
}

@Composable
fun RenameDialog(initial: String, title: String, onRename: (String) -> Unit, onDismiss: () -> Unit) {
    var name by remember { mutableStateOf(initial) }
    AppAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        },
        confirmButton = {
            TextButton(onClick = { onRename(name); onDismiss() }, enabled = name.isNotBlank()) {
                Text(stringResource(R.string.action_save))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } }
    )
}

@Composable
private fun templateLabel(template: io.github.maxigp0.openbook.domain.model.PaperTemplate): String =
    stringResource(
        when (template) {
            io.github.maxigp0.openbook.domain.model.PaperTemplate.PLAIN -> R.string.template_plain
            io.github.maxigp0.openbook.domain.model.PaperTemplate.RULED -> R.string.template_ruled
            io.github.maxigp0.openbook.domain.model.PaperTemplate.GRID -> R.string.template_grid
        }
    )

@Composable
private fun NameColorDialog(
    title: String,
    initialName: String,
    confirmLabel: String,
    onConfirm: (String, Int) -> Unit,
    onDismiss: () -> Unit
) {
    var name by remember { mutableStateOf(initialName) }
    var color by remember { mutableStateOf(NotebookPalette.first()) }
    AppAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    NotebookPalette.forEach { swatch ->
                        ColorSwatch(swatch, selected = color == swatch, onClick = { color = swatch })
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(name, color); onDismiss() }, enabled = name.isNotBlank()) {
                Text(confirmLabel)
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } }
    )
}
