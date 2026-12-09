package io.github.maxigp0.openbook.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RecoveryScreen(
    state: RecoveryUiState,
    onBack: () -> Unit,
    onPromote: () -> Unit,
    onDiscard: () -> Unit
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Recuperación") },
                navigationIcon = { TextButton(onClick = onBack) { Text("←") } }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            val info = state.info
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        if (info?.unclean == true) "La sesión anterior no cerró limpiamente"
                        else "No hay cierre sucio pendiente",
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text("Cuadernos: ${info?.notebooks ?: 0}")
                    Text("Páginas: ${info?.pages ?: 0}")
                    Text("Elementos confirmados: ${info?.confirmedElements ?: 0}")
                    Text("Borradores pendientes: ${info?.drafts?.size ?: 0}")
                    info?.sessionId?.let { Text("Sesión: $it", style = MaterialTheme.typography.bodySmall) }
                }
            }
            if (state.busy) CircularProgressIndicator()
            Text(
                "Los trazos confirmados ya están en SQLite. Al recuperar, cada borrador se convierte " +
                    "en un trazo confirmado; al descartar se elimina sin tocar lo confirmado.",
                style = MaterialTheme.typography.bodySmall
            )
            Button(onClick = onPromote, enabled = !state.busy) { Text("Recuperar borradores") }
            OutlinedButton(onClick = onDiscard, enabled = !state.busy) { Text("Descartar borradores") }
            state.message?.let { Text(it, color = MaterialTheme.colorScheme.primary) }
            state.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        }
    }
}
