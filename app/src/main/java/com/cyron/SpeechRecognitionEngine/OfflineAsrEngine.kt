package com.cyron.SpeechRecognitionEngine

import com.cyron.CyronCore.AppLanguage
import com.cyron.CyronCore.ImportedModel
import com.cyron.CyronCore.ModelFileSet
import com.k2fsa.sherpa.onnx.FeatureConfig
import com.k2fsa.sherpa.onnx.OfflineModelConfig
import com.k2fsa.sherpa.onnx.OfflineParaformerModelConfig
import com.k2fsa.sherpa.onnx.OfflineRecognizer
import com.k2fsa.sherpa.onnx.OfflineRecognizerConfig
import com.k2fsa.sherpa.onnx.OfflineSenseVoiceModelConfig
import com.k2fsa.sherpa.onnx.OfflineTransducerModelConfig
import com.k2fsa.sherpa.onnx.OfflineWhisperModelConfig
import java.io.File
import java.util.Locale

/**
 * Thin, ownership-safe wrapper around the Sherpa-ONNX offline recognizer.
 * Works with Zipformer transducers, SenseVoice and Whisper models, all of which
 * understand Hindi, English or Hinglish depending on the imported model.
 */
class OfflineAsrEngine private constructor(
    private val recognizer: OfflineRecognizer,
    val description: String,
) {

    fun transcribe(samples: FloatArray, sampleRate: Int): String {
        if (samples.isEmpty()) return ""
        val stream = recognizer.createStream("")
        return try {
            stream.acceptWaveform(samples, sampleRate)
            recognizer.decode(stream)
            recognizer.getResult(stream).text.trim()
        } finally {
            runCatching { stream.release() }
        }
    }

    fun close() {
        runCatching { recognizer.release() }
    }

    companion object {
        fun create(
            model: ImportedModel,
            language: AppLanguage,
            threads: Int = 2,
        ): OfflineAsrEngine? {
            val files = ModelFileSet.scan(File(model.path))
            val primary = files.primaryModel ?: return null
            val name = "${model.id} ${model.displayName}".lowercase(Locale.US)

            return runCatching {
                val modelConfig = OfflineModelConfig(
                    numThreads = threads,
                    debug = false,
                    provider = "cpu",
                    tokens = files.tokens?.absolutePath ?: "",
                    bpeVocab = files.bpeVocab?.absolutePath ?: "",
                )

                val encoder = files.find("encoder")
                val decoder = files.find("decoder")
                val joiner = files.find("joiner")

                val label: String
                when {
                    encoder != null && decoder != null && joiner != null -> {
                        modelConfig.transducer = OfflineTransducerModelConfig(
                            encoder = encoder.absolutePath,
                            decoder = decoder.absolutePath,
                            joiner = joiner.absolutePath,
                        )
                        modelConfig.modelType = "transducer"
                        label = "Zipformer transducer"
                    }

                    name.contains("whisper") && encoder != null && decoder != null -> {
                        modelConfig.whisper = OfflineWhisperModelConfig(
                            encoder = encoder.absolutePath,
                            decoder = decoder.absolutePath,
                            language = whisperLanguage(language),
                        )
                        modelConfig.modelType = "whisper"
                        label = "Whisper"
                    }

                    name.contains("sense") -> {
                        modelConfig.senseVoice = OfflineSenseVoiceModelConfig(
                            model = primary.absolutePath,
                            language = senseVoiceLanguage(language),
                        )
                        modelConfig.modelType = "sense_voice"
                        label = "SenseVoice"
                    }

                    else -> {
                        modelConfig.paraformer = OfflineParaformerModelConfig(
                            model = primary.absolutePath,
                        )
                        modelConfig.modelType = "paraformer"
                        label = "Paraformer"
                    }
                }

                val config = OfflineRecognizerConfig(
                    featConfig = FeatureConfig(sampleRate = SAMPLE_RATE, featureDim = 80),
                    modelConfig = modelConfig,
                    decodingMethod = "greedy_search",
                )
                OfflineAsrEngine(
                    recognizer = OfflineRecognizer(config = config),
                    description = "$label · ${model.displayName}",
                )
            }.getOrNull()
        }

        private fun senseVoiceLanguage(language: AppLanguage): String = when (language) {
            AppLanguage.HINDI -> "hi"
            AppLanguage.ENGLISH -> "en"
            AppLanguage.HINGLISH -> "auto"
        }

        private fun whisperLanguage(language: AppLanguage): String = when (language) {
            AppLanguage.HINDI -> "hi"
            AppLanguage.ENGLISH, AppLanguage.HINGLISH -> "en"
        }

        const val SAMPLE_RATE = 16_000
    }
}
