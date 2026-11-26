package com.cyron.VoiceInteractionEngine

import android.content.Intent
import android.os.Bundle
import android.service.voice.VoiceInteractionService
import android.service.voice.VoiceInteractionSession
import android.service.voice.VoiceInteractionSessionService
import com.cyron.CyronApplication
import com.cyron.LoggingEngine.LogCategory
import com.cyron.UserInterface.MainActivity

/**
 * Android Default Digital Assistant entry point. Declaring this service (with
 * BIND_VOICE_INTERACTION and the voice-interaction metadata) is what lets the
 * owner pick CYRON under Settings → Default assistant app.
 */
class CyronVoiceInteractionService : VoiceInteractionService() {

    override fun onReady() {
        super.onReady()
        instance = this
        log("CYRON holds the Default Assistant role")
    }

    override fun onShutdown() {
        super.onShutdown()
        instance = null
    }

    override fun onLaunchVoiceAssistFromKeyguard() {
        super.onLaunchVoiceAssistFromKeyguard()
        openAssistant()
    }

    private fun openAssistant() {
        val intent = Intent(this, MainActivity::class.java).addFlags(
            Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP,
        )
        runCatching { startActivity(intent) }
    }

    private fun log(message: String) {
        (application as? CyronApplication)?.container?.loggingEngine
            ?.log(LogCategory.VOICE, message)
    }

    companion object {
        @Volatile
        var instance: CyronVoiceInteractionService? = null
            private set
    }
}

/** Creates the CYRON assistant session on demand. */
class CyronVoiceInteractionSessionService : VoiceInteractionSessionService() {

    override fun onNewSession(args: Bundle?): VoiceInteractionSession =
        CyronVoiceInteractionSession(this)
}
