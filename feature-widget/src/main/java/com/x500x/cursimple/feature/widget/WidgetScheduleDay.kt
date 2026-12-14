package com.x500x.cursimple.feature.widget

import com.x500x.cursimple.core.kernel.model.CourseItem
import com.x500x.cursimple.core.kernel.model.HolidayCalendarSettings
import com.x500x.cursimple.core.kernel.model.TemporaryScheduleOverride
import com.x500x.cursimple.core.kernel.model.coursesMovedToWithOrigin
import com.x500x.cursimple.core.kernel.model.locationForWeek
import com.x500x.cursimple.core.kernel.model.teacherForWeek
import com.x500x.cursimple.core.kernel.model.titleForWeek
import com.x500x.cursimple.core.kernel.model.isCourseMovedAwayFrom
import com.x500x.cursimple.core.kernel.model.isCourseTemporarilyCancelled
import com.x500x.cursimple.core.kernel.model.resolveScheduleDay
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
    val makeUpWorkday: Boolean = false,
)

/** Reused while rendering several dates from the same course snapshot. */
internal class WidgetCourseIndex(courses: List<CourseItem>) {
    private val byWeekday = courses.distinct().groupBy { it.time.dayOfWeek }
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

private fun CourseItem.displayedIn(week: Int?): CourseItem {
    val name = titleForWeek(week)
    val room = locationForWeek(week)
    val instructor = teacherForWeek(week)
    return if (name == title && room == location && instructor == teacher) this
    else copy(title = name, location = room, teacher = instructor)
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
    val movedIn = if (temporaryScheduleOverrides.isEmpty()) emptyList() else coursesMovedToWithOrigin(
        date = targetDate,
        overrides = temporaryScheduleOverrides,
        courseById = courseIndex::findById,
        isOriginallyActive = { course, from -> course.activeOnWeek(resolveWeekIndex(from, termStart)) },
    ).mapNotNull { (course, origin) ->
        if (course.reminderOnly) null else course.displayedIn(resolveWeekIndex(origin, termStart))
    }
    // Explicit moves can make a holiday active for moved-in courses; otherwise keep the holiday unavailable state.
    val holidayOverridden = resolution.isHoliday && movedIn.isNotEmpty()
    val courses = mutableListOf<CourseItem>()
    if (!holidayOverridden) {
        val ownWeek = if (resolution.makeUpNodeRange == null) weekIndex else resolveWeekIndex(targetDate, termStart)
        fun addWeekday(weekday: Int) {
            for (course in courseIndex.onWeekday(weekday)) {
                if (course.reminderOnly) continue
                val source = resolution.sourceDateFor(course) ?: continue
                val week = if (source == sourceDate) weekIndex else ownWeek
                if (!course.activeOnWeek(week)) continue
                if (isCourseMovedAwayFrom(targetDate, course, temporaryScheduleOverrides)) continue
                if (isCourseTemporarilyCancelled(targetDate, course, temporaryScheduleOverrides)) continue
                courses.add(course.displayedIn(week))
            }
        }
        addWeekday(sourceDate.dayOfWeek.value)
        if (resolution.makeUpNodeRange != null && sourceDate.dayOfWeek != targetDate.dayOfWeek) {
            addWeekday(targetDate.dayOfWeek.value)
        }
    }
    courses.addAll(movedIn)
    courses.sortBy { it.time.startNode }
    return WidgetScheduleDay(
        targetDate = targetDate,
        sourceDate = sourceDate,
        weekIndex = weekIndex,
        holidayLabel = if (resolution.isHoliday) widgetHolidayLabel(resolution.holidayName, resolution.holidayNameRes) else null,
        courses = courses,
        onHoliday = resolution.isHoliday && !holidayOverridden,
        makeUpWorkday = resolution.isMakeUpWorkday,
    )
}
