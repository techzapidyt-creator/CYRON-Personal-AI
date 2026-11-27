package com.cyron.UserInterface.viewmodel

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.cyron.CyronCore.CyronContainer
import com.cyron.CyronCore.ImportedModel
import com.cyron.CyronCore.ModelImportResult
import com.cyron.CyronCore.ModelKind
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class ModelManagerUiState(
    val installed: List<ImportedModel> = emptyList(),
    val stagingPath: String = "",
    val hasStagingAccess: Boolean = false,
    val candidates: List<String> = emptyList(),
    val busy: Boolean = false,
    val message: String = "",
    val error: String? = null,
    val asrModelId: String = "",
    val kwsModelId: String = "",
    val ttsModelId: String = "",
    val speakerModelId: String = "",
    val llmModelId: String = "",
)

class ModelManagerViewModel(private val container: CyronContainer) : ViewModel() {

    private val manager = container.modelManager
    private val _state = MutableStateFlow(ModelManagerUiState())
    val state: StateFlow<ModelManagerUiState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            container.settingsRepository.settings.collect { settings ->
                _state.update {
                    it.copy(
                        asrModelId = settings.asrModelId,
                        kwsModelId = settings.kwsModelId,
                        ttsModelId = settings.ttsModelId,
                        speakerModelId = settings.speakerModelId,
                        llmModelId = settings.llmModelId,
                    )
                }
            }
        }
        refresh()
    }

    fun refresh() {
        viewModelScope.launch {
            val installed = withContext(Dispatchers.IO) { manager.installed() }
            val stagingPath = runCatching { manager.publicStagingFolder().absolutePath }.getOrDefault("")
            val access = withContext(Dispatchers.IO) { manager.hasStagingAccess() }
            val candidates = withContext(Dispatchers.IO) { manager.stagingCandidates() }
                .map { it.name }
            _state.update {
                it.copy(
                    installed = installed,
                    stagingPath = stagingPath,
                    hasStagingAccess = access,
                    candidates = candidates,
                )
            }
        }
    }

    fun importFromStaging() = runImport { manager.importFromStagingFolder() }

    fun importTree(uri: Uri) = runImport { manager.importFromTreeUri(uri) }

    fun delete(model: ImportedModel) {
        viewModelScope.launch {
            _state.update { it.copy(busy = true, error = null) }
            val removed = withContext(Dispatchers.IO) { manager.delete(model.id) }
            _state.update {
                it.copy(
                    busy = false,
                    message = if (removed) "Deleted ${model.displayName}" else "Could not delete ${model.displayName}",
                    error = if (removed) null else "Delete failed",
                )
            }
            refresh()
        }
    }

    fun assign(kind: ModelKind, model: ImportedModel) {
        viewModelScope.launch {
            manager.assign(kind, model.id)
            _state.update { it.copy(message = "${model.displayName} assigned to ${kind.label}") }
        }
    }

    fun requiredFilesHint(kind: ModelKind): String = manager.requiredFilesHint(kind)

    private fun runImport(block: () -> ModelImportResult) {
        viewModelScope.launch {
            _state.update { it.copy(busy = true, error = null) }
            val result = withContext(Dispatchers.IO) {
                runCatching(block).getOrElse { error ->
                    ModelImportResult(message = error.message ?: "Import failed")
                }
            }
            _state.update {
                it.copy(
                    busy = false,
                    message = result.message,
                    error = if (result.imported.isEmpty() && result.rejected.isNotEmpty()) {
                        "Rejected: ${result.rejected.joinToString()}"
                    } else {
                        null
                    },
                )
            }
            refresh()
        }
    }
}
