package com.cyron.WakeWordEngine

import com.cyron.CyronCore.ImportedModel
import java.io.File
import java.util.Locale

/**
 * Matching helpers for the owner's custom wake word. Works both for the
 * Sherpa-ONNX keyword spotter (which needs a keywords file) and for the
 * speech-based fallback (which needs fuzzy text matching).
 */
object WakeWordMatcher {

    fun normalize(text: String): String =
        text.lowercase(Locale.US)
            .replace(Regex("[^\\p{L}\\p{N}\\s]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()

    /**
     * True when the transcript contains the wake word (allowing a one-character
     * slip for longer words), so accented or clipped recognition still triggers.
     */
    fun matches(transcript: String, wakeWord: String): Boolean {
        val cleanWake = normalize(wakeWord)
        if (cleanWake.isEmpty()) return false
        val cleanTranscript = normalize(transcript)
        if (cleanTranscript.isEmpty()) return false
        if (cleanTranscript.contains(cleanWake)) return true

        val wakeTokens = cleanWake.split(' ')
        val heardTokens = cleanTranscript.split(' ')
        if (heardTokens.size < wakeTokens.size) {
            // A single long word may be recognised slightly differently.
            return heardTokens.any { token ->
                val tolerance = if (cleanWake.length >= 5) 1 else 0
                token.length >= 3 && levenshtein(token, cleanWake) <= tolerance
            }
        }
        return heardTokens.windowed(wakeTokens.size).any { window ->
            window.indices.all { index ->
                val target = wakeTokens[index]
                val tolerance = if (target.length >= 5) 1 else 0
                levenshtein(window[index], target) <= tolerance
            }
        }
    }

    /** Confidence of a fuzzy match, in 0..1, used by the false-activation filter. */
    fun confidence(transcript: String, wakeWord: String): Float {
        if (!matches(transcript, wakeWord)) return 0f
        val cleanWake = normalize(wakeWord)
        val cleanTranscript = normalize(transcript)
        if (cleanTranscript == cleanWake) return 1f
        val distance = levenshtein(cleanTranscript, cleanWake)
        val ratio = 1f - distance.toFloat() / maxOf(cleanTranscript.length, cleanWake.length, 1)
        return ratio.coerceIn(0.5f, 1f)
    }

    /**
     * Returns the keywords file to use for the keyword spotter: the model's own
     * `keywords.txt` when the owner supplied one, otherwise a file generated
     * from the model vocabulary for the owner's custom wake word.
     *
     * Sherpa KWS needs tokens that exist in the model vocabulary, so a wake word
     * whose characters are not in `tokens.txt` returns null and the engine falls
     * back to speech matching rather than producing false triggers.
     */
    fun ensureKeywordsFile(cacheDir: File, model: ImportedModel, wakeWord: String): File? {
        val modelDir = File(model.path)
        val supplied = File(modelDir, "keywords.txt")
        if (supplied.exists() && supplied.length() > 0) return supplied

        val tokensFile = File(modelDir, "tokens.txt")
        if (!tokensFile.exists()) return null

        val vocabulary = runCatching {
            tokensFile.readLines()
                .mapNotNull { line ->
                    val token = line.substringBefore(' ').trim()
                    token.takeIf { it.isNotEmpty() }?.lowercase(Locale.US)
                }
                .toSet()
        }.getOrDefault(emptySet())
        if (vocabulary.isEmpty()) return null

        val cleaned = wakeWord.trim().lowercase(Locale.US)
        val characters = cleaned.filter { !it.isWhitespace() }.map { it.toString() }
        if (characters.isEmpty()) return null
        if (!characters.all { vocabulary.contains(it) }) return null

        val safeName = cleaned.replace(Regex("[^a-z0-9]+"), "_").ifBlank { "wake" }
        val output = File(cacheDir, "cyron_keywords_$safeName.txt")
        val line = characters.joinToString(" ") + " :2.5 #0.30 @" + wakeWord.trim()
        return runCatching {
            output.writeText(line + "\n")
            output
        }.getOrNull()
    }

    fun levenshtein(a: String, b: String): Int {
        if (a == b) return 0
        if (a.isEmpty()) return b.length
        if (b.isEmpty()) return a.length
        var previous = IntArray(b.length + 1) { it }
        var current = IntArray(b.length + 1)
        for (i in 1..a.length) {
            current[0] = i
            for (j in 1..b.length) {
                val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                current[j] = minOf(
                    current[j - 1] + 1,
                    previous[j] + 1,
                    previous[j - 1] + cost,
                )
            }
            val swap = previous
            previous = current
            current = swap
        }
        return previous[b.length]
    }
}
