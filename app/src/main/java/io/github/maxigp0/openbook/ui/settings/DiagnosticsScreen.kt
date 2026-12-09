package io.github.maxigp0.openbook.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DiagnosticsScreen(state: DiagnosticsUiState, onBack: () -> Unit) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Diagnóstico") },
                navigationIcon = { TextButton(onClick = onBack) { Text("←") } }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text("Aplicación", style = MaterialTheme.typography.titleMedium)
                    Text("Build: ${state.build}")
                    Text("Dispositivo: ${state.device}")
                    Text("Cierre sucio: ${if (state.unclean) "sí" else "no"}")
                }
            }
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text("Base de datos", style = MaterialTheme.typography.titleMedium)
                    Text("Esquema: ${state.schema}")
                    Text("Journal: ${state.journalMode}")
                    Text("quick_check: ${state.quickCheck ?: "—"}")
                    Text("Carpetas: ${state.folders} · Cuadernos: ${state.notebooks}")
                    Text("Páginas: ${state.pages} · Elementos: ${state.elements}")
                    Text("Assets: ${state.assets}")
                }
            }
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text("Palma", style = MaterialTheme.typography.titleMedium)
                    Text(
                        if (state.acceptThreshold == null) {
                            "Sin calibración; umbrales por defecto 0.08 / 0.23"
                        } else {
                            "Aceptar ${"%.3f".format(state.acceptThreshold)} · " +
                                "Rechazar ${"%.3f".format(state.rejectThreshold ?: 0f)}"
                        }
                    )
                }
            }
            state.error?.let {
                Text(it, color = MaterialTheme.colorScheme.error)
            }
        }
    }
}
