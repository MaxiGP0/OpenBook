package io.github.maxigp0.openbook.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import android.net.Uri
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.maxigp0.openbook.data.settings.AppLanguage
import io.github.maxigp0.openbook.data.settings.ThemeMode
import io.github.maxigp0.openbook.ui.components.SectionHeader
import androidx.compose.ui.platform.LocalContext
import android.content.Intent
import io.github.maxigp0.openbook.export.ShareFileProvider
import io.github.maxigp0.openbook.ui.editor.ShareLauncher

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    state: SettingsUiState,
    onBack: () -> Unit,
    onHandedness: (Boolean) -> Unit,
    onTheme: (ThemeMode) -> Unit,
    onLanguage: (AppLanguage) -> Unit,
    onCalibration: () -> Unit,
    onDiagnostics: () -> Unit,
    onAbout: () -> Unit,
    onRecovery: () -> Unit,
    onBackup: () -> Unit,
    onRestore: (Uri) -> Unit,
    onConfirmRestore: () -> Unit,
    onCancelRestore: () -> Unit,
    onResetCalibration: () -> Unit
) {
    val context = LocalContext.current
    val restoreLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri -> uri?.let(onRestore) }
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Ajustes") },
                navigationIcon = { TextButton(onClick = onBack) { Text("←") } }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
        ) {
            SectionHeader("Mano y tema")
            SettingRow("Mano izquierda") {
                Switch(
                    checked = state.settings.handednessLeft,
                    onCheckedChange = onHandedness
                )
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ThemeMode.entries.forEach { mode ->
                    FilterChip(
                        selected = state.settings.theme == mode,
                        onClick = { onTheme(mode) },
                        label = {
                            Text(
                                when (mode) {
                                    ThemeMode.SYSTEM -> "Sistema"
                                    ThemeMode.LIGHT -> "Claro"
                                    ThemeMode.DARK -> "Oscuro"
                                }
                            )
                        }
                    )
                }
            }
            SectionHeader("Idioma")
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                AppLanguage.entries.forEach { language ->
                    FilterChip(
                        selected = state.settings.language == language,
                        onClick = { onLanguage(language) },
                        label = {
                            Text(
                                when (language) {
                                    AppLanguage.SYSTEM -> "Sistema"
                                    AppLanguage.SPANISH -> "Español"
                                    AppLanguage.ENGLISH -> "English"
                                }
                            )
                        }
                    )
                }
            }
            SectionHeader("Palma")
            Card(modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    val calibration = state.calibration
                    Text(
                        if (calibration == null) {
                            "Sin calibración guardada; se usan los umbrales por defecto."
                        } else {
                            "Aceptar ≤ ${"%.3f".format(calibration.acceptThreshold)} · " +
                                "Rechazar ≥ ${"%.3f".format(calibration.rejectThreshold)} · " +
                                "gap ${"%.3f".format(calibration.gap)}"
                        },
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = onCalibration) { Text("Calibrar") }
                        OutlinedButton(onClick = onResetCalibration) { Text("Borrar calibración") }
                    }
                }
            }
            SectionHeader("Datos")
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(onClick = onBackup) { Text("Crear backup") }
                OutlinedButton(
                    onClick = { restoreLauncher.launch(arrayOf("*/*")) },
                    enabled = !state.restoring
                ) { Text("Restaurar") }
                OutlinedButton(onClick = onRecovery) { Text("Recuperación") }
            }
            state.backupPath?.let { path ->
                OutlinedButton(
                    onClick = {
                        runCatching {
                            val uri = ShareFileProvider.uri(context, java.io.File(path))
                            context.startActivity(
                                Intent.createChooser(
                                    ShareLauncher.shareIntent(uri, "application/zip"),
                                    "Compartir backup"
                                )
                            )
                        }
                    },
                    modifier = Modifier.padding(horizontal = 16.dp)
                ) { Text("Compartir backup") }
            }
            SectionHeader("Sistema")
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(onClick = onDiagnostics) { Text("Diagnóstico") }
                OutlinedButton(onClick = onAbout) { Text("Acerca de") }
            }
            state.message?.let {
                Text(
                    it,
                    modifier = Modifier.padding(16.dp),
                    style = MaterialTheme.typography.bodySmall
                )
            }
            state.error?.let {
                Text(
                    it,
                    modifier = Modifier.padding(16.dp),
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall
                )
            }
            Column(modifier = Modifier.padding(16.dp)) {}
        }
    }

    state.pendingRestore?.let { preparation ->
        val manifest = preparation.verification.manifest
        AlertDialog(
            onDismissRequest = onCancelRestore,
            title = { Text("Restaurar backup") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("El backup fue verificado; todavía no se escribió nada.")
                    Text("Cuadernos: ${manifest?.counts?.notebooks ?: 0}")
                    Text("Páginas: ${manifest?.counts?.pages ?: 0}")
                    Text("Elementos: ${manifest?.counts?.elements ?: 0}")
                    Text("Assets: ${manifest?.counts?.assets ?: 0}")
                    Text("Esquema: ${manifest?.schemaVersion ?: 0}")
                    Text("Entradas: ${preparation.verification.entries.size}")
                }
            },
            confirmButton = {
                TextButton(onClick = onConfirmRestore, enabled = !state.restoring) {
                    Text("Restaurar")
                }
            },
            dismissButton = {
                TextButton(onClick = onCancelRestore) { Text("Cancelar") }
            }
        )
    }
}

@Composable
private fun SettingRow(label: String, control: @Composable () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, modifier = Modifier.weight(1f))
        control()
    }
}
