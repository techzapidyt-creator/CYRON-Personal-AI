package com.cyron.WakeWordEngine

import android.os.SystemClock

/**
 * Guards against false activations: a wake word must clear a confidence
 * threshold, respect a cooldown, and never re-trigger instantly from the same
 * utterance. Rejections are counted so the UI can explain what happened.
 */
class FalseActivationFilter {

    private var lastAcceptedAt = 0L
    private var lastEventAt = 0L

    var rejections: Int = 0
        private set

    fun shouldAccept(
        confidence: Float,
        threshold: Float,
        cooldownMs: Int,
        now: Long = SystemClock.elapsedRealtime(),
    ): Boolean {
        if (confidence < threshold) {
            rejections++
            return false
        }
        if (lastEventAt != 0L && now - lastEventAt < MIN_EVENT_GAP_MS) {
            rejections++
            return false
        }
        if (lastAcceptedAt != 0L && now - lastAcceptedAt < cooldownMs) {
            rejections++
            return false
        }
        lastAcceptedAt = now
        lastEventAt = now
        return true
    }

    fun reset() {
        lastAcceptedAt = 0L
        lastEventAt = 0L
        rejections = 0
    }

    private companion object {
        const val MIN_EVENT_GAP_MS = 400L
    }
}
