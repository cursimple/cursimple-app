package com.x500x.cursimple.app.util

import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

/** Null [rrule] means one occurrence; [durationMinutes] determines recurring end times. */
data class CalendarEventDraft(
    val uid: String = "",
    val title: String,
    val description: String,
    val location: String,
    val start: LocalDateTime,
    val durationMinutes: Long,
    val rrule: String?,
    val exdatesUtc: List<String>,
)

private val UTC_BASIC: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss'Z'")

/**
 * Compress regular classes into recurrence rules with exclusions; moved occurrences remain
 * separate.
 */
fun PlannedCourse.toCalendarDrafts(zone: ZoneId, description: String): List<CalendarEventDraft> {
    val drafts = mutableListOf<CalendarEventDraft>()
    val courseId = course.id.ifBlank { "${course.title.hashCode()}_${course.time.dayOfWeek}_${course.time.startNode}" }
    val mainstream = occurrences.filterNot { it.displaced }.sortedBy { it.date }
    if (mainstream.isNotEmpty()) {
        val first = mainstream.first()
        val last = mainstream.last()
        val present = mainstream.mapTo(hashSetOf()) { it.date }
        val gridSize = ((last.date.toEpochDay() - first.date.toEpochDay()) / 7).toInt() + 1
        val exdates = buildList {
            for (week in 1 until gridSize) {
                val date = first.date.plusWeeks(week.toLong())
                if (date !in present) add(date.atTime(first.start.toLocalTime()).toUtcBasic(zone))
            }
        }
        val rrule = when {
            gridSize <= 1 -> null
            exdates.isEmpty() -> "FREQ=WEEKLY;COUNT=$gridSize"
            else -> "FREQ=WEEKLY;UNTIL=${last.start.toUtcBasic(zone)}"
        }
        drafts.add(
            CalendarEventDraft(
                uid = "cursimple:course:$courseId:regular",
                title = course.title,
                description = description,
                location = course.location,
                start = first.start,
                durationMinutes = java.time.Duration.between(first.start, first.end).toMinutes(),
                rrule = rrule,
                exdatesUtc = exdates,
            ),
        )
    }

    occurrences.filter { it.displaced }.sortedBy { it.date }.forEach { occurrence ->
        drafts.add(
            CalendarEventDraft(
                uid = "cursimple:course:$courseId:displaced:${occurrence.date}:${occurrence.start.toLocalTime()}",
                title = course.title,
                description = description,
                location = course.location,
                start = occurrence.start,
                durationMinutes = java.time.Duration.between(occurrence.start, occurrence.end).toMinutes(),
                rrule = null,
                exdatesUtc = emptyList(),
            ),
        )
    }
    return drafts
}

/** Count expanded occurrences rather than recurring event rows. */
fun PlannedCourse.occurrenceCount(): Int = occurrences.size

private fun LocalDateTime.toUtcBasic(zone: ZoneId): String =
    UTC_BASIC.format(atZone(zone).withZoneSameInstant(ZoneOffset.UTC))
