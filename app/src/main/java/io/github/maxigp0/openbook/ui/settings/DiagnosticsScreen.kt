package io.github.maxigp0.openbook.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.res.stringResource
import io.github.maxigp0.openbook.R
import androidx.compose.ui.platform.LocalContext
import android.content.Intent
import io.github.maxigp0.openbook.export.ShareFileProvider
import io.github.maxigp0.openbook.ui.components.AppAlertDialog
import io.github.maxigp0.openbook.ui.editor.ShareLauncher

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DiagnosticsScreen(
    state: DiagnosticsUiState,
    onBack: () -> Unit,
    onExportBundle: () -> Unit,
    onDismissBundle: () -> Unit
) {
    val context = LocalContext.current
    Box(modifier = Modifier.fillMaxSize()) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.diagnostics_title)) },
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
                    Text(stringResource(R.string.diagnostics_app), style = MaterialTheme.typography.titleMedium)
                    Text(stringResource(R.string.diagnostics_build, state.build))
                    Text(stringResource(R.string.diagnostics_device, state.device))
                    Text(
                        stringResource(
                            R.string.diagnostics_unclean,
                            if (state.unclean) stringResource(R.string.diagnostics_yes)
                            else stringResource(R.string.diagnostics_no)
                        )
                    )
                }
            }
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(stringResource(R.string.diagnostics_database), style = MaterialTheme.typography.titleMedium)
                    Text(stringResource(R.string.diagnostics_schema, state.schema))
                    Text(stringResource(R.string.diagnostics_journal, state.journalMode))
                    Text("quick_check: ${state.quickCheck ?: "—"}")
                    Text(stringResource(R.string.diagnostics_counts, state.folders, state.notebooks))
                    Text(stringResource(R.string.diagnostics_pages, state.pages, state.elements))
                    Text(stringResource(R.string.diagnostics_assets, state.assets))
                }
            }
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(stringResource(R.string.diagnostics_palm), style = MaterialTheme.typography.titleMedium)
                    Text(
                        if (state.acceptThreshold == null) {
                            stringResource(R.string.diagnostics_no_calibration)
                        } else {
                            stringResource(
                                R.string.diagnostics_calibration,
                                state.acceptThreshold,
                                state.rejectThreshold ?: 0f
                            )
                        }
                    )
                }
            }
            state.error?.let {
                Text(it, color = MaterialTheme.colorScheme.error)
            }
            Button(onClick = onExportBundle, enabled = !state.bundleBusy) {
                Text(
                    if (state.bundleBusy) stringResource(R.string.diagnostics_bundle_busy)
                    else stringResource(R.string.diagnostics_bundle_export)
                )
            }
        }
    }
    state.bundlePath?.let { path ->
        AppAlertDialog(
            onDismissRequest = onDismissBundle,
            title = { Text(stringResource(R.string.diagnostics_bundle_title)) },
            text = { Text(path) },
            confirmButton = {
                TextButton(onClick = {
                    runCatching {
                        val uri = ShareFileProvider.uri(context, java.io.File(path))
                        context.startActivity(
                            Intent.createChooser(
                                ShareLauncher.shareIntent(uri, "application/zip"),
                                context.getString(R.string.diagnostics_share_title)
                            )
                        )
                    }
                    onDismissBundle()
                }) { Text(stringResource(R.string.action_share)) }
            },
            dismissButton = {
                TextButton(onClick = onDismissBundle) { Text(stringResource(R.string.action_close)) }
            }
        )
    }
    }
}
