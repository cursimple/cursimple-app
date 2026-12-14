package com.x500x.cursimple.app.ai

import com.x500x.cursimple.core.kernel.model.CourseItem
import com.x500x.cursimple.core.kernel.model.TermTimingProfile
import com.x500x.cursimple.core.kernel.model.endLocalTimeOrNull
import com.x500x.cursimple.core.kernel.model.formatScheduleNumberRange
import com.x500x.cursimple.core.kernel.model.locationForWeek
import com.x500x.cursimple.core.kernel.model.slotsCovering
import com.x500x.cursimple.core.kernel.model.startLocalTimeOrNull
import com.x500x.cursimple.core.kernel.model.teacherForWeek
import com.x500x.cursimple.core.kernel.model.titleForWeek
import com.x500x.cursimple.core.kernel.model.typedClock
import java.text.Normalizer
import java.time.LocalTime
import java.util.Locale

internal enum class AiImportMatch { Missing, PossibleDuplicate, AlreadyPresent }

internal data class AiImportComparisonRow(
    val course: CourseItem,
    val match: AiImportMatch,
    val matchedTitle: String? = null,
) {
    val key: String get() = "${course.id}-${match.name}"
}

internal fun compareAiImport(
    candidates: List<CourseItem>,
    existing: List<CourseItem>,
    timing: TermTimingProfile?,
    termWeeks: Int,
): List<AiImportComparisonRow> {
    val byDay = existing.asSequence().filterNot { it.hidden || it.reminderOnly }
        .map { ComparableCourse(it, timing) }
        .groupByTo(hashMapOf()) { it.dayAndCategory }
    return buildList {
        for (candidate in candidates.distinctBy(CourseItem::id)) {
            val proposed = ComparableCourse(candidate, timing)
            val comparable = byDay.getOrPut(proposed.dayAndCategory) { mutableListOf() }
                .mapNotNull { stored ->
                    proposed.compareTime(stored)?.let { exact -> stored to exact }
                }
            val weeks: List<Int> = candidate.weeks.distinct().sorted().ifEmpty { (1..termWeeks).toList() }
            val groups = linkedMapOf<AiImportMatch, MutableList<Int>>()
            val references = mutableMapOf<AiImportMatch, String>()
            for (week in weeks) {
                val (match, title) = findImportMatch(proposed, comparable, week)
                groups.getOrPut(match) { mutableListOf() } += week
                if (title != null) references.putIfAbsent(match, title)
            }
            for ((match, selectedWeeks) in groups) {
                val course = if (selectedWeeks.size == weeks.size) candidate else candidate.copy(
                    weeks = selectedWeeks,
                    weekTitles = candidate.weekTitles.filterKeys(selectedWeeks::contains),
                    weekLocations = candidate.weekLocations.filterKeys(selectedWeeks::contains),
                    weekTeachers = candidate.weekTeachers.filterKeys(selectedWeeks::contains),
                )
                add(AiImportComparisonRow(course, match, references[match]))
                if (match == AiImportMatch.Missing) {
                    byDay.getValue(proposed.dayAndCategory).add(ComparableCourse(course, timing, saved = false))
                }
            }
        }
    }.sortedBy { it.match }
}

private class ComparableCourse(
    val course: CourseItem,
    timing: TermTimingProfile?,
    val saved: Boolean = true,
) {
    val dayAndCategory = course.time.dayOfWeek to course.category
    private val baseName = comparisonKey(course.title)
    private val weekNames = course.weekTitles.mapValues { comparisonKey(it.value) }
    private val activeWeeks = course.weeks.toHashSet()
    private val typed = course.typedClock()
    private val covering = if (typed == null) timing?.slotsCovering(course.time.startNode, course.time.endNode).orEmpty()
        else emptyList()
    private val clock = typed ?: clockRange(
        covering.firstOrNull()?.value?.startLocalTimeOrNull(),
        covering.lastOrNull()?.value?.endLocalTimeOrNull(),
    )

    fun covers(week: Int): Boolean = activeWeeks.isEmpty() || week in activeWeeks
    fun name(week: Int): String = weekNames[week]?.takeIf(String::isNotEmpty) ?: baseName

    fun compareTime(other: ComparableCourse): Boolean? {
        if (clock != null && other.clock != null) {
            if (clock == other.clock) return true
            return false.takeIf { clock.first < other.clock.second && other.clock.first < clock.second }
        }
        val first = course.time
        val second = other.course.time
        if (first.startNode > second.endNode || second.startNode > first.endNode) return null
        return first == second && typed == null && other.typed == null
    }
}

private fun clockRange(start: LocalTime?, end: LocalTime?): Pair<LocalTime, LocalTime>? =
    if (start != null && end != null && start < end) start to end else null

private fun findImportMatch(
    proposed: ComparableCourse,
    comparable: List<Pair<ComparableCourse, Boolean>>,
    week: Int,
): Pair<AiImportMatch, String?> {
    val name = proposed.name(week)
    var possible: String? = null
    for ((existing, exactTime) in comparable) {
        if (!existing.covers(week)) continue
        val otherName = existing.name(week)
        val sameName = name.isNotEmpty() && name == otherName
        if (!sameName && !similarName(name, otherName)) continue
        val title = existing.course.titleForWeek(week)
        if (existing.saved && sameName && exactTime &&
            compatibleDetails(proposed.course.locationForWeek(week), existing.course.locationForWeek(week)) &&
            compatibleDetails(proposed.course.teacherForWeek(week), existing.course.teacherForWeek(week))
        ) return AiImportMatch.AlreadyPresent to title
        if (possible == null) possible = title
    }
    return if (possible != null) AiImportMatch.PossibleDuplicate to possible else AiImportMatch.Missing to null
}

private fun comparisonKey(value: String): String =
    Normalizer.normalize(value, Normalizer.Form.NFKC).lowercase(Locale.ROOT).filter(Char::isLetterOrDigit)

private fun compatibleDetails(first: String, second: String): Boolean =
    first.isBlank() || second.isBlank() || comparisonKey(first) == comparisonKey(second)

private fun similarName(first: String, second: String): Boolean {
    val shorter = if (first.length <= second.length) first else second
    val longer = if (first.length <= second.length) second else first
    if (shorter.length >= 4 && longer.length - shorter.length in 1..4 && longer.contains(shorter)) return true
    if (shorter.length in 2..4 && longer.length in (shorter.length + 1)..(2 * shorter.length) &&
        shorter.first() == longer.first() && shorter.all { it in '\u4e00'..'\u9fff' } &&
        longer.all { it in '\u4e00'..'\u9fff' }
    ) {
        var offset = 0
        for (character in shorter) {
            val match = longer.indexOf(character, startIndex = offset)
            if (match < 0) return false
            offset = match + 1
        }
        return true
    }
    if (shorter.length < 4 || longer.length - shorter.length > 1) return false
    val mismatch = shorter.indices.firstOrNull { shorter[it] != longer[it] } ?: return longer.length > shorter.length
    val next = if (shorter.length == longer.length) mismatch + 1 else mismatch
    return longer.regionMatches(mismatch + 1, shorter, next, shorter.length - next)
}

internal fun aiComparisonWeekNumbers(weeks: List<Int>, separator: String): String {
    if (weeks.isEmpty()) return ""
    val ranges = mutableListOf<String>()
    var start = weeks.first()
    var end = start
    for (week in weeks.drop(1)) {
        if (week > end + 1) {
            ranges += formatScheduleNumberRange(start, end, "–")
            start = week
        }
        end = week
    }
    ranges += formatScheduleNumberRange(start, end, "–")
    return ranges.joinToString(separator)
}
