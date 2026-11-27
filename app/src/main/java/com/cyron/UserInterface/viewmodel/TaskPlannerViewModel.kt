package com.cyron.UserInterface.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.cyron.CyronCore.CyronContainer
import com.cyron.TaskPlanner.TaskPlan
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class TaskPlannerUiState(
    val request: String = "",
    val plan: TaskPlan? = null,
    val running: Boolean = false,
    val error: String? = null,
)

class TaskPlannerViewModel(private val container: CyronContainer) : ViewModel() {

    private val _state = MutableStateFlow(TaskPlannerUiState())
    val state: StateFlow<TaskPlannerUiState> = _state.asStateFlow()

    fun setRequest(value: String) {
        _state.update { it.copy(request = value) }
    }

    fun plan() {
        val request = _state.value.request.trim()
        if (request.isEmpty() || _state.value.running) return
        _state.update { it.copy(running = true, error = null) }
        viewModelScope.launch {
            val plan = container.taskPlanner.plan(request)
            _state.update { it.copy(plan = plan, running = false) }
        }
    }

    fun execute() {
        val plan = _state.value.plan ?: return
        if (_state.value.running) return
        _state.update { it.copy(running = true, error = null) }
        viewModelScope.launch {
            val finished = container.taskPlanner.execute(plan) { updated ->
                _state.update { it.copy(plan = updated) }
            }
            _state.update {
                it.copy(
                    plan = finished,
                    running = false,
                    error = if (finished.completed == 0) "No step could be executed" else null,
                )
            }
        }
    }

    fun cancel() {
        _state.update { current ->
            val plan = current.plan ?: return@update current
            current.copy(plan = container.taskPlanner.cancel(plan), running = false)
        }
    }
}
