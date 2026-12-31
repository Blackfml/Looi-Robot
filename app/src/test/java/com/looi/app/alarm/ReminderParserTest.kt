package com.looi.app.alarm

import com.looi.app.model.Reminder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone

class ReminderParserTest {
    private val ny = TimeZone.getTimeZone("America/New_York")

    private fun at(zone: TimeZone, year: Int, month: Int, day: Int, hour: Int, minute: Int): Long =
        Calendar.getInstance(zone).apply {
            clear()
            set(year, month - 1, day, hour, minute, 0)
        }.timeInMillis

    @Test fun dailyOccurrenceKeepsWallClockAcrossSpringForward() {
        val trigger = at(ny, 2024, 3, 9, 8, 0)
        assertEquals(
            at(ny, 2024, 3, 10, 8, 0),
            ReminderParser.nextDailyOccurrence(trigger, at(ny, 2024, 3, 10, 7, 30), ny)
        )
        assertEquals(
            at(ny, 2024, 3, 11, 8, 0),
            ReminderParser.nextDailyOccurrence(trigger, at(ny, 2024, 3, 10, 9, 0), ny)
        )
    }

    @Test fun dailyOccurrenceKeepsWallClockAcrossFallBack() {
        val trigger = at(ny, 2024, 11, 2, 8, 0)
        assertEquals(
            at(ny, 2024, 11, 3, 8, 0),
            ReminderParser.nextDailyOccurrence(trigger, at(ny, 2024, 11, 3, 7, 30), ny)
        )
        assertEquals(
            at(ny, 2024, 11, 4, 8, 0),
            ReminderParser.nextDailyOccurrence(trigger, at(ny, 2024, 11, 3, 9, 0), ny)
        )
    }

    @Test fun dailyOccurrenceKeepsFutureTriggerAndLocalTime() {
        val future = at(ny, 2026, 12, 30, 8, 15)
        assertEquals(future, ReminderParser.nextDailyOccurrence(future, future - 1, ny))

        val trigger = at(ny, 2026, 12, 28, 8, 15)
        val next = ReminderParser.nextDailyOccurrence(trigger, at(ny, 2026, 12, 29, 8, 15), ny)
        val fields = Calendar.getInstance(ny).apply { timeInMillis = next }
        assertEquals(2026, fields.get(Calendar.YEAR))
        assertEquals(Calendar.DECEMBER, fields.get(Calendar.MONTH))
        assertEquals(30, fields.get(Calendar.DAY_OF_MONTH))
        assertEquals(8, fields.get(Calendar.HOUR_OF_DAY))
        assertEquals(15, fields.get(Calendar.MINUTE))
    }

    @Test fun rejectsInvalidCalendarDates() {
        val now = at(ny, 2026, 1, 15, 12, 0)
        assertNull(ReminderParser.parseWhen("31/02 às 10:00", now, ny))
        assertNull(ReminderParser.parseWhen("29/02/2025 às 10:00", now, ny))
        assertNull(ReminderParser.parseWhen("13/13 às 10:00", now, ny))
        assertNull(ReminderParser.parseWhen("32/01 às 10:00", now, ny))
        assertEquals(at(ny, 2024, 2, 29, 10, 0), ReminderParser.parseWhen("29/02/2024 às 10:00", now, ny))
    }

    @Test fun dateWithoutYearRollsForwardAndRejectsInvalidLeapRoll() {
        assertEquals(
            at(ny, 2026, 12, 25, 9, 30),
            ReminderParser.parseWhen("25/12 às 09:30", at(ny, 2026, 12, 20, 12, 0), ny)
        )
        assertEquals(
            at(ny, 2027, 12, 25, 9, 0),
            ReminderParser.parseWhen("25/12 às 09:00", at(ny, 2026, 12, 25, 10, 0), ny)
        )
        assertNull(ReminderParser.parseWhen("29/02 às 10:00", at(ny, 2024, 3, 1, 12, 0), ny))
    }

    @Test fun nextTriggerRespectsCompletionRepeatAndBoundary() {
        val trigger = at(ny, 2024, 3, 9, 8, 0)
        val base = Reminder(id = 7L, title = "Remédio", triggerAtMillis = trigger)
        assertNull(ReminderParser.nextTrigger(base.copy(completed = true), trigger - 1, ny))
        assertNull(ReminderParser.nextTrigger(base, trigger, ny))
        assertEquals(trigger, ReminderParser.nextTrigger(base, trigger - 1, ny))
        assertEquals(
            at(ny, 2024, 3, 10, 8, 0),
            ReminderParser.nextTrigger(base.copy(repeatDaily = true), at(ny, 2024, 3, 10, 7, 30), ny)
        )
    }

    @Test fun parseNaturalExtractsTitleAndTomorrowTime() {
        val now = Calendar.getInstance(Locale.ROOT).apply { clear(); set(2026, Calendar.JANUARY, 15, 12, 0, 0) }.timeInMillis
        val parsed = ReminderParser.parseNatural("me lembra de pagar conta amanhã às 10:00", now)
        val expected = Calendar.getInstance(Locale.ROOT).apply { clear(); set(2026, Calendar.JANUARY, 16, 10, 0, 0) }.timeInMillis
        assertEquals("pagar conta", parsed?.title)
        assertEquals(expected, parsed?.triggerAtMillis)
    }
}
