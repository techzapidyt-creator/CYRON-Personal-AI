package com.cyron.CyronCore

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private const val DATASTORE_NAME = "cyron_settings"

private val Context.cyronDataStore: DataStore<Preferences> by preferencesDataStore(name = DATASTORE_NAME)

/**
 * Single source of truth for owner customization. Everything is stored
 * locally on the device; nothing is ever uploaded.
 */
class SettingsRepository(context: Context) {

    private val dataStore = context.applicationContext.cyronDataStore

    val settings: Flow<AppSettings> = dataStore.data.map { prefs -> prefs.toSettings() }

    suspend fun current(): AppSettings = dataStore.data.first().toSettings()

    suspend fun setAssistantName(value: String) = edit { prefs ->
        prefs[Keys.ASSISTANT_NAME] = value.trim().takeIf { it.isNotEmpty() }
            ?: CyronConstants.DEFAULT_ASSISTANT_NAME
    }

    suspend fun setWakeWord(value: String) = edit { prefs ->
        prefs[Keys.WAKE_WORD] = value.trim().takeIf { it.isNotEmpty() }
            ?: CyronConstants.DEFAULT_WAKE_WORD
    }

    suspend fun setVoiceName(value: String) = edit { prefs -> prefs[Keys.VOICE_NAME] = value }

    suspend fun setPitch(value: Float) = edit { prefs -> prefs[Keys.PITCH] = value.coerceIn(0.5f, 2.0f) }

    suspend fun setSpeed(value: Float) = edit { prefs -> prefs[Keys.SPEED] = value.coerceIn(0.5f, 2.0f) }

    suspend fun setLanguage(value: AppLanguage) = edit { prefs -> prefs[Keys.LANGUAGE] = value.storageKey }

    suspend fun setSessionTimeout(seconds: Int) = edit { prefs ->
        prefs[Keys.SESSION_TIMEOUT] = seconds.coerceIn(
            CyronConstants.MIN_SESSION_TIMEOUT_SECONDS,
            CyronConstants.MAX_SESSION_TIMEOUT_SECONDS,
        )
    }

    suspend fun setOnboardingCompleted(completed: Boolean) = edit { prefs ->
        prefs[Keys.ONBOARDING_COMPLETED] = completed
    }

    // ------------------------------------------------------------ Step 2 settings

    suspend fun setWakeWordEnabled(enabled: Boolean) = edit { prefs ->
        prefs[Keys.WAKE_WORD_ENABLED] = enabled
    }

    suspend fun setWakeWordSensitivity(value: Float) = edit { prefs ->
        prefs[Keys.WAKE_WORD_SENSITIVITY] = value.coerceIn(0f, 1f)
    }

    suspend fun setWakeWordCooldownMs(value: Int) = edit { prefs ->
        prefs[Keys.WAKE_WORD_COOLDOWN] = value.coerceIn(500, 8_000)
    }

    suspend fun setMicAutoStart(enabled: Boolean) = edit { prefs -> prefs[Keys.MIC_AUTO_START] = enabled }

    suspend fun setSpeakerThreshold(value: Float) = edit { prefs ->
        prefs[Keys.SPEAKER_THRESHOLD] = value.coerceIn(
            CyronConstants.MIN_SPEAKER_THRESHOLD,
            CyronConstants.MAX_SPEAKER_THRESHOLD,
        )
    }

    suspend fun setVoiceProfile(enrolled: Boolean, sampleCount: Int) = edit { prefs ->
        prefs[Keys.VOICE_PROFILE_ENROLLED] = enrolled
        prefs[Keys.VOICE_SAMPLE_COUNT] = sampleCount
    }

    suspend fun setAsrModelId(value: String) = edit { prefs -> prefs[Keys.ASR_MODEL_ID] = value }

    suspend fun setKwsModelId(value: String) = edit { prefs -> prefs[Keys.KWS_MODEL_ID] = value }

    suspend fun setTtsModelId(value: String) = edit { prefs -> prefs[Keys.TTS_MODEL_ID] = value }

    suspend fun setSpeakerModelId(value: String) = edit { prefs -> prefs[Keys.SPEAKER_MODEL_ID] = value }

    // ------------------------------------------------------------ Step 4 settings

    suspend fun setLlmModelId(value: String) = edit { prefs -> prefs[Keys.LLM_MODEL_ID] = value }

    suspend fun setLlmContextSize(value: Int) = edit { prefs ->
        prefs[Keys.LLM_CONTEXT] = value.coerceIn(512, 8192)
    }

    suspend fun setLlmTemperature(value: Float) = edit { prefs ->
        prefs[Keys.LLM_TEMPERATURE] = value.coerceIn(0f, 2f)
    }

    suspend fun setLlmTopP(value: Float) = edit { prefs ->
        prefs[Keys.LLM_TOP_P] = value.coerceIn(0.1f, 1f)
    }

    suspend fun setLlmTopK(value: Int) = edit { prefs -> prefs[Keys.LLM_TOP_K] = value.coerceIn(1, 100) }

    suspend fun setLlmPersona(value: String) = edit { prefs -> prefs[Keys.LLM_PERSONA] = value }

    suspend fun setLlmIdleTimeout(seconds: Int) = edit { prefs ->
        prefs[Keys.LLM_IDLE_TIMEOUT] = seconds.coerceIn(30, 1800)
    }

    private fun Preferences.toSettings() = AppSettings(
        assistantName = this[Keys.ASSISTANT_NAME]?.takeIf { it.isNotBlank() }
            ?: CyronConstants.DEFAULT_ASSISTANT_NAME,
        wakeWord = this[Keys.WAKE_WORD]?.takeIf { it.isNotBlank() }
            ?: CyronConstants.DEFAULT_WAKE_WORD,
        voiceName = this[Keys.VOICE_NAME] ?: "",
        pitch = (this[Keys.PITCH] ?: CyronConstants.DEFAULT_PITCH).coerceIn(0.5f, 2.0f),
        speed = (this[Keys.SPEED] ?: CyronConstants.DEFAULT_SPEED).coerceIn(0.5f, 2.0f),
        language = AppLanguage.fromStorage(this[Keys.LANGUAGE]),
        sessionTimeoutSeconds = (this[Keys.SESSION_TIMEOUT]
            ?: CyronConstants.DEFAULT_SESSION_TIMEOUT_SECONDS).coerceIn(
            CyronConstants.MIN_SESSION_TIMEOUT_SECONDS,
            CyronConstants.MAX_SESSION_TIMEOUT_SECONDS,
        ),
        onboardingCompleted = this[Keys.ONBOARDING_COMPLETED] ?: false,
        wakeWordEnabled = this[Keys.WAKE_WORD_ENABLED] ?: true,
        wakeWordSensitivity = (this[Keys.WAKE_WORD_SENSITIVITY]
            ?: CyronConstants.DEFAULT_WAKE_WORD_SENSITIVITY).coerceIn(0f, 1f),
        wakeWordCooldownMs = (this[Keys.WAKE_WORD_COOLDOWN]
            ?: CyronConstants.DEFAULT_WAKE_WORD_COOLDOWN_MS).coerceIn(500, 8_000),
        micAutoStart = this[Keys.MIC_AUTO_START] ?: true,
        speakerThreshold = (this[Keys.SPEAKER_THRESHOLD]
            ?: CyronConstants.DEFAULT_SPEAKER_THRESHOLD).coerceIn(
            CyronConstants.MIN_SPEAKER_THRESHOLD,
            CyronConstants.MAX_SPEAKER_THRESHOLD,
        ),
        voiceProfileEnrolled = this[Keys.VOICE_PROFILE_ENROLLED] ?: false,
        voiceSampleCount = this[Keys.VOICE_SAMPLE_COUNT] ?: 0,
        asrModelId = this[Keys.ASR_MODEL_ID] ?: "",
        kwsModelId = this[Keys.KWS_MODEL_ID] ?: "",
        ttsModelId = this[Keys.TTS_MODEL_ID] ?: "",
        speakerModelId = this[Keys.SPEAKER_MODEL_ID] ?: "",
        llmModelId = this[Keys.LLM_MODEL_ID] ?: "",
        llmContextSize = (this[Keys.LLM_CONTEXT] ?: 2048).coerceIn(512, 8192),
        llmTemperature = (this[Keys.LLM_TEMPERATURE] ?: 0.7f).coerceIn(0f, 2f),
        llmTopP = (this[Keys.LLM_TOP_P] ?: 0.95f).coerceIn(0.1f, 1f),
        llmTopK = (this[Keys.LLM_TOP_K] ?: 40).coerceIn(1, 100),
        llmPersona = this[Keys.LLM_PERSONA] ?: "jarvis",
        llmIdleTimeoutSeconds = (this[Keys.LLM_IDLE_TIMEOUT] ?: 180).coerceIn(30, 1800),
    )

    private suspend fun edit(block: (androidx.datastore.preferences.core.MutablePreferences) -> Unit) {
        dataStore.edit { prefs -> block(prefs) }
    }

    private object Keys {
        val ASSISTANT_NAME = stringPreferencesKey("assistant_name")
        val WAKE_WORD = stringPreferencesKey("wake_word")
        val VOICE_NAME = stringPreferencesKey("voice_name")
        val PITCH = floatPreferencesKey("voice_pitch")
        val SPEED = floatPreferencesKey("voice_speed")
        val LANGUAGE = stringPreferencesKey("language")
        val SESSION_TIMEOUT = intPreferencesKey("session_timeout")
        val ONBOARDING_COMPLETED = booleanPreferencesKey("onboarding_completed")

        val WAKE_WORD_ENABLED = booleanPreferencesKey("wake_word_enabled")
        val WAKE_WORD_SENSITIVITY = floatPreferencesKey("wake_word_sensitivity")
        val WAKE_WORD_COOLDOWN = intPreferencesKey("wake_word_cooldown")
        val MIC_AUTO_START = booleanPreferencesKey("mic_auto_start")
        val SPEAKER_THRESHOLD = floatPreferencesKey("speaker_threshold")
        val VOICE_PROFILE_ENROLLED = booleanPreferencesKey("voice_profile_enrolled")
        val VOICE_SAMPLE_COUNT = intPreferencesKey("voice_sample_count")
        val ASR_MODEL_ID = stringPreferencesKey("asr_model_id")
        val KWS_MODEL_ID = stringPreferencesKey("kws_model_id")
        val TTS_MODEL_ID = stringPreferencesKey("tts_model_id")
        val SPEAKER_MODEL_ID = stringPreferencesKey("speaker_model_id")

        val LLM_MODEL_ID = stringPreferencesKey("llm_model_id")
        val LLM_CONTEXT = intPreferencesKey("llm_context_size")
        val LLM_TEMPERATURE = floatPreferencesKey("llm_temperature")
        val LLM_TOP_P = floatPreferencesKey("llm_top_p")
        val LLM_TOP_K = intPreferencesKey("llm_top_k")
        val LLM_PERSONA = stringPreferencesKey("llm_persona")
        val LLM_IDLE_TIMEOUT = intPreferencesKey("llm_idle_timeout")
    }
}
