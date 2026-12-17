package com.myapk.assistant.speech

import org.junit.Assert.assertEquals
import org.junit.Test

class SpeechLanguageTest {
    @Test fun routesHindiAndEnglishWithoutSystemSpeechServices() {
        assertEquals(SpeechLanguage.HINDI, SpeechLanguage.fromAppLocale("hi-IN"))
        assertEquals(SpeechLanguage.ENGLISH, SpeechLanguage.fromAppLocale("en-IN"))
        assertEquals(SpeechLanguage.AUTO, SpeechLanguage.fromAppLocale("und"))
    }
}
