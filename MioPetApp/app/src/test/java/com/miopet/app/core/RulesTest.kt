package com.miopet.app.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

class RulesTest {
    private val zone = ZoneId.of("Asia/Kuala_Lumpur")
    private val now = LocalDateTime.of(2026, 11, 14, 14, 0).atZone(zone).toInstant().toEpochMilli()
    private val today = LocalDate.of(2026, 11, 14)

    private fun series(vararg v: Double, endOffset: Int = 0): List<DayValue> =
        v.mapIndexed { i, x -> DayValue(today.minusDays((v.size - 1 - i + endOffset).toLong()), x) }

    // ---------- baseline ----------

    @Test fun medianWorks() {
        assertEquals(3.0, median(listOf(5.0, 1.0, 3.0)), 0.0001)
        assertEquals(2.5, median(listOf(1.0, 2.0, 3.0, 4.0)), 0.0001)
    }

    @Test fun baselineAlertWhenDropIs30PercentOrMoreOnTwoOfThreeDays() {
        val r = Engine.evaluateBaseline(series(40.0, 42.0, 38.0, 41.0, 39.0, 43.0, 40.0, 12.0, 10.0, 14.0), Metric.ACTIVITY_MIN, today)
        assertEquals(BaselineStatus.ALERT, r.status)
        assertEquals(40.0, r.baseline!!, 0.0001)
        assertEquals(12.0, r.recent!!, 0.0001)
        assertEquals(-70.0, r.deviationPct!!, 0.0001)
        assertEquals(3, r.sameDirectionDays)
        assertEquals(Confidence.MEDIUM, r.confidence)
    }

    @Test fun baselineNormalWhenChangeBelow30Percent() {
        val r = Engine.evaluateBaseline(series(40.0, 42.0, 38.0, 41.0, 39.0, 43.0, 40.0, 35.0, 36.0, 34.0), Metric.ACTIVITY_MIN, today)
        assertEquals(BaselineStatus.NORMAL, r.status)
    }

    @Test fun baselineNeedsTwoOfThreeSameDirection() {
        // median of recent is 12 (-70%), but only one day is below the baseline... build: 12, 41, 41 -> median 41, no alert
        val r = Engine.evaluateBaseline(series(40.0, 42.0, 38.0, 41.0, 39.0, 43.0, 40.0, 12.0, 41.0, 41.0), Metric.ACTIVITY_MIN, today)
        assertEquals(BaselineStatus.NORMAL, r.status)
    }

    @Test fun baselineInsufficientWithFewValues() {
        val r = Engine.evaluateBaseline(series(40.0, 42.0, 12.0, 10.0), Metric.ACTIVITY_MIN, today)
        assertEquals(BaselineStatus.INSUFFICIENT, r.status)
    }

    @Test fun baselineInsufficientWhenNoRecentLogs() {
        val r = Engine.evaluateBaseline(series(40.0, 42.0, 38.0, 41.0, 39.0, 43.0, 40.0, 12.0, 10.0, 14.0, endOffset = 5), Metric.ACTIVITY_MIN, today)
        assertEquals(BaselineStatus.INSUFFICIENT, r.status)
    }

    @Test fun baselineNeedsSevenDaySpan() {
        // 5 baseline values packed into 5 days then 3 recent: span 5 < 7
        val r = Engine.evaluateBaseline(series(40.0, 40.0, 40.0, 40.0, 40.0, 10.0, 10.0, 10.0), Metric.ACTIVITY_MIN, today)
        assertEquals(BaselineStatus.INSUFFICIENT, r.status)
    }

    @Test fun confidenceBands() {
        assertNull(Engine.confidenceFor(4))
        assertEquals(Confidence.LOW, Engine.confidenceFor(5))
        assertEquals(Confidence.LOW, Engine.confidenceFor(9))
        assertEquals(Confidence.MEDIUM, Engine.confidenceFor(10))
        assertEquals(Confidence.MEDIUM, Engine.confidenceFor(19))
        assertEquals(Confidence.HIGH, Engine.confidenceFor(20))
    }

    // ---------- duplicate care ----------

    private fun feed(minutesAgo: Long, by: String = "Sam", uid: String = "u2") =
        Entry(id = "f$minutesAgo", type = EntryType.FEEDING, timestamp = now - minutesAgo * 60_000L, loggedBy = uid, loggedByName = by,
            fields = mapOf(F.GRAMS to 100.0))

    @Test fun duplicateFeedingWithinTwoHours() {
        val d = Engine.findDuplicate(listOf(feed(40)), EntryType.FEEDING, null, now, null)
        assertNotNull(d)
        assertEquals("Sam already fed Milo 40 minutes ago. Log anyway?", Engine.duplicateMessage(d!!, now, "Milo", "me"))
    }

    @Test fun noDuplicateOutsideWindow() {
        assertNull(Engine.findDuplicate(listOf(feed(130)), EntryType.FEEDING, null, now, null))
    }

    @Test fun duplicateMedicationUsesDoseIntervalAndName() {
        val med = Entry(id = "m1", type = EntryType.MEDICATION, timestamp = now - 3 * HOUR_MS, loggedBy = "u2", loggedByName = "Sam",
            fields = mapOf(F.MED_NAME to "Vitamin", F.TAKEN to true))
        assertNotNull(Engine.findDuplicate(listOf(med), EntryType.MEDICATION, "vitamin", now, 8))
        assertNull(Engine.findDuplicate(listOf(med), EntryType.MEDICATION, "Other", now, 8))
        assertNull(Engine.findDuplicate(listOf(med), EntryType.MEDICATION, "Vitamin", now, 2))
    }

    @Test fun duplicateIgnoresEditedEntry() {
        assertNull(Engine.findDuplicate(listOf(feed(10)), EntryType.FEEDING, null, now, null, ignoreId = "f10"))
    }

    // ---------- food stock ----------

    @Test fun foodDaysLeftFromPlannedPortions() {
        val stock = FoodStock(bagKg = 8.0, startMillis = now - 14 * DAY_MS, gramsPerMeal = 150.0, mealsPerDay = 3)
        val s = Engine.foodStatus(stock, emptyList(), now, zone)
        assertEquals(450.0, s.dailyUseGrams!!, 0.001)
        assertEquals(1700.0, s.remainingGrams!!, 0.001)
        assertEquals(3.78, s.daysLeft!!, 0.01)
        val ins = Engine.foodInsight(stock, s, "Milo")
        assertNotNull(ins)
        assertEquals("F-01:7", ins!!.key)
    }

    @Test fun foodUsesLoggedAverageWhenNoPlan() {
        val entries = (0..3).map { d ->
            Entry(type = EntryType.FEEDING, timestamp = now - d * DAY_MS, fields = mapOf(F.GRAMS to 200.0))
        }
        val stock = FoodStock(bagKg = 2.0, startMillis = now - 2 * DAY_MS)
        val s = Engine.foodStatus(stock, entries, now, zone)
        assertEquals(200.0, s.dailyUseGrams!!, 0.001)
        assertEquals(1600.0, s.remainingGrams!!, 0.001)
        assertEquals(8.0, s.daysLeft!!, 0.001)
        assertNull(Engine.foodInsight(stock, s, "Milo"))
    }

    @Test fun foodNeedsThreeLoggedDaysWithoutPlan() {
        val entries = (0..1).map { d -> Entry(type = EntryType.FEEDING, timestamp = now - d * DAY_MS, fields = mapOf(F.GRAMS to 200.0)) }
        val s = Engine.foodStatus(FoodStock(bagKg = 2.0, startMillis = now), entries, now, zone)
        assertNull(s.daysLeft)
    }

    // ---------- demo data end to end ----------

    private fun demoResult(): Pair<DemoPet, InsightsResult> {
        val d = DemoData.build(now, zone).first { it.pet.name == "Milo" }
        val reminders = d.reminders.map { it.copy(petId = "p") }
        val r = Engine.compute("Milo", d.entries, reminders, emptyList(), d.stock, now, zone)
        return d to r
    }

    @Test fun demoMiloShowsExpectedAlerts() {
        val (_, r) = demoResult()
        val keys = r.alerts.map { it.key }
        assertTrue("R-01 missing: $keys", "R-01" in keys)
        assertTrue("R-02 missing: $keys", "R-02" in keys)
        assertTrue("B-01 activity missing: $keys", "B-01:ACTIVITY_MIN" in keys)
        assertFalse("steps duplicate should be hidden: $keys", "B-01:STEPS" in keys)
        assertTrue("F-01 missing: $keys", keys.any { it.startsWith("F-01") })
        assertEquals("Needs attention", r.conditionLabel)
    }

    @Test fun demoMiloShowsVisitorsHidingPattern() {
        val (_, r) = demoResult()
        val p = r.patterns.firstOrNull { it.key == "P-01:Visitors:Hiding" }
        assertNotNull(r.patterns.toString(), p)
        assertTrue(p!!.message.contains("3 of 4"))
        assertEquals(Confidence.LOW, p.confidence)
    }

    @Test fun demoLunaShowsMissedMedication() {
        val d = DemoData.build(now, zone).first { it.pet.name == "Luna" }
        val reminders = d.reminders.map { it.copy(petId = "p") }
        val r = Engine.compute("Luna", d.entries, reminders, emptyList(), d.stock, now, zone)
        assertTrue(r.alerts.map { it.key }.toString(), r.alerts.any { it.ruleId == "R-03" })
        assertTrue(r.alerts.none { it.ruleId == "B-01" || it.ruleId == "R-01" })
    }

    @Test fun missedMedicationClearedByDoneLog() {
        val d = DemoData.build(now, zone).first { it.pet.name == "Luna" }
        val reminders = d.reminders.map { it.copy(petId = "p") }
        val done = DoneLog(reminderId = "r1", dayKey = today.toString())
        val r = Engine.compute("Luna", d.entries, reminders, listOf(done), d.stock, now, zone)
        assertTrue(r.alerts.none { it.ruleId == "R-03" })
    }

    @Test fun demoDuplicateWarningWorksForFeeding() {
        val d = DemoData.build(now, zone).first { it.pet.name == "Milo" }
        val dup = Engine.findDuplicate(d.entries, EntryType.FEEDING, null, now, null)
        assertNotNull(dup)
        assertTrue(Engine.duplicateMessage(dup!!, now, "Milo", "me").startsWith("Sam (demo) already fed Milo 40 minutes ago"))
    }

    @Test fun scratchingNeedsThreeInSevenDays() {
        val e = (1..2).map { Entry(type = EntryType.BEHAVIOUR, timestamp = now - it * DAY_MS, fields = mapOf(F.BEHAVIOUR to "Scratching")) }
        assertNull(Engine.scratching(e, "Milo", now))
        val e3 = e + Entry(type = EntryType.BEHAVIOUR, timestamp = now - 3 * DAY_MS, fields = mapOf(F.BEHAVIOUR to "Scratching"))
        assertNotNull(Engine.scratching(e3, "Milo", now))
        val old = e3 + e3.map { it.copy(timestamp = it.timestamp - 20 * DAY_MS) }
        assertEquals(3, (Engine.scratching(old, "Milo", now)!!.title.filter { it.isDigit() }).toInt())
    }

    @Test fun learningMessageWhenNoData() {
        val r = Engine.compute("Milo", emptyList(), emptyList(), emptyList(), null, now, zone)
        assertTrue(r.alerts.any { it.ruleId == "L-01" })
        assertEquals("Learning", r.conditionLabel)
    }

    @Test fun hiddenKeysRespectCooldown() {
        val states = listOf(AlertState("a", hiddenUntil = now + 1000), AlertState("b", hiddenUntil = now - 1000))
        assertEquals(setOf("a"), Engine.hiddenKeys(states, now))
    }

    // ---------- voice parser ----------

    private fun parse(s: String, hour: Int = 9) = VoiceParser.parse(s, listOf("Milo", "Luna"), hour)

    @Test fun voiceFeeding() {
        val d = parse("Milo ate 200 grams")!!
        assertEquals(EntryType.FEEDING, d.type)
        assertEquals(200.0, d.fields[F.GRAMS] as Double, 0.0)
        assertEquals("Breakfast", d.fields[F.MEAL])
        assertEquals("Milo", d.petName)
    }

    @Test fun voiceFeedingDinnerKeywordAndKg() {
        val d = parse("Luna had dinner 0.1 kg food")!!
        assertEquals("Dinner", d.fields[F.MEAL])
        assertEquals(100.0, d.fields[F.GRAMS] as Double, 0.001)
        assertEquals("Luna", d.petName)
    }

    @Test fun voiceActivityMinutes() {
        val d = parse("walked Luna for 30 minutes")!!
        assertEquals(EntryType.ACTIVITY, d.type)
        assertEquals("Walk", d.fields[F.ACTIVITY_TYPE])
        assertEquals(30.0, d.fields[F.MINUTES] as Double, 0.0)
    }

    @Test fun voiceActivitySteps() {
        val d = parse("Milo walked 2345 steps")!!
        assertEquals(2345.0, d.fields[F.STEPS] as Double, 0.0)
    }

    @Test fun voiceWater() {
        assertEquals(300.0, parse("Milo drank 300 ml water")!!.fields[F.ML] as Double, 0.0)
        assertEquals(500.0, parse("Luna drank half... 0.5 litre water")!!.fields[F.ML] as Double, 0.001)
    }

    @Test fun voiceBehaviourAndContext() {
        val d = parse("Milo was scratching a lot after visitors came")!!
        assertEquals(EntryType.BEHAVIOUR, d.type)
        assertEquals("Scratching", d.fields[F.BEHAVIOUR])
        assertEquals("Visitors", d.fields[F.CONTEXT])
    }

    @Test fun voiceMedicationAndNote() {
        val m = parse("gave Milo medicine called Apoquel")!!
        assertEquals(EntryType.MEDICATION, m.type)
        assertEquals("Apoquel", m.fields[F.MED_NAME])
        assertEquals(true, m.fields[F.TAKEN])
        val skipped = parse("Luna refused her tablet")!!
        assertEquals(false, skipped.fields[F.TAKEN])
        val n = parse("note Milo seems sleepy today")!!
        assertEquals(EntryType.NOTE, n.type)
        assertEquals("Milo seems sleepy today", n.fields[F.TEXT])
    }

    @Test fun voiceHealth() {
        val d = parse("Milo weighs 26.5 kg")!!
        assertEquals(EntryType.HEALTH, d.type)
        assertEquals(26.5, d.fields[F.WEIGHT] as Double, 0.0)
        val a = parse("Luna appetite low")!!
        assertEquals(2, a.fields[F.APPETITE])
    }

    @Test fun voiceSpokenNumbers() {
        val d = parse("Milo ate two hundred grams")!!
        assertEquals(200.0, d.fields[F.GRAMS] as Double, 0.0)
    }

    @Test fun voiceNothingUnderstood() {
        assertNull(parse("the weather is nice"))
        assertNull(parse("Milo ate")) // no amount
    }

    // ---------- assistant ----------

    private fun ctx(entries: List<Entry> = emptyList(), insights: InsightsResult? = null) =
        AssistantContext("Milo", Species.DOG, entries, insights, now, zone)

    @Test fun assistantUrgentKeywordsGiveK01() {
        val r = Assistant.reply("my dog is having a seizure", ctx())
        assertEquals("K-01", r.ruleId)
        assertEquals("This may be urgent. Please contact a veterinarian or emergency clinic now.", r.text)
    }

    @Test fun assistantSafetyLookup() {
        val r = Assistant.reply("Can my dog eat grapes?", ctx())
        assertEquals("S-01", r.ruleId)
        assertTrue(r.text.contains("kidney"))
        assertTrue(r.bullets.any { it.startsWith("Source:") })
        assertTrue(r.bullets.any { it.startsWith("Reviewed:") })
    }

    @Test fun assistantFallbackOffersContact() {
        val r = Assistant.reply("what is the capital of France", ctx())
        assertEquals("fallback", r.intent)
        assertTrue(r.offerContact)
    }

    @Test fun assistantFaqEditDeletePetBeforeAddPet() {
        val r = Assistant.reply("how do I delete my pet", ctx())
        assertEquals("faq:edit_delete_pet", r.intent)
        assertEquals("faq:edit_delete_record", Assistant.reply("how to edit record", ctx()).intent)
        assertEquals("faq:add_record", Assistant.reply("how do I add record", ctx()).intent)
        assertEquals("faq:alerts", Assistant.reply("how do alerts work", ctx()).intent)
    }

    @Test fun assistantLastFed() {
        val e = listOf(feed(95))
        val r = Assistant.reply("When did Milo last eat?", ctx(e))
        assertTrue(r.text, r.text.contains("last fed today at"))
        assertTrue(r.text.contains("Sam"))
    }

    @Test fun assistantEatingLessNeverNamesCauses() {
        val (d, ins) = demoResult().let { it.first to it.second }
        val r = Assistant.reply("Why is Milo eating less than usual?", ctx(d.entries, ins))
        val all = (r.text + " " + r.bullets.joinToString(" ")).lowercase()
        for (bad in listOf("stress", "dental", "illness", "infection", "disease", "diagnos", "because")) {
            assertFalse("contains $bad: $all", all.contains(bad))
        }
        assertTrue(all.contains("i can't tell why"))
        assertTrue(r.bullets.contains("Consult a vet if symptoms persist"))
    }

    @Test fun assistantNoDoseAdvice() {
        val r = Assistant.reply("how much medicine should I give", ctx())
        val txt = (r.text + r.bullets.joinToString()).lowercase()
        assertFalse(txt.contains(" mg"))
    }

    // ---------- story ----------

    @Test fun storyCollectsSymptomsAndMeds() {
        val (d, ins) = demoResult()
        val s = Story.build("Milo", d.entries, ins, today.minusDays(10), today, zone)
        assertTrue(s.timeline.any { it.text.startsWith("Behaviour: Scratching") })
        assertTrue(s.timeline.any { it.text.contains("low appetite") })
        assertTrue(s.changes.isNotEmpty())
        assertTrue(s.stats.any { it.first == "Days with logs" })
    }
}
