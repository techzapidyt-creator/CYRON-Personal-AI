package com.cyron.CyronCore

import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import androidx.annotation.RequiresApi
import com.cyron.CyronApplication
import com.cyron.LoggingEngine.LogCategory

/**
 * Quick Settings tile: starts or stops the voice session. Works from the lock
 * screen as a quick trigger when the wake word is paused for battery.
 */
@RequiresApi(Build.VERSION_CODES.N)
class CyronTileService : TileService() {

    override fun onStartListening() {
        super.onStartListening()
        refreshTile()
    }

    override fun onClick() {
        super.onClick()
        if (isLocked) {
            unlockAndRun { toggleSession() }
        } else {
            toggleSession()
        }
    }

    override fun onTileRemoved() {
        super.onTileRemoved()
        val container = (application as? CyronApplication)?.container ?: return
        container.loggingEngine.log(LogCategory.VOICE, "Quick Settings tile removed")
    }

    private fun toggleSession() {
        val container = (application as? CyronApplication)?.container ?: return
        val runtime = container.voiceRuntime
        if (runtime.state.value.micOn) {
            runtime.stopVoiceSession()
        } else {
            runtime.startVoiceSession()
        }
        refreshTile()
    }

    private fun refreshTile() {
        val tile = qsTile ?: return
        val container = (application as? CyronApplication)?.container
        val runtime = container?.voiceRuntime?.state?.value
        val micOn = runtime?.micOn == true
        tile.state = if (micOn) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        tile.label = if (micOn) "CYRON · Mic ON" else "CYRON · Mic OFF"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            tile.subtitle = if (micOn) {
                runtime?.backendLabel.orEmpty().ifBlank { "Listening" }
            } else {
                "Tap to arm"
            }
        }
        tile.updateTile()
    }
}
