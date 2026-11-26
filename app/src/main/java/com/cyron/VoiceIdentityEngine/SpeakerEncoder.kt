package com.cyron.VoiceIdentityEngine

import com.cyron.CyronCore.ImportedModel
import com.cyron.CyronCore.ModelFileSet
import com.k2fsa.sherpa.onnx.SpeakerEmbeddingExtractor
import com.k2fsa.sherpa.onnx.SpeakerEmbeddingExtractorConfig
import java.io.File
import kotlin.math.sqrt

/**
 * Extracts a speaker embedding (a fixed-length voice fingerprint) with
 * Sherpa-ONNX. Embeddings never leave the device and are encrypted with an
 * Android Keystore key before being persisted.
 */
class SpeakerEncoder private constructor(
    private val extractor: SpeakerEmbeddingExtractor,
    val dimension: Int,
) {

    fun embed(samples: FloatArray, sampleRate: Int): FloatArray? {
        if (samples.isEmpty()) return null
        val stream = extractor.createStream()
        return try {
            stream.acceptWaveform(samples, sampleRate)
            stream.inputFinished()
            if (!extractor.isReady(stream)) return null
            val embedding = extractor.compute(stream)
            if (embedding.isEmpty()) null else embedding
        } catch (error: Throwable) {
            null
        } finally {
            runCatching { stream.release() }
        }
    }

    fun close() {
        runCatching { extractor.release() }
    }

    companion object {
        fun create(model: ImportedModel, threads: Int = 1): SpeakerEncoder? {
            val files = ModelFileSet.scan(File(model.path))
            val primary = files.primaryModel ?: return null
            return runCatching {
                val extractor = SpeakerEmbeddingExtractor(
                    config = SpeakerEmbeddingExtractorConfig(
                        model = primary.absolutePath,
                        numThreads = threads,
                    ),
                )
                SpeakerEncoder(extractor, extractor.dim())
            }.getOrNull()
        }

        /** Cosine similarity in [-1, 1]; 1 means identical voice prints. */
        fun cosine(a: FloatArray, b: FloatArray): Float {
            if (a.isEmpty() || a.size != b.size) return 0f
            var dot = 0f
            var normA = 0f
            var normB = 0f
            for (i in a.indices) {
                dot += a[i] * b[i]
                normA += a[i] * a[i]
                normB += b[i] * b[i]
            }
            val denominator = sqrt(normA) * sqrt(normB)
            return if (denominator <= 0f) 0f else dot / denominator
        }
    }
}
