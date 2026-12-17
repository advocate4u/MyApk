package com.myapk.assistant

import org.junit.Assert.assertEquals
import org.junit.Test

class SecretaryInstructionParserTest {
    @Test fun extractsEnglishReminderTitleAndTomorrowTime() {
        val parsed = SecretaryInstructionParser.parse("remind me to call Dad tomorrow at 9:30 PM")
        assertEquals("call Dad", parsed.title)
        assertEquals(1, parsed.dayOffset)
        assertEquals(21, parsed.hourOfDay)
        assertEquals(30, parsed.minute)
    }

    @Test fun extractsMeetingTitleAnd24HourTime() {
        val parsed = SecretaryInstructionParser.parse("schedule meeting with Rahul today at 14:15")
        assertEquals("Rahul", parsed.title)
        assertEquals(0, parsed.dayOffset)
        assertEquals(14, parsed.hourOfDay)
        assertEquals(15, parsed.minute)
    }

    @Test fun extractsHindiReminderTime() {
        val parsed = SecretaryInstructionParser.parse("मुझे याद दिलाओ कल सुबह 9 बजे पापा को फोन करना")
        assertEquals("पापा को फोन करना", parsed.title)
        assertEquals(1, parsed.dayOffset)
        assertEquals(9, parsed.hourOfDay)
        assertEquals(0, parsed.minute)
    }

    @Test fun keepsTitleWhenNoDateOrTimeWasSpoken() {
        val parsed = SecretaryInstructionParser.parse("remind me to drink water")
        assertEquals("drink water", parsed.title)
        assertEquals(null, parsed.dayOffset)
        assertEquals(null, parsed.hourOfDay)
        assertEquals(null, parsed.minute)
    }

    @Test fun rejectsInvalidClockWithoutInventingATime() {
        val parsed = SecretaryInstructionParser.parse("remind me to call Dad at 27:90")
        assertEquals("call Dad", parsed.title)
        assertEquals(null, parsed.hourOfDay)
        assertEquals(null, parsed.minute)
    }
}
