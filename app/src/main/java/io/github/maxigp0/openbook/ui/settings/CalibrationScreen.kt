package io.github.maxigp0.openbook.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.viewinterop.AndroidView
import io.github.maxigp0.openbook.render.input.CalibrationProbeView

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CalibrationScreen(
    state: SettingsUiState,
    onBack: () -> Unit,
    onReset: () -> Unit
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.calibration_title)) },
                navigationIcon = { TextButton(onClick = onBack) { Text("←") } }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    stringResource(R.string.calibration_help),
                    style = MaterialTheme.typography.bodyMedium
                )
                val calibration = state.calibration
                Text(
                    if (calibration == null) {
                        stringResource(R.string.calibration_none)
                    } else {
                        stringResource(
                            R.string.calibration_last,
                            calibration.sampleCount,
                            calibration.acceptThreshold,
                            calibration.rejectThreshold,
                            calibration.gap
                        )
                    },
                    style = MaterialTheme.typography.bodySmall
                )
                Button(onClick = onReset) { Text(stringResource(R.string.calibration_clear)) }
            }
            AndroidView(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(8.dp),
                factory = { context -> CalibrationProbeView(context) }
            )
        }
    }
}
