package com.cyron.UserInterface.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.cyron.CyronCore.CyronContainer
import com.cyron.NetworkPermissionEngine.CyronNetworkClient
import com.cyron.NetworkPermissionEngine.NetworkProbeResult
import com.cyron.PrivacyEngine.AuditDecision
import com.cyron.PrivacyEngine.NetworkApprovalRequest
import com.cyron.PrivacyEngine.NetworkAuditEntry
import com.cyron.PrivacyEngine.NetworkMode
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class PrivacyUiState(
    val mode: NetworkMode = NetworkMode.OFFLINE,
    val auditLog: List<NetworkAuditEntry> = emptyList(),
    val pending: NetworkApprovalRequest? = null,
    val isProbing: Boolean = false,
    val probeMessage: String? = null,
)

class PrivacyViewModel(
    private val container: CyronContainer,
) : ViewModel() {

    private val _state = MutableStateFlow(PrivacyUiState())
    val state: StateFlow<PrivacyUiState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            container.privacyEngine.mode.collect { mode -> _state.update { it.copy(mode = mode) } }
        }
        viewModelScope.launch {
            container.privacyEngine.auditLog.collect { entries -> _state.update { it.copy(auditLog = entries) } }
        }
        viewModelScope.launch {
            container.privacyEngine.pendingRequest.collect { pending -> _state.update { it.copy(pending = pending) } }
        }
    }

    fun setMode(mode: NetworkMode) {
        container.privacyEngine.setMode(mode)
        _state.update { it.copy(probeMessage = null) }
    }

    fun approve() = container.privacyEngine.approvePending()

    fun deny() = container.privacyEngine.denyPending()

    fun clearLog() = container.privacyEngine.clearAuditLog()

    fun runProbe() {
        if (_state.value.isProbing) return
        _state.update { it.copy(isProbing = true, probeMessage = null) }
        viewModelScope.launch {
            val result = container.networkClient.probe(CyronNetworkClient.DEFAULT_PROBE_URL)
            val message = when (result) {
                is NetworkProbeResult.Success -> "Reached example.com · HTTP ${result.code}"
                is NetworkProbeResult.Blocked -> "Blocked by firewall — no packet left the device."
                is NetworkProbeResult.Failure -> "Request failed: ${result.message}"
            }
            _state.update { it.copy(isProbing = false, probeMessage = message) }
        }
    }

    fun decisionColor(decision: AuditDecision): Long = when (decision) {
        AuditDecision.APPROVED_OWNER, AuditDecision.ALLOWED_SESSION -> 0xFF3DFFB4
        AuditDecision.DENIED_OWNER, AuditDecision.BLOCKED_OFFLINE -> 0xFFFF5C7A
        AuditDecision.TIMED_OUT -> 0xFFFFC857
    }
}
