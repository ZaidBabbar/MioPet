package com.miopet.app.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId

/** Bulk check of the rule engine on synthetic pet histories (same data as ScenarioReport). Seeds are fixed, so results are repeatable. */
class ScenarioEvaluationTest {
    private val zone = ZoneId.of("Asia/Kuala_Lumpur")
    private val seeds = 1..50

    private fun run(id: String): List<CaseResult> {
        val spec = SyntheticData.scenarios().first { it.id == id }
        return seeds.map { evaluate(spec, it, zone).first }
    }

    @Test fun generatorIsRepeatable() {
        val spec = SyntheticData.scenarios().first { it.id == "STABLE_DOG" }
        val a = SyntheticData.generate(spec, 7, zone).entries
        val b = SyntheticData.generate(spec, 7, zone).entries
        assertEquals(a, b)
        assertTrue(a.size > 300)
    }

    @Test fun everyScenarioHasAtLeast60DaysExceptTheDataQualityCase() {
        for (s in SyntheticData.scenarios()) {
            val c = SyntheticData.generate(s, 1, zone)
            if (s.id == "INSUFFICIENT") assertEquals(4, c.days) else assertEquals(60, c.days)
        }
    }

    @Test fun rulesWithoutNoiseSensitivityAreAlwaysRight() {
        // fixed-count / fixed-time rules should never miss and never raise a false alarm on their own
        for (id in listOf("FOOD_LOW", "FOOD_OK", "INSUFFICIENT", "SCRATCH_3PLUS", "MED_MISSED", "MED_ONTIME", "MED_GRACE", "PATTERN_YES")) {
            for (r in run(id)) assertTrue("$id seed ${r.seed} missed=${r.missed}", r.missed.isEmpty())
        }
    }

    @Test fun changesThatShouldAlertAreDetectedAlmostAlways() {
        for (id in listOf("ACTIVITY_DROP", "FOOD_DROP", "WATER_RISE", "DEV_ABOVE30", "FOOD_CRITICAL")) {
            val rs = run(id)
            val detected = rs.count { it.missed.isEmpty() }
            assertTrue("$id detected $detected/50", detected >= 48)
        }
    }

    @Test fun overallPassRateOnNormalAndBoundaryCasesIsHigh() {
        val ids = SyntheticData.scenarios().filter { it.group != "Stress test" }.map { it.id }
        val rs = ids.flatMap { run(it) }
        val pass = rs.count { it.pass }
        assertTrue("passed $pass of ${rs.size}", pass.toDouble() / rs.size >= 0.95)
    }

    @Test fun oneBadDayNeverAlerts() {
        for (r in run("ONE_BAD_DAY")) assertTrue(r.unexpected.toString(), r.unexpected.isEmpty())
    }

    @Test fun activityDropIsDetectedOnTheSecondLowDay() {
        val spec = SyntheticData.episodeCase(java.util.Random(1), SyntheticData.evalNow(zone), zone, onsetDaysAgo = 20, length = 10)
        fun fires(daysAfterOnset: Int): Boolean {
            val nowD = spec.now - (20 - daysAfterOnset) * DAY_MS
            val e = spec.entries.filter { it.timestamp <= nowD }
            return Engine.compute(spec.petName, e, emptyList(), emptyList(), null, nowD, zone).alerts.any { it.key == "B-01:ACTIVITY_MIN" }
        }
        assertTrue("not on the first low day", !fires(0))
        assertTrue("on the second low day", fires(1))
    }
}
