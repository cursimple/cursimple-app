package com.x500x.cursimple.feature.schedule

import com.x500x.cursimple.core.kernel.model.CourseItem
import com.x500x.cursimple.core.kernel.model.TermSchedule

/** Preview timetable differences before replacement or separate-term import. */
data class ScheduleImportDiff(
    val added: List<CourseItem>,
    val removed: List<CourseItem>,
    val keptCount: Int,
) {
    val hasChanges: Boolean get() = added.isNotEmpty() || removed.isNotEmpty()

    val changeCount: Int get() = added.size + removed.size
}

/**
 * Compare stable course characteristics rather than changing portal IDs; location changes count
 * as removal and addition.
 */
fun diffSchedules(current: TermSchedule?, incoming: TermSchedule?): ScheduleImportDiff {
    val currentPairs = current.visibleCourses().map { it to it.identity() }
    val incomingPairs = incoming.visibleCourses().map { it to it.identity() }
    val before = currentPairs.groupingBy { it.second }.eachCount()
    val after = incomingPairs.groupingBy { it.second }.eachCount()

    val added = mutableListOf<CourseItem>()
    val removed = mutableListOf<CourseItem>()
    val addedCounts = HashMap<String, Int>()
    val removedCounts = HashMap<String, Int>()
    var kept = 0

    for ((course, identity) in incomingPairs) {
        val surplus = after.getValue(identity) - (before[identity] ?: 0)
        val count = addedCounts[identity] ?: 0
        if (surplus > 0 && count < surplus) {
            added += course
            addedCounts[identity] = count + 1
        } else {
            kept++
        }
    }
    for ((course, identity) in currentPairs) {
        val shortfall = before.getValue(identity) - (after[identity] ?: 0)
        val count = removedCounts[identity] ?: 0
        if (shortfall > 0 && count < shortfall) {
            removed += course
            removedCounts[identity] = count + 1
        }
    }

    return ScheduleImportDiff(added = added, removed = removed, keptCount = kept)
}

private fun TermSchedule?.visibleCourses(): List<CourseItem> =
    this?.dailySchedules.orEmpty().flatMap { it.courses }.filterNot { it.hidden }

private fun CourseItem.identity(): String = listOf(
    title.trim(),
    time.dayOfWeek.toString(),
    time.startNode.toString(),
    time.endNode.toString(),
    weeks.sorted().joinToString(","),
    location.trim(),
).joinToString("|")
