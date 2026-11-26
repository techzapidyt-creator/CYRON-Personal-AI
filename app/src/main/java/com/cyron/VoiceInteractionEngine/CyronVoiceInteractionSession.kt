package com.cyron.VoiceInteractionEngine

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.service.voice.VoiceInteractionSession
import com.cyron.CyronApplication
import com.cyron.CyronCore.CyronForegroundService
import com.cyron.LoggingEngine.LogCategory

/**
 * A full assist session: CYRON listens offline, verifies the speaker, runs the
 * command and speaks the reply through the microphone foreground service.
 */
class CyronVoiceInteractionSession(context: Context) : VoiceInteractionSession(context) {

    override fun onShow(args: Bundle?, showFlags: Int) {
        super.onShow(args, showFlags)

        val application = context.applicationContext as? CyronApplication
        if (application == null) {
            hide()
            return
        }
        val container = application.container

        runCatching {
            context.startForegroundService(
                Intent(context, CyronForegroundService::class.java)
                    .setAction(CyronForegroundService.ACTION_SYNC),
            )
        }

        container.voiceRuntime.requestListening(source = "assistant_session")
        container.loggingEngine.log(LogCategory.VOICE, "Assistant session invoked")
        hide()
    }

    override fun onHide() {
        super.onHide()
    }
}
