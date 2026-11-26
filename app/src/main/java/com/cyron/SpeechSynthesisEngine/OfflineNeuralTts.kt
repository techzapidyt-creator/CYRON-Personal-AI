package com.cyron.SpeechSynthesisEngine

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import com.cyron.CyronCore.ImportedModel
import com.cyron.CyronCore.ModelFileSet
import com.k2fsa.sherpa.onnx.GeneratedAudio
import com.k2fsa.sherpa.onnx.OfflineTts
import com.k2fsa.sherpa.onnx.OfflineTtsConfig
import com.k2fsa.sherpa.onnx.OfflineTtsModelConfig
import com.k2fsa.sherpa.onnx.OfflineTtsVitsModelConfig
import kotlinx.coroutines.delay
import java.io.File

/**
 * Offline neural voice from an owner-imported Sherpa-ONNX VITS voice
 * (Piper/Coqui style). Used when the owner assigns a neural TTS model;
 * otherwise CYRON falls back to installed Android TTS voices.
 */
class OfflineNeuralTts private constructor(
    private val tts: OfflineTts,
    val description: String,
    val sampleRate: Int,
    val speakerCount: Int,
) {

    suspend fun speak(text: String, speed: Float): Boolean {
        if (text.isBlank()) return false
        val audio = runCatching {
            tts.generate(text = text, sid = 0, speed = speed.coerceIn(0.5f, 2.0f))
        }.getOrNull() ?: return false
        if (audio.samples.isEmpty()) return false
        play(audio)
        return true
    }

    private suspend fun play(audio: GeneratedAudio) {
        val samples = audio.samples
        val track = runCatching {
            AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ASSISTANT)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build(),
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_FLOAT)
                        .setSampleRate(audio.sampleRate)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build(),
                )
                .setTransferMode(AudioTrack.MODE_STATIC)
                .setBufferSizeInBytes(samples.size * 4)
                .build()
        }.getOrNull() ?: return

        try {
            track.write(samples, 0, samples.size, AudioTrack.WRITE_BLOCKING)
            track.play()
            val durationMs = samples.size * 1_000L / audio.sampleRate
            delay(durationMs + 120)
        } finally {
            runCatching { track.stop() }
            runCatching { track.release() }
        }
    }

    fun close() {
        runCatching { tts.release() }
    }

    companion object {
        fun create(model: ImportedModel, threads: Int = 2): OfflineNeuralTts? {
            val files = ModelFileSet.scan(File(model.path))
            val primary = files.primaryModel ?: return null
            return runCatching {
                val config = OfflineTtsConfig(
                    model = OfflineTtsModelConfig(
                        vits = OfflineTtsVitsModelConfig(
                            model = primary.absolutePath,
                            lexicon = files.lexicon?.absolutePath ?: "",
                            tokens = files.tokens?.absolutePath ?: "",
                            dataDir = File(model.path).absolutePath,
                        ),
                        numThreads = threads,
                        provider = "cpu",
                    ),
                )
                val instance = OfflineTts(config = config)
                OfflineNeuralTts(
                    tts = instance,
                    description = "Neural voice · ${model.displayName}",
                    sampleRate = instance.sampleRate(),
                    speakerCount = instance.numSpeakers(),
                )
            }.getOrNull()
        }
    }
}
