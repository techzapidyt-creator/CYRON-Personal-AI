package com.cyron.VoiceIdentityEngine

import com.cyron.CyronCore.AudioSignal
import kotlin.math.abs

data class LivenessResult(
    val passed: Boolean,
    val score: Float,
    val notes: List<String>,
)

/**
 * Basic replay / liveness screening that runs before speaker verification.
 *
 * A live human utterance has dynamic frame energy, a plausible zero-crossing
 * rate and near-silence gaps. A loudspeaker replay tends to be flat, clipped or
 * dominated by silence. This is deliberately conservative: it only blocks the
 * obviously synthetic cases and never claims to be a full anti-spoofing model.
 */
object LivenessDetector {

    fun inspect(samples: FloatArray, sampleRate: Int): LivenessResult {
        val notes = mutableListOf<String>()
        if (samples.isEmpty()) {
            return LivenessResult(false, 0f, listOf("No audio captured"))
        }

        val durationSeconds = samples.size.toFloat() / sampleRate
        val level = AudioSignal.rms(samples)
        val peak = AudioSignal.peak(samples)
        val zcr = AudioSignal.zeroCrossingRate(samples)
        val variance = AudioSignal.energyVariance(samples)
        val silence = AudioSignal.silenceRatio(samples)

        var score = 0f

        if (durationSeconds >= MIN_SECONDS) score += 0.30f else notes += "Sample too short (${"%.2f".format(durationSeconds)}s)"
        if (level >= MIN_LEVEL) score += 0.25f else notes += "Microphone level too low"
        if (variance >= MIN_ENERGY_VARIANCE) score += 0.25f else notes += "Energy is suspiciously flat"
        if (silence <= MAX_SILENCE_RATIO) score += 0.10f else notes += "Mostly silence"
        if (zcr in MIN_ZCR..MAX_ZCR) score += 0.10f else notes += "Unusual spectral profile"
        if (peak < 0.99f) score += 0.05f else notes += "Signal is clipping"

        val passed = durationSeconds >= MIN_SECONDS &&
            level >= MIN_LEVEL &&
            variance >= MIN_ENERGY_VARIANCE &&
            silence <= MAX_SILENCE_RATIO &&
            peak < 0.99f

        if (abs(level) < 1e-6f) notes += "Silent microphone input"
        return LivenessResult(passed, score.coerceIn(0f, 1f), notes.ifEmpty { listOf("Live voice detected") })
    }

    private const val MIN_SECONDS = 1.0f
    private const val MIN_LEVEL = 0.008f
    private const val MIN_ENERGY_VARIANCE = 0.000_001f
    private const val MAX_SILENCE_RATIO = 0.90f
    private const val MIN_ZCR = 0.002f
    private const val MAX_ZCR = 0.45f
}
