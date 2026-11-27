package com.cyron.CyronCore

import android.content.Context
import com.cyron.CommandProcessor.CommandProcessor
import com.cyron.DeviceControlEngine.AlarmScheduler
import com.cyron.DiagnosticsEngine.DiagnosticsEngine
import com.cyron.LocalAIEngine.LocalAIEngine
import com.cyron.LoggingEngine.LoggingEngine
import com.cyron.NetworkPermissionEngine.CyronNetworkClient
import com.cyron.PrivacyEngine.PrivacyEngine
import com.cyron.SecurityEngine.KeystoreVault
import com.cyron.SecurityEngine.SecurityEngine
import com.cyron.SpeechRecognitionEngine.SpeechRecognitionEngine
import com.cyron.SpeechSynthesisEngine.AndroidTtsEngine
import com.cyron.SpeechSynthesisEngine.SpeechSynthesisEngine
import com.cyron.VoiceIdentityEngine.VoiceIdentityEngine
import com.cyron.TaskPlanner.TaskPlanner
import com.cyron.VoiceIdentityEngine.VoiceProfileStore
import com.cyron.WakeWordEngine.WakeWordEngine

/**
 * Hand-rolled dependency graph. Keeps the engines independent of the UI layer
 * and makes the MVVM view models trivially constructible.
 */
class CyronContainer(context: Context) {

    private val appContext = context.applicationContext

    /** Application context for view models that need one (permissions, intents). */
    fun appContext(): Context = appContext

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
            commandProcessor = commandProcessor,
        )
    }

    // ---------------------------------------------------------------- Step 3
    val appManager: com.cyron.DeviceControlEngine.AppManager by lazy {
        com.cyron.DeviceControlEngine.AppManager(appContext)
    }
    val hardwareController: com.cyron.DeviceControlEngine.HardwareController by lazy {
        com.cyron.DeviceControlEngine.HardwareController(appContext)
    }
    val deviceStatsProvider: com.cyron.DeviceControlEngine.DeviceStatsProvider by lazy {
        com.cyron.DeviceControlEngine.DeviceStatsProvider(appContext)
    }
    val fileManagerEngine: com.cyron.FileManagementEngine.FileManagerEngine by lazy {
        com.cyron.FileManagementEngine.FileManagerEngine(appContext, loggingEngine)
    }
    val contactRepository: com.cyron.CommunicationEngine.ContactRepository by lazy {
        com.cyron.CommunicationEngine.ContactRepository(appContext)
    }
    val callLauncher: com.cyron.CommunicationEngine.CallLauncher by lazy {
        com.cyron.CommunicationEngine.CallLauncher(appContext)
    }
    val messageComposer: com.cyron.CommunicationEngine.MessageComposer by lazy {
        com.cyron.CommunicationEngine.MessageComposer(appContext, loggingEngine)
    }
    val alarmScheduler: AlarmScheduler by lazy { AlarmScheduler(appContext) }
    val memoryEngine: com.cyron.MemoryEngine.MemoryEngine by lazy {
        com.cyron.MemoryEngine.MemoryEngine(appContext, keystoreVault, loggingEngine, alarmScheduler)
    }

    // ---------------------------------------------------------------- Step 4
    val localAIEngine: LocalAIEngine by lazy {
        LocalAIEngine(appContext, modelManager, settingsRepository, memoryEngine, loggingEngine)
    }
    val commandProcessor: CommandProcessor by lazy {
        CommandProcessor(
            context = appContext,
            appManager = appManager,
            hardware = hardwareController,
            stats = deviceStatsProvider,
            contacts = contactRepository,
            calls = callLauncher,
            messages = messageComposer,
            memory = memoryEngine,
            localAI = localAIEngine,
            logging = loggingEngine,
            alarms = alarmScheduler,
        )
    }
    val taskPlanner: TaskPlanner by lazy {
        TaskPlanner(commandProcessor, localAIEngine, loggingEngine)
    }

    fun releaseVoiceEngines() {
        wakeWordEngine.release()
        speechRecognitionEngine.release()
        speechSynthesisEngine.shutdown()
        voiceIdentityEngine.release()
        memoryEngine.close()
    }
}
