package com.miopet.app.ui

import androidx.compose.ui.graphics.Color
import com.miopet.app.core.Entry
import com.miopet.app.core.EntryType
import com.miopet.app.core.F
import com.miopet.app.core.ReminderType
import com.miopet.app.core.fmt
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

val zoneId: ZoneId get() = ZoneId.systemDefault()

fun EntryType.emoji(): String = when (this) {
    EntryType.ACTIVITY -> "🏃"
    EntryType.FEEDING -> "🥣"
    EntryType.WATER -> "💧"
    EntryType.HEALTH -> "❤️"
    EntryType.BEHAVIOUR -> "😊"
    EntryType.MEDICATION -> "💊"
    EntryType.NOTE -> "📝"
}

fun EntryType.tint(): Color = when (this) {
    EntryType.ACTIVITY -> MioColors.MintCard
    EntryType.FEEDING -> MioColors.Yellow
    EntryType.WATER -> MioColors.Blue
    EntryType.HEALTH -> MioColors.Pink
    EntryType.BEHAVIOUR -> MioColors.Purple
    EntryType.MEDICATION -> MioColors.Blue
    EntryType.NOTE -> MioColors.Line
}

fun ReminderType.emoji(): String = when (this) {
    ReminderType.FEEDING -> "🥣"
    ReminderType.MEDICATION -> "💊"
    ReminderType.WALK -> "🐾"
    ReminderType.GROOMING -> "✂️"
    ReminderType.VET -> "🩺"
}

fun entryTitle(e: Entry): String = when (e.type) {
    EntryType.ACTIVITY -> "Activity - " + (e.str(F.ACTIVITY_TYPE) ?: "Activity")
    EntryType.FEEDING -> "Feeding - " + (e.str(F.MEAL) ?: "Meal")
    EntryType.WATER -> "Water Intake"
    EntryType.HEALTH -> "Health check"
    EntryType.BEHAVIOUR -> "Behaviour - " + (e.str(F.BEHAVIOUR) ?: "Other")
    EntryType.MEDICATION -> "Medication - " + (e.str(F.MED_NAME) ?: "Medicine")
    EntryType.NOTE -> "Note"
}

fun entryValue(e: Entry): String = when (e.type) {
    EntryType.ACTIVITY -> listOfNotNull(
        e.num(F.MINUTES)?.let { "${fmt(it)} min" },
        e.num(F.STEPS)?.let { "${fmt(it)} steps" }
    ).joinToString(" | ")
    EntryType.FEEDING -> e.num(F.GRAMS)?.let { "${fmt(it)} g" } ?: ""
    EntryType.WATER -> e.num(F.ML)?.let { "${fmt(it)} ml" } ?: ""
    EntryType.HEALTH -> listOfNotNull(
        e.num(F.WEIGHT)?.let { "Weight ${fmt(it)} kg" },
        e.num(F.APPETITE)?.let { "Appetite ${fmt(it)}/5" },
        e.num(F.ENERGY)?.let { "Energy ${fmt(it)}/5" },
        e.str(F.BODY_CONDITION)?.let { "Body: $it" },
        e.str(F.STOOL)?.let { "Stool: $it" },
        if (e.bool(F.VOMITING) == true) "Vomiting" else null
    ).joinToString(" | ")
    EntryType.BEHAVIOUR -> ""
    EntryType.MEDICATION -> if (e.bool(F.TAKEN) == false) "Not taken" else "Taken"
    EntryType.NOTE -> e.str(F.TEXT) ?: ""
}

fun timeShort(ts: Long): String =
    DateTimeFormatter.ofPattern("h:mm a", Locale.US).format(Instant.ofEpochMilli(ts).atZone(zoneId))

fun dateTimeShort(ts: Long, now: Long = System.currentTimeMillis()): String {
    val d = Instant.ofEpochMilli(ts).atZone(zoneId)
    val today = Instant.ofEpochMilli(now).atZone(zoneId).toLocalDate()
    val day = when (d.toLocalDate()) {
        today -> "Today"
        today.minusDays(1) -> "Yesterday"
        else -> DateTimeFormatter.ofPattern("d MMM", Locale.US).format(d)
    }
    return "$day, " + timeShort(ts)
}

fun greeting(hour: Int): String = when {
    hour < 12 -> "Good morning"
    hour < 17 -> "Good afternoon"
    else -> "Good evening"
}

fun todayDate(): LocalDate = LocalDate.now(zoneId)

fun dayLabel(d: LocalDate): String = d.dayOfWeek.getDisplayName(java.time.format.TextStyle.SHORT, Locale.US)

val quotes = listOf(
    "A healthy pet is a happy companion.",
    "Small daily notes make big differences.",
    "Know your pet's normal, notice the change.",
    "Consistent care is the best care."
)
