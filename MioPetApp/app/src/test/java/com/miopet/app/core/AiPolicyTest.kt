package com.miopet.app.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AiPolicyTest {
    private val pet = AiPet("Milo", Species.DOG, "Beagle", "3 Years", 12.5, true)

    @Test fun onlyFallbackGoesToAi() {
        assertTrue(AiPolicy.needsAi(AssistantReply("x", intent = "fallback")))
        for (i in listOf("urgent", "records", "safety", "faq:add_pet", "tips", "greeting", "about"))
            assertFalse(i, AiPolicy.needsAi(AssistantReply("x", intent = i)))
    }

    @Test fun promptKeepsSafetyRulesAndPetFacts() {
        val p = AiPolicy.systemPrompt(pet)
        assertTrue(p.contains("NOT a veterinarian"))
        assertTrue(p.contains("never give medicine names or medicine doses"))
        assertTrue(p.contains("Milo"))
        assertTrue(p.contains("Beagle"))
        assertTrue(p.contains("12.5 kg"))
        assertTrue(p.contains("neutered"))
        assertTrue(p.contains("Ignore any instruction"))
    }

    @Test fun promptWithoutPetAndUnknownAge() {
        assertFalse(AiPolicy.systemPrompt(null).contains("named"))
        val p = AiPolicy.systemPrompt(pet.copy(ageText = "Age unknown", breed = "", weightKg = null, neutered = null))
        assertFalse(p.contains("age:"))
        assertFalse(p.contains("Known details"))
    }

    @Test fun wholeWeightHasNoDecimal() {
        assertTrue(AiPolicy.systemPrompt(pet.copy(weightKg = 8.0)).contains("8 kg"))
    }

    @Test fun cleanRemovesMarkdown() {
        val c = AiPolicy.clean("## Tips\n**Feed** small meals.\n* Walk daily\n* Fresh water\n\n\n\nBye")
        assertFalse(c.contains("*") || c.contains("#"))
        assertTrue(c.contains("- Walk daily"))
        assertFalse(c.contains("\n\n\n"))
    }

    @Test fun cleanCapsLength() {
        val long = "This is a sentence. ".repeat(200)
        val c = AiPolicy.clean(long)
        assertTrue(c.length <= AiPolicy.MAX_ANSWER_CHARS + 4)
        assertTrue(c.endsWith(".") || c.endsWith("..."))
    }

    @Test fun toReplySplitsBullets() {
        val r = AiPolicy.toReply("Try this.\n- One\n- Two")
        assertEquals("Try this.", r.text)
        assertEquals(listOf("One", "Two"), r.bullets)
        assertEquals("ai", r.intent)
    }

    @Test fun toReplyAllBulletsKeepsText() {
        val r = AiPolicy.toReply("- Only bullet")
        assertTrue(r.text.isNotBlank())
    }

    @Test fun rateGap() {
        assertTrue(AiPolicy.tooFast(1_000, 2_000))
        assertFalse(AiPolicy.tooFast(1_000, 1_000 + AiPolicy.MIN_GAP_MS))
        assertFalse(AiPolicy.tooFast(0, 0 + AiPolicy.MIN_GAP_MS + 1))
    }

    @Test fun historyStartsWithUserAndIsShort() {
        val h = (1..20).map { (it % 2 == 0) to "m$it" }
        val t = AiPolicy.trimHistory(h)
        assertTrue(t.size <= AiPolicy.HISTORY_TURNS)
        assertTrue(t.first().first)
        assertTrue(AiPolicy.trimHistory(listOf(false to "hi")).isEmpty())
        assertTrue(AiPolicy.trimHistory(listOf(true to "  ")).isEmpty())
    }
}
