package com.cyron.CyronCore

import java.io.File
import java.util.Locale

/**
 * Every offline voice model family CYRON understands. Model binaries are never
 * shipped inside the APK: the owner imports them into
 * `/Download/CYRON_Models/` (or via the SAF folder picker) and CYRON copies them
 * into private app storage.
 */
enum class ModelKind(val label: String, val folderName: String, val requirements: String) {
    ASR(
        label = "Speech recognition",
        folderName = "asr",
        requirements = "An ONNX acoustic model plus tokens.txt (or encoder/decoder/joiner).",
    ),
    KEYWORD_SPOTTER(
        label = "Wake word spotter",
        folderName = "kws",
        requirements = "A streaming keyword-spotting model plus tokens.txt (keywords.txt optional).",
    ),
    SPEAKER(
        label = "Speaker identity",
        folderName = "speaker",
        requirements = "A speaker-embedding model such as 3D-Speaker ERes2Net.",
    ),
    TTS(
        label = "Neural voice",
        folderName = "tts",
        requirements = "A VITS/Matcha/Kokoro voice model plus tokens.txt or lexicon.txt.",
    ),
    VAD(
        label = "Voice activity",
        folderName = "vad",
        requirements = "A Silero or TEN VAD ONNX model.",
    ),
    LLM(
        label = "Local AI model",
        folderName = "llm",
        requirements = "A quantized .gguf file (Q4_K_M recommended for 8 GB phones).",
    );

    companion object {
        /** Infers the model family from a folder name, with sensible keyword hints. */
        fun infer(folderName: String): ModelKind? {
            val name = folderName.lowercase(Locale.US)
            return when {
                name.contains("gguf") || name.contains("llm") ||
                    name.contains("qwen") || name.contains("gemma") ||
                    name.contains("smollm") || name.contains("tinyllama") ||
                    name.contains("mistral") || name.contains("phi-") ||
                    name.contains("deepseek") -> LLM

                name.contains("kws") || name.contains("keyword") ||
                    name.contains("wake") || name.contains("hotword") -> KEYWORD_SPOTTER

                name.contains("speaker") || name.contains("embedding") ||
                    name.contains("eres2net") || name.contains("campplus") ||
                    name.contains("3dspeaker") -> SPEAKER

                name.contains("vad") || name.contains("silero") -> VAD

                name.contains("tts") || name.contains("vits") ||
                    name.contains("piper") || name.contains("kokoro") ||
                    name.contains("matcha") || name.contains("voice") -> TTS

                name.contains("asr") || name.contains("paraformer") ||
                    name.contains("sense") || name.contains("whisper") ||
                    name.contains("zipformer") || name.contains("transducer") ||
                    name.contains("wav2vec") || name.contains("dolphin") -> ASR

                else -> null
            }
        }

        fun fromFolder(folder: String): ModelKind? =
            entries.firstOrNull { it.folderName == folder }
    }
}

/** Model files discovered inside one imported model directory. */
data class ModelFileSet(
    val directory: File,
    val onnxFiles: List<File>,
    val tokens: File?,
    val lexicon: File?,
    val keywords: File?,
    val bpeVocab: File?,
) {
    /** The main acoustic model, preferring int8 builds for on-device speed. */
    val primaryModel: File?
        get() = onnxFiles.firstOrNull { it.name.contains("int8") }
            ?: onnxFiles.firstOrNull()

    fun find(nameFragment: String): File? =
        onnxFiles.firstOrNull { it.name.contains(nameFragment, ignoreCase = true) }

    companion object {
        fun scan(directory: File): ModelFileSet {
            val files = directory.walkTopDown()
                .filter { it.isFile }
                .toList()
            fun pick(vararg names: String): File? =
                names.firstNotNullOfOrNull { needle ->
                    files.firstOrNull { it.name.equals(needle, ignoreCase = true) }
                }
            return ModelFileSet(
                directory = directory,
                onnxFiles = files.filter { it.extension.equals("onnx", ignoreCase = true) },
                tokens = pick("tokens.txt"),
                lexicon = pick("lexicon.txt", "lexicon.txt"),
                keywords = pick("keywords.txt"),
                bpeVocab = pick("bpe.vocab"),
            )
        }
    }
}

/** An imported, on-device model ready to be assigned to an engine. */
data class ImportedModel(
    val id: String,
    val kind: ModelKind,
    val displayName: String,
    val path: String,
    val sizeBytes: Long,
    val fileCount: Int,
    val importedAt: Long,
    val hasTokens: Boolean,
    val hasLexicon: Boolean,
    val hasKeywords: Boolean,
    val hasOnnx: Boolean,
    val hasGguf: Boolean = false,
) {
    val isUsable: Boolean
        get() = when (kind) {
            ModelKind.ASR -> hasOnnx
            ModelKind.KEYWORD_SPOTTER -> hasOnnx && hasTokens
            ModelKind.SPEAKER -> hasOnnx
            ModelKind.TTS -> hasOnnx && (hasTokens || hasLexicon)
            ModelKind.VAD -> hasOnnx
            ModelKind.LLM -> hasGguf
        }

    val sizeLabel: String
        get() {
            val mb = sizeBytes / (1024f * 1024f)
            return if (mb >= 1f) String.format(Locale.US, "%.1f MB", mb)
            else "${sizeBytes / 1024} KB"
        }

    val missingHint: String?
        get() = when {
            kind == ModelKind.LLM && !hasGguf -> "No .gguf model file found"
            kind != ModelKind.LLM && !hasOnnx -> "No .onnx model file found"
            kind == ModelKind.KEYWORD_SPOTTER && !hasTokens -> "tokens.txt is required"
            kind == ModelKind.TTS && !hasTokens && !hasLexicon -> "tokens.txt or lexicon.txt is required"
            else -> null
        }
}

/** Result of one import pass, surfaced in the Model Manager UI. */
data class ModelImportResult(
    val imported: List<String> = emptyList(),
    val rejected: List<String> = emptyList(),
    val message: String = "",
)
