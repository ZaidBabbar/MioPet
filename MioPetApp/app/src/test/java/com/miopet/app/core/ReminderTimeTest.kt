package com.miopet.app.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

class ReminderTimeTest {
    private val zone = ZoneId.of("Asia/Kuala_Lumpur")
    private fun ms(y: Int, mo: Int, d: Int, h: Int, mi: Int) =
        LocalDateTime.of(y, mo, d, h, mi).atZone(zone).toInstant().toEpochMilli()

    @Test fun dailyLaterToday() {
        val r = Reminder(hour = 20, minute = 0, repeat = Repeat.DAILY)
        assertEquals(ms(2026, 11, 14, 20, 0), ReminderTime.nextTrigger(r, ms(2026, 11, 14, 14, 0), zone))
    }

    @Test fun dailyAlreadyPassedGoesToTomorrow() {
        val r = Reminder(hour = 8, minute = 0, repeat = Repeat.DAILY)
        assertEquals(ms(2026, 11, 15, 8, 0), ReminderTime.nextTrigger(r, ms(2026, 11, 14, 14, 0), zone))
        // exactly at the time counts as passed
        assertEquals(ms(2026, 11, 15, 8, 0), ReminderTime.nextTrigger(r, ms(2026, 11, 14, 8, 0), zone))
    }

    @Test fun weeklyPicksNextSelectedDay() {
        // 2026-11-14 is a Saturday (6). Monday = 1.
        val r = Reminder(hour = 9, minute = 30, repeat = Repeat.WEEKLY, weekdays = setOf(1, 3))
        assertEquals(ms(2026, 11, 16, 9, 30), ReminderTime.nextTrigger(r, ms(2026, 11, 14, 14, 0), zone))
        val sat = Reminder(hour = 18, minute = 0, repeat = Repeat.WEEKLY, weekdays = setOf(6))
        assertEquals(ms(2026, 11, 14, 18, 0), ReminderTime.nextTrigger(sat, ms(2026, 11, 14, 14, 0), zone))
        assertEquals(ms(2026, 11, 21, 18, 0), ReminderTime.nextTrigger(sat, ms(2026, 11, 14, 19, 0), zone))
        assertNull(ReminderTime.nextTrigger(Reminder(repeat = Repeat.WEEKLY), 0L, zone))
    }

    @Test fun onceOnlyInFuture() {
        val day = LocalDate.of(2026, 11, 14).atStartOfDay(zone).toInstant().toEpochMilli()
        val r = Reminder(hour = 20, minute = 0, repeat = Repeat.ONCE, onceDate = day)
        assertEquals(ms(2026, 11, 14, 20, 0), ReminderTime.nextTrigger(r, ms(2026, 11, 14, 14, 0), zone))
        assertNull(ReminderTime.nextTrigger(r, ms(2026, 11, 14, 21, 0), zone))
    }

    @Test fun timeText() {
        assertEquals("8:00 PM", ReminderTime.timeText(20, 0))
        assertEquals("12:05 AM", ReminderTime.timeText(0, 5))
        assertEquals("12:30 PM", ReminderTime.timeText(12, 30))
    }
}
