package com.miopet.app.core

import java.io.File
import java.time.ZoneId
import java.util.Random

/**
 * Runs the rule engine on thousands of days of SYNTHETIC data and writes the results to CSV/Markdown.
 * Run:  java -cp <classes> com.miopet.app.core.ScenarioReportKt <output folder> [seeds]
 */
data class CaseResult(val spec: ScenarioSpec, val seed: Int, val fired: List<String>, val missed: List<String>, val unexpected: List<String>) {
    val pass: Boolean get() = missed.isEmpty() && unexpected.isEmpty()
}

fun evaluate(spec: ScenarioSpec, seed: Int, zone: ZoneId): Pair<CaseResult, SyntheticCase> {
    val c = SyntheticData.generate(spec, seed, zone)
    val res = Engine.compute(c.petName, c.entries, c.reminders, c.done, c.stock, c.now, zone)
    val fired = (res.alerts + res.patterns).map { it.key }.filter { SyntheticData.family(it) in SyntheticData.CHECKED_FAMILIES }
    val missed = spec.must.filter { m -> fired.none { SyntheticData.matches(it, m) } }
    val unexpected = fired.filter { k -> (spec.must + spec.allowed).none { SyntheticData.matches(k, it) } }
    return CaseResult(spec, seed, fired, missed, unexpected) to c
}

fun pct(a: Int, b: Int) = if (b == 0) "n/a" else String.format("%.1f%%", 100.0 * a / b)

fun main(args: Array<String>) {
    val out = File(args[0]).apply { mkdirs() }
    val seeds = args.getOrNull(1)?.toInt() ?: 50
    val zone = ZoneId.of("Asia/Kuala_Lumpur")
    val specs = SyntheticData.scenarios()
    val md = StringBuilder()
    val csv = StringBuilder("scenario,group,seed,days,entries,pass,fired,missed,unexpected\n")

    var totalEntries = 0L; var totalDays = 0L
    val results = mutableListOf<CaseResult>()
    for (s in specs) for (seed in 1..seeds) {
        val (r, c) = evaluate(s, seed, zone)
        results += r
        totalEntries += c.entries.size; totalDays += c.days
        csv.append("${s.id},${s.group},$seed,${c.days},${c.entries.size},${r.pass},\"${r.fired.joinToString(" ")}\",\"${r.missed.joinToString(" ")}\",\"${r.unexpected.joinToString(" ")}\"\n")
    }
    File(out, "scenario_cases.csv").writeText(csv.toString())

    md.append("## A. Scenario results ($seeds random pet histories per scenario)\n\n")
    md.append("| Scenario | Group | Expected | Histories | Passed | Pass rate |\n|---|---|---|---|---|---|\n")
    for (s in specs) {
        val rs = results.filter { it.spec.id == s.id }
        val p = rs.count { it.pass }
        md.append("| ${s.id} | ${s.group} | ${s.expect} | ${rs.size} | $p | ${pct(p, rs.size)} |\n")
    }
    val all = results.size; val allPass = results.count { it.pass }
    md.append("\nTotal: $all histories, $allPass passed (${pct(allPass, all)}). Synthetic days generated: $totalDays. Synthetic log entries: $totalEntries.\n\n")

    // ---- per rule confusion (family level)
    md.append("## B. Per-rule detection (family level)\n\n| Rule | TP | FN | FP | TN | Recall | Precision | False-alarm rate |\n|---|---|---|---|---|---|---|---|\n")
    for (fam in SyntheticData.CHECKED_FAMILIES) {
        var tp = 0; var fn = 0; var fp = 0; var tn = 0
        for (r in results) {
            val expected = r.spec.must.any { SyntheticData.family(it) == fam }
            val allowedOnly = !expected && r.spec.allowed.any { SyntheticData.family(it) == fam }
            val fired = r.fired.any { SyntheticData.family(it) == fam }
            if (allowedOnly) continue
            if (expected) { if (fired) tp++ else fn++ } else { if (fired) fp++ else tn++ }
        }
        md.append("| $fam | $tp | $fn | $fp | $tn | ${pct(tp, tp + fn)} | ${pct(tp, tp + fp)} | ${pct(fp, fp + tn)} |\n")
    }

    // ---- rolling false-alarm test over 30 days
    md.append("\n## C. Day-by-day false-alarm test (30 evaluation days per history, normal routine only)\n\n")
    md.append("| Scenario | Histories | Days evaluated | Days with a wrong clinical alert (B-01, R-01, R-02, R-03) | False-alarm days |\n|---|---|---|---|---|\n")
    val rollCsv = StringBuilder("scenario,seed,day_index,fired\n")
    for (id in listOf("STABLE_DOG", "STABLE_CAT", "STABLE_GAPS", "STABLE_NOISY")) {
        val spec = specs.first { it.id == id }
        var evals = 0; var bad = 0
        for (seed in 1..seeds) {
            val c = SyntheticData.generate(spec, seed, zone)
            for (back in 29 downTo 0) {
                val nowD = c.now - back * DAY_MS
                val e = c.entries.filter { it.timestamp <= nowD }
                val res = Engine.compute(c.petName, e, emptyList(), emptyList(), null, nowD, zone)
                val clin = res.alerts.map { it.key }.filter { SyntheticData.family(it) in listOf("B-01", "R-01", "R-02", "R-03") }
                evals++; if (clin.isNotEmpty()) { bad++; rollCsv.append("$id,$seed,${29 - back},\"${clin.joinToString(" ")}\"\n") }
            }
        }
        md.append("| $id | $seeds | $evals | $bad | ${pct(bad, evals)} |\n")
    }
    File(out, "rolling_false_alarms.csv").writeText(rollCsv.toString())

    // ---- detection delay
    md.append("\n## D. Detection delay (activity drop lasting 10 days, evaluated every day)\n\n")
    val delays = mutableListOf<Int>(); var notDetected = 0; val clearDelays = mutableListOf<Int>(); var notCleared = 0
    val onset = 20; val length = 10
    for (seed in 1..seeds) {
        val c = SyntheticData.episodeCase(Random(seed * 31L), SyntheticData.evalNow(zone), zone, onset, length)
        var first: Int? = null; var lastAlertDay: Int? = null
        // day index 0 = first day of the drop
        for (k in 0 until 25) {
            val nowD = c.now - (onset - k) * DAY_MS
            val e = c.entries.filter { it.timestamp <= nowD }
            val res = Engine.compute(c.petName, e, emptyList(), emptyList(), null, nowD, zone)
            val has = res.alerts.any { it.key == "B-01:ACTIVITY_MIN" }
            if (has) { if (first == null) first = k; lastAlertDay = k }
        }
        if (first == null) notDetected++ else delays += first
        // clearing: days after the drop ended (drop covers k in 0..9) until alert disappears
        if (lastAlertDay == null) { } else if (lastAlertDay >= 24) notCleared++ else clearDelays += (lastAlertDay + 1 - length)
    }
    md.append("- Histories: $seeds. Drop is 45-70% below normal from day 1 to day $length.\n")
    md.append("- Detected: ${seeds - notDetected} of $seeds (${pct(seeds - notDetected, seeds)}).\n")
    if (delays.isNotEmpty()) md.append("- Alert first appears on day (1 = first low day): median ${delays.sorted()[delays.size / 2] + 1}, earliest ${delays.min() + 1}, latest ${delays.max() + 1}.\n")
    if (clearDelays.isNotEmpty()) md.append("- Alert disappears after the pet recovers: median ${clearDelays.sorted()[clearDelays.size / 2]} day(s) after the last low day (max ${clearDelays.max()}).\n")
    if (notCleared > 0) md.append("- Alert still showing at the end of the test in $notCleared histories.\n")

    // ---- duplicate care (D-01)
    md.append("\n## E. Duplicate-care check (D-01), boundary cases\n\n| Case | Result |\n|---|---|\n")
    val base = SyntheticData.evalNow(zone)
    val fed = Entry(id = "e1", type = EntryType.FEEDING, timestamp = base - 60 * 60_000L, loggedBy = "u2", loggedByName = "Sam", fields = mapOf(F.MEAL to "Dinner", F.GRAMS to 100.0))
    val dupCases = listOf(
        Triple("Feeding logged 60 min after another feeding", Engine.findDuplicate(listOf(fed), EntryType.FEEDING, null, base, null) != null, true),
        Triple("Feeding logged 3 hours after another feeding", Engine.findDuplicate(listOf(fed), EntryType.FEEDING, null, base + 2 * HOUR_MS, null) != null, false),
        Triple("Note logged right after another note", Engine.findDuplicate(listOf(fed.copy(type = EntryType.NOTE)), EntryType.NOTE, null, base, null) != null, false),
        Triple("Water logged 30 min after water", Engine.findDuplicate(listOf(fed.copy(type = EntryType.WATER, timestamp = base - 30 * 60_000L)), EntryType.WATER, null, base, null) != null, true),
        Triple("Water logged 90 min after water", Engine.findDuplicate(listOf(fed.copy(type = EntryType.WATER, timestamp = base - 90 * 60_000L)), EntryType.WATER, null, base, null) != null, false),
        Triple("Same medicine 4 hours apart (default 6 h window)", Engine.findDuplicate(listOf(fed.copy(type = EntryType.MEDICATION, timestamp = base - 4 * HOUR_MS, fields = mapOf(F.MED_NAME to "Pill A"))), EntryType.MEDICATION, "Pill A", base, null) != null, true),
        Triple("Different medicine 1 hour apart", Engine.findDuplicate(listOf(fed.copy(type = EntryType.MEDICATION, timestamp = base - HOUR_MS, fields = mapOf(F.MED_NAME to "Pill A"))), EntryType.MEDICATION, "Pill B", base, null) != null, false)
    )
    var dupPass = 0
    for ((name, got, want) in dupCases) { val ok = got == want; if (ok) dupPass++; md.append("| $name | ${if (ok) "correct" else "WRONG"} (warning shown: $got, expected: $want) |\n") }
    md.append("\nDuplicate-check cases passed: $dupPass of ${dupCases.size}.\n")

    // ---- performance
    md.append("\n## F. Speed of the rule engine\n\n| History length | Log entries | Median time to compute all alerts |\n|---|---|---|\n")
    val spec = specs.first { it.id == "STABLE_DOG" }
    for (days in listOf(60, 365, 1095)) {
        val rnd = Random(5)
        val e = SyntheticData.history(rnd, SyntheticData.evalNow(zone), zone, days, Species.DOG, 0.10)
        val times = mutableListOf<Double>()
        repeat(3) { Engine.compute("Test", e, emptyList(), emptyList(), null, SyntheticData.evalNow(zone), zone) } // warm-up
        repeat(15) {
            val t0 = System.nanoTime()
            Engine.compute("Test", e, emptyList(), emptyList(), null, SyntheticData.evalNow(zone), zone)
            times += (System.nanoTime() - t0) / 1e6
        }
        md.append("| $days days | ${e.size} | ${String.format("%.1f", times.sorted()[times.size / 2])} ms |\n")
    }
    md.append("\n(Measured on the development computer with the JVM, not on a phone. Phone times will be different.)\n")

    File(out, "results.md").writeText(md.toString())
    println(md)
}
