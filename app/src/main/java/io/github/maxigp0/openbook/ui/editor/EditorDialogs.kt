package io.github.maxigp0.openbook.ui.editor

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.res.stringResource
import io.github.maxigp0.openbook.R
import io.github.maxigp0.openbook.domain.model.PaperTemplate

@Composable
fun PageTemplateDialog(
    onConfirm: (PaperTemplate) -> Unit,
    onDismiss: () -> Unit
) {
    var template by remember { mutableStateOf(PaperTemplate.RULED) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.editor_page_template_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                PaperTemplate.entries.forEach { option ->
                    FilterChip(
                        selected = template == option,
                        onClick = { template = option },
                        label = {
                            Text(
                                when (option) {
                                    PaperTemplate.PLAIN -> stringResource(R.string.template_plain)
                                    PaperTemplate.RULED -> stringResource(R.string.template_ruled)
                                    PaperTemplate.GRID -> stringResource(R.string.template_grid)
                                }
                            )
                        }
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(template); onDismiss() }) { Text(stringResource(R.string.action_add)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } }
    )
}
