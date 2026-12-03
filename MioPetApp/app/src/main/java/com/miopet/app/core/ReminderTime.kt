package com.miopet.app.core

import java.time.ZoneId

/** Computes when a reminder should fire next. Pure Kotlin so it can be unit-tested. */
object ReminderTime {

    /** Epoch millis of the next time [r] should fire strictly after [now], or null if it never will again. */
    fun nextTrigger(r: Reminder, now: Long, zone: ZoneId): Long? {
        val today = dateOf(now, zone)
        fun at(d: java.time.LocalDate): Long = d.atTime(r.hour, r.minute).atZone(zone).toInstant().toEpochMilli()
        return when (r.repeat) {
            Repeat.ONCE -> {
                val d = r.onceDate?.let { dateOf(it, zone) } ?: return null
                at(d).takeIf { it > now }
            }
            Repeat.DAILY -> listOf(today, today.plusDays(1)).map { at(it) }.firstOrNull { it > now }
            Repeat.WEEKLY -> {
                if (r.weekdays.isEmpty()) return null
                (0..7).map { today.plusDays(it.toLong()) }
                    .filter { it.dayOfWeek.value in r.weekdays }
                    .map { at(it) }
                    .firstOrNull { it > now }
            }
        }
    }

    fun timeText(hour: Int, minute: Int): String {
        val h12 = when {
            hour == 0 -> 12
            hour > 12 -> hour - 12
            else -> hour
        }
        return String.format(java.util.Locale.US, "%d:%02d %s", h12, minute, if (hour < 12) "AM" else "PM")
    }

    fun repeatText(r: Reminder): String = when (r.repeat) {
        Repeat.ONCE -> "Once"
        Repeat.DAILY -> "Daily"
        Repeat.WEEKLY -> {
            val names = listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")
            "Weekly: " + r.weekdays.sorted().joinToString(", ") { names[it - 1] }
        }
    }
}
