package com.myapk.assistant.speech

enum class SpeechLanguage(val whisperCode: String, val label: String) {
    AUTO("auto", "Auto detect"),
    HINDI("hi", "हिन्दी"),
    ENGLISH("en", "English");

    companion object {
        fun fromAppLocale(tag: String): SpeechLanguage = when {
            tag.startsWith("hi", true) -> HINDI
            tag.startsWith("en", true) -> ENGLISH
            else -> AUTO
        }
    }
}
