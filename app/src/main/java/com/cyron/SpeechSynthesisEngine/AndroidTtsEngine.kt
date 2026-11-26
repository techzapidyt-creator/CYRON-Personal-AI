package com.cyron.SpeechSynthesisEngine

import android.content.Context
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import com.cyron.CyronCore.AppLanguage
import com.cyron.CyronCore.AppSettings
import com.cyron.CyronCore.VoiceOption
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale

/**
 * Android TextToSpeech tuned for Indian English / Hindi: installed offline
 * voices only, the owner's pitch and speed, and `hi-IN` / `en-IN` fallbacks.
 */
class AndroidTtsEngine(context: Context) {

    private val appContext = context.applicationContext

    private val _ready = MutableStateFlow(false)
    val ready: StateFlow<Boolean> = _ready.asStateFlow()

    private val _voices = MutableStateFlow<List<VoiceOption>>(emptyList())
    val voices: StateFlow<List<VoiceOption>> = _voices.asStateFlow()

    private val _isSpeaking = MutableStateFlow(false)
    val isSpeaking: StateFlow<Boolean> = _isSpeaking.asStateFlow()

    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error.asStateFlow()

    private var tts: TextToSpeech? = null
    private var initializing = false
    private var utteranceCounter = 0

    fun initialize() {
        if (initializing || tts != null) return
        initializing = true
        tts = TextToSpeech(appContext) { status ->
            initializing = false
            if (status != TextToSpeech.SUCCESS) {
                _ready.value = false
                _error.value = "No offline Android TTS engine is installed"
                return@TextToSpeech
            }
            tts?.let { engine ->
                engine.language = Locale.forLanguageTag("en-IN")
                engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(utteranceId: String?) {
                        _isSpeaking.value = true
                    }

                    override fun onDone(utteranceId: String?) {
                        _isSpeaking.value = false
                    }

                    @Deprecated("Deprecated in Java")
                    override fun onError(utteranceId: String?) {
                        _isSpeaking.value = false
                        _error.value = "Speech synthesis failed"
                    }

                    override fun onError(utteranceId: String?, errorCode: Int) {
                        _isSpeaking.value = false
                        _error.value = "Speech synthesis failed ($errorCode)"
                    }
                })
                _voices.value = collectOfflineVoices(engine)
                _ready.value = true
            }
        }
    }

    fun speak(text: String, settings: AppSettings): Boolean {
        initialize()
        val engine = tts ?: return false
        if (!_ready.value || text.isBlank()) return false

        val availableVoices = runCatching { engine.voices }.getOrNull().orEmpty()
        val preferred = settings.voiceName.takeIf { it.isNotBlank() }
            ?.let { name -> availableVoices.firstOrNull { it.name == name } }
        if (preferred != null) {
            engine.voice = preferred
        } else {
            engine.language = Locale.forLanguageTag(settings.language.speechTag)
        }
        engine.setPitch(settings.pitch.coerceIn(0.5f, 2.0f))
        engine.setSpeechRate(settings.speed.coerceIn(0.5f, 2.0f))

        val utteranceId = "cyron-${utteranceCounter++}"
        val params = Bundle().apply {
            putString(TextToSpeech.Engine.KEY_PARAM_UTTERANCE_ID, utteranceId)
        }
        val result = engine.speak(text, TextToSpeech.QUEUE_FLUSH, params, utteranceId)
        if (result != TextToSpeech.SUCCESS) {
            _error.value = "Speech synthesis is unavailable for this language"
            return false
        }
        _error.value = null
        return true
    }

    fun samplePhrase(assistantName: String, language: AppLanguage): String = when (language) {
        AppLanguage.HINDI -> "नमस्ते, मैं $assistantName हूँ। आपकी निजी सहायक, पूरी तरह ऑफ़लाइन।"
        AppLanguage.HINGLISH -> "Namaste, main $assistantName hoon. Aapki private assistant, fully offline."
        AppLanguage.ENGLISH -> "Hello, I am $assistantName. Your private assistant, fully offline."
    }

    fun stop() {
        runCatching { tts?.stop() }
        _isSpeaking.value = false
    }

    fun shutdown() {
        runCatching { tts?.shutdown() }
        tts = null
        _ready.value = false
        _voices.value = emptyList()
    }

    private fun collectOfflineVoices(engine: TextToSpeech): List<VoiceOption> {
        val installed = runCatching { engine.voices }.getOrNull().orEmpty()
        return installed.asSequence()
            .filter { voice -> !voice.isNetworkConnectionRequired }
            .filter { voice -> supports(voice.locale) }
            .map { voice -> voice.toOption() }
            .distinctBy { it.id }
            .sortedWith(compareBy({ it.isHindi }, { it.label }))
            .toList()
    }

    private fun supports(locale: Locale): Boolean {
        val language = locale.language.lowercase(Locale.US)
        return language == "en" || language == "hi"
    }

    private fun Voice.toOption(): VoiceOption {
        val name = name ?: "voice"
        val lower = name.lowercase(Locale.US)
        val gender = when {
            lower.contains("female") -> "Female"
            lower.contains("male") -> "Male"
            else -> "Neutral"
        }
        val isHindi = locale.language.equals("hi", ignoreCase = true)
        val languageLabel = if (isHindi) "Hindi" else "English"
        return VoiceOption(
            id = name,
            label = "$languageLabel · $gender",
            localeLabel = locale.displayName ?: languageLabel,
            isHindi = isHindi,
        )
    }
}
