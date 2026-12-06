package com.x500x.cursimple.core.kernel.model

import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.Instant
import java.time.ZoneId

class MemoReminderTest {
    private val utc = ZoneId.of("UTC")

    @Test
    fun previousNotesLoadWithoutReminderSettings() {
        val note = Json.decodeFromString(MemoNote.serializer(), """{"id":"memo","dueAt":"2026-12-04T18:00"}""")
        assertEquals(emptyList<MemoReminder>(), note.reminders)
        assertEquals("2026-12-04T18:00", note.dueAt)
    }

    @Test
    fun datedAndDailyRulesUseTheNextDistinctOccurrence() {
        val note = MemoNote("memo", reminders = listOf(
            MemoReminder("2026-12-04T12:00"),
            MemoReminder("2026-12-06T18:00"),
            MemoReminder("2026-12-04T12:00", MemoReminderRepeat.Daily),
        ))
        val first = Instant.parse("2026-12-04T12:00:00Z")
        assertEquals(first, note.nextReminderAfter(first.minusMillis(1), utc))
        assertEquals(Instant.parse("2026-12-05T12:00:00Z"), note.nextReminderAfter(first, utc))
        assertEquals(
            Instant.parse("2026-12-06T18:00:00Z"),
            note.nextReminderAfter(Instant.parse("2026-12-06T13:00:00Z"), utc),
        )
        assertNull(note.copy(completed = true).nextReminderAfter(first.minusMillis(1), utc))
        assertNull(note.copy(reminders = note.reminders.take(2)).nextReminderAfter(Instant.parse("2026-12-07T00:00:00Z"), utc))
    }

    @Test
    fun weeklyKeepsItsStartingWeekdayAndMonthlyKeepsItsNominalDay() {
        val weekly = MemoReminder("2027-01-05T08:00", MemoReminderRepeat.Weekly)
        val monthly = MemoReminder("2027-01-31T08:00", MemoReminderRepeat.Monthly)
        assertEquals(
            Instant.parse("2027-01-05T08:00:00Z"),
            weekly.nextAfter(Instant.parse("2026-12-29T01:00:00Z"), utc),
        )
        assertEquals(
            Instant.parse("2027-01-12T08:00:00Z"),
            weekly.nextAfter(Instant.parse("2027-01-05T08:00:00Z"), utc),
        )
        val february = Instant.parse("2027-02-28T08:00:00Z")
        assertEquals(february, monthly.nextAfter(Instant.parse("2027-02-01T00:00:00Z"), utc))
        assertEquals(Instant.parse("2027-03-31T08:00:00Z"), monthly.nextAfter(february, utc))
    }

    @Test
    fun followsWallTimeAcrossDstAndDoesNotRepeatAnAmbiguousHour() {
        val newYork = ZoneId.of("America/New_York")
        val daily = MemoReminder("2026-03-07T02:30", MemoReminderRepeat.Daily)
        val gap = Instant.parse("2026-03-08T07:30:00Z")
        assertEquals(gap, daily.nextAfter(Instant.parse("2026-03-08T07:00:00Z"), newYork))
        assertEquals(Instant.parse("2026-03-09T06:30:00Z"), daily.nextAfter(gap, newYork))
        val overlap = MemoReminder("2026-11-01T01:30", MemoReminderRepeat.Daily)
        val first = Instant.parse("2026-11-01T05:30:00Z")
        assertEquals(first, overlap.nextAfter(first.minusMillis(1), newYork))
        assertEquals(Instant.parse("2026-11-02T06:30:00Z"), overlap.nextAfter(first, newYork))
    }
}
