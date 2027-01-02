package com.x500x.cursimple.core.data

import com.x500x.cursimple.core.data.term.DataStoreTermProfileRepository
import com.x500x.cursimple.core.kernel.model.CourseItem
import com.x500x.cursimple.core.kernel.model.TermSchedule
import com.x500x.cursimple.core.kernel.model.allCoursesWith
import kotlinx.coroutines.flow.first
import java.time.LocalDate

fun visibleTimetableCourses(
    schedule: TermSchedule?,
    manualCourses: List<CourseItem>,
): List<CourseItem> = schedule.allCoursesWith(manualCourses).filterNot { it.hidden || it.reminderOnly }

private fun CourseItem.termStartChangeSignature(): String = buildString {
    append(title.trim()).append('|')
    append(time.dayOfWeek).append('|').append(time.startNode).append('|').append(time.endNode).append('|')
    append(reminderStartTime.orEmpty().trim()).append('|').append(reminderEndTime.orEmpty().trim()).append('|')
    val sortedWeeks = if (weeks.size <= 1) weeks else weeks.sorted()
    for (i in sortedWeeks.indices) {
        if (i > 0) append(',')
        append(sortedWeeks[i])
    }
}

/**
 * True when a full timetable replacement changes enough slots/weeks to likely represent a new
 * semester or major overhaul rather than a minor edit or room tweak.
 */
fun isMajorTimetableChange(
    before: List<CourseItem>,
    after: List<CourseItem>,
): Boolean {
    if (before.isEmpty() || after.isEmpty()) return false
    val beforeCounts = before.groupingBy(CourseItem::termStartChangeSignature).eachCount()
    val afterCounts = after.groupingBy(CourseItem::termStartChangeSignature).eachCount()
    val kept = beforeCounts.entries.sumOf { (key, count) -> minOf(count, afterCounts[key] ?: 0) }
    val total = maxOf(before.size, after.size)
    val changed = total - kept
    return changed * 5 >= total * 2 || changed >= 6
}

fun shouldRequestTermStartReviewOnImport(
    isNewTerm: Boolean,
    beforeCourses: List<CourseItem>,
    afterCourses: List<CourseItem>,
    previousStartDate: String?,
    incomingStartDate: LocalDate?,
): Boolean {
    if (afterCourses.isEmpty()) return false
    if (isNewTerm || beforeCourses.isEmpty()) return true
    if (incomingStartDate != null && incomingStartDate.toString() != previousStartDate) return true
    return isMajorTimetableChange(beforeCourses, afterCourses)
}

data class TermImportSnapshot(
    val courses: List<CourseItem>,
    val startDate: String?,
)

class ScheduleImportStore(
    private val terms: DataStoreTermProfileRepository,
    private val schedules: DataStoreScheduleRepository,
    private val manual: DataStoreManualCourseRepository,
    private val preferences: UserPreferencesRepository,
) {
    val pendingStartReviews = terms.pendingStartReviews

    suspend fun <Output> save(
        schedule: TermSchedule?,
        manualCourses: List<CourseItem>?,
        newTermName: String?,
        startDate: LocalDate?,
        afterSave: suspend () -> Output,
    ): Output {
        val created = newTermName?.takeIf(String::isNotBlank)?.let { terms.createTerm(it, startDate?.toString()) }
        val id = created?.id ?: terms.activeTermId()
        check(id.isNotBlank())
        val beforeCourses = if (created != null) emptyList()
            else visibleTimetableCourses(schedules.scheduleFor(id), manual.coursesFor(id))
        val previousStartDate = if (created != null) null
            else terms.termsFlow.first().firstOrNull { it.id == id }?.termStartDate
        try {
            if (schedule != null) schedules.saveScheduleFor(id, schedule)
            if (manualCourses != null) manual.replaceAllFor(id, manualCourses)
        } catch (failure: Exception) {
            if (created != null) runCatching { terms.deleteTerm(id) }.onFailure(failure::addSuppressed)
            throw failure
        }
        if (created != null) terms.setActiveTerm(id)
        else if (startDate != null) terms.setTermStartDate(id, startDate.toString())
        if ((created != null || startDate != null) && terms.activeTermId() == id) {
            if (startDate != null) preferences.setTermStartUserDecided(true)
            preferences.setTermStartDate(startDate)
        }
        val afterCourses = visibleTimetableCourses(schedules.scheduleFor(id), manual.coursesFor(id))
        val shouldReview = shouldRequestTermStartReviewOnImport(
            isNewTerm = created != null,
            beforeCourses = beforeCourses,
            afterCourses = afterCourses,
            previousStartDate = previousStartDate,
            incomingStartDate = startDate,
        )
        // Queue or clear review immediately after durable persistence so downstream sync errors cannot suppress it.
        if (shouldReview) {
            completed(id)
        } else if (afterCourses.isEmpty()) {
            terms.clearStartReview(id)
        }
        return afterSave()
    }

    suspend fun completed(id: String) = terms.requestStartReviews(listOf(id))

    /** Incremental additions only prompt when populating a previously empty timetable. */
    suspend fun completedIncremental(id: String, wasEmpty: Boolean) {
        if (wasEmpty) completed(id)
    }

    suspend fun snapshotByTerm(): Map<String, TermImportSnapshot> =
        terms.termsFlow.first().associate { term ->
            term.id to TermImportSnapshot(
                courses = visibleTimetableCourses(schedules.scheduleFor(term.id), manual.coursesFor(term.id)),
                startDate = term.termStartDate,
            )
        }

    suspend fun restored(
        backup: AppBackupPayload,
        beforeByTerm: Map<String, TermImportSnapshot> = emptyMap(),
    ) {
        val hasSchedules = backup.store(AppBackupStores.SCHEDULE) != null
        val hasManual = backup.store(AppBackupStores.MANUAL_COURSES) != null
        val hasTerms = backup.store(AppBackupStores.TERM_PROFILES) != null
        if (!hasSchedules && !hasManual && !hasTerms) return
        val restored = terms.termsFlow.first().filter { term ->
            val after = visibleTimetableCourses(schedules.scheduleFor(term.id), manual.coursesFor(term.id))
            val before = beforeByTerm[term.id]
            after.isNotEmpty() && (
                before == null ||
                    before.courses.isEmpty() ||
                    term.termStartDate != before.startDate ||
                    isMajorTimetableChange(before.courses, after)
                )
        }.map { it.id }
        terms.replaceStartReviews(restored)
    }

    suspend fun dismissStartReview(id: String, token: String) = terms.dismissStartReview(id, token)
}
