package com.cyron.MemoryEngine

import java.util.Locale

/**
 * Fully offline Hindi ⇄ English dictionary. It is deliberately honest: when a
 * word is not in the bundled glossary the original word is preserved and the
 * result is flagged as partial, instead of inventing a translation.
 */
class OfflineTranslator {

    enum class Direction(val sourceLang: String, val targetLang: String) {
        EN_TO_HI("en", "hi"),
        HI_TO_EN("hi", "en"),
    }

    data class Result(
        val input: String,
        val output: String,
        val direction: Direction,
        val coverage: Float,
        val note: String? = null,
    )

    fun translate(text: String, direction: Direction): Result {
        val input = text.trim()
        if (input.isEmpty()) {
            return Result(input, "", direction, 0f, "Enter text to translate")
        }

        val phrases = if (direction == Direction.EN_TO_HI) EN_PHRASES else HI_PHRASES
        val lower = input.lowercase(Locale.US)
        phrases[lower]?.let { exact ->
            return Result(input, exact, direction, 1f)
        }

        val dictionary = if (direction == Direction.EN_TO_HI) EN_WORDS else HI_WORDS
        val tokens = Regex("([\\p{L}\\p{M}]+)([^\\p{L}\\p{M}]*)").findAll(input).toList()
        if (tokens.isEmpty()) {
            return Result(input, input, direction, 0f, "Nothing translatable")
        }

        var translated = 0
        val builder = StringBuilder()
        var cursor = 0
        tokens.forEach { match ->
            val prefix = input.substring(cursor, match.range.first)
            builder.append(prefix)
            val word = match.groupValues[1]
            val suffix = match.groupValues[2]
            val mapped = dictionary[word.lowercase(Locale.US)]
            if (mapped != null) {
                translated++
                builder.append(mapped)
            } else {
                builder.append(word)
            }
            builder.append(suffix)
            cursor = match.range.last + 1
        }
        builder.append(input.substring(cursor))

        val coverage = translated.toFloat() / tokens.size
        val note = when {
            coverage >= 1f -> "Fully offline dictionary match"
            coverage > 0f -> "Partial match: ${tokens.size - translated} word(s) kept as-is"
            else -> "No dictionary entry yet — the original text is unchanged"
        }
        return Result(input, builder.toString(), direction, coverage, note)
    }

    private val EN_PHRASES = mapOf(
        "good morning" to "सुप्रभात",
        "good night" to "शुभ रात्रि",
        "thank you" to "धन्यवाद",
        "how are you" to "आप कैसे हैं",
        "i am fine" to "मैं ठीक हूँ",
        "see you later" to "फिर मिलेंगे",
        "what is your name" to "आपका नाम क्या है",
        "where are you" to "आप कहाँ हैं",
        "call me" to "मुझे कॉल करें",
        "send message" to "संदेश भेजें",
        "open settings" to "सेटिंग्स खोलें",
        "turn on flashlight" to "टॉर्च चालू करें",
        "turn off flashlight" to "टॉर्च बंद करें",
        "good evening" to "शुभ संध्या",
        "excuse me" to "क्षमा करें",
        "no problem" to "कोई बात नहीं",
        "how much" to "कितना",
        "what time is it" to "कितने बजे हैं",
    )

    private val HI_PHRASES = EN_PHRASES.entries.associate { (english, hindi) -> hindi to english }

    private val EN_WORDS = mapOf(
        "hello" to "नमस्ते",
        "hi" to "नमस्ते",
        "yes" to "हाँ",
        "no" to "नहीं",
        "please" to "कृपया",
        "sorry" to "क्षमा करें",
        "thanks" to "धन्यवाद",
        "water" to "पानी",
        "food" to "खाना",
        "home" to "घर",
        "time" to "समय",
        "today" to "आज",
        "tomorrow" to "कल",
        "yesterday" to "कल",
        "morning" to "सुबह",
        "night" to "रात",
        "name" to "नाम",
        "friend" to "दोस्त",
        "mother" to "माँ",
        "father" to "पिता",
        "family" to "परिवार",
        "book" to "किताब",
        "phone" to "फ़ोन",
        "money" to "पैसा",
        "work" to "काम",
        "office" to "दफ़्तर",
        "school" to "स्कूल",
        "doctor" to "डॉक्टर",
        "hospital" to "अस्पताल",
        "car" to "कार",
        "bus" to "बस",
        "train" to "ट्रेन",
        "open" to "खोलें",
        "close" to "बंद करें",
        "stop" to "रोकें",
        "start" to "शुरू करें",
        "call" to "कॉल",
        "message" to "संदेश",
        "battery" to "बैटरी",
        "weather" to "मौसम",
        "good" to "अच्छा",
        "bad" to "बुरा",
        "big" to "बड़ा",
        "small" to "छोटा",
        "hot" to "गरम",
        "cold" to "ठंडा",
        "love" to "प्यार",
        "help" to "मदद",
        "one" to "एक",
        "two" to "दो",
        "three" to "तीन",
        "four" to "चार",
        "five" to "पाँच",
        "six" to "छह",
        "seven" to "सात",
        "eight" to "आठ",
        "nine" to "नौ",
        "ten" to "दस",
        "please call" to "कृपया कॉल करें",
    )

    private val HI_WORDS = EN_WORDS.entries.associate { (english, hindi) -> hindi to english }
}
