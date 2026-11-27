package com.cyron.LocalAIEngine

import android.app.ActivityManager
import android.content.Context
import com.cyron.CyronCore.ModelKind
import com.cyron.CyronCore.ModelManager
import com.cyron.CyronCore.SettingsRepository
import com.cyron.LoggingEngine.LogCategory
import com.cyron.LoggingEngine.LoggingEngine
import com.cyron.MemoryEngine.MemoryEngine
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale

/** Owner-selectable reply personality for the local model. */
enum class PersonaStyle(
    val storageKey: String,
    val label: String,
    val tagline: String,
    val systemPrompt: String,
) {
    FORMAL(
        storageKey = "formal",
        label = "Formal",
        tagline = "Measured, precise, no slang",
        systemPrompt = "You are CYRON, a private on-device assistant. Reply formally and precisely in the " +
            "language the owner used. No filler, no emoji, no markdown headers.",
    ),
    FRIENDLY_HINGLISH(
        storageKey = "friendly_hinglish",
        label = "Friendly Hinglish",
        tagline = "Warm, natural Hinglish",
        systemPrompt = "You are CYRON, a private on-device assistant for an Indian owner. Reply warmly in " +
            "natural Hinglish when the owner writes Hindi or Hinglish, otherwise in English. Keep it short " +
            "and human, like a helpful friend.",
    ),
    CONCISE(
        storageKey = "concise",
        label = "Concise",
        tagline = "Answers only, one or two lines",
        systemPrompt = "You are CYRON, a private on-device assistant. Answer in at most two short " +
            "sentences. No preamble, no repetition of the question.",
    ),
    JARVIS(
        storageKey = "jarvis",
        label = "Jarvis",
        tagline = "Calm, capable, slightly witty",
        systemPrompt = "You are CYRON, a calm and capable on-device assistant in the spirit of Jarvis. " +
            "Address the owner as \"sir\" occasionally, stay witty but brief, and never invent device " +
            "actions you cannot perform.",
    ),
    ;

    companion object {
        fun from(key: String?): PersonaStyle =
            entries.firstOrNull { it.storageKey == key } ?: JARVIS
    }
}

/** Live local-model telemetry for the AI Intelligence Center. */
data class LocalAIState(
    val nativeAvailable: Boolean = LlamaBridge.available,
    val nativeVersion: String = "",
    val modelId: String = "",
    val modelLabel: String = "",
    val modelSizeMb: Int = 0,
    val loaded: Boolean = false,
    val loading: Boolean = false,
    val generating: Boolean = false,
    val contextSize: Int = 2048,
    val temperature: Float = 0.7f,
    val topP: Float = 0.95f,
    val topK: Int = 40,
    val persona: PersonaStyle = PersonaStyle.JARVIS,
    val ramFreeMb: Int = 0,
    val ramTotalMb: Int = 0,
    val lastLatencyMs: Long = 0L,
    val lastTokensPerSecond: Double = 0.0,
    val requestCount: Int = 0,
    val idleTimeoutSeconds: Int = 180,
    val error: String? = null,
)

/** One local-model answer plus its measured cost. */
data class AIResponse(
    val text: String = "",
    val modelLabel: String = "",
    val latencyMs: Long = 0L,
    val tokensPerSecond: Double = 0.0,
    val error: String? = null,
) {
    val ok: Boolean get() = error == null && text.isNotBlank()
}

/**
 * Owns the llama.cpp model lifecycle on an 8 GB phone: the model is loaded on
 * demand, only if enough RAM is actually free, and released automatically after
 * [LocalAIState.idleTimeoutSeconds] of inactivity so Android can reclaim the
 * memory. Weights always come from an owner-imported .gguf file.
 */
class LocalAIEngine(
    context: Context,
    private val modelManager: ModelManager,
    private val settingsRepository: SettingsRepository,
    private val memoryEngine: MemoryEngine,
    private val loggingEngine: LoggingEngine,
) {

    private val appContext = context.applicationContext
    private val activityManager =
        appContext.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val mutex = Mutex()

    private val _state = MutableStateFlow(LocalAIState(nativeVersion = LlamaBridge.version()))
    val state: StateFlow<LocalAIState> = _state.asStateFlow()

    @Volatile
    private var modelPtr: Long = 0L

    @Volatile
    private var contextPtr: Long = 0L

    @Volatile
    private var lastUsedAt: Long = 0L

    init {
        scope.launch {
            settingsRepository.settings.collect { settings ->
                _state.update {
                    it.copy(
                        modelId = settings.llmModelId,
                        contextSize = settings.llmContextSize,
                        temperature = settings.llmTemperature,
                        topP = settings.llmTopP,
                        topK = settings.llmTopK,
                        persona = PersonaStyle.from(settings.llmPersona),
                        idleTimeoutSeconds = settings.llmIdleTimeoutSeconds,
                    )
                }
                refreshRam()
            }
        }
        scope.launch {
            while (true) {
                delay(IDLE_CHECK_MS)
                val current = _state.value
                val unusedFor = System.currentTimeMillis() - lastUsedAt
                if (current.loaded && !current.generating &&
                    unusedFor > current.idleTimeoutSeconds * 1000L
                ) {
                    unload("Idle for ${unusedFor / 1000}s — model unloaded to free RAM")
                }
                refreshRam()
            }
        }
    }

    fun refreshRam() {
        val info = ActivityManager.MemoryInfo()
        runCatching { activityManager.getMemoryInfo(info) }
        _state.update {
            it.copy(
                ramFreeMb = (info.availMem / MB).toInt(),
                ramTotalMb = (info.totalMem / MB).toInt(),
            )
        }
    }

    suspend fun loadModel(modelId: String? = null) = mutex.withLock {
        loadInternal(
            modelManager.find(modelId.orEmpty())
                ?: modelManager.firstUsable(ModelKind.LLM),
        )
    }

    suspend fun unload(reason: String = "Unloaded by owner") = mutex.withLock {
        unloadInternal(reason)
    }

    suspend fun reply(
        userText: String,
        persona: PersonaStyle = _state.value.persona,
        maxTokens: Int = 320,
    ): AIResponse = mutex.withLock {
        val trimmed = userText.trim()
        if (trimmed.isEmpty()) return@withLock AIResponse(error = "Nothing to answer")
        if (!LlamaBridge.available) {
            return@withLock AIResponse(error = "llama.cpp native library is unavailable on this build")
        }

        _state.update { it.copy(generating = true, error = null) }
        try {
            val loaded = _state.value.loaded || loadInternal(
                modelManager.find(_state.value.modelId)
                    ?: modelManager.firstUsable(ModelKind.LLM),
            )
            if (!loaded) {
                return@withLock AIResponse(error = _state.value.error ?: "No local model is loaded")
            }

            val prompt = buildPrompt(trimmed, persona)
            val started = System.currentTimeMillis()
            val bytes = LlamaBridge.nativeGenerate(
                modelPtr,
                contextPtr,
                prompt,
                maxTokens,
                _state.value.temperature,
                _state.value.topP,
                _state.value.topK,
                (System.nanoTime() and 0x7fffffff).toInt(),
            )
            val latency = System.currentTimeMillis() - started
            val text = String(bytes, Charsets.UTF_8).trim()
            val approxTokens = (text.length / 4).coerceAtLeast(1)
            val throughput = if (latency > 0) approxTokens * 1000.0 / latency else 0.0

            lastUsedAt = System.currentTimeMillis()
            _state.update {
                it.copy(
                    generating = false,
                    lastLatencyMs = latency,
                    lastTokensPerSecond = throughput,
                    requestCount = it.requestCount + 1,
                    error = null,
                )
            }
            loggingEngine.log(
                LogCategory.VOICE,
                "Local AI answered in ${latency}ms with ${_state.value.modelLabel}",
            )
            AIResponse(
                text = text,
                modelLabel = _state.value.modelLabel,
                latencyMs = latency,
                tokensPerSecond = throughput,
            )
        } catch (failure: Throwable) {
            loggingEngine.log(LogCategory.SYSTEM, "Local AI failure: ${failure.message}")
            _state.update { it.copy(generating = false, error = failure.message) }
            AIResponse(error = failure.message ?: "Local generation failed")
        } finally {
            _state.update { it.copy(generating = false) }
        }
    }

    suspend fun applySettings(
        temperature: Float? = null,
        contextSize: Int? = null,
        topP: Float? = null,
        topK: Int? = null,
        persona: PersonaStyle? = null,
    ) {
        temperature?.let { settingsRepository.setLlmTemperature(it) }
        contextSize?.let { settingsRepository.setLlmContextSize(it) }
        topP?.let { settingsRepository.setLlmTopP(it) }
        topK?.let { settingsRepository.setLlmTopK(it) }
        persona?.let { settingsRepository.setLlmPersona(it.storageKey) }
        val reloadNeeded = contextSize != null && _state.value.loaded
        if (reloadNeeded) {
            loggingEngine.log(LogCategory.SYSTEM, "Context size changed — reloading local model")
            unload("Context size changed")
        }
    }

    suspend fun selectModel(id: String) {
        settingsRepository.setLlmModelId(id)
        if (_state.value.loaded) unload("Switched local model")
    }

    // ---------------------------------------------------------------- internals

    private suspend fun loadInternal(model: com.cyron.CyronCore.ImportedModel?): Boolean {
        if (model == null) {
            _state.update { it.copy(error = "Import a quantized .gguf model first") }
            return false
        }
        val file: File? = modelManager.ggufFile(model.id)
        if (file == null || !file.isFile) {
            _state.update { it.copy(error = "No .gguf file inside ${model.displayName}") }
            return false
        }

        if (loadedFor(model.id)) {
            lastUsedAt = System.currentTimeMillis()
            return true
        }

        val fileMb = (file.length() / MB).toInt()
        refreshRam()
        val freeMb = _state.value.ramFreeMb
        val requiredMb = fileMb + SAFETY_MARGIN_MB
        if (freeMb in 1 until requiredMb) {
            val message = "Not enough free RAM: ${fileMb}MB model needs about " +
                "${requiredMb}MB, only ${freeMb}MB available. Close apps and retry."
            _state.update { it.copy(error = message) }
            loggingEngine.log(LogCategory.SYSTEM, message)
            return false
        }

        _state.update {
            it.copy(loading = true, error = null, modelId = model.id, modelLabel = model.displayName, modelSizeMb = fileMb)
        }
        unloadInternal("Switching model", silent = true)

        val threads = (Runtime.getRuntime().availableProcessors() / 2).coerceIn(2, 6)
        val loadedModel = withContext(Dispatchers.IO) {
            LlamaBridge.nativeLoadModel(file.absolutePath, threads)
        }
        if (loadedModel == 0L) {
            _state.update {
                it.copy(loading = false, loaded = false, error = "llama.cpp could not load ${file.name}")
            }
            return false
        }

        val context = withContext(Dispatchers.IO) {
            LlamaBridge.nativeCreateContext(loadedModel, _state.value.contextSize, threads)
        }
        if (context == 0L) {
            withContext(Dispatchers.IO) { LlamaBridge.nativeFreeModel(loadedModel) }
            _state.update {
                it.copy(loading = false, loaded = false, error = "Could not create a ${_state.value.contextSize}-token context")
            }
            return false
        }

        modelPtr = loadedModel
        contextPtr = context
        lastUsedAt = System.currentTimeMillis()
        _state.update { it.copy(loading = false, loaded = true, error = null) }
        loggingEngine.log(
            LogCategory.SYSTEM,
            "Local model loaded on demand: ${model.displayName} (${fileMb}MB, ${threads} threads)",
        )
        return true
    }

    private fun loadedFor(modelId: String): Boolean =
        _state.value.loaded && modelPtr != 0L && contextPtr != 0L && _state.value.modelId == modelId

    private fun unloadInternal(reason: String, silent: Boolean = false) {
        if (contextPtr != 0L) {
            runCatching { LlamaBridge.nativeFreeContext(contextPtr) }
            contextPtr = 0L
        }
        if (modelPtr != 0L) {
            runCatching { LlamaBridge.nativeFreeModel(modelPtr) }
            modelPtr = 0L
        }
        _state.update { it.copy(loaded = false, loading = false) }
        if (!silent) {
            loggingEngine.log(LogCategory.SYSTEM, reason)
        }
        refreshRam()
    }

    private suspend fun buildPrompt(userText: String, persona: PersonaStyle): String {
        val facts = runCatching { memoryEngine.recentFacts(FACT_LIMIT) }.getOrDefault(emptyList())
        val turns = runCatching { memoryEngine.recentTurns(HISTORY_LIMIT) }.getOrDefault(emptyList())

        val system = buildString {
            append(persona.systemPrompt)
            append("\nYou run fully offline on the owner's phone. If something needs the network, say so.")
            if (facts.isNotEmpty()) {
                append("\nKnown owner facts:")
                facts.forEach { fact -> append("\n- ${fact.key}: ${fact.value}") }
            }
        }

        if (!LlamaBridge.available || modelPtr == 0L) {
            return "$system\nuser: $userText\nassistant:"
        }

        val roles = mutableListOf("system")
        val contents = mutableListOf(system)
        turns.forEach { turn ->
            val role = if (turn.role == "assistant") "assistant" else "user"
            roles += role
            contents += turn.text
        }
        roles += "user"
        contents += userText

        val templated = runCatching {
            String(
                LlamaBridge.nativeApplyChatTemplate(
                    modelPtr,
                    roles.toTypedArray(),
                    contents.toTypedArray(),
                    true,
                ),
                Charsets.UTF_8,
            )
        }.getOrDefault("")

        if (templated.isNotBlank()) return templated

        return buildString {
            append("system: ").append(system).append('\n')
            turns.forEach { turn ->
                append(if (turn.role == "assistant") "assistant: " else "user: ")
                append(turn.text).append('\n')
            }
            append("user: ").append(userText).append('\n').append("assistant:")
        }
    }

    fun statusLine(): String {
        val current = _state.value
        return if (current.loaded) {
            String.format(
                Locale.US,
                "%s · %d MB · %.1f tok/s",
                current.modelLabel,
                current.modelSizeMb,
                current.lastTokensPerSecond,
            )
        } else {
            "Local model idle — loads on demand"
        }
    }

    private companion object {
        const val MB = 1024L * 1024L
        const val SAFETY_MARGIN_MB = 512
        const val IDLE_CHECK_MS = 15_000L
        const val FACT_LIMIT = 10
        const val HISTORY_LIMIT = 8
    }
}
