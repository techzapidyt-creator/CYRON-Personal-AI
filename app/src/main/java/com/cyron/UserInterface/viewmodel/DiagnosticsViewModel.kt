package com.cyron.UserInterface.viewmodel

import android.content.Intent
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.cyron.CyronCore.CyronContainer
import com.cyron.DiagnosticsEngine.DiagnosticCheck
import com.cyron.DiagnosticsEngine.DiagnosticStatus
import com.cyron.DiagnosticsEngine.DiagnosticsReport
import com.cyron.LoggingEngine.LogCategory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class DiagnosticsUiState(
    val report: DiagnosticsReport? = null,
    val isScanning: Boolean = false,
    val lastActionMessage: String? = null,
)

class DiagnosticsViewModel(
    private val container: CyronContainer,
) : ViewModel() {

    private val _state = MutableStateFlow(DiagnosticsUiState())
    val state: StateFlow<DiagnosticsUiState> = _state.asStateFlow()

    init {
        refresh()
    }

    fun refresh() {
        _state.update { it.copy(isScanning = true) }
        viewModelScope.launch {
            val report = withContext(Dispatchers.Default) { container.diagnosticsEngine.runChecks() }
            _state.update { it.copy(report = report, isScanning = false) }
            container.loggingEngine.log(
                LogCategory.SYSTEM,
                "Diagnostics scan: ${report.readyCount}/${report.totalCount} checks ready.",
            )
        }
    }

    fun completeOnboarding() {
        viewModelScope.launch {
            container.settingsRepository.setOnboardingCompleted(true)
        }
    }

    fun batteryIntent(): Intent = container.diagnosticsEngine.batteryOptimizationIntent()

    fun appDetailsIntent(): Intent = container.diagnosticsEngine.appDetailsIntent()

    fun accessibilityIntent(): Intent = container.diagnosticsEngine.accessibilitySettingsIntent()

    fun assistantRoleIntent(): Intent? = container.diagnosticsEngine.assistantRoleIntent()

    fun hasPermission(permission: String): Boolean =
        container.diagnosticsEngine.hasPermission(permission)

    fun notePermissionResult(permission: String, granted: Boolean) {
        container.loggingEngine.log(
            LogCategory.SECURITY,
            "Permission $permission ${if (granted) "granted" else "denied"}.",
        )
        refresh()
    }

    fun noteAction(label: String) {
        _state.update { it.copy(lastActionMessage = label) }
    }

    fun clearActionMessage() {
        _state.update { it.copy(lastActionMessage = null) }
    }

    fun sortedChecks(): List<DiagnosticCheck> =
        _state.value.report?.checks.orEmpty().sortedBy { it.status == DiagnosticStatus.READY }
}
