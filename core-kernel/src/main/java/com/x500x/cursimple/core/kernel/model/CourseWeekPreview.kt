package com.x500x.cursimple.core.kernel.model

import com.x500x.cursimple.core.kernel.time.WeekStartDay
import com.x500x.cursimple.core.kernel.time.displayWeekStartOf
import java.time.LocalDate
import java.time.temporal.ChronoUnit

class CourseWeekPreview internal constructor(val firstCourseWeek: Int) {
    fun sourceWeek(displayWeek: Int): Int = firstCourseWeek + displayWeek - 1

    fun displayWeek(sourceWeek: Int): Int = sourceWeek - firstCourseWeek + 1

    fun sourceWeekForPageDate(reference: LocalDate, pageDate: LocalDate, weekStartDay: WeekStartDay): Int =
        firstCourseWeek + ChronoUnit.WEEKS.between(
            displayWeekStartOf(reference, weekStartDay),
            displayWeekStartOf(pageDate, weekStartDay),
        ).toInt()
}

fun courseWeekPreview(courses: List<CourseItem>): CourseWeekPreview {
    var first = Int.MAX_VALUE
    for (course in courses) {
        if (course.hidden || course.purged || course.reminderOnly) continue
        if (course.weeks.isEmpty()) return CourseWeekPreview(1)
        for (week in course.weeks) {
            if (week in 1 until first) {
                first = week
                if (first == 1) return CourseWeekPreview(1)
            }
        }
    }
    return CourseWeekPreview(if (first == Int.MAX_VALUE) 1 else first)
}
