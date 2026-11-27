package com.cyron.UserInterface.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.cyron.CyronCore.CyronContainer
import com.cyron.LocalAIEngine.LocalAIState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ChatMessage(
    val role: String,
    val text: String,
    val at: Long,
)

data class AIChatUiState(
    val messages: List<ChatMessage> = emptyList(),
    val input: String = "",
    val busy: Boolean = false,
    val llm: LocalAIState = LocalAIState(),
    val error: String? = null,
    val tierLabel: String = "",
)

class AIChatViewModel(private val container: CyronContainer) : ViewModel() {

    private val _state = MutableStateFlow(AIChatUiState())
    val state: StateFlow<AIChatUiState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            container.memoryEngine.conversation.collect { turns ->
                _state.update { current ->
                    current.copy(
                        messages = turns.reversed().map { turn ->
                            ChatMessage(role = turn.role, text = turn.text, at = turn.createdAt)
                        },
                    )
                }
            }
        }
        viewModelScope.launch {
            container.localAIEngine.state.collect { llm -> _state.update { it.copy(llm = llm) } }
        }
    }

    fun setInput(value: String) {
        _state.update { it.copy(input = value) }
    }

    fun send() {
        val text = _state.value.input.trim()
        if (text.isEmpty() || _state.value.busy) return
        _state.update { it.copy(input = "", busy = true, error = null) }
        viewModelScope.launch {
            val result = container.commandProcessor.handle(text, source = "ai_chat")
            _state.update {
                it.copy(
                    busy = false,
                    tierLabel = result.tier.name,
                    error = if (result.handled) null else result.reply,
                )
            }
        }
    }

    fun clearHistory() {
        viewModelScope.launch { container.memoryEngine.clearConversation() }
    }
}
