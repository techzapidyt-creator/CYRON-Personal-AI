package com.cyron.CyronCore

import android.content.Context
import com.cyron.DiagnosticsEngine.DiagnosticsEngine
import com.cyron.LoggingEngine.LoggingEngine
import com.cyron.NetworkPermissionEngine.CyronNetworkClient
import com.cyron.PrivacyEngine.PrivacyEngine
import com.cyron.SecurityEngine.KeystoreVault
import com.cyron.SecurityEngine.SecurityEngine
import com.cyron.SpeechRecognitionEngine.SpeechRecognitionEngine
import com.cyron.SpeechSynthesisEngine.AndroidTtsEngine
import com.cyron.SpeechSynthesisEngine.SpeechSynthesisEngine
import com.cyron.VoiceIdentityEngine.VoiceIdentityEngine
import com.cyron.VoiceIdentityEngine.VoiceProfileStore
import com.cyron.WakeWordEngine.WakeWordEngine

/**
 * Hand-rolled dependency graph. Keeps the engines independent of the UI layer
 * and makes the MVVM view models trivially constructible.
 */
class CyronContainer(context: Context) {

    private val appContext = context.applicationContext

    // ---------------------------------------------------------------- Step 1
    val loggingEngine: LoggingEngine by lazy { LoggingEngine(appContext) }
    val settingsRepository: SettingsRepository by lazy { SettingsRepository(appContext) }
    val diagnosticsEngine: DiagnosticsEngine by lazy { DiagnosticsEngine(appContext) }
    val securityEngine: SecurityEngine by lazy { SecurityEngine(appContext, loggingEngine) }
    val privacyEngine: PrivacyEngine by lazy { PrivacyEngine(appContext, loggingEngine) }
    val networkClient: CyronNetworkClient by lazy { CyronNetworkClient(privacyEngine, loggingEngine) }
    val systemStatsProvider: SystemStatsProvider by lazy { SystemStatsProvider(appContext) }
    val voiceInputController: VoiceInputController by lazy { VoiceInputController(appContext) }
    val ttsController: TtsController by lazy { TtsController(appContext) }

    // ---------------------------------------------------------------- Step 2
    val keystoreVault: KeystoreVault by lazy { KeystoreVault(appContext) }
    val modelManager: ModelManager by lazy {
        ModelManager(appContext, settingsRepository, loggingEngine)
    }
    val voiceProfileStore: VoiceProfileStore by lazy { VoiceProfileStore(keystoreVault) }
    val speechRecognitionEngine: SpeechRecognitionEngine by lazy {
        SpeechRecognitionEngine(modelManager, loggingEngine)
    }
    val speechSynthesisEngine: SpeechSynthesisEngine by lazy {
        SpeechSynthesisEngine(AndroidTtsEngine(appContext), modelManager, loggingEngine)
    }
    val voiceIdentityEngine: VoiceIdentityEngine by lazy {
        VoiceIdentityEngine(modelManager, voiceProfileStore, settingsRepository, loggingEngine)
    }
    val wakeWordEngine: WakeWordEngine by lazy {
        WakeWordEngine(appContext, modelManager, speechRecognitionEngine, loggingEngine)
    }
    val voiceRuntime: CyronVoiceRuntime by lazy {
        CyronVoiceRuntime(
            appContext = appContext,
            settingsRepository = settingsRepository,
            recognitionEngine = speechRecognitionEngine,
            synthesisEngine = speechSynthesisEngine,
            identityEngine = voiceIdentityEngine,
            wakeWordEngine = wakeWordEngine,
            loggingEngine = loggingEngine,
        )
    }

    fun releaseVoiceEngines() {
        wakeWordEngine.release()
        speechRecognitionEngine.release()
        speechSynthesisEngine.shutdown()
        voiceIdentityEngine.release()
    }
}
