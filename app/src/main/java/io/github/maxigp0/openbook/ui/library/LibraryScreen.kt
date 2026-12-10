package io.github.maxigp0.openbook.ui.library

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.res.stringResource
import io.github.maxigp0.openbook.R
import io.github.maxigp0.openbook.domain.model.Folder
import io.github.maxigp0.openbook.domain.model.Notebook
import io.github.maxigp0.openbook.domain.model.NotebookId
import io.github.maxigp0.openbook.ui.components.ConfirmDialog
import io.github.maxigp0.openbook.ui.components.EmptyState
import io.github.maxigp0.openbook.ui.components.SectionHeader

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LibraryScreen(
    state: LibraryUiState,
    onOpenNotebook: (NotebookId) -> Unit,
    onSelectFolder: (Folder?) -> Unit,
    onCreateFolder: (String, Int) -> Unit,
    onCreateNotebook: (String, Int) -> Unit,
    onRenameNotebook: (Notebook, String) -> Unit,
    onRenameFolder: (Folder, String) -> Unit,
    onDeleteNotebook: (Notebook) -> Unit,
    onDeleteFolder: (Folder) -> Unit,
    onSettings: () -> Unit,
    onRecovery: () -> Unit
) {
    var createNotebook by remember { mutableStateOf(false) }
    var createFolder by remember { mutableStateOf(false) }
    var renameNotebook by remember { mutableStateOf<Notebook?>(null) }
    var renameFolder by remember { mutableStateOf<Folder?>(null) }
    var deleteNotebook by remember { mutableStateOf<Notebook?>(null) }
    var deleteFolder by remember { mutableStateOf<Folder?>(null) }

    Box(modifier = Modifier.fillMaxSize()) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.library_title)) },
                actions = {
                    TextButton(onClick = onRecovery) { Text(stringResource(R.string.action_recovery)) }
                    TextButton(onClick = onSettings) { Text(stringResource(R.string.action_settings)) }
                }
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                text = { Text(stringResource(R.string.library_new_notebook)) },
                icon = { Text("+") },
                onClick = { createNotebook = true }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            val selected = state.folders.firstOrNull { it.id == state.selectedFolderId }
            TextButton(onClick = { onSelectFolder(null) }) {
                Text(
                    stringResource(
                        if (selected == null) R.string.library_all_notebooks
                        else R.string.library_back_folders
                    )
                )
            }
            LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = 160.dp),
                modifier = Modifier.fillMaxSize(),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(12.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (state.loading) {
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            CircularProgressIndicator()
                        }
                    }
                }
                if (state.error != null) {
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        Text(
                            text = state.error,
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.padding(8.dp)
                        )
                    }
                }
                item(span = { GridItemSpan(maxLineSpan) }) {
                    Column {
                        SectionHeader(stringResource(R.string.library_folders))
                        TextButton(onClick = { createFolder = true }) {
                            Text(stringResource(R.string.library_new_folder))
                        }
                    }
                }
                items(state.folders, key = { it.id.value }) { folder ->
                    FolderCard(
                        folder = folder,
                        selected = folder.id == state.selectedFolderId,
                        onOpen = { onSelectFolder(folder) },
                        onRename = { renameFolder = folder },
                        onDelete = { deleteFolder = folder }
                    )
                }
                item(span = { GridItemSpan(maxLineSpan) }) {
                    SectionHeader(
                        if (selected == null) stringResource(R.string.library_notebooks)
                        else stringResource(R.string.library_notebooks_in, selected.name)
                    )
                }
                if (state.notebooks.isEmpty() && !state.loading) {
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        EmptyState(
                            title = stringResource(R.string.library_empty_title),
                            message = stringResource(R.string.library_empty_body)
                        )
                    }
                }
                items(state.notebooks, key = { it.id.value }) { notebook ->
                    NotebookCard(
                        notebook = notebook,
                        onOpen = { onOpenNotebook(notebook.id) },
                        onRename = { renameNotebook = notebook },
                        onDelete = { deleteNotebook = notebook }
                    )
                }
            }
        }
    }

    if (createNotebook) {
        CreateNotebookDialog(
            onCreate = { name, color -> onCreateNotebook(name, color) },
            onDismiss = { createNotebook = false }
        )
    }
    if (createFolder) {
        CreateFolderDialog(
            onCreate = { name, color -> onCreateFolder(name, color) },
            onDismiss = { createFolder = false }
        )
    }
    renameNotebook?.let { notebook ->
        RenameDialog(
            initial = notebook.title,
            title = stringResource(R.string.library_rename_notebook),
            onRename = { onRenameNotebook(notebook, it) },
            onDismiss = { renameNotebook = null }
        )
    }
    renameFolder?.let { folder ->
        RenameDialog(
            initial = folder.name,
            title = stringResource(R.string.library_rename_folder),
            onRename = { name -> onRenameFolder(folder, name) },
            onDismiss = { renameFolder = null }
        )
    }
    deleteNotebook?.let { notebook ->
        ConfirmDialog(
            title = stringResource(R.string.library_delete_notebook_title),
            message = stringResource(R.string.library_delete_notebook_message, notebook.title),
            onConfirm = { onDeleteNotebook(notebook) },
            onDismiss = { deleteNotebook = null }
        )
    }
    deleteFolder?.let { folder ->
        ConfirmDialog(
            title = stringResource(R.string.library_delete_folder_title),
            message = stringResource(R.string.library_delete_folder_message, folder.name),
            onConfirm = { onDeleteFolder(folder) },
            onDismiss = { deleteFolder = null }
        )
    }
    }
}
