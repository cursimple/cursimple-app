package com.x500x.cursimple.core.data

import com.x500x.cursimple.core.data.term.DataStoreTermProfileRepository
import com.x500x.cursimple.core.kernel.model.CourseItem
import com.x500x.cursimple.core.kernel.model.TermSchedule
import kotlinx.coroutines.flow.first
import java.time.LocalDate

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
        val result = afterSave()
        completed(id)
        return result
    }

    suspend fun completed(id: String) = terms.requestStartReviews(listOf(id))

    suspend fun restored(backup: AppBackupPayload) {
        val hasSchedules = backup.store(AppBackupStores.SCHEDULE) != null
        val hasManual = backup.store(AppBackupStores.MANUAL_COURSES) != null
        if (!hasSchedules && !hasManual) return
        val restored = terms.termsFlow.first().map { it.id }.filter { id ->
            hasSchedules && schedules.scheduleFor(id)?.dailySchedules?.any { it.courses.isNotEmpty() } == true ||
                hasManual && manual.coursesFor(id).any { !it.reminderOnly && !it.hidden }
        }
        terms.requestStartReviews(restored)
    }

    suspend fun dismissStartReview(id: String, token: String) = terms.dismissStartReview(id, token)
}
