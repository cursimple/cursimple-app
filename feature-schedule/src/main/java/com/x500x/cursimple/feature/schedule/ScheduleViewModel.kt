package com.x500x.cursimple.feature.schedule

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.x500x.cursimple.core.data.AppLocale
import com.x500x.cursimple.core.data.ManualCourseRepository
import com.x500x.cursimple.core.data.event.ScheduleEventLibrary
import com.x500x.cursimple.core.data.event.ScheduleEventRepository
import com.x500x.cursimple.core.data.memo.MemoRepository
import com.x500x.cursimple.core.kernel.model.MemoNote
import com.x500x.cursimple.core.kernel.model.ScheduleEvent
import com.x500x.cursimple.core.data.ScheduleRepository
import com.x500x.cursimple.core.data.note.CourseNote
import com.x500x.cursimple.core.data.note.CourseNoteIndex
import com.x500x.cursimple.core.data.note.CourseNoteInput
import com.x500x.cursimple.core.data.note.CourseNoteRepository
import com.x500x.cursimple.core.data.note.resolveCourseNotes
import com.x500x.cursimple.core.data.note.validateCourseNote
import com.x500x.cursimple.core.kernel.model.CourseCategory
import com.x500x.cursimple.core.kernel.model.CourseItem
import com.x500x.cursimple.core.kernel.model.allCoursesWith
import com.x500x.cursimple.core.kernel.model.CourseTimeSlot
import com.x500x.cursimple.core.kernel.model.DailySchedule
import com.x500x.cursimple.core.kernel.model.TermSchedule
import com.x500x.cursimple.core.kernel.model.asExternalImport
import com.x500x.cursimple.core.kernel.model.TermTimingProfile
import com.x500x.cursimple.core.kernel.model.findSlot
import com.x500x.cursimple.core.kernel.model.reminderSlotLabel
import com.x500x.cursimple.core.kernel.model.weekdayNameRes
import com.x500x.cursimple.core.kernel.model.resolveTermWeekNumber
import com.x500x.cursimple.core.plugin.PluginManager
import com.x500x.cursimple.core.plugin.manifest.PluginComponentRequirement
import com.x500x.cursimple.core.plugin.install.InstalledPluginRecord
import com.x500x.cursimple.core.plugin.logging.PluginLogger
import com.x500x.cursimple.core.plugin.runtime.AlarmRecommendation
import com.x500x.cursimple.core.plugin.runtime.PluginSyncInput
import com.x500x.cursimple.core.plugin.runtime.WorkflowExecutionResult
import com.x500x.cursimple.core.plugin.ui.PluginUiSchema
import com.x500x.cursimple.core.plugin.web.WebSessionPacket
import com.x500x.cursimple.core.plugin.school.SchoolPortalCatalog
import com.x500x.cursimple.core.plugin.school.SchoolPortalEntry
import com.x500x.cursimple.core.plugin.web.WebSessionRequest
import com.x500x.cursimple.core.reminder.ReminderCoordinator
import com.x500x.cursimple.core.reminder.ReminderSyncWindows
import com.x500x.cursimple.core.reminder.R as ReminderR
import com.x500x.cursimple.core.reminder.model.AlarmDismissResult
import com.x500x.cursimple.core.reminder.model.AlarmDispatchResult
import com.x500x.cursimple.core.reminder.model.reminderMessageText
import com.x500x.cursimple.core.reminder.model.FirstCourseCandidateScope
import com.x500x.cursimple.core.reminder.model.ReminderAlarmBackend
import com.x500x.cursimple.core.reminder.model.ReminderCustomOccupancy
import com.x500x.cursimple.core.reminder.model.ReminderNodeRange
import com.x500x.cursimple.core.reminder.model.ReminderRule
import com.x500x.cursimple.core.reminder.model.ReminderSyncReason
import com.x500x.cursimple.core.reminder.model.ReminderScopeType
import com.x500x.cursimple.core.reminder.model.ReminderTimeRange
import com.x500x.cursimple.core.reminder.model.SystemAlarmSyncSummary
import com.x500x.cursimple.core.reminder.model.SystemAlarmRecord
import com.x500x.cursimple.core.reminder.model.EditableAppAlarmSettings
import com.x500x.cursimple.core.reminder.model.ReminderLabelAction
import com.x500x.cursimple.core.reminder.model.ReminderLabelActionType
import com.x500x.cursimple.core.reminder.model.ReminderLabelCondition
import com.x500x.cursimple.core.reminder.model.ReminderLabelPresence
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.OffsetDateTime
import java.time.LocalDate
import java.util.Locale
import java.util.UUID
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf

sealed interface ScheduleSelectionState {
    data class SingleCourse(val courseId: String) : ScheduleSelectionState
    data class TimeSlot(val startNode: Int, val endNode: Int) : ScheduleSelectionState
}

data class ScheduleUiState(
    val username: String = "",
    val password: String = "",
    val pluginId: String = "",
    val termId: String = "",
    val baseUrl: String = "",
    val initialized: Boolean = false,
    val isSyncing: Boolean = false,
    val statusMessage: String? = null,
    val schedule: TermSchedule? = null,
    val installedPlugins: List<InstalledPluginRecord> = emptyList(),
    val uiSchema: PluginUiSchema = PluginUiSchema(),
    val pendingWebSession: WebSessionRequest? = null,
    val alarmRecommendations: List<AlarmRecommendation> = emptyList(),
    val reminderRules: List<ReminderRule> = emptyList(),
    val customOccupancies: List<ReminderCustomOccupancy> = emptyList(),
    val systemAlarmRecords: List<SystemAlarmRecord> = emptyList(),
    val selectionState: ScheduleSelectionState? = null,
    val timingProfile: TermTimingProfile? = null,
    val messages: List<String> = emptyList(),
    val missingComponents: List<PluginComponentRequirement> = emptyList(),
    val manualCourses: List<CourseItem> = emptyList(),
    /** Deleted courses kept for recovery, newest first. */
    val deletedCourses: List<com.x500x.cursimple.core.data.DeletedCourse> = emptyList(),
    val courseNotes: CourseNoteIndex = CourseNoteIndex(),
    val events: List<ScheduleEvent> = emptyList(),
    val memos: List<MemoNote> = emptyList(),
    val attendance: com.x500x.cursimple.core.data.attendance.AttendanceData = com.x500x.cursimple.core.data.attendance.AttendanceData(),
    val syncCompletedCount: Int = 0,
    val pendingImport: PendingScheduleImport? = null,
    val eventLibrary: ScheduleEventLibrary = ScheduleEventLibrary(),
    val eventLibraryReordering: Boolean = false,
)

/**
 * Pending import awaits difference review before destructive replacement or separate-term
 * saving.
 */
data class PendingScheduleImport(
    val schedule: TermSchedule?,
    val manualCourses: List<CourseItem>?,
    val timingProfile: TermTimingProfile? = null,
    val diff: ScheduleImportDiff,
    val suggestedTermName: String = "",
    val importedTimingProfileName: String? = null,
)

internal fun ScheduleUiState.noteMatchCourses(): List<CourseItem> =
    schedule.allCoursesWith(manualCourses)

internal fun courseToHideWhenRemoving(
    manualCourse: CourseItem?,
    pluginCourse: CourseItem?,
): CourseItem? = (manualCourse ?: pluginCourse)?.copy(hidden = true)

class ScheduleViewModel(
    appContext: Context,
    private val scheduleRepository: ScheduleRepository,
    private val pluginManager: PluginManager,
    private val reminderCoordinator: ReminderCoordinator,
    private val manualCourseRepository: ManualCourseRepository,
    private val courseNoteRepository: CourseNoteRepository? = null,
    private val normalizeTimingProfile: suspend (TermTimingProfile?) -> TermTimingProfile? = { it },
    private val onSyncCompleted: suspend (TermTimingProfile?) -> Unit = {},
    private val onSchoolTimingImported: suspend (String, TermTimingProfile) -> Unit = { _, _ -> },
    private val onAlarmSyncChecked: suspend () -> Unit = {},
    private val resolveTimingProfile: suspend () -> TermTimingProfile? = { null },
    private val timingProfileFlow: Flow<TermTimingProfile?> = flowOf(null),
    private val createTermAndActivate: suspend (String) -> Unit = {},
    private val scheduleEventRepository: ScheduleEventRepository? = null,
    private val memoRepository: MemoRepository? = null,
    private val attendanceRepository: com.x500x.cursimple.core.data.attendance.AttendanceRepository? = null,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    /** Records that the session proved valid, so the plugin home need not ask for a second sign-in. */
    private val onSyncSucceeded: (String) -> Unit = {},
) : ViewModel() {
    private val application: Context = appContext.applicationContext

    /**
     * Application Context avoids retaining an Activity, but it follows the system language; wrap it
     * per message so status text uses the in-app language the screens are drawn in.
     */
    private val resources: Context
        get() = AppLocale.wrap(application)

    private fun text(resId: Int): String = resources.getString(resId)

    private fun text(resId: Int, vararg formatArgs: Any): String =
        resources.getString(resId, *formatArgs)

    private fun quantityText(resId: Int, count: Int, vararg formatArgs: Any): String =
        // The resources variable holds Context; access its resources for plurals.
        resources.resources.getQuantityString(
            resId,
            count,
            *(if (formatArgs.isEmpty()) arrayOf<Any>(count) else formatArgs),
        )

    /** Prefer typed reminder outcomes over previously rendered messages. */
    private fun AlarmDispatchResult.displayText(): String =
        localizedMessage?.let { resources.reminderMessageText(it) } ?: message

    private fun AlarmDismissResult.displayText(): String =
        localizedMessage?.let { resources.reminderMessageText(it) } ?: message

    private val _uiState = MutableStateFlow(ScheduleUiState())
    val uiState: StateFlow<ScheduleUiState> = _uiState

    private var storedCourseNotes: List<CourseNote> = emptyList()

    init {
        viewModelScope.launch {
            manualCourseRepository.deletedCoursesFlow.collect { deleted ->
                _uiState.update { it.copy(deletedCourses = deleted) }
            }
        }
        viewModelScope.launch {
            manualCourseRepository.manualCoursesFlow.collect { courses ->
                _uiState.update { it.copy(manualCourses = courses) }
                refreshCourseNoteIndex()
                reconcileCourseNotes()
            }
        }
        memoRepository?.let { repository ->
            viewModelScope.launch {
                repository.notesFlow.collect { notes -> _uiState.update { it.copy(memos = notes) } }
            }
        }
        attendanceRepository?.let { repository ->
            viewModelScope.launch {
                repository.attendanceFlow.collect { data -> _uiState.update { it.copy(attendance = data) } }
            }
        }
        scheduleEventRepository?.let { repository ->
            viewModelScope.launch {
                repository.libraryFlow.collect { library ->
                    _uiState.update { it.copy(events = library.events, eventLibrary = library) }
                }
            }
        }
        courseNoteRepository?.let { repository ->
            viewModelScope.launch {
                repository.courseNotesFlow.collect { notes ->
                    storedCourseNotes = notes
                    refreshCourseNoteIndex()
                }
            }
        }
        viewModelScope.launch {
            timingProfileFlow.collect { profile ->
                _uiState.update { it.copy(timingProfile = profile) }
            }
        }
        viewModelScope.launch {
            combine(
                scheduleRepository.scheduleFlow,
                scheduleRepository.lastPluginIdFlow,
                scheduleRepository.lastUsernameFlow,
                scheduleRepository.lastTermIdFlow,
            ) { schedule, pluginId, username, termId ->
                BaseSnapshot(
                    schedule = schedule,
                    pluginId = pluginId,
                    username = username,
                    termId = termId,
                )
            }.combine(pluginManager.installedPluginsFlow) { base, installedPlugins ->
                base to installedPlugins
            }.combine(reminderCoordinator.reminderRulesFlow) { pair, reminderRules ->
                KernelSnapshot(
                    schedule = pair.first.schedule,
                    pluginId = pair.first.pluginId,
                    username = pair.first.username,
                    termId = pair.first.termId,
                    installedPlugins = pair.second,
                    reminderRules = reminderRules,
                )
            }.combine(reminderCoordinator.systemAlarmRecordsFlow) { snapshot, systemAlarmRecords ->
                snapshot.copy(systemAlarmRecords = systemAlarmRecords)
            }.combine(reminderCoordinator.customOccupanciesFlow) { snapshot, customOccupancies ->
                snapshot.copy(customOccupancies = customOccupancies)
            }.collect { snapshot ->
                val selectedPluginKey = resolveSelectedPluginKey(snapshot.pluginId, snapshot.installedPlugins)
                _uiState.update {
                    it.copy(
                        schedule = snapshot.schedule,
                        pluginId = selectedPluginKey,
                        username = if (it.username.isBlank()) snapshot.username else it.username,
                        termId = snapshot.termId,
                        installedPlugins = snapshot.installedPlugins,
                        reminderRules = snapshot.reminderRules,
                        customOccupancies = snapshot.customOccupancies,
                        systemAlarmRecords = snapshot.systemAlarmRecords,
                    )
                }
                if (selectedPluginKey.isNotBlank()) {
                    loadPluginPresentation(selectedPluginKey)
                }
                migrateLegacyCourseReminderRules()
                refreshCourseNoteIndex()
                reconcileCourseNotes()
                _uiState.update { it.copy(initialized = true) }
            }
        }
    }

    fun syncSchedule(targetPluginId: String? = null) {
        val snapshot = _uiState.value
        val pluginId = targetPluginId?.takeIf { it.isNotBlank() } ?: snapshot.pluginId
        if (pluginId.isBlank()) {
            PluginLogger.warn("plugin.schedule.sync.rejected", mapOf("reason" to "missing_plugin"))
            _uiState.update { it.copy(statusMessage = text(R.string.schedule_status_no_plugin_installed)) }
            return
        }
        viewModelScope.launch {
            val startedAt = System.currentTimeMillis()
            PluginLogger.info(
                "plugin.schedule.sync.request",
                mapOf(
                    "pluginId" to pluginId,
                    "usernamePresent" to snapshot.username.isNotBlank(),
                    "termIdPresent" to snapshot.termId.isNotBlank(),
                    "baseUrl" to PluginLogger.sanitizeUrl(snapshot.baseUrl),
                ),
            )
            _uiState.update {
                it.copy(
                    pluginId = pluginId,
                    isSyncing = true,
                    statusMessage = text(R.string.schedule_status_sync_opening),
                    missingComponents = emptyList(),
                )
            }
            val result = runCatching {
                withContext(ioDispatcher) {
                    scheduleRepository.saveLastInput(
                        pluginId = pluginId,
                        username = snapshot.username,
                        termId = snapshot.termId,
                    )
                    pluginManager.startSync(
                        PluginSyncInput(
                            pluginId = pluginId,
                            username = snapshot.username,
                            password = snapshot.password,
                            termId = snapshot.termId,
                            baseUrl = snapshot.baseUrl,
                        ),
                    )
                }
            }.getOrElse { error ->
                PluginLogger.error(
                    "plugin.schedule.sync.request.failure",
                    mapOf("pluginId" to pluginId, "elapsedMs" to (System.currentTimeMillis() - startedAt)),
                    error,
                )
                WorkflowExecutionResult.Failure(error.message ?: text(R.string.schedule_status_sync_start_failed))
            }
            handleExecutionResult(result, startedAt)
        }
    }

    /** Open a catalog school's portal in the in-app session; the page is imported when the user taps upload. */
    fun startSchoolPortal(school: SchoolPortalEntry) {
        val startedAt = System.currentTimeMillis()
        val termId = _uiState.value.termId
        _uiState.update { it.copy(isSyncing = true, statusMessage = text(R.string.schedule_status_sync_opening), missingComponents = emptyList()) }
        viewModelScope.launch {
            val result = runCatching {
                withContext(ioDispatcher) { pluginManager.startSchoolPortal(school, termId) }
            }.getOrElse { error ->
                WorkflowExecutionResult.Failure(error.message ?: text(R.string.schedule_status_sync_start_failed))
            }
            handleExecutionResult(result, startedAt)
        }
    }

    fun completeWebSession(packet: WebSessionPacket) {
        val request = _uiState.value.pendingWebSession ?: return
        viewModelScope.launch {
            val startedAt = System.currentTimeMillis()
            PluginLogger.info(
                "plugin.schedule.web_session.complete",
                mapOf(
                    "pluginId" to request.pluginId,
                    "sessionId" to request.sessionId,
                    "finalUrl" to PluginLogger.sanitizeUrl(packet.finalUrl),
                    "cookieCount" to packet.cookies.size,
                    "localStorageCount" to packet.localStorageSnapshot.size,
                    "sessionStorageCount" to packet.sessionStorageSnapshot.size,
                    "capturedFieldCount" to packet.capturedFields.size,
                    "capturedPacketCount" to packet.capturedPackets.size,
                    "htmlDigest" to packet.htmlDigest,
                ),
            )
            _uiState.update { it.copy(isSyncing = true, statusMessage = text(R.string.schedule_status_sync_resuming)) }
            val result = runCatching {
                withContext(ioDispatcher) {
                    pluginManager.resumeSync(
                        pluginKey = request.installKey.ifBlank { request.pluginId },
                        token = request.token,
                        packet = packet,
                    )
                }
            }.getOrElse { error ->
                PluginLogger.error(
                    "plugin.schedule.web_session.resume.failure",
                    mapOf(
                        "pluginId" to request.pluginId,
                        "sessionId" to request.sessionId,
                        "elapsedMs" to (System.currentTimeMillis() - startedAt),
                    ),
                    error,
                )
                WorkflowExecutionResult.Failure(error.message ?: text(R.string.schedule_status_sync_resume_failed))
            }
            handleExecutionResult(result, startedAt)
        }
    }

    fun cancelWebSession() {
        _uiState.value.pendingWebSession?.let { request ->
            PluginLogger.warn(
                "plugin.schedule.web_session.cancel",
                mapOf(
                    "pluginId" to request.pluginId,
                    "sessionId" to request.sessionId,
                    "startUrl" to PluginLogger.sanitizeUrl(request.startUrl),
                ),
            )
        }
        _uiState.update {
            it.copy(
                pendingWebSession = null,
                isSyncing = false,
                statusMessage = text(R.string.schedule_status_web_session_cancelled),
            )
        }
    }

    fun createReminderForCourse(courseId: String, advanceMinutes: Int, ringtoneUri: String?) {
        val state = _uiState.value
        val schedule = reminderSchedule(state)
        if (state.pluginId.isBlank()) {
            _uiState.update { it.copy(statusMessage = text(R.string.schedule_status_select_plugin_reminder)) }
            return
        }
        if (schedule == null) {
            _uiState.update { it.copy(statusMessage = text(R.string.schedule_status_no_schedule_reminder)) }
            return
        }
        viewModelScope.launch {
            val rule = createCourseReminderRule(
                state = _uiState.value,
                courseId = courseId,
                advanceMinutes = advanceMinutes.coerceIn(0, 720),
                ringtoneUri = ringtoneUri,
            ) ?: return@launch _uiState.update {
                it.copy(statusMessage = text(R.string.schedule_status_course_time_unresolved))
            }
            val dispatchSummary = syncTodaySystemClockAlarms(
                pluginId = state.pluginId,
                schedule = schedule,
                timingProfile = state.timingProfile,
                reason = ReminderSyncReason.RuleCreatedToday,
            )
            val courseTitle = schedule.dailySchedules
                .flatMap { it.courses }
                .firstOrNull { it.id == courseId }
                ?.title
            _uiState.update {
                it.copy(
                    selectionState = null,
                    statusMessage = systemAlarmSyncMessage(
                        successMessage = text(R.string.schedule_status_reminder_created, courseTitle ?: rule.ruleId.take(8)),
                        summary = dispatchSummary,
                    ),
                )
            }
        }
    }

    fun setCourseNote(course: CourseItem, text: String) {
        val repository = courseNoteRepository ?: return
        val accepted = when (val result = validateCourseNote(text)) {
            is CourseNoteInput.Accepted -> result.text
            is CourseNoteInput.TooLong -> {
                _uiState.update {
                    it.copy(statusMessage = text(R.string.schedule_status_note_too_long, result.limit, result.length))
                }
                return
            }
        }
        val courses = _uiState.value.noteMatchCourses()
        viewModelScope.launch {
            runCatching { repository.setNote(courses, course, accepted) }
                .onFailure { error ->
                    _uiState.update {
                        it.copy(statusMessage = error.message ?: text(R.string.schedule_status_note_save_failed))
                    }
                }
        }
    }

    private fun refreshCourseNoteIndex() {
        if (courseNoteRepository == null) return
        _uiState.update { state ->
            state.copy(courseNotes = resolveCourseNotes(state.noteMatchCourses(), storedCourseNotes))
        }
    }

    private fun reconcileCourseNotes() {
        val repository = courseNoteRepository ?: return
        if (storedCourseNotes.isEmpty()) return
        val courses = _uiState.value.noteMatchCourses()
        if (courses.isEmpty()) return
        viewModelScope.launch { runCatching { repository.reconcile(courses) } }
    }

    fun saveEvent(event: ScheduleEvent) {
        val repository = scheduleEventRepository ?: return
        viewModelScope.launch(ioDispatcher) { repository.upsert(event) }
    }

    /** Mark one session of a course as attended, missed or on leave; a null [status] clears the mark. */
    fun markAttendance(courseKey: String, date: String, status: com.x500x.cursimple.core.data.attendance.AttendanceStatus?) {
        val repository = attendanceRepository ?: return
        viewModelScope.launch(ioDispatcher) { repository.mark(courseKey, date, status) }
    }

    fun setAbsenceAllowance(courseKey: String, allowance: Int?) {
        val repository = attendanceRepository ?: return
        viewModelScope.launch(ioDispatcher) { repository.setAllowance(courseKey, allowance) }
    }

    fun saveMemo(note: MemoNote) {
        val repository = memoRepository ?: return
        viewModelScope.launch(ioDispatcher) { repository.upsert(note) }
    }

    suspend fun importMemos(notes: List<MemoNote>): Int =
        memoRepository?.importNotes(notes) ?: error("memo_repository_unavailable")

    fun removeMemo(noteId: String) {
        val repository = memoRepository ?: return
        viewModelScope.launch(ioDispatcher) { repository.remove(noteId) }
    }

    fun removeEvent(eventId: String) {
        val repository = scheduleEventRepository ?: return
        viewModelScope.launch(ioDispatcher) { repository.remove(eventId) }
    }

    internal fun removeLibraryEvents(termId: String, eventIds: Set<String>) {
        val repository = scheduleEventRepository ?: return
        viewModelScope.launch {
            try {
                withContext(ioDispatcher) { repository.removeFromLibrary(termId, eventIds) }
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                _uiState.update { it.copy(statusMessage = text(R.string.library_management_delete_failed)) }
            }
        }
    }

    internal fun reorderLibraryEvents(termId: String, orderedIds: List<String>) {
        val repository = scheduleEventRepository ?: return
        if (_uiState.value.eventLibraryReordering) return
        _uiState.update { it.copy(eventLibraryReordering = true) }
        viewModelScope.launch {
            try {
                withContext(ioDispatcher) { repository.reorderLibrary(termId, orderedIds) }
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                _uiState.update { it.copy(statusMessage = text(R.string.library_management_reorder_failed)) }
            } finally {
                _uiState.update { it.copy(eventLibraryReordering = false) }
            }
        }
    }

    fun addManualCourse(course: CourseItem) = addManualCourses(listOf(course))

    fun addManualCourses(courses: List<CourseItem>) {
        if (courses.isEmpty()) return
        viewModelScope.launch {
            manualCourseRepository.addCourses(courses)
            val dispatchSummary = reconcileTodaySystemClockAlarms(ReminderSyncReason.ScheduleChanged)
            _uiState.update {
                it.copy(
                    statusMessage = systemAlarmSyncMessage(
                        successMessage = text(R.string.schedule_status_course_added, courses.first().title),
                        summary = dispatchSummary,
                    ),
                )
            }
        }
    }

    fun reportCourseMoveBlocked() {
        _uiState.update { it.copy(statusMessage = text(R.string.schedule_status_move_blocked)) }
    }

    fun moveManualCourse(courseId: String, time: CourseTimeSlot) {
        viewModelScope.launch {
            applyManualCourseTime(courseId, time) {
                text(R.string.schedule_status_course_moved, text(weekdayNameRes(time.dayOfWeek)), time.startNode)
            }
        }
    }

    /**
     * Save edited plugin courses as same-ID manual overrides and rebuild period-bound reminder
     * rules.
     */
    fun updateManualCourse(course: CourseItem) {
        viewModelScope.launch {
            val alreadyManual = manualCourseRepository.manualCoursesFlow.first().any { it.id == course.id }
            if (alreadyManual) {
                manualCourseRepository.updateCourse(course)
            } else {
                manualCourseRepository.addCourse(course)
            }
            rebuildCourseScopedRules(course)
            val dispatchSummary = reconcileTodaySystemClockAlarms(ReminderSyncReason.ScheduleChanged)
            _uiState.update {
                it.copy(
                    statusMessage = systemAlarmSyncMessage(
                        successMessage = if (alreadyManual) {
                            text(R.string.schedule_status_course_updated, course.title)
                        } else {
                            text(R.string.schedule_status_course_overridden, course.title)
                        },
                        summary = dispatchSummary,
                    ),
                )
            }
        }
    }

    fun resizeManualCourse(courseId: String, time: CourseTimeSlot) {
        viewModelScope.launch {
            applyManualCourseTime(courseId, time) {
                val changed = text(R.string.schedule_status_course_span_changed, time.startNode, time.endNode)
                if (_uiState.value.timingProfile?.findSlot(time.startNode, time.endNode) == null) {
                    "$changed ${text(R.string.schedule_status_course_time_unresolved)}"
                } else {
                    changed
                }
            }
        }
    }

    /**
     * Persist moved courses as same-ID overrides; rebuild single-course and exam rules using
     * the new periods.
     */
    private suspend fun applyManualCourseTime(
        courseId: String,
        time: CourseTimeSlot,
        successMessage: (CourseItem) -> String,
    ) {
        val courses = manualCourseRepository.manualCoursesFlow.first()
        val manualTarget = courses.firstOrNull { it.id == courseId }
        val target = manualTarget
            ?: _uiState.value.schedule.allCoursesWith(emptyList()).firstOrNull { it.id == courseId }
        if (target == null) {
            _uiState.update { it.copy(statusMessage = text(R.string.schedule_status_move_manual_only)) }
            return
        }
        if (target.time == time) return
        val moved = target.movedTo(time)
        if (manualTarget != null) {
            manualCourseRepository.replaceAll(courses.map { if (it.id == courseId) moved else it })
        } else {
            manualCourseRepository.addCourse(moved)
        }
        rebuildCourseScopedRules(moved)
        val dispatchSummary = reconcileTodaySystemClockAlarms(ReminderSyncReason.ScheduleChanged)
        _uiState.update {
            it.copy(
                statusMessage = systemAlarmSyncMessage(
                    successMessage = successMessage(moved),
                    summary = dispatchSummary,
                ),
            )
        }
    }

    private suspend fun rebuildCourseScopedRules(course: CourseItem) {
        val affected = _uiState.value.reminderRules.filter {
            it.courseId == course.id && (it.isCourseReminderRule() || it.isExamReminderRule())
        }
        affected.forEach { rule ->
            val candidate = if (rule.isExamReminderRule()) {
                examReminderCandidateScope(course)
            } else {
                courseReminderCandidateScope(course)
            }
            reminderCoordinator.saveRule(rule.copy(firstCourseCandidate = candidate))
        }
    }

    /**
     * Delete manual records directly; plugin removal persists a hidden tombstone for reversible
     * masking.
     */
    fun restoreDeletedCourse(courseId: String) {
        viewModelScope.launch(ioDispatcher) { manualCourseRepository.restoreCourse(courseId) }
    }

    fun clearDeletedCourses() {
        viewModelScope.launch(ioDispatcher) { manualCourseRepository.clearDeletedCourses() }
    }

    fun removeManualCourse(courseId: String) {
        viewModelScope.launch {
            val manual = manualCourseRepository.manualCoursesFlow.first()
            val manualCourse = manual.firstOrNull { it.id == courseId }
            val pluginCourse = _uiState.value.schedule
                ?.allCoursesWith(emptyList())
                ?.firstOrNull { it.id == courseId }
            val hiddenCourse = courseToHideWhenRemoving(manualCourse, pluginCourse)
            if (pluginCourse != null && hiddenCourse != null) {
                manualCourseRepository.replaceAll(
                    manual.map { if (it.id == courseId) hiddenCourse else it }
                        .let { courses -> if (manualCourse == null) courses + hiddenCourse else courses },
                )
            } else {
                manualCourseRepository.removeCourse(courseId)
            }
            val dispatchSummary = reconcileTodaySystemClockAlarms(ReminderSyncReason.ScheduleChanged)
            _uiState.update {
                it.copy(
                    statusMessage = systemAlarmSyncMessage(
                        successMessage = text(R.string.schedule_status_manual_course_removed),
                        summary = dispatchSummary,
                    ),
                )
            }
        }
    }

    /** Remove one real teaching-week occurrence without creating a temporary-cancel mark. */
    fun removeCourseOccurrence(
        course: CourseItem,
        date: LocalDate,
        termStart: LocalDate?,
        maxWeekCount: Int,
    ) {
        val week = termStart?.let { runCatching { resolveTermWeekNumber(it, date) }.getOrNull() }
            ?.takeIf { it in 1..maxWeekCount }
            ?: return
        viewModelScope.launch {
            val manual = manualCourseRepository.manualCoursesFlow.first()
            val current = manual.firstOrNull { it.id == course.id }
            val base = current ?: course
            val coveredWeeks = base.weeks.ifEmpty { (1..maxWeekCount).toList() }
            if (week !in coveredWeeks) return@launch
            val remainingWeeks = coveredWeeks.filterNot { it == week }
            val replacement = if (remainingWeeks.isEmpty()) {
                base.copy(weeks = emptyList(), hidden = true)
            } else {
                base.copy(weeks = remainingWeeks, hidden = false)
            }
            val next = if (current == null) {
                manual + replacement
            } else {
                manual.map { if (it.id == course.id) replacement else it }
            }
            manualCourseRepository.replaceAll(next)
            reconcileTodaySystemClockAlarms(ReminderSyncReason.ScheduleChanged)
        }
    }

    /** Hide synced originals even when they have a manual edit. */
    internal fun removeLibraryCourses(termId: String, courseIds: Set<String>) {
        val originals = _uiState.value.schedule.allCoursesWith(emptyList()).filter { it.id in courseIds }
        viewModelScope.launch {
            try {
                withContext(ioDispatcher) { manualCourseRepository.removeFromLibrary(termId, courseIds, originals) }
                val dispatchSummary = reconcileTodaySystemClockAlarms(ReminderSyncReason.ScheduleChanged)
                _uiState.update {
                    it.copy(
                        statusMessage = systemAlarmSyncMessage(
                            successMessage = text(R.string.schedule_status_manual_course_removed),
                            summary = dispatchSummary,
                        ),
                    )
                }
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                _uiState.update { it.copy(statusMessage = text(R.string.library_management_delete_failed)) }
            }
        }
    }

    fun restoreHiddenCourse(courseId: String) {
        viewModelScope.launch {
            manualCourseRepository.removeCourse(courseId)
            val dispatchSummary = reconcileTodaySystemClockAlarms(ReminderSyncReason.ScheduleChanged)
            _uiState.update {
                it.copy(
                    statusMessage = systemAlarmSyncMessage(
                        successMessage = text(R.string.schedule_status_course_restored),
                        summary = dispatchSummary,
                    ),
                )
            }
        }
    }

    /** Keeps the tombstone so the course stays deleted; only its restore entry goes away. */
    fun purgeHiddenCourse(courseId: String) {
        viewModelScope.launch {
            val tombstone = manualCourseRepository.manualCoursesFlow.first()
                .firstOrNull { it.id == courseId && it.hidden } ?: return@launch
            manualCourseRepository.updateCourse(tombstone.copy(purged = true))
            _uiState.update { it.copy(statusMessage = text(R.string.schedule_status_course_purged)) }
        }
    }

    fun createReminderForCourses(
        courseIds: Set<String>,
        advanceMinutes: Int,
        ringtoneUri: String?,
    ) {
        if (courseIds.isEmpty()) return
        val state = _uiState.value
        viewModelScope.launch {
            var successCount = 0
            val failedTitles = mutableListOf<String>()
            courseIds.forEach { id ->
                val current = _uiState.value
                val rule = createCourseReminderRule(
                    state = current,
                    courseId = id,
                    advanceMinutes = advanceMinutes.coerceIn(0, 720),
                    ringtoneUri = ringtoneUri,
                )
                if (rule != null) {
                    successCount++
                } else {
                    failedTitles += courseTitleById(current, id) ?: id
                }
            }
            val successMessage = resources.bulkReminderStatusText(
                bulkReminderStatusMessage(
                    successCount = successCount,
                    failedTitles = failedTitles,
                    hasTimingProfile = _uiState.value.timingProfile != null,
                ),
            )
            val schedule = reminderSchedule(state)
            if (schedule != null) {
                val dispatchSummary = syncTodaySystemClockAlarms(
                    pluginId = state.pluginId,
                    schedule = schedule,
                    timingProfile = state.timingProfile,
                    reason = ReminderSyncReason.RuleCreatedToday,
                )
                _uiState.update {
                    it.copy(
                        statusMessage = systemAlarmSyncMessage(
                            successMessage = successMessage,
                            summary = dispatchSummary,
                        ),
                    )
                }
            } else {
                _uiState.update { it.copy(statusMessage = text(R.string.schedule_status_bulk_reminder_no_schedule, successMessage)) }
            }
        }
    }

    fun clearManualCourses() {
        viewModelScope.launch {
            manualCourseRepository.replaceAll(emptyList())
            val dispatchSummary = reconcileTodaySystemClockAlarms(ReminderSyncReason.ScheduleChanged)
            _uiState.update {
                it.copy(
                    statusMessage = systemAlarmSyncMessage(
                        successMessage = text(R.string.schedule_status_manual_cleared),
                        summary = dispatchSummary,
                    ),
                )
            }
        }
    }

    fun clearImportedSchedule() {
        viewModelScope.launch {
            scheduleRepository.clearSchedule()
            val dispatchSummary = reconcileTodaySystemClockAlarms(ReminderSyncReason.ScheduleChanged)
            _uiState.update {
                it.copy(
                    schedule = null,
                    statusMessage = systemAlarmSyncMessage(
                        successMessage = text(R.string.schedule_status_imported_cleared),
                        summary = dispatchSummary,
                    ),
                )
            }
        }
    }

    fun clearAllSchedules() {
        viewModelScope.launch {
            val ruleIds = _uiState.value.reminderRules.map { it.ruleId }
            ruleIds.forEach { reminderCoordinator.deleteRule(it) }
            reminderCoordinator.clearSystemAlarmRecords()
            manualCourseRepository.replaceAll(emptyList())
            scheduleRepository.clearSchedule()
            _uiState.update {
                it.copy(
                    schedule = null,
                    statusMessage = text(R.string.schedule_status_all_cleared),
                    selectionState = null,
                )
            }
        }
    }

    /** Non-null [asNewTermNamed] creates a separate term before saving imported data. */
    fun applyImportedSchedule(
        schedule: TermSchedule?,
        manualCourses: List<CourseItem>,
        asNewTermNamed: String? = null,
        onComplete: (Result<Pair<Int, Int>>) -> Unit = {},
    ) {
        viewModelScope.launch {
            runCatching {
                if (!asNewTermNamed.isNullOrBlank()) {
                    createTermAndActivate(asNewTermNamed)
                }
                writeImportedSchedule(schedule?.asExternalImport(), manualCourses)
            }.let(onComplete)
        }
    }

    /** Save identical or initial imports directly; ask only when replacing changed content. */
    private suspend fun stageImportedSchedule(
        schedule: TermSchedule?,
        manualCourses: List<CourseItem>?,
        timingProfile: TermTimingProfile? = null,
        suggestedTermName: String = "",
        importedTimingProfileName: String? = null,
    ): Boolean {
        val current = _uiState.value.schedule
        val diff = diffSchedules(current, schedule)
        val currentIsEmpty = current == null ||
            current.dailySchedules.all { day -> day.courses.none { !it.hidden } }
        if (currentIsEmpty || !diff.hasChanges) {
            writeImportedSchedule(schedule, manualCourses)
            if (importedTimingProfileName != null && timingProfile != null) {
                onSchoolTimingImported(importedTimingProfileName, timingProfile)
            }
            return false
        }
        _uiState.update {
            it.copy(
                pendingImport = PendingScheduleImport(
                    schedule = schedule,
                    manualCourses = manualCourses,
                    timingProfile = timingProfile,
                    diff = diff,
                    suggestedTermName = suggestedTermName,
                    importedTimingProfileName = importedTimingProfileName,
                ),
            )
        }
        return true
    }

    fun confirmPendingImportOverwrite() {
        val pending = _uiState.value.pendingImport ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(pendingImport = null) }
            runCatching {
                writeImportedSchedule(pending.schedule, pending.manualCourses)
                completePendingImportTiming(pending)
            }
                .onSuccess {
                    _uiState.update { state ->
                        state.copy(
                            schedule = pending.schedule ?: state.schedule,
                            statusMessage = text(R.string.schedule_status_import_overwritten),
                        )
                    }
                }
                .onFailure { error ->
                    _uiState.update {
                        it.copy(statusMessage = text(R.string.schedule_status_import_failed, error.message.orEmpty()))
                    }
                }
        }
    }

    fun confirmPendingImportAsNewTerm(termName: String) {
        val pending = _uiState.value.pendingImport ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(pendingImport = null) }
            runCatching {
                createTermAndActivate(termName)
                writeImportedSchedule(pending.schedule, pending.manualCourses)
                completePendingImportTiming(pending)
            }
                .onSuccess {
                    _uiState.update { state ->
                        state.copy(
                            schedule = pending.schedule ?: state.schedule,
                            statusMessage = text(R.string.schedule_status_import_new_term, termName),
                        )
                    }
                }
                .onFailure { error ->
                    _uiState.update {
                        it.copy(statusMessage = text(R.string.schedule_status_import_failed, error.message.orEmpty()))
                    }
                }
        }
    }

    fun dismissPendingImport() {
        _uiState.update { it.copy(pendingImport = null) }
    }

    private suspend fun completePendingImportTiming(pending: PendingScheduleImport) {
        val profile = pending.timingProfile ?: return
        pending.importedTimingProfileName?.let { onSchoolTimingImported(it, profile) }
        val schedule = mergeManualCoursesForReminders(pending.schedule, _uiState.value.manualCourses)
        if (schedule != null) {
            syncTodaySystemClockAlarms(
                pluginId = _uiState.value.pluginId,
                schedule = schedule,
                timingProfile = profile,
                reason = ReminderSyncReason.ScheduleChanged,
            )
        }
        onSyncCompleted(profile)
    }

    private suspend fun writeImportedSchedule(
        schedule: TermSchedule?,
        manualCourses: List<CourseItem>?,
    ): Pair<Int, Int> {
        if (schedule != null) {
            scheduleRepository.saveSchedule(schedule)
        }
        if (manualCourses != null) {
            manualCourseRepository.replaceAll(manualCourses)
        }
        reconcileTodaySystemClockAlarms(ReminderSyncReason.ScheduleChanged)
        val importedCourseCount = schedule?.dailySchedules?.sumOf { it.courses.size } ?: 0
        return importedCourseCount to (manualCourses?.size ?: 0)
    }

    fun removeReminderRule(ruleId: String) {
        viewModelScope.launch {
            reminderCoordinator.deleteRule(ruleId)
            _uiState.update { it.copy(statusMessage = text(R.string.schedule_status_rule_deleted)) }
        }
    }

    fun saveExamReminder(
        enabled: Boolean,
        advanceMinutes: Int,
        ringtoneUri: String?,
    ) {
        val state = _uiState.value
        val pluginId = state.pluginId
        if (pluginId.isBlank()) {
            _uiState.update { it.copy(statusMessage = text(R.string.schedule_status_select_plugin_exam)) }
            return
        }
        viewModelScope.launch {
            val schedule = currentReminderSchedule()
            val timingProfile = _uiState.value.timingProfile ?: resolveTimingProfile()
            val pluginRules = reminderCoordinator.getRules().filter { it.pluginId == pluginId }
            pluginRules.filter { it.isLegacyExamLabelRule() }
                .forEach { reminderCoordinator.deleteRule(it.ruleId) }
            val exams = schedule?.dailySchedules.orEmpty()
                .flatMap { it.courses }
                .filter { it.category == CourseCategory.Exam }
            val examIds = exams.mapTo(mutableSetOf()) { it.id }
            val existingExamRules = pluginRules.filter { it.isExamReminderRule() }
            existingExamRules.filter { it.courseId.orEmpty() !in examIds }
                .forEach { reminderCoordinator.deleteRule(it.ruleId) }

            val coveredTitles = mutableListOf<String>()
            val unresolvedTitles = mutableListOf<String>()
            if (!enabled) {
                existingExamRules.filter { it.courseId.orEmpty() in examIds }
                    .forEach { reminderCoordinator.deleteRule(it.ruleId) }
            } else {
                val existingByCourse = existingExamRules.associateBy { it.courseId.orEmpty() }
                val now = OffsetDateTime.now().toString()
                exams.forEach { exam ->
                    if (timingProfile?.findSlot(exam.time.startNode, exam.time.endNode) == null) {
                        unresolvedTitles += exam.title
                        return@forEach
                    }
                    reminderCoordinator.saveRule(
                        buildExamReminderRule(
                            existing = existingByCourse[exam.id],
                            course = exam,
                            pluginId = pluginId,
                            advanceMinutes = advanceMinutes.coerceIn(0, 720),
                            ringtoneUri = ringtoneUri,
                            now = now,
                            newRuleId = UUID.randomUUID().toString(),
                        ),
                    )
                    coveredTitles += exam.title
                }
            }

            val successMessage = resources.examReminderStatusText(
                examReminderStatusMessage(
                    enabled = enabled,
                    coveredCount = coveredTitles.size,
                    unresolvedTitles = unresolvedTitles,
                ),
            )
            if (schedule != null) {
                val dispatchSummary = syncTodaySystemClockAlarms(
                    pluginId = pluginId,
                    schedule = schedule,
                    timingProfile = timingProfile,
                    reason = ReminderSyncReason.RuleCreatedToday,
                )
                _uiState.update {
                    it.copy(
                        statusMessage = systemAlarmSyncMessage(
                            successMessage = successMessage,
                            summary = dispatchSummary,
                        ),
                    )
                }
            } else {
                _uiState.update { it.copy(statusMessage = successMessage) }
            }
        }
    }

    fun muteExamReminder(courseId: String) {
        updateExamMute(courseId = courseId, muted = true)
    }

    fun restoreExamReminder(courseId: String) {
        updateExamMute(courseId = courseId, muted = false)
    }

    fun removeAlarmRecord(alarmKey: String, backend: ReminderAlarmBackend) {
        viewModelScope.launch {
            val result = reminderCoordinator.deleteAlarmRecord(alarmKey, backend)
            _uiState.update {
                it.copy(statusMessage = if (result.succeeded) result.displayText() else text(R.string.schedule_status_alarm_cancel_failed, result.displayText()))
            }
        }
    }

    fun setAppAlarmEnabled(alarmKey: String, enabled: Boolean) {
        viewModelScope.launch {
            val result = reminderCoordinator.setAppAlarmEnabled(alarmKey, enabled)
            _uiState.update {
                it.copy(statusMessage = if (result.succeeded) result.displayText() else text(R.string.schedule_status_alarm_toggle_failed, result.displayText()))
            }
        }
    }

    fun updateAppAlarmSettings(alarmKey: String, settings: EditableAppAlarmSettings) {
        viewModelScope.launch {
            val result = reminderCoordinator.updateAppAlarmSettings(alarmKey, settings)
            _uiState.update {
                it.copy(statusMessage = if (result.succeeded) text(R.string.schedule_status_alarm_settings_updated) else text(R.string.schedule_status_alarm_settings_failed, result.displayText()))
            }
        }
    }

    fun createManualAppAlarm(
        triggerAtMillis: Long,
        title: String,
        message: String,
        settings: EditableAppAlarmSettings,
    ) {
        val pluginId = _uiState.value.pluginId.ifBlank { "manual" }
        viewModelScope.launch {
            val result = reminderCoordinator.createManualAppAlarm(
                pluginId = pluginId,
                triggerAtMillis = triggerAtMillis,
                title = title.ifBlank { text(ReminderR.string.reminder_manual_alarm_default_title) },
                message = message.ifBlank { text(ReminderR.string.reminder_manual_alarm_default_message) },
                settings = settings,
            )
            _uiState.update {
                it.copy(statusMessage = if (result.succeeded) text(R.string.schedule_status_manual_alarm_created) else text(R.string.schedule_status_manual_alarm_failed, result.displayText()))
            }
        }
    }

    private fun updateExamMute(courseId: String, muted: Boolean) {
        val state = _uiState.value
        val pluginId = state.pluginId
        if (pluginId.isBlank()) {
            _uiState.update { it.copy(statusMessage = text(R.string.schedule_status_select_plugin_exam_mute)) }
            return
        }
        val rule = state.reminderRules.firstOrNull {
            it.pluginId == pluginId && it.isExamReminderRule() && it.courseId == courseId
        }
        if (rule == null) {
            _uiState.update { it.copy(statusMessage = text(R.string.schedule_status_enable_exam_first)) }
            return
        }
        val courseTitle = courseTitleById(state, courseId)
        viewModelScope.launch {
            val nextMutedCourseIds = if (muted) {
                (rule.mutedCourseIds + courseId).distinct()
            } else {
                rule.mutedCourseIds.filterNot { it == courseId }
            }
            reminderCoordinator.saveRule(
                rule.copy(
                    mutedCourseIds = nextMutedCourseIds,
                    updatedAt = OffsetDateTime.now().toString(),
                ),
            )
            reminderCoordinator.setRuleEnabled(rule.ruleId, !muted)
            val schedule = currentReminderSchedule()
            val summary = if (schedule != null) {
                syncTodaySystemClockAlarms(
                    pluginId = pluginId,
                    schedule = schedule,
                    timingProfile = _uiState.value.timingProfile,
                    reason = ReminderSyncReason.ScheduleChanged,
                )
            } else {
                emptySystemAlarmSyncSummary()
            }
            val label = courseTitle ?: text(R.string.schedule_status_exam_fallback_label)
            _uiState.update {
                it.copy(
                    statusMessage = systemAlarmSyncMessage(
                        successMessage = if (muted) {
                            text(R.string.schedule_status_exam_muted, label)
                        } else {
                            text(R.string.schedule_status_exam_restored, label)
                        },
                        summary = summary,
                    ),
                )
            }
        }
    }

    fun refreshReminderAlarmsNow() {
        viewModelScope.launch {
            // Restore manual alarm registrations alongside schedule-derived ones after force-stop.
            runCatching { reminderCoordinator.recreateAppManagedAlarmsFromRegistry() }
            val summary = reconcileTodaySystemClockAlarms(ReminderSyncReason.ScheduleChanged)
            _uiState.update {
                it.copy(
                    statusMessage = systemAlarmSyncMessage(
                        successMessage = text(R.string.schedule_status_alarms_refreshed),
                        summary = summary,
                    ),
                )
            }
        }
    }

    fun saveLabelReminderRule(
        ruleId: String?,
        displayName: String,
        enabled: Boolean,
        advanceMinutes: Int,
        ringtoneUri: String?,
        conditions: List<ReminderLabelCondition>,
        actions: List<ReminderLabelAction>,
    ) {
        val state = _uiState.value
        val pluginId = state.pluginId
        if (pluginId.isBlank()) {
            _uiState.update { it.copy(statusMessage = text(R.string.schedule_status_select_plugin_rule)) }
            return
        }
        val isNewRule = ruleId == null
        viewModelScope.launch {
            val rule = reminderCoordinator.upsertLabelRule(
                pluginId = pluginId,
                ruleId = ruleId,
                displayName = displayName,
                enabled = enabled,
                advanceMinutes = advanceMinutes.coerceIn(0, 720),
                ringtoneUri = ringtoneUri,
                labelConditions = conditions,
                labelActions = actions,
            )
            val schedule = currentReminderSchedule()
            val timingProfile = _uiState.value.timingProfile ?: resolveTimingProfile()
            val summary = if (schedule != null) {
                if (isNewRule) {
                    onAlarmSyncChecked()
                    reminderCoordinator.syncNearestAlarmForRule(
                        pluginId = pluginId,
                        ruleId = rule.ruleId,
                        schedule = schedule,
                        timingProfile = timingProfile,
                        reason = ReminderSyncReason.RuleCreatedToday,
                    )
                } else {
                    syncTodaySystemClockAlarms(
                        pluginId = pluginId,
                        schedule = schedule,
                        timingProfile = timingProfile,
                        reason = ReminderSyncReason.RuleCreatedToday,
                    )
                }
            } else {
                emptySystemAlarmSyncSummary()
            }
            _uiState.update {
                it.copy(
                    statusMessage = systemAlarmSyncMessage(
                        successMessage = text(R.string.schedule_status_rule_saved, rule.displayName ?: rule.ruleId.take(8)),
                        summary = summary,
                    ),
                )
            }
        }
    }

    fun setReminderRuleEnabled(ruleId: String, enabled: Boolean) {
        viewModelScope.launch {
            reminderCoordinator.setRuleEnabled(ruleId, enabled)
            val summary = reconcileTodaySystemClockAlarms(ReminderSyncReason.ScheduleChanged)
            _uiState.update {
                it.copy(
                    statusMessage = systemAlarmSyncMessage(
                        successMessage = if (enabled) text(R.string.schedule_status_rule_enabled) else text(R.string.schedule_status_rule_disabled),
                        summary = summary,
                    ),
                )
            }
        }
    }

    fun savePlaceholderCourse(
        courseId: String?,
        label: String,
        startTime: String,
        endTime: String,
        weeks: List<Int>,
        daysOfWeek: List<Int>,
        title: String?,
    ) {
        val normalizedLabel = label.trim()
        if (normalizedLabel.isBlank()) {
            _uiState.update { it.copy(statusMessage = text(R.string.schedule_status_placeholder_name_empty)) }
            return
        }
        val id = courseId ?: "placeholder-${UUID.randomUUID()}"
        val groupId = id.placeholderGroupId()
        val days = daysOfWeek.filter { it in 1..7 }.distinct().sorted().ifEmpty { (1..5).toList() }
        viewModelScope.launch {
            val existing = manualCourseRepository.manualCoursesFlow.first()
                .filterNot { it.id.placeholderGroupId() == groupId }
            val placeholders = days.map { day ->
                CourseItem(
                    id = if (days.size == 1) groupId else "$groupId-$day",
                    title = title?.takeIf { it.isNotBlank() } ?: normalizedLabel,
                    weeks = weeks.distinct().sorted(),
                    time = CourseTimeSlot(dayOfWeek = day, startNode = 1, endNode = 1),
                    reminderOnly = true,
                    slotLabelOverride = normalizedLabel,
                    reminderStartTime = startTime,
                    reminderEndTime = endTime,
                )
            }
            manualCourseRepository.replaceAll(existing + placeholders)
            val summary = reconcileTodaySystemClockAlarms(ReminderSyncReason.ScheduleChanged)
            _uiState.update {
                it.copy(
                    statusMessage = systemAlarmSyncMessage(
                        successMessage = text(R.string.schedule_status_placeholder_saved, normalizedLabel),
                        summary = summary,
                    ),
                )
            }
        }
    }

    fun deletePlaceholderCourse(courseId: String) {
        viewModelScope.launch {
            val groupId = courseId.placeholderGroupId()
            val next = manualCourseRepository.manualCoursesFlow.first()
                .filterNot { it.id.placeholderGroupId() == groupId }
            manualCourseRepository.replaceAll(next)
            val summary = reconcileTodaySystemClockAlarms(ReminderSyncReason.ScheduleChanged)
            _uiState.update {
                it.copy(
                    statusMessage = systemAlarmSyncMessage(
                        successMessage = text(R.string.schedule_status_placeholder_deleted),
                        summary = summary,
                    ),
                )
            }
        }
    }

    fun saveCustomOccupancy(
        occupancyId: String?,
        name: String,
        timeRange: ReminderTimeRange,
        daysOfWeek: List<Int>,
        weeks: List<Int>,
        includeDates: List<String>,
        excludeDates: List<String>,
        linkedNodeRange: ReminderNodeRange?,
    ) {
        val state = _uiState.value
        val pluginId = state.pluginId
        if (pluginId.isBlank()) {
            _uiState.update { it.copy(statusMessage = text(R.string.schedule_status_select_plugin_occupancy)) }
            return
        }
        viewModelScope.launch {
            val occupancy = reminderCoordinator.upsertCustomOccupancy(
                pluginId = pluginId,
                occupancyId = occupancyId,
                name = name,
                timeRange = timeRange,
                daysOfWeek = daysOfWeek,
                weeks = weeks,
                includeDates = includeDates,
                excludeDates = excludeDates,
                linkedNodeRange = linkedNodeRange,
            )
            val summary = reconcileTodaySystemClockAlarms(ReminderSyncReason.ScheduleChanged)
            _uiState.update {
                it.copy(
                    statusMessage = systemAlarmSyncMessage(
                        successMessage = text(R.string.schedule_status_occupancy_saved, occupancy.name),
                        summary = summary,
                    ),
                )
            }
        }
    }

    fun removeCustomOccupancy(occupancyId: String) {
        viewModelScope.launch {
            reminderCoordinator.removeCustomOccupancy(occupancyId)
            val summary = reconcileTodaySystemClockAlarms(ReminderSyncReason.ScheduleChanged)
            _uiState.update {
                it.copy(
                    statusMessage = systemAlarmSyncMessage(
                        successMessage = text(R.string.schedule_status_occupancy_deleted),
                        summary = summary,
                    ),
                )
            }
        }
    }

    private suspend fun syncTodaySystemClockAlarms(
        pluginId: String,
        schedule: TermSchedule,
        timingProfile: TermTimingProfile?,
        reason: ReminderSyncReason,
    ): SystemAlarmSyncSummary {
        val profile = timingProfile ?: resolveTimingProfile() ?: return emptySystemAlarmSyncSummary()
        onAlarmSyncChecked()
        return reminderCoordinator.syncAlarmsForWindow(
            pluginId = pluginId,
            schedule = schedule,
            timingProfile = profile,
            window = ReminderSyncWindows.todayFromNow(profile),
            reason = reason,
        )
    }

    private suspend fun reconcileTodaySystemClockAlarms(reason: ReminderSyncReason): SystemAlarmSyncSummary {
        val pluginId = _uiState.value.pluginId
        val schedule = currentReminderSchedule()
        if (schedule == null) {
            reminderCoordinator.clearSystemAlarmRecords()
            return emptySystemAlarmSyncSummary()
        }
        return syncTodaySystemClockAlarms(
            pluginId = pluginId,
            schedule = schedule,
            timingProfile = _uiState.value.timingProfile,
            reason = reason,
        )
    }

    private fun systemAlarmSyncMessage(
        successMessage: String,
        summary: SystemAlarmSyncSummary,
    ): String {
        val details = buildList {
            if (summary.expiredRecordClearedCount > 0) {
                add(quantityText(R.plurals.schedule_status_alarm_expired_cleared, summary.expiredRecordClearedCount))
            }
            if (summary.dismissedCount > 0) {
                add(quantityText(R.plurals.schedule_status_alarm_dismissed, summary.dismissedCount))
            }
            if (summary.dismissFailedCount > 0) {
                add(quantityText(R.plurals.schedule_status_alarm_dismiss_failed, summary.dismissFailedCount))
            }
            if (summary.createdCount > 0) {
                add(quantityText(R.plurals.schedule_status_alarm_created_count, summary.createdCount))
            }
            if (summary.skippedExistingCount > 0) {
                add(quantityText(R.plurals.schedule_status_alarm_skipped_existing, summary.skippedExistingCount))
            }
            if (summary.skippedUnrepresentableCount > 0) {
                add(quantityText(R.plurals.schedule_status_alarm_skipped_unrepresentable, summary.skippedUnrepresentableCount))
            }
            if (summary.failedCount > 0) {
                add(
                    text(
                        R.string.schedule_status_alarm_failed_count,
                        summary.failedCount,
                        summary.results.first { !it.succeeded }.displayText(),
                    ),
                )
            }
        }
        return if (details.isEmpty()) {
            // Show the empty-export message only when alarm records already exist.
            if (_uiState.value.systemAlarmRecords.isEmpty()) {
                successMessage
            } else {
                text(R.string.schedule_status_alarm_sync_none, successMessage)
            }
        } else {
            text(
                R.string.schedule_status_alarm_sync_details,
                successMessage,
                details.joinToString(text(R.string.schedule_status_alarm_detail_separator)),
            )
        }
    }

    private suspend fun currentReminderSchedule(): TermSchedule? {
        val schedule = scheduleRepository.scheduleFlow.first()
        val manualCourses = manualCourseRepository.manualCoursesFlow.first()
        return mergeManualCoursesForReminders(schedule, manualCourses)
    }

    private suspend fun loadPluginPresentation(pluginId: String) {
        runCatching {
            val schema = pluginManager.loadUiSchema(pluginId)
            val timingProfile = normalizeTimingProfile(pluginManager.loadTimingProfile(pluginId))
            // Display only persisted timing-profile data so rejected plugin defaults cannot diverge from widgets and reminders.
            _uiState.update { it.copy(uiSchema = schema) }
            // Storage decides whether plugin timing can replace the user-managed profile.
            if (timingProfile != null) {
                onSyncCompleted(timingProfile)
            }
        }.onFailure { error ->
            PluginLogger.error(
                "plugin.presentation.load.failure",
                mapOf("pluginId" to pluginId),
                error,
            )
        }
    }

    private suspend fun handleExecutionResult(result: WorkflowExecutionResult, startedAt: Long = System.currentTimeMillis()) {
        when (result) {
            is WorkflowExecutionResult.Success -> {
                val schedule = try {
                    validatePluginSchedule(result.schedule)
                } catch (error: CancellationException) {
                    throw error
                } catch (error: Throwable) {
                    PluginLogger.error(
                        "plugin.schedule.result.validation_failure",
                        mapOf(
                            "pluginId" to _uiState.value.pluginId,
                            "dailyScheduleCount" to result.schedule.dailySchedules.size,
                            "courseCount" to result.schedule.dailySchedules.sumOf { it.courses.size },
                            "elapsedMs" to (System.currentTimeMillis() - startedAt),
                        ),
                        error,
                    )
                    val detail = resources.scheduleValidationErrorText(error)
                        ?: error.message
                        ?: text(R.string.schedule_status_sync_invalid_schedule)
                    _uiState.update {
                        it.copy(
                            isSyncing = false,
                            pendingWebSession = null,
                            statusMessage = text(R.string.schedule_status_sync_failed, detail),
                        )
                    }
                    return
                }
                var syncedTimingProfile: TermTimingProfile? = null
                var awaitingImportDecision = false
                val schoolName = _uiState.value.pendingWebSession
                    ?.takeIf { it.pluginId == SchoolPortalCatalog.PLUGIN_ID }?.title
                try {
                    syncedTimingProfile = normalizeTimingProfile(result.timingProfile)
                    // Review changed imports before replacement; identical and initial imports save directly.
                    awaitingImportDecision = withContext(ioDispatcher) {
                        stageImportedSchedule(
                            schedule = schedule,
                            manualCourses = null,
                            timingProfile = syncedTimingProfile,
                            suggestedTermName = text(R.string.schedule_import_new_term_default),
                            importedTimingProfileName = schoolName,
                        )
                    }
                    if (!awaitingImportDecision) {
                        syncTodaySystemClockAlarms(
                            pluginId = _uiState.value.pluginId,
                            schedule = mergeManualCoursesForReminders(schedule, _uiState.value.manualCourses) ?: schedule,
                            timingProfile = syncedTimingProfile,
                            reason = ReminderSyncReason.ScheduleChanged,
                        )
                        onSyncCompleted(syncedTimingProfile)
                    }
                } catch (error: CancellationException) {
                    throw error
                } catch (error: Throwable) {
                    PluginLogger.error(
                        "plugin.schedule.result.persistence_failure",
                        mapOf(
                            "pluginId" to _uiState.value.pluginId,
                            "dailyScheduleCount" to schedule.dailySchedules.size,
                            "courseCount" to schedule.dailySchedules.sumOf { it.courses.size },
                            "elapsedMs" to (System.currentTimeMillis() - startedAt),
                        ),
                        error,
                    )
                    _uiState.update {
                        it.copy(
                            isSyncing = false,
                            pendingWebSession = null,
                            statusMessage = text(R.string.schedule_status_sync_failed, error.message ?: text(R.string.schedule_status_sync_postprocess_failed)),
                        )
                    }
                    return
                }
                onSyncSucceeded(_uiState.value.pluginId)
                PluginLogger.info(
                    "plugin.schedule.result.success",
                    mapOf(
                        "pluginId" to _uiState.value.pluginId,
                        "dailyScheduleCount" to schedule.dailySchedules.size,
                        "courseCount" to schedule.dailySchedules.sumOf { it.courses.size },
                        "messageCount" to result.messages.size,
                        "recommendationCount" to result.recommendations.size,
                        "hasTimingProfile" to (syncedTimingProfile != null),
                        "elapsedMs" to (System.currentTimeMillis() - startedAt),
                    ),
                )
                _uiState.update {
                    val generalImport = it.pendingWebSession?.pluginId == SchoolPortalCatalog.PLUGIN_ID
                    it.copy(
                        isSyncing = false,
                        pendingWebSession = null,
                        schedule = if (awaitingImportDecision) it.schedule else schedule,
                        uiSchema = result.uiSchema,
                        timingProfile = syncedTimingProfile ?: it.timingProfile,
                        alarmRecommendations = result.recommendations,
                        messages = result.messages,
                        missingComponents = emptyList(),
                        statusMessage = when {
                            awaitingImportDecision -> null
                            generalImport -> text(R.string.school_portal_import_done)
                            else -> text(R.string.schedule_status_sync_completed)
                        },
                        // Staying on the import page keeps the result visible where the user started.
                        syncCompletedCount = if (awaitingImportDecision || generalImport) {
                            it.syncCompletedCount
                        } else {
                            it.syncCompletedCount + 1
                        },
                    )
                }
            }

            is WorkflowExecutionResult.NeedsComponents -> {
                val componentIds = result.components.joinToString { it.id }
                PluginLogger.warn(
                    "plugin.schedule.result.needs_components",
                    mapOf(
                        "pluginId" to result.pluginId,
                        "componentCount" to result.components.size,
                        "componentIds" to componentIds,
                        "elapsedMs" to (System.currentTimeMillis() - startedAt),
                    ),
                )
                _uiState.update {
                    it.copy(
                        isSyncing = false,
                        pendingWebSession = null,
                        missingComponents = result.components,
                        messages = listOf(result.message),
                        statusMessage = if (componentIds.isBlank()) {
                            result.message
                        } else {
                            text(R.string.schedule_status_missing_components, result.message, componentIds)
                        },
                    )
                }
            }

            is WorkflowExecutionResult.AwaitingWebSession -> {
                PluginLogger.info(
                    "plugin.schedule.result.awaiting_web_session",
                    mapOf(
                        "pluginId" to result.request.pluginId,
                        "sessionId" to result.request.sessionId,
                        "startUrl" to PluginLogger.sanitizeUrl(result.request.startUrl),
                        "allowedHostCount" to result.request.allowedHosts.size,
                        "messageCount" to result.messages.size,
                        "elapsedMs" to (System.currentTimeMillis() - startedAt),
                    ),
                )
                _uiState.update {
                    it.copy(
                        isSyncing = false,
                        pendingWebSession = result.request,
                        uiSchema = result.uiSchema,
                        messages = result.messages,
                        missingComponents = emptyList(),
                        statusMessage = text(R.string.schedule_status_web_session_pending),
                    )
                }
            }

            is WorkflowExecutionResult.Failure -> {
                PluginLogger.warn(
                    "plugin.schedule.result.failure",
                    mapOf(
                        "pluginId" to _uiState.value.pluginId,
                        "failureMessage" to result.message,
                        "elapsedMs" to (System.currentTimeMillis() - startedAt),
                    ),
                )
                _uiState.update {
                    it.copy(
                        isSyncing = false,
                        pendingWebSession = null,
                        missingComponents = emptyList(),
                        statusMessage = text(R.string.schedule_status_sync_failed, result.message),
                    )
                }
            }
        }
    }

    private suspend fun createCourseReminderRule(
        state: ScheduleUiState,
        courseId: String,
        advanceMinutes: Int,
        ringtoneUri: String?,
    ): ReminderRule? {
        val timingProfile = state.timingProfile ?: return null
        val course = state.schedule.allCoursesWith(state.manualCourses)
            .firstOrNull { it.id == courseId }
            ?: return null
        if (timingProfile.findSlot(course.time.startNode, course.time.endNode) == null) return null
        val existing = reminderCoordinator.getRules().firstOrNull {
            it.pluginId == state.pluginId && it.isCourseReminderRule() && it.courseId == course.id
        }
        val rule = buildCourseReminderRule(
            existing = existing,
            course = course,
            pluginId = state.pluginId,
            advanceMinutes = advanceMinutes.coerceIn(0, 720),
            ringtoneUri = ringtoneUri,
            now = OffsetDateTime.now().toString(),
            newRuleId = UUID.randomUUID().toString(),
        )
        reminderCoordinator.saveRule(rule)
        return rule
    }

    private suspend fun migrateLegacyCourseReminderRules() {
        val state = _uiState.value
        val timingProfile = state.timingProfile ?: return
        val courses = state.schedule.allCoursesWith(state.manualCourses)
        if (courses.isEmpty()) return
        planLegacyCourseReminderMigration(
            rules = state.reminderRules,
            courses = courses,
            timingProfile = timingProfile,
            now = OffsetDateTime.now().toString(),
        ).forEach { reminderCoordinator.saveRule(it) }
    }

    private data class KernelSnapshot(
        val schedule: TermSchedule?,
        val pluginId: String,
        val username: String,
        val termId: String,
        val installedPlugins: List<InstalledPluginRecord>,
        val reminderRules: List<ReminderRule>,
        val customOccupancies: List<ReminderCustomOccupancy> = emptyList(),
        val systemAlarmRecords: List<SystemAlarmRecord> = emptyList(),
    )

    private data class BaseSnapshot(
        val schedule: TermSchedule?,
        val pluginId: String,
        val username: String,
        val termId: String,
    )
}

private fun resolveSelectedPluginKey(
    savedPluginId: String,
    installedPlugins: List<InstalledPluginRecord>,
): String {
    val normalized = savedPluginId.trim()
    if (normalized.isBlank()) {
        return installedPlugins.firstOrNull()?.installKey.orEmpty()
    }
    installedPlugins.firstOrNull { it.installKey == normalized }?.let {
        return it.installKey
    }
    installedPlugins.firstOrNull { it.pluginId == normalized }?.let {
        return it.installKey
    }
    return normalized
}

internal fun validatePluginSchedule(schedule: TermSchedule): TermSchedule {
    val courses = schedule.dailySchedules.flatMap { daily ->
        scheduleValidationRequire(daily.dayOfWeek in 1..7, R.string.schedule_validation_invalid_weekday, daily.dayOfWeek)
        daily.courses.onEach { course ->
            scheduleValidationRequire(course.id.isNotBlank(), R.string.schedule_validation_blank_course_id)
            scheduleValidationRequire(course.title.isNotBlank(), R.string.schedule_validation_blank_course_title)
            scheduleValidationRequire(course.time.dayOfWeek in 1..7, R.string.schedule_validation_invalid_course_weekday, course.time.dayOfWeek)
            scheduleValidationRequire(course.time.dayOfWeek == daily.dayOfWeek, R.string.schedule_validation_weekday_mismatch)
            scheduleValidationRequire(course.time.startNode in 1..32, R.string.schedule_validation_invalid_start_node, course.time.startNode)
            scheduleValidationRequire(course.time.endNode in course.time.startNode..32, R.string.schedule_validation_invalid_end_node, course.time.endNode)
            scheduleValidationRequire(course.weeks.all { it in 1..60 }, R.string.schedule_validation_invalid_weeks)
        }
    }
    scheduleValidationRequire(courses.size <= 1000, R.string.schedule_validation_too_many_courses)
    return schedule
}

private fun reminderSchedule(state: ScheduleUiState): TermSchedule? =
    mergeManualCoursesForReminders(state.schedule, state.manualCourses)

private fun courseTitleById(state: ScheduleUiState, courseId: String): String? =
    state.schedule.allCoursesWith(state.manualCourses)
        .firstOrNull { it.id == courseId }
        ?.title

private fun mergeManualCoursesForReminders(
    schedule: TermSchedule?,
    manualCourses: List<CourseItem>,
): TermSchedule? {
    if (schedule == null && manualCourses.isEmpty()) return null
    val allCourses = schedule.allCoursesWith(manualCourses)
    val dailySchedules = allCourses
        .groupBy { it.time.dayOfWeek }
        .toSortedMap()
        .map { (day, courses) ->
            DailySchedule(
                dayOfWeek = day,
                courses = courses.sortedWith(
                    compareBy<CourseItem> { it.time.startNode }
                        .thenBy { it.time.endNode }
                        .thenBy { it.title },
                ),
            )
        }
    return TermSchedule(
        termId = schedule?.termId ?: "manual",
        updatedAt = schedule?.updatedAt ?: OffsetDateTime.now().toString(),
        dailySchedules = dailySchedules,
    )
}

private fun emptySystemAlarmSyncSummary(): SystemAlarmSyncSummary = SystemAlarmSyncSummary(
    submittedCount = 0,
    createdCount = 0,
    skippedExistingCount = 0,
    skippedUnrepresentableCount = 0,
    results = emptyList(),
)

internal fun String.placeholderGroupId(): String =
    replace(Regex("""(?:-[1-7])+$"""), "").lowercase(Locale.ROOT)

internal const val EXAM_RULE_PREFIX = "考试提醒："

internal const val COURSE_RULE_PREFIX = "课程提醒："

private const val LEGACY_COURSE_RULE_PREFIX = "提醒 "

internal fun courseReminderCandidateScope(course: CourseItem): FirstCourseCandidateScope =
    FirstCourseCandidateScope(
        daysOfWeek = listOf(course.time.dayOfWeek),
        weeks = course.weeks,
        nodeRange = ReminderNodeRange(course.time.startNode, course.time.endNode).normalized(),
        categories = listOf(course.category),
        titleContains = course.title.takeIf { it.isNotBlank() },
    )

internal fun examReminderCandidateScope(course: CourseItem): FirstCourseCandidateScope =
    courseReminderCandidateScope(course).copy(categories = listOf(CourseCategory.Exam))

internal fun ReminderRule.isExamReminderRule(): Boolean =
    scopeType == ReminderScopeType.FirstCourseOfPeriod &&
        !courseId.isNullOrBlank() &&
        firstCourseCandidate?.categories == listOf(CourseCategory.Exam) &&
        displayName?.startsWith(EXAM_RULE_PREFIX) == true

internal fun ReminderRule.isCourseReminderRule(): Boolean =
    scopeType == ReminderScopeType.FirstCourseOfPeriod &&
        !courseId.isNullOrBlank() &&
        firstCourseCandidate != null &&
        displayName?.startsWith(COURSE_RULE_PREFIX) == true

internal fun ReminderRule.isLegacyExamLabelRule(): Boolean =
    scopeType == ReminderScopeType.LabelRule && displayName?.startsWith(EXAM_RULE_PREFIX) == true

internal fun examReminderEnabled(rules: List<ReminderRule>): Boolean =
    rules.any { it.isExamReminderRule() }

private fun buildCourseScopedReminderRule(
    existing: ReminderRule?,
    course: CourseItem,
    pluginId: String,
    displayName: String,
    candidate: FirstCourseCandidateScope,
    advanceMinutes: Int,
    ringtoneUri: String?,
    now: String,
    newRuleId: String,
): ReminderRule {
    val mutedCourseIds = existing?.mutedCourseIds.orEmpty()
    val base = existing ?: ReminderRule(
        ruleId = newRuleId,
        pluginId = pluginId,
        scopeType = ReminderScopeType.FirstCourseOfPeriod,
        advanceMinutes = advanceMinutes,
        createdAt = now,
        updatedAt = now,
    )
    return base.copy(
        pluginId = pluginId,
        scopeType = ReminderScopeType.FirstCourseOfPeriod,
        courseId = course.id,
        dayOfWeek = course.time.dayOfWeek,
        displayName = displayName,
        firstCourseCandidate = candidate,
        periodStartNode = candidate.nodeRange?.startNode,
        periodEndNode = candidate.nodeRange?.endNode,
        period = null,
        conditions = emptyList(),
        actions = emptyList(),
        labelConditions = emptyList(),
        labelActions = emptyList(),
        mutedNodeRanges = emptyList(),
        mutedCourseIds = mutedCourseIds,
        advanceMinutes = advanceMinutes,
        ringtoneUri = ringtoneUri,
        enabled = course.id !in mutedCourseIds,
        updatedAt = now,
    )
}

internal fun buildExamReminderRule(
    existing: ReminderRule?,
    course: CourseItem,
    pluginId: String,
    advanceMinutes: Int,
    ringtoneUri: String?,
    now: String,
    newRuleId: String,
): ReminderRule = buildCourseScopedReminderRule(
    existing = existing,
    course = course,
    pluginId = pluginId,
    displayName = "$EXAM_RULE_PREFIX${course.title}",
    candidate = examReminderCandidateScope(course),
    advanceMinutes = advanceMinutes,
    ringtoneUri = ringtoneUri,
    now = now,
    newRuleId = newRuleId,
)

internal fun buildCourseReminderRule(
    existing: ReminderRule?,
    course: CourseItem,
    pluginId: String,
    advanceMinutes: Int,
    ringtoneUri: String?,
    now: String,
    newRuleId: String,
): ReminderRule = buildCourseScopedReminderRule(
    existing = existing,
    course = course,
    pluginId = pluginId,
    displayName = "$COURSE_RULE_PREFIX${course.title}",
    candidate = courseReminderCandidateScope(course),
    advanceMinutes = advanceMinutes,
    ringtoneUri = ringtoneUri,
    now = now,
    newRuleId = newRuleId,
)

/**
 * Infer a legacy single-course rule only when its title and timing uniquely identify a course.
 */
internal fun ReminderRule.legacyCourseReminderTarget(
    courses: List<CourseItem>,
    timingProfile: TermTimingProfile,
): CourseItem? {
    if (scopeType != ReminderScopeType.LabelRule) return null
    val action = labelActions.singleOrNull()?.takeIf { it.action == ReminderLabelActionType.Remind } ?: return null
    val condition = labelConditions.singleOrNull() ?: return null
    if (condition.presence != ReminderLabelPresence.Exists) return null
    if (condition.slotLabel != action.slotLabel) return null
    val title = displayName
        ?.takeIf { it.startsWith(LEGACY_COURSE_RULE_PREFIX) }
        ?.removePrefix(LEGACY_COURSE_RULE_PREFIX)
        ?.trim()
        ?.takeIf { it.isNotBlank() }
        ?: return null
    if (title == action.slotLabel) return null
    val matches = courses.filter { course ->
        course.title == title &&
            course.reminderSlotLabel(timingProfile) == action.slotLabel &&
            timingProfile.findSlot(course.time.startNode, course.time.endNode) != null
    }
    if (matches.isEmpty()) return null
    if (matches.map(::courseReminderCandidateScope).distinct().size != 1) return null
    return matches.first()
}

internal fun planLegacyCourseReminderMigration(
    rules: List<ReminderRule>,
    courses: List<CourseItem>,
    timingProfile: TermTimingProfile,
    now: String,
): List<ReminderRule> = rules.mapNotNull { rule ->
    val course = rule.legacyCourseReminderTarget(courses, timingProfile) ?: return@mapNotNull null
    buildCourseReminderRule(
        existing = rule,
        course = course,
        pluginId = rule.pluginId,
        advanceMinutes = rule.advanceMinutes,
        ringtoneUri = rule.ringtoneUri,
        now = now,
        newRuleId = rule.ruleId,
    ).copy(enabled = rule.enabled)
}

/** Maximum titles in failed-reminder summaries. */
private const val REMINDER_TITLE_PREVIEW_LIMIT = 3

/** [titles] contains at most three failures; [totalCount] includes all failures. */
internal data class ReminderTitlePreview(
    val titles: List<String>,
    val totalCount: Int,
)

private fun reminderTitlePreview(titles: List<String>): ReminderTitlePreview = ReminderTitlePreview(
    titles = titles.take(REMINDER_TITLE_PREVIEW_LIMIT),
    totalCount = titles.size,
)

private fun Context.reminderTitlePreviewText(preview: ReminderTitlePreview, overflowRes: Int): String {
    val joined = preview.titles.joinToString(getString(R.string.schedule_reminder_title_separator))
    return if (preview.totalCount > preview.titles.size) {
        joined + getString(overflowRes, preview.totalCount)
    } else {
        joined
    }
}

internal sealed interface BulkReminderStatus {
    data class AllCreated(val successCount: Int) : BulkReminderStatus

    data class PartiallyCreated(
        val successCount: Int,
        val failed: ReminderTitlePreview,
        val hasTimingProfile: Boolean,
    ) : BulkReminderStatus

    data class NoneCreated(
        val failed: ReminderTitlePreview,
        val hasTimingProfile: Boolean,
    ) : BulkReminderStatus
}

internal fun bulkReminderStatusMessage(
    successCount: Int,
    failedTitles: List<String>,
    hasTimingProfile: Boolean,
): BulkReminderStatus {
    if (failedTitles.isEmpty()) return BulkReminderStatus.AllCreated(successCount)
    val failed = reminderTitlePreview(failedTitles)
    return if (successCount == 0) {
        BulkReminderStatus.NoneCreated(failed, hasTimingProfile)
    } else {
        BulkReminderStatus.PartiallyCreated(successCount, failed, hasTimingProfile)
    }
}

private fun Context.bulkReminderFailureText(
    failed: ReminderTitlePreview,
    hasTimingProfile: Boolean,
): String {
    val reason = if (hasTimingProfile) {
        getString(R.string.schedule_bulk_reminder_reason_mismatch)
    } else {
        getString(R.string.schedule_bulk_reminder_reason_no_profile)
    }
    val titles = reminderTitlePreviewText(failed, R.string.schedule_bulk_reminder_failure_overflow)
    return getString(R.string.schedule_bulk_reminder_failure, titles, reason)
}

internal fun Context.bulkReminderStatusText(status: BulkReminderStatus): String = when (status) {
    is BulkReminderStatus.AllCreated ->
        resources.getQuantityString(
            R.plurals.schedule_bulk_reminder_all_created,
            status.successCount,
            status.successCount,
        )

    is BulkReminderStatus.NoneCreated -> getString(
        R.string.schedule_bulk_reminder_none,
        bulkReminderFailureText(status.failed, status.hasTimingProfile),
    )

    is BulkReminderStatus.PartiallyCreated -> resources.getQuantityString(
        R.plurals.schedule_bulk_reminder_partial,
        status.successCount,
        status.successCount,
        bulkReminderFailureText(status.failed, status.hasTimingProfile),
    )
}

internal sealed interface ExamReminderStatus {
    data object Disabled : ExamReminderStatus

    data object NoExams : ExamReminderStatus

    data class AllCovered(val coveredCount: Int) : ExamReminderStatus

    data class PartiallyCovered(
        val coveredCount: Int,
        val skipped: ReminderTitlePreview,
    ) : ExamReminderStatus

    data class NoneCovered(val skipped: ReminderTitlePreview) : ExamReminderStatus
}

internal fun examReminderStatusMessage(
    enabled: Boolean,
    coveredCount: Int,
    unresolvedTitles: List<String>,
): ExamReminderStatus {
    if (!enabled) return ExamReminderStatus.Disabled
    val skipped = unresolvedTitles.takeIf { it.isNotEmpty() }?.let(::reminderTitlePreview)
    return when {
        coveredCount == 0 && skipped != null -> ExamReminderStatus.NoneCovered(skipped)
        coveredCount == 0 -> ExamReminderStatus.NoExams
        skipped != null -> ExamReminderStatus.PartiallyCovered(coveredCount, skipped)
        else -> ExamReminderStatus.AllCovered(coveredCount)
    }
}

private fun Context.examReminderSkippedText(skipped: ReminderTitlePreview): String = getString(
    R.string.schedule_exam_reminder_skipped,
    reminderTitlePreviewText(skipped, R.string.schedule_exam_reminder_skipped_overflow),
)

internal fun Context.examReminderStatusText(status: ExamReminderStatus): String = when (status) {
    ExamReminderStatus.Disabled -> getString(R.string.schedule_exam_reminder_disabled)
    ExamReminderStatus.NoExams -> getString(R.string.schedule_exam_reminder_no_exams)
    is ExamReminderStatus.AllCovered ->
        resources.getQuantityString(
            R.plurals.schedule_exam_reminder_covered,
            status.coveredCount,
            status.coveredCount,
        )

    is ExamReminderStatus.NoneCovered -> getString(
        R.string.schedule_exam_reminder_none,
        examReminderSkippedText(status.skipped),
    )

    is ExamReminderStatus.PartiallyCovered -> resources.getQuantityString(
        R.plurals.schedule_exam_reminder_partial,
        status.coveredCount,
        status.coveredCount,
        examReminderSkippedText(status.skipped),
    )
}

class ScheduleViewModelFactory(
    private val appContext: Context,
    private val scheduleRepository: ScheduleRepository,
    private val pluginManager: PluginManager,
    private val reminderCoordinator: ReminderCoordinator,
    private val manualCourseRepository: ManualCourseRepository,
    private val courseNoteRepository: CourseNoteRepository? = null,
    private val normalizeTimingProfile: suspend (TermTimingProfile?) -> TermTimingProfile? = { it },
    private val onSyncCompleted: suspend (TermTimingProfile?) -> Unit = {},
    private val onSchoolTimingImported: suspend (String, TermTimingProfile) -> Unit = { _, _ -> },
    private val onAlarmSyncChecked: suspend () -> Unit = {},
    private val resolveTimingProfile: suspend () -> TermTimingProfile? = { null },
    private val timingProfileFlow: Flow<TermTimingProfile?> = flowOf(null),
    private val createTermAndActivate: suspend (String) -> Unit = {},
    private val scheduleEventRepository: ScheduleEventRepository? = null,
    private val memoRepository: MemoRepository? = null,
    private val attendanceRepository: com.x500x.cursimple.core.data.attendance.AttendanceRepository? = null,
    private val onSyncSucceeded: (String) -> Unit = {},
) : ViewModelProvider.Factory {
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(ScheduleViewModel::class.java)) {
            @Suppress("UNCHECKED_CAST")
            return ScheduleViewModel(
                appContext = appContext,
                scheduleRepository = scheduleRepository,
                pluginManager = pluginManager,
                reminderCoordinator = reminderCoordinator,
                manualCourseRepository = manualCourseRepository,
                courseNoteRepository = courseNoteRepository,
                normalizeTimingProfile = normalizeTimingProfile,
                onSyncCompleted = onSyncCompleted,
                onSchoolTimingImported = onSchoolTimingImported,
                onAlarmSyncChecked = onAlarmSyncChecked,
                resolveTimingProfile = resolveTimingProfile,
                timingProfileFlow = timingProfileFlow,
                createTermAndActivate = createTermAndActivate,
                scheduleEventRepository = scheduleEventRepository,
                memoRepository = memoRepository,
                attendanceRepository = attendanceRepository,
                onSyncSucceeded = onSyncSucceeded,
            ) as T
        }
        throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
    }
}
