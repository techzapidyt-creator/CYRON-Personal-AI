package com.cyron.CyronCore

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import kotlin.math.abs
import kotlin.math.sqrt

/**
 * Raw 16 kHz mono float PCM capture shared by the wake-word, speaker-identity
 * and speech-recognition engines. Everything stays in memory; no audio is ever
 * written to disk or sent anywhere.
 */
class PcmRecorder(val sampleRate: Int = 16_000) {

    private var record: AudioRecord? = null

    val isRecording: Boolean
        get() = record?.recordingState == AudioRecord.RECORDSTATE_RECORDING

    @SuppressLint("MissingPermission")
    fun start(): Boolean {
        if (isRecording) return true
        val minBuffer = AudioRecord.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_FLOAT,
        )
        if (minBuffer <= 0) return false

        val bufferSize = maxOf(minBuffer, sampleRate / 5 * 4)
        val recorder = AudioRecord(
            MediaRecorder.AudioSource.VOICE_RECOGNITION,
            sampleRate,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_FLOAT,
            bufferSize,
        )
        if (recorder.state != AudioRecord.STATE_INITIALIZED) {
            recorder.release()
            return false
        }
        val started = runCatching { recorder.startRecording() }.isSuccess
        if (!started || recorder.recordingState != AudioRecord.RECORDSTATE_RECORDING) {
            recorder.release()
            return false
        }
        record = recorder
        return true
    }

    fun read(buffer: FloatArray, offset: Int = 0, size: Int = buffer.size): Int =
        record?.read(buffer, offset, size, AudioRecord.READ_BLOCKING) ?: -1

    fun stop() {
        record?.let { recorder ->
            runCatching { recorder.stop() }
            runCatching { recorder.release() }
        }
        record = null
    }
}

/** Lightweight signal statistics used for VAD, liveness and wake-word gating. */
object AudioSignal {

    fun rms(samples: FloatArray, from: Int = 0, until: Int = samples.size): Float {
        if (until <= from) return 0f
        var sum = 0.0
        for (i in from until until) {
            val value = samples[i].toDouble()
            sum += value * value
        }
        return sqrt(sum / (until - from)).toFloat()
    }

    fun peak(samples: FloatArray): Float {
        var peak = 0f
        for (sample in samples) {
            val value = abs(sample)
            if (value > peak) peak = value
        }
        return peak
    }

    fun zeroCrossingRate(samples: FloatArray): Float {
        if (samples.size < 2) return 0f
        var crossings = 0
        for (i in 1 until samples.size) {
            if ((samples[i - 1] >= 0f) != (samples[i] >= 0f)) crossings++
        }
        return crossings.toFloat() / samples.size
    }

    /** Variance of frame energies: live speech is dynamic, a replayed clip is flat. */
    fun energyVariance(samples: FloatArray, frameSize: Int = 320): Float {
        if (samples.size < frameSize) return 0f
        val energies = ArrayList<Float>(samples.size / frameSize + 1)
        var index = 0
        while (index + frameSize <= samples.size) {
            energies += rms(samples, index, index + frameSize)
            index += frameSize
        }
        if (energies.size < 2) return 0f
        val mean = energies.average().toFloat()
        var variance = 0f
        energies.forEach { energy ->
            val delta = energy - mean
            variance += delta * delta
        }
        return variance / energies.size
    }

    fun silenceRatio(samples: FloatArray, threshold: Float = 0.01f): Float {
        if (samples.isEmpty()) return 1f
        var silent = 0
        for (sample in samples) {
            if (abs(sample) < threshold) silent++
        }
        return silent.toFloat() / samples.size
    }
}
