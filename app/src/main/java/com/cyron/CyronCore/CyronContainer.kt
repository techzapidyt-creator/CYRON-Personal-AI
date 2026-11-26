package com.cyron.CyronCore

import android.content.Context
import com.cyron.DiagnosticsEngine.DiagnosticsEngine
import com.cyron.LoggingEngine.LoggingEngine
import com.cyron.NetworkPermissionEngine.CyronNetworkClient
import com.cyron.PrivacyEngine.PrivacyEngine
import com.cyron.SecurityEngine.SecurityEngine

/**
 * Hand-rolled dependency graph for Step 1. Keeps the engines independent of the
 * UI layer and makes the MVVM view models trivially constructible.
 */
class CyronContainer(context: Context) {

    private val appContext = context.applicationContext

    val loggingEngine: LoggingEngine by lazy { LoggingEngine(appContext) }
    val settingsRepository: SettingsRepository by lazy { SettingsRepository(appContext) }
    val diagnosticsEngine: DiagnosticsEngine by lazy { DiagnosticsEngine(appContext) }
    val securityEngine: SecurityEngine by lazy { SecurityEngine(appContext, loggingEngine) }
    val privacyEngine: PrivacyEngine by lazy { PrivacyEngine(appContext, loggingEngine) }
    val networkClient: CyronNetworkClient by lazy { CyronNetworkClient(privacyEngine, loggingEngine) }
    val systemStatsProvider: SystemStatsProvider by lazy { SystemStatsProvider(appContext) }
    val voiceInputController: VoiceInputController by lazy { VoiceInputController(appContext) }
    val ttsController: TtsController by lazy { TtsController(appContext) }
}
