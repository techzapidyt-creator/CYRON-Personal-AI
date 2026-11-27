package com.cyron.UserInterface.viewmodel

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.cyron.CyronCore.CyronContainer
import com.cyron.CyronCore.ImportedModel
import com.cyron.CyronCore.ModelKind
import com.cyron.LocalAIEngine.LocalAIState
import com.cyron.LocalAIEngine.PersonaStyle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class AICenterUiState(
    val models: List<ImportedModel> = emptyList(),
    val stagedGguf: List<String> = emptyList(),
    val llm: LocalAIState = LocalAIState(),
    val busy: Boolean = false,
    val message: String = "",
    val error: String? = null,
)

class AICenterViewModel(private val container: CyronContainer) : ViewModel() {

    private val _state = MutableStateFlow(AICenterUiState())
    val state: StateFlow<AICenterUiState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            container.localAIEngine.state.collect { llm -> _state.update { it.copy(llm = llm) } }
        }
        refresh()
    }

    fun refresh() {
        viewModelScope.launch {
            val installed = withContext(Dispatchers.IO) {
                container.modelManager.installed(ModelKind.LLM)
            }
            val staged = withContext(Dispatchers.IO) {
                container.modelManager.stagingGgufFiles().map { it.name }
            }
            _state.update {
                it.copy(
                    models = installed,
                    stagedGguf = staged,
                    message = if (installed.isEmpty() && staged.isEmpty()) {
                        "No .gguf model found. Import one to enable local reasoning."
                    } else {
                        it.message
                    },
                )
            }
            container.localAIEngine.refreshRam()
        }
    }

    fun importGguf(uri: Uri) {
        viewModelScope.launch {
            _state.update { it.copy(busy = true, error = null, message = "") }
            val result = withContext(Dispatchers.IO) { container.modelManager.importGgufFile(uri) }
            _state.update {
                it.copy(
                    busy = false,
                    message = result.message,
                    error = result.rejected.firstOrNull()?.let { name -> "Rejected $name" },
                )
            }
            refresh()
        }
    }

    fun importFromStaging() {
        viewModelScope.launch {
            _state.update { it.copy(busy = true, error = null, message = "") }
            val result = withContext(Dispatchers.IO) {
                container.modelManager.importLooseGgufFromStaging()
            }
            _state.update { it.copy(busy = false, message = result.message) }
            refresh()
        }
    }

    fun selectModel(id: String) {
        viewModelScope.launch {
            container.localAIEngine.selectModel(id)
            _state.update { it.copy(message = "Selected local model") }
        }
    }

    fun load() {
        viewModelScope.launch {
            _state.update { it.copy(busy = true) }
            container.localAIEngine.loadModel()
            _state.update { it.copy(busy = false) }
        }
    }

    fun unload() {
        viewModelScope.launch {
            container.localAIEngine.unload("Unloaded from the AI Intelligence Center")
        }
    }

    fun deleteModel(id: String) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) { container.modelManager.delete(id) }
            refresh()
        }
    }

    fun previewTemperature(value: Float) {
        _state.update { it.copy(llm = it.llm.copy(temperature = value)) }
    }

    fun commitTemperature(value: Float) {
        viewModelScope.launch { container.localAIEngine.applySettings(temperature = value) }
    }

    fun setContextSize(value: Int) {
        viewModelScope.launch {
            container.localAIEngine.applySettings(contextSize = value)
            _state.update { it.copy(llm = it.llm.copy(contextSize = value)) }
        }
    }

    fun previewTopP(value: Float) {
        _state.update { it.copy(llm = it.llm.copy(topP = value)) }
    }

    fun commitTopP(value: Float) {
        viewModelScope.launch { container.localAIEngine.applySettings(topP = value) }
    }

    fun setTopK(value: Int) {
        viewModelScope.launch {
            container.localAIEngine.applySettings(topK = value)
            _state.update { it.copy(llm = it.llm.copy(topK = value)) }
        }
    }

    fun setPersona(persona: PersonaStyle) {
        viewModelScope.launch {
            container.localAIEngine.applySettings(persona = persona)
            _state.update { it.copy(message = "Persona: ${persona.label}") }
        }
    }
}
