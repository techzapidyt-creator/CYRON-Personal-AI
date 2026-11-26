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
import kotlinx.coroutines.flow.map

private const val DATASTORE_NAME = "cyron_settings"

private val Context.cyronDataStore: DataStore<Preferences> by preferencesDataStore(name = DATASTORE_NAME)

/**
 * Single source of truth for owner customization. Everything is stored
 * locally on the device; nothing is ever uploaded.
 */
class SettingsRepository(context: Context) {

    private val dataStore = context.applicationContext.cyronDataStore

    val settings: Flow<AppSettings> = dataStore.data.map { prefs ->
        AppSettings(
            assistantName = prefs[Keys.ASSISTANT_NAME]?.takeIf { it.isNotBlank() }
                ?: CyronConstants.DEFAULT_ASSISTANT_NAME,
            wakeWord = prefs[Keys.WAKE_WORD]?.takeIf { it.isNotBlank() }
                ?: CyronConstants.DEFAULT_WAKE_WORD,
            voiceName = prefs[Keys.VOICE_NAME] ?: "",
            pitch = (prefs[Keys.PITCH] ?: CyronConstants.DEFAULT_PITCH).coerceIn(0.5f, 2.0f),
            speed = (prefs[Keys.SPEED] ?: CyronConstants.DEFAULT_SPEED).coerceIn(0.5f, 2.0f),
            language = AppLanguage.fromStorage(prefs[Keys.LANGUAGE]),
            sessionTimeoutSeconds = (prefs[Keys.SESSION_TIMEOUT]
                ?: CyronConstants.DEFAULT_SESSION_TIMEOUT_SECONDS).coerceIn(
                CyronConstants.MIN_SESSION_TIMEOUT_SECONDS,
                CyronConstants.MAX_SESSION_TIMEOUT_SECONDS,
            ),
            onboardingCompleted = prefs[Keys.ONBOARDING_COMPLETED] ?: false,
        )
    }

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
    }
}
