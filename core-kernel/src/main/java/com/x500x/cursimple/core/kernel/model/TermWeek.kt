package com.x500x.cursimple.core.kernel.model

import java.time.LocalDate

/**
 * Teaching weeks use the persisted Monday anchor, independent of display order; pre-term weeks
 * are nonpositive.
 */
fun resolveTermWeekNumber(termStart: LocalDate, date: LocalDate): Int {
    // Subtract Monday anchors so the difference is an exact number of weeks even before the term.
    val startMonday = termStart.toEpochDay() - termStart.dayOfWeek.ordinal
    val dateMonday = date.toEpochDay() - date.dayOfWeek.ordinal
    return ((dateMonday - startMonday) / 7).toInt() + 1
}

fun isTermWeekNumberStarted(weekNumber: Int): Boolean = weekNumber >= 1

fun isTermWeekNumberActive(weekNumber: Int, weeks: List<Int>): Boolean {
    if (!isTermWeekNumberStarted(weekNumber)) return false
    return weeks.isEmpty() || weekNumber in weeks
}

fun CourseItem.isActiveInTermWeekNumber(weekNumber: Int): Boolean {
    if (!isTermWeekNumberStarted(weekNumber)) return false
    if (weeks.isEmpty()) return true
    return weekNumber in (activeWeekSet ?: weeks)
}

enum class CourseEndWarning { None, NearEnd, FinalWeek }

enum class CourseEndWarningMode { Off, FinalWeek, TwoWeeks }

fun courseEndWarning(
    currentWeek: Int?,
    courseWeeks: List<Int>,
    mode: CourseEndWarningMode = CourseEndWarningMode.TwoWeeks,
): CourseEndWarning {
    if (mode == CourseEndWarningMode.Off) return CourseEndWarning.None
    val endWeek = courseWeeks.maxOrNull()?.takeIf { it > 0 } ?: return CourseEndWarning.None
    return when (currentWeek) {
        endWeek -> CourseEndWarning.FinalWeek
        endWeek - 1 -> if (mode == CourseEndWarningMode.TwoWeeks) CourseEndWarning.NearEnd else CourseEndWarning.None
        else -> CourseEndWarning.None
    }
}

fun isCurrentTermWeek(termStart: LocalDate?, displayedWeekIndex: Int, currentWeekIndex: Int): Boolean =
    termStart != null &&
        isTermWeekNumberStarted(currentWeekIndex) &&
        displayedWeekIndex == currentWeekIndex
