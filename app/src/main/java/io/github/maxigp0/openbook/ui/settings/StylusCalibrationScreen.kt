package io.github.maxigp0.openbook.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import io.github.maxigp0.openbook.AppContainer
import io.github.maxigp0.openbook.R
import io.github.maxigp0.openbook.domain.model.StylusCalibration
import io.github.maxigp0.openbook.render.input.StylusCalibrationFit
import io.github.maxigp0.openbook.render.input.StylusCalibrationView
import io.github.maxigp0.openbook.ui.components.showToast
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StylusCalibrationScreen(
    container: AppContainer,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var view by remember { mutableStateOf<StylusCalibrationView?>(null) }
    var fit by remember { mutableStateOf<StylusCalibrationFit?>(null) }
    var current by remember { mutableStateOf<StylusCalibration?>(null) }
    var message by remember { mutableStateOf<String?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var progress by remember { mutableStateOf(0 to 16) }

    LaunchedEffect(Unit) {
        val loaded = withContext(Dispatchers.IO) {
            runCatching { container.settingsRepository.load().stylusCalibration }.getOrNull()
        }
        current = loaded?.takeIf {
            it.coordinateSpace == StylusCalibration.CONTENT_SPACE &&
                it.orientation == context.resources.configuration.orientation
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.stylus_calibration_title)) },
                navigationIcon = { TextButton(onClick = onBack) { Text("←") } },
                actions = {
                    TextButton(onClick = {
                        fit = null
                        message = null
                        error = null
                        progress = 0 to 16
                        view?.reset()
                    }) { Text(stringResource(R.string.stylus_calibration_reset)) }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                stringResource(R.string.stylus_calibration_help),
                style = MaterialTheme.typography.bodyMedium
            )
            Text(
                stringResource(
                    R.string.stylus_calibration_current,
                    stringResource(
                        if (current == null) R.string.stylus_calibration_no
                        else R.string.stylus_calibration_yes
                    )
                ),
                style = MaterialTheme.typography.bodySmall
            )
            fit?.let {
                Text(
                    stringResource(
                        R.string.stylus_calibration_residual,
                        it.maxResidualPx,
                        it.rmsResidualPx
                    ),
                    style = MaterialTheme.typography.bodySmall
                )
            }
            Text(
                stringResource(R.string.stylus_calibration_progress, progress.first, progress.second),
                style = MaterialTheme.typography.bodySmall
            )
            Text(message ?: error ?: "", style = MaterialTheme.typography.bodySmall)
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                AndroidView(
                    modifier = Modifier.fillMaxSize(),
                    factory = { viewContext ->
                        StylusCalibrationView(viewContext).also { calibrationView ->
                            view = calibrationView
                            calibrationView.onFinished = { result ->
                                fit = result
                                error = null
                            }
                            calibrationView.onError = { result -> error = result }
                            calibrationView.onProgress = { done, total ->
                                progress = done to total
                            }
                        }
                    }
                )
            }
            Button(
                onClick = {
                    val result = fit ?: return@Button
                    scope.launch {
                        val calibrated = result.calibration.copy(
                            orientation = context.resources.configuration.orientation,
                            coordinateSpace = StylusCalibration.CONTENT_SPACE
                        )
                        val saved = withContext(Dispatchers.IO) {
                            runCatching {
                                container.settingsRepository.setStylusCalibration(calibrated)
                            }
                        }
                        saved.onSuccess {
                            current = calibrated
                            message = context.getString(R.string.stylus_calibration_saved)
                            error = null
                            showToast(context, message)
                        }.onFailure {
                            error = it.message
                            message = null
                            showToast(context, error)
                        }
                    }
                },
                enabled = fit != null
            ) { Text(stringResource(R.string.stylus_calibration_save)) }
            OutlinedButton(
                onClick = {
                    scope.launch {
                        withContext(Dispatchers.IO) {
                            container.settingsRepository.setStylusCalibration(null)
                        }
                        current = null
                        fit = null
                        view?.reset()
                        message = context.getString(R.string.stylus_calibration_removed)
                        error = null
                        showToast(context, message)
                    }
                }
            ) { Text(stringResource(R.string.stylus_calibration_clear)) }
        }
    }
}
