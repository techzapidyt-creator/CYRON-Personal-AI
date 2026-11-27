package com.cyron.UserInterface.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.cyron.CyronCore.CyronContainer
import com.cyron.LocalAIEngine.PersonaStyle
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class AIPersonaUiState(
    val persona: PersonaStyle = PersonaStyle.JARVIS,
    val message: String = "",
)

class AIPersonaViewModel(private val container: CyronContainer) : ViewModel() {

    private val _state = MutableStateFlow(AIPersonaUiState())
    val state: StateFlow<AIPersonaUiState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            container.localAIEngine.state.collect { llm ->
                _state.update { it.copy(persona = llm.persona) }
            }
        }
    }

    fun select(persona: PersonaStyle) {
        _state.update { it.copy(persona = persona, message = "Saved ${persona.label}") }
        viewModelScope.launch { container.localAIEngine.applySettings(persona = persona) }
    }
}
