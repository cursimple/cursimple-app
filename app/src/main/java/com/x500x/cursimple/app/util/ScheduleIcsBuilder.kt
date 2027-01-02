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
            appendHeader(termName, zone, labels)
            if (plan.courses.isNotEmpty()) {
                val tzWindowStart = plan.courses.minOf { it.occurrences.first().date }
                val tzWindowEnd = plan.courses.maxOf { it.occurrences.last().date }
                appendVTimeZone(zone, tzWindowStart, tzWindowEnd)
            }
            for (group in plan.courses) {
                occurrenceCount += group.writeEvents(this, zone, stamp, labels) { eventCount++ }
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

    private inline fun PlannedCourse.writeEvents(
        out: StringBuilder,
        zone: ZoneId,
        stamp: String,
        labels: IcsTextLabels,
        onEvent: () -> Unit,
    ): Int {
        var count = 0
        val baseUid = uidBase(course)
        val description = buildDescription(labels)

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
            appendVEvent(out, zone, baseUid, first.start, first.end, stamp, rrule, exdates, description)
            onEvent()
            count += present.size
        }

        for (occ in occurrences) {
            if (!occ.displaced) continue
            val uid = "$baseUid-mk-${BASIC_LOCAL.format(occ.start).substringBefore('T')}"
            appendVEvent(out, zone, uid, occ.start, occ.end, stamp, rrule = null, exdates = emptyList(), description = description)
            onEvent()
            count += 1
        }
        return count
    }

    private fun PlannedCourse.appendVEvent(
        out: StringBuilder,
        zone: ZoneId,
        uid: String,
        start: LocalDateTime,
        end: LocalDateTime,
        stamp: String,
        rrule: String?,
        exdates: List<LocalDateTime>,
        description: String,
    ) {
        val tzid = zone.id
        out.appendFolded("BEGIN:VEVENT")
        out.appendFolded("UID:$uid@$UID_DOMAIN")
        out.appendFolded("DTSTAMP:$stamp")
        out.appendFolded("DTSTART;TZID=$tzid:${BASIC_LOCAL.format(start)}")
        out.appendFolded("DTEND;TZID=$tzid:${BASIC_LOCAL.format(end)}")
        if (rrule != null) out.appendFolded(rrule)
        if (exdates.isNotEmpty()) {
            val joined = exdates.joinToString(",") { BASIC_LOCAL.format(it) }
            out.appendFolded("EXDATE;TZID=$tzid:$joined")
        }
        out.appendFolded("SUMMARY:${escapeText(course.title)}")
        if (course.location.isNotBlank()) out.appendFolded("LOCATION:${escapeText(course.location)}")
        if (description.isNotBlank()) out.appendFolded("DESCRIPTION:${escapeText(description)}")
        out.appendFolded("END:VEVENT")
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

    private fun StringBuilder.appendFolded(line: String) {
        append(fold(line)).append("\r\n")
    }

    private fun StringBuilder.appendHeader(termName: String?, zone: ZoneId?, labels: IcsTextLabels) {
        appendFolded("BEGIN:VCALENDAR")
        appendFolded("VERSION:2.0")
        appendFolded("PRODID:$PRODID")
        appendFolded("CALSCALE:GREGORIAN")
        appendFolded("METHOD:PUBLISH")
        if (zone != null) appendFolded("X-WR-TIMEZONE:${zone.id}")
        val calName = termName?.takeIf { it.isNotBlank() } ?: labels.defaultCalendarName
        appendFolded("X-WR-CALNAME:${escapeText(calName)}")
    }

    private fun emptyCalendar(termName: String?, labels: IcsTextLabels): String = buildString {
        appendHeader(termName, zone = null, labels = labels)
        appendFolded("END:VCALENDAR")
    }

    /**
     * Generate real zone transitions across [windowStart]..[windowEnd], including STANDARD and
     * DAYLIGHT where applicable.
     */
    private fun StringBuilder.appendVTimeZone(zone: ZoneId, windowStart: LocalDate, windowEnd: LocalDate) {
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

        appendFolded("BEGIN:VTIMEZONE")
        appendFolded("TZID:${zone.id}")
        val initialDaylight = rules.getDaylightSavings(startInstant).toMillis() != 0L
        appendObservance(initialDaylight, LocalDateTime.of(1970, 1, 1, 0, 0, 0), initialOffset, initialOffset)
        for (transition in transitions) {
            val instantAfter = transition.instant.plusSeconds(1)
            val daylight = rules.getDaylightSavings(instantAfter).toMillis() != 0L
            appendObservance(daylight, transition.dateTimeBefore, transition.offsetBefore, transition.offsetAfter)
        }
        appendFolded("END:VTIMEZONE")
    }

    private fun StringBuilder.appendObservance(
        daylight: Boolean,
        dtStart: LocalDateTime,
        offsetFrom: ZoneOffset,
        offsetTo: ZoneOffset,
    ) {
        val tag = if (daylight) "DAYLIGHT" else "STANDARD"
        appendFolded("BEGIN:$tag")
        appendFolded("DTSTART:${BASIC_LOCAL.format(dtStart)}")
        appendFolded("TZOFFSETFROM:${formatOffset(offsetFrom)}")
        appendFolded("TZOFFSETTO:${formatOffset(offsetTo)}")
        appendFolded("TZNAME:${offsetName(offsetTo)}")
        appendFolded("END:$tag")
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
