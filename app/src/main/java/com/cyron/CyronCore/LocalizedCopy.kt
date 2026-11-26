package com.cyron.CyronCore

/** Minimal three-language copy set used across the dashboard. */
object LocalizedCopy {

    fun greeting(name: String, language: AppLanguage): String = when (language) {
        AppLanguage.ENGLISH -> "Hello, I am $name"
        AppLanguage.HINDI -> "नमस्ते, मैं $name हूँ"
        AppLanguage.HINGLISH -> "Namaste, main $name hoon"
    }

    fun listening(language: AppLanguage): String = when (language) {
        AppLanguage.ENGLISH -> "Listening on device"
        AppLanguage.HINDI -> "डिवाइस पर सुन रहा हूँ"
        AppLanguage.HINGLISH -> "Device par sun raha hoon"
    }

    fun offline(language: AppLanguage): String = when (language) {
        AppLanguage.ENGLISH -> "Offline · no cloud"
        AppLanguage.HINDI -> "ऑफ़लाइन · कोई क्लाउड नहीं"
        AppLanguage.HINGLISH -> "Offline · koi cloud nahi"
    }

    fun quickActions(language: AppLanguage): String = when (language) {
        AppLanguage.ENGLISH -> "Quick actions"
        AppLanguage.HINDI -> "त्वरित क्रियाएँ"
        AppLanguage.HINGLISH -> "Quick actions"
    }

    fun transcript(language: AppLanguage): String = when (language) {
        AppLanguage.ENGLISH -> "Live transcript"
        AppLanguage.HINDI -> "लाइव ट्रांसक्रिप्ट"
        AppLanguage.HINGLISH -> "Live transcript"
    }

    fun speakerHint(language: AppLanguage): String = when (language) {
        AppLanguage.ENGLISH -> "Tap the orb and speak"
        AppLanguage.HINDI -> "ऑर्ब दबाएँ और बोलें"
        AppLanguage.HINGLISH -> "Orb tap karein aur bolein"
    }
}
