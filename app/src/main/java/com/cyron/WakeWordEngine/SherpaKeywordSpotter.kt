package com.cyron.WakeWordEngine

import com.cyron.CyronCore.ImportedModel
import com.cyron.CyronCore.ModelFileSet
import com.k2fsa.sherpa.onnx.FeatureConfig
import com.k2fsa.sherpa.onnx.KeywordSpotter
import com.k2fsa.sherpa.onnx.KeywordSpotterConfig
import com.k2fsa.sherpa.onnx.OnlineModelConfig
import com.k2fsa.sherpa.onnx.OnlineStream
import com.k2fsa.sherpa.onnx.OnlineTransducerModelConfig
import java.io.File

/**
 * Streaming Sherpa-ONNX keyword spotter. Audio is fed in 100 ms chunks and the
 * model reports the keyword as soon as it is recognised, without any network
 * round trip.
 */
class SherpaKeywordSpotter private constructor(
    private val spotter: KeywordSpotter,
    val description: String,
) {

    fun createStream(): OnlineStream = spotter.createStream("")

    fun accept(stream: OnlineStream, samples: FloatArray, sampleRate: Int) {
        stream.acceptWaveform(samples, sampleRate)
    }

    fun decode(stream: OnlineStream) {
        while (spotter.isReady(stream)) {
            spotter.decode(stream)
        }
    }

    fun detectedKeyword(stream: OnlineStream): String? =
        runCatching { spotter.getResult(stream).keyword.trim() }
            .getOrNull()
            ?.takeIf { it.isNotEmpty() }

    fun reset(stream: OnlineStream) {
        runCatching { spotter.reset(stream) }
    }

    fun releaseStream(stream: OnlineStream) {
        runCatching { stream.release() }
    }

    fun close() {
        runCatching { spotter.release() }
    }

    companion object {
        fun create(
            model: ImportedModel,
            keywordsFile: File,
            threshold: Float,
            threads: Int = 2,
        ): SherpaKeywordSpotter? {
            val files = ModelFileSet.scan(File(model.path))
            val encoder = files.find("encoder") ?: return null
            val decoder = files.find("decoder") ?: return null
            val joiner = files.find("joiner") ?: files.find("joiner")

            return runCatching {
                val config = KeywordSpotterConfig(
                    featConfig = FeatureConfig(sampleRate = 16_000, featureDim = 80),
                    modelConfig = OnlineModelConfig(
                        transducer = OnlineTransducerModelConfig(
                            encoder = encoder.absolutePath,
                            decoder = decoder.absolutePath,
                            joiner = joiner?.absolutePath ?: "",
                        ),
                        tokens = files.tokens?.absolutePath ?: "",
                        numThreads = threads,
                        debug = false,
                        provider = "cpu",
                        modelType = "transducer",
                    ),
                    maxActivePaths = 4,
                    keywordsFile = keywordsFile.absolutePath,
                    keywordsScore = 1.5f,
                    keywordsThreshold = threshold,
                    numTrailingBlanks = 2,
                )
                SherpaKeywordSpotter(
                    spotter = KeywordSpotter(config = config),
                    description = "Sherpa-ONNX KWS · ${model.displayName}",
                )
            }.getOrNull()
        }
    }
}
