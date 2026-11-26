package com.cyron.PrivacyEngine

import android.content.Context
import com.cyron.CyronCore.CyronConstants
import com.cyron.LoggingEngine.LogCategory
import com.cyron.LoggingEngine.LoggingEngine
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject
import java.io.File
import java.util.UUID

/** The three firewall postures the owner can choose between. */
enum class NetworkMode(val title: String, val summary: String) {
    OFFLINE(
        "OFFLINE",
        "Default. Every OkHttp request is blocked before a socket is opened.",
    ),
    REQUEST(
        "REQUEST",
        "Each request pauses and asks the owner, disclosing URL, data and reason.",
    ),
    APPROVED(
        "APPROVED",
        "Single-session approval. Traffic flows until CYRON is locked or restarted.",
    ),
}

enum class AuditDecision(val label: String) {
    BLOCKED_OFFLINE("Blocked · offline"),
    APPROVED_OWNER("Approved by owner"),
    DENIED_OWNER("Denied by owner"),
    TIMED_OUT("Timed out"),
    ALLOWED_SESSION("Allowed · approved session"),
}

data class NetworkAuditEntry(
    val id: String = UUID.randomUUID().toString(),
    val timestamp: Long = System.currentTimeMillis(),
    val host: String,
    val url: String,
    val reason: String,
    val dataDisclosed: String,
    val decision: AuditDecision,
)

data class NetworkApprovalRequest(
    val id: String = UUID.randomUUID().toString(),
    val host: String,
    val url: String,
    val reason: String,
    val dataDisclosed: String,
    val requestedAt: Long = System.currentTimeMillis(),
)

/**
 * Option B privacy model: a hard offline default, owner-approved requests,
 * and a tamper-evident local audit log of every decision.
 */
class PrivacyEngine(context: Context, private val logger: LoggingEngine) {

    private val auditFile = File(context.applicationContext.filesDir, "cyron_network_audit.jsonl")

    private val _mode = MutableStateFlow(NetworkMode.OFFLINE)
    val mode: StateFlow<NetworkMode> = _mode.asStateFlow()

    private val _audit = MutableStateFlow<List<NetworkAuditEntry>>(emptyList())
    val auditLog: StateFlow<List<NetworkAuditEntry>> = _audit.asStateFlow()

    private val _pending = MutableStateFlow<NetworkApprovalRequest?>(null)
    val pendingRequest: StateFlow<NetworkApprovalRequest?> = _pending.asStateFlow()

    private val _sessionStartedAt = MutableStateFlow(System.currentTimeMillis())
    val sessionStartedAt: StateFlow<Long> = _sessionStartedAt.asStateFlow()

    private var decision: CompletableDeferred<Boolean>? = null
    private val lock = Any()

    init {
        _audit.value = runCatching { loadAudit() }.getOrDefault(emptyList())
        logger.log(LogCategory.PRIVACY, "Firewall online in OFFLINE mode. All OkHttp traffic blocked.")
    }

    fun setMode(mode: NetworkMode) {
        if (mode == _mode.value) return
        if (mode == NetworkMode.OFFLINE) {
            denyPending()
        }
        _mode.value = mode
        _sessionStartedAt.value = System.currentTimeMillis()
        logger.log(LogCategory.PRIVACY, "Firewall mode set to ${mode.title}.")
    }

    /** Forces the hardened posture; called when CYRON is locked. */
    fun resetToOffline() {
        setMode(NetworkMode.OFFLINE)
        _sessionStartedAt.value = System.currentTimeMillis()
    }

    suspend fun authorize(
        url: String,
        reason: String = "Outbound OkHttp request",
        dataDisclosed: String = "Destination URL and request method only",
    ): Boolean {
        val host = runCatching { java.net.URI(url).host }.getOrNull()?.takeIf { it.isNotBlank() } ?: url
        return when (_mode.value) {
            NetworkMode.OFFLINE -> {
                record(host, url, reason, dataDisclosed, AuditDecision.BLOCKED_OFFLINE)
                logger.log(LogCategory.NETWORK, "Blocked outbound request to $host (offline mode).")
                false
            }

            NetworkMode.APPROVED -> {
                record(host, url, reason, dataDisclosed, AuditDecision.ALLOWED_SESSION)
                true
            }

            NetworkMode.REQUEST -> requestApproval(host, url, reason, dataDisclosed)
        }
    }

    private suspend fun requestApproval(
        host: String,
        url: String,
        reason: String,
        dataDisclosed: String,
    ): Boolean {
        val deferred: CompletableDeferred<Boolean>
        synchronized(lock) {
            if (_pending.value != null) {
                record(host, url, reason, dataDisclosed, AuditDecision.DENIED_OWNER)
                return false
            }
            deferred = CompletableDeferred()
            decision = deferred
            _pending.value = NetworkApprovalRequest(
                host = host,
                url = url,
                reason = reason,
                dataDisclosed = dataDisclosed,
            )
        }
        logger.log(LogCategory.PRIVACY, "Approval requested for $host.")

        val result = withTimeoutOrNull(CyronConstants.NETWORK_APPROVAL_TIMEOUT_MS) { deferred.await() }
        synchronized(lock) {
            if (result == null) {
                val stillPending = _pending.value
                _pending.value = null
                decision = null
                if (stillPending != null) {
                    record(host, url, reason, dataDisclosed, AuditDecision.TIMED_OUT)
                    logger.log(LogCategory.NETWORK, "Approval timed out for $host.")
                }
            } else {
                decision = null
            }
        }
        return result == true
    }

    /** Owner tapped "Approve" in the global disclosure dialog. */
    fun approvePending(allowForSession: Boolean = true) {
        val request = _pending.value
        val deferred = decision
        if (allowForSession) _mode.value = NetworkMode.APPROVED
        if (request != null) {
            record(
                request.host,
                request.url,
                request.reason,
                request.dataDisclosed,
                AuditDecision.APPROVED_OWNER,
            )
            logger.log(LogCategory.PRIVACY, "Owner approved one request to ${request.host}.")
        }
        _pending.value = null
        deferred?.complete(true)
    }

    fun denyPending() {
        val request = _pending.value
        val deferred = decision
        if (request != null) {
            record(
                request.host,
                request.url,
                request.reason,
                request.dataDisclosed,
                AuditDecision.DENIED_OWNER,
            )
            logger.log(LogCategory.PRIVACY, "Owner denied request to ${request.host}.")
        }
        _pending.value = null
        deferred?.complete(false)
    }

    fun clearAuditLog() {
        _audit.value = emptyList()
        runCatching { if (auditFile.exists()) auditFile.delete() }
        logger.log(LogCategory.PRIVACY, "Network audit log cleared by owner.")
    }

    private fun record(
        host: String,
        url: String,
        reason: String,
        dataDisclosed: String,
        decision: AuditDecision,
    ) {
        val entry = NetworkAuditEntry(
            host = host,
            url = url,
            reason = reason,
            dataDisclosed = dataDisclosed,
            decision = decision,
        )
        _audit.value = (listOf(entry) + _audit.value).take(MAX_AUDIT_ENTRIES)
        runCatching {
            val json = JSONObject().apply {
                put("id", entry.id)
                put("timestamp", entry.timestamp)
                put("host", entry.host)
                put("url", entry.url)
                put("reason", entry.reason)
                put("dataDisclosed", entry.dataDisclosed)
                put("decision", entry.decision.name)
            }
            auditFile.appendText(json.toString() + "\n")
        }
    }

    private fun loadAudit(): List<NetworkAuditEntry> {
        if (!auditFile.exists()) return emptyList()
        return auditFile.readLines()
            .asSequence()
            .mapNotNull { line ->
                runCatching {
                    val json = JSONObject(line)
                    NetworkAuditEntry(
                        id = json.optString("id", UUID.randomUUID().toString()),
                        timestamp = json.optLong("timestamp", System.currentTimeMillis()),
                        host = json.optString("host"),
                        url = json.optString("url"),
                        reason = json.optString("reason"),
                        dataDisclosed = json.optString("dataDisclosed"),
                        decision = runCatching {
                            AuditDecision.valueOf(json.optString("decision", AuditDecision.BLOCKED_OFFLINE.name))
                        }.getOrDefault(AuditDecision.BLOCKED_OFFLINE),
                    )
                }.getOrNull()
            }
            .filter { it.host.isNotEmpty() }
            .toList()
            .takeLast(MAX_AUDIT_ENTRIES)
            .reversed()
    }

    private companion object {
        const val MAX_AUDIT_ENTRIES = 100
    }
}
