package com.cyron.CyronCore

import android.content.Intent
import android.os.Bundle
import android.service.voice.VoiceInteractionService
import android.service.voice.VoiceInteractionSession
import android.service.voice.VoiceInteractionSessionService

/**
 * Declares CYRON as a candidate Default Assistant so the owner can grant the
 * system Assistant role from the first-boot diagnostics screen.
 */
class CyronAssistantService : VoiceInteractionService() {

    override fun onLaunchVoiceAssistFromKeyguard() {
        super.onLaunchVoiceAssistFromKeyguard()
        launchAssistantUi()
    }

    private fun launchAssistantUi() {
        val launch = packageManager.getLaunchIntentForPackage(packageName) ?: return
        launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        runCatching { startActivity(launch) }
    }
}

/** Minimal session used while CYRON holds the Assistant role. */
class CyronSessionService : VoiceInteractionSessionService() {
    override fun onNewSession(args: Bundle?): VoiceInteractionSession =
        CyronVoiceSession(this)
}

class CyronVoiceSession(service: VoiceInteractionSessionService) :
    VoiceInteractionSession(service) {

    override fun onShow(args: Bundle?, showFlags: Int) {
        super.onShow(args, showFlags)
        val launch = context.packageManager.getLaunchIntentForPackage(context.packageName)
        if (launch != null) {
            launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            runCatching { context.startActivity(launch) }
        }
        hide()
    }
}
