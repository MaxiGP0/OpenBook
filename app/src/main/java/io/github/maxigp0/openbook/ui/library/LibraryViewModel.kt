package io.github.maxigp0.openbook.ui.library

import io.github.maxigp0.openbook.AppContainer
import io.github.maxigp0.openbook.domain.model.Folder
import io.github.maxigp0.openbook.domain.model.FolderId
import io.github.maxigp0.openbook.domain.model.Notebook
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class LibraryUiState(
    val loading: Boolean = true,
    val busy: Boolean = false,
    val folders: List<Folder> = emptyList(),
    val notebooks: List<Notebook> = emptyList(),
    val selectedFolderId: FolderId? = null,
    val error: String? = null
)

class LibraryViewModel(private val container: AppContainer) {
    private val scope = CoroutineScope(SupervisorJob() + container.dispatchers.main)
    private val mutableState = MutableStateFlow(LibraryUiState())
    val state: StateFlow<LibraryUiState> = mutableState.asStateFlow()

    init {
        refresh()
    }

    fun refresh() {
        val folderId = mutableState.value.selectedFolderId
        scope.launch(container.dispatchers.io) {
            mutableState.update { it.copy(loading = true, error = null) }
            val folders = container.notebookService.listFolders().getOrElse {
                mutableState.update { state -> state.copy(loading = false, error = it.message) }
                return@launch
            }
            val notebooks = container.notebookService.listNotebooks(folderId).getOrElse {
                mutableState.update { state -> state.copy(loading = false, error = it.message) }
                return@launch
            }
            mutableState.update {
                it.copy(loading = false, folders = folders, notebooks = notebooks)
            }
        }
    }

    fun selectFolder(id: FolderId?) {
        mutableState.update { it.copy(selectedFolderId = id) }
        refresh()
    }

    fun createFolder(name: String, color: Int) {
        if (name.isBlank()) return
        scope.launch(container.dispatchers.io) {
            mutableState.update { it.copy(busy = true, error = null) }
            container.notebookService.createFolder(name, color)
                .onFailure { t -> mutableState.update { it.copy(error = t.message) } }
            mutableState.update { it.copy(busy = false) }
            refresh()
        }
    }

    fun createNotebook(title: String, color: Int) {
        if (title.isBlank()) return
        val folderId = mutableState.value.selectedFolderId
        scope.launch(container.dispatchers.io) {
            mutableState.update { it.copy(busy = true, error = null) }
            container.notebookService.createNotebook(
                folderId = folderId,
                title = title,
                color = color,
                pageSize = io.github.maxigp0.openbook.domain.model.PageSize.A4_LANDSCAPE
            )
                .onFailure { t -> mutableState.update { it.copy(error = t.message) } }
            mutableState.update { it.copy(busy = false) }
            refresh()
        }
    }

    fun renameNotebook(notebook: Notebook, title: String) {
        if (title.isBlank()) return
        scope.launch(container.dispatchers.io) {
            container.notebookService.renameNotebook(notebook.id, title)
                .onFailure { t -> mutableState.update { it.copy(error = t.message) } }
            refresh()
        }
    }

    fun renameFolder(folder: Folder, name: String) {
        if (name.isBlank()) return
        scope.launch(container.dispatchers.io) {
            container.notebookService.renameFolder(folder.id, name)
                .onFailure { t -> mutableState.update { it.copy(error = t.message) } }
            refresh()
        }
    }

    fun deleteNotebook(notebook: Notebook) {
        scope.launch(container.dispatchers.io) {
            container.notebookService.deleteNotebook(notebook.id)
                .onFailure { t -> mutableState.update { it.copy(error = t.message) } }
            refresh()
        }
    }

    fun deleteFolder(folder: Folder) {
        scope.launch(container.dispatchers.io) {
            container.notebookService.deleteFolder(folder.id)
                .onFailure { t -> mutableState.update { it.copy(error = t.message) } }
            if (mutableState.value.selectedFolderId == folder.id) {
                mutableState.update { it.copy(selectedFolderId = null) }
            }
            refresh()
        }
    }

    fun clearError() = mutableState.update { it.copy(error = null) }

    fun close() = scope.cancel()
}
