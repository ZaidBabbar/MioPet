package com.miopet.app.core

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToLong

/**
 * MioPet rule engine (pure Kotlin).
 * Everything here is rule-based, explainable and non-diagnostic:
 * it only compares a pet's recent owner-logged values with the same pet's own earlier values.
 */
object Thresholds {
    const val MIN_BASELINE_VALUES = 5
    const val BASELINE_WINDOW = 7
    const val RECENT_COUNT = 3
    const val MIN_SPAN_DAYS = 7L
    const val DEVIATION_PCT = 30.0
    const val SAME_DIRECTION_DAYS = 2
    const val LOOKBACK_DAYS = 30L
    const val COOLDOWN_HOURS = 24L
    const val PATTERN_MIN_OCCASIONS = 3
    const val PATTERN_MIN_RATE = 0.6
    const val SCRATCH_COUNT = 3
    const val SCRATCH_DAYS = 7L
    const val MED_GRACE_HOURS = 2L
    const val FOOD_LOW_DAYS = 7.0
    const val FOOD_CRITICAL_DAYS = 3.0
    const val DUP_FEEDING_HOURS = 2L
    const val DUP_MED_DEFAULT_HOURS = 6L
    const val DUP_OTHER_HOURS = 1L
}

const val HOUR_MS = 3_600_000L
const val DAY_MS = 86_400_000L

enum class Agg { SUM, AVG, LAST }

enum class Metric(
    val label: String,
    val unit: String,
    val type: EntryType,
    val field: String,
    val agg: Agg,
    val alertable: Boolean = true
) {
    ACTIVITY_MIN("Activity time", "min", EntryType.ACTIVITY, F.MINUTES, Agg.SUM),
    STEPS("Steps", "steps", EntryType.ACTIVITY, F.STEPS, Agg.SUM),
    APPETITE("Appetite score", "/5", EntryType.HEALTH, F.APPETITE, Agg.AVG),
    ENERGY("Energy score", "/5", EntryType.HEALTH, F.ENERGY, Agg.AVG),
    WATER("Water intake", "ml", EntryType.WATER, F.ML, Agg.SUM),
    FEEDING("Food eaten", "g", EntryType.FEEDING, F.GRAMS, Agg.SUM),
    WEIGHT("Weight", "kg", EntryType.HEALTH, F.WEIGHT, Agg.LAST, alertable = false)
}

enum class BaselineStatus { INSUFFICIENT, NORMAL, ALERT }

data class DayValue(val date: LocalDate, val value: Double)

data class BaselineResult(
    val metric: Metric,
    val status: BaselineStatus,
    val baseline: Double? = null,
    val recent: Double? = null,
    val deviationPct: Double? = null,
    val sameDirectionDays: Int = 0,
    val validValues: Int = 0,
    val confidence: Confidence? = null,
    val recentDays: List<DayValue> = emptyList(),
    val baselineDays: List<DayValue> = emptyList()
)

data class InsightsResult(
    val alerts: List<Insight>,
    val patterns: List<Insight>,
    val baselines: List<BaselineResult>
) {
    /** Simple label for the Home "Health" tile. */
    val conditionLabel: String
        get() = when {
            alerts.any { it.kind == InsightKind.ALERT } -> "Needs attention"
            baselines.all { it.status == BaselineStatus.INSUFFICIENT } -> "Learning"
            else -> "Good"
        }
}

data class FoodStatus(
    val dailyUseGrams: Double?,
    val remainingGrams: Double?,
    val daysLeft: Double?,
    val basis: String
)

fun fmt(d: Double): String =
    if (abs(d - d.roundToLong()) < 0.05) d.roundToLong().toString()
    else String.format(Locale.US, "%.1f", d)

fun median(values: List<Double>): Double {
    require(values.isNotEmpty())
    val s = values.sorted()
    val n = s.size
    return if (n % 2 == 1) s[n / 2] else (s[n / 2 - 1] + s[n / 2]) / 2.0
}

fun dateOf(ts: Long, zone: ZoneId): LocalDate = Instant.ofEpochMilli(ts).atZone(zone).toLocalDate()

fun dayKey(ts: Long, zone: ZoneId): String = dateOf(ts, zone).toString()

fun startOfDayMillis(date: LocalDate, zone: ZoneId): Long = date.atStartOfDay(zone).toInstant().toEpochMilli()

object Engine {

    // ---------- daily series ----------

    fun dailySeries(entries: List<Entry>, metric: Metric, zone: ZoneId): List<DayValue> {
        val byDay = entries
            .filter { it.type == metric.type && it.num(metric.field) != null }
            .groupBy { it.date(zone) }
        return byDay.map { (date, list) ->
            val vals = list.sortedBy { it.timestamp }.map { it.num(metric.field)!! }
            val v = when (metric.agg) {
                Agg.SUM -> vals.sum()
                Agg.AVG -> vals.average()
                Agg.LAST -> vals.last()
            }
            DayValue(date, v)
        }.sortedBy { it.date }
    }

    fun confidenceFor(validValues: Int): Confidence? = when {
        validValues < Thresholds.MIN_BASELINE_VALUES -> null
        validValues < 10 -> Confidence.LOW
        validValues < 20 -> Confidence.MEDIUM
        else -> Confidence.HIGH
    }

    // ---------- baseline (B-01) ----------

    fun evaluateBaseline(series: List<DayValue>, metric: Metric, today: LocalDate): BaselineResult {
        val valid = series
            .filter { it.date <= today && it.date > today.minusDays(Thresholds.LOOKBACK_DAYS) }
            .sortedBy { it.date }
        val n = valid.size
        if (n < Thresholds.RECENT_COUNT + Thresholds.MIN_BASELINE_VALUES) {
            return BaselineResult(metric, BaselineStatus.INSUFFICIENT, validValues = n, confidence = confidenceFor(n))
        }
        if (valid.last().date < today.minusDays(2)) {
            // no logs in the last 3 days: nothing recent to compare
            return BaselineResult(metric, BaselineStatus.INSUFFICIENT, validValues = n, confidence = confidenceFor(n))
        }
        val recent = valid.takeLast(Thresholds.RECENT_COUNT)
        val pool = valid.dropLast(Thresholds.RECENT_COUNT).takeLast(Thresholds.BASELINE_WINDOW)
        val span = ChronoUnit.DAYS.between(pool.first().date, pool.last().date) + 1
        if (pool.size < Thresholds.MIN_BASELINE_VALUES || span < Thresholds.MIN_SPAN_DAYS) {
            return BaselineResult(metric, BaselineStatus.INSUFFICIENT, validValues = n, confidence = confidenceFor(n))
        }
        val baseline = median(pool.map { it.value })
        val recentMed = median(recent.map { it.value })
        val dev = (recentMed - baseline) / max(abs(baseline), 0.01) * 100.0
        val sign = if (dev >= 0) 1.0 else -1.0
        val same = recent.count { (it.value - baseline) * sign > 0 }
        val alert = abs(dev) >= Thresholds.DEVIATION_PCT && same >= Thresholds.SAME_DIRECTION_DAYS
        return BaselineResult(
            metric = metric,
            status = if (alert) BaselineStatus.ALERT else BaselineStatus.NORMAL,
            baseline = baseline,
            recent = recentMed,
            deviationPct = dev,
            sameDirectionDays = same,
            validValues = n,
            confidence = confidenceFor(n),
            recentDays = recent,
            baselineDays = pool
        )
    }

    // ---------- R-01: three low days of activity AND appetite ----------

    private fun isLow(value: Double, pool: List<DayValue>, absoluteLow: Double?): Boolean {
        if (pool.size >= Thresholds.MIN_BASELINE_VALUES) {
            val b = median(pool.map { it.value })
            val dev = (value - b) / max(abs(b), 0.01) * 100.0
            return dev <= -Thresholds.DEVIATION_PCT
        }
        return absoluteLow != null && value <= absoluteLow
    }

    fun lowActivityAndAppetite(entries: List<Entry>, petName: String, today: LocalDate, zone: ZoneId): Insight? {
        val activityMetric =
            if (dailySeries(entries, Metric.ACTIVITY_MIN, zone).isNotEmpty()) Metric.ACTIVITY_MIN else Metric.STEPS
        val act = dailySeries(entries, activityMetric, zone)
        val app = dailySeries(entries, Metric.APPETITE, zone)
        for (endDay in listOf(today, today.minusDays(1))) {
            val days = listOf(endDay.minusDays(2), endDay.minusDays(1), endDay)
            val actDays = days.map { d -> act.firstOrNull { it.date == d } }
            val appDays = days.map { d -> app.firstOrNull { it.date == d } }
            if (actDays.any { it == null } || appDays.any { it == null }) continue
            val cutoff = days.first()
            val actPool = act.filter { it.date < cutoff }.takeLast(Thresholds.BASELINE_WINDOW)
            val appPool = app.filter { it.date < cutoff }.takeLast(Thresholds.BASELINE_WINDOW)
            val actLow = actDays.all { isLow(it!!.value, actPool, null) }
            val appLow = appDays.all { isLow(it!!.value, appPool, 2.0) }
            if (actLow && appLow) {
                val details = mutableListOf<String>()
                details += "Days checked: ${days.joinToString(", ") { it.toString() }}"
                details += "${activityMetric.label} on those days: ${actDays.joinToString(", ") { fmt(it!!.value) }} ${activityMetric.unit}" +
                    if (actPool.size >= Thresholds.MIN_BASELINE_VALUES) " (usual ${fmt(median(actPool.map { it.value }))})" else ""
                details += "Appetite score on those days: ${appDays.joinToString(", ") { fmt(it!!.value) }}" +
                    if (appPool.size >= Thresholds.MIN_BASELINE_VALUES) " (usual ${fmt(median(appPool.map { it.value }))})" else " (low means 2 or below)"
                details += "Rule R-01: alert when activity and appetite are both low for 3 days in a row (30% or more below the usual value)."
                return Insight(
                    key = "R-01",
                    ruleId = "R-01",
                    kind = InsightKind.ALERT,
                    title = "Low activity and appetite for 3 days",
                    message = "$petName has had lower activity and lower appetite than usual for 3 days in a row. Consider mentioning this to your vet.",
                    details = details,
                    confidence = Engine.confidenceFor(minOf(act.size, app.size))
                )
            }
        }
        return null
    }

    // ---------- R-02: scratching >= 3 times in 7 days ----------

    fun scratching(entries: List<Entry>, petName: String, now: Long): Insight? {
        val from = now - Thresholds.SCRATCH_DAYS * DAY_MS
        val hits = entries.filter {
            it.type == EntryType.BEHAVIOUR && it.str(F.BEHAVIOUR).equals("Scratching", true) &&
                it.timestamp in from..now
        }
        if (hits.size < Thresholds.SCRATCH_COUNT) return null
        return Insight(
            key = "R-02",
            ruleId = "R-02",
            kind = InsightKind.ALERT,
            title = "Scratching logged ${hits.size} times this week",
            message = "Scratching was logged ${hits.size} times for $petName in the last 7 days. Consider mentioning it to your vet.",
            details = listOf(
                "Scratching entries in the last 7 days: ${hits.size}",
                "Rule R-02: alert when scratching is logged ${Thresholds.SCRATCH_COUNT} or more times in 7 days."
            )
        )
    }

    // ---------- R-03: missed medication ----------

    fun Reminder.occursOn(date: LocalDate, zone: ZoneId): Boolean = when (repeat) {
        Repeat.DAILY -> true
        Repeat.WEEKLY -> weekdays.contains(date.dayOfWeek.value)
        Repeat.ONCE -> onceDate?.let { dateOf(it, zone) == date } ?: false
    }

    fun missedMedication(
        reminders: List<Reminder>,
        doneLogs: List<DoneLog>,
        entries: List<Entry>,
        petName: String,
        now: Long,
        zone: ZoneId
    ): List<Insight> {
        val today = dateOf(now, zone)
        val out = mutableListOf<Insight>()
        for (r in reminders) {
            if (!r.enabled || r.type != ReminderType.MEDICATION || !r.occursOn(today, zone)) continue
            val scheduled = today.atTime(r.hour, r.minute).atZone(zone).toInstant().toEpochMilli()
            if (now <= scheduled + Thresholds.MED_GRACE_HOURS * HOUR_MS) continue
            val done = doneLogs.any { it.reminderId == r.id && it.dayKey == today.toString() }
            val logged = entries.any {
                it.type == EntryType.MEDICATION && it.bool(F.TAKEN) != false &&
                    it.timestamp in (scheduled - 3 * HOUR_MS)..now
            }
            if (done || logged) continue
            val hh = String.format(Locale.US, "%02d:%02d", r.hour, r.minute)
            out += Insight(
                key = "R-03:${r.id}",
                ruleId = "R-03",
                kind = InsightKind.REMINDER,
                title = "Medication may have been missed",
                message = "\"${r.title}\" for $petName was due at $hh and has not been marked as done.",
                details = listOf(
                    "Scheduled time today: $hh",
                    "No 'done' tick and no medication entry was found after the scheduled time.",
                    "Rule R-03: shown when a medication reminder is more than ${Thresholds.MED_GRACE_HOURS} hours overdue. MioPet gives no dose advice."
                )
            )
        }
        return out
    }

    // ---------- F-01 / food stock ----------

    fun foodStatus(stock: FoodStock?, entries: List<Entry>, now: Long, zone: ZoneId): FoodStatus {
        if (stock == null || stock.bagKg <= 0.0) return FoodStatus(null, null, null, "No food stock set")
        val planned = stock.gramsPerMeal * stock.mealsPerDay
        val from = dateOf(now, zone).minusDays(6)
        val perDay = entries
            .filter { it.type == EntryType.FEEDING && it.num(F.GRAMS) != null && it.date(zone) >= from }
            .groupBy { it.date(zone) }
            .map { (_, l) -> l.sumOf { it.num(F.GRAMS)!! } }
        val daily: Double?
        val basis: String
        if (planned > 0) {
            daily = planned
            basis = "Planned portions: ${stock.mealsPerDay} x ${fmt(stock.gramsPerMeal)} g = ${fmt(planned)} g/day"
        } else if (perDay.size >= 3) {
            daily = perDay.average()
            basis = "7-day average of logged feeding: ${fmt(daily)} g/day"
        } else {
            return FoodStatus(null, null, null, "Add planned portions, or log feeding on at least 3 days")
        }
        val elapsedDays = max(0.0, (now - stock.startMillis) / DAY_MS.toDouble())
        val remaining = max(0.0, stock.bagKg * 1000.0 - daily * elapsedDays)
        return FoodStatus(daily, remaining, if (daily > 0) remaining / daily else null, basis)
    }

    fun foodInsight(stock: FoodStock?, status: FoodStatus, petName: String): Insight? {
        val days = status.daysLeft ?: return null
        if (days > Thresholds.FOOD_LOW_DAYS) return null
        val critical = days <= Thresholds.FOOD_CRITICAL_DAYS
        return Insight(
            key = if (critical) "F-01:3" else "F-01:7",
            ruleId = "F-01",
            kind = InsightKind.STOCK,
            title = if (critical) "Food almost finished" else "Food running low",
            message = "About ${fmt(days)} days of food left for $petName. Estimate only, not nutrition advice.",
            details = listOfNotNull(
                status.basis,
                "Remaining food (estimate): ${fmt(status.remainingGrams ?: 0.0)} g",
                "Days left = remaining food / daily use = ${fmt(days)}",
                "Rule F-01: reminders at ${fmt(Thresholds.FOOD_LOW_DAYS)} and ${fmt(Thresholds.FOOD_CRITICAL_DAYS)} days left."
            )
        )
    }

    // ---------- P-01 pattern finder ----------

    fun findPatterns(entries: List<Entry>, today: LocalDate, zone: ZoneId): List<Insight> {
        val windowStart = today.minusDays(Thresholds.LOOKBACK_DAYS - 1)
        val inWindow = entries.filter { it.date(zone) in windowStart..today }
        val tagged = inWindow.filter { it.contextTag != null }
        val out = mutableListOf<Insight>()
        val windowDays = (0 until Thresholds.LOOKBACK_DAYS).map { windowStart.plusDays(it) }
        for ((tag, list) in tagged.groupBy { it.contextTag!! }) {
            // one occasion per calendar day (earliest entry of that day)
            val occasions = list.groupBy { it.date(zone) }.map { (_, l) -> l.minOf { it.timestamp } }.sorted()
            if (occasions.size < Thresholds.PATTERN_MIN_OCCASIONS) continue
            val exposed = occasions.flatMap { val d = dateOf(it, zone); listOf(d, d.plusDays(1)) }.toSet()
            val otherDays = windowDays.filter { it !in exposed }
            val behaviours = inWindow.filter { it.type == EntryType.BEHAVIOUR }
            for (b in behaviours.mapNotNull { it.str(F.BEHAVIOUR) }.distinct()) {
                val bEntries = behaviours.filter { it.str(F.BEHAVIOUR) == b }
                val hits = occasions.count { t -> bEntries.any { it.timestamp > t && it.timestamp <= t + DAY_MS } }
                val rate = hits.toDouble() / occasions.size
                val otherWithB = otherDays.count { d -> bEntries.any { it.date(zone) == d } }
                val otherRate = if (otherDays.isEmpty()) 0.0 else otherWithB.toDouble() / otherDays.size
                if (rate >= Thresholds.PATTERN_MIN_RATE && rate > otherRate) {
                    val conf = when {
                        occasions.size >= 10 -> Confidence.HIGH
                        occasions.size >= 5 -> Confidence.MEDIUM
                        else -> Confidence.LOW
                    }
                    out += Insight(
                        key = "P-01:$tag:$b",
                        ruleId = "P-01",
                        kind = InsightKind.PATTERN,
                        title = "$b often logged after \"$tag\"",
                        message = "\"$b\" was logged within 24 hours of \"$tag\" on $hits of ${occasions.size} occasions " +
                            "(${(rate * 100).roundToLong()}%), compared with ${(otherRate * 100).roundToLong()}% of other days.",
                        details = listOf(
                            "\"$tag\" was logged on ${occasions.size} different days in the last 30 days.",
                            "\"$b\" followed within 24 hours on $hits of ${occasions.size} occasions (${(rate * 100).roundToLong()}%).",
                            "On the other ${otherDays.size} days, \"$b\" was logged on $otherWithB days (${(otherRate * 100).roundToLong()}%).",
                            "Rule P-01: tag logged at least ${Thresholds.PATTERN_MIN_OCCASIONS} times in 30 days, behaviour within 24 hours on at least 60% of occasions and more often than on other days.",
                            "This only describes your records. It does not mean one caused the other."
                        ),
                        confidence = conf
                    )
                }
            }
        }
        return out.sortedBy { it.key }
    }

    // ---------- duplicate care (D-01) ----------

    fun findDuplicate(
        existing: List<Entry>,
        type: EntryType,
        medName: String?,
        newTs: Long,
        doseIntervalHours: Int?,
        ignoreId: String? = null
    ): Entry? {
        if (type == EntryType.NOTE) return null
        val windowMs = when (type) {
            EntryType.FEEDING -> Thresholds.DUP_FEEDING_HOURS * HOUR_MS
            EntryType.MEDICATION -> (doseIntervalHours?.toLong() ?: Thresholds.DUP_MED_DEFAULT_HOURS) * HOUR_MS
            else -> Thresholds.DUP_OTHER_HOURS * HOUR_MS
        }
        return existing
            .filter { it.id != ignoreId && it.type == type && abs(newTs - it.timestamp) < windowMs }
            .filter { type != EntryType.MEDICATION || it.str(F.MED_NAME).equals(medName, true) || medName.isNullOrBlank() }
            .maxByOrNull { it.timestamp }
    }

    fun duplicateMessage(existing: Entry, newTs: Long, petName: String, myUid: String): String {
        val who = if (existing.loggedBy == myUid) "You" else existing.loggedByName.ifBlank { "Someone" }
        val verb = when (existing.type) {
            EntryType.FEEDING -> "fed"
            EntryType.MEDICATION -> "gave medicine to"
            EntryType.WATER -> "logged water for"
            EntryType.ACTIVITY -> "logged activity for"
            EntryType.HEALTH -> "logged a health check for"
            EntryType.BEHAVIOUR -> "logged behaviour for"
            EntryType.NOTE -> "wrote a note for"
        }
        val mins = abs(newTs - existing.timestamp) / 60_000L
        val ago = when {
            mins < 1 -> "just now"
            mins < 60 -> "$mins minutes ago"
            else -> "${mins / 60} h ${mins % 60} min ago"
        }
        return "$who already $verb $petName $ago. Log anyway?"
    }

    // ---------- main entry point ----------

    fun compute(
        petName: String,
        entries: List<Entry>,
        reminders: List<Reminder>,
        doneLogs: List<DoneLog>,
        stock: FoodStock?,
        now: Long,
        zone: ZoneId = ZoneId.systemDefault()
    ): InsightsResult {
        val today = dateOf(now, zone)
        val alerts = mutableListOf<Insight>()

        // R-01 first (it combines two metrics)
        lowActivityAndAppetite(entries, petName, today, zone)?.let { alerts += it }
        alerts += missedMedication(reminders, doneLogs, entries, petName, now, zone)

        // B-01 for each alertable metric
        val baselines = Metric.entries.map { m -> evaluateBaseline(dailySeries(entries, m, zone), m, today) }
        val activityAlert = baselines.any { it.metric == Metric.ACTIVITY_MIN && it.status == BaselineStatus.ALERT }
        for (b in baselines) {
            if (b.status != BaselineStatus.ALERT || !b.metric.alertable) continue
            if (b.metric == Metric.STEPS && activityAlert) continue // same underlying change as activity time
            val up = (b.deviationPct ?: 0.0) > 0
            val d = b.deviationPct ?: 0.0
            alerts += Insight(
                key = "B-01:${b.metric.name}",
                ruleId = "B-01",
                kind = InsightKind.ALERT,
                title = "${b.metric.label} is ${if (up) "higher" else "lower"} than usual",
                message = "$petName's ${b.metric.label.lowercase()} is ${fmt(abs(d))}% ${if (up) "higher" else "lower"} than their usual pattern. " +
                    "Consider mentioning it to your vet.",
                details = listOf(
                    "Usual value (median of the previous ${b.baselineDays.size} logged days): ${fmt(b.baseline!!)} ${b.metric.unit}",
                    "Recent value (median of the latest 3 logged days): ${fmt(b.recent!!)} ${b.metric.unit}",
                    "Deviation = (recent - usual) / usual = ${if (d >= 0) "+" else "-"}${fmt(abs(d))}%",
                    "Same direction on ${b.sameDirectionDays} of the latest 3 days",
                    "Valid logged days in the last 30 days: ${b.validValues}",
                    "Rule B-01: alert when the change is 30% or more and in the same direction on at least 2 of the latest 3 days."
                ),
                confidence = b.confidence
            )
        }

        alerts += listOfNotNull(scratching(entries, petName, now))

        val status = foodStatus(stock, entries, now, zone)
        foodInsight(stock, status, petName)?.let { alerts += it }

        // L-01: not enough data at all
        if (baselines.filter { it.metric.alertable }.all { it.status == BaselineStatus.INSUFFICIENT }) {
            val maxDays = baselines.maxOfOrNull { it.validValues } ?: 0
            alerts += Insight(
                key = "L-01",
                ruleId = "L-01",
                kind = InsightKind.LEARNING,
                title = "Still learning $petName's routine",
                message = "MioPet needs a few more days of logs before it can compare $petName with their own usual pattern.",
                details = listOf(
                    "Most days logged for any single measure so far: $maxDays",
                    "Needed: at least ${Thresholds.RECENT_COUNT + Thresholds.MIN_BASELINE_VALUES} logged days, with the usual-pattern days spread over at least 7 days.",
                    "Rule L-01: no alert is shown until there is enough data."
                )
            )
        }

        val patterns = findPatterns(entries, today, zone)
        return InsightsResult(alerts, patterns, baselines)
    }

    fun hiddenKeys(states: List<AlertState>, now: Long): Set<String> =
        states.filter { it.hiddenUntil > now }.map { it.key }.toSet()
}
