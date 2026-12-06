package com.x500x.cursimple.feature.widget

import com.x500x.cursimple.core.kernel.model.CourseItem
import com.x500x.cursimple.core.kernel.model.HolidayCalendarSettings
import com.x500x.cursimple.core.kernel.model.TemporaryScheduleOverride
import com.x500x.cursimple.core.kernel.model.coursesMovedToWithOrigin
import com.x500x.cursimple.core.kernel.model.locationForWeek
import com.x500x.cursimple.core.kernel.model.teacherForWeek
import com.x500x.cursimple.core.kernel.model.titleForWeek
import com.x500x.cursimple.core.kernel.model.isCourseMovedAwayFrom
import com.x500x.cursimple.core.kernel.model.filterTemporaryCancelledCourses
import com.x500x.cursimple.core.kernel.model.resolveScheduleDay
import com.x500x.cursimple.core.kernel.model.temporaryScheduleCourseSourceDate
import com.x500x.cursimple.core.kernel.model.visibleScheduleCourses
import java.time.LocalDate

/** Resolved target/source dates, source teaching week, holiday state and displayed courses. */
internal data class WidgetScheduleDay(
    val targetDate: LocalDate,
    val sourceDate: LocalDate,
    val weekIndex: Int?,
    val holidayLabel: WidgetHolidayLabel?,
    val courses: List<CourseItem>,
    /** Holiday courses remain visible but do not receive in-progress or countdown status. */
    val onHoliday: Boolean = false,
)

/** Reused while rendering several dates from the same course snapshot. */
internal class WidgetCourseIndex(courses: List<CourseItem>) {
    private val byWeekday = courses.groupBy { it.time.dayOfWeek }
    private val byId by lazy(LazyThreadSafetyMode.NONE) {
        buildMap {
            for (weekday in 1..7) {
                for (course in onWeekday(weekday)) putIfAbsent(course.id, course)
            }
        }
    }

    fun onWeekday(weekday: Int): List<CourseItem> = byWeekday[weekday].orEmpty()

    fun findById(id: String): CourseItem? = byId[id]
}

/**
 * Resolve [targetDate] through overrides and holidays while retaining unavailable holiday
 * courses.
 */
internal fun resolveWidgetScheduleDay(
    targetDate: LocalDate,
    termStart: LocalDate?,
    temporaryScheduleOverrides: List<TemporaryScheduleOverride>,
    holidayCalendar: HolidayCalendarSettings,
    courseIndex: WidgetCourseIndex,
): WidgetScheduleDay {
    val resolution = resolveScheduleDay(targetDate, temporaryScheduleOverrides, holidayCalendar)
    val sourceDate = resolution.sourceDate
    val weekIndex = resolveWeekIndex(sourceDate, termStart)
    // Partial swaps need both days' courses before per-course source resolution.
    val candidates = (courseIndex.onWeekday(sourceDate.dayOfWeek.value) + courseIndex.onWeekday(targetDate.dayOfWeek.value))
        .distinct()
        .filterNot { isCourseMovedAwayFrom(targetDate, it, temporaryScheduleOverrides) }
    val movedIn = coursesMovedToWithOrigin(
        date = targetDate,
        overrides = temporaryScheduleOverrides,
        courseById = courseIndex::findById,
        isOriginallyActive = { course, from -> course.activeOnWeek(resolveWeekIndex(from, termStart)) },
    ).map { (course, origin) ->
        val week = resolveWeekIndex(origin, termStart)
        course.copy(title = course.titleForWeek(week), location = course.locationForWeek(week), teacher = course.teacherForWeek(week))
    }.visibleScheduleCourses()
    val courses = filterTemporaryCancelledCourses(
        date = targetDate,
        courses = candidates,
        overrides = temporaryScheduleOverrides,
    )
        .visibleScheduleCourses()
        .mapNotNull { course ->
            val courseSource = temporaryScheduleCourseSourceDate(
                date = targetDate,
                course = course,
                sourceDate = sourceDate,
                overrides = temporaryScheduleOverrides,
            ) ?: return@mapNotNull null
            course.takeIf { it.activeOnWeek(resolveWeekIndex(courseSource, termStart)) }
                ?.let {
                    val week = resolveWeekIndex(courseSource, termStart)
                    it.copy(title = it.titleForWeek(week), location = it.locationForWeek(week), teacher = it.teacherForWeek(week))
                }
        }
        .plus(movedIn)
        .sortedBy { it.time.startNode }
    // Explicit moves can make a holiday active for moved-in courses; otherwise keep the holiday unavailable state.
    val holidayOverridden = resolution.isHoliday && movedIn.isNotEmpty()
    return WidgetScheduleDay(
        targetDate = targetDate,
        sourceDate = sourceDate,
        weekIndex = weekIndex,
        holidayLabel = if (resolution.isHoliday) widgetHolidayLabel(resolution.holidayName, resolution.holidayNameRes) else null,
        courses = if (holidayOverridden) movedIn.sortedBy { it.time.startNode } else courses,
        onHoliday = resolution.isHoliday && !holidayOverridden,
    )
}
