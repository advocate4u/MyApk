package com.myapk.assistant.speech

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class VoiceActivityTrimmerTest {
    @Test fun emptyAudioRemainsEmpty() {
        assertEquals(0, VoiceActivityTrimmer.trim(shortArrayOf()).size)
    }

    @Test fun silenceOnlyAudioIsNotDestroyed() {
        val silence = ShortArray(3200)
        assertTrue(VoiceActivityTrimmer.trim(silence).contentEquals(silence))
    }

    @Test fun trimsQuietEdgesAroundSpeech() {
        val input = ShortArray(320 * 30)
        for (i in 320 * 12 until 320 * 15) input[i] = 1200
        val output = VoiceActivityTrimmer.trim(input)
        assertTrue(output.size < input.size)
        assertTrue(output.isNotEmpty())
    }
}
