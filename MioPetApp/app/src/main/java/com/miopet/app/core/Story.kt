package com.miopet.app.core

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

data class StoryLine(val time: Long, val text: String)

data class StoryData(
    val petName: String,
    val from: LocalDate,
    val to: LocalDate,
    val timeline: List<StoryLine>,
    val changes: List<String>,
    val medications: List<String>,
    val contextTags: List<String>,
    val stats: List<Pair<String, String>>
)

object Story {

    const val DISCLAIMER = "From owner-logged data. Not a diagnosis."

    fun describe(e: Entry): String? = when (e.type) {
        EntryType.BEHAVIOUR -> "Behaviour: ${e.str(F.BEHAVIOUR) ?: "Other"}"
        EntryType.MEDICATION -> "Medication: ${e.str(F.MED_NAME) ?: "Medicine"} (${if (e.bool(F.TAKEN) == false) "not taken" else "taken"})"
        EntryType.NOTE -> "Note: ${e.str(F.TEXT) ?: ""}"
        EntryType.HEALTH -> {
            val p = mutableListOf<String>()
            e.num(F.WEIGHT)?.let { p += "weight ${fmt(it)} kg" }
            e.num(F.APPETITE)?.let { if (it <= 2) p += "low appetite (${fmt(it)}/5)" }
            e.num(F.ENERGY)?.let { if (it <= 2) p += "low energy (${fmt(it)}/5)" }
            if (e.bool(F.VOMITING) == true) p += "vomiting"
            e.str(F.STOOL)?.let { if (!it.equals("Normal", true)) p += "stool: ${it.lowercase()}" }
            e.str(F.BODY_CONDITION)?.let { p += "body condition: ${it.lowercase()}" }
            if (p.isEmpty()) null else "Health: " + p.joinToString(", ")
        }
        else -> null
    }

    fun build(
        petName: String,
        entries: List<Entry>,
        insights: InsightsResult?,
        from: LocalDate,
        to: LocalDate,
        zone: ZoneId = ZoneId.systemDefault()
    ): StoryData {
        val inRange = entries.filter { it.date(zone) in from..to }.sortedBy { it.timestamp }
        val timeline = inRange.mapNotNull { e ->
            describe(e)?.let { d ->
                val tag = e.contextTag?.let { " [context: $it]" } ?: ""
                StoryLine(e.timestamp, d + tag)
            }
        }
        val meds = inRange.filter { it.type == EntryType.MEDICATION }
            .groupBy { it.str(F.MED_NAME) ?: "Medicine" }
            .map { (n, l) ->
                val taken = l.count { it.bool(F.TAKEN) != false }
                "$n: taken $taken, not taken ${l.size - taken}"
            }
        val tags = inRange.mapNotNull { it.contextTag }.groupingBy { it }.eachCount()
            .map { "${it.key}: ${it.value} time${if (it.value == 1) "" else "s"}" }
        val changes = mutableListOf<String>()
        insights?.alerts?.filter { it.kind == InsightKind.ALERT || it.kind == InsightKind.REMINDER }?.forEach {
            changes += "${it.title} (${it.ruleId}): ${it.message}"
        }
        insights?.patterns?.forEach { changes += "${it.title} (${it.ruleId}): ${it.message}" }
        return StoryData(petName, from, to, timeline, changes, meds, tags, summaryStats(entries, from, to, zone))
    }

    fun summaryStats(entries: List<Entry>, from: LocalDate, to: LocalDate, zone: ZoneId): List<Pair<String, String>> {
        val days = (java.time.temporal.ChronoUnit.DAYS.between(from, to) + 1).coerceAtLeast(1)
        val r = entries.filter { it.date(zone) in from..to }
        val out = mutableListOf<Pair<String, String>>()
        out += "Days with logs" to "${r.map { it.date(zone) }.distinct().size} of $days"
        val act = r.filter { it.type == EntryType.ACTIVITY }
        out += "Walks logged" to act.count { it.str(F.ACTIVITY_TYPE).equals("Walk", true) }.toString()
        out += "Average activity per day" to "${fmt(act.sumOf { it.num(F.MINUTES) ?: 0.0 } / days)} min"
        val steps = act.sumOf { it.num(F.STEPS) ?: 0.0 }
        if (steps > 0) out += "Average steps per day" to fmt(steps / days)
        val feed = r.filter { it.type == EntryType.FEEDING }
        out += "Average food per day" to "${fmt(feed.sumOf { it.num(F.GRAMS) ?: 0.0 } / days)} g"
        val water = r.filter { it.type == EntryType.WATER }
        out += "Average water per day" to "${fmt(water.sumOf { it.num(F.ML) ?: 0.0 } / days)} ml"
        val app = r.filter { it.type == EntryType.HEALTH }.mapNotNull { it.num(F.APPETITE) }
        if (app.isNotEmpty()) out += "Average appetite score" to "${fmt(app.average())} / 5"
        val en = r.filter { it.type == EntryType.HEALTH }.mapNotNull { it.num(F.ENERGY) }
        if (en.isNotEmpty()) out += "Average energy score" to "${fmt(en.average())} / 5"
        val w = r.filter { it.type == EntryType.HEALTH && it.num(F.WEIGHT) != null }.sortedBy { it.timestamp }
        if (w.size >= 2) {
            val diff = w.last().num(F.WEIGHT)!! - w.first().num(F.WEIGHT)!!
            out += "Weight change" to "${if (diff >= 0) "+" else "-"}${fmt(kotlin.math.abs(diff))} kg"
        } else if (w.size == 1) out += "Last weight" to "${fmt(w.first().num(F.WEIGHT)!!)} kg"
        out += "Behaviour entries" to r.count { it.type == EntryType.BEHAVIOUR }.toString()
        val meds = r.filter { it.type == EntryType.MEDICATION }
        out += "Medication taken" to "${meds.count { it.bool(F.TAKEN) != false }} of ${meds.size}"
        return out
    }

    /** Daily totals (zero for days without logs) used by the bar charts. */
    fun dailyTotals(entries: List<Entry>, metric: Metric, from: LocalDate, to: LocalDate, zone: ZoneId): List<DayValue> {
        val s = Engine.dailySeries(entries, metric, zone).associate { it.date to it.value }
        val n = java.time.temporal.ChronoUnit.DAYS.between(from, to).toInt()
        return (0..n).map { DayValue(from.plusDays(it.toLong()), s[from.plusDays(it.toLong())] ?: 0.0) }
    }

    fun timeFmt(ts: Long, zone: ZoneId, pattern: String = "d MMM, h:mm a"): String =
        DateTimeFormatter.ofPattern(pattern, Locale.US).format(Instant.ofEpochMilli(ts).atZone(zone))
}
