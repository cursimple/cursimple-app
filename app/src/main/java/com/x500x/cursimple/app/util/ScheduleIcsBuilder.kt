package com.x500x.cursimple.app.util

import androidx.annotation.StringRes
import com.x500x.cursimple.core.kernel.model.CourseCategory
import com.x500x.cursimple.core.kernel.model.CourseItem
import com.x500x.cursimple.core.kernel.model.TemporaryScheduleOverride
import com.x500x.cursimple.core.kernel.model.TermSchedule
import com.x500x.cursimple.core.kernel.model.TermTimingProfile
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.zone.ZoneOffsetTransition
import kotlin.math.abs
import com.x500x.cursimple.core.kernel.model.HolidayCalendarSettings

/** Report excluded courses with localized [reason] resource IDs. */
data class IcsSkippedCourse(
    val title: String,
    val dayOfWeek: Int,
    val startNode: Int,
    val endNode: Int,
    @StringRes val reason: Int,
)

/**
 * [content] is valid iCalendar even when [failureReason] denotes missing configuration and no
 * events.
 */
data class IcsExportResult(
    val content: String,
    val eventCount: Int,
    val occurrenceCount: Int,
    val skipped: List<IcsSkippedCourse>,
    @StringRes val failureReason: Int?,
)

/** Pure RFC 5545 generation without Android Context or file IO. */
/** Inject localized export text rather than resolving Context in pure generation. */
data class IcsTextLabels(
    val exam: String,
    val teacherFormat: String,
    val nodesFormat: String,
    val slotFormat: String,
    val nodeSingleFormat: String,
    val nodeRangeFormat: String,
    val defaultCalendarName: String,
)

object ScheduleIcsBuilder {

    private const val PRODID = "-//x500x//CurSimple//CN"
    private const val UID_DOMAIN = "cursimple.x500x.com"
    private const val LINE_OCTET_LIMIT = 75

    private val BASIC_LOCAL: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss")
    private val BASIC_UTC: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss'Z'")

    fun build(
        termName: String?,
        termStartDate: LocalDate?,
        schedule: TermSchedule?,
        manualCourses: List<CourseItem>,
        timingProfile: TermTimingProfile?,
        overrides: List<TemporaryScheduleOverride>,
        zone: ZoneId,
        generatedAt: Instant,
        labels: IcsTextLabels,
        holidayCalendar: HolidayCalendarSettings = HolidayCalendarSettings.NONE,
        defaultWeekCount: Int = 20,
    ): IcsExportResult {
        val plan = planScheduleOccurrences(
            termStartDate = termStartDate,
            schedule = schedule,
            manualCourses = manualCourses,
            timingProfile = timingProfile,
            overrides = overrides,
            holidayCalendar = holidayCalendar,
            defaultWeekCount = defaultWeekCount,
            allowPartialFileExport = true,
        )
        if (plan.failureReason != null) {
            return IcsExportResult(
                content = emptyCalendar(termName, labels),
                eventCount = 0,
                occurrenceCount = 0,
                skipped = plan.skipped,
                failureReason = plan.failureReason,
            )
        }

        val stamp = BASIC_UTC.format(generatedAt.atZone(ZoneOffset.UTC))
        var eventCount = 0
        var occurrenceCount = 0
        val body = buildString {
            append(calendarHeaderLines(termName, zone, labels).joinToString("\r\n") { fold(it) })
            append("\r\n")
            if (plan.courses.isNotEmpty()) {
                val tzWindowStart = plan.courses.minOf { it.occurrences.first().date }
                val tzWindowEnd = plan.courses.maxOf { it.occurrences.last().date }
                append(buildVTimeZone(zone, tzWindowStart, tzWindowEnd).joinToString("\r\n") { fold(it) })
                append("\r\n")
            }
            for (group in plan.courses) {
                occurrenceCount += group.writeEvents(zone, stamp, labels) { event ->
                    append(event).append("\r\n")
                    eventCount++
                }
            }
            append("END:VCALENDAR\r\n")
        }

        return IcsExportResult(
            content = body,
            eventCount = eventCount,
            occurrenceCount = occurrenceCount,
            skipped = plan.skipped,
            failureReason = null,
        )
    }

    private inline fun PlannedCourse.writeEvents(zone: ZoneId, stamp: String, labels: IcsTextLabels, emit: (String) -> Unit): Int {
        var count = 0
        val baseUid = uidBase(course)

        val mainstream = occurrences.filterNot { it.displaced }
        if (mainstream.isNotEmpty()) {
            val first = mainstream.first()
            val last = mainstream.last()
            val present = mainstream.mapTo(hashSetOf()) { it.date }
            val gridSize = ((last.date.toEpochDay() - first.date.toEpochDay()) / 7).toInt() + 1
            val missing = mutableListOf<LocalDateTime>()
            for (week in 1 until gridSize) {
                val date = first.date.plusWeeks(week.toLong())
                if (date !in present) missing.add(date.atTime(first.start.toLocalTime()))
            }
            val rrule: String?
            val exdates: List<LocalDateTime>
            when {
                gridSize <= 1 -> {
                    rrule = null
                    exdates = emptyList()
                }
                missing.isEmpty() -> {
                    rrule = "RRULE:FREQ=WEEKLY;COUNT=$gridSize"
                    exdates = emptyList()
                }
                else -> {
                    val untilUtc = BASIC_UTC.format(last.start.atZone(zone).withZoneSameInstant(ZoneOffset.UTC))
                    rrule = "RRULE:FREQ=WEEKLY;UNTIL=$untilUtc"
                    exdates = missing
                }
            }
            emit(buildVEvent(zone, baseUid, first.start, first.end, stamp, rrule, exdates, labels))
            count += present.size
        }

        for (occ in occurrences) {
            if (!occ.displaced) continue
            val uid = "$baseUid-mk-${BASIC_LOCAL.format(occ.start).substringBefore('T')}"
            emit(buildVEvent(zone, uid, occ.start, occ.end, stamp, rrule = null, exdates = emptyList(), labels = labels))
            count += 1
        }
        return count
    }

    private fun PlannedCourse.buildVEvent(
        zone: ZoneId,
        uid: String,
        start: LocalDateTime,
        end: LocalDateTime,
        stamp: String,
        rrule: String?,
        exdates: List<LocalDateTime>,
        labels: IcsTextLabels,
    ): String {
        val tzid = zone.id
        val lines = mutableListOf<String>()
        lines.add("BEGIN:VEVENT")
        lines.add("UID:$uid@$UID_DOMAIN")
        lines.add("DTSTAMP:$stamp")
        lines.add("DTSTART;TZID=$tzid:${BASIC_LOCAL.format(start)}")
        lines.add("DTEND;TZID=$tzid:${BASIC_LOCAL.format(end)}")
        if (rrule != null) lines.add(rrule)
        if (exdates.isNotEmpty()) {
            val joined = exdates.joinToString(",") { BASIC_LOCAL.format(it) }
            lines.add("EXDATE;TZID=$tzid:$joined")
        }
        lines.add("SUMMARY:${escapeText(course.title)}")
        if (course.location.isNotBlank()) lines.add("LOCATION:${escapeText(course.location)}")
        val description = buildDescription(labels)
        if (description.isNotBlank()) lines.add("DESCRIPTION:${escapeText(description)}")
        lines.add("END:VEVENT")
        return lines.joinToString("\r\n") { fold(it) }
    }

    private fun PlannedCourse.buildDescription(labels: IcsTextLabels): String {
        val parts = mutableListOf<String>()
        if (course.category == CourseCategory.Exam) parts.add(labels.exam)
        if (course.teacher.isNotBlank()) parts.add(labels.teacherFormat.format(course.teacher))
        parts.add(labels.nodesFormat.format(nodeLabel(labels, course.time.startNode, course.time.endNode)))
        slotLabel?.let { parts.add(labels.slotFormat.format(it)) }
        return parts.joinToString("\n")
    }

    private fun nodeLabel(labels: IcsTextLabels, startNode: Int, endNode: Int): String =
        if (startNode == endNode) {
            labels.nodeSingleFormat.format(startNode)
        } else {
            labels.nodeRangeFormat.format(startNode, endNode)
        }

    private fun uidBase(course: CourseItem): String =
        "${sanitizeUid(course.id)}-w${course.time.dayOfWeek}-n${course.time.startNode}-${course.time.endNode}"

    private fun sanitizeUid(raw: String): String = buildString(raw.length) {
        for (ch in raw) append(if (ch.isLetterOrDigit() || ch == '-' || ch == '_') ch else '_')
    }

    private fun calendarHeaderLines(termName: String?, zone: ZoneId, labels: IcsTextLabels): List<String> {
        val lines = mutableListOf(
            "BEGIN:VCALENDAR",
            "VERSION:2.0",
            "PRODID:$PRODID",
            "CALSCALE:GREGORIAN",
            "METHOD:PUBLISH",
            "X-WR-TIMEZONE:${zone.id}",
        )
        val calName = termName?.takeIf { it.isNotBlank() } ?: labels.defaultCalendarName
        lines.add("X-WR-CALNAME:${escapeText(calName)}")
        return lines
    }

    private fun emptyCalendar(termName: String?, labels: IcsTextLabels): String {
        val lines = mutableListOf(
            "BEGIN:VCALENDAR",
            "VERSION:2.0",
            "PRODID:$PRODID",
            "CALSCALE:GREGORIAN",
            "METHOD:PUBLISH",
        )
        val calName = termName?.takeIf { it.isNotBlank() } ?: labels.defaultCalendarName
        lines.add("X-WR-CALNAME:${escapeText(calName)}")
        lines.add("END:VCALENDAR")
        return lines.joinToString("\r\n") { fold(it) } + "\r\n"
    }

    /**
     * Generate real zone transitions across [windowStart]..[windowEnd], including STANDARD and
     * DAYLIGHT where applicable.
     */
    private fun buildVTimeZone(zone: ZoneId, windowStart: LocalDate, windowEnd: LocalDate): List<String> {
        val rules = zone.rules
        val startInstant = windowStart.atStartOfDay(zone).toInstant().minusSeconds(1)
        val endInstant = windowEnd.plusDays(1).atStartOfDay(zone).toInstant()
        val initialOffset = rules.getOffset(startInstant)

        val transitions = mutableListOf<ZoneOffsetTransition>()
        var next = rules.nextTransition(startInstant)
        while (next != null && !next.instant.isAfter(endInstant)) {
            transitions.add(next)
            next = rules.nextTransition(next.instant)
        }

        val lines = mutableListOf("BEGIN:VTIMEZONE", "TZID:${zone.id}")
        val initialDaylight = rules.getDaylightSavings(startInstant).toMillis() != 0L
        lines.addAll(
            observanceLines(
                daylight = initialDaylight,
                dtStart = LocalDateTime.of(1970, 1, 1, 0, 0, 0),
                offsetFrom = initialOffset,
                offsetTo = initialOffset,
            ),
        )
        for (transition in transitions) {
            val instantAfter = transition.instant.plusSeconds(1)
            val daylight = rules.getDaylightSavings(instantAfter).toMillis() != 0L
            lines.addAll(
                observanceLines(
                    daylight = daylight,
                    dtStart = transition.dateTimeBefore,
                    offsetFrom = transition.offsetBefore,
                    offsetTo = transition.offsetAfter,
                ),
            )
        }
        lines.add("END:VTIMEZONE")
        return lines
    }

    private fun observanceLines(
        daylight: Boolean,
        dtStart: LocalDateTime,
        offsetFrom: ZoneOffset,
        offsetTo: ZoneOffset,
    ): List<String> {
        val tag = if (daylight) "DAYLIGHT" else "STANDARD"
        return listOf(
            "BEGIN:$tag",
            "DTSTART:${BASIC_LOCAL.format(dtStart)}",
            "TZOFFSETFROM:${formatOffset(offsetFrom)}",
            "TZOFFSETTO:${formatOffset(offsetTo)}",
            "TZNAME:${offsetName(offsetTo)}",
            "END:$tag",
        )
    }

    private fun formatOffset(offset: ZoneOffset): String {
        val total = offset.totalSeconds
        val sign = if (total < 0) "-" else "+"
        val absSeconds = abs(total)
        val hours = absSeconds / 3600
        val minutes = (absSeconds % 3600) / 60
        val seconds = absSeconds % 60
        return if (seconds == 0) {
            "%s%02d%02d".format(sign, hours, minutes)
        } else {
            "%s%02d%02d%02d".format(sign, hours, minutes, seconds)
        }
    }

    private fun offsetName(offset: ZoneOffset): String =
        if (offset.totalSeconds == 0) "GMT" else "GMT${offset.id}"

    internal fun escapeText(value: String): String {
        if (value.none { it == '\\' || it == ';' || it == ',' || it == '\r' || it == '\n' }) return value
        val builder = StringBuilder(value.length + 8)
        var i = 0
        while (i < value.length) {
            when (val ch = value[i]) {
                '\\' -> builder.append("\\\\")
                ';' -> builder.append("\\;")
                ',' -> builder.append("\\,")
                '\n' -> builder.append("\\n")
                '\r' -> {
                    builder.append("\\n")
                    if (i + 1 < value.length && value[i + 1] == '\n') i++
                }
                else -> builder.append(ch)
            }
            i++
        }
        return builder.toString()
    }

    /**
     * Fold at 75 UTF-8 bytes without splitting characters; continuation lines start with one
     * space.
     */
    internal fun fold(line: String): String {
        if (line.length <= LINE_OCTET_LIMIT / 3) return line
        var builder: StringBuilder? = null
        var segment = 0
        var lineOctets = 0
        var index = 0
        while (index < line.length) {
            val codePoint = line.codePointAt(index)
            val octets = when {
                codePoint < 0x80 || codePoint in 0xd800..0xdfff -> 1
                codePoint < 0x800 -> 2
                codePoint < 0x10000 -> 3
                else -> 4
            }
            if (lineOctets + octets > LINE_OCTET_LIMIT) {
                if (builder == null) builder = StringBuilder(line.length + 8)
                builder.append(line, segment, index).append("\r\n ")
                segment = index
                lineOctets = 1
            }
            lineOctets += octets
            index += Character.charCount(codePoint)
        }
        return builder?.append(line, segment, line.length)?.toString() ?: line
    }
}
