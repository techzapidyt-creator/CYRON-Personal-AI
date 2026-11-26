package com.cyron.CyronCore

import android.content.Context
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.Voice
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale

/**
 * Offline TTS Voice Studio: exposes installed, non-network voices and speaks
 * test phrases with the owner's pitch / speed preferences.
 */
class TtsController(context: Context) {

    private val appContext = context.applicationContext
    private val _voices = MutableStateFlow<List<VoiceOption>>(emptyList())
    val voices: StateFlow<List<VoiceOption>> = _voices.asStateFlow()

    private val _isReady = MutableStateFlow(false)
    val isReady: StateFlow<Boolean> = _isReady.asStateFlow()

    private val _lastSpoken = MutableStateFlow<String?>(null)
    val lastSpoken: StateFlow<String?> = _lastSpoken.asStateFlow()

    private var tts: TextToSpeech? = null
    private var initializing = false

    fun initialize() {
        if (initializing || tts != null) return
        initializing = true
        tts = TextToSpeech(appContext) { status ->
            initializing = false
            if (status == TextToSpeech.SUCCESS) {
                tts?.let { engine ->
                    engine.language = Locale.forLanguageTag("en-IN")
                    _voices.value = collectOfflineVoices(engine)
                    _isReady.value = true
                }
            } else {
                _isReady.value = false
            }
        }
    }

    private fun collectOfflineVoices(engine: TextToSpeech): List<VoiceOption> {
        val installed = runCatching { engine.voices }.getOrNull().orEmpty()
        return installed
            .asSequence()
            .filter { voice -> !voice.isNetworkConnectionRequired }
            .filter { voice -> isSupportedLocale(voice.locale) }
            .map { voice -> voice.toOption() }
            .distinctBy { it.id }
            .sortedWith(compareBy({ it.isHindi }, { it.label }))
            .toList()
    }

    private fun isSupportedLocale(locale: Locale): Boolean {
        val language = locale.language.lowercase(Locale.US)
        return language == "en" || language == "hi"
    }

    private fun Voice.toOption(): VoiceOption {
        val name = name ?: "voice"
        val lower = name.lowercase(Locale.US)
        val inferredGender = when {
            lower.contains("female") -> "Female"
            lower.contains("male") -> "Male"
            else -> "Neutral"
        }
        val languageLabel = if (locale.language.equals("hi", ignoreCase = true)) "Hindi" else "English"
        val display = "$languageLabel · $inferredGender"
        return VoiceOption(
            id = name,
            label = display,
            localeLabel = locale.displayName ?: languageLabel,
            isHindi = locale.language.equals("hi", ignoreCase = true),
        )
    }

    fun speak(
        text: String,
        voiceId: String?,
        pitch: Float,
        speed: Float,
        language: AppLanguage,
        onMissingVoice: (() -> Unit)? = null,
    ) {
        initialize()
        val engine = tts
        if (engine == null || !_isReady.value) {
            onMissingVoice?.invoke()
            return
        }
        val availableVoices = runCatching { engine.voices }.getOrNull().orEmpty()
        val voice = voiceId?.let { id -> availableVoices.firstOrNull { it.name == id } }
        if (voice != null) {
            engine.voice = voice
        } else {
            engine.language = Locale.forLanguageTag(language.speechTag)
        }
        engine.setPitch(pitch.coerceIn(0.5f, 2.0f))
        engine.setSpeechRate(speed.coerceIn(0.5f, 2.0f))
        val result = engine.speak(text, TextToSpeech.QUEUE_FLUSH, Bundle(), "cyron-voice-test")
        if (result == TextToSpeech.SUCCESS) {
            _lastSpoken.value = text
        } else {
            onMissingVoice?.invoke()
        }
    }

    fun samplePhrase(assistantName: String, language: AppLanguage): String = when (language) {
        AppLanguage.HINDI -> "नमस्ते, मैं $assistantName हूँ। आपकी निजी सहायक, पूरी तरह ऑफ़लाइन।"
        AppLanguage.HINGLISH -> "Namaste, main $assistantName hoon. Aapki private assistant, fully offline."
        AppLanguage.ENGLISH -> "Hello, I am $assistantName. Your private assistant, fully offline."
    }

    fun stop() {
        runCatching { tts?.stop() }
    }

    fun shutdown() {
        runCatching { tts?.shutdown() }
        tts = null
        _isReady.value = false
        _voices.value = emptyList()
    }
}
