package io.github.maxigp0.openbook.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.res.stringResource
import io.github.maxigp0.openbook.R
import io.github.maxigp0.openbook.data.settings.AppLanguage
import io.github.maxigp0.openbook.data.settings.ThemeMode
import io.github.maxigp0.openbook.ui.components.SectionHeader
import androidx.compose.ui.platform.LocalContext
import android.content.Intent
import io.github.maxigp0.openbook.export.ShareFileProvider
import io.github.maxigp0.openbook.ui.editor.ShareLauncher
import io.github.maxigp0.openbook.ui.components.AppAlertDialog
import io.github.maxigp0.openbook.ui.components.showToast

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    state: SettingsUiState,
    onBack: () -> Unit,
    onHandedness: (Boolean) -> Unit,
    onTheme: (ThemeMode) -> Unit,
    onLanguage: (AppLanguage) -> Unit,
    onCalibration: () -> Unit,
    onStylusCalibration: () -> Unit,
    onPalmFilter: (Boolean) -> Unit,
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
    LaunchedEffect(state.message, state.error) {
        showToast(context, state.error ?: state.message)
    }
    val restoreLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri -> uri?.let(onRestore) }
    Box(modifier = Modifier.fillMaxSize()) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.settings_title)) },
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
            SectionHeader(stringResource(R.string.settings_hand_theme))
            SettingRow(stringResource(R.string.settings_left_hand)) {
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
                                    ThemeMode.SYSTEM -> stringResource(R.string.settings_system)
                                    ThemeMode.LIGHT -> stringResource(R.string.settings_light)
                                    ThemeMode.DARK -> stringResource(R.string.settings_dark)
                                }
                            )
                        }
                    )
                }
            }
            SectionHeader(stringResource(R.string.settings_language))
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
                                    AppLanguage.SYSTEM -> stringResource(R.string.settings_system)
                                    AppLanguage.SPANISH -> stringResource(R.string.settings_spanish)
                                    AppLanguage.ENGLISH -> stringResource(R.string.settings_english)
                                }
                            )
                        }
                    )
                }
            }
            SectionHeader(stringResource(R.string.settings_palm))
            Card(modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    val calibration = state.calibration
                    Text(
                        if (calibration == null) {
                            stringResource(R.string.settings_no_calibration)
                        } else {
                            stringResource(
                                R.string.settings_calibration_summary,
                                calibration.acceptThreshold,
                                calibration.rejectThreshold,
                                calibration.gap
                            )
                        },
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = onCalibration) { Text(stringResource(R.string.action_calibrate)) }
                        OutlinedButton(onClick = onResetCalibration) { Text(stringResource(R.string.action_reset_calibration)) }
                    }
                    OutlinedButton(onClick = onStylusCalibration) {
                        Text(stringResource(R.string.stylus_calibration_title))
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            stringResource(R.string.settings_palm_filter),
                            modifier = Modifier.weight(1f)
                        )
                        Switch(
                            checked = state.settings.palmFilterEnabled,
                            onCheckedChange = onPalmFilter
                        )
                    }
                }
            }
            SectionHeader(stringResource(R.string.settings_data))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(onClick = onBackup) { Text(stringResource(R.string.action_create_backup)) }
                OutlinedButton(
                    onClick = { restoreLauncher.launch(arrayOf("*/*")) },
                    enabled = !state.restoring
                ) { Text(stringResource(R.string.action_restore)) }
                OutlinedButton(onClick = onRecovery) { Text(stringResource(R.string.action_recovery)) }
            }
            state.backupPath?.let { path ->
                OutlinedButton(
                    onClick = {
                        runCatching {
                            val uri = ShareFileProvider.uri(context, java.io.File(path))
                            context.startActivity(
                                Intent.createChooser(
                                    ShareLauncher.shareIntent(uri, "application/zip"),
                                    context.getString(R.string.settings_share_backup_title)
                                )
                            )
                        }
                    },
                    modifier = Modifier.padding(horizontal = 16.dp)
                ) { Text(stringResource(R.string.action_share_backup)) }
            }
            SectionHeader(stringResource(R.string.settings_system_section))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(onClick = onDiagnostics) { Text(stringResource(R.string.action_diagnostics)) }
                OutlinedButton(onClick = onAbout) { Text(stringResource(R.string.action_about)) }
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
        AppAlertDialog(
            onDismissRequest = onCancelRestore,
            title = { Text(stringResource(R.string.settings_restore_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(stringResource(R.string.settings_restore_verified))
                    Text(stringResource(R.string.settings_restore_notebooks, manifest?.counts?.notebooks ?: 0))
                    Text(stringResource(R.string.settings_restore_pages, manifest?.counts?.pages ?: 0))
                    Text(stringResource(R.string.settings_restore_elements, manifest?.counts?.elements ?: 0))
                    Text(stringResource(R.string.settings_restore_assets, manifest?.counts?.assets ?: 0))
                    Text(stringResource(R.string.settings_restore_schema, manifest?.schemaVersion ?: 0))
                    Text(stringResource(R.string.settings_restore_entries, preparation.verification.entries.size))
                }
            },
            confirmButton = {
                TextButton(onClick = onConfirmRestore, enabled = !state.restoring) {
                    Text(stringResource(R.string.action_restore))
                }
            },
            dismissButton = {
                TextButton(onClick = onCancelRestore) { Text(stringResource(R.string.action_cancel)) }
            }
        )
    }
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
