package com.miopet.app.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DictationVoiceTest {
    @Test fun appendIntoEmptyCapitalises() = assertEquals("Milo ate well", Dictation.append("", "milo ate well"))
    @Test fun appendKeepsExisting() = assertEquals("Hello there", Dictation.append("Hello ", " there "))
    @Test fun appendNothing() = assertEquals("Hi", Dictation.append("Hi", "   "))

    @Test fun nameRoundTrip() {
        val n = VoiceNoteName.make(1731585000000L, 7400L)
        assertEquals("1731585000000_7400.m4a", n)
        assertEquals(1731585000000L to 7400L, VoiceNoteName.parse(n))
    }

    @Test fun parseRejectsOtherFiles() {
        assertNull(VoiceNoteName.parse("recording.tmp"))
        assertNull(VoiceNoteName.parse("a_b.m4a"))
        assertNull(VoiceNoteName.parse("1_2_3.m4a"))
        assertNull(VoiceNoteName.parse("12.m4a"))
    }

    @Test fun durationText() {
        assertEquals("0:07", VoiceNoteName.duration(7_000))
        assertEquals("1:05", VoiceNoteName.duration(65_000))
        assertEquals("5:00", VoiceNoteName.duration(VoiceNoteName.MAX_MS))
        assertEquals("0:00", VoiceNoteName.duration(-5))
    }

    @Test fun safeIdStripsPathChars() {
        assertEquals("a_b__c", VoiceNoteName.safeId("a/b..c"))
        assertEquals("pet", VoiceNoteName.safeId(""))
    }
}
