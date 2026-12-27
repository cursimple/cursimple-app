package com.x500x.cursimple.feature.schedule

import com.x500x.cursimple.feature.plugin.ui.AppOutlinedTextField
import com.x500x.cursimple.core.data.ScheduleCardStylePreferences
import com.x500x.cursimple.core.kernel.model.DEFAULT_TERM_WEEK_COUNT
import com.x500x.cursimple.feature.plugin.ui.AppOutlinedButton
import android.content.Context
import android.widget.Toast
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import com.x500x.cursimple.feature.plugin.ui.AppMotion
import com.x500x.cursimple.feature.plugin.ui.AppMotion.sharedAxisX
import com.x500x.cursimple.feature.plugin.ui.pressFeedback
import com.x500x.cursimple.feature.plugin.ui.rememberAppHaptics
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material3.TextButton
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.luminance
import com.x500x.cursimple.feature.schedule.theme.CoursePaletteEntry
import androidx.compose.ui.input.pointer.pointerInput
import com.x500x.cursimple.feature.plugin.ui.AppAtomicText
import androidx.compose.foundation.border
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccessTime
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.NotificationsOff
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.School
import androidx.compose.material.icons.rounded.Source
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.SettingsBackupRestore
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import com.x500x.cursimple.feature.plugin.ui.AppCircleIconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.selection.selectable
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.x500x.cursimple.core.data.note.COURSE_NOTE_MAX_LENGTH
import com.x500x.cursimple.core.data.note.CourseNoteInput
import com.x500x.cursimple.core.data.note.courseNoteLength
import com.x500x.cursimple.core.data.note.validateCourseNote
import com.x500x.cursimple.core.kernel.model.CourseDetailField
import com.x500x.cursimple.core.data.widget.courseSlotLabelText
import com.x500x.cursimple.core.kernel.model.ClassSlotTime
import com.x500x.cursimple.core.kernel.model.CourseCategory
import com.x500x.cursimple.core.kernel.model.CourseItem
import com.x500x.cursimple.core.kernel.model.ExamCountdown
import com.x500x.cursimple.core.kernel.model.locationForWeek
import com.x500x.cursimple.core.kernel.model.teacherForWeek
import com.x500x.cursimple.core.kernel.model.titleForWeek
import com.x500x.cursimple.core.kernel.model.TermTimingProfile
import com.x500x.cursimple.core.kernel.model.typedClock
import com.x500x.cursimple.core.kernel.model.examCountdownOrNull
import com.x500x.cursimple.feature.schedule.time.LocalAppZone
import com.x500x.cursimple.feature.schedule.time.today
import java.time.LocalDate
import androidx.compose.foundation.layout.FlowRowScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.material.icons.automirrored.rounded.StickyNote2
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Checklist
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import com.x500x.cursimple.feature.plugin.ui.AppAlertDialog
import com.x500x.cursimple.feature.plugin.ui.AppDialogPrimaryButton
import com.x500x.cursimple.feature.plugin.ui.AppDialogSecondaryButton


@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CourseDetailDialog(
    courses: List<CourseItem>,
    timingProfile: TermTimingProfile?,
    visibleWeekNumber: Int?,
    /** Use the current-week label only when the viewed week is actually current. */
    currentWeekNumber: Int? = null,
    isManual: (CourseItem) -> Boolean,
    /** Plugin or school display name for imported courses. */
    sourceName: String? = null,
    /** Distinguishes dedicated plugin import from general portal or external import. */
    importOrigin: ScheduleImportOrigin? = null,
    examReminderEnabled: Boolean = false,
    mutedExamCourseIds: Set<String> = emptySet(),
    targetDate: LocalDate? = null,
    dayIsHoliday: Boolean = false,
    isMovedIn: (CourseItem) -> Boolean = { false },
    isTemporarilyCancelled: (CourseItem) -> Boolean = { false },
    noteTextOf: (CourseItem) -> String = { "" },
    sessionNoteTextOf: ((CourseItem) -> String)? = null,
    noteMaxLength: Int = COURSE_NOTE_MAX_LENGTH,
    isPluginOverride: (CourseItem) -> Boolean = { false },
    existingCourses: List<CourseItem> = emptyList(),
    maxNodeCount: Int = 12,
    maxWeekCount: Int = DEFAULT_TERM_WEEK_COUNT,
    sessionWeekCount: Int = maxWeekCount,
    termStartDate: LocalDate? = null,
    temporaryScheduleOverrides: List<com.x500x.cursimple.core.kernel.model.TemporaryScheduleOverride> = emptyList(),
    holidayCalendar: com.x500x.cursimple.core.kernel.model.HolidayCalendarSettings = com.x500x.cursimple.core.kernel.model.HolidayCalendarSettings.NONE,
    countHolidays: Boolean = true,
    courseEndWarningMode: com.x500x.cursimple.core.kernel.model.CourseEndWarningMode = com.x500x.cursimple.core.kernel.model.CourseEndWarningMode.Off,
    onSaveNote: (CourseItem, String) -> Unit = { _, _ -> },
    onSaveSessionNote: ((CourseItem, LocalDate, String) -> Unit)? = null,
    onSaveCourse: (CourseItem) -> Unit = {},
    sourceWeekOf: (CourseItem) -> Int? = { visibleWeekNumber },
    onRestorePluginCourse: (CourseItem) -> Unit = {},
    onDismiss: () -> Unit,
    onTemporaryCancel: (CourseItem) -> Unit = {},
    onRestoreTemporaryCancel: (CourseItem) -> Unit = {},
    onSetReminder: (CourseItem) -> Unit,
    hasCancellableReminder: (CourseItem) -> Boolean = { false },
    onCancelReminder: (CourseItem) -> Unit = {},
    onMuteExamReminder: (CourseItem) -> Unit = {},
    onRestoreExamReminder: (CourseItem) -> Unit = {},
    onDelete: (CourseItem) -> Unit,
    onDeleteCurrent: ((CourseItem) -> Unit)? = null,
    canDeleteCurrent: (CourseItem) -> Boolean = { onDeleteCurrent != null },
    readOnly: Boolean = false,
    scheduleCardStyle: ScheduleCardStylePreferences = ScheduleCardStylePreferences(),
    onSetCustomCourseColor: (String, Long?) -> Unit = { _, _ -> },
    /** All notes; the ones in this course's notebook are shown as its homework and to-dos. */
    memos: List<com.x500x.cursimple.core.kernel.model.MemoNote> = emptyList(),
    onSaveMemo: (com.x500x.cursimple.core.kernel.model.MemoNote) -> Unit = {},
    attendance: com.x500x.cursimple.core.data.attendance.AttendanceData = com.x500x.cursimple.core.data.attendance.AttendanceData(),
    onMarkAttendance: (String, String, com.x500x.cursimple.core.data.attendance.AttendanceStatus?) -> Unit = { _, _, _ -> },
    onSetAbsenceAllowance: (String, Int?) -> Unit = { _, _ -> },
    showPersonalSections: Boolean = true,
    onSaveCourses: (List<CourseItem>) -> Unit = { it.forEach(onSaveCourse) },
    onSaveCoursesResult: (List<CourseItem>, (Boolean) -> Unit) -> Unit = { updates, done ->
        onSaveCourses(updates)
        done(true)
    },
) {
    if (courses.isEmpty()) return
    // Reset selection when course IDs change so an old index cannot select another cell's course.
    val courseIdsKey = remember(courses) { courses.joinToString("|") { it.id } }
    var selectedIndex by rememberSaveable(courseIdsKey) { mutableIntStateOf(0) }
    var slideForward by remember(courseIdsKey) { mutableStateOf(true) }
    val course = courses[selectedIndex.coerceIn(0, courses.size - 1)]
    val context = LocalContext.current
    val motionEnabled = AppMotion.isMotionEnabled(context)
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val density = LocalDensity.current
    val haptics = rememberAppHaptics()
    val progress = remember(course, targetDate, existingCourses, termStartDate, sessionWeekCount,
        temporaryScheduleOverrides, holidayCalendar, countHolidays) {
        targetDate?.let { date -> courseSessionProgress(course, date, existingCourses.ifEmpty { listOf(course) },
            termStartDate, sessionWeekCount, temporaryScheduleOverrides, holidayCalendar, countHolidays) }
    }
    val progressEmphasis = courseSessionEmphasis(progress)
    val sourceWeekNumber = sourceWeekOf(course)
    val movedIn = isMovedIn(course)
    var pendingEdit by remember(course.id) { mutableStateOf<CourseEditOptions?>(null) }
    var editTarget by remember(course.id) { mutableStateOf<CourseEditTarget?>(null) }
    val editing = editTarget != null
    // The inline editor's buttons live in a pinned bar, so saving never needs a scroll to the end.
    var editActions by remember(editTarget) { mutableStateOf<CourseEditActions?>(null) }
    var confirmRestore by remember(course.id) { mutableStateOf(false) }
    var deleteChoiceOpen by remember(course.id) { mutableStateOf(false) }
    var deleteScope by remember(course.id) { mutableStateOf<CourseDeleteScope?>(null) }
    var showColorPicker by remember(course.id) { mutableStateOf(false) }
    val accents = com.x500x.cursimple.feature.schedule.theme.LocalScheduleAccents.current
    val customColor = customCourseColor(course, scheduleCardStyle)
    val palette = remember(course.title, course.category, accents, customColor, course.colorEndArgb) {
        courseColor(course.title, accents.coursePalette, customColor, course.colorEndArgb)
    }
    val targetHeaderContainer = if (course.category == CourseCategory.Exam) {
        MaterialTheme.colorScheme.errorContainer
    } else {
        palette.container
    }
    val targetHeaderContent = if (course.category == CourseCategory.Exam) {
        MaterialTheme.colorScheme.onErrorContainer
    } else {
        palette.onContainer
    }
    val headerColorSpec = if (motionEnabled) tween<Color>(240, easing = AppMotion.EmphasizedDecelerate) else snap()
    val headerContainer by animateColorAsState(targetHeaderContainer, headerColorSpec, label = "detail_header_container")
    val headerContent by animateColorAsState(targetHeaderContent, headerColorSpec, label = "detail_header_content")
    val isThisWeek = sourceWeekNumber?.let { course.isActiveInWeek(it) }
    val manual = isManual(course)
    val pluginOverride = manual && isPluginOverride(course)
    val weekday = if (course.time.dayOfWeek in 1..7) {
        stringResource(scheduleWeekdayFullRes(course.time.dayOfWeek))
    } else {
        "?"
    }
    // Prefer the timetable's timing-slot name, otherwise use period numbers.
    val slotName = remember(course.time, timingProfile, context) {
        context.courseSlotLabelText(timingProfile, course.time.startNode, course.time.endNode)
    }
    val nodeRange = slotName ?: schedulePeriodText(course.time.startNode, course.time.endNode)
    val classTime = remember(course, timingProfile) { resolveClassTime(course, timingProfile) }
    val classTimeText = remember(classTime, context) { context.classTimeText(classTime) }
    val detailTimeText = remember(course, weekday, nodeRange, classTime, classTimeText) {
        when {
            course.typedClock() != null -> "$weekday $classTimeText"
            classTime is ClassTimeInfo.Range -> "$weekday $nodeRange $classTimeText"
            else -> "$weekday $nodeRange"
        }
    }
    val regularWeeksText = remember(course.weeks, context) {
        context.weeksDetailText(describeWeeksDetail(course.weeks))
    }
    val weeksText = if (movedIn && sourceWeekNumber != null) {
        stringResource(R.string.schedule_course_detail_moved_weeks, sourceWeekNumber, regularWeeksText)
    } else regularWeeksText
    val today = LocalAppZone.current.today()
    val examCountdown = remember(course, targetDate, today) {
        if (course.category == CourseCategory.Exam && targetDate != null) {
            examCountdownOrNull(course, targetDate, today)
        } else {
            null
        }
    }
    val sourceTerm = remember(course.details) {
        course.details.firstOrNull { it.label in setOf("来源学期", "Source Term", "來源學期") }?.value
    }

    pendingEdit?.let { options ->
        CourseEditScopeDialog(
            options = options,
            onChoose = { editTarget = it; pendingEdit = null },
            onDismiss = { pendingEdit = null },
        )
    }

    if (!readOnly && confirmRestore) {
        AppAlertDialog(
            onDismissRequest = { confirmRestore = false },
            icon = { Icon(Icons.Rounded.Restore, contentDescription = null, modifier = Modifier.size(22.dp)) },
            title = { Text(stringResource(R.string.schedule_course_detail_restore_plugin_title)) },
            text = { Text(stringResource(R.string.schedule_course_detail_restore_plugin_body, course.title)) },
            confirmButton = {
                AppDialogPrimaryButton(onClick = {
                    confirmRestore = false
                    onRestorePluginCourse(course)
                }) { Text(stringResource(R.string.schedule_action_restore_plugin)) }
            },
            dismissButton = {
                AppDialogSecondaryButton(onClick = { confirmRestore = false }) {
                    Text(stringResource(R.string.schedule_action_cancel))
                }
            },
        )
    }

    val entrance = remember(motionEnabled) { Animatable(if (motionEnabled) 0f else 1f) }
    LaunchedEffect(motionEnabled) {
        if (motionEnabled) {
            entrance.snapTo(0f)
            entrance.animateTo(1f, tween(250, easing = AppMotion.EmphasizedDecelerate))
        } else {
            entrance.snapTo(1f)
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        // Centered card like the original dialog; safeDrawing includes the keyboard, so the card moves up with it.
        BoxWithConstraints(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).padding(16.dp), contentAlignment = Alignment.Center) {
            Box(Modifier.matchParentSize().clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onDismiss))
            Surface(
                // Wrap short content instead of always filling a fixed height.
                modifier = Modifier.widthIn(max = 560.dp).fillMaxWidth().heightIn(max = minOf(maxHeight, 640.dp))
                    .graphicsLayer {
                        val p = entrance.value
                        alpha = p
                        val scale = 0.94f + 0.06f * p
                        scaleX = scale
                        scaleY = scale
                        translationY = with(density) { 18.dp.toPx() } * (1f - p)
                    }
                    .animateContentSize(AppMotion.contentSizeSpec(motionEnabled))
                    .pointerInput(Unit) { detectTapGestures {} }
                    // Same-slot courses can be flipped with a horizontal swipe as well as the arrows.
                    .pointerInput(courses.size, editing) {
                        if (courses.size <= 1) return@pointerInput
                        val threshold = 56.dp.toPx()
                        var travelled = 0f
                        detectHorizontalDragGestures(
                            onDragStart = { travelled = 0f },
                            onDragCancel = { travelled = 0f },
                            onHorizontalDrag = { change, delta ->
                                // Editing a form scrolls horizontally nothing; keep the gesture for the form.
                                if (!editing) {
                                    travelled += delta
                                    change.consume()
                                }
                            },
                            onDragEnd = {
                                if (!editing && kotlin.math.abs(travelled) >= threshold) {
                                    val forward = travelled < 0
                                    slideForward = forward
                                    haptics.tick()
                                    selectedIndex = if (forward) {
                                        (selectedIndex + 1) % courses.size
                                    } else {
                                        (selectedIndex - 1 + courses.size) % courses.size
                                    }
                                }
                                travelled = 0f
                            },
                        )
                    }
                    .testTag("course-detail-card"),
                shape = RoundedCornerShape(28.dp),
                color = MaterialTheme.colorScheme.background,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)),
                shadowElevation = 20.dp,
                tonalElevation = 0.dp,
            ) {
                Column(Modifier.fillMaxWidth()) {
                    val chipSurface = MaterialTheme.colorScheme.surface.copy(alpha = 0.68f)
                    Column(Modifier.fillMaxWidth().background(headerContainer)) {
                        Column(
                            modifier = Modifier.padding(start = 16.dp, end = 12.dp, top = 10.dp, bottom = 14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                if (courses.size > 1) {
                                    AppCircleIconButton(
                                        onClick = {
                                            haptics.tick()
                                            slideForward = false
                                            selectedIndex = (selectedIndex - 1 + courses.size) % courses.size
                                            editTarget = null
                                        },
                                        size = 40.dp, containerColor = headerContent, borderColor = Color.Transparent, contentColor = headerContainer,
                                    ) {
                                        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, stringResource(R.string.schedule_same_slot_prev), modifier = Modifier.size(24.dp))
                                    }
                                    AppCircleIconButton(
                                        onClick = {
                                            haptics.tick()
                                            slideForward = true
                                            selectedIndex = (selectedIndex + 1) % courses.size
                                            editTarget = null
                                        },
                                        size = 40.dp, containerColor = headerContent, borderColor = Color.Transparent, contentColor = headerContainer,
                                    ) {
                                        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, stringResource(R.string.schedule_same_slot_next), modifier = Modifier.size(24.dp))
                                    }
                                    // Count and position on two lines so neither is shrunk or cut on a narrow screen.
                                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        AppAtomicText(
                                            text = stringResource(R.string.schedule_course_detail_same_slot, courses.size).trimEnd('：', ':', ' '),
                                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                            color = headerContent,
                                        )
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        ) {
                                            AppAtomicText(
                                                text = stringResource(R.string.schedule_same_slot_position, selectedIndex.coerceIn(0, courses.size - 1) + 1, courses.size),
                                                style = MaterialTheme.typography.labelMedium,
                                                color = headerContent,
                                            )
                                            if (courses.size <= 6) {
                                                Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                                                    val activeDotIndex = selectedIndex.coerceIn(0, courses.size - 1)
                                                    repeat(courses.size) { dotIdx ->
                                                        val activeDot = dotIdx == activeDotIndex
                                                        val dotWidth by animateDpAsState(
                                                            targetValue = if (activeDot) 14.dp else 5.dp,
                                                            animationSpec = if (motionEnabled) tween(220, easing = AppMotion.EmphasizedDecelerate) else snap(),
                                                            label = "same_slot_dot_width",
                                                        )
                                                        Box(
                                                            Modifier
                                                                .size(width = dotWidth, height = 5.dp)
                                                                .clip(CircleShape)
                                                                .background(headerContent.copy(alpha = if (activeDot) 0.92f else 0.35f)),
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                } else {
                                    CourseTitle(course.titleForWeek(sourceWeekNumber), headerContent, Modifier.weight(1f).padding(vertical = 4.dp))
                                }
                                AppCircleIconButton(
                                    onClick = { haptics.click(); onDismiss() },
                                    size = 40.dp, containerColor = chipSurface, borderColor = Color.Transparent, contentColor = headerContent,
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Close,
                                        contentDescription = stringResource(R.string.schedule_action_close),
                                        modifier = Modifier.size(20.dp),
                                    )
                                }
                            }
                            if (courses.size > 1) {
                                CourseTitle(course.titleForWeek(sourceWeekNumber), headerContent, Modifier)
                            }
                            val titleOverridden = sourceWeekNumber != null &&
                                course.titleForWeek(sourceWeekNumber).trim() != course.title.trim()
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(5.dp),
                            ) {
                                StatusChip(
                                    activeInVisibleWeek = isThisWeek,
                                    visibleWeekNumber = visibleWeekNumber,
                                    viewingCurrentWeek = visibleWeekNumber != null &&
                                        visibleWeekNumber == currentWeekNumber,
                                    headerContent = headerContent,
                                    // Whole-day holiday state takes priority over per-course cancellation.
                                    notOccurringLabel = when {
                                        dayIsHoliday && !movedIn -> stringResource(R.string.schedule_status_on_holiday)
                                        targetDate != null && isTemporarilyCancelled(course) ->
                                            stringResource(R.string.schedule_status_cancelled)
                                        else -> null
                                    },
                                )
                                if (progress != null && progress.current != null) {
                                    SessionProgressPill(
                                        label = stringResource(R.string.schedule_course_session_label),
                                        current = progress.current,
                                        total = progress.total,
                                        content = headerContent,
                                        emphasis = progressEmphasis,
                                        modifier = Modifier.testTag("course-session-progress"),
                                    )
                                    if (progressEmphasis != SessionProgressEmphasis.Normal) {
                                        val isFinal = progressEmphasis == SessionProgressEmphasis.FinalSession
                                        HeaderPill(
                                            text = stringResource(
                                                if (isFinal) R.string.schedule_course_session_final
                                                else R.string.schedule_course_session_second_to_last,
                                            ),
                                            content = if (isFinal) MaterialTheme.colorScheme.onError else MaterialTheme.colorScheme.onTertiary,
                                            containerOverride = if (isFinal) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.tertiary,
                                            modifier = Modifier.testTag("course-session-countdown"),
                                        )
                                    }
                                } else {
                                    HeaderPill(
                                        text = if (progress == null) {
                                            stringResource(R.string.schedule_course_session_needs_start)
                                        } else {
                                            stringResource(R.string.schedule_course_session_not_scheduled, progress.total)
                                        },
                                        content = headerContent,
                                        modifier = Modifier.testTag("course-session-progress"),
                                    )
                                }
                                val endWarning = if (courseEndWarningMode != com.x500x.cursimple.core.kernel.model.CourseEndWarningMode.Off) {
                                    com.x500x.cursimple.core.kernel.model.courseEndWarning(visibleWeekNumber, course.weeks, courseEndWarningMode)
                                } else {
                                    com.x500x.cursimple.core.kernel.model.CourseEndWarning.None
                                }
                                if (endWarning != com.x500x.cursimple.core.kernel.model.CourseEndWarning.None) {
                                    val final = endWarning == com.x500x.cursimple.core.kernel.model.CourseEndWarning.FinalWeek
                                    HeaderPill(
                                        text = stringResource(
                                            if (final) R.string.schedule_course_end_final else R.string.schedule_course_end_near,
                                        ),
                                        content = if (final) MaterialTheme.colorScheme.onError else MaterialTheme.colorScheme.onTertiary,
                                        containerOverride = if (final) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.tertiary,
                                        modifier = Modifier.testTag("course-end-warning"),
                                    )
                                }
                                if (titleOverridden) {
                                    HeaderPill(
                                        text = stringResource(R.string.schedule_course_override_badge) + "，" +
                                            stringResource(R.string.schedule_course_override_default, course.title),
                                        content = headerContent,
                                    )
                                }
                                if (sourceTerm != null) {
                                    HeaderPill(text = sourceTerm, content = headerContent, icon = Icons.Rounded.School)
                                }
                            }
                        }
                    }

                    Column(
                        // fill = false lets short details wrap instead of stretching to the height cap.
                        modifier = Modifier.weight(1f, fill = false).fillMaxWidth().verticalScroll(androidx.compose.runtime.key(course.id) { rememberScrollState() })
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        if (courses.size > 1) {
                            val otherCourse = courses.firstOrNull { it.id != course.id }
                            val overlappingWeeks = remember(course.weeks, otherCourse?.weeks) {
                                if (otherCourse == null) emptySet()
                                else course.weeks.toSet().intersect(otherCourse.weeks.toSet())
                            }
                            if (overlappingWeeks.isNotEmpty() && !readOnly) {
                                Surface(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("course-conflict-resolution-card"),
                                    shape = RoundedCornerShape(14.dp),
                                    color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.55f),
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.tertiary.copy(alpha = 0.35f)),
                                ) {
                                    Column(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.SwapHoriz,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.onTertiaryContainer,
                                                modifier = Modifier.size(16.dp),
                                            )
                                            Text(
                                                text = stringResource(R.string.schedule_conflict_resolve_title),
                                                style = MaterialTheme.typography.labelMedium,
                                                fontWeight = FontWeight.SemiBold,
                                                color = MaterialTheme.colorScheme.onTertiaryContainer,
                                            )
                                        }
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        ) {
                                            AppOutlinedButton(
                                                onClick = {
                                                    val oddCourse = course.copy(weeks = course.weeks.filter { it % 2 != 0 })
                                                    val evenCourse = otherCourse!!.copy(weeks = otherCourse.weeks.filter { it % 2 == 0 })
                                                    onSaveCourses(listOf(oddCourse, evenCourse))
                                                },
                                                modifier = Modifier.weight(1f).testTag("course-conflict-odd-even"),
                                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                            ) {
                                                // May wrap to two lines on a narrow screen or a large font instead of being cut.
                                                Text(
                                                    text = stringResource(R.string.schedule_conflict_odd_even_split),
                                                    style = MaterialTheme.typography.labelSmall,
                                                    textAlign = TextAlign.Center,
                                                    maxLines = 2,
                                                )
                                            }
                                            AppOutlinedButton(
                                                onClick = {
                                                    val all = (course.weeks + otherCourse!!.weeks).sorted()
                                                    val mid = if (all.isNotEmpty()) (all.first() + all.last()) / 2 else 8
                                                    val firstHalfCourse = course.copy(weeks = course.weeks.filter { it <= mid })
                                                    val secondHalfCourse = otherCourse.copy(weeks = otherCourse.weeks.filter { it > mid })
                                                    onSaveCourses(listOf(firstHalfCourse, secondHalfCourse))
                                                },
                                                modifier = Modifier.weight(1f).testTag("course-conflict-half-term"),
                                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                            ) {
                                                // May wrap to two lines on a narrow screen or a large font instead of being cut.
                                                Text(
                                                    text = stringResource(R.string.schedule_conflict_half_term_split),
                                                    style = MaterialTheme.typography.labelSmall,
                                                    textAlign = TextAlign.Center,
                                                    maxLines = 2,
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                        AnimatedContent(
                            targetState = editTarget.takeUnless { readOnly },
                            transitionSpec = {
                                if (!motionEnabled) ContentTransform(EnterTransition.None, ExitTransition.None)
                                else fadeIn(tween(200, easing = AppMotion.EmphasizedDecelerate)) togetherWith
                                    fadeOut(tween(130, easing = AppMotion.EmphasizedAccelerate))
                            },
                            label = "course-detail-mode",
                        ) { target ->
                            if (target != null) {
                                val cleanSource = sourceName?.trim()?.takeIf { it.isNotEmpty() }
                                val originKind = resolveCourseDetailSourceKind(
                                    manual = false,
                                    pluginOverride = false,
                                    aiRecognized = course.aiRecognized,
                                    importOrigin = importOrigin,
                                    sourceName = sourceName,
                                )
                                val pluginNamedText = cleanSource?.let { stringResource(R.string.schedule_source_plugin_named, it) }
                                val genericNamedText = cleanSource?.let { stringResource(R.string.schedule_source_generic_named, it) }
                                val originLabel = resolveCourseDetailSourceLabel(
                                    kind = originKind,
                                    sourceName = sourceName,
                                    aiLabel = stringResource(R.string.schedule_library_source_ai),
                                    manualLabel = stringResource(R.string.schedule_source_manual),
                                    editedLabel = stringResource(R.string.schedule_source_plugin_edited),
                                    pluginLabel = stringResource(R.string.schedule_source_plugin),
                                    pluginNamedLabel = { pluginNamedText ?: it },
                                    genericLabel = stringResource(R.string.schedule_source_generic),
                                    genericNamedLabel = { genericNamedText ?: it },
                                )
                                CourseEditSection(
                                    course = target.initial,
                                    editMode = target.mode,
                                    editHint = target.hint(),
                                    existingCourses = remember(existingCourses, course.id) {
                                        existingCourses.filterNot { it.id == course.id }
                                    },
                                    maxNodeCount = maxNodeCount,
                                    maxWeekCount = maxWeekCount,
                                    slotTimes = timingProfile?.slotTimes.orEmpty(),
                                    convertsToManual = !manual,
                                    originBadgeText = originLabel,
                                    sourceWeekNumber = sourceWeekNumber.takeIf {
                                        target.mode == CourseEditMode.Slot && !target.initial.hasWeekOverride(it)
                                    },
                                    viewingCurrentWeek = visibleWeekNumber != null && visibleWeekNumber == currentWeekNumber,
                                    onCancel = { editTarget = null },
                                    actionsHost = { editActions = it },
                                    onSave = {
                                        haptics.confirm()
                                        val updates = target.save(it)
                                        onSaveCoursesResult(updates) { ok ->
                                            if (ok) {
                                                if (target.mode != CourseEditMode.Weeks) {
                                                    clearEditedLegacyColors(updates, existingCourses, scheduleCardStyle.customCourseColors, onSetCustomCourseColor)
                                                }
                                                editTarget = null
                                            }
                                        }
                                    },
                                )
                            } else {
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    AnimatedContent(
                                        targetState = CourseFactsSnapshot(course, detailTimeText, weeksText, examCountdown, sourceWeekNumber, manual, pluginOverride),
                                        contentKey = { it.course.id to it.sourceWeek },
                                        transitionSpec = { sharedAxisX(slideForward, motionEnabled, rtl) },
                                        modifier = Modifier.fillMaxWidth().clipToBounds(),
                                        label = "course-detail-facts",
                                    ) { shown ->
                                        val loc = shown.course.locationForWeek(shown.sourceWeek)
                                        val teach = shown.course.teacherForWeek(shown.sourceWeek)
                                        val locOverridden = shown.sourceWeek != null && loc.trim() != shown.course.location.trim()
                                        val teachOverridden = shown.sourceWeek != null && teach.trim() != shown.course.teacher.trim()
                                        CourseFactsCard(
                                            classTimeText = shown.time,
                                            weeksText = shown.weeks,
                                            examCountdown = shown.countdown,
                                            location = loc,
                                            locationOverridden = locOverridden,
                                            teacher = teach,
                                            teacherOverridden = teachOverridden,
                                            details = shown.course.details,
                                            manual = shown.manual,
                                            pluginOverride = shown.pluginOverride,
                                            sourceName = sourceName,
                                            importOrigin = importOrigin,
                                            aiRecognized = shown.course.aiRecognized,
                                            isExam = shown.course.category == CourseCategory.Exam,
                                        )
                                    }

                                    if (showPersonalSections) {
                                        val supportsSessionNote = targetDate != null && sessionNoteTextOf != null
                                        CourseNoteSection(
                                            courseKey = "${course.id}|${targetDate ?: ""}",
                                            sessionDate = targetDate.takeIf { supportsSessionNote },
                                            savedSessionNote = if (supportsSessionNote) sessionNoteTextOf.invoke(course) else "",
                                            savedCourseNote = noteTextOf(course),
                                            maxLength = noteMaxLength,
                                            onSaveSession = targetDate?.let { date ->
                                                onSaveSessionNote?.let { save -> { text: String -> save(course, date, text) } }
                                            },
                                            onSaveCourse = { text -> onSaveNote(course, text) },
                                            readOnly = readOnly,
                                        )

                                        CourseTodosSection(
                                            course = course,
                                            todos = remember(memos, course.title) { courseTodosFor(memos, course) },
                                            onSave = onSaveMemo,
                                            classDate = targetDate,
                                            readOnly = readOnly,
                                            today = LocalAppZone.current.today(),
                                        )
                                    }

                                    if (!readOnly && course.category == CourseCategory.Course && !course.reminderOnly) {
                                        val limitToast = stringResource(R.string.attendance_limit_toast)
                                        val toastContext = LocalContext.current
                                        CourseAttendanceSection(
                                            course = course,
                                            sessionDate = targetDate,
                                            today = LocalAppZone.current.today(),
                                            attendance = attendance,
                                            onMark = onMarkAttendance,
                                            onSetAllowance = onSetAbsenceAllowance,
                                            onLimitReached = { Toast.makeText(toastContext, limitToast, Toast.LENGTH_SHORT).show() },
                                        )
                                    }

                                    if (!readOnly && course.category == CourseCategory.Exam) {
                                        ExamReminderMuteRow(
                                            enabled = examReminderEnabled,
                                            muted = course.id in mutedExamCourseIds,
                                            onMute = { onMuteExamReminder(course) },
                                            onRestore = { onRestoreExamReminder(course) },
                                        )
                                    }
                                }
                            }
                        }
                    }
                    if (showColorPicker) {
                        CourseColorSheet(
                            course = course,
                            palette = accents.coursePalette,
                            onChange = { appearance ->
                                val target = timetableEditOptions(
                                    course, existingCourses, sourceWeek = null, colors = scheduleCardStyle.customCourseColors,
                                ).single
                                val updates = target.save(target.initial.copy(
                                    colorArgb = appearance.fill,
                                    colorEndArgb = appearance.fillEnd,
                                    borderArgb = appearance.border,
                                ))
                                onSaveCoursesResult(updates) { ok ->
                                    if (ok) {
                                        clearEditedLegacyColors(updates, existingCourses, scheduleCardStyle.customCourseColors, onSetCustomCourseColor)
                                    }
                                }
                            },
                            onDismiss = { showColorPicker = false },
                        )
                    }
                    if (!readOnly && editing) {
                        editActions?.let { actions ->
                            Box(
                                Modifier
                                    .fillMaxWidth()
                                    .padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 10.dp)
                                    .testTag("course-edit-actions-pinned"),
                            ) {
                                FlowRow(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    AppOutlinedButton(
                                        onClick = actions.onCancel,
                                        shape = CircleShape,
                                        modifier = Modifier.heightIn(min = 48.dp),
                                    ) {
                                        Text(stringResource(R.string.schedule_action_cancel))
                                    }
                                    if (actions.applyWeekLabel != null && actions.onApplyWeek != null) {
                                        AppOutlinedButton(
                                            onClick = actions.onApplyWeek,
                                            shape = CircleShape,
                                            modifier = Modifier.heightIn(min = 48.dp).testTag("course-edit-apply-this-week"),
                                        ) {
                                            Text(actions.applyWeekLabel)
                                        }
                                    }
                                    Button(
                                        onClick = actions.onSave,
                                        enabled = actions.canSave,
                                        shape = CircleShape,
                                        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 8.dp),
                                        modifier = Modifier.heightIn(min = 48.dp).testTag("course-edit-save"),
                                    ) {
                                        Text(stringResource(R.string.schedule_action_save), maxLines = 1, softWrap = false)
                                    }
                                }
                            }
                        }
                    }
                    // The keyboard needs the room more than the actions do (and the note editor has its own Save).
                    if (!readOnly && !editing && !WindowInsets.isImeVisible) {
                        Box(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 10.dp).testTag("course-detail-actions")) {
                            CourseActionBar(
                                temporarilyCancelled = targetDate != null && isTemporarilyCancelled(course),
                                showTemporaryCancel = targetDate != null,
                                showDelete = canRemoveCourseFromSchedule(pluginOverride),
                                showRestorePlugin = pluginOverride,
                                onEdit = {
                                    val options = timetableEditOptions(
                                        course, existingCourses.ifEmpty { courses }, sourceWeekNumber, scheduleCardStyle.customCourseColors,
                                    )
                                    if (options.whole == null) editTarget = options.single else pendingEdit = options
                                },
                                showColor = course.category != CourseCategory.Exam,
                                onColor = { showColorPicker = true },
                                hasReminder = hasCancellableReminder(course),
                                onSetReminder = { onSetReminder(course) },
                                onCancelReminder = { onCancelReminder(course) },
                                onTemporaryCancel = { onTemporaryCancel(course) },
                                onRestoreTemporaryCancel = { onRestoreTemporaryCancel(course) },
                                onDelete = {
                                    if (targetDate != null && canDeleteCurrent(course)) deleteChoiceOpen = true else deleteScope = CourseDeleteScope.All
                                },
                                onRestorePlugin = { confirmRestore = true },
                            )
                        }
                    }
                    // Let the sheet run under the system navigation bar instead of floating above it.
                    Spacer(Modifier.fillMaxWidth().navigationBarsPadding())
                }
            }
        }
        if (deleteChoiceOpen) {
            CourseDeleteChoiceDialog(
                onDismiss = { deleteChoiceOpen = false },
                onSelect = {
                    deleteChoiceOpen = false
                    deleteScope = it
                },
            )
        }
        deleteScope?.let { scope ->
            CourseDeleteConfirmDialog(
                courseTitle = course.title,
                scope = scope,
                onDismiss = { deleteScope = null },
                onConfirm = {
                    deleteScope = null
                    if (scope == CourseDeleteScope.Current) onDeleteCurrent?.invoke(course) else onDelete(course)
                },
            )
        }
    }
}

private data class CourseFactsSnapshot(val course: CourseItem, val time: String, val weeks: String,
    val countdown: ExamCountdown?, val sourceWeek: Int?, val manual: Boolean, val pluginOverride: Boolean)

internal fun applyDraftToTargetWeek(
    baseCourse: CourseItem,
    draftCourse: CourseItem,
    targetWeek: Int,
): CourseItem {
    fun updateMap(
        baseValue: String,
        currentValue: String,
        existingMap: Map<Int, String>,
    ): Map<Int, String> {
        val trimmedCurrent = currentValue.trim()
        val trimmedBase = baseValue.trim()
        return if (trimmedCurrent.isNotBlank() && trimmedCurrent != trimmedBase) {
            existingMap + (targetWeek to trimmedCurrent)
        } else {
            existingMap - targetWeek
        }
    }

    val updatedWeekTitles = updateMap(baseCourse.title, draftCourse.title, draftCourse.weekTitles)
    val updatedWeekTeachers = updateMap(baseCourse.teacher, draftCourse.teacher, draftCourse.weekTeachers)
    val updatedWeekLocations = updateMap(baseCourse.location, draftCourse.location, draftCourse.weekLocations)
    val effectiveWeeks = if (draftCourse.weeks.isEmpty() || targetWeek in draftCourse.weeks) {
        draftCourse.weeks
    } else {
        (draftCourse.weeks + targetWeek).sorted()
    }

    return draftCourse.copy(
        title = baseCourse.title,
        teacher = baseCourse.teacher,
        location = baseCourse.location,
        weeks = effectiveWeeks,
        weekTitles = updatedWeekTitles,
        weekTeachers = updatedWeekTeachers,
        weekLocations = updatedWeekLocations,
    )
}

internal fun resolveSaveDraft(
    baseCourse: CourseItem,
    draftCourse: CourseItem,
    sourceWeekNumber: Int?,
    initialWeekTitle: String,
    initialWeekTeacher: String,
    initialWeekLocation: String,
): CourseItem {
    if (sourceWeekNumber == null) return draftCourse

    val titleEdited = draftCourse.title.trim() != initialWeekTitle.trim()
    val teacherEdited = draftCourse.teacher.trim() != initialWeekTeacher.trim()
    val locationEdited = draftCourse.location.trim() != initialWeekLocation.trim()

    val effectiveTitle = if (titleEdited) draftCourse.title.trim() else baseCourse.title
    val effectiveTeacher = if (teacherEdited) draftCourse.teacher.trim() else baseCourse.teacher
    val effectiveLocation = if (locationEdited) draftCourse.location.trim() else baseCourse.location

    val effectiveWeekTitles = if (titleEdited) draftCourse.weekTitles - sourceWeekNumber else draftCourse.weekTitles
    val effectiveWeekTeachers = if (teacherEdited) draftCourse.weekTeachers - sourceWeekNumber else draftCourse.weekTeachers
    val effectiveWeekLocations = if (locationEdited) draftCourse.weekLocations - sourceWeekNumber else draftCourse.weekLocations

    return draftCourse.copy(
        title = effectiveTitle,
        teacher = effectiveTeacher,
        location = effectiveLocation,
        weekTitles = effectiveWeekTitles,
        weekTeachers = effectiveWeekTeachers,
        weekLocations = effectiveWeekLocations,
    )
}

/** Save/cancel for the inline editor, so the dialog can pin them while the form scrolls. */
internal data class CourseEditActions(
    val canSave: Boolean,
    val applyWeekLabel: String?,
    val onCancel: () -> Unit,
    val onApplyWeek: (() -> Unit)?,
    val onSave: () -> Unit,
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CourseEditSection(
    course: CourseItem,
    editMode: CourseEditMode,
    editHint: String?,
    existingCourses: List<CourseItem>,
    maxNodeCount: Int,
    maxWeekCount: Int,
    slotTimes: List<ClassSlotTime>,
    convertsToManual: Boolean,
    originBadgeText: String,
    sourceWeekNumber: Int? = null,
    viewingCurrentWeek: Boolean = false,
    onCancel: () -> Unit,
    onSave: (CourseItem) -> Unit,
    /** When set, the caller draws the buttons (pinned at the bottom) instead of the scrolling form. */
    actionsHost: ((CourseEditActions) -> Unit)? = null,
) {
    val context = LocalContext.current
    var draft by remember(course.id) { mutableStateOf<CourseItem?>(null) }
    val initialWeekTitle = remember(course, sourceWeekNumber) {
        sourceWeekNumber?.let { course.titleForWeek(it) } ?: course.title
    }
    val initialWeekTeacher = remember(course, sourceWeekNumber) {
        sourceWeekNumber?.let { course.teacherForWeek(it) } ?: course.teacher
    }
    val initialWeekLocation = remember(course, sourceWeekNumber) {
        sourceWeekNumber?.let { course.locationForWeek(it) } ?: course.location
    }
    val hasFieldEdits = draft != null && (
        draft?.title?.trim() != initialWeekTitle.trim() ||
        draft?.teacher?.trim() != initialWeekTeacher.trim() ||
        draft?.location?.trim() != initialWeekLocation.trim()
    )

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = stringResource(R.string.schedule_course_detail_edit_title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f, fill = false),
            )
            if (convertsToManual) {
                Surface(shape = CircleShape, color = MaterialTheme.colorScheme.primaryContainer) {
                    Text(
                        text = originBadgeText,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }

        if (convertsToManual) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.55f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.tertiary.copy(alpha = 0.35f)),
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Box(
                        Modifier.size(36.dp).clip(CircleShape).background(MaterialTheme.colorScheme.tertiaryContainer),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Info,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.tertiary,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                    Text(
                        text = stringResource(R.string.schedule_course_detail_converts_to_manual),
                        modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onTertiaryContainer,
                    )
                }
            }
        }

        CourseEditFormFields(
            initial = course,
            editMode = editMode,
            editHint = editHint,
            existingCourses = existingCourses,
            maxNodeCount = maxNodeCount,
            maxWeekCount = maxWeekCount,
            onDraftChange = { draft = it.singleOrNull() },
            modifier = Modifier.fillMaxWidth(),
            slotTimes = slotTimes,
            sourceWeekNumber = sourceWeekNumber,
        )

        if (hasFieldEdits && sourceWeekNumber != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Info,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                    modifier = Modifier.size(14.dp),
                )
                Text(
                    text = stringResource(R.string.schedule_course_edit_apply_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        val applyLabel = if (hasFieldEdits && sourceWeekNumber != null) {
            if (viewingCurrentWeek) {
                stringResource(R.string.schedule_course_edit_apply_this_week)
            } else {
                stringResource(R.string.schedule_course_edit_apply_week_n, sourceWeekNumber)
            }
        } else null
        val appliedFeedback = sourceWeekNumber?.let {
            stringResource(R.string.schedule_course_edit_applied_feedback, it)
        }.orEmpty()
        val onApplyWeek: (() -> Unit)? = if (applyLabel != null) {
            {
                draft?.let { currentDraft ->
                    val weekly = CourseEditTarget(listOf(course), weeks = listOfNotNull(sourceWeekNumber))
                    onSave(weekly.save(currentDraft).single())
                    Toast.makeText(context, appliedFeedback, Toast.LENGTH_SHORT).show()
                }
            }
        } else null
        val onSaveResolved: () -> Unit = {
            draft?.let { currentDraft ->
                onSave(
                    resolveSaveDraft(
                        baseCourse = course,
                        draftCourse = currentDraft,
                        sourceWeekNumber = sourceWeekNumber,
                        initialWeekTitle = initialWeekTitle,
                        initialWeekTeacher = initialWeekTeacher,
                        initialWeekLocation = initialWeekLocation,
                    ),
                )
            }
        }
        if (actionsHost != null) {
            actionsHost(
                CourseEditActions(
                    canSave = draft != null,
                    applyWeekLabel = applyLabel,
                    onCancel = onCancel,
                    onApplyWeek = onApplyWeek,
                    onSave = onSaveResolved,
                ),
            )
        } else {
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            AppOutlinedButton(onClick = onCancel, shape = CircleShape, modifier = Modifier.heightIn(min = 46.dp)) {
                Text(stringResource(R.string.schedule_action_cancel))
            }
            if (applyLabel != null && onApplyWeek != null) {
                AppOutlinedButton(
                    onClick = { onApplyWeek?.invoke() },
                    shape = CircleShape,
                    modifier = Modifier.heightIn(min = 46.dp).testTag("course-edit-apply-this-week"),
                ) {
                    Text(applyLabel, maxLines = 1, softWrap = false)
                }
            }
            Button(
                onClick = onSaveResolved,
                enabled = draft != null,
                shape = CircleShape,
                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 8.dp),
                modifier = Modifier.heightIn(min = 46.dp).testTag("course-edit-save"),
            ) {
                Text(stringResource(R.string.schedule_action_save), maxLines = 1, softWrap = false)
            }
        }
        }
    }
}

/** One grouped card: time, weeks, place, teacher and extra fields read together as a labelled list. */
@Composable
private fun CourseFactsCard(
    classTimeText: String,
    weeksText: String,
    examCountdown: ExamCountdown?,
    location: String,
    locationOverridden: Boolean,
    teacher: String,
    teacherOverridden: Boolean,
    details: List<CourseDetailField>,
    manual: Boolean,
    pluginOverride: Boolean,
    sourceName: String? = null,
    importOrigin: ScheduleImportOrigin? = null,
    isExam: Boolean = false,
    aiRecognized: Boolean = false,
) {
    val scheme = MaterialTheme.colorScheme
    val unset = stringResource(R.string.schedule_metadata_unset)
    val cleanSource = sourceName?.trim()?.takeIf { it.isNotEmpty() }
    val sourceKind = resolveCourseDetailSourceKind(
        manual = manual,
        pluginOverride = pluginOverride,
        aiRecognized = aiRecognized,
        importOrigin = importOrigin,
        sourceName = sourceName,
    )
    val pluginNamedText = cleanSource?.let { stringResource(R.string.schedule_source_plugin_named, it) }
    val genericNamedText = cleanSource?.let { stringResource(R.string.schedule_source_generic_named, it) }
    val sourceText = resolveCourseDetailSourceLabel(
        kind = sourceKind,
        sourceName = sourceName,
        aiLabel = stringResource(R.string.schedule_library_source_ai),
        manualLabel = stringResource(R.string.schedule_source_manual),
        editedLabel = stringResource(R.string.schedule_source_plugin_edited),
        pluginLabel = stringResource(R.string.schedule_source_plugin),
        pluginNamedLabel = { pluginNamedText ?: it },
        genericLabel = stringResource(R.string.schedule_source_generic),
        genericNamedLabel = { genericNamedText ?: it },
    )
    val seat = if (isExam) {
        details.firstOrNull { it.label.contains("座") || it.label.contains("Seat", ignoreCase = true) }
    } else null
    Surface(
        modifier = Modifier.fillMaxWidth().testTag("course-detail-facts"),
        shape = RoundedCornerShape(18.dp),
        color = scheme.surface,
        border = BorderStroke(1.dp, scheme.outlineVariant.copy(alpha = 0.7f)),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (isExam) {
                Surface(
                    modifier = Modifier.fillMaxWidth().padding(bottom = 2.dp),
                    shape = RoundedCornerShape(14.dp),
                    color = scheme.errorContainer,
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Rounded.School,
                                contentDescription = null,
                                tint = scheme.error,
                                modifier = Modifier.size(20.dp),
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = stringResource(R.string.schedule_course_detail_exam_prefix),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = scheme.onErrorContainer,
                            )
                            examCountdown?.let { cd ->
                                Spacer(Modifier.weight(1f))
                                Text(
                                    text = examCountdownText(cd),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = scheme.error,
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                        }
                        if (seat != null && seat.value.isNotBlank()) {
                            Text(
                                text = stringResource(R.string.schedule_exam_seat_line, seat.value),
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Bold,
                                color = scheme.onErrorContainer,
                                modifier = Modifier.testTag("course-exam-seat"),
                            )
                        }
                        Text(
                            text = stringResource(R.string.schedule_exam_bring_items),
                            style = MaterialTheme.typography.bodySmall,
                            color = scheme.onErrorContainer.copy(alpha = 0.85f),
                        )
                    }
                }
            }
            DetailRow(
                icon = Icons.Rounded.AccessTime,
                title = stringResource(R.string.schedule_course_detail_class_time),
                body = classTimeText,
            )
            DetailRow(
                icon = Icons.Rounded.CalendarMonth,
                title = stringResource(R.string.schedule_course_detail_weeks),
                body = weeksText,
            )
            examCountdown?.let { countdown ->
                DetailRow(
                    icon = Icons.Rounded.AccessTime,
                    title = stringResource(R.string.schedule_course_detail_countdown),
                    body = stringResource(
                        R.string.schedule_course_detail_countdown_body,
                        countdown.date.monthValue,
                        countdown.date.dayOfMonth,
                        examCountdownText(countdown),
                    ),
                )
            }
            DetailRow(
                icon = Icons.Rounded.LocationOn,
                title = stringResource(R.string.schedule_course_detail_location),
                body = location.ifBlank { unset },
                badge = if (locationOverridden) stringResource(R.string.schedule_course_override_badge) else null,
            )
            DetailRow(
                icon = Icons.Rounded.Person,
                title = stringResource(R.string.schedule_course_detail_teacher),
                body = teacher.ifBlank { unset },
                badge = if (teacherOverridden) stringResource(R.string.schedule_course_override_badge) else null,
            )
            details.filter { it !== seat }.forEach { field ->
                val isSourceTerm = field.label in setOf("来源学期", "Source Term", "來源學期")
                DetailRow(
                    icon = if (isSourceTerm) Icons.Rounded.School else Icons.Rounded.Info,
                    title = if (isSourceTerm) stringResource(R.string.schedule_course_detail_source_term) else field.label,
                    body = field.value,
                )
            }
            HorizontalDivider(color = scheme.outlineVariant.copy(alpha = 0.7f))
            Row(
                modifier = Modifier.fillMaxWidth().semantics(mergeDescendants = true) {}.testTag("course-detail-source-row"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(RoundedCornerShape(9.dp))
                        .background(
                            when (sourceKind) {
                                CourseDetailSourceKind.Manual -> scheme.tertiaryContainer.copy(alpha = 0.85f)
                                CourseDetailSourceKind.ManualEdited -> scheme.secondaryContainer
                                CourseDetailSourceKind.AiRecognized,
                                CourseDetailSourceKind.PluginImport,
                                CourseDetailSourceKind.GenericImport,
                                CourseDetailSourceKind.ExternalImport -> scheme.primaryContainer.copy(alpha = 0.7f)
                            },
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = when (sourceKind) {
                            CourseDetailSourceKind.AiRecognized -> Icons.Rounded.AutoAwesome
                            CourseDetailSourceKind.Manual, CourseDetailSourceKind.ManualEdited -> Icons.Rounded.Edit
                            CourseDetailSourceKind.PluginImport,
                            CourseDetailSourceKind.GenericImport,
                            CourseDetailSourceKind.ExternalImport -> Icons.Rounded.Source
                        },
                        contentDescription = null,
                        tint = when (sourceKind) {
                            CourseDetailSourceKind.Manual -> scheme.onTertiaryContainer
                            CourseDetailSourceKind.ManualEdited -> scheme.onSecondaryContainer
                            CourseDetailSourceKind.AiRecognized,
                            CourseDetailSourceKind.PluginImport,
                            CourseDetailSourceKind.GenericImport,
                            CourseDetailSourceKind.ExternalImport -> scheme.primary
                        },
                        modifier = Modifier.size(15.dp),
                    )
                }
                Text(
                    text = stringResource(R.string.schedule_course_detail_source),
                    style = MaterialTheme.typography.labelMedium,
                    color = scheme.onSurfaceVariant,
                    modifier = Modifier.widthIn(min = 56.dp),
                )
                Surface(
                    shape = CircleShape,
                    color = when (sourceKind) {
                        CourseDetailSourceKind.Manual -> scheme.tertiaryContainer
                        CourseDetailSourceKind.ManualEdited -> scheme.secondaryContainer
                        CourseDetailSourceKind.AiRecognized -> scheme.primaryContainer
                        CourseDetailSourceKind.PluginImport -> scheme.primaryContainer.copy(alpha = 0.55f)
                        CourseDetailSourceKind.GenericImport,
                        CourseDetailSourceKind.ExternalImport -> scheme.surfaceVariant
                    },
                ) {
                    Text(
                        text = sourceText,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = when (sourceKind) {
                            CourseDetailSourceKind.Manual -> scheme.onTertiaryContainer
                            CourseDetailSourceKind.ManualEdited -> scheme.onSecondaryContainer
                            CourseDetailSourceKind.AiRecognized,
                            CourseDetailSourceKind.PluginImport -> scheme.onPrimaryContainer
                            CourseDetailSourceKind.GenericImport,
                            CourseDetailSourceKind.ExternalImport -> scheme.onSurfaceVariant
                        },
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    )
                }
            }
        }
    }
}

/** Separate tiles, one per operation, adapting to what the course allows. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CourseActionBar(
    temporarilyCancelled: Boolean,
    showTemporaryCancel: Boolean,
    showDelete: Boolean,
    showRestorePlugin: Boolean,
    showColor: Boolean,
    hasReminder: Boolean,
    onEdit: () -> Unit,
    onColor: () -> Unit,
    onSetReminder: () -> Unit,
    onCancelReminder: () -> Unit,
    onTemporaryCancel: () -> Unit,
    onRestoreTemporaryCancel: () -> Unit,
    onDelete: () -> Unit,
    onRestorePlugin: () -> Unit,
) {
    FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        DetailAction(
            icon = Icons.Rounded.Edit,
            label = stringResource(R.string.schedule_action_edit),
            onClick = onEdit,
        )
        if (showColor) {
            DetailAction(
                icon = Icons.Rounded.Palette,
                label = stringResource(R.string.schedule_action_color),
                onClick = onColor,
            )
        }
        // Existing reminders expose removal rather than another creation action.
        DetailAction(
            icon = if (hasReminder) Icons.Rounded.NotificationsOff else Icons.Rounded.NotificationsActive,
            label = stringResource(
                if (hasReminder) R.string.schedule_action_cancel_reminder else R.string.schedule_action_reminder,
            ),
            onClick = if (hasReminder) onCancelReminder else onSetReminder,
        )
        if (showTemporaryCancel) {
            DetailAction(
                icon = if (temporarilyCancelled) Icons.Rounded.Restore else Icons.Rounded.Close,
                label = stringResource(
                    if (temporarilyCancelled) {
                        R.string.schedule_course_detail_restore_cancel_short
                    } else {
                        R.string.schedule_course_detail_temp_cancel
                    },
                ),
                onClick = if (temporarilyCancelled) onRestoreTemporaryCancel else onTemporaryCancel,
            )
        }
        if (showRestorePlugin) {
            DetailAction(
                icon = Icons.Rounded.SettingsBackupRestore,
                label = stringResource(R.string.schedule_action_restore_plugin),
                onClick = onRestorePlugin,
            )
        }
        if (showDelete) {
            DetailAction(
                icon = Icons.Rounded.DeleteOutline,
                label = stringResource(R.string.schedule_action_delete),
                onClick = onDelete,
                danger = true,
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FlowRowScope.DetailAction(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    danger: Boolean = false,
) {
    val scheme = MaterialTheme.colorScheme
    val haptics = rememberAppHaptics()
    val press = remember { MutableInteractionSource() }
    val tint = if (danger) scheme.error else scheme.onSurface
    val shape = RoundedCornerShape(16.dp)
    Surface(
        onClick = {
            if (danger) haptics.heavy() else haptics.click()
            onClick()
        },
        interactionSource = press,
        modifier = Modifier
            .weight(1f)
            .widthIn(min = 56.dp)
            .heightIn(min = 48.dp)
            .fillMaxRowHeight()
            .pressFeedback(press, 0.94f),
        shape = shape,
        color = if (danger) scheme.errorContainer else scheme.surface,
        border = BorderStroke(1.dp, if (danger) scheme.error.copy(alpha = 0.35f) else scheme.outlineVariant.copy(alpha = 0.8f)),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp, vertical = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(3.dp, Alignment.CenterVertically),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (danger) scheme.onErrorContainer else scheme.primary,
                modifier = Modifier.size(18.dp),
            )
            // Two lines at most: long labels ("Cancel once") wrap at large font sizes instead of being cut off.
            Text(
                text = label,
                modifier = Modifier.fillMaxWidth(),
                style = MaterialTheme.typography.labelSmall.copy(textAlign = TextAlign.Center, fontWeight = FontWeight.Bold),
                color = if (danger) scheme.onErrorContainer else tint,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun CourseNoteSection(
    courseKey: String,
    sessionDate: LocalDate?,
    savedSessionNote: String,
    savedCourseNote: String,
    maxLength: Int,
    onSaveSession: ((String) -> Unit)?,
    onSaveCourse: (String) -> Unit,
    readOnly: Boolean = false,
) {
    val sessionScopedAvailable = sessionDate != null && onSaveSession != null
    // Default to annotating only the opened session when opened from a dated timetable slot.
    var editingSessionScope by remember(courseKey, sessionScopedAvailable) { mutableStateOf(sessionScopedAvailable) }
    var editing by remember(courseKey) { mutableStateOf(false) }
    val activeSaved = if (editingSessionScope && sessionScopedAvailable) savedSessionNote else savedCourseNote
    var draft by remember(courseKey, editingSessionScope, activeSaved) { mutableStateOf(activeSaved) }
    val draftLength = courseNoteLength(draft)
    val tooLong = draftLength > maxLength
    val scheme = MaterialTheme.colorScheme
    val motionEnabled = AppMotion.isMotionEnabled(LocalContext.current)
    val haptics = rememberAppHaptics()
    val hasSessionNote = sessionDate != null && savedSessionNote.isNotBlank()
    val hasCourseNote = savedCourseNote.isNotBlank()
    val hasAnyNote = hasSessionNote || hasCourseNote
    val colorSpec = if (motionEnabled) tween<Color>(200, easing = AppMotion.EmphasizedDecelerate) else snap()
    // A saved note reads as an amber sticky note; an empty one stays neutral.
    val container by animateColorAsState(
        if (hasAnyNote && !editing) scheme.tertiaryContainer.copy(alpha = 0.55f) else scheme.surface,
        colorSpec,
        label = "course_note_container",
    )
    val borderColor by animateColorAsState(
        if (hasAnyNote && !editing) scheme.tertiary.copy(alpha = 0.35f) else scheme.outlineVariant.copy(alpha = 0.7f),
        colorSpec,
        label = "course_note_border",
    )
    val accent = if (hasAnyNote && !editing) scheme.tertiary else scheme.primary
    val scopeBadgeText = if (sessionDate != null) {
        stringResource(R.string.schedule_note_scope_session_date, sessionDate.monthValue, sessionDate.dayOfMonth)
    } else {
        stringResource(R.string.schedule_note_scope_course)
    }

    Surface(
        modifier = Modifier.fillMaxWidth().animateContentSize(AppMotion.contentSizeSpec(motionEnabled)).testTag("course-note-card"),
        shape = RoundedCornerShape(18.dp),
        color = container,
        border = BorderStroke(1.dp, borderColor),
    ) {
        Column(
            modifier = Modifier.padding(start = 14.dp, end = 8.dp, top = 8.dp, bottom = 12.dp).padding(end = 6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.StickyNote2,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(16.dp),
                )
                Text(
                    text = stringResource(R.string.schedule_note_title),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = if (hasAnyNote && !editing) scheme.onTertiaryContainer else scheme.onSurfaceVariant,
                    maxLines = 1,
                )
                if (sessionDate != null) {
                    Surface(
                        shape = CircleShape,
                        color = if (hasAnyNote && !editing) scheme.surface.copy(alpha = 0.7f) else scheme.surfaceVariant,
                        modifier = Modifier.semantics(mergeDescendants = true) {}.testTag("course-note-scope-badge"),
                    ) {
                        Text(
                            text = scopeBadgeText,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = if (hasAnyNote && !editing) scheme.onTertiaryContainer else scheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                        )
                    }
                }
                Spacer(Modifier.weight(1f))
                if (!readOnly && !editing) {
                    TextButton(
                        onClick = {
                            haptics.click()
                            editingSessionScope = sessionScopedAvailable
                            draft = if (sessionScopedAvailable) savedSessionNote else savedCourseNote
                            editing = true
                        },
                        modifier = Modifier.heightIn(min = 40.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                    ) {
                        Text(
                            stringResource(if (if (sessionScopedAvailable) hasSessionNote else hasCourseNote) R.string.schedule_action_edit else R.string.schedule_action_add),
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            }

            if (!readOnly && editing) {
                if (sessionScopedAvailable) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        com.x500x.cursimple.feature.plugin.ui.AppFilterChip(
                            selected = editingSessionScope,
                            onClick = {
                                haptics.click()
                                editingSessionScope = true
                                draft = savedSessionNote
                            },
                            label = { Text(stringResource(R.string.schedule_note_scope_session), maxLines = 1) },
                            modifier = Modifier.testTag("course-note-scope-session"),
                        )
                        com.x500x.cursimple.feature.plugin.ui.AppFilterChip(
                            selected = !editingSessionScope,
                            onClick = {
                                haptics.click()
                                editingSessionScope = false
                                draft = savedCourseNote
                            },
                            label = { Text(stringResource(R.string.schedule_note_scope_course), maxLines = 1) },
                            modifier = Modifier.testTag("course-note-scope-course"),
                        )
                    }
                }
                AppOutlinedTextField(
                    value = draft,
                    onValueChange = { draft = it },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 96.dp)
                        .testTag("course-note-input"),
                    placeholder = { Text(stringResource(R.string.schedule_note_hint)) },
                    isError = tooLong,
                    supportingText = {
                        Text(
                            text = if (tooLong) {
                                stringResource(R.string.schedule_note_over_limit, draftLength - maxLength, maxLength)
                            } else {
                                "$draftLength / $maxLength"
                            },
                        )
                    },
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (activeSaved.isNotBlank()) {
                        AppOutlinedButton(
                            onClick = {
                                draft = ""
                                if (editingSessionScope && sessionScopedAvailable) onSaveSession("") else onSaveCourse("")
                                editing = false
                            },
                            shape = CircleShape,
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                        ) {
                            Text(stringResource(R.string.schedule_action_clear), maxLines = 1, softWrap = false)
                        }
                    }
                    Spacer(modifier = Modifier.weight(1f))
                    AppOutlinedButton(
                        onClick = {
                            draft = activeSaved
                            editing = false
                        },
                        shape = CircleShape,
                    ) {
                        Text(stringResource(R.string.schedule_action_cancel))
                    }
                    Button(
                        onClick = {
                            when (val result = validateCourseNote(draft, maxLength)) {
                                is CourseNoteInput.Accepted -> {
                                    haptics.confirm()
                                    draft = result.text
                                    if (editingSessionScope && sessionScopedAvailable) {
                                        onSaveSession(result.text)
                                    } else {
                                        onSaveCourse(result.text)
                                    }
                                    editing = false
                                }

                                is CourseNoteInput.TooLong -> Unit
                            }
                        },
                        enabled = !tooLong,
                        shape = CircleShape,
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                    ) {
                        Text(stringResource(R.string.schedule_action_save), maxLines = 1, softWrap = false)
                    }
                }
            } else {
                if (hasSessionNote) {
                    Text(
                        text = savedSessionNote,
                        modifier = Modifier.padding(end = 4.dp),
                        style = MaterialTheme.typography.bodyMedium,
                        color = scheme.onTertiaryContainer,
                    )
                } else if (sessionDate != null && !hasCourseNote) {
                    Text(
                        text = stringResource(R.string.schedule_note_session_empty),
                        modifier = Modifier.padding(end = 4.dp),
                        style = MaterialTheme.typography.bodyMedium,
                        color = scheme.onSurfaceVariant,
                    )
                }
                if (hasCourseNote) {
                    if (sessionDate != null) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.padding(top = if (hasSessionNote) 4.dp else 0.dp),
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = scheme.surface.copy(alpha = 0.7f),
                            ) {
                                Text(
                                    text = stringResource(R.string.schedule_note_scope_course),
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = scheme.onTertiaryContainer,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                )
                            }
                            Text(
                                text = savedCourseNote,
                                style = MaterialTheme.typography.bodyMedium,
                                color = scheme.onTertiaryContainer,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    } else {
                        Text(
                            text = savedCourseNote,
                            modifier = Modifier.padding(end = 4.dp),
                            style = MaterialTheme.typography.bodyMedium,
                            color = scheme.onTertiaryContainer,
                        )
                    }
                } else if (sessionDate == null) {
                    Text(
                        text = stringResource(R.string.schedule_note_empty),
                        modifier = Modifier.padding(end = 4.dp),
                        style = MaterialTheme.typography.bodyMedium,
                        color = scheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun ExamReminderMuteRow(
    enabled: Boolean,
    muted: Boolean,
    onMute: () -> Unit,
    onRestore: () -> Unit,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Row(
            modifier = Modifier.padding(start = 12.dp, end = 12.dp, top = 10.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(
                Modifier.size(36.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = if (enabled && !muted) Icons.Rounded.NotificationsActive else Icons.Rounded.NotificationsOff,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(18.dp),
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.schedule_exam_mute_title),
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = when {
                        !enabled -> stringResource(R.string.schedule_exam_mute_disabled)
                        muted -> stringResource(R.string.schedule_exam_mute_muted)
                        else -> stringResource(R.string.schedule_exam_mute_active)
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (enabled) {
                AppOutlinedButton(
                    onClick = if (muted) onRestore else onMute,
                    shape = CircleShape,
                    modifier = Modifier.heightIn(min = 40.dp),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                ) {
                    Text(stringResource(if (muted) R.string.schedule_action_restore else R.string.schedule_exam_mute_this), maxLines = 1)
                }
            }
        }
    }
}

/** The status badge describes the viewed week, independent of course source. */
@Composable
private fun StatusChip(
    activeInVisibleWeek: Boolean?,
    visibleWeekNumber: Int?,
    viewingCurrentWeek: Boolean,
    headerContent: Color,
    // Resolved holiday or cancellation status takes priority over active-week labeling.
    notOccurringLabel: String? = null,
) {
    val scheme = MaterialTheme.colorScheme
    val neutral = scheme.surface.copy(alpha = 0.68f)
    val label: String
    val container: Color
    val content: Color
    var active = false
    when {
        notOccurringLabel != null -> { label = notOccurringLabel; container = neutral; content = headerContent }
        activeInVisibleWeek == null -> {
            label = stringResource(R.string.schedule_status_week_unknown); container = neutral; content = headerContent
        }
        !activeInVisibleWeek -> {
            label = if (viewingCurrentWeek || visibleWeekNumber == null) {
                stringResource(R.string.schedule_status_other_week)
            } else {
                stringResource(R.string.schedule_status_week_inactive, visibleWeekNumber)
            }
            container = neutral; content = headerContent
        }
        else -> {
            label = if (viewingCurrentWeek || visibleWeekNumber == null) {
                stringResource(R.string.schedule_status_this_week)
            } else {
                stringResource(R.string.schedule_status_week_active, visibleWeekNumber)
            }
            container = scheme.primary; content = scheme.onPrimary; active = true
        }
    }
    HeaderPill(
        text = label,
        content = content,
        modifier = Modifier.testTag("course-status-chip"),
        containerOverride = container,
        icon = if (active) Icons.Rounded.Check else null,
    )
}

/** Timetable-level origin for imported courses in [com.x500x.cursimple.core.kernel.model.TermSchedule]. */
enum class ScheduleImportOrigin {
    Plugin,
    Generic,
    External,
}

fun com.x500x.cursimple.core.kernel.model.TermSchedule?.toImportOrigin(): ScheduleImportOrigin = when {
    this == null -> ScheduleImportOrigin.Generic
    !sourcePluginId.isNullOrBlank() || !legacyDisplayPluginId.isNullOrBlank() -> ScheduleImportOrigin.Plugin
    externalImport -> ScheduleImportOrigin.External
    else -> ScheduleImportOrigin.Generic
}

internal enum class CourseDetailSourceKind {
    ManualEdited,
    AiRecognized,
    Manual,
    PluginImport,
    GenericImport,
    ExternalImport,
}

internal fun resolveCourseDetailSourceKind(
    manual: Boolean,
    pluginOverride: Boolean,
    aiRecognized: Boolean,
    importOrigin: ScheduleImportOrigin? = null,
    sourceName: String? = null,
): CourseDetailSourceKind = when {
    pluginOverride -> CourseDetailSourceKind.ManualEdited
    aiRecognized -> CourseDetailSourceKind.AiRecognized
    manual -> CourseDetailSourceKind.Manual
    else -> when (importOrigin) {
        ScheduleImportOrigin.Plugin -> CourseDetailSourceKind.PluginImport
        ScheduleImportOrigin.Generic -> CourseDetailSourceKind.GenericImport
        ScheduleImportOrigin.External -> CourseDetailSourceKind.ExternalImport
        null -> if (!sourceName.isNullOrBlank()) CourseDetailSourceKind.PluginImport else CourseDetailSourceKind.GenericImport
    }
}

internal fun resolveCourseDetailSourceLabel(
    kind: CourseDetailSourceKind,
    sourceName: String?,
    aiLabel: String,
    manualLabel: String,
    editedLabel: String,
    pluginLabel: String,
    pluginNamedLabel: (String) -> String,
    genericLabel: String,
    genericNamedLabel: (String) -> String,
): String {
    val cleanName = sourceName?.trim()?.takeIf { it.isNotEmpty() }
    return when (kind) {
        CourseDetailSourceKind.ManualEdited -> editedLabel
        CourseDetailSourceKind.AiRecognized -> aiLabel
        CourseDetailSourceKind.Manual -> manualLabel
        CourseDetailSourceKind.PluginImport -> cleanName?.let(pluginNamedLabel) ?: pluginLabel
        CourseDetailSourceKind.GenericImport -> cleanName?.let(genericNamedLabel) ?: genericLabel
        CourseDetailSourceKind.ExternalImport -> cleanName ?: genericLabel
    }
}

/** Course name in the header: 18sp keeps one or two lines readable without dominating the card. */
@Composable
private fun CourseTitle(text: String, color: Color, modifier: Modifier) {
    Text(
        text = text,
        modifier = modifier,
        style = MaterialTheme.typography.titleLarge.copy(fontSize = 18.sp, lineHeight = 24.sp),
        fontWeight = FontWeight.Bold,
        color = color,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
    )
}

private val HeaderPillHeightSp = 28.sp

/**
 * Session count pill: keeps the exact same pill box height as [HeaderPill]/[StatusChip] across
 * all sessions; the second-to-last session enlarges the "n/total" figure, and the final session
 * additionally emphasizes the count in bold error red.
 */
@Composable
private fun SessionProgressPill(
    label: String,
    current: Int,
    total: Int,
    content: Color,
    emphasis: SessionProgressEmphasis = SessionProgressEmphasis.Normal,
    modifier: Modifier = Modifier,
) {
    val pillHeight = with(LocalDensity.current) { HeaderPillHeightSp.toDp() }
    val isFinalSession = emphasis == SessionProgressEmphasis.FinalSession
    val isLastTwoSessions = emphasis != SessionProgressEmphasis.Normal
    val containerColor = when (emphasis) {
        SessionProgressEmphasis.FinalSession -> MaterialTheme.colorScheme.surface.copy(alpha = 0.92f)
        SessionProgressEmphasis.SecondToLastSession -> MaterialTheme.colorScheme.surface.copy(alpha = 0.78f)
        SessionProgressEmphasis.Normal -> MaterialTheme.colorScheme.surface.copy(alpha = 0.62f)
    }
    val border = if (isFinalSession) BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.55f)) else null
    val labelColor = if (isFinalSession) MaterialTheme.colorScheme.error else content
    val countColor = if (isFinalSession) MaterialTheme.colorScheme.error else content
    val countStyle = if (isLastTwoSessions) {
        MaterialTheme.typography.titleMedium.copy(
            fontSize = 18.sp,
            lineHeight = 18.sp,
            platformStyle = PlatformTextStyle(includeFontPadding = false),
        )
    } else {
        MaterialTheme.typography.titleSmall.copy(
            lineHeight = 16.sp,
            platformStyle = PlatformTextStyle(includeFontPadding = false),
        )
    }
    Surface(
        modifier = modifier.height(pillHeight).semantics(mergeDescendants = true) {},
        shape = CircleShape,
        color = containerColor,
        border = border,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(
                    platformStyle = PlatformTextStyle(includeFontPadding = false),
                ),
                color = labelColor,
                fontWeight = if (isFinalSession) FontWeight.Bold else if (isLastTwoSessions) FontWeight.Medium else FontWeight.Normal,
                maxLines = 1,
            )
            Text(
                text = "$current/$total",
                style = countStyle,
                color = countColor,
                fontWeight = if (isFinalSession) FontWeight.Black else FontWeight.ExtraBold,
                maxLines = 1,
                modifier = Modifier.testTag("course-session-progress-count"),
            )
        }
    }
}

@Composable
private fun HeaderPill(
    text: String,
    content: Color,
    modifier: Modifier = Modifier,
    containerOverride: Color? = null,
    icon: ImageVector? = null,
) {
    val pillHeight = with(LocalDensity.current) { HeaderPillHeightSp.toDp() }
    Surface(
        modifier = modifier.height(pillHeight).semantics(mergeDescendants = true) {},
        shape = CircleShape,
        color = containerOverride ?: MaterialTheme.colorScheme.surface.copy(alpha = 0.62f),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            if (icon != null) Icon(icon, contentDescription = null, tint = content, modifier = Modifier.size(13.dp))
            Text(
                text = text,
                style = MaterialTheme.typography.labelSmall.copy(
                    platformStyle = PlatformTextStyle(includeFontPadding = false),
                ),
                color = content,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DetailRow(
    icon: ImageVector,
    title: String,
    body: String,
    badge: String? = null,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(
            modifier = Modifier
                .size(28.dp)
                .clip(RoundedCornerShape(9.dp))
                .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(16.dp),
            )
        }
        // Minimum label width aligns values without truncating longer labels.
        Text(
            text = title,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.widthIn(min = 56.dp),
        )
        FlowRow(
            modifier = Modifier.weight(1f),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
            itemVerticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = body,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
            )
            if (badge != null) {
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = MaterialTheme.colorScheme.primaryContainer,
                ) {
                    Text(
                        text = badge,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun examCountdownText(countdown: ExamCountdown): String = when (countdown.daysRemaining) {
    0L -> stringResource(R.string.schedule_exam_countdown_today)
    1L -> stringResource(R.string.schedule_exam_countdown_tomorrow)
    else -> pluralStringResource(
        R.plurals.schedule_exam_countdown_days,
        countdown.daysRemaining.toInt(),
        countdown.daysRemaining,
    )
}

/** Resolved timing ranges fall back to slot or period labels. */
internal sealed interface ClassTimeInfo {
    data class Range(val startTime: String, val endTime: String) : ClassTimeInfo
    data class MajorPeriod(val index: Int) : ClassTimeInfo
    data class MajorPeriodRange(val start: Int, val end: Int) : ClassTimeInfo
    data class NodeRange(val start: Int, val end: Int) : ClassTimeInfo
}

private fun resolveClassTime(course: CourseItem, timingProfile: TermTimingProfile?): ClassTimeInfo {
    course.typedClock()?.let { (start, end) -> return ClassTimeInfo.Range(start.toString(), end.toString()) }
    val slots: List<ClassSlotTime> = timingProfile?.slotTimes.orEmpty().sortedBy { it.startNode }
    val matchStart = slots.firstOrNull { course.time.startNode in it.startNode..it.endNode }
    val matchEnd = slots.firstOrNull { course.time.endNode in it.startNode..it.endNode }
    if (matchStart != null && matchEnd != null) {
        return ClassTimeInfo.Range(matchStart.startTime, matchEnd.endTime)
    }
    val baseCount = slots.size
    val extraStart = course.time.startNode - (slots.lastOrNull()?.endNode ?: 0)
    val extraEnd = course.time.endNode - (slots.lastOrNull()?.endNode ?: 0)
    return if (extraStart >= 1 && extraEnd >= 1) {
        if (extraStart == extraEnd) ClassTimeInfo.MajorPeriod(baseCount + extraStart)
        else ClassTimeInfo.MajorPeriodRange(baseCount + extraStart, baseCount + extraEnd)
    } else {
        ClassTimeInfo.NodeRange(course.time.startNode, course.time.endNode)
    }
}

internal fun Context.classTimeText(info: ClassTimeInfo): String = when (info) {
    is ClassTimeInfo.Range -> getString(R.string.schedule_class_time_range, info.startTime, info.endTime)
    is ClassTimeInfo.MajorPeriod -> getString(R.string.schedule_major_period_single, info.index)
    is ClassTimeInfo.MajorPeriodRange -> getString(R.string.schedule_major_period_range, info.start, info.end)
    is ClassTimeInfo.NodeRange -> resources.schedulePeriodText(info.start, info.end)
}

internal sealed interface WeeksDetail {
    object Unspecified : WeeksDetail
    data class Explicit(val weeks: List<Int>) : WeeksDetail
    data class Consecutive(val first: Int, val last: Int, val count: Int, val weeksList: String) : WeeksDetail
    data class Odd(val first: Int, val last: Int, val count: Int, val weeksList: String) : WeeksDetail
    data class Even(val first: Int, val last: Int, val count: Int, val weeksList: String) : WeeksDetail
    data class Count(val count: Int, val weeksList: String) : WeeksDetail
}

internal fun describeWeeksDetail(weeks: List<Int>): WeeksDetail {
    if (weeks.isEmpty()) return WeeksDetail.Unspecified
    val sorted = weeks.sorted().distinct()
    if (sorted.size < 3) return WeeksDetail.Explicit(sorted)
    val first = sorted.first()
    val last = sorted.last()
    val full = (first..last).toList()
    val odd = full.filter { it % 2 == 1 }
    val even = full.filter { it % 2 == 0 }
    val list = sorted.joinToString(", ")
    return when {
        sorted == full -> WeeksDetail.Consecutive(first, last, sorted.size, list)
        sorted == odd -> WeeksDetail.Odd(first, last, sorted.size, list)
        sorted == even -> WeeksDetail.Even(first, last, sorted.size, list)
        else -> WeeksDetail.Count(sorted.size, list)
    }
}

internal fun Context.weeksDetailText(detail: WeeksDetail): String = when (detail) {
    WeeksDetail.Unspecified -> getString(R.string.schedule_weeks_detail_unspecified)
    is WeeksDetail.Explicit -> resources.getQuantityString(
        R.plurals.schedule_weeks_detail_explicit,
        detail.weeks.size,
        detail.weeks.joinToString(getString(R.string.schedule_weeks_detail_separator)),
    )
    is WeeksDetail.Consecutive ->
        resources.getQuantityString(
            R.plurals.schedule_weeks_detail_consecutive,
            detail.count,
            detail.first,
            detail.last,
            detail.count,
        )
    is WeeksDetail.Odd ->
        getString(R.string.schedule_weeks_detail_odd, detail.first, detail.last, detail.count)
    is WeeksDetail.Even ->
        getString(R.string.schedule_weeks_detail_even, detail.first, detail.last, detail.count)
    is WeeksDetail.Count ->
        resources.getQuantityString(R.plurals.schedule_weeks_detail_count, detail.count, detail.count) +
            "\n" + detail.weeksList
}

/** Course colour, border and gradient, using the same appearance editor as the course form. */
@Composable
private fun CourseColorSheet(
    course: CourseItem,
    palette: List<CoursePaletteEntry>,
    onChange: (ItemAppearance) -> Unit,
    onDismiss: () -> Unit,
) {
    AppAlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("course-color-sheet"),
        icon = { Icon(Icons.Rounded.Palette, contentDescription = null, modifier = Modifier.size(22.dp)) },
        text = {
            Column(modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState())) {
                ItemAppearanceSection(
                    appearance = course.appearance(),
                    onChange = onChange,
                    autoColor = courseColor(course.title, palette).container,
                    previewTitle = course.title,
                )
            }
        },
        confirmButton = {
            AppDialogPrimaryButton(onClick = onDismiss, shape = CircleShape) {
                Text(stringResource(R.string.schedule_action_close))
            }
        },
    )
}
