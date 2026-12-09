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
import androidx.compose.ui.res.stringResource
import io.github.maxigp0.openbook.R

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
                title = { Text(stringResource(R.string.recovery_title)) },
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
                        if (info?.unclean == true) stringResource(R.string.recovery_unclean)
                        else stringResource(R.string.recovery_clean),
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text(stringResource(R.string.recovery_notebooks, info?.notebooks ?: 0))
                    Text(stringResource(R.string.recovery_pages, info?.pages ?: 0))
                    Text(stringResource(R.string.recovery_elements, info?.confirmedElements ?: 0))
                    Text(stringResource(R.string.recovery_drafts, info?.drafts?.size ?: 0))
                    info?.sessionId?.let { Text(stringResource(R.string.recovery_session, it), style = MaterialTheme.typography.bodySmall) }
                }
            }
            if (state.busy) CircularProgressIndicator()
            Text(
                stringResource(R.string.recovery_help),
                style = MaterialTheme.typography.bodySmall
            )
            Button(onClick = onPromote, enabled = !state.busy) { Text(stringResource(R.string.action_promote_drafts)) }
            OutlinedButton(onClick = onDiscard, enabled = !state.busy) { Text(stringResource(R.string.action_discard_drafts)) }
            state.message?.let { Text(it, color = MaterialTheme.colorScheme.primary) }
            state.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        }
    }
}
