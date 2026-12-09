package io.github.maxigp0.openbook.ui.editor

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.res.stringResource
import io.github.maxigp0.openbook.R
import io.github.maxigp0.openbook.domain.model.PageId

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PageManagerScreen(
    state: EditorUiState,
    onBack: () -> Unit,
    onSelectPage: (PageId) -> Unit,
    onAddPage: () -> Unit,
    onMovePage: (Int, Int) -> Unit,
    onDeletePage: (Int) -> Unit
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.page_manager_title, state.notebook?.title ?: "")) },
                navigationIcon = { TextButton(onClick = onBack) { Text("←") } },
                actions = { TextButton(onClick = onAddPage) { Text(stringResource(R.string.page_manager_add)) } }
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            itemsIndexed(state.pages, key = { _, page -> page.id.value }) { index, page ->
                Card(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = stringResource(R.string.page_manager_page, index + 1),
                            style = MaterialTheme.typography.titleMedium,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(onClick = { onSelectPage(page.id) }) { Text(stringResource(R.string.action_open)) }
                        TextButton(onClick = { onMovePage(index, -1) }, enabled = index > 0) { Text("↑") }
                        TextButton(
                            onClick = { onMovePage(index, 1) },
                            enabled = index < state.pages.lastIndex
                        ) { Text("↓") }
                        TextButton(onClick = { onDeletePage(index) }) { Text(stringResource(R.string.page_manager_delete)) }
                    }
                }
            }
        }
    }
}
