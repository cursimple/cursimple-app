package com.x500x.cursimple.app.notice

import com.x500x.cursimple.core.kernel.model.ClassSlotTime
import com.x500x.cursimple.core.kernel.model.CourseItem
import com.x500x.cursimple.core.kernel.model.HolidayCalendarSettings
import com.x500x.cursimple.core.kernel.model.ScheduledCourseOccurrence
import com.x500x.cursimple.core.kernel.model.TemporaryScheduleOverride
import com.x500x.cursimple.core.kernel.model.TermTimingProfile
import com.x500x.cursimple.core.kernel.model.endLocalTimeOrNull
import com.x500x.cursimple.core.kernel.model.locationForWeek
import com.x500x.cursimple.core.kernel.model.scheduledCourseOccurrencesOn
import com.x500x.cursimple.core.kernel.model.slotsCovering
import com.x500x.cursimple.core.kernel.model.startLocalTimeOrNull
import com.x500x.cursimple.core.kernel.model.titleForWeek
import com.x500x.cursimple.core.kernel.time.BeijingTime
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZonedDateTime

data class UpcomingClass(
    val course: CourseItem,
    val startAt: LocalDateTime,
    val endAt: LocalDateTime,
    val weekNumber: Int?,
    val slots: List<IndexedValue<ClassSlotTime>> = emptyList(),
)

internal data class ClassNoticePlan(val due: UpcomingClass?, val next: UpcomingClass?)

internal fun classNoticeMinutesUntil(startAtMillis: Long, nowMillis: Long): Int {
    if (startAtMillis <= nowMillis) return 0
    return ((startAtMillis - nowMillis - 1) / 60_000L + 1).toInt()
}

/** Bound next-course search to a short horizon even for empty or holiday-only schedules. */
object ClassNoticePlanner {

    private const val LOOKAHEAD_DAYS = 14

    fun nextClass(
        now: LocalDateTime,
        allCourses: List<CourseItem>,
        timingProfile: TermTimingProfile?,
        termStartDate: LocalDate?,
        overrides: List<TemporaryScheduleOverride>,
        holidayCalendar: HolidayCalendarSettings,
        advanceMinutes: Int = 0,
        lookaheadDays: Int = LOOKAHEAD_DAYS,
        zone: ZoneId = BeijingTime.zone,
    ): UpcomingClass? = plan(
        now.atZone(zone), allCourses, timingProfile, termStartDate,
        overrides, holidayCalendar, advanceMinutes, lookaheadDays,
    ).next

    internal fun plan(
        now: ZonedDateTime,
        allCourses: List<CourseItem>,
        timingProfile: TermTimingProfile?,
        termStartDate: LocalDate?,
        overrides: List<TemporaryScheduleOverride>,
        holidayCalendar: HolidayCalendarSettings,
        advanceMinutes: Int,
        lookaheadDays: Int = LOOKAHEAD_DAYS,
    ): ClassNoticePlan {
        val hasSlots = !timingProfile?.slotTimes.isNullOrEmpty()
        if (allCourses.none { course ->
                !course.hidden && !course.reminderOnly &&
                    (hasSlots || (course.reminderStartTime != null && course.reminderEndTime != null))
            }) {
            return ClassNoticePlan(null, null)
        }
        val threshold = now.plusMinutes(advanceMinutes.toLong())
        var due: UpcomingClass? = null
        for (offset in 0..lookaheadDays) {
            val date = now.toLocalDate().plusDays(offset.toLong())
            val occurrences = scheduledCourseOccurrencesOn(date, allCourses, timingProfile, termStartDate, overrides, holidayCalendar)
            for (occurrence in occurrences) {
                val start = date.atTime(occurrence.start ?: continue).atZone(now.zone)
                if (!start.isAfter(now)) continue
                val upcoming = occurrence.upcoming(timingProfile) ?: continue
                if (start.isAfter(threshold)) return ClassNoticePlan(due, upcoming)
                if (due?.startAt != upcoming.startAt) due = upcoming
            }
        }
        return ClassNoticePlan(due, null)
    }

    fun classesOnDate(
        date: LocalDate,
        allCourses: List<CourseItem>,
        timingProfile: TermTimingProfile?,
        termStartDate: LocalDate?,
        overrides: List<TemporaryScheduleOverride>,
        holidayCalendar: HolidayCalendarSettings,
    ): List<UpcomingClass> {
        return scheduledCourseOccurrencesOn(date, allCourses, timingProfile, termStartDate, overrides, holidayCalendar)
            .mapNotNull { it.upcoming(timingProfile) }
    }

    private fun ScheduledCourseOccurrence.upcoming(profile: TermTimingProfile?): UpcomingClass? {
        val startTime = start ?: return null
        val endTime = end ?: return null
        val slots = profile?.slotsCovering(course.time.startNode, course.time.endNode).orEmpty()
        val single = slots.singleOrNull()?.value
        val matches = single == null || (single.startLocalTimeOrNull() == startTime && single.endLocalTimeOrNull() == endTime)
        return UpcomingClass(course, date.atTime(startTime), date.atTime(endTime), sourceWeek, if (matches) slots else emptyList())
    }

    fun nextExam(
        now: LocalDateTime,
        allCourses: List<CourseItem>,
        timingProfile: TermTimingProfile?,
        termStartDate: LocalDate?,
        overrides: List<TemporaryScheduleOverride>,
        holidayCalendar: HolidayCalendarSettings,
        advanceMinutes: Int = 45,
        lookaheadDays: Int = LOOKAHEAD_DAYS,
        zone: ZoneId = BeijingTime.zone,
    ): UpcomingClass? {
        val exams = allCourses.filter { it.category == com.x500x.cursimple.core.kernel.model.CourseCategory.Exam }
        return nextClass(now, exams, timingProfile, termStartDate, overrides, holidayCalendar, advanceMinutes, lookaheadDays, zone)
    }

    fun nextTransit(
        now: LocalDateTime,
        allCourses: List<CourseItem>,
        timingProfile: TermTimingProfile?,
        termStartDate: LocalDate?,
        overrides: List<TemporaryScheduleOverride>,
        holidayCalendar: HolidayCalendarSettings,
        lookaheadDays: Int = 2,
    ): TransitEvent? {
        for (offset in 0..lookaheadDays) {
            val date = now.toLocalDate().plusDays(offset.toLong())
            val classes = classesOnDate(date, allCourses, timingProfile, termStartDate, overrides, holidayCalendar)
            for (i in 0 until classes.size - 1) {
                val c1 = classes[i]
                val c2 = classes[i + 1]
                if (c2.startAt.isBefore(c1.endAt)) continue
                val loc1 = c1.displayLocation().trim()
                val loc2 = c2.displayLocation().trim()
                if (loc1.isNotEmpty() && loc2.isNotEmpty() && loc1 != loc2) {
                    val triggerAt = c1.endAt.minusMinutes(5)
                    if (triggerAt.isAfter(now)) {
                        return TransitEvent(
                            triggerAt = triggerAt,
                            nextTitle = c2.displayTitle(),
                            nextLocation = loc2,
                        )
                    }
                }
            }
        }
        return null
    }
}

data class TransitEvent(
    val triggerAt: LocalDateTime,
    val nextTitle: String,
    val nextLocation: String,
)

fun UpcomingClass.displayLocation(): String = course.locationForWeek(weekNumber)

fun UpcomingClass.displayTitle(): String = course.titleForWeek(weekNumber)
