package com.cyron.UserInterface.viewmodel

import android.content.Intent
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.cyron.CyronCore.CyronContainer
import com.cyron.FileManagementEngine.FileItem
import com.cyron.FileManagementEngine.FileRoot
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class FileManagerUiState(
    val roots: List<FileRoot> = emptyList(),
    val currentPath: String = "",
    val items: List<FileItem> = emptyList(),
    val query: String = "",
    val searchResults: List<FileItem> = emptyList(),
    val busy: Boolean = false,
    val message: String = "",
    val error: String? = null,
)

class FileManagerViewModel(private val container: CyronContainer) : ViewModel() {

    private val engine = container.fileManagerEngine
    private val _state = MutableStateFlow(FileManagerUiState())
    val state: StateFlow<FileManagerUiState> = _state.asStateFlow()

    init {
        val roots = engine.roots()
        _state.update { it.copy(roots = roots, currentPath = roots.firstOrNull()?.path.orEmpty()) }
        roots.firstOrNull()?.let { open(it.path) }
    }

    fun open(path: String) {
        viewModelScope.launch {
            _state.update { it.copy(busy = true, error = null) }
            val items = withContext(Dispatchers.IO) { engine.list(path) }
            _state.update {
                it.copy(
                    currentPath = path,
                    items = items,
                    busy = false,
                    searchResults = emptyList(),
                    error = null,
                )
            }
        }
    }

    fun up() {
        val parent = engine.parentOf(_state.value.currentPath) ?: return
        open(parent)
    }

    fun refresh() {
        open(_state.value.currentPath)
    }

    fun setQuery(query: String) {
        _state.update { it.copy(query = query) }
        if (query.isBlank()) {
            _state.update { it.copy(searchResults = emptyList()) }
            return
        }
        viewModelScope.launch {
            val results = withContext(Dispatchers.IO) {
                engine.search(query, withinPath = _state.value.currentPath)
            }
            _state.update { it.copy(searchResults = results) }
        }
    }

    fun createFolder(name: String) {
        viewModelScope.launch {
            val created = withContext(Dispatchers.IO) {
                engine.createFolder(_state.value.currentPath, name)
            }
            _state.update {
                it.copy(
                    message = if (created != null) "Folder created" else "",
                    error = if (created != null) null else "That folder could not be created",
                )
            }
            refresh()
        }
    }

    fun rename(path: String, newName: String) {
        viewModelScope.launch {
            val renamed = withContext(Dispatchers.IO) { engine.rename(path, newName) }
            _state.update {
                it.copy(
                    message = if (renamed != null) "Renamed" else "",
                    error = if (renamed != null) null else "Rename failed",
                )
            }
            refresh()
        }
    }

    fun copy(path: String) {
        viewModelScope.launch {
            val done = withContext(Dispatchers.IO) {
                engine.copy(path, _state.value.currentPath)
            }
            _state.update {
                it.copy(
                    message = if (done) "Copied here" else "",
                    error = if (done) null else "Copy failed",
                )
            }
            refresh()
        }
    }

    fun move(path: String) {
        viewModelScope.launch {
            val done = withContext(Dispatchers.IO) {
                engine.move(path, _state.value.currentPath)
            }
            _state.update {
                it.copy(
                    message = if (done) "Moved here" else "",
                    error = if (done) null else "Move failed",
                )
            }
            refresh()
        }
    }

    /** Biometric confirmation must already have succeeded in the UI. */
    fun delete(path: String, biometricConfirmed: Boolean) {
        viewModelScope.launch {
            val deleted = withContext(Dispatchers.IO) { engine.delete(path, biometricConfirmed) }
            _state.update {
                it.copy(
                    message = if (deleted) "Deleted" else "",
                    error = if (deleted) null else "Deletion was not confirmed",
                )
            }
            refresh()
        }
    }

    fun openIntent(path: String): Intent? = engine.openIntent(path)
}
