package com.x500x.cursimple.core.data

import com.x500x.cursimple.core.kernel.model.CourseItem
import com.x500x.cursimple.core.kernel.model.TermSchedule
import com.x500x.cursimple.core.kernel.model.allCoursesWith

/** Merge each term independently: course IDs may be reused by different timetables. */
fun courseReuseCatalog(
    schedules: Map<String, TermSchedule?>,
    manualCourses: Map<String, List<CourseItem>>,
): List<CourseItem> = buildList {
    val seenTerms = HashSet<String>(schedules.size + manualCourses.size)
    fun collect(term: String) {
        if (!seenTerms.add(term)) return
        for (course in schedules[term].allCoursesWith(manualCourses[term].orEmpty())) {
            if (!course.reminderOnly) add(course)
        }
    }
    for (term in schedules.keys) collect(term)
    for (term in manualCourses.keys) collect(term)
}
