package com.x500x.cursimple.feature.schedule

import com.x500x.cursimple.core.kernel.model.memoCourseKey
import com.x500x.cursimple.core.data.EventReminderPreferences
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.material.icons.automirrored.rounded.EventNote
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.VerticalDivider
import com.x500x.cursimple.core.kernel.model.MemoNote
import com.x500x.cursimple.feature.plugin.ui.AppOutlinedButton
import com.x500x.cursimple.feature.plugin.ui.pressFeedback
import com.x500x.cursimple.feature.plugin.ui.rememberAppHaptics
import android.content.Context
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import com.x500x.cursimple.feature.plugin.ui.AppMotion
import com.x500x.cursimple.feature.plugin.ui.AppMotion.sharedAxisX
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.foundation.verticalScroll
import com.x500x.cursimple.core.kernel.time.ScheduleRowFitMode
import androidx.compose.foundation.ScrollState
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.structuralEqualityPolicy
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.annotation.StringRes
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.booleanResource
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.material.icons.rounded.Add
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.zIndex
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.isSpecified
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.x500x.cursimple.core.data.ScheduleBackgroundPreferences
import com.x500x.cursimple.core.data.ScheduleBannerPreferences
import com.x500x.cursimple.core.data.ScheduleBackgroundType
import com.x500x.cursimple.core.data.ScheduleCardStylePreferences
import com.x500x.cursimple.core.data.ScheduleDisplayPreferences
import com.x500x.cursimple.core.data.ScheduleTextStylePreferences
import com.x500x.cursimple.core.data.adaptScheduleBackgroundColorArgb
import com.x500x.cursimple.core.data.adaptScheduleForegroundColorArgb
import com.x500x.cursimple.core.data.widget.classSlotLabelOfBlock
import com.x500x.cursimple.core.data.widget.classSlotLabelOfIndex
import com.x500x.cursimple.core.data.widget.classSlotLabelText
import com.x500x.cursimple.core.data.widget.slotBlockIndex
import androidx.compose.runtime.CompositionLocalProvider
import com.x500x.cursimple.feature.schedule.theme.LocalScheduleLocationSuffix
import com.x500x.cursimple.core.kernel.model.sharedLocationSuffix
import com.x500x.cursimple.core.kernel.model.ClassSlotTime
import com.x500x.cursimple.core.kernel.model.allCoursesWith
import com.x500x.cursimple.core.kernel.model.CourseCategory
import com.x500x.cursimple.core.kernel.model.CourseWeekPreview
import com.x500x.cursimple.core.kernel.model.courseWeekPreview
import com.x500x.cursimple.core.kernel.model.CourseEndWarning
import com.x500x.cursimple.core.kernel.model.courseEndWarning
import com.x500x.cursimple.core.kernel.model.CourseItem
import com.x500x.cursimple.core.kernel.model.DEFAULT_TERM_WEEK_COUNT
import com.x500x.cursimple.core.kernel.model.CourseTimeSlot
import com.x500x.cursimple.core.kernel.model.ScheduleEvent
import com.x500x.cursimple.core.kernel.model.occurrenceCounts
import com.x500x.cursimple.core.kernel.model.occurrencesByDay
import com.x500x.cursimple.core.kernel.model.occurrencesOn
import com.x500x.cursimple.core.kernel.model.HolidayCalendarEntry
import com.x500x.cursimple.core.kernel.model.HolidayCalendarSettings
import com.x500x.cursimple.core.kernel.model.HolidayEntryKind
import com.x500x.cursimple.core.kernel.model.userEntryOn
import com.x500x.cursimple.core.kernel.model.TermSchedule
import com.x500x.cursimple.core.kernel.model.TermTimingProfile
import com.x500x.cursimple.core.kernel.model.TemporaryScheduleOverride
import com.x500x.cursimple.core.kernel.model.TemporaryScheduleOverrideType
import com.x500x.cursimple.core.kernel.model.cancelsCourseOn
import com.x500x.cursimple.core.kernel.model.isActiveInTermWeekNumber
import com.x500x.cursimple.core.kernel.model.isCourseTemporarilyCancelled
import com.x500x.cursimple.core.kernel.model.reminderSlotLabel
import com.x500x.cursimple.core.kernel.model.ScheduleAdjustmentIndex
import com.x500x.cursimple.core.kernel.model.ScheduleDayResolution
import com.x500x.cursimple.core.kernel.model.resolveScheduleDay
import com.x500x.cursimple.core.kernel.model.resolveTermWeekNumber
import com.x500x.cursimple.core.kernel.model.courseIdMovedAwayOn
import com.x500x.cursimple.core.kernel.model.isCourseMovedTo
import com.x500x.cursimple.core.kernel.model.locationForWeek
import com.x500x.cursimple.core.kernel.model.teacherForWeek
import com.x500x.cursimple.core.kernel.model.titleForWeek
import com.x500x.cursimple.core.kernel.model.coursesMovedToWithOrigin
import com.x500x.cursimple.core.kernel.model.visibleScheduleCourses
import com.x500x.cursimple.core.data.InactiveCourseDisplayMode
import com.x500x.cursimple.core.kernel.model.weekdayNameRes
import com.x500x.cursimple.core.kernel.model.startLocalTime
import com.x500x.cursimple.core.kernel.time.BeijingTime
import com.x500x.cursimple.core.data.note.CourseNoteIndex
import com.x500x.cursimple.core.kernel.time.WeekStartDay
import com.x500x.cursimple.core.kernel.time.columnDate
import com.x500x.cursimple.core.kernel.time.columnDayOfWeeks
import com.x500x.cursimple.core.kernel.time.displayWeekStartOf
import com.x500x.cursimple.core.kernel.time.displayWeekTermIndex
import com.x500x.cursimple.core.plugin.ui.CourseBadgeRule
import com.x500x.cursimple.core.plugin.ui.PluginUiSchema
import com.x500x.cursimple.core.reminder.model.ReminderRule
import com.x500x.cursimple.core.reminder.model.ReminderScopeType
import com.x500x.cursimple.feature.schedule.time.LocalAppZone
import com.x500x.cursimple.feature.schedule.time.today
import kotlinx.coroutines.flow.drop
import java.time.DayOfWeek
import java.time.LocalDate
import java.util.UUID
import kotlin.math.max
import kotlin.math.roundToInt
import com.x500x.cursimple.core.kernel.model.strippedLocationOrNull
import com.x500x.cursimple.feature.plugin.ui.AppDialogTone
import com.x500x.cursimple.feature.plugin.ui.AppAlertDialog
import com.x500x.cursimple.feature.plugin.ui.AppDialogPrimaryButton
import com.x500x.cursimple.feature.plugin.ui.AppDialogSecondaryButton
import androidx.compose.material.icons.rounded.OpenWith
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material.icons.rounded.UnfoldMore

enum class ScheduleViewMode { Week, Day }

@Composable
fun ScheduleRoute(
    viewModel: ScheduleViewModel,
    onOpenPluginMarket: () -> Unit,
    onSetViewMode: (ScheduleViewMode) -> Unit = {},
    weekOffset: Int,
    minWeekOffset: Int,
    maxWeekOffset: Int,
    onAddWeek: (() -> Unit)? = null,
    termWeekCount: Int? = null,
    onPrevWeek: () -> Unit,
    onNextWeek: () -> Unit,
    onWeekOffsetChange: (Int) -> Unit,
    modifier: Modifier = Modifier,
    overrideTermStart: LocalDate? = null,
    viewMode: ScheduleViewMode = ScheduleViewMode.Week,
    dayOffset: Int = 0,
    onPrevDay: () -> Unit = {},
    onNextDay: () -> Unit = {},
    onDayOffsetChange: (Int) -> Unit = {},
    onResetDay: () -> Unit = {},
    scheduleTextStyle: ScheduleTextStylePreferences = ScheduleTextStylePreferences(),
    scheduleCardStyle: ScheduleCardStylePreferences = ScheduleCardStylePreferences(),
    scheduleBackground: ScheduleBackgroundPreferences = ScheduleBackgroundPreferences(),
    scheduleDisplay: ScheduleDisplayPreferences = ScheduleDisplayPreferences(),
    scheduleEventReminder: EventReminderPreferences = EventReminderPreferences(),
    detailState: ScheduleDetailState? = null,
    customColorsAdaptToTheme: Boolean = false,
    temporaryScheduleOverrides: List<TemporaryScheduleOverride> = emptyList(),
    holidayCalendar: HolidayCalendarSettings = HolidayCalendarSettings.NONE,
    onUpsertTemporaryScheduleOverride: (TemporaryScheduleOverride) -> Unit = {},
    onRemoveTemporaryScheduleOverride: (String) -> Unit = {},
    onUpsertHolidayEntry: (HolidayCalendarEntry) -> Unit = {},
    onRemoveHolidayEntry: (LocalDate) -> Unit = {},
    onOpenLinkedEvent: (ScheduleEvent) -> Boolean = { false },
    onSetCustomCourseColor: (String, Long?) -> Unit = { _, _ -> },
    showEvents: Boolean = false,
    onShowEventsChange: (Boolean) -> Unit = {},
    scheduleBanner: ScheduleBannerPreferences = ScheduleBannerPreferences(),
    /** Reports whether the displayed week has final-week / second-to-last-week courses, so the host can show a legend. */
    onEndWarningLegendChange: (final: Boolean, near: Boolean) -> Unit = { _, _ -> },
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var pendingDrag by remember { mutableStateOf<PendingCourseDrag?>(null) }
    pendingDrag?.let { pending ->
        CourseDragConfirmDialog(
            pending = pending,
            onDismiss = { pendingDrag = null },
            onConfirm = {
                when (pending.kind) {
                    PendingCourseDrag.Kind.Move -> viewModel.moveManualCourse(pending.courseId, pending.time)
                    PendingCourseDrag.Kind.Resize -> viewModel.resizeManualCourse(pending.courseId, pending.time)
                }
                pendingDrag = null
            },
        )
    }
    CompositionLocalProvider(
        LocalEndWarningLegendSink provides onEndWarningLegendChange,
    ) {
    ScheduleScreen(
        state = state,
        weekOffset = weekOffset,
        minWeekOffset = minWeekOffset,
        maxWeekOffset = maxWeekOffset,
        onAddWeek = onAddWeek,
        termWeekCount = termWeekCount,
        overrideTermStart = overrideTermStart,
        viewMode = viewMode,
        dayOffset = dayOffset,
        onDayOffsetChange = onDayOffsetChange,
        onCreateCourseReminder = viewModel::createReminderForCourse,
        onMuteExamReminder = viewModel::muteExamReminder,
        onRestoreExamReminder = viewModel::restoreExamReminder,
        onRemoveReminderRule = viewModel::removeReminderRule,
        onRemoveManualCourse = viewModel::removeManualCourse,
        onRemoveCourseOccurrence = { course, date ->
            viewModel.removeCourseOccurrence(
                course = course,
                date = date,
                termStart = overrideTermStart,
                maxWeekCount = termWeekCount ?: DEFAULT_TERM_WEEK_COUNT,
            )
        },
        onRestorePluginCourse = viewModel::restoreHiddenCourse,
        onAddManualCourse = viewModel::addManualCourse,
        onAddManualCourses = viewModel::addManualCourses,
        onSaveCourse = viewModel::updateManualCourse,
        onSaveCourses = viewModel::updateManualCourses,
        onSaveCoursesResult = { updates, done ->
            viewModel.updateManualCourses(updates, termId = state.termId, onComplete = done)
        },
        onMoveManualCourse = { id, time ->
            pendingDrag = PendingCourseDrag(id, courseTitleOf(state, id), time, PendingCourseDrag.Kind.Move)
        },
        onResizeManualCourse = { id, time ->
            pendingDrag = PendingCourseDrag(id, courseTitleOf(state, id), time, PendingCourseDrag.Kind.Resize)
        },
        onMoveBlocked = viewModel::reportCourseMoveBlocked,
        onSaveCourseNote = { course, text -> viewModel.setCourseNote(course, text, null) },
        onSaveSessionCourseNote = { course, date, text -> viewModel.setCourseNote(course, text, date) },
        onCreateBulkReminder = viewModel::createReminderForCourses,
        onPrevWeek = onPrevWeek,
        onNextWeek = onNextWeek,
        onWeekOffsetChange = onWeekOffsetChange,
        onPrevDay = onPrevDay,
        onNextDay = onNextDay,
        onResetDay = onResetDay,
        onOpenPluginMarket = onOpenPluginMarket,
        onSetViewMode = onSetViewMode,
        scheduleTextStyle = scheduleTextStyle,
        scheduleCardStyle = scheduleCardStyle,
        scheduleBackground = scheduleBackground,
        scheduleDisplay = scheduleDisplay,
        scheduleBanner = scheduleBanner,
        scheduleEventReminder = scheduleEventReminder,
        detailState = detailState,
        customColorsAdaptToTheme = customColorsAdaptToTheme,
        temporaryScheduleOverrides = temporaryScheduleOverrides,
        holidayCalendar = holidayCalendar,
        onUpsertTemporaryScheduleOverride = onUpsertTemporaryScheduleOverride,
        onRemoveTemporaryScheduleOverride = onRemoveTemporaryScheduleOverride,
        onUpsertHolidayEntry = onUpsertHolidayEntry,
        onRemoveHolidayEntry = onRemoveHolidayEntry,
        onSetCustomCourseColor = onSetCustomCourseColor,
        showEvents = showEvents,
        onShowEventsChange = onShowEventsChange,
        onSaveEvent = viewModel::saveEvent,
        onRemoveEvent = viewModel::removeEvent,
        onOpenLinkedEvent = onOpenLinkedEvent,
        onSaveMemo = viewModel::saveMemo,
        onMarkAttendance = viewModel::markAttendance,
        onSetAbsenceAllowance = viewModel::setAbsenceAllowance,
        modifier = modifier,
    )
    }
}

/** Receives the end-of-course legend flags for the settled week page. */
internal val LocalEndWarningLegendSink = androidx.compose.runtime.staticCompositionLocalOf<(Boolean, Boolean) -> Unit> { { _, _ -> } }
private val LocalMinimumScheduleSlots = androidx.compose.runtime.staticCompositionLocalOf { 8 }
internal val SOURCE_TERM_LABELS = setOf("来源学期", "Source Term", "來源學期")

@Composable
private fun rememberHiddenTimetableRows(
    schedule: TermSchedule?,
    manualCourses: List<CourseItem>,
    timingProfile: TermTimingProfile?,
    temporaryScheduleOverrides: List<TemporaryScheduleOverride>,
    termStart: LocalDate?,
    termWeekCount: Int,
): Set<Pair<Int, Int>> {
    val rowPreferences = LocalPluginTimetableRowPreferences.current
    val rowDefinitions = LocalPluginTimetableRowDefinitions.current
    val rowOwner = schedule?.let { it.sourcePluginId ?: it.legacyDisplayPluginId }
    return remember(rowDefinitions, rowPreferences, rowOwner,
        schedule, manualCourses, timingProfile, temporaryScheduleOverrides, termStart, termWeekCount) {
        val schema = rowDefinitions[rowOwner]
        if (rowOwner == null || schema == null) emptySet()
        else com.x500x.cursimple.core.data.hiddenPluginTimetableRows(rowOwner, schema,
            rowPreferences[rowOwner].orEmpty(), schedule, timingProfile,
            schedule.allCoursesWith(manualCourses), temporaryScheduleOverrides,
            termStart, termWeekCount)
    }
}

@Composable
fun ScheduleScreen(
    state: ScheduleUiState,
    onCreateCourseReminder: (String, Int, String?) -> Unit,
    onMuteExamReminder: (String) -> Unit,
    onRestoreExamReminder: (String) -> Unit,
    onRemoveReminderRule: (String) -> Unit,
    onRemoveManualCourse: (String) -> Unit,
    onRemoveCourseOccurrence: (CourseItem, LocalDate) -> Unit = { _, _ -> },
    onRestorePluginCourse: (String) -> Unit = {},
    onAddManualCourse: (CourseItem) -> Unit = {},
    onAddManualCourses: (List<CourseItem>) -> Unit = { courses -> courses.forEach(onAddManualCourse) },
    onSaveCourse: (CourseItem) -> Unit = {},
    onSaveCourses: (List<CourseItem>) -> Unit = { it.forEach(onSaveCourse) },
    onSaveCoursesResult: (List<CourseItem>, (Boolean) -> Unit) -> Unit = { updates, done ->
        onSaveCourses(updates)
        done(true)
    },
    onMoveManualCourse: (String, CourseTimeSlot) -> Unit = { _, _ -> },
    onResizeManualCourse: (String, CourseTimeSlot) -> Unit = { _, _ -> },
    onMoveBlocked: () -> Unit = {},
    onSaveCourseNote: (CourseItem, String) -> Unit = { _, _ -> },
    onSaveSessionCourseNote: (CourseItem, LocalDate, String) -> Unit = { _, _, _ -> },
    onCreateBulkReminder: (Set<String>, Int, String?) -> Unit,
    onPrevWeek: () -> Unit,
    onNextWeek: () -> Unit,
    onPrevDay: () -> Unit,
    onNextDay: () -> Unit,
    onDayOffsetChange: (Int) -> Unit = {},
    onResetDay: () -> Unit,
    onOpenPluginMarket: () -> Unit,
    onSetViewMode: (ScheduleViewMode) -> Unit = {},
    onWeekOffsetChange: (Int) -> Unit = {},
    modifier: Modifier = Modifier,
    weekOffset: Int = 0,
    minWeekOffset: Int = Int.MIN_VALUE / 2,
    maxWeekOffset: Int = Int.MAX_VALUE / 2,
    onAddWeek: (() -> Unit)? = null,
    termWeekCount: Int? = null,
    overrideTermStart: LocalDate? = null,
    viewMode: ScheduleViewMode = ScheduleViewMode.Week,
    dayOffset: Int = 0,
    scheduleTextStyle: ScheduleTextStylePreferences = ScheduleTextStylePreferences(),
    scheduleCardStyle: ScheduleCardStylePreferences = ScheduleCardStylePreferences(),
    scheduleBackground: ScheduleBackgroundPreferences = ScheduleBackgroundPreferences(),
    scheduleDisplay: ScheduleDisplayPreferences = ScheduleDisplayPreferences(),
    scheduleEventReminder: EventReminderPreferences = EventReminderPreferences(),
    detailState: ScheduleDetailState? = null,
    customColorsAdaptToTheme: Boolean = false,
    temporaryScheduleOverrides: List<TemporaryScheduleOverride> = emptyList(),
    holidayCalendar: HolidayCalendarSettings = HolidayCalendarSettings.NONE,
    onUpsertTemporaryScheduleOverride: (TemporaryScheduleOverride) -> Unit = {},
    onRemoveTemporaryScheduleOverride: (String) -> Unit = {},
    onUpsertHolidayEntry: (HolidayCalendarEntry) -> Unit = {},
    onRemoveHolidayEntry: (LocalDate) -> Unit = {},
    onSaveEvent: (ScheduleEvent) -> Unit = {},
    onRemoveEvent: (String) -> Unit = {},
    onOpenLinkedEvent: (ScheduleEvent) -> Boolean = { false },
    onSaveMemo: (MemoNote) -> Unit = {},
    onMarkAttendance: (String, String, com.x500x.cursimple.core.data.attendance.AttendanceStatus?) -> Unit = { _, _, _ -> },
    onSetAbsenceAllowance: (String, Int?) -> Unit = { _, _ -> },
    onSetCustomCourseColor: (String, Long?) -> Unit = { _, _ -> },
    showEvents: Boolean = false,
    onShowEventsChange: (Boolean) -> Unit = {},
    scheduleBanner: ScheduleBannerPreferences = ScheduleBannerPreferences(),
) {
    var detailRequest by (detailState ?: remember(state.termId) { ScheduleDetailState() }).request
    var memoCompletion by remember { mutableStateOf<MemoCompletionRequest?>(null) }
    memoCompletion?.let { request ->
        MemoCompletionDialog(request.label, request.wasCompleted, onConfirm = {
            memoCompletion = null
            state.memos.firstOrNull { it.id == request.noteId }?.let(request::applyTo)?.let { memo ->
                onSaveMemo(memo.copy(updatedAt = System.currentTimeMillis()))
            }
        }, onDismiss = { memoCompletion = null })
    }
    val hiddenRows = rememberHiddenTimetableRows(
        state.schedule, state.manualCourses, state.timingProfile,
        temporaryScheduleOverrides, overrideTermStart, termWeekCount ?: DEFAULT_TERM_WEEK_COUNT,
    )
    var eventDetail by remember { mutableStateOf<Pair<ScheduleEvent, LocalDate>?>(null) }
    var eventEditing by remember { mutableStateOf<ScheduleEvent?>(null) }
    var eventEditingAsCopy by remember { mutableStateOf(false) }
    var eventAction by remember { mutableStateOf<ScheduleEvent?>(null) }
    // Keep only the day: the list is derived from state below, so deletes and edits show up while the dialog is open.
    var eventGroupDate by remember { mutableStateOf<LocalDate?>(null) }
    fun openEvent(event: ScheduleEvent, date: LocalDate) {
        if (!onOpenLinkedEvent(event)) eventDetail = event to date
    }
    fun editEvent(event: ScheduleEvent) {
        if (!onOpenLinkedEvent(event)) {
            eventEditingAsCopy = false
            eventEditing = event
        }
    }
    eventAction?.let { event ->
        EventActionSheet(
            event = event,
            onDismiss = { eventAction = null },
            onEdit = {
                eventAction = null
                editEvent(event)
            },
            onAddAtPosition = {
                eventAction = null
                eventEditingAsCopy = true
                eventEditing = event
            },
            onDelete = {
                eventAction = null
                onRemoveEvent(event.id)
            },
        )
    }
    eventGroupDate?.let { date ->
        val events = state.events.occurrencesOn(date)
        if (events.isEmpty()) {
            // Everything in this group was deleted; the sheet has nothing left to show.
            eventGroupDate = null
        } else {
            ScheduleEventGroupDialog(
                events = events,
                date = date,
                onPick = { picked ->
                    eventGroupDate = null
                    openEvent(picked, date)
                },
                onDismiss = { eventGroupDate = null },
            )
        }
    }
    eventDetail?.let { (event, date) ->
        ScheduleEventDetailDialog(
            event = event,
            date = date,
            onReminderChange = { minutes -> onSaveEvent(event.copy(reminderMinutes = minutes)) },
            onEdit = {
                eventDetail = null
                eventEditingAsCopy = false
                eventEditing = event
            },
            onDelete = {
                eventDetail = null
                onRemoveEvent(event.id)
            },
            onDismiss = { eventDetail = null },
        )
    }
    eventEditing?.let { event ->
        ScheduleEventEditorDialog(
            initial = event,
            defaultDate = event.localDate ?: LocalAppZone.current.today(),
            copyMode = eventEditingAsCopy,
            onDismiss = {
                eventEditing = null
                eventEditingAsCopy = false
            },
            onSave = {
                onSaveEvent(it)
                eventEditing = null
                eventEditingAsCopy = false
            },
            termStartDate = overrideTermStart,
            maxWeekCount = termWeekCount ?: DEFAULT_TERM_WEEK_COUNT,
        )
    }
    var pendingReminderCourse by remember { mutableStateOf<CourseItem?>(null) }
    // Check blocking access before creating reminders.
    val context = LocalContext.current
    val motionEnabled = AppMotion.isMotionEnabled(context)
    val alarmPermissionGate = rememberAlarmPermissionGateState()
    var multiSelectMode by rememberSaveable { mutableStateOf(false) }
    var selectedIds by remember { mutableStateOf(setOf<String>()) }
    var showBulkReminder by rememberSaveable { mutableStateOf(false) }
    var actionSheetRequest by remember { mutableStateOf<CourseActionRequest?>(null) }
    var copyRequest by remember { mutableStateOf<CourseItem?>(null) }
    var quickAddRequest by remember { mutableStateOf<QuickAddPositionRequest?>(null) }
    var pendingEdit by remember(state.termId) { mutableStateOf<CourseEditOptions?>(null) }
    var editRequest by remember(state.termId) { mutableStateOf<CourseEditTarget?>(null) }
    var moveRequest by remember { mutableStateOf<CourseItem?>(null) }
    var daySheetDate by remember { mutableStateOf<LocalDate?>(null) }
    val zone = LocalAppZone.current

    val allVisibleCourses = remember(state.schedule, state.manualCourses) {
        state.schedule.allCoursesWith(state.manualCourses).visibleScheduleCourses()
    }
    val allVisibleCoursesById = remember(allVisibleCourses) {
        allVisibleCourses.distinctBy { it.id }.associateBy { it.id }
    }
    val weekPreview = remember(allVisibleCourses, overrideTermStart) {
        if (overrideTermStart == null) courseWeekPreview(allVisibleCourses) else null
    }
    val pluginCourseIds = remember(state.schedule) {
        state.schedule?.dailySchedules.orEmpty().flatMap { it.courses }.mapTo(mutableSetOf()) { it.id }
    }
    // Period bounds follow active timing, otherwise form defaults.
    val maxNodeCount = state.timingProfile?.slotTimes?.maxOfOrNull { it.endNode } ?: 12
    // Week bounds include the actual term coverage.
    val editableMaxWeek = remember(allVisibleCourses) {
        maxOf(DefaultEditableWeekCount, allVisibleCourses.flatMap { it.weeks }.maxOrNull() ?: 0)
    }
    // Show today's overview only for today's day view.
    var todaySheetOpen by rememberSaveable { mutableStateOf(false) }
    val todayCardVisible = scheduleDisplay.todayOverviewEnabled && dayOffset == 0
    val sheetVisible = todaySheetOpen && scheduleDisplay.todayOverviewEnabled
    val closeTodaySheet = { todaySheetOpen = false }
    // The grid only needs the date. The minute clock lives inside the overview cards.
    val today by remember(zone) {
        kotlinx.coroutines.flow.flow {
            while (true) {
                val current = BeijingTime.nowDateTimeIn(zone)
                emit(current.toLocalDate())
                val midnight = current.toLocalDate().plusDays(1).atStartOfDay(zone)
                val delayMillis = java.time.Duration.between(current.atZone(zone), midnight).toMillis().coerceAtLeast(1L)
                kotlinx.coroutines.delay(delayMillis)
            }
        }
    }.collectAsStateWithLifecycle(initialValue = BeijingTime.nowDateTimeIn(zone).toLocalDate())
    val todayArt = if (LocalScheduleBackgroundAnimations.current) remember(today, scheduleBanner) {
        seasonalArtOn(today, scheduleBanner)
    } else null
    // The course list is stable for the whole day. Only the clock fields change each minute.
    val todaySnapshot = remember(
        allVisibleCourses,
        weekPreview,
        state.timingProfile,
        overrideTermStart,
        temporaryScheduleOverrides,
        holidayCalendar,
        today,
    ) {
        lazy(LazyThreadSafetyMode.NONE) {
            todayScheduleSnapshot(
                date = today,
                courses = if (weekPreview == null) allVisibleCourses
                    else activeCoursesForWeek(allVisibleCourses, weekPreview.firstCourseWeek),
                timingProfile = state.timingProfile,
                termStartDate = overrideTermStart,
                overrides = temporaryScheduleOverrides,
                holidayCalendar = holidayCalendar,
            )
        }
    }
    if (sheetVisible) {
        LiveTodayOverview(snapshot = todaySnapshot, zone = zone) { overview ->
            TodayOverviewSheet(
                state = overview, display = scheduleDisplay, onDismiss = closeTodaySheet,
                onOpenCourse = { course ->
                    closeTodaySheet()
                    detailRequest = CourseDetailRequest(listOf(course), overview.date)
                },
            )
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .testTag("schedule-grid")
                .padding(horizontal = 4.dp, vertical = 4.dp),
        ) {
            if (!state.initialized) {
                ScheduleInitializingState(
                    motionEnabled = motionEnabled,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                val haptics = rememberAppHaptics()
                val onCellClickHandler: (List<CourseItem>, LocalDate) -> Unit = { coursesAtCell, targetDate ->
                    haptics.click()
                    if (multiSelectMode) {
                        val next = toggleCellSelection(selectedIds, coursesAtCell)
                        if (next != selectedIds) {
                            selectedIds = next
                            if (selectedIds.isEmpty()) multiSelectMode = false
                        }
                    } else {
                        detailRequest = CourseDetailRequest(coursesAtCell, targetDate)
                    }
                }
                // Long-press adds to active multiselection, otherwise opens course actions.
                // The grid reports a pressed card's cell-mates just before the long-press, and only once.
                val pendingCellSiblings = remember { arrayOf<List<CourseItem>>(emptyList()) }
                val cellSiblingsSink: (List<CourseItem>) -> Unit = remember { { list -> pendingCellSiblings[0] = list } }
                val onLongClickHandler: (CourseItem, LocalDate) -> Unit = { displayedCourse, displayedDate ->
                    haptics.heavy()
                    val id = displayedCourse.id
                    val siblings = pendingCellSiblings[0].also { pendingCellSiblings[0] = emptyList() }
                    if (multiSelectMode) {
                        selectedIds = selectedIds + id
                    } else {
                        val target = allVisibleCoursesById[id]
                        if (target == null) {
                            multiSelectMode = true
                            selectedIds = selectedIds + id
                        } else {
                            actionSheetRequest = CourseActionRequest(
                                target,
                                quickAddPosition(displayedCourse, displayedDate, temporaryScheduleOverrides, holidayCalendar),
                                displayedDate,
                                displayed = listOf(displayedCourse) + siblings,
                                siblings = siblings
                                    .takeIf { list -> list.size > 1 && list.any { it.id == id } }
                                    ?.mapNotNull { sib -> allVisibleCoursesById[sib.id] }
                                    .orEmpty(),
                            )
                        }
                    }
                }

                // Infer shared institution text from both locations and badges because either can contain it.
                val locationSuffix = remember(allVisibleCourses, state.uiSchema.courseBadges) {
                    val texts = allVisibleCourses.map { it.location } +
                        allVisibleCourses.flatMap {
                            matchedBadgeLabels(it, state.uiSchema.courseBadges)
                        }
                    sharedLocationSuffix(texts)
                }

                CompositionLocalProvider(
                    LocalScheduleLocationSuffix provides locationSuffix,
                    LocalHiddenTimetableRows provides hiddenRows,
                    LocalAttendanceMarks provides state.attendance.marks,
                    LocalCellSiblingsSink provides cellSiblingsSink,
                ) {
                    val weeklySectionContent: @Composable (Modifier) -> Unit = { sectionModifier ->
                        WeeklyScheduleSection(
                            modifier = sectionModifier,
                            schedule = state.schedule,
                            manualCourses = state.manualCourses,
                            allCourses = allVisibleCourses,
                            timingProfile = state.timingProfile,
                            uiSchema = state.uiSchema,
                            reminderRules = state.reminderRules,
                            courseNotes = state.courseNotes,
                            weekOffset = weekOffset,
                            minWeekOffset = minWeekOffset,
                            maxWeekOffset = maxWeekOffset,
                            onAddWeek = onAddWeek,
                            overrideTermStart = overrideTermStart,
                            weekPreview = weekPreview,
                            today = today,
                            todayArt = todayArt,
                            selectedCourseId = (state.selectionState as? ScheduleSelectionState.SingleCourse)?.courseId,
                            multiSelectMode = multiSelectMode,
                            multiSelectedIds = selectedIds,
                            onCellClick = onCellClickHandler,
                            onCourseLongClick = onLongClickHandler,
                            onWeekOffsetChange = onWeekOffsetChange,
                            onAddManualCourses = onAddManualCourses,
                            movableCourseIds = remember(state.manualCourses, scheduleDisplay.courseDragEnabled) {
                                if (scheduleDisplay.courseDragEnabled) {
                                    state.manualCourses.map { it.id }.toSet()
                                } else {
                                    emptySet()
                                }
                            },
                            onMoveCourse = onMoveManualCourse,
                            onResizeCourse = onResizeManualCourse,
                            onMoveBlocked = onMoveBlocked,
                            scheduleTextStyle = scheduleTextStyle,
                            scheduleCardStyle = scheduleCardStyle,
                            scheduleBackground = scheduleBackground,
                            backgroundPlaybackActive = viewMode == ScheduleViewMode.Week,
                            scheduleDisplay = scheduleDisplay,
                            customColorsAdaptToTheme = customColorsAdaptToTheme,
                            temporaryScheduleOverrides = temporaryScheduleOverrides,
                            holidayCalendar = holidayCalendar,
                            onDayHeaderClick = { date ->
                                // Tap opens that day's events when it has any; otherwise the day settings (holiday, leave, adjust).
                                val dayEvents = state.events.occurrencesOn(date)
                                if (dayEvents.isNotEmpty()) eventGroupDate = date else daySheetDate = date
                            },
                            onDayHeaderLongClick = { date -> daySheetDate = date },
                            events = if (showEvents) state.events else emptyList(),
                            eventMarkers = state.events,
                            onEventClick = ::openEvent,
                            onEventLongClick = { event, _ -> eventAction = event },
                            onEventGroupClick = { _, date -> eventGroupDate = date },
                            onSaveEvent = onSaveEvent,
                            termWeekCount = termWeekCount ?: editableMaxWeek,
                        )
                    }

                    val wideSchedule = this@BoxWithConstraints.maxWidth >= 600.dp
                    val rtl = androidx.compose.ui.platform.LocalLayoutDirection.current == androidx.compose.ui.unit.LayoutDirection.Rtl
                    AnimatedContent(
                        targetState = viewMode,
                        modifier = Modifier.fillMaxSize().clipToBounds(),
                        transitionSpec = {
                            sharedAxisX(targetState == ScheduleViewMode.Day, motionEnabled, rtl)
                        },
                        label = "schedule_view_mode",
                    ) { mode ->
                        Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
                        when (mode) {
                            ScheduleViewMode.Week -> if (wideSchedule) {
                                Row(modifier = Modifier.fillMaxSize()) {
                                    Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                                        weeklySectionContent(Modifier.fillMaxSize())
                                    }
                                    VerticalDivider(
                                        modifier = Modifier
                                            .fillMaxHeight()
                                            .padding(horizontal = 4.dp),
                                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                                    )
                                    LiveTodayOverview(snapshot = todaySnapshot, zone = zone) { overview ->
                                        TabletScheduleSidePane(
                                            modifier = Modifier
                                                .width(minOf(this@BoxWithConstraints.maxWidth * 0.36f, 360.dp).coerceAtLeast(280.dp))
                                                .fillMaxHeight(),
                                            todayOverview = overview,
                                            scheduleDisplay = scheduleDisplay,
                                            memos = state.memos,
                                            onOpenCourse = { course ->
                                                detailRequest = CourseDetailRequest(listOf(course), overview.date)
                                            },
                                            onOpenTodaySheet = { todaySheetOpen = true },
                                            onToggleMemo = { memo -> memoCompletion = MemoCompletionRequest.from(memo) },
                                        )
                                    }
                                }
                            } else {
                                weeklySectionContent(Modifier.fillMaxSize())
                            }

                            ScheduleViewMode.Day -> Column(Modifier.fillMaxSize()) {
                                AnimatedVisibility(
                                    visible = todayCardVisible,
                                    enter = if (motionEnabled) AppMotion.revealEnter else androidx.compose.animation.EnterTransition.None,
                                    exit = if (motionEnabled) AppMotion.revealExit else androidx.compose.animation.ExitTransition.None,
                                ) {
                                    LiveTodayOverview(snapshot = todaySnapshot, zone = zone) { overview ->
                                        TodayOverviewCard(
                                            state = overview,
                                            display = scheduleDisplay,
                                            onClick = { todaySheetOpen = true },
                                            modifier = Modifier.padding(start = 4.dp, end = 4.dp, top = 2.dp, bottom = 8.dp),
                                        )
                                    }
                                }
                                DailyScheduleSection(
                                    modifier = Modifier.fillMaxWidth().weight(1f),
                                    schedule = state.schedule,
                                    manualCourses = state.manualCourses,
                                    allCourses = allVisibleCourses,
                                    timingProfile = state.timingProfile,
                                    reminderRules = state.reminderRules,
                                    courseNotes = state.courseNotes,
                                    today = today,
                                    todayArt = todayArt,
                                    termStartDate = overrideTermStart,
                                    weekPreview = weekPreview,
                                    temporaryScheduleOverrides = if (weekPreview == null) temporaryScheduleOverrides else emptyList(),
                                    holidayCalendar = if (weekPreview == null) holidayCalendar else HolidayCalendarSettings.NONE,
                                    selectedCourseId = (state.selectionState as? ScheduleSelectionState.SingleCourse)?.courseId,
                                    multiSelectedIds = selectedIds,
                                    dayOffset = dayOffset,
                                    onDayOffsetChange = onDayOffsetChange,
                                    onCellClick = onCellClickHandler,
                                    onCourseLongClick = onLongClickHandler,
                                    scheduleTextStyle = scheduleTextStyle,
                                    scheduleCardStyle = scheduleCardStyle,
                                    scheduleDisplay = scheduleDisplay,
                                    customColorsAdaptToTheme = customColorsAdaptToTheme,
                                    onDayHeaderClick = { date ->
                                        // Tap opens that day's events when it has any; otherwise the day settings (holiday, leave, adjust).
                                        val dayEvents = state.events.occurrencesOn(date)
                                        if (dayEvents.isNotEmpty()) eventGroupDate = date else daySheetDate = date
                                    },
                                    onDayHeaderLongClick = { date -> daySheetDate = date },
                                    // Day view is an agenda for one day; its events default on and can be switched off.
                                    events = if (scheduleDisplay.dayViewEventsEnabled) state.events else emptyList(),
                                    onEventClick = ::openEvent,
                                    onEventLongClick = { event, _ -> eventAction = event },
                                )
                            }
                        }
                        }
                    }
                }
            }
        }

        AnimatedVisibility(
            visible = viewMode == ScheduleViewMode.Day && dayOffset != 0,
            enter = if (motionEnabled) {
                fadeIn(tween(160, easing = AppMotion.EmphasizedDecelerate)) +
                    slideInVertically(spring(dampingRatio = 0.78f, stiffness = 420f)) { it / 2 } +
                    scaleIn(spring(dampingRatio = 0.78f, stiffness = 420f), initialScale = 0.88f)
            } else androidx.compose.animation.EnterTransition.None,
            exit = if (motionEnabled) {
                fadeOut(tween(120, easing = AppMotion.EmphasizedAccelerate)) +
                    slideOutVertically(tween(160, easing = AppMotion.EmphasizedAccelerate)) { it / 3 } +
                    scaleOut(tween(140, easing = AppMotion.EmphasizedAccelerate), targetScale = 0.92f)
            } else androidx.compose.animation.ExitTransition.None,
            modifier = Modifier.align(Alignment.BottomEnd),
        ) {
            BackToTodayButton(
                onClick = onResetDay,
                modifier = Modifier.padding(end = 16.dp, bottom = 24.dp),
            )
        }

        if (multiSelectMode) {
            MultiSelectActionBar(
                selectedCount = selectedIds.size,
                onSetReminder = { alarmPermissionGate.require(context) { showBulkReminder = true } },
                onClear = {
                    multiSelectMode = false
                    selectedIds = emptySet()
                },
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(16.dp),
            )
        }

        if (showBulkReminder) {
            val selectedCourses = remember(selectedIds, allVisibleCourses) {
                allVisibleCourses.filter { it.id in selectedIds }
            }
            val containsExam = selectedCourses.any { it.category == CourseCategory.Exam }
            BulkReminderDialog(
                selectedCount = selectedIds.size,
                defaultAdvanceMinutes = if (containsExam) 40 else 20,
                containsExam = containsExam,
                onDismiss = { showBulkReminder = false },
                onConfirm = { advance, ringtone ->
                    onCreateBulkReminder(selectedIds, advance, ringtone)
                    showBulkReminder = false
                    multiSelectMode = false
                    selectedIds = emptySet()
                },
            )
        }

        detailRequest?.let { request ->
            val examRules = state.reminderRules.filter {
                it.pluginId == state.pluginId && it.isExamReminderRule()
            }
            val previewSourceWeek = weekPreview?.sourceWeekForPageDate(zone.today(), request.targetDate, scheduleDisplay.weekStartDay)
            CourseDetailDialog(
                courseEndWarningMode = scheduleDisplay.courseEndWarningMode,
                courses = request.courses,
                timingProfile = state.timingProfile,
                visibleWeekNumber = previewSourceWeek ?: computeWeekNumberForDate(overrideTermStart, request.targetDate),
                currentWeekNumber = computeWeekNumberForDate(overrideTermStart, zone.today()),
                sourceWeekOf = { selected -> previewSourceWeek ?: detailCourseWeekNumber(request.targetDate, selected, overrideTermStart,
                    temporaryScheduleOverrides, holidayCalendar) },
                isManual = { c -> state.manualCourses.any { it.id == c.id } },
                sourceName = state.schedule?.sourceName,
                importOrigin = state.schedule.toImportOrigin(),
                examReminderEnabled = examRules.isNotEmpty(),
                mutedExamCourseIds = examRules.flatMap { it.mutedCourseIds }.toSet(),
                targetDate = request.targetDate,
                dayIsHoliday = weekPreview == null && resolveScheduleDay(
                    request.targetDate,
                    temporaryScheduleOverrides,
                    holidayCalendar,
                ).isHoliday,
                isMovedIn = { c -> weekPreview == null && isCourseMovedTo(request.targetDate, c, temporaryScheduleOverrides) },
                isTemporarilyCancelled = { c ->
                    weekPreview == null && matchingTemporaryCancelRule(c, request.targetDate, temporaryScheduleOverrides) != null
                },
                noteTextOf = { c -> state.courseNotes.textOf(c.id) },
                sessionNoteTextOf = { c -> state.courseNotes.sessionTextOf(c.id, request.targetDate.toString()) },
                isPluginOverride = { c -> c.id in pluginCourseIds },
                existingCourses = allVisibleCourses,
                maxNodeCount = maxNodeCount,
                maxWeekCount = editableMaxWeek,
                sessionWeekCount = termWeekCount ?: editableMaxWeek,
                termStartDate = overrideTermStart,
                temporaryScheduleOverrides = temporaryScheduleOverrides,
                holidayCalendar = holidayCalendar,
                countHolidays = scheduleDisplay.courseSessionCountIncludeHolidays,
                onSaveNote = onSaveCourseNote,
                onSaveSessionNote = onSaveSessionCourseNote,
                onSaveCourse = { c ->
                    onSaveCoursesResult(listOf(c)) { ok ->
                        if (ok) {
                            detailRequest = request.copy(courses = request.courses.map { shown ->
                                if (shown.id != c.id) shown
                                else if (isCourseMovedTo(request.targetDate, shown, temporaryScheduleOverrides)) {
                                    c.copy(
                                        time = shown.time,
                                        reminderStartTime = shown.reminderStartTime,
                                        reminderEndTime = shown.reminderEndTime,
                                    )
                                } else c
                            })
                        }
                    }
                },
                onSaveCourses = { updates -> onSaveCoursesResult(updates) {} },
                onSaveCoursesResult = { updates, done ->
                    onSaveCoursesResult(updates) { ok ->
                        if (ok) {
                            val byId = updates.associateBy { it.id }
                            detailRequest = request.copy(courses = request.courses.map { shown ->
                                val updated = byId[shown.id] ?: return@map shown
                                if (isCourseMovedTo(request.targetDate, shown, temporaryScheduleOverrides)) {
                                    updated.copy(
                                        time = shown.time,
                                        reminderStartTime = shown.reminderStartTime,
                                        reminderEndTime = shown.reminderEndTime,
                                    )
                                } else updated
                            })
                        }
                        done(ok)
                    }
                },
                onRestorePluginCourse = { c ->
                    onRestorePluginCourse(c.id)
                    detailRequest = null
                },
                onTemporaryCancel = { c ->
                    onUpsertTemporaryScheduleOverride(
                        TemporaryScheduleOverride(
                            id = UUID.randomUUID().toString(),
                            type = TemporaryScheduleOverrideType.CancelCourse,
                            targetDate = request.targetDate.toString(),
                            cancelStartNode = c.time.startNode,
                            cancelEndNode = c.time.endNode,
                            cancelCourseId = c.id,
                        ),
                    )
                    detailRequest = null
                },
                onRestoreTemporaryCancel = { c ->
                    matchingTemporaryCancelRule(c, request.targetDate, temporaryScheduleOverrides)?.let {
                        onRemoveTemporaryScheduleOverride(it.id)
                    }
                    detailRequest = null
                },
                onDismiss = { detailRequest = null },
                onSetReminder = { c ->
                    // Gate reminder creation on required notification and scheduling access.
                    alarmPermissionGate.require(context) {
                        pendingReminderCourse = c
                        detailRequest = null
                    }
                },
                hasCancellableReminder = { c ->
                    cancellableReminderRuleIds(c, state.reminderRules).isNotEmpty()
                },
                onCancelReminder = { c ->
                    cancellableReminderRuleIds(c, state.reminderRules).forEach(onRemoveReminderRule)
                },
                onMuteExamReminder = { c -> onMuteExamReminder(c.id) },
                onRestoreExamReminder = { c -> onRestoreExamReminder(c.id) },
                onDelete = { c ->
                    onRemoveManualCourse(c.id)
                    val remaining = request.courses.filterNot { it.id == c.id }
                    detailRequest = remaining.takeIf { it.isNotEmpty() }?.let {
                        request.copy(courses = it)
                    }
                },
                onDeleteCurrent = { c ->
                    onRemoveCourseOccurrence(c, request.targetDate)
                    detailRequest = null
                },
                canDeleteCurrent = { c ->
                    detailCourseWeekNumber(
                        targetDate = request.targetDate,
                        course = c,
                        termStart = overrideTermStart,
                        overrides = temporaryScheduleOverrides,
                        holidays = holidayCalendar,
                    )?.let(c::isActiveInWeek) == true
                },
                scheduleCardStyle = scheduleCardStyle,
                onSetCustomCourseColor = onSetCustomCourseColor,
                memos = state.memos,
                onSaveMemo = onSaveMemo,
                attendance = state.attendance,
                onMarkAttendance = onMarkAttendance,
                onSetAbsenceAllowance = onSetAbsenceAllowance,
            )
        }

        AlarmPermissionGateHost(alarmPermissionGate)

        pendingReminderCourse?.let { course ->
            CourseReminderDialog(
                course = course,
                defaultAdvanceMinutes = if (course.category == CourseCategory.Exam) 40 else 20,
                onDismiss = { pendingReminderCourse = null },
                onConfirm = { advance, ringtone ->
                    onCreateCourseReminder(course.id, advance, ringtone)
                    pendingReminderCourse = null
                },
            )
        }

        actionSheetRequest?.let { request ->
            val course = request.course
            CourseActionSheet(
                course = course,
                manual = state.manualCourses.any { it.id == course.id },
                pluginOverride = state.manualCourses.any { it.id == course.id } && course.id in pluginCourseIds,
                position = request.position,
                siblings = request.siblings,
                onSelectCourse = { picked ->
                    actionSheetRequest = request.copy(course = picked)
                },
                onAddAtPosition = {
                    actionSheetRequest = null
                    quickAddRequest = QuickAddPositionRequest(request.position, request.date)
                },
                onDismiss = { actionSheetRequest = null },
                onEdit = {
                    actionSheetRequest = null
                    val displayed = request.displayed.firstOrNull { it.id == course.id } ?: course
                    val week = request.date?.let { date ->
                        weekPreview?.sourceWeekForPageDate(zone.today(), date, scheduleDisplay.weekStartDay)
                            ?: detailCourseWeekNumber(date, displayed, overrideTermStart, temporaryScheduleOverrides, holidayCalendar)
                    }
                    val options = timetableEditOptions(course, allVisibleCourses, week, scheduleCardStyle.customCourseColors)
                    if (options.whole == null) editRequest = options.single else pendingEdit = options
                },
                onMove = {
                    actionSheetRequest = null
                    moveRequest = course
                },
                onCopy = {
                    actionSheetRequest = null
                    copyRequest = course
                },
                onSetReminder = {
                    actionSheetRequest = null
                    alarmPermissionGate.require(context) { pendingReminderCourse = course }
                },
                onMultiSelect = {
                    actionSheetRequest = null
                    multiSelectMode = true
                    selectedIds = selectedIds + course.id
                },
                onDelete = {
                    actionSheetRequest = null
                    onRemoveManualCourse(course.id)
                },
                onDeleteCurrent = {
                    actionSheetRequest = null
                    request.date?.let { onRemoveCourseOccurrence(course, it) }
                },
                canDeleteCurrent = request.date?.let { date ->
                    val isCurrentOccurrence = detailCourseWeekNumber(
                        targetDate = date,
                        course = course,
                        termStart = overrideTermStart,
                        overrides = temporaryScheduleOverrides,
                        holidays = holidayCalendar,
                    )?.let(course::isActiveInWeek) == true
                    isCurrentOccurrence
                } ?: false,
                onRestorePlugin = {
                    actionSheetRequest = null
                    onRestorePluginCourse(course.id)
                },
            )
        }

        quickAddRequest?.let { req ->
            QuickAddCourseDialog(
                dayOfWeek = req.position.dayOfWeek,
                startNode = req.position.startNode,
                endNode = req.position.endNode,
                maxWeekCount = termWeekCount ?: editableMaxWeek,
                existingCourses = allVisibleCourses,
                slotLabel = state.timingProfile?.slotTimes?.firstOrNull {
                    it.startNode == req.position.startNode && it.endNode == req.position.endNode
                }?.label?.takeIf { it.isNotBlank() },
                slotTimes = state.timingProfile?.slotTimes.orEmpty(),
                defaultDate = req.date,
                termStartDate = overrideTermStart,
                onDismiss = { quickAddRequest = null },
                onConfirm = { added ->
                    onAddManualCourse(added)
                    quickAddRequest = null
                },
                onConfirmBatch = { courses ->
                    onAddManualCourses(courses)
                    quickAddRequest = null
                },
                onConfirmEvent = { addedEvent ->
                    onSaveEvent(addedEvent)
                    quickAddRequest = null
                },
            )
        }

        copyRequest?.let { source ->
            AddCourseDialog(
                onDismiss = { copyRequest = null },
                onConfirm = {},
                onConfirmBatch = { courses ->
                    onAddManualCourses(courses)
                    copyRequest = null
                },
                copyFrom = source,
                existingCourses = allVisibleCourses,
                maxNodeCount = maxNodeCount,
                maxWeekCount = editableMaxWeek,
                slotTimes = state.timingProfile?.slotTimes.orEmpty(),
                termStartDate = overrideTermStart,
            )
        }

        pendingEdit?.let { options ->
            CourseEditScopeDialog(
                options = options,
                onChoose = { editRequest = it; pendingEdit = null },
                onDismiss = { pendingEdit = null },
            )
        }

        editRequest?.let { target ->
            val course = target.initial
            AddCourseDialog(
                onDismiss = { editRequest = null },
                onConfirm = {
                    val updates = target.save(it)
                    onSaveCoursesResult(updates) { ok ->
                        if (ok) {
                            if (target.mode != CourseEditMode.Weeks) {
                                clearEditedLegacyColors(updates, allVisibleCourses, scheduleCardStyle.customCourseColors, onSetCustomCourseColor)
                            }
                            editRequest = null
                        }
                    }
                },
                editMode = target.mode,
                editHint = target.hint(),
                existingCourses = allVisibleCourses.filterNot { it.id == course.id },
                maxNodeCount = maxNodeCount,
                maxWeekCount = editableMaxWeek,
                initial = course,
                slotTimes = state.timingProfile?.slotTimes.orEmpty(),
            )
        }

        moveRequest?.let { course ->
            MoveCourseDialog(
                course = course,
                maxNodeCount = maxNodeCount,
                existingCourses = allVisibleCourses,
                slotTimes = state.timingProfile?.slotTimes.orEmpty(),
                onDismiss = { moveRequest = null },
                // Destination selection is provisional until confirmation.
                onConfirm = { time ->
                    moveRequest = null
                    onMoveManualCourse(course.id, time)
                },
            )
        }

        daySheetDate?.let { date ->
            // The day settings always open from here, with or without events; a plain tap on the date lists the events.
            val resolution = resolveScheduleDay(date, temporaryScheduleOverrides, holidayCalendar)
            val userEntry = holidayCalendar.userEntryOn(date)
            ScheduleDaySheet(
                date = date,
                weekdayLabel = stringResource(scheduleWeekdayFullRes(date.dayOfWeek.value)),
                effectiveHolidayName = resolution.takeIf { it.isHoliday }?.let { day ->
                    day.holidayNameRes?.let { stringResource(it) }
                        ?: day.holidayName
                        ?: stringResource(R.string.schedule_holiday_unnamed)
                },
                makeUpWorkday = resolution.isMakeUpWorkday,
                isToday = date == zone.today(),
                sourceDate = resolution.sourceDate.takeIf { it != date && !resolution.isHoliday },
                sourceWeekdayLabel = resolution.sourceDate
                    .takeIf { it != date && !resolution.isHoliday }
                    ?.let { stringResource(scheduleWeekdayFullRes(it.dayOfWeek.value)) },
                initialChoice = when (userEntry?.kind) {
                    HolidayEntryKind.Holiday -> ScheduleDayChoice.Holiday
                    HolidayEntryKind.Workday -> ScheduleDayChoice.Workday
                    null -> ScheduleDayChoice.Default
                },
                initialHolidayName = userEntry?.name.orEmpty(),
                onDismiss = { daySheetDate = null },
                onApply = { choice, name ->
                    daySheetDate = null
                    when (choice) {
                        ScheduleDayChoice.Default -> onRemoveHolidayEntry(date)
                        ScheduleDayChoice.Workday -> onUpsertHolidayEntry(
                            HolidayCalendarEntry(date = date.toString(), kind = HolidayEntryKind.Workday),
                        )
                        ScheduleDayChoice.Holiday -> onUpsertHolidayEntry(
                            HolidayCalendarEntry(
                                date = date.toString(),
                                kind = HolidayEntryKind.Holiday,
                                name = name,
                            ),
                        )
                    }
                },
            )
        }
    }
}

/**
 * The real timetable fed with sample courses, so every display, text, card and background setting shows up exactly
 * as it will on the schedule page and updates the moment it changes. Touches are blocked: it only previews.
 */
@Composable
fun ScheduleAppearancePreview(
    scheduleTextStyle: ScheduleTextStylePreferences,
    scheduleCardStyle: ScheduleCardStylePreferences,
    scheduleBackground: ScheduleBackgroundPreferences,
    scheduleDisplay: ScheduleDisplayPreferences,
    customColorsAdaptToTheme: Boolean,
    modifier: Modifier = Modifier,
    /** Limit preview to the first periods when space is constrained. */
    maxSlots: Int = Int.MAX_VALUE,
    maxHeight: Dp = Dp.Unspecified,
    viewMode: ScheduleViewMode = ScheduleViewMode.Week,
    viewportHeight: Dp = PREVIEW_PAGE_HEIGHT,
    exampleCourses: List<CourseItem>? = null,
) {
    // The scaled page is tall enough for every sample period; maxSlots only matters for callers that ask for fewer.
    val slotCount = maxSlots.coerceIn(1, PREVIEW_SLOT_TIMES.size)
    val zone = com.x500x.cursimple.feature.schedule.time.LocalAppZone.current
    // Week 1 is the current week, so the preview shows today highlighted just like the real page.
    val today = zone.today()
    val termStart = today.minusDays((today.dayOfWeek.value - 1).toLong())
    val eventTitle = stringResource(R.string.schedule_preview_event_title)
    val state = remember(today, termStart, slotCount, viewMode, eventTitle, exampleCourses) {
        val courses = exampleCourses ?: appearancePreviewCourses(slotCount)
        ScheduleUiState(
            initialized = true,
            timingProfile = TermTimingProfile(
                termStart.toString(),
                PREVIEW_SLOT_TIMES.take(slotCount).mapIndexed { index, (start, end) ->
                    ClassSlotTime(index + 1, index + 1, start, end)
                },
            ),
            manualCourses = if (viewMode == ScheduleViewMode.Day) {
                courses.firstOrNull { it.time.dayOfWeek == DayOfWeek.MONDAY.value }
                    ?.let { listOf(it.copy(time = it.time.copy(dayOfWeek = today.dayOfWeek.value))) }
                    .orEmpty()
            } else {
                courses
            },
            events = if (viewMode == ScheduleViewMode.Day) {
                listOf(ScheduleEvent("preview-event", eventTitle, today.toString(), "13:00", "13:45"))
            } else {
                emptyList()
            },
        )
    }
    // A phone-sized page scaled down to fit: the same fitting, lanes and text rules as the real page, just smaller.
    val boxHeight = if (maxHeight.isSpecified) maxHeight else viewportHeight * 0.5f
    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .height(boxHeight)
            .testTag("schedule-appearance-preview"),
        contentAlignment = Alignment.Center,
    ) {
        val scale = minOf(maxWidth / PREVIEW_PAGE_WIDTH, boxHeight / viewportHeight).coerceAtMost(1f)
        Box(
            modifier = Modifier
                .size(PREVIEW_PAGE_WIDTH * scale, viewportHeight * scale)
                .clip(RoundedCornerShape(14.dp))
                .background(MaterialTheme.colorScheme.surface),
        ) {
            Box(
                modifier = Modifier
                    .wrapContentSize(Alignment.TopStart, unbounded = true)
                    .requiredSize(PREVIEW_PAGE_WIDTH, viewportHeight)
                    .graphicsLayer {
                        scaleX = scale
                        scaleY = scale
                        transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0f, 0f)
                    },
            ) {
                CompositionLocalProvider(
                    LocalMinimumScheduleSlots provides slotCount,
                    LocalScheduleBackgroundAnimations provides false,
                ) {
                    ScheduleScreen(
                        state = state,
                        onCreateCourseReminder = { _, _, _ -> },
                        onMuteExamReminder = {},
                        onRestoreExamReminder = {},
                        onRemoveReminderRule = {},
                        onRemoveManualCourse = {},
                        onCreateBulkReminder = { _, _, _ -> },
                        onPrevWeek = {},
                        onNextWeek = {},
                        onPrevDay = {},
                        onNextDay = {},
                        onResetDay = {},
                        onOpenPluginMarket = {},
                        overrideTermStart = termStart,
                        weekOffset = 0,
                        minWeekOffset = 0,
                        maxWeekOffset = 0,
                        termWeekCount = 20,
                        viewMode = viewMode,
                        scheduleTextStyle = scheduleTextStyle,
                        scheduleCardStyle = scheduleCardStyle,
                        scheduleBackground = scheduleBackground,
                        scheduleDisplay = scheduleDisplay,
                        customColorsAdaptToTheme = customColorsAdaptToTheme,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
            // Swallow every touch: a preview must not open dialogs, switch weeks or add courses.
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .pointerInput(Unit) {
                        awaitPointerEventScope {
                            while (true) {
                                awaitPointerEvent(androidx.compose.ui.input.pointer.PointerEventPass.Initial)
                                    .changes.forEach { it.consume() }
                            }
                        }
                    },
            )
        }
    }
}

/** Size of the page the preview lays out before scaling it down, close to a phone's timetable area. */
// A typical phone timetable width; the preview is scaled down, not squeezed.
private val PREVIEW_PAGE_WIDTH = 420.dp
private val PREVIEW_PAGE_HEIGHT = 640.dp

@Composable
fun ScheduleImportWeekPreview(
    schedule: TermSchedule?,
    manualCourses: List<CourseItem>,
    weekNumber: Int,
    termStart: LocalDate?,
    timingProfile: TermTimingProfile?,
    scheduleTextStyle: ScheduleTextStylePreferences,
    scheduleCardStyle: ScheduleCardStylePreferences,
    scheduleBackground: ScheduleBackgroundPreferences,
    scheduleDisplay: ScheduleDisplayPreferences,
    customColorsAdaptToTheme: Boolean,
    temporaryScheduleOverrides: List<TemporaryScheduleOverride>,
    holidayCalendar: HolidayCalendarSettings,
    uiSchema: PluginUiSchema,
    events: List<ScheduleEvent>,
    showEvents: Boolean,
    importedCourseIds: Set<String>?,
    termWeekCount: Int,
    onOpenCourse: (List<CourseItem>, LocalDate) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val zone = LocalAppZone.current
    val startDay = scheduleDisplay.weekStartDay
    val today = zone.today()
    val thisWeek = displayWeekStartOf(today, startDay)
    val allCourses = remember(schedule, manualCourses) { schedule.allCoursesWith(manualCourses) }
    val previewFirstWeek = remember(termStart, allCourses) {
        if (termStart == null) courseWeekPreview(allCourses).firstCourseWeek else 1
    }
    val offset = weekNumber - (termStart?.let { displayWeekTermIndex(it, thisWeek) } ?: previewFirstWeek)
    val week = remember(offset, termStart, today, startDay, temporaryScheduleOverrides, holidayCalendar, weekNumber) {
        buildWeekModel(offset, termStart, today, temporaryScheduleOverrides, holidayCalendar, startDay).let { model ->
            if (termStart == null) model.copy(weekIndex = weekNumber, days = model.days.map { it.copy(isToday = false) }) else model
        }
    }
    val columns = remember(scheduleDisplay) { visibleColumnDayOfWeeks(scheduleDisplay) }
    val minimumSlots = LocalMinimumScheduleSlots.current
    val slots = remember(context, schedule, timingProfile, manualCourses, minimumSlots) {
        displaySlots(context, schedule, timingProfile, manualCourses, minimumSlots)
    }
    val entries = remember(allCourses, slots, week, termStart, temporaryScheduleOverrides, holidayCalendar, columns, scheduleDisplay) {
        entriesForScheduleLayout(buildWeekRenderEntries(
            allCourses = allCourses,
            slots = slots,
            weekIndex = week.weekIndex,
            totalScheduleDisplayEnabled = scheduleDisplay.totalScheduleDisplayEnabled,
            weekStart = week.weekStart.takeIf { termStart != null },
            termStart = termStart,
            temporaryScheduleOverrides = temporaryScheduleOverrides,
            holidayCalendar = holidayCalendar,
            columnDayOfWeeks = columns,
        ), scheduleDisplay.inactiveCourseDisplayMode)
    }
    val image = rememberScheduleBackgroundImage(
        scheduleBackground.imageUri?.takeIf { scheduleBackground.type == ScheduleBackgroundType.Image && it.isNotBlank() },
    )
    val markers = events.takeIf { termStart != null }.orEmpty()
    val hiddenRows = rememberHiddenTimetableRows(
        schedule, manualCourses, timingProfile, temporaryScheduleOverrides, termStart, termWeekCount,
    )
    key(weekNumber) {
        var zoom by remember { mutableFloatStateOf(1f) }
        CompositionLocalProvider(LocalHiddenTimetableRows provides hiddenRows) {
            ZoomableScheduleBox(
                enabled = scheduleDisplay.pinchZoomEnabled,
                zoom = zoom,
                onZoomChange = { zoom = it },
                modifier = modifier,
            ) { stickyOffset, pinned ->
                ScheduleGrid(
                    week = week, slots = slots, weekEntries = entries, timingProfile = timingProfile,
                    uiSchema = uiSchema, reminderRules = emptyList(), columnDayOfWeeks = columns,
                    scheduleTextStyle = scheduleTextStyle, scheduleCardStyle = scheduleCardStyle,
                    scheduleBackground = scheduleBackground, backgroundImage = image, backgroundPlaybackActive = false,
                    scheduleDisplay = scheduleDisplay, customColorsAdaptToTheme = customColorsAdaptToTheme,
                    selectedCourseId = null, multiSelectMode = false, multiSelectedIds = emptySet(),
                    onCellClick = onOpenCourse, onCourseLongClick = { course, date -> onOpenCourse(listOf(course), date) },
                    currentWeekIndex = weekNumber, overrideTermStart = termStart, stickyOffset = stickyOffset,
                    termWeekCount = termWeekCount,
                    pinnedHeaders = pinned, modifier = Modifier.fillMaxSize(), readOnly = true,
                    events = if (showEvents) markers else emptyList(), eventMarkers = markers,
                    importPreviewCourseIds = importedCourseIds,
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun WeeklyScheduleSection(
    schedule: TermSchedule?,
    manualCourses: List<CourseItem>,
    allCourses: List<CourseItem>,
    timingProfile: TermTimingProfile?,
    uiSchema: PluginUiSchema,
    reminderRules: List<com.x500x.cursimple.core.reminder.model.ReminderRule>,
    courseNotes: CourseNoteIndex = CourseNoteIndex(),
    weekOffset: Int,
    minWeekOffset: Int,
    maxWeekOffset: Int,
    onAddWeek: (() -> Unit)? = null,
    overrideTermStart: LocalDate?,
    weekPreview: CourseWeekPreview?,
    today: LocalDate,
    todayArt: SeasonalArt?,
    selectedCourseId: String?,
    multiSelectMode: Boolean,
    multiSelectedIds: Set<String>,
    onCellClick: (List<CourseItem>, LocalDate) -> Unit,
    onCourseLongClick: (CourseItem, LocalDate) -> Unit,
    onWeekOffsetChange: (Int) -> Unit,
    onAddManualCourses: (List<CourseItem>) -> Unit = {},
    movableCourseIds: Set<String> = emptySet(),
    onMoveCourse: (String, CourseTimeSlot) -> Unit = { _, _ -> },
    onResizeCourse: (String, CourseTimeSlot) -> Unit = { _, _ -> },
    onMoveBlocked: () -> Unit = {},
    scheduleTextStyle: ScheduleTextStylePreferences,
    scheduleCardStyle: ScheduleCardStylePreferences,
    scheduleBackground: ScheduleBackgroundPreferences,
    backgroundPlaybackActive: Boolean,
    scheduleDisplay: ScheduleDisplayPreferences,
    customColorsAdaptToTheme: Boolean,
    temporaryScheduleOverrides: List<TemporaryScheduleOverride> = emptyList(),
    holidayCalendar: HolidayCalendarSettings = HolidayCalendarSettings.NONE,
    onDayHeaderClick: (LocalDate) -> Unit = {},
    onDayHeaderLongClick: (LocalDate) -> Unit = {},
    events: List<ScheduleEvent> = emptyList(),
    eventMarkers: List<ScheduleEvent> = emptyList(),
    onEventClick: (ScheduleEvent, LocalDate) -> Unit = { _, _ -> },
    onEventLongClick: (ScheduleEvent, LocalDate) -> Unit = { _, _ -> },
    onEventGroupClick: (List<ScheduleEvent>, LocalDate) -> Unit = { _, _ -> },
    onSaveEvent: (ScheduleEvent) -> Unit = {},
    termWeekCount: Int = DEFAULT_TERM_WEEK_COUNT,
    modifier: Modifier = Modifier,
) {
    val slotContext = LocalContext.current
    val hiddenRows = LocalHiddenTimetableRows.current
    val minimumSlots = LocalMinimumScheduleSlots.current
    val slots = remember(slotContext, schedule, timingProfile, manualCourses, hiddenRows, minimumSlots) {
        visibleTimetableSlots(displaySlots(slotContext, schedule, timingProfile, manualCourses, minimumSlots), hiddenRows)
    }
    var zoom by rememberSaveable { mutableStateOf(1f) }
    if (!scheduleDisplay.pinchZoomEnabled && zoom != 1f) zoom = 1f
    val zoomed = zoom > SCHEDULE_ZOOM_EPSILON
    val columnDayOfWeeks = remember(
        scheduleDisplay.saturdayVisible,
        scheduleDisplay.weekendVisible,
        scheduleDisplay.weekStartDay,
    ) {
        visibleColumnDayOfWeeks(scheduleDisplay)
    }

    val safeMin = minWeekOffset.coerceAtMost(weekOffset)
    val safeMax = maxWeekOffset.coerceAtLeast(weekOffset)
    val addPageCount = if (onAddWeek != null) 1 else 0
    val weekPageCount = (safeMax.toLong() - safeMin + 1L)
        .coerceAtMost(Int.MAX_VALUE.toLong() - addPageCount).toInt()
    val pageCount = weekPageCount + addPageCount
    val initialPage = (weekOffset.toLong() - safeMin).coerceAtMost(weekPageCount.toLong() - 1L).toInt()
    val pagerState = androidx.compose.foundation.pager.rememberPagerState(
        initialPage = initialPage,
        pageCount = { pageCount },
    )
    // The trailing add-week page doesn't change weekOffset.
    val showingToday = weekOffset == 0 && (slots.isEmpty() || pagerState.currentPage == initialPage)
    val scene = rememberSeasonalScene(today, if (showingToday) todayArt else null)
    val radius = 28.dp
    Card(
        modifier = if (scene == null) modifier else modifier
            .testTag("schedule-seasonal-$today")
            .seasonalBorder(scene, radius, weekFrame = true),
        shape = RoundedCornerShape(radius),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(start = 4.dp, end = 3.dp, top = 4.dp, bottom = 4.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            if (slots.isEmpty()) {
                EmptyWeekState(schedule = schedule)
            } else {
                val backgroundImage = rememberScheduleBackgroundImage(
                    scheduleBackground.imageUri?.takeIf {
                        scheduleBackground.type == ScheduleBackgroundType.Image && it.isNotBlank()
                    },
                )
                val pagerMotionEnabled = AppMotion.isMotionEnabled(LocalContext.current)
                val pagerHaptics = rememberAppHaptics()
                val pagerLatestRequest = androidx.compose.runtime.remember {
                    androidx.compose.runtime.mutableIntStateOf(weekOffset)
                }
                val isReconciling = androidx.compose.runtime.remember {
                    androidx.compose.runtime.mutableStateOf(false)
                }
                androidx.compose.runtime.LaunchedEffect(weekOffset, safeMin, weekPageCount) {
                    val target = initialPage
                    if (pagerState.currentPage == target && pagerLatestRequest.intValue == weekOffset) {
                        return@LaunchedEffect
                    }
                    pagerLatestRequest.intValue = weekOffset
                    if (pagerState.currentPage != target) {
                        isReconciling.value = true
                        try {
                            if (pagerMotionEnabled) {
                                pagerState.animateScrollToPage(
                                    target,
                                    animationSpec = tween(AppMotion.PAGER_SETTLE_MILLIS, easing = AppMotion.EmphasizedDecelerate),
                                )
                            } else {
                                pagerState.scrollToPage(target)
                            }
                        } finally {
                            isReconciling.value = false
                        }
                    }
                }
                // Synchronize week offset after page-count changes even when pager index remains unchanged.
                androidx.compose.runtime.LaunchedEffect(weekPageCount, safeMin) {
                    val page = pagerState.currentPage
                    if (page >= weekPageCount) return@LaunchedEffect
                    val newOffset = page + safeMin
                    if (newOffset != weekOffset) {
                        pagerLatestRequest.intValue = newOffset
                        onWeekOffsetChange(newOffset)
                    }
                }
                // Long-lived collectors must read current page count and range rather than captured initial values.
                val latestWeekPageCount = androidx.compose.runtime.rememberUpdatedState(weekPageCount)
                val latestSafeMin = androidx.compose.runtime.rememberUpdatedState(safeMin)
                androidx.compose.runtime.LaunchedEffect(pagerState) {
                    androidx.compose.runtime.snapshotFlow {
                        if (pagerState.isScrollInProgress) pagerState.targetPage
                        else pagerState.currentPage
                    }
                        .drop(1)
                        .collect { page ->
                            if (isReconciling.value) return@collect
                            // The add-week page does not represent a teaching-week offset.
                            if (page >= latestWeekPageCount.value) return@collect
                            val newOffset = page + latestSafeMin.value
                            if (newOffset != pagerLatestRequest.intValue) {
                                pagerLatestRequest.intValue = newOffset
                                pagerHaptics.tick()
                                onWeekOffsetChange(newOffset)
                            }
                        }
                }

                // A cancelled programmatic scroll (for example when the week range changes while the
                // pager is animating) can leave it resting between two pages. That draws the whole
                // timetable offset sideways, and the reconciliation effects never repair it because
                // they only compare currentPage. Snap back once the pager is idle.
                androidx.compose.runtime.LaunchedEffect(pagerState) {
                    androidx.compose.runtime.snapshotFlow {
                        if (pagerState.isScrollInProgress) null else pagerState.currentPageOffsetFraction
                    }
                        .collect { fraction ->
                            if (fraction != null && kotlin.math.abs(fraction) > 0.001f) {
                                pagerState.scrollToPage(pagerState.currentPage)
                            }
                        }
                }

                ScheduleWeekPager(state = pagerState, userScrollEnabled = !zoomed) { page ->
                    if (onAddWeek != null && page == pageCount - 1) {
                        AddWeekPage(onClick = onAddWeek)
                        return@ScheduleWeekPager
                    }
                    val pageOffset = page + safeMin
                    val pageWeek = remember(
                        pageOffset,
                        overrideTermStart,
                        weekPreview,
                        today,
                        temporaryScheduleOverrides,
                        holidayCalendar,
                        scheduleDisplay.weekStartDay,
                    ) {
                        buildWeekModel(
                            weekOffset = pageOffset,
                            termStart = overrideTermStart,
                            today = today,
                            temporaryScheduleOverrides = if (weekPreview == null) temporaryScheduleOverrides else emptyList(),
                            holidayCalendar = if (weekPreview == null) holidayCalendar else HolidayCalendarSettings.NONE,
                            weekStartDay = scheduleDisplay.weekStartDay,
                            weekPreview = weekPreview,
                        )
                    }
                    val active = remember(
                        allCourses,
                        slots,
                        pageWeek.weekIndex,
                        pageWeek.weekStart,
                        scheduleDisplay.totalScheduleDisplayEnabled,
                        columnDayOfWeeks,
                        temporaryScheduleOverrides,
                        holidayCalendar,
                        overrideTermStart,
                        weekPreview,
                    ) {
                        buildWeekRenderEntries(
                            allCourses = allCourses,
                            slots = slots,
                            weekIndex = pageWeek.weekIndex,
                            totalScheduleDisplayEnabled = scheduleDisplay.totalScheduleDisplayEnabled,
                            weekNumberKnown = overrideTermStart != null || weekPreview != null,
                            weekStart = pageWeek.weekStart.takeIf { weekPreview == null },
                            termStart = overrideTermStart,
                            temporaryScheduleOverrides = temporaryScheduleOverrides,
                            holidayCalendar = holidayCalendar,
                            columnDayOfWeeks = columnDayOfWeeks,
                        )
                    }
                    val activeForLayout = remember(active, scheduleDisplay.inactiveCourseDisplayMode) {
                        entriesForScheduleLayout(active, scheduleDisplay.inactiveCourseDisplayMode)
                    }
                    val legendSink = LocalEndWarningLegendSink.current
                    if (page == pagerState.currentPage) {
                        val warnWeek = pageWeek.weekIndex.coerceAtLeast(1)
                        val warnings = remember(active, warnWeek, scheduleDisplay.courseEndWarningMode) {
                            if (scheduleDisplay.courseEndWarningMode == com.x500x.cursimple.core.kernel.model.CourseEndWarningMode.Off) emptySet()
                            else active.filter { !it.inactive && !it.onHoliday }
                                .map { courseEndWarning(warnWeek, it.course.weeks, scheduleDisplay.courseEndWarningMode) }.toSet()
                        }
                        val hasFinal = CourseEndWarning.FinalWeek in warnings
                        val hasNear = CourseEndWarning.NearEnd in warnings
                        androidx.compose.runtime.LaunchedEffect(hasFinal, hasNear) { legendSink(hasFinal, hasNear) }
                        androidx.compose.runtime.DisposableEffect(Unit) { onDispose { legendSink(false, false) } }
                    }
                    val pageModifier = Modifier
                        .fillMaxSize()
                        .testTag(if (page == pagerState.currentPage) "schedule-current-week" else "schedule-adjacent-week")
                        .graphicsLayer {
                            if (pagerMotionEnabled) {
                                val pageOffset = (pagerState.currentPage - page) + pagerState.currentPageOffsetFraction
                                val absFraction = kotlin.math.abs(pageOffset).coerceIn(0f, 1f)
                                // Avoid scaling the full timetable grid, which re-rasterizes text every frame.
                                alpha = 1f - absFraction * 0.18f
                            }
                        }
                    Box(modifier = pageModifier) {
                        if (pageWeek.weekIndex < 1 && activeForLayout.isEmpty()) {
                            EmptyWeekState(
                                schedule = schedule,
                                notStarted = true,
                                termStartDate = overrideTermStart,
                            )
                        } else {
                            Column(modifier = Modifier.fillMaxSize()) {
                                emptyScheduleHint(
                                    hasSchedule = schedule != null,
                                    hasAnyCourse = allCourses.isNotEmpty(),
                                    hasCoursesThisWeek = activeForLayout.isNotEmpty(),
                                )?.let { hint ->
                                    EmptyScheduleHintRow(
                                        text = LocalContext.current.emptyScheduleHintText(hint),
                                    )
                                }
                                ZoomableScheduleBox(
                                    enabled = scheduleDisplay.pinchZoomEnabled,
                                    zoom = zoom,
                                    onZoomChange = { zoom = it },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .weight(1f),
                                ) { stickyOffset, boxZoomed ->
                                    ScheduleGrid(
                                        modifier = Modifier.fillMaxSize(),
                                        isCurrentPage = page == pagerState.currentPage,
                                        stickyOffset = stickyOffset,
                                        pinnedHeaders = boxZoomed,
                                        week = pageWeek,
                                        slots = slots,
                                        weekEntries = activeForLayout,
                                        timingProfile = timingProfile,
                                        uiSchema = uiSchema,
                                        reminderRules = reminderRules,
                                        courseNotes = courseNotes,
                                        columnDayOfWeeks = columnDayOfWeeks,
                                        scheduleTextStyle = scheduleTextStyle,
                                        scheduleCardStyle = scheduleCardStyle,
                                        scheduleBackground = scheduleBackground,
                                        backgroundImage = backgroundImage,
                                        backgroundPlaybackActive = backgroundPlaybackActive &&
                                            backgroundImage?.animated == true && page == pagerState.currentPage &&
                                            !pagerState.isScrollInProgress,
                                        scheduleDisplay = scheduleDisplay,
                                        customColorsAdaptToTheme = customColorsAdaptToTheme,
                                        selectedCourseId = selectedCourseId,
                                        multiSelectMode = multiSelectMode,
                                        multiSelectedIds = multiSelectedIds,
                                        onCellClick = onCellClick,
                                        onCourseLongClick = onCourseLongClick,
                                        currentWeekIndex = pageWeek.weekIndex.coerceAtLeast(1),
                                        onAddManualCourses = onAddManualCourses,
                                        existingCourses = allCourses,
                                        movableCourseIds = movableCourseIds,
                                        onMoveCourse = onMoveCourse,
                                        onResizeCourse = onResizeCourse,
                                        onMoveBlocked = onMoveBlocked,
                                        onDayHeaderClick = onDayHeaderClick,
                                        onDayHeaderLongClick = onDayHeaderLongClick,
                                        events = events,
                                        eventMarkers = eventMarkers,
                                        onEventClick = onEventClick,
                                        onEventLongClick = onEventLongClick,
                                        onEventGroupClick = onEventGroupClick,
                                        onSaveEvent = onSaveEvent,
                                        overrideTermStart = overrideTermStart,
                                        termWeekCount = termWeekCount,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/** Trailing page for explicitly adding blank term weeks. */
@Composable
private fun AddWeekPage(onClick: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .clickable(onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.primaryContainer,
        ) {
            Box(
                modifier = Modifier.size(96.dp),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.Add,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(56.dp),
                )
            }
        }
        Spacer(Modifier.height(16.dp))
        Text(
            text = stringResource(R.string.schedule_add_week),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = stringResource(R.string.schedule_add_week_hint),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun DailyScheduleSection(
    schedule: TermSchedule?,
    manualCourses: List<CourseItem>,
    allCourses: List<CourseItem>,
    timingProfile: TermTimingProfile?,
    reminderRules: List<com.x500x.cursimple.core.reminder.model.ReminderRule>,
    courseNotes: CourseNoteIndex = CourseNoteIndex(),
    today: LocalDate,
    todayArt: SeasonalArt?,
    termStartDate: LocalDate?,
    weekPreview: CourseWeekPreview?,
    temporaryScheduleOverrides: List<TemporaryScheduleOverride>,
    holidayCalendar: HolidayCalendarSettings,
    selectedCourseId: String?,
    multiSelectedIds: Set<String>,
    dayOffset: Int,
    onDayOffsetChange: (Int) -> Unit,
    onCellClick: (List<CourseItem>, LocalDate) -> Unit,
    onCourseLongClick: (CourseItem, LocalDate) -> Unit,
    scheduleTextStyle: ScheduleTextStylePreferences,
    scheduleCardStyle: ScheduleCardStylePreferences,
    scheduleDisplay: ScheduleDisplayPreferences,
    customColorsAdaptToTheme: Boolean,
    onDayHeaderClick: (LocalDate) -> Unit = {},
    onDayHeaderLongClick: (LocalDate) -> Unit = {},
    events: List<ScheduleEvent> = emptyList(),
    onEventClick: (ScheduleEvent, LocalDate) -> Unit = { _, _ -> },
    onEventLongClick: (ScheduleEvent, LocalDate) -> Unit = { _, _ -> },
    modifier: Modifier = Modifier,
) {
    val slotContext = LocalContext.current
    val hiddenRows = LocalHiddenTimetableRows.current
    val minimumSlots = LocalMinimumScheduleSlots.current
    val slots = remember(slotContext, schedule, timingProfile, manualCourses, hiddenRows, minimumSlots) {
        visibleTimetableSlots(displaySlots(slotContext, schedule, timingProfile, manualCourses, minimumSlots), hiddenRows)
    }
    val allCoursesById = remember(allCourses) { allCourses.associateBy { it.id } }
    val coursesByWeekday = remember(allCourses) { allCourses.groupBy { it.time.dayOfWeek } }
    val adjustments = remember(temporaryScheduleOverrides) { ScheduleAdjustmentIndex(temporaryScheduleOverrides) }
    val targetDate = today.plusDays(dayOffset.toLong())
    val dayResolution = remember(targetDate, adjustments, holidayCalendar) {
        adjustments.resolve(targetDate, holidayCalendar)
    }
    val sourceDate = dayResolution.sourceDate
    val overrideLabel = sourceDate.takeIf { it != targetDate }?.let { sourceDateLabel(it) }
    val holidayLabel = dayResolution.holidayLabel()
    val scene = rememberSeasonalScene(today, if (targetDate == today) todayArt else null)

    Card(
        modifier = modifier.seasonalBorder(scene, 20.dp),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(start = 12.dp, end = 12.dp, top = if (scene == null) 10.dp else 6.dp, bottom = 10.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            DailyHeaderRow(
                date = targetDate,
                scene = scene,
                isToday = targetDate == today,
                overrideLabel = overrideLabel,
                holidayLabel = holidayLabel,
                onClick = { onDayHeaderClick(targetDate) },
                onLongClick = { onDayHeaderLongClick(targetDate) },
            )

            val pageCount = DAY_PAGE_SPAN * 2 + 1
            val pagerState = androidx.compose.foundation.pager.rememberPagerState(
                initialPage = (dayOffset + DAY_PAGE_SPAN).coerceIn(0, pageCount - 1),
                pageCount = { pageCount },
            )
            val dayMotionEnabled = AppMotion.isMotionEnabled(LocalContext.current)
            val dayHaptics = rememberAppHaptics()
            val latestRequest = remember { androidx.compose.runtime.mutableIntStateOf(dayOffset) }
            val reconciling = remember { androidx.compose.runtime.mutableStateOf(false) }
            androidx.compose.runtime.LaunchedEffect(dayOffset) {
                val target = (dayOffset + DAY_PAGE_SPAN).coerceIn(0, pageCount - 1)
                if (pagerState.currentPage == target && latestRequest.intValue == dayOffset) {
                    return@LaunchedEffect
                }
                latestRequest.intValue = dayOffset
                if (pagerState.currentPage != target) {
                    reconciling.value = true
                    try {
                        if (dayMotionEnabled) {
                            pagerState.animateScrollToPage(
                                target,
                                animationSpec = tween(AppMotion.PAGER_SETTLE_MILLIS, easing = AppMotion.EmphasizedDecelerate),
                            )
                        } else {
                            pagerState.scrollToPage(target)
                        }
                    } finally {
                        reconciling.value = false
                    }
                }
            }
            androidx.compose.runtime.LaunchedEffect(pagerState) {
                androidx.compose.runtime.snapshotFlow {
                    if (pagerState.isScrollInProgress) pagerState.targetPage else pagerState.currentPage
                }
                    .drop(1)
                    .collect { page ->
                        if (reconciling.value) return@collect
                        val offset = page - DAY_PAGE_SPAN
                        if (offset != latestRequest.intValue) {
                            latestRequest.intValue = offset
                            dayHaptics.tick()
                            onDayOffsetChange(offset)
                        }
                    }
            }

            androidx.compose.foundation.pager.HorizontalPager(
                state = pagerState,
                modifier = Modifier.fillMaxSize().testTag("schedule-day-pager"),
                beyondViewportPageCount = 1,
                pageSpacing = 8.dp,
            ) { page ->
                val animatedDate = today.plusDays((page - DAY_PAGE_SPAN).toLong())
                if (slots.isEmpty() || allCourses.isEmpty()) {
                    val pageHoliday = remember(animatedDate, adjustments, holidayCalendar) {
                        adjustments.resolve(animatedDate, holidayCalendar).holidayLabel()
                    }
                    EmptyWeekState(schedule = schedule, holidayLabel = pageHoliday)
                    return@HorizontalPager
                }
                // Cache resolved day courses across selection recompositions and adjacent pager pages.
                val dayEntry = remember(
                    animatedDate,
                    allCourses,
                    adjustments,
                    holidayCalendar,
                    termStartDate,
                    weekPreview,
                    today,
                    scheduleDisplay.weekStartDay,
                ) {
                    val resolution = adjustments.resolve(animatedDate, holidayCalendar)
                    val sourceDate = resolution.sourceDate
                    val weekNumber = weekPreview?.sourceWeekForPageDate(today, animatedDate, scheduleDisplay.weekStartDay)
                        ?: computeWeekNumberForDate(termStartDate, sourceDate)
                    val beforeTerm = termStartDate != null && weekNumber != null && weekNumber < 1
                    val dayChanges = adjustments.rulesTouching(animatedDate)
                    val movedInHere = coursesMovedToWithOrigin(
                        date = animatedDate,
                        overrides = dayChanges,
                        courseById = allCoursesById::get,
                        isOriginallyActive = { course, from ->
                            val fromWeek = computeWeekNumberForDate(termStartDate, from)
                            beforeTerm || fromWeek == null || course.isActiveInWeek(fromWeek)
                        },
                    )
                    val sourceWeekday = resolution.sourceDate.dayOfWeek.value
                    val partialSwap = resolution.makeUpNodeRange != null && resolution.sourceDate != animatedDate
                    val ownWeekday = animatedDate.dayOfWeek.value
                    val movedAwayIds = HashSet<String>(dayChanges.size)
                    for (rule in dayChanges) rule.courseIdMovedAwayOn(animatedDate)?.let(movedAwayIds::add)
                    val candidates = if (partialSwap) allCourses else coursesByWeekday[sourceWeekday].orEmpty()
                    val staying = ArrayList<Pair<CourseItem, LocalDate>>(candidates.size)
                    for (course in candidates) {
                        if (partialSwap) {
                            val weekday = course.time.dayOfWeek
                            if (weekday != sourceWeekday && weekday != ownWeekday) continue
                        }
                        if (course.id in movedAwayIds) continue
                        val courseSource = resolution.sourceDateFor(course) ?: continue
                        val courseWeek = computeWeekNumberForDate(termStartDate, courseSource) ?: weekNumber
                        if (beforeTerm || courseWeek == null || course.isActiveInWeek(courseWeek)) {
                            staying.add(course to courseSource)
                        }
                    }
                    // Explicit moves into holidays render active; untouched holiday courses remain visible but unavailable.
                    val holidayOverridden = resolution.isHoliday && movedInHere.isNotEmpty()
                    val courses = (movedInHere + staying.takeUnless { holidayOverridden }.orEmpty())
                        .distinctBy { (course, _) -> Triple(course.id, course.time.startNode, course.time.endNode) }
                        .sortedBy { it.first.time.startNode }
                    DailyPageEntry(
                        resolution = if (holidayOverridden) resolution.copy(isHoliday = false) else resolution,
                        beforeTerm = beforeTerm,
                        courses = courses.map { it.first },
                        sourceWeeks = courses.associate { (course, source) ->
                            course to (computeWeekNumberForDate(termStartDate, source) ?: weekNumber)
                        },
                    )
                }
                val animatedResolution = dayEntry.resolution
                val beforeTerm = dayEntry.beforeTerm
                val active = dayEntry.courses
                Box(
                    Modifier.fillMaxSize().graphicsLayer {
                        if (dayMotionEnabled) {
                            val distance = kotlin.math.abs(
                                (pagerState.currentPage - page) + pagerState.currentPageOffsetFraction,
                            ).coerceIn(0f, 1f)
                            alpha = 1f - 0.16f * distance
                        }
                    },
                ) {
                DayList(
                    slots = slots,
                    courses = active,
                    sourceWeeks = dayEntry.sourceWeeks,
                    onHoliday = animatedResolution.isHoliday,
                    beforeTerm = beforeTerm,
                    timingProfile = timingProfile,
                    targetDate = animatedDate,
                    temporaryScheduleOverrides = temporaryScheduleOverrides,
                    reminderRules = reminderRules,
                    courseNotes = courseNotes,
                    selectedCourseId = selectedCourseId,
                    multiSelectedIds = multiSelectedIds,
                    onCellClick = onCellClick,
                    onCourseLongClick = onCourseLongClick,
                    scheduleTextStyle = scheduleTextStyle,
                    scheduleCardStyle = scheduleCardStyle,
                    scheduleDisplay = scheduleDisplay,
                    customColorsAdaptToTheme = customColorsAdaptToTheme,
                    events = events,
                    onEventClick = onEventClick,
                    onEventLongClick = onEventLongClick,
                )
                }
            }
        }
    }
}

@Composable
private fun DailyHeaderRow(
    date: LocalDate,
    scene: SeasonalScene?,
    isToday: Boolean,
    overrideLabel: SourceDateLabel?,
    holidayLabel: HolidayLabel? = null,
    onClick: (() -> Unit)? = null,
    onLongClick: (() -> Unit)? = null,
) {
    val accents = com.x500x.cursimple.feature.schedule.theme.LocalScheduleAccents.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .let {
                if (onClick == null && onLongClick == null) {
                    it
                } else {
                    it.pointerInput(date) {
                        detectTapGestures(
                            onTap = { onClick?.invoke() },
                            onLongPress = { onLongClick?.invoke() },
                        )
                    }
                }
            }
            .padding(start = 4.dp, top = if (scene == null) 2.dp else 0.dp, bottom = if (scene == null) 6.dp else 0.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (isToday) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(accents.todayContainer)
                    .padding(horizontal = 8.dp, vertical = 4.dp),
            ) {
                Text(
                    text = stringResource(R.string.schedule_month_day, date.monthValue, date.dayOfMonth),
                    color = accents.todayOnContainer,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
            }
        } else {
            Text(
                text = stringResource(R.string.schedule_month_day, date.monthValue, date.dayOfMonth),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
        Text(
            text = stringResource(scheduleWeekdayFullRes(date.dayOfWeek.value)),
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (holidayLabel != null || overrideLabel != null) {
            val colors = MaterialTheme.colorScheme
            Box(Modifier.weight(1f)) {
                Surface(
                    color = if (holidayLabel != null) colors.tertiaryContainer else colors.primaryContainer,
                    shape = RoundedCornerShape(999.dp),
                ) {
                    Text(
                        text = if (holidayLabel != null) LocalContext.current.holidayLabelText(holidayLabel)
                        else stringResource(R.string.schedule_override_day, LocalContext.current.formatSourceDateLabel(checkNotNull(overrideLabel))),
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                        style = MaterialTheme.typography.labelSmall,
                        color = if (holidayLabel != null) colors.onTertiaryContainer else colors.onPrimaryContainer,
                    )
                }
            }
        } else if (scene != null) {
            Spacer(Modifier.weight(1f))
        }
        if (scene != null) SeasonalInfoButton(date, scene)
    }
}

@Composable
private fun DayList(
    slots: List<DisplaySlot>,
    courses: List<CourseItem>,
    sourceWeeks: Map<CourseItem, Int?>,
    onHoliday: Boolean,
    beforeTerm: Boolean,
    timingProfile: TermTimingProfile?,
    targetDate: LocalDate,
    temporaryScheduleOverrides: List<TemporaryScheduleOverride>,
    reminderRules: List<com.x500x.cursimple.core.reminder.model.ReminderRule>,
    courseNotes: CourseNoteIndex,
    selectedCourseId: String?,
    multiSelectedIds: Set<String>,
    onCellClick: (List<CourseItem>, LocalDate) -> Unit,
    onCourseLongClick: (CourseItem, LocalDate) -> Unit,
    scheduleTextStyle: ScheduleTextStylePreferences,
    scheduleCardStyle: ScheduleCardStylePreferences,
    scheduleDisplay: ScheduleDisplayPreferences,
    customColorsAdaptToTheme: Boolean,
    events: List<ScheduleEvent> = emptyList(),
    onEventClick: (ScheduleEvent, LocalDate) -> Unit = { _, _ -> },
    onEventLongClick: (ScheduleEvent, LocalDate) -> Unit = { _, _ -> },
) {
    val dayEvents = remember(events, targetDate) { events.occurrencesOn(targetDate) }
    val timedOrder = remember(slots, dayEvents, courses) {
        val eventKeys = dayEvents.map { (it.startMinute ?: 0) to it }
        val regular = mutableListOf<CourseItem>()
        // Typed-time courses get their own row at their minute, labelled with that time.
        val typedKeys = courses.mapNotNull { course ->
            val clock = course.clockRange()
            if (clock == null) {
                regular.add(course)
                return@mapNotNull null
            }
            clock.start to DisplaySlot(course.time.startNode, course.time.endNode, "",
                minuteText(clock.start), minuteText(clock.end)) to course
        }.groupBy({ it.first }, { it.second }).map { (key, list) -> key.first to DayCourseRow(key.second, list) }
        val slotKeys = slots.mapIndexedNotNull { index, slot ->
            val starting = regular.filter { it.time.startNode in slot.startNode..slot.endNode && it.time.endNode >= slot.startNode }
            if (starting.isEmpty()) return@mapIndexedNotNull null
            (clockMinute(slot.startTime) ?: (24 * 60 + index)) to DayCourseRow(slot, starting)
        }
        (slotKeys + typedKeys + eventKeys).sortedWith(compareBy({ it.first }, { if (it.second is ScheduleEvent) 1 else 0 }))
            .map { it.second }
    }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        timedOrder.forEach { item ->
            if (item is ScheduleEvent) {
                DayEventRow(
                    event = item,
                    cornerRadius = scheduleCardStyle.courseCornerRadiusDp.dp,
                    titleSizeSp = scheduleTextStyle.courseTextSizeSp.toFloat(),
                    onClick = { onEventClick(item, targetDate) },
                    onLongClick = { onEventLongClick(item, targetDate) },
                )
                return@forEach
            }
            val row = item as DayCourseRow
            DayRow(
                slot = row.slot,
                courses = row.courses,
                sourceWeeks = sourceWeeks,
                onHoliday = onHoliday,
                beforeTerm = beforeTerm,
                timingProfile = timingProfile,
                targetDate = targetDate,
                temporaryScheduleOverrides = temporaryScheduleOverrides,
                reminderRules = reminderRules,
                courseNotes = courseNotes,
                selectedCourseId = selectedCourseId,
                multiSelectedIds = multiSelectedIds,
                onCellClick = onCellClick,
                onCourseLongClick = onCourseLongClick,
                scheduleTextStyle = scheduleTextStyle,
                scheduleCardStyle = scheduleCardStyle,
                scheduleDisplay = scheduleDisplay,
                customColorsAdaptToTheme = customColorsAdaptToTheme,
            )
        }
        if (courses.isEmpty() && dayEvents.isEmpty()) {
            Text(
                text = stringResource(R.string.schedule_day_no_courses),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 24.dp),
                textAlign = TextAlign.Center,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(modifier = Modifier.height(40.dp))
    }
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun DayRow(
    slot: DisplaySlot,
    courses: List<CourseItem>,
    sourceWeeks: Map<CourseItem, Int?>,
    onHoliday: Boolean,
    beforeTerm: Boolean,
    timingProfile: TermTimingProfile?,
    targetDate: LocalDate,
    temporaryScheduleOverrides: List<TemporaryScheduleOverride>,
    reminderRules: List<com.x500x.cursimple.core.reminder.model.ReminderRule>,
    courseNotes: CourseNoteIndex,
    selectedCourseId: String?,
    multiSelectedIds: Set<String>,
    onCellClick: (List<CourseItem>, LocalDate) -> Unit,
    onCourseLongClick: (CourseItem, LocalDate) -> Unit,
    scheduleTextStyle: ScheduleTextStylePreferences,
    scheduleCardStyle: ScheduleCardStylePreferences,
    scheduleDisplay: ScheduleDisplayPreferences,
    customColorsAdaptToTheme: Boolean,
) {
    val accents = com.x500x.cursimple.feature.schedule.theme.LocalScheduleAccents.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Top,
    ) {
        Column(
            modifier = Modifier.widthIn(min = 38.dp, max = 52.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = slot.label,
                fontSize = 11.sp,
                color = MaterialTheme.colorScheme.onSurface,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center,
            )
            Text(
                text = slotTimeRange(slot),
                fontSize = 9.sp,
                lineHeight = 9.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                maxLines = 2,
            )
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .padding(start = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            courses.forEach { course ->
                val sourceWeek = sourceWeeks[course]
                val customColor = course.colorArgb
                    ?: scheduleCardStyle.customCourseColors[course.id]
                    ?: scheduleCardStyle.customCourseColors[course.title]
                val palette = courseColor(course.title, accents.coursePalette, customColor, course.colorEndArgb)
                val isExam = course.category == CourseCategory.Exam
                val temporarilyCancelled = isCourseTemporarilyCancelled(
                    date = targetDate,
                    course = course,
                    overrides = temporaryScheduleOverrides,
                )
                val unavailable = onHoliday || beforeTerm
                val containerColor = when {
                    unavailable -> accents.inactiveContainer
                    customColor != null -> palette.container
                    isExam -> MaterialTheme.colorScheme.errorContainer
                    else -> palette.container
                }
                val onColor = when {
                    unavailable -> accents.inactiveOnContainer
                    customColor != null -> palette.onContainer
                    isExam -> MaterialTheme.colorScheme.onErrorContainer
                    else -> palette.onContainer
                }
                val blendEnd = course.colorEndArgb?.takeIf { customColor != null && !unavailable }?.let { Color(it.toInt()) }
                val ownBorder = course.borderArgb?.takeIf { !unavailable }?.let { Color(it.toInt()) }
                val isSelected = course.id == selectedCourseId
                val isMultiSelected = course.id in multiSelectedIds
                val highlight = isSelected || isMultiSelected
                val shape = RoundedCornerShape(scheduleCardStyle.courseCornerRadiusDp.dp)
                val titleTextSize = if (isExam) {
                    scheduleTextStyle.examTextSizeSp
                } else {
                    scheduleTextStyle.courseTextSizeSp
                }
                val customTitleArgb =
                    if (isExam) scheduleTextStyle.examTextColorArgb else scheduleTextStyle.courseTextColorArgb
                val titleTextColor =
                    if (customTitleArgb == ScheduleTextStylePreferences.DEFAULT_TEXT_COLOR_ARGB) {
                        onColor
                    } else {
                        colorFromArgb(
                            customTitleArgb,
                            darkTheme = isDarkColorScheme(),
                            adaptToTheme = customColorsAdaptToTheme,
                            role = ScheduleCustomColorRole.Foreground,
                        )
                    }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        // Min intrinsic height lets the accent stripe below fill the card; without it the stripe collapses to nothing.
                        .height(IntrinsicSize.Min)
                        .clip(shape)
                        .then(
                            if (blendEnd != null) {
                                Modifier.background(fillBrush(containerColor, blendEnd, scheduleCardStyle.scheduleOpacityPercent.asAlpha()))
                            } else {
                                Modifier.background(
                                    containerColor.withOpacityPercent(
                                        if (unavailable) {
                                            scheduleCardStyle.inactiveCourseOpacityPercent
                                        } else {
                                            scheduleCardStyle.scheduleOpacityPercent
                                        },
                                    ),
                                )
                            },
                        )
                        .border(
                            BorderStroke(
                                when {
                                    highlight -> 2.dp
                                    ownBorder != null -> 1.5.dp
                                    isExam -> 1.5.dp
                                    else -> 0.dp
                                },
                                when {
                                    highlight -> MaterialTheme.colorScheme.primary
                                    ownBorder != null -> ownBorder
                                    isExam -> MaterialTheme.colorScheme.error
                                    else -> Color.Transparent
                                },
                            ),
                            shape,
                        )
                        .drawWithContent {
                            drawContent()
                            if (temporarilyCancelled) {
                                val strokeWidth = 2.dp.toPx()
                                drawLine(
                                    color = onColor.copy(alpha = 0.78f),
                                    start = androidx.compose.ui.geometry.Offset(0f, 0f),
                                    end = androidx.compose.ui.geometry.Offset(size.width, size.height),
                                    strokeWidth = strokeWidth,
                                    cap = StrokeCap.Round,
                                )
                                drawLine(
                                    color = onColor.copy(alpha = 0.78f),
                                    start = androidx.compose.ui.geometry.Offset(size.width, 0f),
                                    end = androidx.compose.ui.geometry.Offset(0f, size.height),
                                    strokeWidth = strokeWidth,
                                    cap = StrokeCap.Round,
                                )
                            }
                        }
                        .combinedClickable(
                            onClick = { onCellClick(listOf(course), targetDate) },
                            onLongClick = { onCourseLongClick(course, targetDate) },
                        ),
                ) {
                    Box(
                        modifier = Modifier
                            .width(4.dp)
                            .fillMaxHeight()
                            .background(onColor.copy(alpha = 0.9f)),
                    )
                    val textOverflow = if (scheduleTextStyle.truncationEllipsis) {
                        TextOverflow.Ellipsis
                    } else {
                        TextOverflow.Clip
                    }
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .padding(horizontal = 12.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(
                            text = course.titleForWeek(sourceWeek),
                            color = titleTextColor,
                            fontSize = titleTextSize.sp,
                            lineHeight = (titleTextSize + 2).sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 2,
                            overflow = textOverflow,
                        )
                        if (unavailable) {
                            Text(
                                text = stringResource(
                                    if (onHoliday) {
                                        R.string.schedule_status_on_holiday
                                    } else {
                                        R.string.schedule_status_other_week
                                    },
                                ),
                                color = onColor,
                                fontSize = 11.sp,
                                maxLines = 1,
                            )
                        }
                        if (isExam && !unavailable) {
                            Text(
                                text = stringResource(R.string.schedule_category_exam),
                                color = onColor,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                            )
                        }
                        val rowLocation = course.locationForWeek(sourceWeek)
                        if (scheduleDisplay.locationVisible && rowLocation.isNotBlank()) {
                            Text(
                                text = formatCourseLocation(rowLocation, scheduleDisplay, LocalScheduleLocationSuffix.current),
                                color = onColor.copy(alpha = 0.85f),
                                fontSize = 12.sp,
                                maxLines = 1,
                                overflow = textOverflow,
                            )
                        }
                        val rowTeacher = course.teacherForWeek(sourceWeek)
                        if (scheduleDisplay.teacherVisible && rowTeacher.isNotBlank()) {
                            Text(
                                text = rowTeacher,
                                color = onColor.copy(alpha = 0.82f),
                                fontSize = 12.sp,
                                maxLines = 1,
                                overflow = textOverflow,
                            )
                        }
                    }
                    Column(
                        modifier = Modifier.padding(end = 14.dp, top = 12.dp, bottom = 12.dp),
                        horizontalAlignment = Alignment.End,
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        // Typed-time courses are labelled by their clock time on the rail instead.
                        if (course.clockRange() == null) {
                            Text(
                                text = stringResource(R.string.schedule_period_compact, course.time.startNode),
                                color = onColor,
                                fontSize = 12.sp,
                            )
                        }
                        if (hasReminderForCourse(course, reminderRules, timingProfile)) {
                            Icon(
                                imageVector = Icons.Rounded.Notifications,
                                contentDescription = null,
                                tint = onColor,
                                modifier = Modifier.size(12.dp),
                            )
                        }
                        if (courseNotes.hasNoteOn(course.id, targetDate.toString())) {
                            Icon(
                                imageVector = Icons.Rounded.Edit,
                                contentDescription = null,
                                tint = onColor,
                                modifier = Modifier.size(12.dp),
                            )
                        }
                        if (isCourseMovedTo(targetDate, course, temporaryScheduleOverrides)) {
                            Box(
                                modifier = Modifier
                                    .size(18.dp)
                                    .clip(androidx.compose.foundation.shape.CircleShape)
                                    .background(MaterialTheme.colorScheme.primary),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = stringResource(R.string.schedule_moved_badge),
                                    color = MaterialTheme.colorScheme.onPrimary,
                                    fontSize = 11.sp,
                                    lineHeight = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    softWrap = false,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ScheduleInitializingState(
    motionEnabled: Boolean,
    modifier: Modifier = Modifier,
) {
    val tips = listOf(
        stringResource(R.string.schedule_loading_tip_1),
        stringResource(R.string.schedule_loading_tip_2),
        stringResource(R.string.schedule_loading_tip_3),
        stringResource(R.string.schedule_loading_tip_4),
        stringResource(R.string.schedule_loading_tip_5),
        stringResource(R.string.schedule_loading_tip_6),
        stringResource(R.string.schedule_loading_tip_7),
    )
    val infiniteTransition = androidx.compose.animation.core.rememberInfiniteTransition(label = "init-loader")
    val tipIndex = androidx.compose.runtime.remember {
        androidx.compose.runtime.mutableIntStateOf(tips.indices.random())
    }
    androidx.compose.runtime.LaunchedEffect(motionEnabled) {
        if (motionEnabled) {
            while (true) {
                kotlinx.coroutines.delay(1600)
                tipIndex.intValue = (tipIndex.intValue + 1) % tips.size
            }
        }
    }

    val cubeCount = 3
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            repeat(cubeCount) { index ->
                val phase = index * 0.18f
                val offset = if (motionEnabled) {
                    val animated by infiniteTransition.animateFloat(
                        initialValue = 0f,
                        targetValue = 1f,
                        animationSpec = androidx.compose.animation.core.infiniteRepeatable(
                            animation = androidx.compose.animation.core.tween(
                                durationMillis = 800,
                                delayMillis = (phase * 800).toInt(),
                                easing = androidx.compose.animation.core.FastOutSlowInEasing,
                            ),
                            repeatMode = androidx.compose.animation.core.RepeatMode.Reverse,
                        ),
                        label = "cube-$index",
                    )
                    animated
                } else {
                    0.25f + index * 0.2f
                }
                val translation = if (motionEnabled) -16.dp * offset else 0.dp
                Box(
                    modifier = Modifier
                        .offset(y = translation)
                        .size(14.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.5f + 0.5f * offset)),
                )
            }
        }
        Spacer(modifier = Modifier.height(28.dp))
        androidx.compose.animation.AnimatedContent(
            targetState = tipIndex.intValue,
            transitionSpec = {
                if (motionEnabled) {
                    (androidx.compose.animation.fadeIn(
                        animationSpec = androidx.compose.animation.core.tween(400),
                    ) + androidx.compose.animation.slideInVertically(
                        animationSpec = androidx.compose.animation.core.tween(400),
                    ) { it / 4 }).togetherWith(
                        androidx.compose.animation.fadeOut(
                            animationSpec = androidx.compose.animation.core.tween(300),
                        ) + androidx.compose.animation.slideOutVertically(
                            animationSpec = androidx.compose.animation.core.tween(300),
                        ) { -it / 4 },
                    )
                } else {
                    androidx.compose.animation.EnterTransition.None.togetherWith(
                        androidx.compose.animation.ExitTransition.None,
                    )
                }
            },
            label = "init-tip",
        ) { idx ->
            Text(
                text = tips[idx],
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                modifier = Modifier.padding(horizontal = 32.dp),
            )
        }
    }
}

@Composable
private fun BackToTodayButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptics = rememberAppHaptics()
    val press = remember { MutableInteractionSource() }
    Surface(
        onClick = {
            haptics.click()
            onClick()
        },
        interactionSource = press,
        modifier = modifier.heightIn(min = 48.dp).pressFeedback(press),
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.primary,
        tonalElevation = 6.dp,
        shadowElevation = 8.dp,
    ) {
        Text(
            text = stringResource(R.string.schedule_back_to_today),
            modifier = Modifier.padding(horizontal = 18.dp, vertical = 12.dp),
            color = MaterialTheme.colorScheme.onPrimary,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

internal fun computeWeekNumberForDate(
    termStart: LocalDate?,
    target: LocalDate,
): Int? = termStart?.let { resolveTermWeekNumber(it, target) }

internal fun detailWeekNumber(
    targetDate: LocalDate,
    termStart: LocalDate?,
    temporaryScheduleOverrides: List<TemporaryScheduleOverride>,
    holidayCalendar: HolidayCalendarSettings = HolidayCalendarSettings.NONE,
): Int? = computeWeekNumberForDate(
    termStart,
    resolveScheduleDay(targetDate, temporaryScheduleOverrides, holidayCalendar).sourceDate,
)

/** Individual moves and partial make-ups retain each course's original teaching week. */
internal fun detailCourseWeekNumber(
    targetDate: LocalDate,
    course: CourseItem,
    termStart: LocalDate?,
    overrides: List<TemporaryScheduleOverride>,
    holidays: HolidayCalendarSettings,
): Int? {
    val movedFrom = coursesMovedToWithOrigin(targetDate, overrides,
        courseById = { id -> course.takeIf { it.id == id } })
        .lastOrNull { (moved, _) -> moved.time == course.time }?.second
    if (movedFrom != null) return computeWeekNumberForDate(termStart, movedFrom)
    val day = resolveScheduleDay(targetDate, overrides, holidays)
    val source = day.sourceDateFor(course)
    return computeWeekNumberForDate(termStart, source ?: day.sourceDate)
}

internal sealed interface HolidayLabel {
    data class Named(val name: String) : HolidayLabel

    data class BuiltIn(val nameRes: Int) : HolidayLabel

    data object Unnamed : HolidayLabel
}

private fun ScheduleDayResolution.holidayLabel(): HolidayLabel? =
    if (isHoliday) holidayDisplayLabel(holidayName, holidayNameRes) else null

internal fun holidayDisplayLabel(holidayName: String?, holidayNameRes: Int? = null): HolidayLabel = when {
    holidayNameRes != null -> HolidayLabel.BuiltIn(holidayNameRes)
    !holidayName.isNullOrBlank() -> HolidayLabel.Named(holidayName)
    else -> HolidayLabel.Unnamed
}

internal fun Context.holidayLabelText(label: HolidayLabel): String = when (label) {
    is HolidayLabel.Named -> label.name
    is HolidayLabel.BuiltIn -> getString(label.nameRes)
    HolidayLabel.Unnamed -> getString(R.string.schedule_holiday_unnamed)
}

internal sealed interface EmptyScheduleHint {
    data object NeedsSync : EmptyScheduleHint

    data object NoCourses : EmptyScheduleHint

    /** Courses exist, but none occur this week. */
    data object NoCourseThisWeek : EmptyScheduleHint
}

internal fun emptyScheduleHint(
    hasSchedule: Boolean,
    hasAnyCourse: Boolean,
    hasCoursesThisWeek: Boolean,
): EmptyScheduleHint? = when {
    hasCoursesThisWeek -> null
    !hasAnyCourse && !hasSchedule -> EmptyScheduleHint.NeedsSync
    !hasAnyCourse -> EmptyScheduleHint.NoCourses
    else -> EmptyScheduleHint.NoCourseThisWeek
}

internal fun Context.emptyScheduleHintText(hint: EmptyScheduleHint): String = when (hint) {
    EmptyScheduleHint.NeedsSync -> getString(R.string.schedule_hint_needs_sync)
    EmptyScheduleHint.NoCourses -> getString(R.string.schedule_hint_no_courses)
    EmptyScheduleHint.NoCourseThisWeek -> getString(R.string.schedule_hint_no_course_this_week)
}

@Composable
private fun EmptyScheduleHintRow(text: String) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 6.dp),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(
                imageVector = Icons.Rounded.Info,
                contentDescription = null,
                modifier = Modifier.size(16.dp),
                tint = MaterialTheme.colorScheme.primary,
            )
            Text(
                text = text,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

internal data class ScheduleEmptyStateText(
    val title: String,
    val subtitle: String,
)

internal sealed interface ScheduleEmptyState {
    data class Holiday(val label: HolidayLabel) : ScheduleEmptyState

    data class NotStarted(val termStartMonth: Int, val termStartDay: Int) : ScheduleEmptyState

    data object NotStartedWithoutDate : ScheduleEmptyState

    data object NoSchedule : ScheduleEmptyState

    /** A timetable exists without courses in this week. */
    data object EmptyWeek : ScheduleEmptyState
}

/** Empty-state precedence: holiday, pre-term, then missing timetable. */
internal fun scheduleEmptyState(
    hasSchedule: Boolean,
    notStarted: Boolean = false,
    termStartDate: LocalDate? = null,
    holidayLabel: HolidayLabel? = null,
): ScheduleEmptyState = when {
    holidayLabel != null -> ScheduleEmptyState.Holiday(holidayLabel)

    notStarted -> termStartDate
        ?.let { ScheduleEmptyState.NotStarted(it.monthValue, it.dayOfMonth) }
        ?: ScheduleEmptyState.NotStartedWithoutDate

    !hasSchedule -> ScheduleEmptyState.NoSchedule

    else -> ScheduleEmptyState.EmptyWeek
}

internal fun Context.scheduleEmptyStateText(state: ScheduleEmptyState): ScheduleEmptyStateText =
    when (state) {
        is ScheduleEmptyState.Holiday -> ScheduleEmptyStateText(
            title = holidayLabelText(state.label),
            subtitle = getString(R.string.schedule_empty_holiday_subtitle),
        )

        is ScheduleEmptyState.NotStarted -> ScheduleEmptyStateText(
            title = getString(R.string.schedule_empty_not_started_title),
            subtitle = getString(
                R.string.schedule_empty_not_started_subtitle_date,
                state.termStartMonth,
                state.termStartDay,
            ),
        )

        ScheduleEmptyState.NotStartedWithoutDate -> ScheduleEmptyStateText(
            title = getString(R.string.schedule_empty_not_started_title),
            subtitle = getString(R.string.schedule_empty_not_started_subtitle),
        )

        ScheduleEmptyState.NoSchedule -> ScheduleEmptyStateText(
            title = getString(R.string.schedule_empty_no_schedule_title),
            subtitle = getString(R.string.schedule_empty_no_schedule_subtitle),
        )

        ScheduleEmptyState.EmptyWeek -> ScheduleEmptyStateText(
            title = getString(R.string.schedule_empty_week_title),
            subtitle = getString(R.string.schedule_empty_week_subtitle),
        )
    }

@Composable
private fun EmptyWeekState(
    schedule: TermSchedule?,
    notStarted: Boolean = false,
    termStartDate: LocalDate? = null,
    holidayLabel: HolidayLabel? = null,
) {
    val (title, subtitle) = LocalContext.current.scheduleEmptyStateText(
        scheduleEmptyState(
            hasSchedule = schedule != null,
            notStarted = notStarted,
            termStartDate = termStartDate,
            holidayLabel = holidayLabel,
        ),
    )
    // Fills what is left of the page so the message sits in the middle, not under the header.
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 24.dp, vertical = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically),
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onSurface,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center,
        )
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}

private data class GridAddRequest(
    val dayOfWeek: Int,
    val startNode: Int,
    val endNode: Int,
    val date: LocalDate? = null,
)

@Composable
private fun ScheduleGrid(
    week: WeekModel,
    slots: List<DisplaySlot>,
    weekEntries: List<CourseRenderEntry>,
    timingProfile: TermTimingProfile?,
    uiSchema: PluginUiSchema,
    reminderRules: List<com.x500x.cursimple.core.reminder.model.ReminderRule>,
    courseNotes: CourseNoteIndex = CourseNoteIndex(),
    columnDayOfWeeks: List<Int>,
    scheduleTextStyle: ScheduleTextStylePreferences,
    scheduleCardStyle: ScheduleCardStylePreferences,
    scheduleBackground: ScheduleBackgroundPreferences,
    backgroundImage: ScheduleBackgroundImage?,
    backgroundPlaybackActive: Boolean,
    scheduleDisplay: ScheduleDisplayPreferences,
    customColorsAdaptToTheme: Boolean,
    selectedCourseId: String?,
    multiSelectMode: Boolean,
    multiSelectedIds: Set<String>,
    onCellClick: (List<CourseItem>, LocalDate) -> Unit,
    onCourseLongClick: (CourseItem, LocalDate) -> Unit,
    currentWeekIndex: Int = 1,
    onAddManualCourses: (List<CourseItem>) -> Unit = {},
    existingCourses: List<CourseItem> = emptyList(),
    movableCourseIds: Set<String> = emptySet(),
    onMoveCourse: (String, CourseTimeSlot) -> Unit = { _, _ -> },
    onResizeCourse: (String, CourseTimeSlot) -> Unit = { _, _ -> },
    onMoveBlocked: () -> Unit = {},
    onDayHeaderClick: (LocalDate) -> Unit = {},
    onDayHeaderLongClick: (LocalDate) -> Unit = {},
    events: List<ScheduleEvent> = emptyList(),
    eventMarkers: List<ScheduleEvent> = emptyList(),
    onEventClick: (ScheduleEvent, LocalDate) -> Unit = { _, _ -> },
    onEventLongClick: (ScheduleEvent, LocalDate) -> Unit = { _, _ -> },
    onEventGroupClick: (List<ScheduleEvent>, LocalDate) -> Unit = { _, _ -> },
    onSaveEvent: (ScheduleEvent) -> Unit = {},
    overrideTermStart: LocalDate? = null,
    termWeekCount: Int = DEFAULT_TERM_WEEK_COUNT,
    stickyOffset: () -> androidx.compose.ui.unit.IntOffset = { androidx.compose.ui.unit.IntOffset.Zero },
    pinnedHeaders: Boolean = false,
    isCurrentPage: Boolean = true,
    modifier: Modifier = Modifier,
    readOnly: Boolean = false,
    importPreviewCourseIds: Set<String>? = null,
) {
    val visibleDays = remember(week.days, columnDayOfWeeks) {
        week.days.filter { it.dayOfWeek in columnDayOfWeeks }
    }
    val dayColumnCount = visibleDays.size.coerceAtLeast(1)
    val todayIndex = visibleDays.indexOfFirst { it.isToday }
    // With Sunday first and weekends hidden, the first visible day is Monday.
    val firstDate = visibleDays.firstOrNull()?.date ?: week.weekStart
    val dayEvents = remember(events, firstDate, visibleDays.size) {
        events.occurrencesByDay(firstDate, visibleDays.size)
    }
    val eventCounts = remember(eventMarkers, firstDate, dayEvents) {
        if (eventMarkers === events) IntArray(visibleDays.size) { dayEvents[it].size }
        else eventMarkers.occurrenceCounts(firstDate, visibleDays.size)
    }
    val slotClocks = remember(slots) { slots.map { it.clock() } }
    val activeEntries = remember(weekEntries, slotClocks, dayEvents, readOnly) {
        // Import previews need all the reference courses, including ones behind a draft.
        if (readOnly) weekEntries else weekGridEntries(weekEntries, slotClocks, dayEvents)
    }
    val timeline = remember(slotClocks, dayEvents, activeEntries) {
        GridTimeline.build(
            slots = slotClocks,
            events = buildList {
                for (day in dayEvents) for (event in day) {
                    add(MinuteRange(event.startMinute!!, event.endMinute!!))
                }
                activeEntries.mapNotNullTo(this) { it.course.clockRange() }
            },
        )
    }
    val rows = timeline.rows

    // Keep quick-add hint state at grid scope; expire it after 2.5 seconds.
    val haptics = rememberAppHaptics()
    val motionEnabled = AppMotion.isMotionEnabled(LocalContext.current)
    val cellSiblings = LocalCellSiblingsSink.current
    var hintCell by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf<GridHint?>(null) }
    var addRequest by androidx.compose.runtime.remember {
        androidx.compose.runtime.mutableStateOf<GridAddRequest?>(null)
    }
    var overflowPick by androidx.compose.runtime.remember {
        androidx.compose.runtime.mutableStateOf<Pair<DayOverflow, LocalDate>?>(null)
    }
    androidx.compose.runtime.LaunchedEffect(hintCell) {
        if (hintCell != null) {
            kotlinx.coroutines.delay(2500)
            hintCell = null
        }
    }

    val timelineZone = LocalAppZone.current
    var timelineNow by remember(timelineZone) { mutableStateOf(BeijingTime.nowDateTimeIn(timelineZone)) }
    var laneNowMinute by remember(timelineZone) { mutableStateOf(timelineNow.withSecond(0).withNano(0)) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val showIndicator = scheduleDisplay.timelineIndicatorEnabled && timeline.hasTimedAnchors
    androidx.compose.runtime.LaunchedEffect(lifecycle, isCurrentPage, showIndicator, timelineZone, visibleDays, timeline) {
        if (!isCurrentPage) return@LaunchedEffect
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                val now = BeijingTime.nowDateTimeIn(timelineZone)
                val minute = now.withSecond(0).withNano(0)
                laneNowMinute = minute
                val ticking = showIndicator && visibleDays.any { it.date == now.toLocalDate() } &&
                    timeline.indicatorVisibleAt(now.hour * 60f + now.minute + now.second / 60f)
                if (showIndicator) timelineNow = now
                kotlinx.coroutines.delay(if (ticking) 1_000L - now.nano / 1_000_000L else millisToNextMinute(now))
            }
        }
    }

    var draggingCourseId by androidx.compose.runtime.remember {
        androidx.compose.runtime.mutableStateOf<String?>(null)
    }
    var dragOffset by androidx.compose.runtime.remember {
        androidx.compose.runtime.mutableStateOf(androidx.compose.ui.geometry.Offset.Zero)
    }
    val currentDragOffset = remember { { dragOffset } }
    var resizingCourseId by androidx.compose.runtime.remember {
        androidx.compose.runtime.mutableStateOf<String?>(null)
    }
    var resizingEdge by androidx.compose.runtime.remember {
        androidx.compose.runtime.mutableStateOf(CourseResizeEdge.Bottom)
    }
    var resizeOffsetY by androidx.compose.runtime.remember {
        androidx.compose.runtime.mutableStateOf(0f)
    }
    val occupiedByOthers = androidx.compose.runtime.remember(
        activeEntries,
        draggingCourseId,
        resizingCourseId,
    ) {
        (draggingCourseId ?: resizingCourseId)
            ?.let { occupiedCellsExcluding(activeEntries, it) }
            .orEmpty()
    }

    val slotLabelChars = remember(slots) { timeColumnLabelChars(slots.map { it.label }) }
    val gridScrollState = rememberScrollState()
    androidx.compose.foundation.layout.BoxWithConstraints(modifier = modifier) {
        val timeColumnWidth = timeColumnWidth(maxWidth, scheduleTextStyle.headerTextSizeSp, slotLabelChars, scheduleDisplay.timeColumnWidthDp)
        // Calculate header height with font scaling for weekday, date and override text.
        val headerDensity = androidx.compose.ui.platform.LocalDensity.current
        val dayHeaderEstimate = dayHeaderHeight(
            density = headerDensity,
            headerTextSizeSp = scheduleTextStyle.headerTextSizeSp,
            hasExtraLine = visibleDays.any {
                it.overrideLabel != null || it.holidayLabel != null || it.isMakeUpWorkday
            },
        )
        // Fonts with tall line metrics outgrow the estimate; fit the rows below the header actually drawn.
        var measuredDayHeaderHeight by remember(dayHeaderEstimate, headerDensity) { mutableStateOf(0.dp) }
        val dayHeaderMinHeight = maxOf(dayHeaderEstimate, measuredDayHeaderHeight)
        val totalWidth = maxWidth
        val gridAvailable = totalWidth - timeColumnWidth
        // Keep ordinary days at least two title characters wide when crowded days widen.
        val titleEmDp = scheduleTextStyle.courseTextSizeSp * headerDensity.fontScale
        val minColumnDp = maxOf(MIN_DAY_COLUMN_DP, titleEmDp * 2.1f + CARD_TEXT_INSET_DP)
        // Preserve both the course title and the time gutter when fitting a short window.
        val timeLabelHeight = scheduleTextStyle.headerTextSizeSp * TEXT_LINE_HEIGHT_RATIO
        val clockHeight = if (scheduleDisplay.nodeColumnTimeEnabled) {
            ((scheduleTextStyle.headerTextSizeSp - 3).coerceAtLeast(8) + 2) * 2f + 2f
        } else 0f
        val minSqueezedSlotHeight = maxOf(
            titleEmDp * TEXT_LINE_HEIGHT_RATIO + CARD_TEXT_INSET_DP,
            (timeLabelHeight + clockHeight) * headerDensity.fontScale + 6f,
        ).dp
        // Measure whether the complete period-and-event timeline fits; otherwise permit vertical scrolling.
        val periodFit = resolveScheduleGridFit(
            rowFitMode = scheduleDisplay.rowFitMode,
            slotCount = slots.size,
            timelineTotalUnits = timeline.totalUnits,
            availableHeight = maxHeight,
            dayHeaderHeight = dayHeaderMinHeight,
            defaultCardHeight = scheduleCardStyle.courseCardHeightDp.dp,
            hasInsertedRows = timeline.hasInsertedRows,
            minSqueezedSlotHeight = minSqueezedSlotHeight,
        )
        val cellGroups = remember(activeEntries, timeline, periodFit.slotHeight, importPreviewCourseIds) {
            groupCourseCells(activeEntries, timeline, EVENT_MIN_HEIGHT / periodFit.slotHeight, importPreviewCourseIds)
        }
        val nowUnitsByDay = remember(laneNowMinute, visibleDays, timeline) {
            val today = laneNowMinute.toLocalDate()
            val minuteOfDay = laneNowMinute.hour * 60 + laneNowMinute.minute
            visibleDays.map { day -> if (day.date == today) timeline.yOf(minuteOfDay.toFloat()) else null }
        }
        // Lane order changes only when now crosses a card edge, not on every minute.
        val todayColumn = nowUnitsByDay.indexOfFirst { it != null }
        val fitMinEventUnits = EVENT_MIN_HEIGHT / periodFit.slotHeight
        val fitEdges = remember(cellGroups, dayEvents, timeline, periodFit.slotHeight, todayColumn) {
            laneClockEdges(cellGroups, dayEvents, timeline, fitMinEventUnits, todayColumn)
        }
        val fitLanePhase = laneClockPhase(nowUnitsByDay.getOrNull(todayColumn), fitEdges)
        val fitLayout = remember(cellGroups, dayEvents, timeline, periodFit.slotHeight, dayColumnCount, gridAvailable, minColumnDp, fitLanePhase) {
            layoutDayLanes(cellGroups, dayEvents, timeline, fitMinEventUnits, dayColumnCount, gridAvailable.value, minColumnDp, nowUnitsByDay)
        }
        // Rows that only fit by squeezing course names into slivers count as overflow too.
        val titleSlotHeight = remember(fitLayout, scheduleTextStyle, headerDensity.fontScale) {
            titleSlotHeightNeeded(
                cellGroups = cellGroups,
                layout = fitLayout,
                timeline = timeline,
                minEventUnits = EVENT_MIN_HEIGHT / periodFit.slotHeight,
                unitWidthDp = gridAvailable.value / fitLayout.columns.totalUnits,
                titleSizeSp = scheduleTextStyle.courseTextSizeSp,
                autoShrink = scheduleTextStyle.autoShrinkLongTitles,
                fontScale = headerDensity.fontScale,
            ).dp
        }
        val fitResolution = resolveScheduleGridFit(
            rowFitMode = scheduleDisplay.rowFitMode,
            slotCount = slots.size,
            timelineTotalUnits = timeline.totalUnits,
            availableHeight = maxHeight,
            dayHeaderHeight = dayHeaderMinHeight,
            defaultCardHeight = scheduleCardStyle.courseCardHeightDp.dp,
            hasInsertedRows = timeline.hasInsertedRows,
            titleSlotHeight = titleSlotHeight,
            autoScrollWhenCrowded = scheduleDisplay.autoScrollWhenCrowded,
            minSqueezedSlotHeight = minSqueezedSlotHeight,
        )
        val fitMode = fitResolution.fitMode
        val isOverflowing = fitResolution.isOverflowing
        val slotHeight = fitResolution.slotHeight
        val gridHeight = slotHeight * timeline.totalUnits

        // Auto-scroll is temporary and silent: the saved preference stays, so deleting extra items restores one page.
        androidx.compose.runtime.LaunchedEffect(isOverflowing, isCurrentPage, readOnly) {
            if (isCurrentPage && !readOnly) ScheduleOverflowState.update(isOverflowing)
        }

        val minEventUnits = EVENT_MIN_HEIGHT / slotHeight
        val sameSpans = remember(cellGroups, dayEvents, timeline, fitMinEventUnits, minEventUnits) {
            sameDayLaneSpans(cellGroups, dayEvents, timeline, fitMinEventUnits, minEventUnits)
        }
        val shownEdges = remember(fitEdges, sameSpans, cellGroups, dayEvents, timeline, minEventUnits, todayColumn) {
            if (sameSpans) fitEdges
            else laneClockEdges(cellGroups, dayEvents, timeline, minEventUnits, todayColumn)
        }
        val shownPhase = laneClockPhase(nowUnitsByDay.getOrNull(todayColumn), shownEdges)
        val reuseFitLayout = slotHeight == periodFit.slotHeight || (sameSpans && fitLayout.overflows.isEmpty())
        val dayLayout = remember(fitLayout, reuseFitLayout, minEventUnits, shownPhase) {
            if (reuseFitLayout) {
                fitLayout
            } else {
                layoutDayLanes(cellGroups, dayEvents, timeline, minEventUnits, dayColumnCount, gridAvailable.value, minColumnDp, nowUnitsByDay)
            }
        }
        val hiddenItems = dayLayout.hidden
        val dayEventGroups = dayLayout.dayEventGroups
        val lanes = dayLayout.lanes
        val fittedColumns = dayLayout.columns
        // The days always fill exactly the space beside the time column, so a saved gutter width is honoured;
        // crowded weeks get narrower columns instead of pushing the grid past the screen.
        val dayColumnWidth = gridAvailable / fittedColumns.totalUnits
        val gridWidth = dayColumnWidth * fittedColumns.totalUnits
        val columnX: (Int) -> Dp = { index -> dayColumnWidth * fittedColumns.start(index) }
        val columnWidth: (Int) -> Dp = { index -> dayColumnWidth * fittedColumns.width(index) }
        // Left and width of a lane; the course and event lanes of a day keep a small gap between them.
        val laneBounds: (LanePosition, Int) -> Pair<Dp, Dp> = { lane, dayIndex ->
            val (laneStart, laneSpan) = laneFraction(lane)
            val colWidth = columnWidth(dayIndex)
            val leading = if (lane.lane > 0) LANE_INNER_INSET else 1.dp
            val trailing = if (lane.lane < lane.laneCount - 1) LANE_INNER_INSET else 1.dp
            (columnX(dayIndex) + colWidth * laneStart + leading) to (colWidth * laneSpan - leading - trailing)
        }
        // What is really drawn per day: blank space beside or below a card still takes taps, so a partly
        // occupied period can receive another course.
        val hideInactive = scheduleDisplay.inactiveCourseDisplayMode ==
            com.x500x.cursimple.core.data.InactiveCourseDisplayMode.Hidden
        val occupiedRects: List<List<GridRect>> = remember(dayLayout, slotHeight, dayColumnWidth, cellGroups, minEventUnits, hideInactive) {
            val byDay = List(dayColumnCount) { mutableListOf<GridRect>() }
            fun add(day: Int, lane: LanePosition, top: Float, bottom: Float) {
                val (x, w) = laneBounds(lane, day)
                // Keep the lane gap on both sides so a blank hint lines up with the lane a card would take.
                val gap = LANE_INNER_INSET.value * 2f
                byDay.getOrNull(day)?.add(
                    GridRect(x.value - gap, (slotHeight * top).value, x.value + w.value + gap, (slotHeight * bottom).value),
                )
            }
            cellGroups.forEach { cell ->
                if (cell in hiddenItems || (hideInactive && cell.main.inactive)) return@forEach
                val (top, spanBottom) = cell.span(timeline, minEventUnits)
                add(cell.dayIndex, lanes[cell] ?: LanePosition(0, 1), top, dayLayout.trimmedBottoms[cell] ?: spanBottom)
            }
            dayEventGroups.forEachIndexed { dayIndex, groups ->
                groups.forEach { group ->
                    val key = EventLaneKey(dayIndex, group.key)
                    val bottom = dayLayout.trimmedBottoms[key] ?: group.bottom
                    if (key !in hiddenItems && key in lanes) add(dayIndex, lanes.getValue(key), group.top, bottom)
                    val dotsKey = EventDotsLaneKey(dayIndex, group.key)
                    if (group.events.size > 1 && dotsKey !in hiddenItems) {
                        add(dayIndex, lanes[dotsKey] ?: LanePosition(1, 2), group.top, bottom)
                    }
                }
            }
            dayLayout.overflows.forEach { add(it.dayIndex, it.position, it.top, it.bottom) }
            byDay
        }

        // Apply backgrounds beneath both header and period columns.
        ScheduleGridBackground(
            scheduleBackground = scheduleBackground,
            backgroundImage = backgroundImage,
            backgroundPlaybackActive = backgroundPlaybackActive,
            scheduleCardStyle = scheduleCardStyle,
            customColorsAdaptToTheme = customColorsAdaptToTheme,
            modifier = Modifier
                .width(totalWidth)
                .height(dayHeaderMinHeight + gridHeight)
                .clip(RoundedCornerShape(16.dp)),
        )

        // Fit mode normally has nothing to scroll; headers or fonts taller than estimated still reach the last period.
        // A zoomed fitted page pans in the zoom box instead.
        Column(modifier = Modifier.verticalScroll(gridScrollState, enabled = !fitMode || !pinnedHeaders)) {
            val pinnedColor = MaterialTheme.colorScheme.surface
            val pinnedBackground = if (pinnedHeaders) Modifier.background(pinnedColor) else Modifier
            Row(
                modifier = Modifier
                    .zIndex(2f)
                    .graphicsLayer { translationY = stickyOffset().y.toFloat() }
                    .then(pinnedBackground)
                    .heightIn(min = dayHeaderMinHeight)
                    .onSizeChanged { size ->
                        val height = with(headerDensity) { size.height.toDp() }
                        if (height > measuredDayHeaderHeight + 0.5.dp) measuredDayHeaderHeight = height
                    },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .zIndex(1f)
                        .graphicsLayer { translationX = stickyOffset().x.toFloat() }
                        .then(pinnedBackground),
                ) {
                    MonthCornerCell(
                        monthNumber = week.days.firstOrNull()?.monthNumber,
                        width = timeColumnWidth,
                        scheduleTextStyle = scheduleTextStyle,
                        customColorsAdaptToTheme = customColorsAdaptToTheme,
                    )
                }
                visibleDays.forEachIndexed { index, day ->
                    DayHeader(
                        day = day,
                        width = columnWidth(index),
                        scheduleTextStyle = scheduleTextStyle,
                        customColorsAdaptToTheme = customColorsAdaptToTheme,
                        eventCount = eventCounts[index],
                        onClick = { onDayHeaderClick(day.date) },
                        onLongClick = { onDayHeaderLongClick(day.date) },
                    )
                }
            }

            Row(verticalAlignment = Alignment.Top) {
                Column(
                    modifier = Modifier
                        .zIndex(1f)
                        .graphicsLayer { translationX = stickyOffset().x.toFloat() }
                        .then(pinnedBackground)
                        .width(timeColumnWidth)
                        .testTag("schedule-time-column"),
                ) {
                    rows.forEach { row ->
                        when (row) {
                            is TimelineRow.Slot -> TimeCell(
                                slot = slots[row.index],
                                height = slotHeight,
                                showTime = scheduleDisplay.nodeColumnTimeEnabled,
                                scheduleTextStyle = scheduleTextStyle,
                                customColorsAdaptToTheme = customColorsAdaptToTheme,
                            )
                            is TimelineRow.Gap -> InsertedTimeCell(
                                startMinute = row.startMinute,
                                endMinute = row.endMinute,
                                height = slotHeight * row.height,
                                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.85f),
                            )
                        }
                    }
                }

                Box(
                    modifier = Modifier
                        .width(gridWidth)
                        .height(gridHeight),
                ) {
                    val density = androidx.compose.ui.platform.LocalDensity.current
                    val darkTheme = isDarkColorScheme()
                    val insertedTint = MaterialTheme.colorScheme.primary.copy(alpha = 0.06f)
                    // A faint wash on today's column makes it easy to find among narrow columns.
                    val todayTint = MaterialTheme.colorScheme.primary.copy(alpha = 0.03f)
                    val defaultOutlineColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                    val majorBreakTint = MaterialTheme.colorScheme.primary.copy(alpha = 0.08f)
                    val dashPathEffect = remember(density, scheduleCardStyle.gridBorderDashed) {
                        if (scheduleCardStyle.gridBorderDashed) {
                            with(density) { PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 4.dp.toPx()), 0f) }
                        } else null
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .drawBehind {
                                val lineColor = colorFromArgb(
                                    scheduleCardStyle.gridBorderColorArgb,
                                    darkTheme = darkTheme,
                                    adaptToTheme = customColorsAdaptToTheme,
                                    role = ScheduleCustomColorRole.Foreground,
                                )
                                    .withOpacityPercent(scheduleCardStyle.gridBorderOpacityPercent)
                                if (todayIndex >= 0) {
                                    drawRect(
                                        color = todayTint,
                                        topLeft = androidx.compose.ui.geometry.Offset(columnX(todayIndex).toPx(), 0f),
                                        size = androidx.compose.ui.geometry.Size(columnWidth(todayIndex).toPx(), size.height),
                                    )
                                }
                                for (row in rows) {
                                    if (row is TimelineRow.Gap) {
                                        drawRect(
                                            color = insertedTint,
                                            topLeft = androidx.compose.ui.geometry.Offset(0f, row.top * slotHeight.toPx()),
                                            size = androidx.compose.ui.geometry.Size(size.width, row.height * slotHeight.toPx()),
                                        )
                                    }
                                }
                                // The percent is a transparency: 0 is solid. Solid lines used to be treated as "off",
                                // so choosing a colour and leaving the slider at 0 drew nothing at all.
                                val gridLinesEnabled = scheduleDisplay.gridDashedLinesEnabled || scheduleCardStyle.gridBorderWidthDp > 0f
                                val rawStroke = scheduleCardStyle.gridBorderWidthDp.dp.toPx()
                                val strokeWidth = if (gridLinesEnabled) {
                                    maxOf(rawStroke, 1.dp.toPx())
                                } else {
                                    0f
                                }
                                if (strokeWidth > 0f) {
                                    val pathEffect = dashPathEffect
                                    // Fully transparent lines would be invisible with no way to tell why, so fall back to the theme outline.
                                    val effectiveLineColor = if (lineColor.alpha <= 0.01f) defaultOutlineColor else lineColor
                                    for (i in 1 until rows.size) {
                                        val y = slotHeight.toPx() * rows[i].top
                                        val prev = rows[i - 1]
                                        val curr = rows[i]
                                        val isMajorBreak = scheduleDisplay.periodBreakDividersEnabled &&
                                            prev.endMinute != null && curr.startMinute != null &&
                                            (curr.startMinute!! - prev.endMinute!! >= 35)
                                        if (isMajorBreak) {
                                            drawRect(
                                                color = majorBreakTint,
                                                topLeft = androidx.compose.ui.geometry.Offset(0f, y - 2.dp.toPx()),
                                                size = androidx.compose.ui.geometry.Size(size.width, 4.dp.toPx()),
                                            )
                                        }
                                        drawLine(
                                            color = effectiveLineColor,
                                            start = androidx.compose.ui.geometry.Offset(0f, y),
                                            end = androidx.compose.ui.geometry.Offset(size.width, y),
                                            strokeWidth = strokeWidth,
                                            pathEffect = pathEffect,
                                        )
                                    }
                                    for (i in 1 until dayColumnCount) {
                                        val x = columnX(i).toPx()
                                        drawLine(
                                            color = effectiveLineColor,
                                            start = androidx.compose.ui.geometry.Offset(x, 0f),
                                            end = androidx.compose.ui.geometry.Offset(x, size.height),
                                            strokeWidth = strokeWidth,
                                            pathEffect = pathEffect,
                                        )
                                    }
                                }
                            }
                            .drawWithContent {
                                drawContent()
                                val now = timelineNow
                                val todayColIndex = visibleDays.indexOfFirst { it.date == now.toLocalDate() }
                                if (showIndicator && isCurrentPage && todayColIndex in 0 until dayColumnCount) {
                                    val nowMinute = now.hour * 60f + now.minute + now.second / 60f
                                    if (timeline.indicatorVisibleAt(nowMinute)) {
                                        val y = timeline.yOf(nowMinute) * slotHeight.toPx()
                                        val xStart = columnX(todayColIndex).toPx()
                                        val xEnd = xStart + columnWidth(todayColIndex).toPx()
                                        val indicatorColor = androidx.compose.ui.graphics.Color(0xFFE53935)
                                        drawLine(
                                            color = indicatorColor,
                                            start = androidx.compose.ui.geometry.Offset(xStart, y),
                                            end = androidx.compose.ui.geometry.Offset(xEnd, y),
                                            strokeWidth = 2.dp.toPx(),
                                        )
                                        drawCircle(
                                            color = indicatorColor,
                                            radius = 3.5.dp.toPx(),
                                            center = androidx.compose.ui.geometry.Offset(xStart + 3.5.dp.toPx(), y),
                                        )
                                    }
                                }
                            }
                            .pointerInput(slots.size, dayColumnWidth, slotHeight, occupiedRects, fittedColumns, timeline, readOnly) {
                                if (readOnly) return@pointerInput
                                // The free rectangle under a tap, or null when a card (or a chip) is there.
                                fun blankHintAt(offset: androidx.compose.ui.geometry.Offset): GridHint? {
                                    val dayWidthPx = with(density) { dayColumnWidth.toPx() }
                                    val slotHeightPx = with(density) { slotHeight.toPx() }
                                    val day = fittedColumns.indexAt(offset.x / dayWidthPx)
                                    val slot = timeline.slotIndexAt(offset.y / slotHeightPx) ?: return null
                                    val xDp = with(density) { offset.x.toDp().value }
                                    val yDp = with(density) { offset.y.toDp().value }
                                    val colLeft = (dayColumnWidth * fittedColumns.start(day)).value
                                    val colRight = colLeft + (dayColumnWidth * fittedColumns.width(day)).value
                                    val rowTop = (slotHeight * timeline.slotTop(slot)).value
                                    val bounds = GridRect(colLeft + 1f, rowTop + 1f, colRight - 1f, rowTop + slotHeight.value - 2f)
                                    val rect = findBlankRect(xDp, yDp, bounds, occupiedRects.getOrNull(day).orEmpty(), BLANK_MIN_DP)
                                        ?: return null
                                    return GridHint(day, slot, rect)
                                }
                                detectTapGestures(
                                    onTap = { offset: androidx.compose.ui.geometry.Offset ->
                                        val hint = blankHintAt(offset) ?: return@detectTapGestures
                                        haptics.tick()
                                        hintCell = hint
                                    },
                                    // Blank-cell double taps open the same day policy sheet as header taps.
                                    onDoubleTap = { offset: androidx.compose.ui.geometry.Offset ->
                                        val hint = blankHintAt(offset) ?: return@detectTapGestures
                                        visibleDays.getOrNull(hint.day)?.let { onDayHeaderLongClick(it.date) }
                                    },
                                )
                            },
                    ) {

                        val dayWidthPx = with(density) { dayColumnWidth.toPx() }
                        val slotHeightPx = with(density) { slotHeight.toPx() }
                        // Map timeline positions to nearest periods before applying equal-row drag calculations.
                        val snapDragY: (Int, Float) -> Float = { startRow, dy ->
                            if (!timeline.hasInsertedRows) {
                                dy
                            } else {
                                val target = timeline.nearestSlotIndex(timeline.slotTop(startRow) + dy / slotHeightPx)
                                (target - startRow) * slotHeightPx
                            }
                        }
                        val snapDragX: (Int, Float) -> Float = { startDay, dx ->
                            if (fittedColumns.isUniform) {
                                dx
                            } else {
                                val center = fittedColumns.start(startDay) + fittedColumns.width(startDay) / 2f
                                val target = fittedColumns.indexAt(center + dx / dayWidthPx)
                                (target - startDay) * dayWidthPx
                            }
                        }
                        val snapResizeY: (CourseResizeEdge, Int, Int, Float) -> Float = { edge, startRow, span, dy ->
                            if (!timeline.hasInsertedRows) {
                                dy
                            } else if (edge == CourseResizeEdge.Top) {
                                snapDragY(startRow, dy)
                            } else {
                                val endRow = startRow + span - 1
                                val target = timeline.nearestSlotIndex(timeline.slotBottom(endRow) + dy / slotHeightPx - 1f)
                                (target - endRow) * slotHeightPx
                            }
                        }
                        val draggedPlacement = remember(draggingCourseId, activeEntries) {
                            draggingCourseId?.let { id ->
                                activeEntries.firstOrNull { it.course.id == id }?.placement
                            }
                        }
                        if (draggedPlacement != null) {
                            // Drag coordinates are continuous. Only a change of target cell invalidates composition.
                            val target by remember(
                                draggedPlacement, timeline, fittedColumns, dayWidthPx, slotHeightPx,
                                dayColumnCount, slots.size, occupiedByOthers,
                            ) {
                                derivedStateOf(structuralEqualityPolicy()) {
                                    val offset = dragOffset
                                    resolveCourseDragTarget(
                                        startDayIndex = draggedPlacement.dayIndex,
                                        startRowIndex = draggedPlacement.rowIndex,
                                        rowSpan = draggedPlacement.rowSpan,
                                        dragOffsetX = snapDragX(draggedPlacement.dayIndex, offset.x),
                                        dragOffsetY = snapDragY(draggedPlacement.rowIndex, offset.y),
                                        dayColumnWidthPx = dayWidthPx,
                                        slotHeightPx = slotHeightPx,
                                        dayColumnCount = dayColumnCount,
                                        slotCount = slots.size,
                                        occupiedByOthers = occupiedByOthers,
                                    )
                                }
                            }
                            val span = draggedPlacement.rowSpan
                            Box(
                                modifier = Modifier
                                    .width(columnWidth(target.dayIndex) - 2.dp)
                                    .height(
                                        slotHeight * (timeline.slotBottom(target.rowIndex + span - 1) - timeline.slotTop(target.rowIndex)) - 3.dp,
                                    )
                                    .offset(
                                        x = columnX(target.dayIndex) + 1.dp,
                                        y = slotHeight * timeline.slotTop(target.rowIndex) + 1.dp,
                                    )
                                    .background(
                                        color = if (target.isValid) {
                                            MaterialTheme.colorScheme.primary.copy(alpha = 0.18f)
                                        } else {
                                            MaterialTheme.colorScheme.error.copy(alpha = 0.18f)
                                        },
                                        shape = RoundedCornerShape(8.dp),
                                    )
                                    .border(
                                        BorderStroke(
                                            2.dp,
                                            if (target.isValid) {
                                                MaterialTheme.colorScheme.primary
                                            } else {
                                                MaterialTheme.colorScheme.error
                                            },
                                        ),
                                        RoundedCornerShape(8.dp),
                                    ),
                            )
                        }

                        cellGroups.forEach { cell ->
                            if (cell in hiddenItems) return@forEach
                            val sortedCourses = cell.courses
                            val count = sortedCourses.size
                            val columnDate = visibleDays.getOrNull(cell.dayIndex)?.date ?: week.weekStart
                            val (courseTop, spanBottom) = cell.span(timeline, minEventUnits)
                            val courseBottom = dayLayout.trimmedBottoms[cell] ?: spanBottom
                            val cellHeight = slotHeight * (courseBottom - courseTop) - 3.dp
                            val (cellX, cellWidth) = laneBounds(lanes[cell] ?: LanePosition(0, 1), cell.dayIndex)
                            val cellY = slotHeight * courseTop + 1.dp
                            val entry = cell.main
                            val placement = entry.placement
                            val course = entry.course
                            val highlightedImport = importPreviewCourseIds?.let(entry::isHighlightedImport)
                            val clock = course.clockRange()
                            val isMultiSelected = course.id in multiSelectedIds
                            val isDragging = course.id == draggingCourseId
                            CourseBlock(
                                course = course,
                                displayTitle = course.titleForWeek(entry.sourceWeekIndex),
                                displayLocation = course.locationForWeek(entry.sourceWeekIndex),
                                displayTeacher = course.teacherForWeek(entry.sourceWeekIndex),
                                badges = badgesForCourse(
                                    course,
                                    uiSchema.courseBadges,
                                    LocalScheduleLocationSuffix.current,
                                ),
                                hasReminder = hasReminderForCourse(course, reminderRules, timingProfile),
                                hasNote = courseNotes.hasNoteOn(course.id, columnDate.toString()),
                                attendanceStatus = LocalAttendanceMarks.current[memoCourseKey(course.title) to columnDate.toString()],
                                endWarning = if (scheduleDisplay.courseEndWarningMode != com.x500x.cursimple.core.kernel.model.CourseEndWarningMode.Off) {
                                    courseEndWarning(currentWeekIndex, course.weeks, scheduleDisplay.courseEndWarningMode)
                                } else {
                                    CourseEndWarning.None
                                },
                                selected = course.id == selectedCourseId || highlightedImport == true,
                                highlightedImport = highlightedImport,
                                inactive = entry.inactive,
                                onHoliday = entry.onHoliday,
                                temporarilyCancelled = entry.temporarilyCancelled,
                                movedIn = entry.movedIn,
                                cellCount = count,
                                multiSelectMode = multiSelectMode,
                                multiSelected = isMultiSelected,
                                scheduleTextStyle = scheduleTextStyle,
                                scheduleCardStyle = scheduleCardStyle,
                                scheduleDisplay = scheduleDisplay,
                                customColorsAdaptToTheme = customColorsAdaptToTheme,
                                width = cellWidth,
                                height = cellHeight,
                                offsetX = cellX,
                                offsetY = cellY,
                                onClick = { onCellClick(sortedCourses, columnDate) },
                                onLongClick = {
                                    // The action sheet lets the user switch among the cell's courses.
                                    cellSiblings(cell.siblings)
                                    onCourseLongClick(course, columnDate)
                                },
                                // Dragging snaps to periods, so typed-time courses are edited in the form instead.
                                dragEnabled = count == 1 && course.id in movableCourseIds && clock == null &&
                                    !multiSelectMode &&
                                    resizingCourseId == null,
                                resizeEnabled = count == 1 && course.id in movableCourseIds && clock == null &&
                                    !multiSelectMode &&
                                    draggingCourseId == null,
                                onResizeStart = { edge ->
                                    haptics.heavy()
                                    resizingCourseId = course.id
                                    resizingEdge = edge
                                    resizeOffsetY = 0f
                                },
                                onResizeDelta = { delta -> resizeOffsetY += delta },
                                onResizeStop = {
                                    val settled = resizeOffsetY
                                    val edge = resizingEdge
                                    resizingCourseId = null
                                    resizeOffsetY = 0f
                                    val target = resolveCourseResizeTarget(
                                        startRowIndex = placement.rowIndex,
                                        rowSpan = placement.rowSpan,
                                        edge = edge,
                                        dragOffsetY = snapResizeY(edge, placement.rowIndex, placement.rowSpan, settled),
                                        slotHeightPx = slotHeightPx,
                                        slotCount = slots.size,
                                        dayIndex = placement.dayIndex,
                                        occupiedByOthers = occupiedByOthers,
                                    )
                                    when {
                                        !target.isValid -> {
                                            haptics.heavy()
                                            onMoveBlocked()
                                        }
                                        !target.isResizeFrom(placement.rowIndex, placement.rowSpan) -> Unit
                                        else -> {
                                            val dayOfWeek = columnDayOfWeeks.getOrNull(placement.dayIndex)
                                            if (dayOfWeek != null) {
                                                resizedCourseTime(target, dayOfWeek, slots)
                                                    ?.let { time ->
                                                        haptics.confirm()
                                                        onResizeCourse(course.id, time)
                                                    }
                                            }
                                        }
                                    }
                                },
                                dragging = isDragging,
                                dragPixelOffset = currentDragOffset.takeIf { isDragging },
                                onDragStart = {
                                    haptics.heavy()
                                    draggingCourseId = course.id
                                    dragOffset = androidx.compose.ui.geometry.Offset.Zero
                                },
                                onDragDelta = { delta -> dragOffset += delta },
                                onDragStop = {
                                    val target = resolveCourseDragTarget(
                                        startDayIndex = placement.dayIndex,
                                        startRowIndex = placement.rowIndex,
                                        rowSpan = placement.rowSpan,
                                        dragOffsetX = snapDragX(placement.dayIndex, dragOffset.x),
                                        dragOffsetY = snapDragY(placement.rowIndex, dragOffset.y),
                                        dayColumnWidthPx = dayWidthPx,
                                        slotHeightPx = slotHeightPx,
                                        dayColumnCount = dayColumnCount,
                                        slotCount = slots.size,
                                        occupiedByOthers = occupiedByOthers,
                                    )
                                    val settled = dragOffset
                                    draggingCourseId = null
                                    dragOffset = androidx.compose.ui.geometry.Offset.Zero
                                    val movedFar = kotlin.math.abs(settled.x) > dayWidthPx / 2f ||
                                        kotlin.math.abs(settled.y) > slotHeightPx / 2f
                                    when {
                                        !movedFar -> {
                                            cellSiblings(cell.siblings)
                                            onCourseLongClick(course, columnDate)
                                        }
                                        !target.isValid -> {
                                            haptics.heavy()
                                            onMoveBlocked()
                                        }
                                        !target.isMoveFrom(placement.dayIndex, placement.rowIndex) -> Unit
                                        else -> movedCourseTime(
                                            target = target,
                                            rowSpan = placement.rowSpan,
                                            columnDayOfWeeks = columnDayOfWeeks,
                                            slots = slots,
                                        )?.let { time ->
                                            haptics.confirm()
                                            onMoveCourse(course.id, time)
                                        }
                                    }
                                },
                            )
                        }

                        // Place events at actual clock coordinates without filling whole course cells.
                        dayEventGroups.forEachIndexed { dayIndex, groups ->
                            val date = visibleDays.getOrNull(dayIndex)?.date ?: return@forEachIndexed
                            groups.forEach { group ->
                                if (EventLaneKey(dayIndex, group.key) in hiddenItems) return@forEach
                                val eventKey = EventLaneKey(dayIndex, group.key)
                                val (blockX, blockWidth) = laneBounds(lanes[eventKey] ?: LanePosition(0, 1), dayIndex)
                                val groupBottom = dayLayout.trimmedBottoms[eventKey] ?: group.bottom
                                val blockHeight = slotHeight * (groupBottom - group.top) - 2.dp
                                val blockY = slotHeight * group.top + 1.dp
                                val event = group.events.first()
                                val dotsKey = EventDotsLaneKey(dayIndex, group.key)
                                val showEventCard = eventKey in lanes
                                if (showEventCard) {
                                    EventBlock(
                                        event = event,
                                        width = blockWidth,
                                        height = blockHeight,
                                        offsetX = blockX,
                                        offsetY = blockY,
                                        cornerRadius = scheduleCardStyle.courseCornerRadiusDp.dp,
                                        titleSizeSp = scheduleTextStyle.courseTextSizeSp.toFloat(),
                                        onClick = { onEventClick(event, date) },
                                        onLongClick = { onEventLongClick(event, date) },
                                    )
                                }
                                if (group.events.size > 1) {
                                    if (dotsKey !in hiddenItems) {
                                        val (dotsX, dotsWidth) = laneBounds(lanes[dotsKey] ?: LanePosition(1, 2), dayIndex)
                                        if (group.events.size == 2 && showEventCard) {
                                            EventBlock(
                                                event = group.events[1],
                                                width = dotsWidth,
                                                height = blockHeight,
                                                offsetX = dotsX,
                                                offsetY = blockY,
                                                cornerRadius = scheduleCardStyle.courseCornerRadiusDp.dp,
                                                titleSizeSp = scheduleTextStyle.courseTextSizeSp.toFloat(),
                                                onClick = { onEventClick(group.events[1], date) },
                                                onLongClick = { onEventLongClick(group.events[1], date) },
                                            )
                                        } else {
                                            CourseMoreBlock(
                                                count = group.events.size,
                                                width = dotsWidth,
                                                height = blockHeight,
                                                offsetX = dotsX,
                                                offsetY = blockY,
                                                cornerRadius = scheduleCardStyle.courseCornerRadiusDp.dp,
                                                dots = group.events.map { ChipDot(eventColors(it).onContainer, active = true) },
                                                coursesOnly = false,
                                                onClick = { onEventGroupClick(group.events, date) },
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        // A crowd of three or more keeps its nearest course(s) on the left; the rest open from a "more" chip that owns the last lane.
                        dayLayout.overflows.forEach { overflow ->
                            val date = visibleDays.getOrNull(overflow.dayIndex)?.date ?: return@forEach
                            val (chipX, chipWidth) = laneBounds(overflow.position, overflow.dayIndex)
                            // The chip shows one dot per folded item, in grid order: lit in its colour when it runs
                            // this week, grey when it does not.
                            val dots = overflow.courseEntries.map {
                                ChipDot(rememberCoursePalette(it.course, scheduleCardStyle).onContainer,
                                    active = importPreviewCourseIds?.let(it::isHighlightedImport) ?: !it.inactive)
                            } + overflow.events.map { ChipDot(eventColors(it).onContainer, active = true) }
                            // Courses that run this week come first, so the lit dots lead the grey ones.
                            val orderedDots = dots.sortedBy { !it.active }
                            CourseMoreBlock(
                                count = overflow.count,
                                folded = true,
                                width = chipWidth,
                                height = slotHeight * (overflow.bottom - overflow.top) - 3.dp,
                                offsetX = chipX,
                                offsetY = slotHeight * overflow.top + 1.dp,
                                cornerRadius = scheduleCardStyle.courseCornerRadiusDp.dp,
                                dots = orderedDots,
                                coursesOnly = overflow.events.isEmpty(),
                                onClick = {
                                    haptics.click()
                                    overflowPick = overflow to date
                                },
                            )
                        }

                        // A week with nothing in it says how to add something instead of showing a blank grid.
                        if (!readOnly && cellGroups.isEmpty() && dayEventGroups.all { it.isEmpty() }) {
                            Text(
                                text = stringResource(R.string.schedule_week_empty_hint),
                                modifier = Modifier
                                    .align(Alignment.Center)
                                    .padding(horizontal = 24.dp)
                                    .testTag("schedule-week-empty-hint"),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f),
                                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                            )
                        }

                        // Retain the prior quick-add hint during fade-out rather than removing it immediately.
                        val lastHintCell = androidx.compose.runtime.remember { mutableStateOf<GridHint?>(null) }
                        androidx.compose.runtime.LaunchedEffect(hintCell) {
                            if (hintCell != null) lastHintCell.value = hintCell
                        }
                        val hintAlpha by androidx.compose.animation.core.animateFloatAsState(
                            targetValue = if (hintCell != null) 1f else 0f,
                            animationSpec = if (motionEnabled) {
                                androidx.compose.animation.core.tween(
                                    durationMillis = 280,
                                    easing = AppMotion.EmphasizedDecelerate,
                                )
                            } else androidx.compose.animation.core.snap(),
                            label = "hintCellAlpha",
                        )
                        if (hintAlpha > 0.01f) {
                            lastHintCell.value?.let { hint ->
                                val day = hint.day
                                val slot = slots.getOrNull(hint.slot)
                                if (slot != null) {
                                    Box(
                                        modifier = Modifier
                                            .width(hint.rect.width.dp)
                                            .height(hint.rect.height.dp)
                                            .offset(x = hint.rect.left.dp, y = hint.rect.top.dp)
                                            .alpha(hintAlpha)
                                            .background(
                                                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.10f),
                                                shape = RoundedCornerShape(8.dp),
                                            ),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        androidx.compose.material3.Surface(
                                            shape = androidx.compose.foundation.shape.CircleShape,
                                            color = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier
                                                .size(36.dp)
                                                .testTag("schedule-grid-hint-add")
                                                .clickable(enabled = hintCell != null) {
                                                    haptics.click()
                                                    val dayOfWeek = columnDayOfWeeks.getOrElse(day) { day + 1 }
                                                    val targetDate = visibleDays.firstOrNull { it.dayOfWeek == dayOfWeek }?.date
                                                    addRequest = GridAddRequest(dayOfWeek, slot.startNode, slot.endNode, targetDate)
                                                    hintCell = null
                                                },
                                        ) {
                                            Box(contentAlignment = Alignment.Center) {
                                                androidx.compose.material3.Icon(
                                                    imageVector = Icons.Rounded.Add,
                                                    contentDescription = stringResource(R.string.schedule_add_course_title),
                                                    tint = MaterialTheme.colorScheme.onPrimary,
                                                    modifier = Modifier.size(22.dp),
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Add bottom space only to scrolling layouts; compact mode needs its full row height.
            if (!fitMode) {
                Spacer(modifier = Modifier.height(GRID_BOTTOM_SPACING))
            }
        }

        // Fitted rows round to a few pixels of overflow; only a real overflow earns the indicator.
        val fitOverflowPx = with(headerDensity) { 8.dp.toPx() }
        if (!fitMode || gridScrollState.maxValue > fitOverflowPx) {
            GridScrollIndicator(
                scrollState = gridScrollState,
                topInset = dayHeaderMinHeight,
                modifier = Modifier.align(Alignment.TopEnd),
            )
        }

        overflowPick?.let { (overflow, date) ->
            OverflowItemsDialog(
                courses = overflow.courseEntries,
                events = overflow.events,
                courseMinutes = overflow.courseMinutes,
                scheduleCardStyle = scheduleCardStyle,
                nowMinute = if (date == laneNowMinute.toLocalDate()) laneNowMinute.hour * 60 + laneNowMinute.minute else null,
                date = date,
                importPreviewCourseIds = importPreviewCourseIds,
                onPickCourse = { picked ->
                    overflowPick = null
                    onCellClick(listOf(picked), date)
                },
                onPickEvent = { picked ->
                    overflowPick = null
                    onEventClick(picked, date)
                },
                onDismiss = { overflowPick = null },
            )
        }

        addRequest?.let { req ->
            QuickAddCourseDialog(
                dayOfWeek = req.dayOfWeek,
                startNode = req.startNode,
                endNode = req.endNode,
                existingCourses = existingCourses,
                maxWeekCount = termWeekCount,
                slotLabel = slots.firstOrNull { it.startNode == req.startNode && it.endNode == req.endNode }
                    ?.label?.takeIf { it.isNotBlank() },
                slotTimes = timingProfile?.slotTimes.orEmpty(),
                defaultDate = req.date,
                termStartDate = overrideTermStart,
                onDismiss = { addRequest = null },
                onConfirm = { course ->
                    onAddManualCourses(listOf(course))
                    addRequest = null
                },
                onConfirmBatch = { courses ->
                    onAddManualCourses(courses)
                    addRequest = null
                },
                onConfirmEvent = { event ->
                    onSaveEvent(event)
                    addRequest = null
                },
            )
        }
    }
}

@Composable
private fun GridScrollIndicator(
    scrollState: ScrollState,
    topInset: Dp,
    modifier: Modifier = Modifier,
) {
    val range = scrollState.maxValue
    if (range <= 0) return
    BoxWithConstraints(
        modifier = modifier
            .padding(top = topInset + 4.dp, bottom = 4.dp, end = 2.dp)
            .fillMaxHeight()
            .width(4.dp),
    ) {
        val thumbHeight = (maxHeight * 0.28f).coerceAtLeast(28.dp)
        Box(
            modifier = Modifier
                .fillMaxHeight()
                .width(4.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.12f)),
        )
        Box(
            modifier = Modifier
                .offset {
                    val progress = (scrollState.value.toFloat() / range).coerceIn(0f, 1f)
                    androidx.compose.ui.unit.IntOffset(0, ((maxHeight - thumbHeight) * progress).roundToPx())
                }
                .height(thumbHeight)
                .width(4.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)),
        )
    }
}

private const val DAY_PAGE_SPAN = 200

/** Minimum normal-column width. */
private const val MIN_DAY_COLUMN_DP = 36f

/** Minimum event height must contain one readable line. */
private val EVENT_MIN_HEIGHT = 22.dp

/** Per-occurrence lane key distinguishes repeated events across dates. */
private data class EventLaneKey(val dayIndex: Int, val eventId: String)
private data class EventDotsLaneKey(val dayIndex: Int, val eventId: String)

private data class PlacedEventGroup(
    val events: List<ScheduleEvent>,
    val top: Float,
    val bottom: Float,
) {
    val key: String get() = events.first().id
}

/** Card chrome around the title: the 2dp accent bar, 3dp padding each side, the 2dp lane gap and glyph slack. */
private const val CARD_TEXT_INSET_DP = 12f

/** One page is kept while every card shows at least this much of its title (about six CJK characters). */
private const val READABLE_TITLE_EMS = 6f
/** Grid width, in ordinary day columns per day, from which a third lane is allowed. */
private const val WIDE_LANE_ROOM = 2.0f
private val NARROW_CARD_WIDTH = 48.dp
/** Below this card width the room line is dropped so the title is not squeezed into a strip. */
private val NARROW_LOCATION_MIN_WIDTH = 22.dp
private val NARROW_LOCATION_HIDE_WIDTH = 44.dp

/** Whether the visible timetable has temporarily switched from one page to vertical scrolling. */
object ScheduleOverflowState {
    private val state = kotlinx.coroutines.flow.MutableStateFlow(false)
    val autoScrolling: kotlinx.coroutines.flow.StateFlow<Boolean> = state

    internal fun update(overflowing: Boolean) {
        state.value = overflowing
    }
}

private class DayLaneLayout(
    val dayEventGroups: List<List<PlacedEventGroup>>,
    val lanes: Map<Any, LanePosition>,
    val columns: DayColumns,
    /** Items of crowded clusters that are folded behind a "more" chip instead of drawn. */
    val hidden: Set<Any> = emptySet(),
    val overflows: List<DayOverflow> = emptyList(),
    /** Second-lane items cut short so a "more" chip fits under them; maps to their new bottom. */
    val trimmedBottoms: Map<Any, Float> = emptyMap(),
)

/** A tapped blank spot: its day column, period row and the free rectangle (grid dp) the "+" hint fills. */
private class GridHint(val day: Int, val slot: Int, val rect: GridRect)

/** Free space thinner than this takes no taps; the hint's "+" would not fit. */
private const val BLANK_MIN_DP = 32f

/** One "more" chip: everything that overlaps inside [top, bottom] on a day and did not fit the two lanes. */
private class DayOverflow(
    val dayIndex: Int,
    val top: Float,
    val bottom: Float,
    /** Folded courses keep their render flags so the list can fade the ones not running this week. */
    val courseEntries: List<CourseRenderEntry>,
    val events: List<ScheduleEvent>,
    val position: LanePosition,
    /** When each folded course runs, by course id; absent for courses without a clock. */
    val courseMinutes: Map<String, MinuteRange> = emptyMap(),
) {
    val count: Int get() = courseEntries.size + events.size
}

/** Overlapping courses of one day, shown as a single stacked cell; [entries] starts with the one on top. */
internal class CourseCell(val entries: List<CourseRenderEntry>) {
    val main: CourseRenderEntry get() = entries.first()
    val courses: List<CourseItem> = entries.map { it.course }
    val siblings: List<CourseItem> get() = courses
    val dayIndex: Int get() = main.placement.dayIndex

    fun span(timeline: GridTimeline, minUnits: Float): Pair<Float, Float> {
        var (top, bottom) = main.span(timeline, minUnits)
        for (index in 1 until entries.size) {
            val (entryTop, entryBottom) = entries[index].span(timeline, minUnits)
            top = minOf(top, entryTop)
            bottom = maxOf(bottom, entryBottom)
        }
        return top to bottom
    }
}

private fun CourseRenderEntry.span(timeline: GridTimeline, minUnits: Float): Pair<Float, Float> =
    timeline.courseSpan(placement.rowIndex, placement.rowSpan, course.clockRange(), minUnits)

/** Drop only conflicting reference records, before their clocks can insert rows or change the column budget. */
internal fun weekGridEntries(
    entries: List<CourseRenderEntry>,
    slots: List<SlotClock>,
    events: List<List<ScheduleEvent>>,
): List<CourseRenderEntry> {
    if (entries.none { it.inactive }) return entries
    fun CourseRenderEntry.minutes(): MinuteRange? {
        course.clockRange()?.let { return it }
        val first = slots.getOrNull(placement.rowIndex)?.start ?: return null
        val last = slots.getOrNull(placement.rowIndex + placement.rowSpan - 1)?.end ?: return null
        return MinuteRange(first, last)
    }
    val current = entries.filterNot { it.inactive }.groupBy({ it.placement.dayIndex }, { it.placement to it.minutes() })
    return entries.filter { entry ->
        if (!entry.inactive) return@filter true
        val p = entry.placement
        val time = entry.minutes()
        val clashes = current[p.dayIndex].orEmpty().any { (other, active) ->
            if (time != null && active != null) time.start < active.end && active.start < time.end
            else p.rowIndex < other.rowIndex + other.rowSpan && other.rowIndex < p.rowIndex + p.rowSpan
        }
        !clashes && (time == null || events.getOrNull(p.dayIndex).orEmpty().none { event ->
            val from = event.startMinute ?: return@none false
            val to = event.endMinute ?: return@none false
            time.start < to && from < time.end
        })
    }
}

/** In free time, overlapping grey references share a picker instead of borrowing lanes from real classes. */
internal fun groupCourseCells(
    entries: List<CourseRenderEntry>,
    timeline: GridTimeline,
    minUnits: Float,
    importPreviewCourseIds: Set<String>? = null,
): List<CourseCell> {
    val order = compareBy<CourseRenderEntry>(
        { it.placement.rowIndex }, { it.placement.rowSpan }, { it.inactive },
        { importPreviewCourseIds != null && !it.isHighlightedImport(importPreviewCourseIds) },
    )
    return buildList {
        for (day in entries.groupBy { it.placement.dayIndex }.values) {
            val current = if (importPreviewCourseIds == null && day.any { it.inactive }) {
                val (references, live) = day.partition { it.inactive }
                val spans = references.map { entry -> entry to entry.span(timeline, minUnits) }
                for (cluster in clusterByOverlap(spans, { it.second.first }, { it.second.second })) {
                    add(CourseCell(cluster.map { it.first }.distinctBy { it.course.id }))
                }
                live
            } else day
            val sorted = current.sortedWith(order)
            var start = 0
            while (start < sorted.size) {
                val placement = sorted[start].placement
                val (sameTop, sameBottom) = sorted[start].span(timeline, minUnits)
                var end = start + 1
                while (end < sorted.size) {
                    val candidate = sorted[end]
                    if (candidate.placement != placement) break
                    val (candidateTop, candidateBottom) = candidate.span(timeline, minUnits)
                    if (kotlin.math.abs(candidateTop - sameTop) > 0.001f ||
                        kotlin.math.abs(candidateBottom - sameBottom) > 0.001f
                    ) break
                    end++
                }
                // Courses with exactly the same rendered time share one cell. The count badge and
                // long-press switcher expose duplicates without consuming another lane.
                val group = sorted.subList(start, end).distinctBy { it.course.id }
                add(CourseCell(group))
                start = end
            }
        }
    }
}

private fun CourseRenderEntry.isHighlightedImport(importedIds: Set<String>): Boolean =
    course.id in importedIds && !inactive && !temporarilyCancelled

private fun eventSpan(timeline: GridTimeline, event: ScheduleEvent, minEventUnits: Float): Pair<Float, Float> {
    val top = timeline.yOf(event.startMinute ?: 0)
    val bottom = maxOf(timeline.yOf(event.endMinute ?: 0), top + minEventUnits).coerceAtMost(timeline.totalUnits)
    return top to bottom
}

/** True when every course cell and event keeps the exact same timeline span under both minimum heights. */
internal fun sameDayLaneSpans(
    cellGroups: List<CourseCell>,
    dayEvents: List<List<ScheduleEvent>>,
    timeline: GridTimeline,
    firstMinUnits: Float,
    secondMinUnits: Float,
): Boolean {
    if (firstMinUnits == secondMinUnits) return true
    for (cell in cellGroups) {
        if (cell.span(timeline, firstMinUnits) != cell.span(timeline, secondMinUnits)) return false
    }
    for (events in dayEvents) {
        for (event in events) {
            if (eventSpan(timeline, event, firstMinUnits) != eventSpan(timeline, event, secondMinUnits)) return false
        }
    }
    return true
}

/** Tops and bottoms used by [layoutDayLanes] on [dayIndex]. Event edges cover clustered groups. */
private fun laneClockEdges(
    cellGroups: List<CourseCell>,
    dayEvents: List<List<ScheduleEvent>>,
    timeline: GridTimeline,
    minEventUnits: Float,
    dayIndex: Int,
): LaneClockEdges {
    if (dayIndex < 0) return LaneClockEdges(FloatArray(0), tallTimeline = false)
    val edges = ArrayList<Float>()
    var tall = false
    for (cell in cellGroups) {
        if (cell.dayIndex != dayIndex) continue
        val (top, bottom) = cell.span(timeline, minEventUnits)
        if (top > 1_000f) tall = true
        edges.add(top)
        edges.add(bottom)
    }
    for (event in dayEvents.getOrNull(dayIndex).orEmpty()) {
        val (top, bottom) = eventSpan(timeline, event, minEventUnits)
        if (bottom <= top) continue
        if (top > 1_000f) tall = true
        edges.add(top)
        edges.add(bottom)
    }
    return LaneClockEdges(FloatArray(edges.size) { edges[it] }, tall)
}

/** Place events and courses into per-day lanes and widen crowded days within [availableDp]. */
private fun layoutDayLanes(
    cellGroups: List<CourseCell>,
    dayEvents: List<List<ScheduleEvent>>,
    timeline: GridTimeline,
    minEventUnits: Float,
    dayColumnCount: Int,
    availableDp: Float,
    minColumnDp: Float,
    /** Current time in timeline units for each day that is today; decides which crowded item stays visible. */
    nowUnitsByDay: List<Float?> = emptyList(),
): DayLaneLayout {
    val dayEventGroups = dayEvents.map { list ->
        val placed = list.mapNotNull { event ->
            val (top, bottom) = eventSpan(timeline, event, minEventUnits)
            if (bottom <= top) return@mapNotNull null
            Triple(event, top, bottom)
        }
        clusterByOverlap(placed, { it.second }, { it.third }).map { cluster ->
            PlacedEventGroup(
                events = cluster.map { it.first },
                top = cluster.minOf { it.second },
                bottom = cluster.maxOf { it.third },
            )
        }
    }
    // Partly overlapping course cells and event groups share a day as parallel lanes.
    val courseItems = cellGroups.map { cell ->
        val (top, bottom) = cell.span(timeline, minEventUnits)
        LaneItem<Any>(
            key = cell,
            top = top,
            bottom = bottom,
            order = 0,
            priority = lanePriority(top, bottom, nowUnitsByDay.getOrNull(cell.dayIndex), cell.main.inactive),
        ) to cell.dayIndex
    }
    val courseItemsByDay = courseItems.groupBy({ it.second }, { it.first })
    val items = courseItems + dayEventGroups.flatMapIndexed { dayIndex, groups ->
        groups.flatMap { group ->
            val card = LaneItem<Any>(
                key = EventLaneKey(dayIndex, group.key),
                top = group.top,
                bottom = group.bottom,
                order = 1,
                priority = lanePriority(group.top, group.bottom, nowUnitsByDay.getOrNull(dayIndex)) + 100_000f,
            ) to dayIndex
            if (group.events.size > 1) {
                val courseOverlaps = courseItemsByDay[dayIndex].orEmpty().any { course ->
                    course.top < group.bottom && group.top < course.bottom
                }
                val dots = LaneItem<Any>(
                    key = EventDotsLaneKey(dayIndex, group.key),
                    top = group.top,
                    bottom = group.bottom,
                    order = 1,
                    priority = card.first.priority + 0.001f,
                ) to dayIndex
                if (courseOverlaps) listOf(dots) else listOf(
                    card,
                    dots,
                )
            } else {
                listOf(card)
            }
        }
    }
    // Minimum touch heights can make adjacent clock ranges collide on screen. Grey cards never
    // take a lane from a live item, even when their actual times only meet at an endpoint.
    val obscured = HashSet<Any>()
    val itemsByDay = items.groupBy({ it.second }, { it.first }).mapValues { (_, day) ->
        if (day.none { (it.key as? CourseCell)?.main?.inactive == true }) return@mapValues day
        day.filterNot { item ->
            val reference = (item.key as? CourseCell)?.main?.inactive == true
            val overlaps = reference && day.any { other ->
                (other.key as? CourseCell)?.main?.inactive != true &&
                    other.top < item.bottom - 0.001f && item.top < other.bottom - 0.001f
            }
            if (overlaps) obscured.add(item.key)
            overlaps
        }
    }
    fun collapse(dayItems: List<LaneItem<Any>>, maxLanes: Int) = assignLanesCollapsing(
        dayItems,
        maxLanes = maxLanes,
        chipUnits = minEventUnits,
        minCardUnits = minEventUnits * 1.3f,
    )
    fun dayWeight(collapsed: CollapsedLanes<Any>) =
        (collapsed.positions.values.maxOfOrNull { it.laneCount } ?: 1).toFloat()
    // Two lanes per day on phones; a roomy grid (tablet, landscape) allows a third.
    val laneCap = if (availableDp >= minColumnDp * dayColumnCount * WIDE_LANE_ROOM) WIDE_DAY_LANES else MAX_DAY_LANES
    val wide = itemsByDay.mapValues { (_, dayItems) -> collapse(dayItems, laneCap) }
    // A lane never gets narrower than an ordinary day column (two title characters): when the week cannot
    // afford every busy day a second lane, the least busy ones fall back to one lane plus the chip.
    val weights = List(dayColumnCount) { day -> wide[day]?.let(::dayWeight) ?: 1f }
    val itemCounts = List(dayColumnCount) { day ->
        itemsByDay[day].orEmpty().count { (it.key as? CourseCell)?.main?.inactive != true }
    }
    // Keep pairs side by side before spending spare width on a third lane. When the preferred
    // two-glyph width cannot fit, allow a narrower column, but never split a single thin column.
    val pairs = List(dayColumnCount) { day -> wide[day]?.hasTwoLaneCluster == true }
    val required = dayColumnCount + pairs.count { it }
    val unitDp = if (availableDp >= required * minColumnDp) minColumnDp else MIN_DAY_COLUMN_DP
    val budgetUnits = availableDp / unitDp
    val limits = chooseLaneLimits(weights, itemCounts, budgetUnits, laneCap, pairs)
    val lanes = HashMap<Any, LanePosition>()
    val hidden = obscured
    val trimmedBottoms = HashMap<Any, Float>()
    val overflows = mutableListOf<DayOverflow>()
    itemsByDay.forEach { (dayIndex, dayItems) ->
        val limit = limits.getOrElse(dayIndex) { laneCap }
        val collapsed = if (limit >= laneCap) wide.getValue(dayIndex) else collapse(dayItems, limit)
        lanes += collapsed.positions
        trimmedBottoms += collapsed.trimmedBottoms
        collapsed.overflows.forEach { overflow ->
            hidden.addAll(overflow.hidden)
            val hiddenEventIds = overflow.hidden.filter { it is EventLaneKey || it is EventDotsLaneKey }
                .map { key -> if (key is EventLaneKey) key.eventId else (key as EventDotsLaneKey).eventId }
                .toSet()
            val foldedEntries = overflow.hidden.filterIsInstance<CourseCell>().flatMap { it.entries }
            overflows += DayOverflow(
                dayIndex = dayIndex,
                top = overflow.top,
                bottom = overflow.bottom,
                courseEntries = foldedEntries,
                events = dayEventGroups.getOrNull(dayIndex).orEmpty()
                    .filter { it.key in hiddenEventIds }
                    .flatMap { it.events },
                position = overflow.position,
                courseMinutes = foldedEntries
                    .mapNotNull { entry ->
                        timeline.courseMinutes(entry.placement.rowIndex, entry.placement.rowSpan, entry.course.clockRange())
                            ?.let { entry.course.id to it }
                    }
                    .toMap(),
            )
        }
    }
    val laneCounts = IntArray(dayColumnCount) { 1 }
    lanes.forEach { (key, position) ->
        val day = when (key) {
            is EventLaneKey -> key.dayIndex
            is CourseCell -> key.dayIndex
            else -> null
        } ?: return@forEach
        if (day in laneCounts.indices) laneCounts[day] = maxOf(laneCounts[day], position.laneCount)
    }
    // Redistribute expanded columns only while every day remains within the viewport.
    val columns = DayColumns.of(laneCounts.toList()).fitInto(availableDp = availableDp, minUnitDp = unitDp)
    return DayLaneLayout(dayEventGroups, lanes, columns, hidden, overflows, trimmedBottoms)
}

/** Tallest per-period height any course card needs to show the head of its title at its lane width. */
private fun titleSlotHeightNeeded(
    cellGroups: List<CourseCell>,
    layout: DayLaneLayout,
    timeline: GridTimeline,
    minEventUnits: Float,
    unitWidthDp: Float,
    titleSizeSp: Int,
    autoShrink: Boolean,
    fontScale: Float,
): Float = cellGroups.filter { it !in layout.hidden }.maxOfOrNull { cell ->
    val entry = cell.main
    val count = cell.entries.size
    val (top, spanBottom) = cell.span(timeline, minEventUnits)
    val bottom = layout.trimmedBottoms[cell] ?: spanBottom
    val lane = layout.lanes[cell] ?: LanePosition(0, 1)
    val cardWidth = unitWidthDp * layout.columns.width(cell.dayIndex) * laneFraction(lane).second
    val title = entry.course.titleForWeek(entry.sourceWeekIndex)
    val sizeSp = courseTitleFontSizeSp(titleSizeSp, title.length, autoShrink)
    val extraDp = (if (entry.inactive) 10f else 0f) + (if (count > 1) 12f else 0f)
    val pieceDp = courseTitleHeightDp(title, cardWidth, sizeSp * fontScale, (sizeSp + 1f) * fontScale, extraDp, READABLE_TITLE_EMS)
    pieceDp / (bottom - top).coerceAtLeast(0.25f)
} ?: 0f

/** Approximate wrapped height of the first [maxEms] of a title: CJK takes a full em, Latin about 0.58 em. */
internal fun courseTitleHeightDp(
    title: String,
    cardWidthDp: Float,
    emDp: Float,
    lineHeightDp: Float,
    extraDp: Float = 0f,
    maxEms: Float = Float.MAX_VALUE,
): Float {
    if (emDp <= 0f) return 0f
    val perLine = kotlin.math.floor((cardWidthDp - CARD_TEXT_INSET_DP) / emDp).coerceAtLeast(1f)
    val ems = title.trim().sumOf { if (it.code >= 0x2E80) 1.0 else 0.58 }.toFloat().coerceAtMost(maxEms)
    val lines = kotlin.math.ceil(ems / perLine).coerceAtLeast(1f)
    return lines * lineHeightDp + 9f + extraDp
}

private val LANE_INNER_INSET = 3.dp
internal val MIN_FIT_SLOT_HEIGHT = 52.dp

internal data class ScheduleGridFitResolution(
    val fitMode: Boolean,
    val isOverflowing: Boolean,
    val slotHeight: Dp,
)

internal fun resolveScheduleGridFit(
    rowFitMode: ScheduleRowFitMode,
    slotCount: Int,
    timelineTotalUnits: Float,
    availableHeight: Dp,
    dayHeaderHeight: Dp,
    defaultCardHeight: Dp,
    hasInsertedRows: Boolean = false,
    minFitSlotHeight: Dp = MIN_FIT_SLOT_HEIGHT,
    titleSlotHeight: Dp = 0.dp,
    /** Readability-based overflow is opt-in; the default keeps the single-page timetable. */
    autoScrollWhenCrowded: Boolean = true,
    /** Rows shorter than one title line scroll even when the single page is kept. */
    minSqueezedSlotHeight: Dp = 0.dp,
): ScheduleGridFitResolution {
    if (slotCount == 0 || timelineTotalUnits <= 0f) {
        return ScheduleGridFitResolution(
            fitMode = false,
            isOverflowing = false,
            slotHeight = defaultCardHeight,
        )
    }
    val fitSlotHeight = (availableHeight - dayHeaderHeight) / timelineTotalUnits
    val fitRequested = rowFitMode == ScheduleRowFitMode.Fit
    // With auto-scroll off, one page is kept however crowded the week gets.
    val periodsFit = fitSlotHeight >= minFitSlotHeight ||
        (!autoScrollWhenCrowded && fitSlotHeight >= minSqueezedSlotHeight)
    // Rows tall enough for the periods may still crush course names into a sliver.
    val titlesSqueezed = fitRequested && periodsFit && autoScrollWhenCrowded && fitSlotHeight < titleSlotHeight
    val fitMode = fitRequested && periodsFit && !titlesSqueezed
    val isOverflowing = fitRequested && !fitMode
    val squeezedByEvents = fitRequested && !periodsFit && hasInsertedRows &&
        (availableHeight - dayHeaderHeight) / slotCount >= minFitSlotHeight
    val slotHeight = when {
        fitMode -> fitSlotHeight
        titlesSqueezed -> maxOf(defaultCardHeight, titleSlotHeight).coerceAtMost(maxOf(defaultCardHeight, fitSlotHeight) * 2)
        squeezedByEvents -> minFitSlotHeight
        else -> defaultCardHeight
    }
    return ScheduleGridFitResolution(
        fitMode = fitMode,
        isOverflowing = isOverflowing,
        slotHeight = slotHeight,
    )
}

private val GRID_BOTTOM_SPACING = 28.dp

/** Optional proportional title shrinking; disabled returns the configured size. */
internal fun courseTitleFontSizeSp(
    baseSizeSp: Int,
    titleLength: Int,
    enabled: Boolean = true,
): Float {
    if (!enabled) return baseSizeSp.toFloat()
    // Choose shrink steps by title length.
    val scale = when {
        titleLength <= 5 -> 1f
        titleLength <= 7 -> 0.92f
        titleLength <= 9 -> 0.84f
        else -> 0.76f
    }
    // Keep a 9sp readability floor.
    return (baseSizeSp * scale).coerceAtLeast(9f)
}

/** Count complete lines only, retaining at least one title line. */
internal fun fitLineCount(availableHeightDp: Float, lineHeightDp: Float): Int {
    if (lineHeightDp <= 0f || !availableHeightDp.isFinite()) return Int.MAX_VALUE
    return kotlin.math.floor(availableHeightDp / lineHeightDp).toInt().coerceAtLeast(1)
}

/**
 * Measure actual blocks and omit those beyond available height; always retain the title with
 * its own overflow policy.
 */
@Composable
private fun FitOrDropColumn(
    centered: Boolean,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    androidx.compose.ui.layout.Layout(content = content, modifier = modifier) { measurables, constraints ->
        val childConstraints = constraints.copy(minHeight = 0, maxHeight = Constraints.Infinity)
        val placeables = mutableListOf<androidx.compose.ui.layout.Placeable>()
        var used = 0
        for ((index, measurable) in measurables.withIndex()) {
            val placeable = measurable.measure(childConstraints)
            if (index > 0 && used + placeable.height > constraints.maxHeight) break
            placeables += placeable
            used += placeable.height
        }
        val width = constraints.maxWidth
        layout(width, used.coerceAtMost(constraints.maxHeight)) {
            var y = 0
            placeables.forEach { placeable ->
                val x = if (centered) (width - placeable.width) / 2 else 0
                placeable.placeRelative(x, y)
                y += placeable.height
            }
        }
    }
}

/**
 * Allocate title, location, then badges; do not show lower-priority text before the preceding
 * content fits.
 */
internal data class CourseCardTextPlan(
    val titleLines: Int,
    val titleComplete: Boolean,
    val showLocation: Boolean,
    val locationLines: Int,
    val locationComplete: Boolean,
    val showTeacher: Boolean,
    val teacherLines: Int,
    val teacherComplete: Boolean,
    val showBadges: Boolean,
)

/**
 * Use measured titleLineBottoms and locationLineBottoms, including descenders; badgeHeight is
 * zero when absent.
 */
internal fun courseCardTextPlan(
    availableHeight: Float,
    titleLineBottoms: List<Float>,
    locationLineBottoms: List<Float>,
    badgeHeight: Float,
    teacherLineBottoms: List<Float> = emptyList(),
    locationGap: Float = 0f,
): CourseCardTextPlan {
    fun linesThatFit(bottoms: List<Float>, height: Float) = bottoms.count { it <= height + FIT_TOLERANCE_PX }

    val titleLines = linesThatFit(titleLineBottoms, availableHeight)
        .coerceAtLeast(1)
        .coerceAtMost(titleLineBottoms.size.coerceAtLeast(1))
    val titleComplete = titleLines >= titleLineBottoms.size
    var remaining = availableHeight - (titleLineBottoms.getOrNull(titleLines - 1) ?: 0f)

    var locationLines = 0
    if (titleComplete && locationLineBottoms.isNotEmpty()) {
        val forLocation = (remaining - locationGap).coerceAtLeast(0f)
        locationLines = linesThatFit(locationLineBottoms, forLocation)
        if (locationLines > 0) {
            remaining = forLocation - locationLineBottoms[locationLines - 1]
        }
    }
    val locationComplete = locationLines >= locationLineBottoms.size
    var teacherLines = 0
    if (titleComplete && locationComplete && teacherLineBottoms.isNotEmpty()) {
        val forTeacher = (remaining - locationGap).coerceAtLeast(0f)
        teacherLines = linesThatFit(teacherLineBottoms, forTeacher)
        if (teacherLines > 0) {
            remaining = forTeacher - teacherLineBottoms[teacherLines - 1]
        }
    }
    val teacherComplete = teacherLines >= teacherLineBottoms.size
    val showBadges = badgeHeight > 0f && titleComplete && locationComplete && teacherComplete &&
        badgeHeight <= remaining + FIT_TOLERANCE_PX
    return CourseCardTextPlan(
        titleLines = titleLines,
        titleComplete = titleComplete,
        showLocation = locationLines > 0,
        locationLines = locationLines,
        locationComplete = locationComplete,
        showTeacher = teacherLines > 0,
        teacherLines = teacherLines,
        teacherComplete = teacherComplete,
        showBadges = showBadges,
    )
}

private const val MIN_FIT_TITLE_SP = 8f

private const val CARD_LOCATION_SP = 9f
private const val MIN_FIT_LOCATION_SP = 8f
private const val CARD_TEACHER_SP = 8f
private const val MIN_FIT_TEACHER_SP = 7f

private fun androidx.compose.ui.text.TextStyle.scaledCardText(
    baseSp: Float,
    scale: Float,
    minSp: Float = MIN_FIT_TITLE_SP,
): androidx.compose.ui.text.TextStyle {
    val size = (baseSp * scale).coerceAtLeast(minSp)
    return copy(fontSize = size.sp, lineHeight = (size + 1f).sp)
}

/**
 * Shrink title and location together to [minScale]; preserve full title and maximize readable
 * location lines, or avoid shrinking when it gains nothing.
 */
internal fun titleFitsAllLines(titleLineBottoms: List<Float>, availableHeight: Float): Boolean {
    val titleLines = titleLineBottoms.count { it <= availableHeight + FIT_TOLERANCE_PX }
        .coerceAtLeast(1)
        .coerceAtMost(titleLineBottoms.size.coerceAtLeast(1))
    return titleLines >= titleLineBottoms.size
}

internal fun fitCourseCardTextScale(
    availableHeight: Float,
    minScale: Float,
    locationGap: Float = 0f,
    measure: (scale: Float) -> Pair<List<Float>, List<Float>>,
): Float {
    if (minScale >= 1f) return 1f
    fun plan(scale: Float) = measure(scale).let { (title, location) ->
        courseCardTextPlan(availableHeight, title, location, badgeHeight = 0f, locationGap = locationGap)
    }
    fun fitsAll(p: CourseCardTextPlan) = p.titleComplete && p.locationComplete
    val fullPlan = plan(1f)
    if (fitsAll(fullPlan)) return 1f
    val minPlan = plan(minScale)
    val target: (Float) -> Boolean = if (fitsAll(minPlan)) {
        { scale -> fitsAll(plan(scale)) }
    } else {
        val bestLocationLines = if (minPlan.titleComplete) minPlan.locationLines else 0
        fun matches(p: CourseCardTextPlan) = p.titleComplete && p.locationLines >= bestLocationLines
        if (matches(fullPlan)) return 1f
        if (!matches(minPlan)) return minScale
        { scale -> matches(plan(scale)) }
    }
    var low = minScale
    var high = 1f
    while (high - low > FIT_SCALE_PRECISION) {
        val mid = (low + high) / 2f
        if (target(mid)) low = mid else high = mid
    }
    return low
}

private const val FIT_SCALE_PRECISION = 0.01f

/** Normalize room separators before character wrapping to avoid isolating building prefixes. */
internal fun cardLocationText(location: String): String {
    if (location.isEmpty()) return location
    val codePoints = location.codePoints().toArray()
    return buildString {
        codePoints.forEachIndexed { index, codePoint ->
            val previous = codePoints.getOrNull(index - 1)
            if (previous != null && previous >= CJK_START && codePoint < 0x80 && Character.isLetterOrDigit(codePoint)) {
                append('-')
            }
            appendCodePoint(codePoint)
        }
    }
}

/**
 * Greedily insert line breaks using measured width, independent of word runs; avoid
 * nonzero-width joiner spacing.
 */
internal fun wrapByCharacter(text: String, maxWidth: Int, measureWidth: (String) -> Int): String {
    if (text.isEmpty() || maxWidth <= 0 || measureWidth(text) <= maxWidth) return text
    val codePoints = text.codePoints().toArray()
    val lines = mutableListOf<String>()
    var start = 0
    while (start < codePoints.size) {
        var end = start + 1
        while (end < codePoints.size && measureWidth(String(codePoints, start, end + 1 - start)) <= maxWidth) {
            end += 1
        }
        // Do not cut a room number in half when a hyphen earlier on the line offers a clean break.
        if (end < codePoints.size && isAsciiWordChar(codePoints[end - 1]) && isAsciiWordChar(codePoints[end])) {
            val hyphen = (end - 2 downTo start + 1).firstOrNull { codePoints[it] == '-'.code }
            if (hyphen != null) {
                var tokenEnd = hyphen + 1
                while (tokenEnd < codePoints.size && isAsciiWordChar(codePoints[tokenEnd])) tokenEnd += 1
                if (tokenEnd < codePoints.size && codePoints[tokenEnd] == '-'.code) tokenEnd += 1
                if (measureWidth(String(codePoints, hyphen + 1, tokenEnd - hyphen - 1)) <= maxWidth) end = hyphen + 1
            }
        }
        lines += String(codePoints, start, end - start)
        start = end
    }
    return lines.joinToString(separator = "\n")
}

private fun isAsciiWordChar(codePoint: Int): Boolean =
    codePoint < 128 && Character.isLetterOrDigit(codePoint)

/** Scale that fits a single-line location when it overflows by at most [NEAR_FIT_MIN_SCALE]. */
internal fun nearFitLocationScale(textWidth: Int, maxWidth: Int): Float? {
    if (textWidth <= maxWidth || maxWidth <= 0) return null
    // Slight undershoot so rounding in the real layout still fits.
    val scale = (maxWidth - 1).toFloat() / textWidth
    return scale.takeIf { it >= NEAR_FIT_MIN_SCALE }
}

private const val NEAR_FIT_MIN_SCALE = 0.9f

private const val CJK_START = 0x2E80

/** Include final-line descender allowance when computing each truncated line height. */
private fun androidx.compose.ui.text.TextLayoutResult.cutHeights(lastLineExtra: Float): List<Float> =
    List(lineCount) { line -> getLineBottom(line) + if (line == lineCount - 1) 0f else lastLineExtra }

private fun androidx.compose.ui.text.TextMeasurer.lastLineExtra(style: androidx.compose.ui.text.TextStyle): Float {
    val alone = measure("汉", style, softWrap = false, maxLines = 1).size.height.toFloat()
    val inMiddle = measure("汉\n汉", style).getLineBottom(0)
    return (alone - inMiddle).coerceAtLeast(0f)
}

private const val FIT_TOLERANCE_PX = 0.5f

/**
 * Pass only the visible prefix when ellipsis is disabled to avoid leaking partial glyphs from
 * tightly spaced hidden lines.
 */
internal fun visibleLinesText(
    text: String,
    layout: androidx.compose.ui.text.TextLayoutResult,
    lines: Int,
): String {
    if (lines <= 0) return ""
    if (lines >= layout.lineCount) return text
    return text.substring(0, layout.getLineEnd(lines - 1, visibleEnd = true)).trimEnd()
}

/** Maximum decoded background edge; use power-of-two sampling above it. */

/** Scale header height with system font size, including optional day-policy labels. */
internal fun dayHeaderHeight(
    density: androidx.compose.ui.unit.Density,
    headerTextSizeSp: Int,
    hasExtraLine: Boolean,
): androidx.compose.ui.unit.Dp {
    val mainLine = with(density) { headerTextSizeSp.sp.toDp() } * TEXT_LINE_HEIGHT_RATIO
    val extraLine = if (hasExtraLine) {
        with(density) { DAY_HEADER_EXTRA_TEXT_SIZE_SP.sp.toDp() } * TEXT_LINE_HEIGHT_RATIO
    } else {
        0.dp
    }
    return (mainLine * 2 + extraLine + DAY_HEADER_PADDING).coerceAtLeast(DAY_HEADER_MIN_HEIGHT)
}

private const val TEXT_LINE_HEIGHT_RATIO = 1.45f
private const val DAY_HEADER_EXTRA_TEXT_SIZE_SP = 10f
private val DAY_HEADER_PADDING = 14.dp
private val DAY_HEADER_MIN_HEIGHT = 52.dp

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DayHeader(
    day: DayHeaderModel,
    width: androidx.compose.ui.unit.Dp,
    scheduleTextStyle: ScheduleTextStylePreferences,
    customColorsAdaptToTheme: Boolean,
    eventCount: Int = 0,
    onClick: (() -> Unit)? = null,
    onLongClick: (() -> Unit)? = null,
) {
    val darkTheme = isDarkColorScheme()
    val headerColor = scheduleTextStyle.resolvedHeaderTextColor(darkTheme, customColorsAdaptToTheme)
    val todayContainer = if (scheduleTextStyle.todayHeaderBackgroundColorCustomized) {
        scheduleTextStyle.resolvedTodayHeaderBackgroundColor(darkTheme, customColorsAdaptToTheme)
    } else {
        MaterialTheme.colorScheme.primary
    }
    val todayContent = if (scheduleTextStyle.todayHeaderBackgroundColorCustomized) {
        readableContentColor(todayContainer)
    } else {
        MaterialTheme.colorScheme.onPrimary
    }
    val headerSize = scheduleTextStyle.headerTextSizeSp.sp
    val columnModifier = Modifier
        .width(width)
        .padding(horizontal = 2.dp)
        .let {
            if (onClick == null && onLongClick == null) {
                it
            } else {
                it.pointerInput(day.date) {
                    detectTapGestures(
                        onTap = { onClick?.invoke() },
                        onLongPress = { onLongClick?.invoke() },
                    )
                }
            }
        }
        .let {
            if (day.isToday) {
                it.padding(vertical = 2.dp)
                    .clip(RoundedCornerShape(15.dp))
                    .background(todayContainer)
                    .padding(horizontal = 4.dp, vertical = 3.dp)
            } else it
        }
    val eventDotColor = if (darkTheme) Color(0xFF5C4718) else Color(0xFFFFE6A8)
    val eventDotBorder = if (darkTheme) Color(0xFFB8913A) else Color(0xFFE5BB55)
    val eventDotText = if (darkTheme) Color(0xFFFFE3A1) else Color(0xFF7A5200)
    Column(
        modifier = columnModifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        // Shrink header text to column width rather than clipping partial characters.
        AutoFitHeaderText(
            text = stringResource(day.weekdayLabelRes),
            color = if (day.isToday) todayContent else headerColor.copy(alpha = 0.88f),
            fontWeight = if (day.isToday) FontWeight.Medium else FontWeight.Normal,
            maxFontSize = headerSize,
        )
        // Date keeps its natural width; the count badge wraps below only when the column is too narrow.
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterHorizontally),
            verticalArrangement = Arrangement.spacedBy(2.dp),
            itemVerticalAlignment = Alignment.CenterVertically,
        ) {
            AutoFitHeaderText(
                text = LocalContext.current.dayDateLabelText(day.dateLabel),
                color = if (day.isToday) todayContent else headerColor,
                fontWeight = if (day.isToday) FontWeight.Bold else FontWeight.Medium,
                maxFontSize = headerSize,
            )
            if (eventCount > 0) {
                val eventDescription = pluralStringResource(R.plurals.schedule_event_group_count, eventCount, eventCount)
                Box(
                    modifier = Modifier
                        .heightIn(min = 12.dp)
                        .widthIn(min = 12.dp)
                        .background(eventDotColor, CircleShape)
                        .border(0.8.dp, eventDotBorder, CircleShape)
                        .testTag("schedule-day-event-count")
                        .semantics { contentDescription = eventDescription }
                        .padding(horizontal = 2.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = if (eventCount > 9) "9+" else eventCount.toString(),
                        color = eventDotText,
                        fontSize = 8.sp,
                        lineHeight = 8.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        softWrap = false,
                        style = androidx.compose.ui.text.TextStyle(
                            platformStyle = androidx.compose.ui.text.PlatformTextStyle(includeFontPadding = false),
                            lineHeightStyle = androidx.compose.ui.text.style.LineHeightStyle(
                                alignment = androidx.compose.ui.text.style.LineHeightStyle.Alignment.Center,
                                trim = androidx.compose.ui.text.style.LineHeightStyle.Trim.Both,
                            ),
                        ),
                    )
                }
            }
        }
        if (day.holidayLabel != null) {
            DayHeaderTagText(
                text = LocalContext.current.holidayLabelText(day.holidayLabel),
                color = if (day.isToday) todayContent else MaterialTheme.colorScheme.tertiary,
            )
        } else if (day.isMakeUpWorkday) {
            DayHeaderTagText(
                text = stringResource(R.string.schedule_makeup_workday_tag),
                color = if (day.isToday) todayContent else MaterialTheme.colorScheme.error,
            )
        } else if (day.overrideLabel != null) {
            // Column position already denotes weekday; source labels need only the date.
            DayHeaderTagText(
                text = stringResource(
                    R.string.schedule_override_source_short,
                    day.overrideLabel.month,
                    day.overrideLabel.dayOfMonth,
                ),
                color = if (day.isToday) todayContent else MaterialTheme.colorScheme.primary,
            )
        }
    }
}

/** Shrink within readable bounds, then ellipsize rather than clipping glyphs. */
@Composable
private fun AutoFitHeaderText(
    text: String,
    color: androidx.compose.ui.graphics.Color,
    fontWeight: FontWeight,
    maxFontSize: androidx.compose.ui.unit.TextUnit,
    minFontSize: androidx.compose.ui.unit.TextUnit = (maxFontSize.value * 0.6f).coerceAtLeast(6f).sp,
    modifier: Modifier = Modifier,
) {
    androidx.compose.foundation.text.BasicText(
        text = text,
        modifier = modifier,
        style = androidx.compose.ui.text.TextStyle(
            color = color,
            fontWeight = fontWeight,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
        ),
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        autoSize = androidx.compose.foundation.text.TextAutoSize.StepBased(
            minFontSize = minFontSize,
            maxFontSize = maxFontSize,
            stepSize = 0.5.sp,
        ),
    )
}

/** Compact header policy label with a 10sp maximum. */
@Composable
private fun DayHeaderTagText(
    text: String,
    color: androidx.compose.ui.graphics.Color,
    modifier: Modifier = Modifier,
) {
    AutoFitHeaderText(
        text = text,
        color = color,
        fontWeight = FontWeight.Bold,
        maxFontSize = DAY_HEADER_EXTRA_TEXT_SIZE_SP.sp,
        // Allow extra shrink room for the widest source-date label inside the today badge.
        minFontSize = 5.sp,
        modifier = modifier,
    )
}

private class OverflowRow(
    val course: CourseItem?,
    val event: ScheduleEvent?,
    val start: Int?,
    val end: Int?,
    /** Folded, but not running in the shown week: rendered grey and without a countdown. */
    val inactive: Boolean = false,
    val onHoliday: Boolean = false,
    /** Weeks the course actually runs; shown when it is not part of the visible week. */
    val weeks: List<Int> = emptyList(),
    val highlightedImport: Boolean? = null,
)

/** Lists what a "more" chip folded away: this week's items nearest to [nowMinute] first, other weeks last. */
@Composable
private fun OverflowItemsDialog(
    courses: List<CourseRenderEntry>,
    events: List<ScheduleEvent>,
    courseMinutes: Map<String, MinuteRange>,
    scheduleCardStyle: ScheduleCardStylePreferences,
    nowMinute: Int?,
    date: LocalDate,
    importPreviewCourseIds: Set<String>? = null,
    onPickCourse: (CourseItem) -> Unit,
    onPickEvent: (ScheduleEvent) -> Unit,
    onDismiss: () -> Unit,
) {
    val rows = remember(courses, events, courseMinutes, nowMinute, importPreviewCourseIds) {
        val all = courses.map { entry ->
            OverflowRow(
                course = entry.course,
                event = null,
                start = courseMinutes[entry.course.id]?.start,
                end = courseMinutes[entry.course.id]?.end,
                inactive = entry.inactive,
                onHoliday = entry.onHoliday,
                weeks = entry.course.weeks,
                highlightedImport = importPreviewCourseIds?.let(entry::isHighlightedImport),
            )
        } + events.map { OverflowRow(null, it, it.startMinute, it.endMinute) }
        all.sortedWith(
            // This week first; other weeks follow in clock order, since "how far from now" is meaningless there.
            compareBy<OverflowRow> { it.inactive }
                .thenBy { it.highlightedImport == false }
                .thenBy { overflowRowPriority(it.inactive, it.start, it.end, nowMinute) },
        )
    }
    AppAlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Rounded.UnfoldMore, contentDescription = null, modifier = Modifier.size(22.dp)) },
        title = {
            Column {
                Text(stringResource(R.string.schedule_overflow_title, courses.size + events.size))
                Text(
                    text = formatPickerDate(date),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                rows.forEach { row ->
                    val event = row.event
                    if (event != null) {
                        EventGroupRow(event = event, onClick = { onPickEvent(event) })
                        return@forEach
                    }
                    val course = row.course ?: return@forEach
                    val accents = com.x500x.cursimple.feature.schedule.theme.LocalScheduleAccents.current
                    val palette = rememberCoursePalette(course, scheduleCardStyle)
                    // This week keeps the course colour; other weeks fade to the neutral "not this week" tone.
                    val dimmed = row.inactive || row.highlightedImport == false
                    val container = if (dimmed) accents.inactiveContainer else palette.container
                    val onColor = when {
                        row.highlightedImport == false -> MaterialTheme.colorScheme.onSurfaceVariant
                        dimmed -> accents.inactiveOnContainer
                        else -> palette.onContainer
                    }
                    androidx.compose.material3.Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .testTag("schedule-overflow-row-${course.id}")
                            .clickable { onPickCourse(course) },
                        color = container,
                        shape = RoundedCornerShape(12.dp),
                    ) {
                        Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = course.title,
                                    modifier = Modifier.weight(1f),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = onColor,
                                    fontWeight = FontWeight.SemiBold,
                                )
                                val status = if (row.inactive) {
                                    // A course from another week is not "starting in N hours"; say why it is grey.
                                    stringResource(
                                        if (row.onHoliday) R.string.schedule_status_on_holiday else R.string.schedule_status_other_week,
                                    ) to false
                                } else {
                                    overflowStatusText(row.start, row.end, nowMinute)
                                }
                                if (status != null) {
                                    Text(
                                        text = status.first,
                                        modifier = Modifier.padding(start = 8.dp),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (status.second) MaterialTheme.colorScheme.primary else onColor.copy(alpha = 0.75f),
                                        fontWeight = if (status.second) FontWeight.SemiBold else FontWeight.Normal,
                                    )
                                }
                            }
                            if (!row.inactive) {
                                Text(
                                    text = stringResource(R.string.schedule_overflow_this_week),
                                    modifier = Modifier.padding(top = 4.dp),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = onColor,
                                )
                            }
                            val weeksLine = if (row.weeks.isEmpty()) {
                                stringResource(R.string.schedule_weeks_detail_unspecified)
                            } else {
                                pluralStringResource(
                                    R.plurals.schedule_overflow_runs_weeks,
                                    row.weeks.distinct().size,
                                    LocalContext.current.weekSegmentsPlain(row.weeks),
                                )
                            }
                            Text(
                                text = weeksLine,
                                modifier = Modifier.padding(top = 4.dp),
                                style = MaterialTheme.typography.labelLarge,
                                color = onColor,
                                fontWeight = FontWeight.Bold,
                            )
                            val detail = listOfNotNull(
                                if (row.start != null && row.end != null) clockRangeText(row.start, row.end) else null,
                                course.location.takeIf { it.isNotBlank() },
                                course.teacher.takeIf { it.isNotBlank() },
                            ).joinToString("  ")
                            if (detail.isNotBlank()) {
                                Text(
                                    text = detail,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = onColor.copy(alpha = 0.75f),
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            AppDialogPrimaryButton(onClick = onDismiss) {
                Text(stringResource(R.string.schedule_event_group_close))
            }
        },
    )
}

private fun clockRangeText(start: Int, end: Int): String =
    "%02d:%02d–%02d:%02d".format(start / 60, start % 60, end / 60, end % 60)

/**
 * Sort key inside one group of the folded list. Courses running this week sit nearest the clock first;
 * courses from other weeks are ordered by clock time alone, since no countdown applies to them.
 */
internal fun overflowRowPriority(inactive: Boolean, start: Int?, end: Int?, nowMinute: Int?): Float {
    if (start == null || end == null) return Float.MAX_VALUE
    return if (inactive) start.toFloat() else lanePriority(start.toFloat(), end.toFloat(), nowMinute?.toFloat())
}

/** Status of a folded course relative to [nowMinute] (today only) and whether it is the live one. */
@Composable
private fun overflowStatusText(start: Int?, end: Int?, nowMinute: Int?): Pair<String, Boolean>? {
    if (start == null || end == null || nowMinute == null) return null
    return when {
        nowMinute in start until end -> stringResource(R.string.schedule_today_current) to true
        nowMinute < start -> {
            val gap = start - nowMinute
            val text = if (gap < 60) {
                stringResource(R.string.schedule_overflow_in_minutes, gap)
            } else {
                stringResource(R.string.schedule_overflow_in_hours, gap / 60, gap % 60)
            }
            text to false
        }
        else -> stringResource(R.string.schedule_overflow_finished) to false
    }
}

@Composable
private fun MonthCornerCell(
    monthNumber: Int?,
    width: androidx.compose.ui.unit.Dp,
    scheduleTextStyle: ScheduleTextStylePreferences,
    customColorsAdaptToTheme: Boolean,
) {
    val muted = scheduleTextStyle
        .resolvedHeaderTextColor(isDarkColorScheme(), customColorsAdaptToTheme)
        .copy(alpha = 0.82f)
    val headerSize = scheduleTextStyle.headerTextSizeSp.sp
    Column(
        modifier = Modifier
            .width(width)
            .padding(vertical = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        if (monthNumber != null) {
            if (booleanResource(R.bool.schedule_month_stacked)) {
                Text(
                    text = monthNumber.toString(),
                    fontSize = (headerSize.value + 2f).sp,
                    fontWeight = FontWeight.Bold,
                    color = muted,
                    maxLines = 1,
                    softWrap = false,
                )
                Text(
                    text = stringResource(R.string.schedule_month_suffix),
                    fontSize = (headerSize.value - 1f).coerceAtLeast(8f).sp,
                    fontWeight = FontWeight.Normal,
                    color = muted,
                    maxLines = 1,
                    softWrap = false,
                )
            } else {
                Text(
                    text = stringArrayResource(R.array.schedule_month_of_year)[monthNumber - 1],
                    fontSize = headerSize,
                    fontWeight = FontWeight.SemiBold,
                    color = muted,
                    maxLines = 1,
                    softWrap = false,
                )
            }
        }
    }
}

@Composable
private fun TimeCell(
    slot: DisplaySlot,
    height: androidx.compose.ui.unit.Dp,
    showTime: Boolean,
    scheduleTextStyle: ScheduleTextStylePreferences,
    customColorsAdaptToTheme: Boolean,
) {
    val headerColor = scheduleTextStyle.resolvedHeaderTextColor(isDarkColorScheme(), customColorsAdaptToTheme)
    val headerSize = scheduleTextStyle.headerTextSizeSp.sp
    // The clock line reads as a muted subtitle under the period name.
    val timeSizeSp = (scheduleTextStyle.headerTextSizeSp - 2.5f).coerceAtLeast(8f)
    Column(
        modifier = Modifier
            .height(height)
            .padding(top = 4.dp, end = 2.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        AutoFitHeaderText(
            text = slot.label,
            modifier = Modifier.weight(1f, fill = false),
            color = headerColor,
            maxFontSize = headerSize,
            fontWeight = FontWeight.Bold,
        )
        if (showTime) {
            Text(
                text = slotTimeRange(slot),
                color = headerColor.copy(alpha = 0.72f),
                fontSize = timeSizeSp.sp,
                lineHeight = (timeSizeSp * 1.25f).sp,
                textAlign = TextAlign.Center,
                maxLines = 2,
            )
        }
    }
}

private fun slotTimeRange(slot: DisplaySlot): String {
    return if (slot.startTime.isBlank() && slot.endTime.isBlank()) {
        ""
    } else {
        "${slot.startTime}\n${slot.endTime}"
    }
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun CourseBlock(
    course: CourseItem,
    displayTitle: String = course.title,
    // Resolve per-week location, falling back to the default.
    displayLocation: String,
    displayTeacher: String = course.teacher,
    badges: List<String>,
    hasReminder: Boolean,
    hasNote: Boolean = false,
    /** Mark made for this very session, if any: missed and leave get a small letter on the card. */
    attendanceStatus: com.x500x.cursimple.core.data.attendance.AttendanceStatus? = null,
    endWarning: CourseEndWarning = CourseEndWarning.None,
    selected: Boolean,
    highlightedImport: Boolean? = null,
    inactive: Boolean,
    onHoliday: Boolean = false,
    temporarilyCancelled: Boolean,
    movedIn: Boolean = false,
    cellCount: Int,
    multiSelectMode: Boolean,
    multiSelected: Boolean,
    scheduleTextStyle: ScheduleTextStylePreferences,
    scheduleCardStyle: ScheduleCardStylePreferences,
    scheduleDisplay: ScheduleDisplayPreferences,
    customColorsAdaptToTheme: Boolean,
    width: androidx.compose.ui.unit.Dp,
    height: androidx.compose.ui.unit.Dp,
    offsetX: androidx.compose.ui.unit.Dp,
    offsetY: androidx.compose.ui.unit.Dp,
    dragEnabled: Boolean = false,
    dragging: Boolean = false,
    dragPixelOffset: (() -> androidx.compose.ui.geometry.Offset)? = null,
    onDragStart: () -> Unit = {},
    onDragDelta: (androidx.compose.ui.geometry.Offset) -> Unit = {},
    onDragStop: () -> Unit = {},
    resizeEnabled: Boolean = false,
    onResizeStart: (CourseResizeEdge) -> Unit = {},
    onResizeDelta: (Float) -> Unit = {},
    onResizeStop: () -> Unit = {},
    onClick: () -> Unit,
    onLongClick: () -> Unit,
) {
    val accents = com.x500x.cursimple.feature.schedule.theme.LocalScheduleAccents.current
    val customColor = customCourseColor(course, scheduleCardStyle)
    val palette = rememberCoursePalette(course, scheduleCardStyle)
    val isExam = course.category == CourseCategory.Exam
    val shape = RoundedCornerShape(scheduleCardStyle.courseCornerRadiusDp.dp)
    val titleSizeSp = if (isExam) {
        scheduleTextStyle.examTextSizeSp
    } else {
        scheduleTextStyle.courseTextSizeSp
    }
    val horizontalCentered = scheduleTextStyle.horizontalCenter
    val verticalCentered = scheduleTextStyle.verticalCenter
    val countBadgeSize = (with(LocalDensity.current) { 10.sp.toDp() } + 2.dp).coerceAtLeast(12.dp)
    val cellTextOverflow = if (scheduleTextStyle.truncationEllipsis) {
        TextOverflow.Ellipsis
    } else {
        TextOverflow.Clip
    }
    // Colors picked for the course win over the exam styling, but never over the faded look of other weeks.
    val dimmed = inactive || highlightedImport == false
    val containerColor = when {
        dimmed -> accents.inactiveContainer
        customColor != null -> palette.container
        isExam -> MaterialTheme.colorScheme.errorContainer
        else -> palette.container
    }
    val onColor = when {
        highlightedImport == false -> MaterialTheme.colorScheme.onSurfaceVariant
        dimmed -> accents.inactiveOnContainer
        customColor != null -> palette.onContainer
        isExam -> MaterialTheme.colorScheme.onErrorContainer
        else -> palette.onContainer
    }
    val blendEnd = course.colorEndArgb?.takeIf { customColor != null && !dimmed }?.let { Color(it.toInt()) }
    val customTitleArgb =
        if (isExam) scheduleTextStyle.examTextColorArgb else scheduleTextStyle.courseTextColorArgb
    val titleColor =
        if (highlightedImport == false || customTitleArgb == ScheduleTextStylePreferences.DEFAULT_TEXT_COLOR_ARGB) {
            onColor
        } else {
            colorFromArgb(
                customTitleArgb,
                darkTheme = isDarkColorScheme(),
                adaptToTheme = customColorsAdaptToTheme,
                role = ScheduleCustomColorRole.Foreground,
            )
        }
    // Muted toward the neutral tone so the room reads apart from the course name.
    val locationColor = androidx.compose.ui.graphics.lerp(
        onColor,
        MaterialTheme.colorScheme.onSurfaceVariant,
        0.6f,
    )
    val isOutlineMode = inactive && scheduleDisplay.inactiveCourseDisplayMode == com.x500x.cursimple.core.data.InactiveCourseDisplayMode.Outline
    val highlight = multiSelected || selected
    val endWarningColor = when (endWarning) {
        CourseEndWarning.NearEnd -> MaterialTheme.colorScheme.tertiary
        CourseEndWarning.FinalWeek -> MaterialTheme.colorScheme.error
        CourseEndWarning.None -> Color.Transparent
    }
    val ownBorder = course.borderArgb?.takeIf { !dimmed }?.let { Color(it.toInt()) }
    val borderColor = when {
        highlight -> MaterialTheme.colorScheme.primary
        isOutlineMode -> MaterialTheme.colorScheme.outlineVariant
        ownBorder != null -> ownBorder
        isExam && !dimmed -> MaterialTheme.colorScheme.error
        else -> androidx.compose.ui.graphics.Color.Transparent
    }
    val borderWidth = when {
        highlight -> 2.dp
        isOutlineMode -> 1.dp
        ownBorder != null -> 1.5.dp
        isExam && !dimmed -> 1.5.dp
        else -> 0.dp
    }
    val previewDescription = highlightedImport?.let {
        stringResource(if (it) R.string.schedule_import_preview_added else R.string.schedule_import_preview_context)
    }
    val movedDescription = if (movedIn) stringResource(R.string.schedule_moved_description) else null

    Box(
        modifier = Modifier
            .offset(offsetX, offsetY)
            .then(
                if (dragPixelOffset == null) Modifier else Modifier.offset {
                    val offset = dragPixelOffset()
                    androidx.compose.ui.unit.IntOffset(offset.x.roundToInt(), offset.y.roundToInt())
                },
            )
            .zIndex(if (dragging) 1f else 0f)
            .alpha(if (dragging) 0.9f else 1f)
            .width(width)
            .height(height),
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .testTag("schedule-course-${course.id}")
                .then(
                    if (previewDescription != null) Modifier.semantics { stateDescription = previewDescription }
                    else if (movedDescription != null) Modifier.semantics { stateDescription = movedDescription }
                    else Modifier,
                )
                .clip(shape)
                .then(
                    if (isOutlineMode) {
                        Modifier.background(Color.Transparent)
                    } else if (blendEnd != null) {
                        Modifier.background(fillBrush(containerColor, blendEnd, scheduleCardStyle.scheduleOpacityPercent.asAlpha()))
                    } else {
                        Modifier.background(
                            containerColor.withOpacityPercent(
                                if (dimmed) {
                                    scheduleCardStyle.inactiveCourseOpacityPercent
                                } else {
                                    scheduleCardStyle.scheduleOpacityPercent
                                },
                            ),
                        )
                    },
                )
                .border(BorderStroke(borderWidth, borderColor), shape)
                .drawWithContent {
                    drawContent()
                    if (endWarning != CourseEndWarning.None && !dimmed) {
                        // Drawn over the content and inset by half the stroke, so the ring is closed on every side
                        // (the accent stripe and the clip no longer eat into it) and follows the card's own corners.
                        val final = endWarning == CourseEndWarning.FinalWeek
                        val corner = scheduleCardStyle.courseCornerRadiusDp.dp.toPx()
                        // A fixed 4dp ring swallowed a narrow card's text; scale it to the card instead.
                        val shortest = minOf(size.width, size.height)
                        val outer = (shortest * 0.06f).coerceIn(2.2.dp.toPx(), 2.8.dp.toPx())
                        val core = (outer * 0.5f).coerceAtLeast(1.2.dp.toPx())
                        val ringAlpha = if (final) 0.22f else 0.17f
                        drawRoundRect(
                            color = endWarningColor.copy(alpha = ringAlpha),
                            topLeft = androidx.compose.ui.geometry.Offset(outer / 2, outer / 2),
                            size = androidx.compose.ui.geometry.Size(size.width - outer, size.height - outer),
                            cornerRadius = androidx.compose.ui.geometry.CornerRadius((corner - outer / 2).coerceAtLeast(0f)),
                            style = androidx.compose.ui.graphics.drawscope.Stroke(width = outer),
                        )
                        drawRoundRect(
                            color = endWarningColor.copy(alpha = 0.7f),
                            topLeft = androidx.compose.ui.geometry.Offset(core / 2, core / 2),
                            size = androidx.compose.ui.geometry.Size(size.width - core, size.height - core),
                            cornerRadius = androidx.compose.ui.geometry.CornerRadius((corner - core / 2).coerceAtLeast(0f)),
                            style = androidx.compose.ui.graphics.drawscope.Stroke(width = core),
                        )
                    }
                    if (temporarilyCancelled) {
                        val strokeWidth = 2.dp.toPx()
                        drawLine(
                            color = onColor.copy(alpha = 0.78f),
                            start = androidx.compose.ui.geometry.Offset(0f, 0f),
                            end = androidx.compose.ui.geometry.Offset(size.width, size.height),
                            strokeWidth = strokeWidth,
                            cap = StrokeCap.Round,
                        )
                        drawLine(
                            color = onColor.copy(alpha = 0.78f),
                            start = androidx.compose.ui.geometry.Offset(size.width, 0f),
                            end = androidx.compose.ui.geometry.Offset(0f, size.height),
                            strokeWidth = strokeWidth,
                            cap = StrokeCap.Round,
                        )
                    }
                }
                .then(
                    when {
                        dragEnabled -> Modifier
                            .clickable(onClick = onClick)
                            .pointerInput(dragEnabled) {
                                detectDragGesturesAfterLongPress(
                                    onDragStart = { onDragStart() },
                                    onDrag = { change, delta ->
                                        change.consume()
                                        onDragDelta(delta)
                                    },
                                    onDragEnd = { onDragStop() },
                                    onDragCancel = { onDragStop() },
                                )
                            }
                        else -> Modifier.combinedClickable(
                            onClick = onClick,
                            onLongClick = onLongClick,
                        )
                    },
                ),
        ) {
            Box(
                modifier = Modifier
                    .width(if (width < NARROW_CARD_WIDTH) 3.dp else 4.dp)
                    .fillMaxHeight()
                    .background(onColor.copy(alpha = if (dimmed) 0.4f else 0.85f)),
            )
            val hasCountBadge = cellCount > 1 && !(multiSelectMode && multiSelected)
            // Text starts 7dp from the card edge in a narrow lane and 11dp in a wide one, after the accent bar.
            val narrowLane = width < NARROW_CARD_WIDTH
            val textStart = if (narrowLane) 4.dp else 7.dp
            val textEnd = if (narrowLane) 2.dp else 4.dp
            // Keep vertical padding compact so centered or tight cards do not lose an entire title line.
            val textTop = when {
                verticalCentered -> if (narrowLane) 2.dp else 3.dp
                narrowLane -> 3.dp
                else -> 4.dp
            }
            val textBottom = if (narrowLane) 2.dp else 3.dp
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .clipToBounds()
                    .padding(
                        start = textStart,
                        end = textEnd,
                        // Clear the overlap count badge at the top-left corner even when titles expand.
                        top = if (hasCountBadge) {
                            (countBadgeSize - 2.dp).coerceAtLeast(textTop)
                        } else {
                            textTop
                        },
                        bottom = textBottom,
                    ),
                verticalArrangement = if (verticalCentered) Arrangement.Center else Arrangement.spacedBy(1.dp),
                horizontalAlignment = if (horizontalCentered) Alignment.CenterHorizontally else Alignment.Start,
            ) {
                // Keep annotation badges compact so titles retain line space.
                if (inactive && (onHoliday || width >= 68.dp)) {
                    Text(
                        text = stringResource(
                            if (onHoliday) R.string.schedule_status_on_holiday else R.string.schedule_status_other_week,
                        ),
                        color = onColor,
                        fontSize = 8.sp,
                        lineHeight = 9.sp,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Clip,
                        textAlign = TextAlign.Center,
                    )
                }
                if (isExam && !inactive) {
                    Text(
                        text = stringResource(R.string.schedule_category_exam),
                        color = onColor,
                        fontSize = 8.sp,
                        lineHeight = 9.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Clip,
                        textAlign = TextAlign.Center,
                    )
                }
                // Allocate title height before location; full details can supply omitted room text.
                val titleFontSizeSp = remember(titleSizeSp, displayTitle, scheduleTextStyle.autoShrinkLongTitles) {
                    courseTitleFontSizeSp(
                        baseSizeSp = titleSizeSp,
                        titleLength = displayTitle.length,
                        enabled = scheduleTextStyle.autoShrinkLongTitles,
                    )
                }
                // Fill title, location and annotation in priority order.
                BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                    val showBadgeText = badges.isNotEmpty() && !inactive
                    val badgeText = if (showBadgeText) badges.joinToString(separator = "  ") else ""
                    // Narrow cards used to drop the room outright even with space to spare. A short room still fits
                    // a narrow card, so the width only rules out the extreme case; the measured plan decides the rest.
                    val rawLocationText = if (scheduleDisplay.locationVisible && width >= NARROW_LOCATION_MIN_WIDTH &&
                        displayLocation.isNotBlank()
                    ) {
                        cardLocationText(
                            formatCourseLocation(
                                displayLocation,
                                scheduleDisplay,
                                LocalScheduleLocationSuffix.current,
                            ),
                        )
                    } else ""
                    val rawTeacherText = displayTeacher.trim()
                    val showLocationText = rawLocationText.isNotBlank()
                    val showTeacherText = rawTeacherText.isNotBlank() && width >= NARROW_LOCATION_MIN_WIDTH
                    val textAlign = if (horizontalCentered) TextAlign.Center else TextAlign.Start
                    // A blend has no single background, so the text gets a soft halo to stay readable on both ends.
                    val baseStyle = androidx.compose.material3.LocalTextStyle.current.let { style ->
                        if (blendEnd != null) style.merge(androidx.compose.ui.text.TextStyle(shadow = blendTextShadow(onColor))) else style
                    }
                    val compactLineHeightStyle = remember {
                        androidx.compose.ui.text.style.LineHeightStyle(
                            alignment = androidx.compose.ui.text.style.LineHeightStyle.Alignment.Center,
                            trim = androidx.compose.ui.text.style.LineHeightStyle.Trim.None,
                        )
                    }
                    val noFontPaddingStyle = remember {
                        androidx.compose.ui.text.PlatformTextStyle(includeFontPadding = false)
                    }
                    // Measure and render with identical styles and greedy wrapping so prefix extraction preserves breaks.
                    val baseTitleStyle = remember(baseStyle, titleFontSizeSp, titleColor, textAlign) {
                        baseStyle.merge(
                            androidx.compose.ui.text.TextStyle(
                                color = titleColor,
                                fontSize = titleFontSizeSp.sp,
                                // Use compact line spacing without Android extra font padding so tall CJK fonts fit cleanly.
                                lineHeight = (titleFontSizeSp + 1f).sp,
                                fontWeight = FontWeight.Bold,
                                textAlign = textAlign,
                                lineBreak = androidx.compose.ui.text.style.LineBreak.Simple,
                                platformStyle = noFontPaddingStyle,
                                lineHeightStyle = compactLineHeightStyle,
                            ),
                        )
                    }
                    val baseLocationStyle = remember(baseStyle, locationColor, textAlign) {
                        baseStyle.merge(
                            androidx.compose.ui.text.TextStyle(
                                color = locationColor,
                                fontSize = CARD_LOCATION_SP.sp,
                                lineHeight = (CARD_LOCATION_SP + 1f).sp,
                                textAlign = textAlign,
                                lineBreak = androidx.compose.ui.text.style.LineBreak.Simple,
                                platformStyle = noFontPaddingStyle,
                                lineHeightStyle = compactLineHeightStyle,
                            ),
                        )
                    }
                    val baseTeacherStyle = remember(baseStyle, locationColor, textAlign) {
                        baseStyle.merge(
                            androidx.compose.ui.text.TextStyle(
                                color = locationColor.copy(alpha = 0.9f),
                                fontSize = CARD_TEACHER_SP.sp,
                                lineHeight = (CARD_TEACHER_SP + 1f).sp,
                                textAlign = textAlign,
                                lineBreak = androidx.compose.ui.text.style.LineBreak.Simple,
                                platformStyle = noFontPaddingStyle,
                                lineHeightStyle = compactLineHeightStyle,
                            ),
                        )
                    }
                    val badgeStyle = remember(baseStyle, onColor, textAlign) {
                        baseStyle.merge(
                            androidx.compose.ui.text.TextStyle(
                                color = onColor.copy(alpha = 0.9f),
                                fontSize = 9.sp,
                                lineHeight = 11.sp,
                                fontWeight = FontWeight.Medium,
                                textAlign = textAlign,
                            ),
                        )
                    }
                    val textMeasurer = androidx.compose.ui.text.rememberTextMeasurer()
                    val widthConstraints = Constraints(maxWidth = constraints.maxWidth)
                    // Room text sits a few pixels under the title; only deduct this gap when location is laid out.
                    val textGap = if (width < NARROW_CARD_WIDTH) 2.dp else 3.dp
                    val textGapPx = with(LocalDensity.current) { textGap.toPx() }
                    val availableHeight = if (constraints.hasBoundedHeight) {
                        constraints.maxHeight.toFloat()
                    } else {
                        Float.MAX_VALUE
                    }
                    // Fit title and location together against measured available height when shrinking is enabled.
                    val fitScale = remember(
                        displayTitle,
                        rawLocationText,
                        showLocationText,
                        baseTitleStyle,
                        baseLocationStyle,
                        constraints.maxWidth,
                        constraints.maxHeight,
                        textGapPx,
                        scheduleTextStyle.autoShrinkLongTitles,
                    ) {
                        if (!scheduleTextStyle.autoShrinkLongTitles || !constraints.hasBoundedHeight) {
                            1f
                        } else {
                            val fitHeight = constraints.maxHeight.toFloat()
                            fitCourseCardTextScale(
                                availableHeight = fitHeight,
                                minScale = (MIN_FIT_TITLE_SP / titleFontSizeSp).coerceAtMost(1f),
                                locationGap = textGapPx,
                            ) { scale ->
                                val fittedTitle = baseTitleStyle.scaledCardText(titleFontSizeSp, scale)
                                val titleBottoms = textMeasurer.measure(displayTitle, fittedTitle, constraints = widthConstraints)
                                    .cutHeights(textMeasurer.lastLineExtra(fittedTitle))
                                val locationBottoms = if (showLocationText && titleFitsAllLines(titleBottoms, fitHeight)) {
                                    val fittedLocation = baseLocationStyle.scaledCardText(CARD_LOCATION_SP, scale, MIN_FIT_LOCATION_SP)
                                    val wrapped = wrapByCharacter(rawLocationText, constraints.maxWidth) { piece ->
                                        textMeasurer.measure(piece, fittedLocation, softWrap = false, maxLines = 1).size.width
                                    }
                                    textMeasurer.measure(wrapped, fittedLocation, constraints = widthConstraints)
                                        .cutHeights(textMeasurer.lastLineExtra(fittedLocation))
                                } else {
                                    emptyList()
                                }
                                titleBottoms to locationBottoms
                            }
                        }
                    }
                    val titleStyle = remember(baseTitleStyle, fitScale) {
                        if (fitScale >= 1f) baseTitleStyle else baseTitleStyle.scaledCardText(titleFontSizeSp, fitScale)
                    }
                    val titleLayout = remember(displayTitle, titleStyle, constraints.maxWidth) {
                        textMeasurer.measure(displayTitle, titleStyle, constraints = widthConstraints)
                    }
                    val titleLastLineExtra = remember(titleStyle) { textMeasurer.lastLineExtra(titleStyle) }
                    val titleLineBottoms = remember(titleLayout, titleLastLineExtra) {
                        titleLayout.cutHeights(titleLastLineExtra)
                    }
                    val titleComplete = titleFitsAllLines(titleLineBottoms, availableHeight)
                    val measureLocation = showLocationText && titleComplete
                    val measureTeacher = showTeacherText && titleComplete
                    val locationStyle = remember(baseLocationStyle, fitScale, rawLocationText, constraints.maxWidth, measureLocation) {
                        val scaled = if (fitScale >= 1f) {
                            baseLocationStyle
                        } else {
                            baseLocationStyle.scaledCardText(CARD_LOCATION_SP, fitScale, MIN_FIT_LOCATION_SP)
                        }
                        if (!measureLocation) {
                            scaled
                        } else {
                            // A room name a hair too wide shrinks slightly instead of dropping its last character.
                            val textWidth = textMeasurer.measure(rawLocationText, scaled, softWrap = false, maxLines = 1).size.width
                            nearFitLocationScale(textWidth, constraints.maxWidth)?.let { scale ->
                                val size = (scaled.fontSize.value * scale).coerceAtLeast(MIN_FIT_LOCATION_SP)
                                scaled.copy(fontSize = size.sp, lineHeight = (size + 1f).sp)
                            } ?: scaled
                        }
                    }
                    val locationText = remember(rawLocationText, locationStyle, constraints.maxWidth, measureLocation) {
                        if (!measureLocation) "" else wrapByCharacter(rawLocationText, constraints.maxWidth) { piece ->
                            textMeasurer.measure(piece, locationStyle, softWrap = false, maxLines = 1).size.width
                        }
                    }
                    val locationLayout = remember(locationText, locationStyle, constraints.maxWidth, measureLocation) {
                        if (measureLocation) {
                            textMeasurer.measure(locationText, locationStyle, constraints = widthConstraints)
                        } else {
                            null
                        }
                    }
                    val teacherStyle = remember(baseTeacherStyle, fitScale) {
                        if (fitScale >= 1f) baseTeacherStyle else {
                            baseTeacherStyle.scaledCardText(CARD_TEACHER_SP, fitScale, MIN_FIT_TEACHER_SP)
                        }
                    }
                    val teacherText = remember(rawTeacherText, teacherStyle, constraints.maxWidth, measureTeacher) {
                        if (!measureTeacher) "" else wrapByCharacter(rawTeacherText, constraints.maxWidth) { piece ->
                            textMeasurer.measure(piece, teacherStyle, softWrap = false, maxLines = 1).size.width
                        }
                    }
                    val teacherLayout = remember(teacherText, teacherStyle, constraints.maxWidth, measureTeacher) {
                        if (measureTeacher) {
                            textMeasurer.measure(teacherText, teacherStyle, constraints = widthConstraints)
                        } else {
                            null
                        }
                    }
                    val needSubExtra = measureLocation || measureTeacher
                    val locationLastLineExtra = remember(locationStyle, needSubExtra) {
                        if (needSubExtra) textMeasurer.lastLineExtra(locationStyle) else 0f
                    }
                    val measureBadge = showBadgeText && titleComplete
                    val badgeHeight = remember(badgeText, badgeStyle, measureBadge) {
                        if (measureBadge) {
                            textMeasurer.measure(badgeText, badgeStyle, softWrap = false, maxLines = 1).size.height
                        } else {
                            0
                        }
                    }
                    val plan = courseCardTextPlan(
                        availableHeight = availableHeight,
                        titleLineBottoms = titleLineBottoms,
                        locationLineBottoms = locationLayout?.cutHeights(locationLastLineExtra).orEmpty(),
                        teacherLineBottoms = teacherLayout?.cutHeights(locationLastLineExtra).orEmpty(),
                        badgeHeight = badgeHeight.toFloat(),
                        locationGap = textGapPx,
                    )
                    // Use Text ellipsis only when requested; otherwise render the fitting line prefix.
                    val ellipsize = scheduleTextStyle.truncationEllipsis
                    FitOrDropColumn(centered = horizontalCentered) {
                        Text(
                            text = if (ellipsize) displayTitle else visibleLinesText(displayTitle, titleLayout, plan.titleLines),
                            style = titleStyle,
                            maxLines = plan.titleLines,
                            overflow = cellTextOverflow,
                            modifier = Modifier.fillMaxWidth().testTag("schedule-course-title-${course.id}"),
                        )
                        // In a narrow lane a long room name would wrap into a column of two or three characters;
                        // the detail view carries the full text instead.
                        if (plan.showLocation && locationLayout != null &&
                            (width >= NARROW_LOCATION_HIDE_WIDTH || plan.locationLines <= 2)
                        ) {
                            Text(
                                text = if (ellipsize) {
                                    locationText
                                } else {
                                    visibleLinesText(locationText, locationLayout, plan.locationLines)
                                },
                                style = locationStyle,
                                maxLines = plan.locationLines,
                                overflow = cellTextOverflow,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = textGap),
                            )
                        }
                        if (plan.showTeacher && teacherLayout != null) {
                            Text(
                                text = if (ellipsize) teacherText else visibleLinesText(teacherText, teacherLayout, plan.teacherLines),
                                style = teacherStyle,
                                maxLines = plan.teacherLines,
                                overflow = cellTextOverflow,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = textGap),
                            )
                        }
                        if (plan.showBadges) {
                            Text(
                                text = badgeText,
                                style = badgeStyle,
                                maxLines = 1,
                                softWrap = false,
                                overflow = cellTextOverflow,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                }
            }
        }

        if (hasReminder && !inactive) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .offset(x = 2.dp, y = (-2).dp)
                    .size(13.dp)
                    .clip(androidx.compose.foundation.shape.CircleShape)
                    .background(onColor.copy(alpha = 0.18f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.Notifications,
                    contentDescription = null,
                    tint = onColor,
                    modifier = Modifier.size(9.dp),
                )
            }
        }

        // Render span handles only for editable courses.
        if (resizeEnabled) {
            listOf(
                CourseResizeEdge.Top to Alignment.TopCenter,
                CourseResizeEdge.Bottom to Alignment.BottomCenter,
            ).forEach { (edge, alignment) ->
                Box(
                    modifier = Modifier
                        .align(alignment)
                        .fillMaxWidth()
                        .height(14.dp)
                        // Consume handle Down events before parent vertical scrolling can claim them.
                        .pointerInput(edge, resizeEnabled) {
                            awaitEachGesture {
                                val down = awaitFirstDown(requireUnconsumed = false)
                                down.consume()
                                onResizeStart(edge)
                                var dragging = true
                                while (dragging) {
                                    val event = awaitPointerEvent()
                                    val change = event.changes.firstOrNull { it.id == down.id }
                                    if (change == null || !change.pressed) {
                                        dragging = false
                                    } else {
                                        val delta = change.positionChange().y
                                        if (delta != 0f) {
                                            change.consume()
                                            onResizeDelta(delta)
                                        }
                                    }
                                }
                                onResizeStop()
                            }
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        modifier = Modifier
                            .width(22.dp)
                            .height(3.dp)
                            .clip(RoundedCornerShape(2.dp))
                            .background(onColor.copy(alpha = 0.45f)),
                    )
                }
            }
        }

        // Distinct move marker highlights individually rescheduled courses.
        if (movedIn && !inactive) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .offset(x = (-2).dp, y = (-2).dp)
                    .size(15.dp)
                    .clip(androidx.compose.foundation.shape.CircleShape)
                    .background(MaterialTheme.colorScheme.primary),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = stringResource(R.string.schedule_moved_badge),
                    color = MaterialTheme.colorScheme.onPrimary,
                    fontSize = 9.sp,
                    lineHeight = 9.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    softWrap = false,
                    style = androidx.compose.ui.text.TextStyle(
                        platformStyle = androidx.compose.ui.text.PlatformTextStyle(includeFontPadding = false),
                        lineHeightStyle = androidx.compose.ui.text.style.LineHeightStyle(
                            alignment = androidx.compose.ui.text.style.LineHeightStyle.Alignment.Center,
                            trim = androidx.compose.ui.text.style.LineHeightStyle.Trim.Both,
                        ),
                    ),
                )
            }
        }

        if (hasNote && !inactive) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .offset(x = if (movedIn) (-19).dp else (-2).dp, y = (-2).dp)
                    .size(13.dp)
                    .clip(androidx.compose.foundation.shape.CircleShape)
                    .background(onColor.copy(alpha = 0.18f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.Edit,
                    contentDescription = null,
                    tint = onColor,
                    modifier = Modifier.size(9.dp),
                )
            }
        }

        if (attendanceStatus != null && attendanceStatus != com.x500x.cursimple.core.data.attendance.AttendanceStatus.Present &&
            !inactive && width >= 40.dp && height >= 30.dp
        ) {
            val missed = attendanceStatus == com.x500x.cursimple.core.data.attendance.AttendanceStatus.Absent
            Box(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .offset(x = 4.dp, y = 2.dp)
                    .size(14.dp)
                    .clip(androidx.compose.foundation.shape.CircleShape)
                    .background(if (missed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.secondary)
                    .testTag("course-attendance-badge-${course.id}"),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = stringResource(if (missed) R.string.attendance_badge_absent else R.string.attendance_badge_leave),
                    color = if (missed) MaterialTheme.colorScheme.onError else MaterialTheme.colorScheme.onSecondary,
                    fontSize = 8.sp,
                    lineHeight = 9.sp,
                    fontWeight = FontWeight.Bold,
                )
            }
        }


        // Small overlap-count badge sitting just outside the card's top-left corner, in the lane gutter.
        if (cellCount > 1 && !(multiSelectMode && multiSelected)) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .offset(x = (-2).dp, y = (-2).dp)
                    .height(countBadgeSize)
                    .widthIn(min = countBadgeSize)
                    .clip(androidx.compose.foundation.shape.CircleShape)
                    .background(if (highlightedImport == false) MaterialTheme.colorScheme.surfaceVariant else MaterialTheme.colorScheme.secondary)
                    .testTag("schedule-course-count-${course.id}")
                    .padding(horizontal = 2.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = cellCount.toString(),
                    color = if (highlightedImport == false) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSecondary,
                    fontSize = 10.sp,
                    lineHeight = 10.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    softWrap = false,
                    style = androidx.compose.ui.text.TextStyle(
                        platformStyle = androidx.compose.ui.text.PlatformTextStyle(includeFontPadding = false),
                        lineHeightStyle = androidx.compose.ui.text.style.LineHeightStyle(
                            alignment = androidx.compose.ui.text.style.LineHeightStyle.Alignment.Center,
                            trim = androidx.compose.ui.text.style.LineHeightStyle.Trim.Both,
                        ),
                    ),
                )
            }
        }

        if (multiSelectMode && multiSelected) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 2.dp, end = 2.dp)
                    .size(16.dp)
                    .clip(androidx.compose.foundation.shape.CircleShape)
                    .background(MaterialTheme.colorScheme.primary),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.Check,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.size(10.dp),
                )
            }
        }

        if (endWarning != CourseEndWarning.None && !inactive) {
            val dotColor = if (endWarning == CourseEndWarning.FinalWeek) {
                MaterialTheme.colorScheme.error
            } else {
                MaterialTheme.colorScheme.tertiary
            }
            // A small dot keeps the warning visible without covering a short course title.
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .offset(x = (-4).dp, y = 4.dp)
                    .size(7.dp)
                    .clip(androidx.compose.foundation.shape.CircleShape)
                    .background(dotColor.copy(alpha = 0.9f))
                    .testTag("schedule-course-end-warning-${course.id}"),
            )
        }
    }
}

@StringRes
internal fun scheduleWeekdayFullRes(dayOfWeek: Int): Int = weekdayNameRes(dayOfWeek)

/** Separate mutually exclusive override and holiday fields for semantic header coloring. */
internal data class DayHeaderModel(
    val date: LocalDate,
    val dayOfWeek: Int,
    val monthNumber: Int?,
    val weekdayLabelRes: Int,
    val dateLabel: DayDateLabel,
    val isToday: Boolean,
    val overrideLabel: SourceDateLabel? = null,
    val holidayLabel: HolidayLabel? = null,
    val isMakeUpWorkday: Boolean = false,
)

internal sealed interface DayDateLabel {
    data class Day(val dayOfMonth: Int) : DayDateLabel
    data class MonthStart(val month: Int) : DayDateLabel
}

/** Source-date fields localized by the UI. */
internal data class SourceDateLabel(val month: Int, val dayOfMonth: Int, val dayOfWeek: Int)

internal fun sourceDateLabel(date: LocalDate): SourceDateLabel =
    SourceDateLabel(date.monthValue, date.dayOfMonth, date.dayOfWeek.value)

internal fun Context.formatSourceDateLabel(label: SourceDateLabel): String =
    getString(R.string.schedule_source_date, label.month, label.dayOfMonth, getString(weekdayNameRes(label.dayOfWeek)))

internal fun Context.dayDateLabelText(label: DayDateLabel): String = when (label) {
    is DayDateLabel.Day -> label.dayOfMonth.toString()
    is DayDateLabel.MonthStart -> resources.getStringArray(R.array.schedule_month_of_year)[label.month - 1]
}

internal data class WeekModel(
    val weekIndex: Int,
    val weekStart: LocalDate,
    val days: List<DayHeaderModel>,
)

private data class DayCourseRow(val slot: DisplaySlot, val courses: List<CourseItem>)

internal data class DisplaySlot(
    val startNode: Int,
    val endNode: Int,
    val label: String,
    val startTime: String,
    val endTime: String,
)

internal data class CoursePlacement(
    val dayIndex: Int,
    val rowIndex: Int,
    val rowSpan: Int,
)

internal data class CourseRenderEntry(
    val course: CourseItem,
    val placement: CoursePlacement,
    val inactive: Boolean,
    val temporarilyCancelled: Boolean = false,
    val onHoliday: Boolean = false,
    val sourceWeekIndex: Int = 1,
    val movedIn: Boolean = false,
)

internal fun visibleColumnDayOfWeeks(display: ScheduleDisplayPreferences): List<Int> = columnDayOfWeeks(
    weekStart = display.weekStartDay,
    weekendVisible = display.weekendVisible,
    saturdayVisible = display.saturdayVisible,
)

@Composable
private fun ScheduleGridBackground(
    scheduleBackground: ScheduleBackgroundPreferences,
    backgroundImage: ScheduleBackgroundImage?,
    backgroundPlaybackActive: Boolean,
    scheduleCardStyle: ScheduleCardStylePreferences,
    customColorsAdaptToTheme: Boolean,
    modifier: Modifier = Modifier,
) {
    val accents = com.x500x.cursimple.feature.schedule.theme.LocalScheduleAccents.current
    val baseBackgroundColor = when (scheduleBackground.type) {
        ScheduleBackgroundType.Header -> accents.gridBackground
        ScheduleBackgroundType.Color,
        ScheduleBackgroundType.Image -> colorFromArgb(
            scheduleBackground.colorArgb,
            darkTheme = isDarkColorScheme(),
            adaptToTheme = customColorsAdaptToTheme,
            role = ScheduleCustomColorRole.Background,
        )

    }
    val backgroundColor = baseBackgroundColor.withOpacityPercent(scheduleCardStyle.scheduleOpacityPercent)
    Box(modifier = modifier.background(backgroundColor)) {
        if (backgroundImage != null) {
            ScheduleBackgroundImageLayer(
                image = backgroundImage,
                imageUri = scheduleBackground.imageUri,
                active = backgroundPlaybackActive,
                opacity = scheduleCardStyle.scheduleOpacityPercent.asAlpha() *
                    scheduleBackground.imageTransparencyPercent.asAlpha(),
                modifier = Modifier.matchParentSize(),
            )
            backgroundImage.errorMessage?.let { message ->
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.92f))
                        .padding(12.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = stringResource(R.string.schedule_bg_read_failed_prefix, message),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }
    }
}

private enum class ScheduleCustomColorRole {
    Foreground,
    Background,
}

private fun colorFromArgb(
    argb: Long,
    darkTheme: Boolean = false,
    adaptToTheme: Boolean = false,
    role: ScheduleCustomColorRole = ScheduleCustomColorRole.Foreground,
): Color {
    val adapted = when (role) {
        ScheduleCustomColorRole.Foreground -> adaptScheduleForegroundColorArgb(argb, darkTheme, adaptToTheme)
        ScheduleCustomColorRole.Background -> adaptScheduleBackgroundColorArgb(argb, darkTheme, adaptToTheme)
    }
    return Color((adapted and 0xFFFF_FFFFL).toInt())
}

@Composable
private fun isDarkColorScheme(): Boolean = MaterialTheme.colorScheme.background.luminance() < 0.5f

private fun ScheduleTextStylePreferences.resolvedHeaderTextColor(
    darkTheme: Boolean,
    customColorsAdaptToTheme: Boolean,
): Color =
    colorFromArgb(
        if (headerTextColorCustomized) {
            headerTextColorArgb
        } else if (darkTheme) {
            ScheduleTextStylePreferences.DEFAULT_DARK_HEADER_TEXT_COLOR_ARGB
        } else {
            ScheduleTextStylePreferences.DEFAULT_HEADER_TEXT_COLOR_ARGB
        },
        darkTheme = darkTheme,
        adaptToTheme = customColorsAdaptToTheme && headerTextColorCustomized,
        role = ScheduleCustomColorRole.Foreground,
    )

private fun ScheduleTextStylePreferences.resolvedTodayHeaderBackgroundColor(
    darkTheme: Boolean,
    customColorsAdaptToTheme: Boolean,
): Color =
    colorFromArgb(
        if (todayHeaderBackgroundColorCustomized) {
            todayHeaderBackgroundColorArgb
        } else if (darkTheme) {
            ScheduleTextStylePreferences.DEFAULT_DARK_TODAY_HEADER_BACKGROUND_COLOR_ARGB
        } else {
            ScheduleTextStylePreferences.DEFAULT_TODAY_HEADER_BACKGROUND_COLOR_ARGB
        },
        darkTheme = darkTheme,
        adaptToTheme = customColorsAdaptToTheme && todayHeaderBackgroundColorCustomized,
        role = ScheduleCustomColorRole.Background,
    )

private fun readableContentColor(background: Color): Color =
    if (background.luminance() < 0.5f) Color.White else Color.Black

private fun Int.asAlpha(): Float = 1f - (coerceIn(0, 100) / 100f)

private fun Color.withOpacityPercent(percent: Int): Color = copy(alpha = alpha * percent.asAlpha())

private fun formatCourseLocation(
    location: String,
    scheduleDisplay: ScheduleDisplayPreferences,
    locationSuffix: String = "",
): String = strippedLocationOrNull(location, locationSuffix)
    ?.let { if (scheduleDisplay.locationAtPrefix) "@$it" else it }
    .orEmpty()

class ScheduleDetailState {
    internal val request = mutableStateOf<CourseDetailRequest?>(null)
}

internal data class CourseDetailRequest(
    val courses: List<CourseItem>,
    val targetDate: LocalDate,
)

private data class DailyPageEntry(
    val resolution: ScheduleDayResolution,
    val beforeTerm: Boolean,
    val courses: List<CourseItem>,
    val sourceWeeks: Map<CourseItem, Int?>,
)

private fun matchingTemporaryCancelRule(
    course: CourseItem,
    targetDate: LocalDate,
    overrides: List<TemporaryScheduleOverride>,
): TemporaryScheduleOverride? {
    return overrides.asReversed().firstOrNull { it.cancelsCourseOn(targetDate, course) }
}

@Composable
private fun MultiSelectActionBar(
    selectedCount: Int,
    onSetReminder: () -> Unit,
    onClear: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(28.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 6.dp,
        shadowElevation = 8.dp,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = stringResource(R.string.schedule_selected_count, selectedCount),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Button(
                onClick = onSetReminder,
                enabled = selectedCount > 0,
                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 14.dp, vertical = 6.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.NotificationsActive,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(stringResource(R.string.schedule_multiselect_set_reminder))
            }
            AppOutlinedButton(onClick = onClear) {
                Text(stringResource(R.string.schedule_action_cancel))
            }
        }
    }
}

internal fun buildWeekModel(
    weekOffset: Int,
    termStart: LocalDate? = null,
    today: LocalDate = BeijingTime.today(),
    temporaryScheduleOverrides: List<TemporaryScheduleOverride> = emptyList(),
    holidayCalendar: HolidayCalendarSettings = HolidayCalendarSettings.NONE,
    weekStartDay: WeekStartDay = WeekStartDay.Monday,
    weekPreview: CourseWeekPreview? = null,
): WeekModel {
    val weekStart = displayWeekStartOf(today, weekStartDay).plusWeeks(weekOffset.toLong())
    val weekIndex = termStart?.let { displayWeekTermIndex(it, weekStart) }
        ?: weekPreview?.sourceWeek(weekOffset + 1) ?: 1
    val adjustments = ScheduleAdjustmentIndex(temporaryScheduleOverrides)
    val days = (0..6).map { index ->
        val date = weekStart.plusDays(index.toLong())
        val resolution = adjustments.resolve(date, holidayCalendar)
        DayHeaderModel(
            date = date,
            dayOfWeek = date.dayOfWeek.value,
            monthNumber = if (index == 0) date.monthValue else null,
            weekdayLabelRes = shortWeekdayRes(date.dayOfWeek),
            dateLabel = if (date.dayOfMonth == 1) DayDateLabel.MonthStart(date.monthValue) else DayDateLabel.Day(date.dayOfMonth),
            isToday = date == today,
            overrideLabel = if (!resolution.isHoliday && resolution.sourceDate != date) {
                sourceDateLabel(resolution.sourceDate)
            } else null,
            holidayLabel = resolution.holidayLabel(),
            isMakeUpWorkday = resolution.isMakeUpWorkday,
        )
    }
    return WeekModel(
        weekIndex = weekIndex,
        weekStart = weekStart,
        days = days,
    )
}

/** Period times of the sample timetable; one period per row, like the minimal real setup. */
private val PREVIEW_SLOT_TIMES = listOf(
    "08:00" to "08:50", "09:00" to "09:50", "10:10" to "11:00", "11:10" to "12:00",
    "14:00" to "14:50", "15:00" to "15:50",
)

/**
 * Sample week for the preview. Dense enough that every setting shows an effect: long titles exercise the
 * fit/shrink rule, Monday and Thursday hold overlapping courses (side-by-side lanes), Monday also fills one
 * period three times (the "more" chip), and Thursday evening carries an exam so exam styling is visible.
 */
private fun appearancePreviewCourses(slotCount: Int): List<CourseItem> {
    fun sample(
        id: String,
        title: String,
        teacher: String,
        location: String,
        day: Int,
        start: Int,
        end: Int,
        category: CourseCategory = CourseCategory.Course,
        weeks: List<Int> = (1..16).toList(),
    ) = CourseItem(
        id = "preview-$id",
        title = title,
        teacher = teacher,
        location = location,
        weeks = weeks,
        category = category,
        time = com.x500x.cursimple.core.kernel.model.CourseTimeSlot(day, start, end),
    )
    return listOf(
        // Monday: a long title with one overlapping course, then the next period.
        sample("math", "高等数学A", "小浩", "理工楼110", 1, 1, 2),
        sample("linear", "线性代数", "小邱", "东教学楼502", 1, 1, 3),
        sample("physics", "大学物理实验", "小刘", "物理实验中心B203", 1, 3, 4),
        // Tuesday: a long title spanning two periods plus a short one after it.
        sample("english", "大学英语视听说", "Louis", "逸夫楼201", 2, 2, 3, weeks = listOf(1, 2)),
        sample("pe", "体育", "王老师", "东操场", 2, 4, 4),
        // Wednesday: a second overlapping pair, the most a real day tends to hold in a week view.
        sample("network", "计算机网络", "老陈", "信息楼A302", 3, 1, 3),
        sample("algo", "数据结构与算法设计", "老周", "信息楼A305", 3, 2, 4),
        // Thursday: regular morning, exam in the afternoon.
        sample("os", "操作系统", "老陈", "信息楼A301", 4, 3, 4, weeks = listOf(1)),
        sample("exam", "大学英语四级", "", "第三教学楼", 4, 6, 6, CourseCategory.Exam),
        // Friday: a single late-starting course so gaps are visible.
        sample("policy", "形势与政策", "李老师", "线上", 5, 5, 6),
        sample("design", "设计基础", "林老师", "艺术楼205", 4, 1, 2, weeks = (2..16).toList()),
        sample("elective", "摄影选修", "周老师", "艺术楼302", 6, 3, 4),
    ).filter { it.time.startNode <= slotCount }
        .map { it.copy(time = it.time.copy(endNode = minOf(it.time.endNode, slotCount))) }
}

/** Minimum editable week range expands to actual term coverage. */
private const val DefaultEditableWeekCount = 20

private fun displaySlots(
    context: Context,
    schedule: TermSchedule?,
    timingProfile: TermTimingProfile?,
    manualCourses: List<CourseItem>,
    minimumSlots: Int,
): List<DisplaySlot> {
    val profileSlots = timingProfile?.slotTimes.orEmpty().sortedWith(
        compareBy<ClassSlotTime>({ it.startLocalTime() }, { it.startNode }, { it.endNode }),
    )
    val allCoursesForExtras = schedule.allCoursesWith(manualCourses)
    if (profileSlots.isNotEmpty()) {
        val coveredMax = profileSlots.maxOf { it.endNode }
        // Pad untimed slots for courses beyond the timing profile so they remain visible.
        val extraNodes = allCoursesForExtras
            .flatMap { listOf(it.time.startNode, it.time.endNode) }
            .filter { it > coveredMax }
            .distinct()
            .sorted()
        val baseSlots = profileSlots.mapIndexed { index, slot ->
            DisplaySlot(
                startNode = slot.startNode,
                endNode = slot.endNode,
                label = context.classSlotLabelText(slot, index + 1),
                startTime = slot.startTime,
                endTime = slot.endTime,
            )
        }
        val extraSlots = extraNodes.map { node ->
            DisplaySlot(
                startNode = node,
                endNode = node,
                label = context.classSlotLabelOfIndex(node),
                startTime = "",
                endTime = "",
            )
        }
        val combined = baseSlots + extraSlots
        val blockCount = profileSlots.count { context.slotBlockIndex(it) != null }
        val blockSpan = profileSlots.lastOrNull()?.let { it.endNode - it.startNode + 1 } ?: 1
        return padToMinimumSlots(
            context = context,
            slots = combined,
            minimum = minimumSlots,
            blockLabelFrom = (blockCount + 1).takeIf { blockCount == profileSlots.size },
            nodesPerPad = blockSpan,
        )
    }
    val maxNode = allCoursesForExtras.maxOfOrNull { maxOf(it.time.startNode, it.time.endNode) } ?: 0
    val derivedSlots = (1..maxNode).map { node ->
        DisplaySlot(
            startNode = node,
            endNode = node,
            label = context.classSlotLabelOfIndex(node),
            startTime = "",
            endTime = "",
        )
    }
    return padToMinimumSlots(context, derivedSlots, minimum = minimumSlots)
}

/** Pad to [minimum] rows; [blockLabelFrom] and [nodesPerPad] control generated block labels. */
private fun padToMinimumSlots(
    context: Context,
    slots: List<DisplaySlot>,
    minimum: Int,
    blockLabelFrom: Int? = null,
    nodesPerPad: Int = 1,
): List<DisplaySlot> {
    if (slots.size >= minimum) return slots
    val lastEnd = slots.maxOfOrNull { it.endNode } ?: 0
    val span = nodesPerPad.coerceAtLeast(1)
    val pads = (slots.size until minimum).mapIndexed { offset, _ ->
        val startNode = lastEnd + offset * span + 1
        val endNode = startNode + span - 1
        val blockLabel = blockLabelFrom?.let { context.classSlotLabelOfBlock(it + offset) }
        DisplaySlot(
            startNode = startNode,
            endNode = if (blockLabel == null) startNode else endNode,
            label = blockLabel ?: context.classSlotLabelOfIndex(startNode),
            startTime = "",
            endTime = "",
        )
    }
    return slots + pads
}

/** First slot that contains each node. Empty when a node falls outside 0..512, so placement scans. */
private fun firstSlotIndexByNode(slots: List<DisplaySlot>): IntArray {
    var maxNode = -1
    for (slot in slots) if (slot.endNode > maxNode) maxNode = slot.endNode
    if (maxNode < 0 || maxNode > 512) return IntArray(0)
    val index = IntArray(maxNode + 1) { -1 }
    for ((slotIndex, slot) in slots.withIndex()) {
        val start = maxOf(slot.startNode, 0)
        val end = minOf(slot.endNode, maxNode)
        for (node in start..end) {
            if (index[node] == -1) index[node] = slotIndex
        }
    }
    return index
}

private fun slotIndex(slots: List<DisplaySlot>, slotOfNode: IntArray, node: Int): Int {
    if (node in slotOfNode.indices) return slotOfNode[node]
    return slots.indexOfFirst { node in it.startNode..it.endNode }
}

private fun coursePlacement(
    course: CourseItem,
    slots: List<DisplaySlot>,
    dayIndexOverride: Int? = null,
    slotOfNode: IntArray = IntArray(0),
): CoursePlacement? {
    val dayIndex = dayIndexOverride ?: (course.time.dayOfWeek - 1)
    if (dayIndex !in 0..6) {
        return null
    }
    val startIndex = slotIndex(slots, slotOfNode, course.time.startNode)
    val endIndex = slotIndex(slots, slotOfNode, course.time.endNode)
    if (startIndex == -1 || endIndex == -1) {
        return null
    }
    return CoursePlacement(
        dayIndex = dayIndex,
        rowIndex = startIndex,
        rowSpan = max(1, endIndex - startIndex + 1),
    )
}

/** A course's own colour: per-course, per-title, or none. */
internal fun customCourseColor(course: CourseItem, scheduleCardStyle: ScheduleCardStylePreferences): Long? =
    course.colorArgb
        ?: scheduleCardStyle.customCourseColors[course.id]
        ?: scheduleCardStyle.customCourseColors[course.title]

/** Palette a course draws with, shared by the grid card and the folded-course list so both agree. */
@Composable
private fun rememberCoursePalette(
    course: CourseItem,
    scheduleCardStyle: ScheduleCardStylePreferences,
): com.x500x.cursimple.feature.schedule.theme.CoursePaletteEntry {
    val accents = com.x500x.cursimple.feature.schedule.theme.LocalScheduleAccents.current
    val sourceTerm = remember(course.details) {
        course.details.firstOrNull { it.label in SOURCE_TERM_LABELS }?.value
    }
    val colorSeed = remember(course.title, sourceTerm) {
        if (!sourceTerm.isNullOrBlank()) "${sourceTerm}_${course.title}" else course.title
    }
    val customColor = customCourseColor(course, scheduleCardStyle)
    return remember(colorSeed, accents, customColor, course.colorEndArgb) {
        courseColor(colorSeed, accents.coursePalette, customColor, course.colorEndArgb)
    }
}

internal fun courseColor(
    seed: String,
    palette: List<com.x500x.cursimple.feature.schedule.theme.CoursePaletteEntry>,
    customColorArgb: Long? = null,
    customEndColorArgb: Long? = null,
): com.x500x.cursimple.feature.schedule.theme.CoursePaletteEntry {
    if (customColorArgb != null) {
        val container = Color(customColorArgb.toInt())
        // A blend reads against the mix of both ends, so the text stays legible across the whole card.
        val on = readableOn(blendedFill(container, customEndColorArgb?.let { Color(it.toInt()) }))
        return com.x500x.cursimple.feature.schedule.theme.CoursePaletteEntry(container, on)
    }
    if (palette.isEmpty()) {
        return com.x500x.cursimple.feature.schedule.theme.CoursePaletteEntry(
            container = Color(0xFFE2EEE3),
            onContainer = Color(0xFF1F2A24),
        )
    }
    return palette[seed.hashCode().mod(palette.size)]
}

internal fun badgesForCourse(
    course: CourseItem,
    rules: List<CourseBadgeRule>,
    schoolName: String = "",
): List<String> {
    val matched = matchedBadgeLabels(course, rules)
        // Hide institution-only badges using strippedLocationOrNull.
        .filter { label -> schoolName.isBlank() || strippedLocationOrNull(label, schoolName) != null }
    return matched
}

/** Infer institution text from unfiltered badge labels to avoid circular filtering. */
internal fun matchedBadgeLabels(
    course: CourseItem,
    rules: List<CourseBadgeRule>,
): List<String> {
    return rules.filter { rule ->
        ((rule.titleContains?.let { titleContains ->
            course.title.contains(titleContains, ignoreCase = true)
        } ?: true)) &&
            (rule.dayOfWeek == null || course.time.dayOfWeek == rule.dayOfWeek) &&
            (rule.startNode == null || course.time.startNode == rule.startNode) &&
            (rule.endNode == null || course.time.endNode == rule.endNode)
    }.map { it.label }
}

/**
 * Remove only rules dedicated to one course; shared period/label rules and exam muting have
 * separate controls.
 */
internal fun cancellableReminderRuleIds(
    course: CourseItem,
    rules: List<com.x500x.cursimple.core.reminder.model.ReminderRule>,
): List<String> = rules
    .filter { rule ->
        rule.enabled &&
            rule.courseId == course.id &&
            rule.scopeType in CANCELLABLE_REMINDER_SCOPES &&
            !rule.isExamReminderRule()
    }
    .map { it.ruleId }

private val CANCELLABLE_REMINDER_SCOPES = setOf(
    ReminderScopeType.SingleCourse,
    ReminderScopeType.FirstCourseOfPeriod,
)

private fun hasReminderForCourse(
    course: CourseItem,
    rules: List<com.x500x.cursimple.core.reminder.model.ReminderRule>,
    timingProfile: TermTimingProfile?,
): Boolean {
    return rules.any { rule ->
        when (rule.scopeType) {
            ReminderScopeType.SingleCourse -> rule.enabled && rule.courseId == course.id
            ReminderScopeType.TimeSlot ->
                rule.enabled && rule.startNode == course.time.startNode && rule.endNode == course.time.endNode
            ReminderScopeType.Exam ->
                rule.enabled && course.category == CourseCategory.Exam && course.id !in rule.mutedCourseIds
            ReminderScopeType.FirstCourseOfPeriod ->
                rule.enabled &&
                    (rule.isExamReminderRule() || rule.isCourseReminderRule()) &&
                    rule.courseId == course.id
            ReminderScopeType.LabelRule -> rule.enabled &&
                timingProfile != null &&
                rule.labelActions.any { action ->
                    action.action == com.x500x.cursimple.core.reminder.model.ReminderLabelActionType.Remind &&
                        course.reminderSlotLabel(timingProfile) == action.slotLabel
                }
        }
    }
}

/** Cell taps complete partial multiselection or clear a fully selected cell. */
internal fun toggleCellSelection(
    selectedIds: Set<String>,
    coursesAtCell: List<CourseItem>,
): Set<String> {
    val cellIds = coursesAtCell.map { it.id }.toSet()
    if (cellIds.isEmpty()) return selectedIds
    return if (cellIds.all { it in selectedIds }) selectedIds - cellIds else selectedIds + cellIds
}

internal fun CourseItem.isActiveInWeek(weekNumber: Int): Boolean =
    isActiveInTermWeekNumber(weekNumber)

internal fun activeCoursesForWeek(courses: List<CourseItem>, weekNumber: Int): List<CourseItem> {
    return courses.visibleScheduleCourses().filter { it.isActiveInWeek(weekNumber) }
}

internal fun entriesForScheduleLayout(
    entries: List<CourseRenderEntry>,
    mode: InactiveCourseDisplayMode,
): List<CourseRenderEntry> = if (mode == InactiveCourseDisplayMode.Hidden) {
    entries.filterNot { it.inactive }
} else {
    entries
}

internal fun buildWeekRenderEntries(
    allCourses: List<CourseItem>,
    slots: List<DisplaySlot>,
    weekIndex: Int,
    totalScheduleDisplayEnabled: Boolean = false,
    weekNumberKnown: Boolean = true,
    weekStart: LocalDate? = null,
    termStart: LocalDate? = null,
    temporaryScheduleOverrides: List<TemporaryScheduleOverride> = emptyList(),
    holidayCalendar: HolidayCalendarSettings = HolidayCalendarSettings.NONE,
    columnDayOfWeeks: List<Int> = (1..7).toList(),
): List<CourseRenderEntry> {
    data class Resolved(
        val course: CourseItem,
        val placement: CoursePlacement,
        val sourceWeekIndex: Int,
        val temporarilyCancelled: Boolean,
        val onHoliday: Boolean = false,
        val inactive: Boolean = false,
        val forceActive: Boolean = false,
    )
    val visibleColumns = columnDayOfWeeks
        .filter { it in 1..7 }
        .distinct()
        .mapIndexed { columnIndex, dayOfWeek -> dayOfWeek to columnIndex }
        .toMap()

    val displayCourses = allCourses.visibleScheduleCourses()
    val showEveryCourse = totalScheduleDisplayEnabled || !weekNumberKnown
    val slotOfNode = firstSlotIndexByNode(slots)
    val adjustments = if (weekStart == null || temporaryScheduleOverrides.isEmpty()) {
        null
    } else {
        ScheduleAdjustmentIndex(temporaryScheduleOverrides)
    }
    val resolved = if (weekStart != null) {
        val byDay = displayCourses.groupBy { it.time.dayOfWeek }
        val hasMoves = temporaryScheduleOverrides.any { it.type == TemporaryScheduleOverrideType.MoveCourse }
        val hasCancellations = temporaryScheduleOverrides.any { it.type == TemporaryScheduleOverrideType.CancelCourse }
        val coursesById = if (!hasMoves) emptyMap() else HashMap<String, CourseItem>(displayCourses.size).also { map ->
            for (course in displayCourses) if (course.id !in map) map[course.id] = course
        }
        buildList {
            for ((dayOfWeek, columnIndex) in visibleColumns) {
                val date = columnDate(weekStart, dayOfWeek)
                val day = adjustments?.resolve(date, holidayCalendar)
                    ?: resolveScheduleDay(date, temporaryScheduleOverrides, holidayCalendar)
                val dayOverrides = adjustments?.rulesTouching(date).orEmpty()
                val sourceWeek = computeWeekNumberForDate(termStart, day.sourceDate) ?: weekIndex
                val partial = day.makeUpNodeRange != null && day.sourceDate != date
                val ownWeek = if (partial) computeWeekNumberForDate(termStart, date) ?: weekIndex else sourceWeek
                val candidates = if (partial) displayCourses else byDay[day.sourceDate.dayOfWeek.value].orEmpty()
                val movedAwayIds = if (!hasMoves) null else HashSet<String>(dayOverrides.size).also { ids ->
                    for (rule in dayOverrides) rule.courseIdMovedAwayOn(date)?.let(ids::add)
                }
                for (course in candidates) {
                    val source = day.sourceDateFor(course) ?: continue
                    val week = if (source == day.sourceDate) sourceWeek else ownWeek
                    val inactive = weekNumberKnown && !course.isActiveInWeek(week)
                    if (inactive && !showEveryCourse) continue
                    if (movedAwayIds != null && course.id in movedAwayIds) continue
                    val placement = coursePlacement(course, slots, columnIndex, slotOfNode) ?: continue
                    add(Resolved(
                        course, placement, week,
                        temporarilyCancelled = hasCancellations && isCourseTemporarilyCancelled(date, course, dayOverrides),
                        onHoliday = day.isHoliday,
                        inactive = inactive || day.isHoliday,
                    ))
                }
                if (!hasMoves) continue
                val movedIn = coursesMovedToWithOrigin(
                    date, dayOverrides,
                    courseById = coursesById::get,
                    isOriginallyActive = { course, from ->
                        val fromWeek = computeWeekNumberForDate(termStart, from)
                        fromWeek == null || course.isActiveInWeek(fromWeek)
                    },
                )
                for ((course, source) in movedIn) {
                    val placement = coursePlacement(course, slots, columnIndex, slotOfNode) ?: continue
                    add(Resolved(
                        course, placement, computeWeekNumberForDate(termStart, source) ?: weekIndex,
                        temporarilyCancelled = hasCancellations && isCourseTemporarilyCancelled(date, course, dayOverrides),
                        forceActive = true,
                    ))
                }
            }
        }
    } else {
        displayCourses.mapNotNull { course ->
            val inactive = weekNumberKnown && !course.isActiveInWeek(weekIndex)
            if (inactive && !showEveryCourse) return@mapNotNull null
            val columnIndex = visibleColumns[course.time.dayOfWeek] ?: return@mapNotNull null
            val placement = coursePlacement(course, slots, columnIndex, slotOfNode) ?: return@mapNotNull null
            Resolved(course, placement, weekIndex, temporarilyCancelled = false, inactive = inactive)
        }
    }
    val grouped = resolved.groupBy { it.placement.dayIndex to it.placement.rowIndex }
    val order = compareBy<Resolved>(
        { it.inactive }, { !it.forceActive }, { it.course.time.startNode }, { it.course.time.endNode },
        { it.course.title }, { it.course.id },
    )
    val entries = ArrayList<CourseRenderEntry>(resolved.size)
    for (list in grouped.values) {
        val ordered = if (list.size == 1) list else list.sortedWith(order).distinctBy { it.course.id }
        for (entry in ordered) {
            entries += CourseRenderEntry(
                course = entry.course,
                placement = entry.placement,
                inactive = entry.inactive,
                temporarilyCancelled = entry.temporarilyCancelled,
                onHoliday = entry.onHoliday,
                sourceWeekIndex = entry.sourceWeekIndex,
                movedIn = entry.forceActive,
            )
        }
    }
    return entries
}

internal fun shortWeekdayRes(dayOfWeek: DayOfWeek): Int = when (dayOfWeek) {
    DayOfWeek.MONDAY -> R.string.schedule_weekday_short_monday
    DayOfWeek.TUESDAY -> R.string.schedule_weekday_short_tuesday
    DayOfWeek.WEDNESDAY -> R.string.schedule_weekday_short_wednesday
    DayOfWeek.THURSDAY -> R.string.schedule_weekday_short_thursday
    DayOfWeek.FRIDAY -> R.string.schedule_weekday_short_friday
    DayOfWeek.SATURDAY -> R.string.schedule_weekday_short_saturday
    DayOfWeek.SUNDAY -> R.string.schedule_weekday_short_sunday
}

/**
 * Scale period-column width with labels and fonts, capped at 18 percent of available width. The label
 * text shrinks to fit, so the column stays slim and leaves the room to the courses.
 */
@Composable
private fun timeColumnWidth(availableWidth: Dp, headerTextSizeSp: Int, labelChars: Float, customWidthDp: Int = 0): Dp {
    // A width chosen in settings wins over the automatic one, never taking more than 40 percent of the screen.
    if (customWidthDp > 0) return customWidthDp.dp.coerceAtMost(availableWidth * 0.4f)
    val base = when {
        availableWidth < 360.dp -> 28.dp
        availableWidth < 420.dp -> 30.dp
        else -> 32.dp
    }
    val labelWidth =
        (headerTextSizeSp * labelChars * TIME_COLUMN_CHAR_WIDTH_FACTOR).dp + TIME_COLUMN_PADDING
    val scale = LocalDensity.current.fontScale.coerceIn(1f, 1.8f)
    return (maxOf(base, labelWidth) * scale).coerceAtMost(availableWidth * 0.18f)
}

private const val TIME_COLUMN_CHAR_WIDTH_FACTOR = 0.72f
private val TIME_COLUMN_PADDING = 2.dp

internal data class PendingCourseDrag(
    val courseId: String,
    val courseTitle: String,
    val time: CourseTimeSlot,
    val kind: Kind,
) {
    enum class Kind { Move, Resize }
}

private fun courseTitleOf(state: ScheduleUiState, courseId: String): String =
    state.manualCourses.firstOrNull { it.id == courseId }?.title.orEmpty()

@Composable
private fun CourseDragConfirmDialog(
    pending: PendingCourseDrag,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    AppAlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Rounded.OpenWith, contentDescription = null, modifier = Modifier.size(22.dp)) },
        title = { Text(stringResource(R.string.schedule_drag_confirm_title)) },
        text = {
            Text(
                when (pending.kind) {
                    PendingCourseDrag.Kind.Move -> stringResource(
                        R.string.schedule_drag_confirm_move,
                        pending.courseTitle,
                        stringResource(weekdayNameRes(pending.time.dayOfWeek)),
                        pending.time.startNode,
                        pending.time.endNode,
                    )

                    PendingCourseDrag.Kind.Resize -> stringResource(
                        R.string.schedule_drag_confirm_resize,
                        pending.courseTitle,
                        pending.time.startNode,
                        pending.time.endNode,
                    )
                },
            )
        },
        confirmButton = {
            AppDialogPrimaryButton(onClick = onConfirm) {
                Text(stringResource(R.string.schedule_drag_confirm_apply))
            }
        },
        dismissButton = {
            AppDialogSecondaryButton(onClick = onDismiss) {
                Text(stringResource(R.string.schedule_drag_confirm_cancel))
            }
        },
    )
}

@Composable
private fun LiveTodayOverview(
    snapshot: Lazy<TodayScheduleSnapshot>,
    zone: java.time.ZoneId,
    content: @Composable (TodayOverviewState) -> Unit,
) {
    val now by remember(zone) {
        kotlinx.coroutines.flow.flow {
            while (true) {
                val current = BeijingTime.nowDateTimeIn(zone)
                emit(current)
                kotlinx.coroutines.delay(millisToNextMinute(current))
            }
        }
    }.collectAsStateWithLifecycle(initialValue = BeijingTime.nowDateTimeIn(zone))
    content(remember(snapshot, now) { snapshot.value.at(now) })
}

@Composable
private fun TabletScheduleSidePane(
    modifier: Modifier = Modifier,
    todayOverview: TodayOverviewState,
    scheduleDisplay: ScheduleDisplayPreferences,
    memos: List<MemoNote>,
    onOpenCourse: (CourseItem) -> Unit,
    onOpenTodaySheet: () -> Unit,
    onToggleMemo: (MemoNote) -> Unit,
) {
    val scrollState = rememberScrollState()
    Column(
        modifier = modifier
            .verticalScroll(scrollState)
            .padding(horizontal = 8.dp, vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        TodayOverviewCard(
            state = todayOverview,
            display = scheduleDisplay,
            onClick = onOpenTodaySheet,
            modifier = Modifier.fillMaxWidth(),
        )

        Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Schedule,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp),
                    )
                    Text(
                        text = stringResource(R.string.schedule_today_details),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Spacer(Modifier.weight(1f))
                    Text(
                        text = stringResource(R.string.schedule_today_count, todayOverview.total, todayOverview.remaining),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                if (todayOverview.courses.isEmpty()) {
                    Text(
                        text = if (todayOverview.holiday) stringResource(R.string.schedule_today_rest) else stringResource(R.string.schedule_today_empty),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 4.dp),
                    )
                } else {
                    todayOverview.courses.forEach { occurrence ->
                        val status = todayOverview.statusOf(occurrence)
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = when (status) {
                                TodayItemStatus.Current -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f)
                                TodayItemStatus.Done -> MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.6f)
                                else -> MaterialTheme.colorScheme.surface
                            },
                            onClick = { onOpenCourse(occurrence.course) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = occurrence.course.title,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        color = if (status == TodayItemStatus.Done) {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        } else {
                                            MaterialTheme.colorScheme.onSurface
                                        },
                                    )
                                    val loc = occurrence.course.location.trim()
                                    val start = occurrence.start
                                    val end = occurrence.end
                                    val timeStr = if (occurrence.hasTime && start != null && end != null) {
                                        "${clockText(start)}-${clockText(end)}"
                                    } else ""
                                    val sub = listOf(timeStr, loc).filter { it.isNotBlank() }.joinToString("  ")
                                    if (sub.isNotBlank()) {
                                        Text(
                                            text = sub,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                                val statusText = when (status) {
                                    TodayItemStatus.Current -> stringResource(R.string.schedule_today_current)
                                    TodayItemStatus.Done -> stringResource(R.string.schedule_today_finished)
                                    TodayItemStatus.Pending -> stringResource(R.string.schedule_today_next)
                                    TodayItemStatus.Unknown -> ""
                                }
                                if (statusText.isNotBlank()) {
                                    Surface(
                                        shape = RoundedCornerShape(6.dp),
                                        color = when (status) {
                                            TodayItemStatus.Current -> MaterialTheme.colorScheme.primary
                                            TodayItemStatus.Done -> MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                                            else -> MaterialTheme.colorScheme.secondaryContainer
                                        },
                                    ) {
                                        Text(
                                            text = statusText,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = when (status) {
                                                TodayItemStatus.Current -> MaterialTheme.colorScheme.onPrimary
                                                TodayItemStatus.Done -> MaterialTheme.colorScheme.onSurfaceVariant
                                                else -> MaterialTheme.colorScheme.onSecondaryContainer
                                            },
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        val openMemos = remember(memos) { memos.filter { !it.completed } }
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.EventNote,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp),
                    )
                    Text(
                        text = stringResource(R.string.memo_stat_todo),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Spacer(Modifier.weight(1f))
                    Text(
                        text = "${openMemos.size}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                if (openMemos.isEmpty()) {
                    Text(
                        text = stringResource(R.string.memo_empty_filter),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 4.dp),
                    )
                } else {
                    openMemos.take(8).forEach { memo ->
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surface,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp),
                            onClick = { onToggleMemo(memo) },
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                androidx.compose.material3.IconButton(
                                    onClick = { onToggleMemo(memo) },
                                    modifier = Modifier.size(48.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.CheckCircle,
                                        contentDescription = stringResource(R.string.memo_mark_done),
                                        tint = MaterialTheme.colorScheme.outlineVariant,
                                        modifier = Modifier.size(24.dp),
                                    )
                                }
                                Spacer(Modifier.width(4.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = memo.title.ifBlank { memo.body.lineSequence().firstOrNull().orEmpty() }.ifBlank { stringResource(R.string.memo_untitled) },
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                    val subText = if (memo.courseTitle.isNotBlank()) memo.courseTitle else memo.dueAt?.take(10).orEmpty()
                                    if (subText.isNotBlank()) {
                                        Text(
                                            text = subText,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
