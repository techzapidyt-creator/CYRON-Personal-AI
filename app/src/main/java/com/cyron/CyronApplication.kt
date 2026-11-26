package com.cyron

import android.app.Application
import com.cyron.CyronCore.CyronContainer
import com.cyron.LoggingEngine.LogCategory

class CyronApplication : Application() {

    lateinit var container: CyronContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = CyronContainer(this)
        container.loggingEngine.log(LogCategory.SYSTEM, "CYRON booted · offline-first assistant ready.")
    }

    override fun onTerminate() {
        container.voiceInputController.release()
        container.ttsController.shutdown()
        container.releaseVoiceEngines()
        super.onTerminate()
    }
}
