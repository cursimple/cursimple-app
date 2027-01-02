package com.x500x.cursimple.feature.schedule

import androidx.compose.material.icons.rounded.Close
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Alignment
import com.x500x.cursimple.feature.schedule.theme.LocalScheduleAccents
import com.x500x.cursimple.core.kernel.model.DEFAULT_TERM_WEEK_COUNT
import com.x500x.cursimple.feature.plugin.ui.AppFilterChip
import com.x500x.cursimple.feature.plugin.ui.AppOutlinedButton
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.x500x.cursimple.core.kernel.model.ClassSlotTime
import com.x500x.cursimple.core.kernel.model.CourseCategory
import com.x500x.cursimple.core.kernel.model.CourseItem
import com.x500x.cursimple.core.kernel.model.ScheduleEvent
import com.x500x.cursimple.feature.schedule.time.today
import java.time.LocalDate
import java.time.LocalTime
import java.util.UUID

@Composable
fun AddCourseDialog(
    onDismiss: () -> Unit,
    onConfirm: (CourseItem) -> Unit,
    onConfirmEvent: ((ScheduleEvent) -> Unit)? = null,
    existingCourses: List<CourseItem> = emptyList(),
    maxNodeCount: Int = maxOf(8, existingCourses.maxOfOrNull { it.time.endNode } ?: 0),
    maxWeekCount: Int = DEFAULT_TERM_WEEK_COUNT,
    initial: CourseItem? = null,
    copyFrom: CourseItem? = null,
    slotTimes: List<ClassSlotTime> = emptyList(),
    initialScheduleType: ScheduleItemType = ScheduleItemType.Course,
    defaultDate: LocalDate? = null,
    termStartDate: LocalDate? = null,
    contextWeek: Int? = null,
    contextDate: LocalDate? = defaultDate,
    onPreviewSchedule: (() -> Unit)? = null,
    editMode: CourseEditMode = CourseEditMode.Slot,
    editHint: String? = null,
    onConfirmBatch: (List<CourseItem>) -> Unit = { courses -> courses.forEach(onConfirm) },
) {
    var scheduleType by rememberSaveable(initial, copyFrom, initialScheduleType) {
        mutableStateOf(when {
            initial != null -> ScheduleItemType.Course
            copyFrom?.category == CourseCategory.Exam -> ScheduleItemType.Exam
            else -> initialScheduleType
        })
    }

    // Shared state between Course and Event forms so user inputs are retained if they toggle
    var sharedTitle by rememberSaveable { mutableStateOf((copyFrom ?: initial)?.title.orEmpty()) }
    var sharedLocation by rememberSaveable { mutableStateOf((copyFrom ?: initial)?.location.orEmpty()) }

    // Course draft state
    var drafts by remember(initial) { mutableStateOf(emptyList<CourseItem>()) }

    // Event state
    val zone = com.x500x.cursimple.feature.schedule.time.LocalAppZone.current
    val today = remember(zone) { defaultDate ?: zone.today() }
    val now = remember(zone) { com.x500x.cursimple.core.kernel.time.BeijingTime.nowTimeIn(zone) }
    val defaultStart = remember { LocalTime.of((now.hour + 1).coerceAtMost(22), 0) }
    var eventDate by rememberSaveable { mutableStateOf(today) }
    var eventStart by rememberSaveable { mutableStateOf(minuteText(defaultStart.hour * 60)) }
    var eventEnd by rememberSaveable { mutableStateOf(minuteText((defaultStart.hour + 1) * 60)) }
    var eventNote by rememberSaveable { mutableStateOf("") }
    var eventRepeat by rememberSaveable { mutableStateOf(EventRepeat.Once) }
    var eventRepeatUntil by rememberSaveable { mutableStateOf<String?>(null) }
    val weekAnchor = remember { eventWeekAnchor(termStartDate, today) }
    var eventPickedWeeks by rememberSaveable { mutableStateOf(emptyList<Int>()) }
    var eventAppearance by rememberSaveable(stateSaver = ItemAppearanceSaver) { mutableStateOf(ItemAppearance()) }
    var eventSubmitted by remember { mutableStateOf(false) }

    val isEventMode = initial == null && scheduleType == ScheduleItemType.Event && onConfirmEvent != null

    val eventStartMinute = clockMinute(eventStart)
    val eventEndMinute = clockMinute(eventEnd)
    val eventTitleMissing = sharedTitle.isBlank()
    val eventTimeInvalid = eventStartMinute == null || eventEndMinute == null || eventEndMinute <= eventStartMinute
    val eventWeeksMissing = eventRepeat == EventRepeat.Weeks && eventPickedWeeks.isEmpty()
    val canSaveEvent = !eventTitleMissing && !eventTimeInvalid && !eventWeeksMissing

    fun submit() {
        if (isEventMode) {
            eventSubmitted = true
            if (!canSaveEvent) return
            val event = ScheduleEvent(
                id = "event-${UUID.randomUUID()}",
                title = sharedTitle.trim(),
                date = eventDate.toString(),
                startTime = eventStart,
                endTime = eventEnd,
                location = sharedLocation.trim(),
                note = eventNote.trim(),
                colorArgb = eventAppearance.fill,
                colorEndArgb = eventAppearance.fillEnd,
                borderArgb = eventAppearance.border,
            ).withRepeat(eventRepeat, eventRepeatUntil, eventPickedWeeks, weekAnchor)
            onConfirmEvent?.invoke(event)
        } else {
            if (drafts.isNotEmpty()) onConfirmBatch(drafts)
        }
    }

    // A full page rather than a floating card: the save button stays in the top bar while the form scrolls,
    // and the whole page lifts above the keyboard.
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        Surface(modifier = Modifier.fillMaxSize().testTag("add-course-page"), color = MaterialTheme.colorScheme.background) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .windowInsetsPadding(WindowInsets.navigationBars.union(WindowInsets.ime)),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    com.x500x.cursimple.feature.plugin.ui.AppCircleIconButton(onClick = onDismiss, modifier = Modifier.testTag("add-course-close")) {
                        androidx.compose.material3.Icon(
                            androidx.compose.material.icons.Icons.Rounded.Close,
                            contentDescription = stringResource(R.string.schedule_action_cancel),
                        )
                    }
                    Text(
                        text = stringResource(
                            if (initial != null) R.string.schedule_edit_course_title
                            else if (isEventMode) R.string.schedule_event_add_title
                            else if (scheduleType == ScheduleItemType.Exam) R.string.schedule_add_exam_title
                            else R.string.schedule_add_course_title,
                        ),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        modifier = Modifier.weight(1f),
                    )
                    Button(
                        onClick = ::submit,
                        enabled = isEventMode || drafts.isNotEmpty(),
                        modifier = Modifier.testTag("add-course-save"),
                    ) { Text(stringResource(R.string.schedule_action_save), maxLines = 1) }
                }

                if (initial == null && onConfirmEvent != null) {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        AppFilterChip(
                            selected = scheduleType == ScheduleItemType.Course,
                            onClick = { scheduleType = ScheduleItemType.Course },
                            label = { Text(stringResource(R.string.schedule_category_course)) },
                            modifier = Modifier.testTag("add-dialog-type-course"),
                        )
                        AppFilterChip(
                            selected = scheduleType == ScheduleItemType.Exam,
                            onClick = { scheduleType = ScheduleItemType.Exam },
                            label = { Text(stringResource(R.string.schedule_category_exam)) },
                            modifier = Modifier.testTag("add-dialog-type-exam"),
                        )
                        AppFilterChip(
                            selected = scheduleType == ScheduleItemType.Event,
                            onClick = { scheduleType = ScheduleItemType.Event },
                            label = { Text(stringResource(R.string.schedule_category_event)) },
                            modifier = Modifier.testTag("add-dialog-type-event"),
                        )
                    }
                }

                if (contextWeek != null && contextDate != null) {
                    Surface(
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).testTag("add-course-context"),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text = stringResource(
                                    R.string.schedule_add_course_context,
                                    contextWeek,
                                    contextDate.monthValue,
                                    contextDate.dayOfMonth,
                                ),
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.weight(1f),
                            )
                            onPreviewSchedule?.let { preview ->
                                AppOutlinedButton(
                                    onClick = preview,
                                    modifier = Modifier.testTag("add-course-preview"),
                                ) { Text(stringResource(R.string.schedule_add_course_preview)) }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                if (isEventMode) {
                    val reuse = rememberCourseReuseValues(existingCourses)
                    val locationOptions = remember(reuse.locations) { reuse.locations.map { CourseReuseOption(it) } }
                    ScheduleEventEditForm(
                        title = sharedTitle,
                        onTitleChange = { sharedTitle = it },
                        date = eventDate,
                        onDateChange = { eventDate = it },
                        start = eventStart,
                        onStartChange = { eventStart = it },
                        end = eventEnd,
                        onEndChange = { eventEnd = it },
                        location = sharedLocation,
                        onLocationChange = { sharedLocation = it },
                        note = eventNote,
                        onNoteChange = { eventNote = it },
                        repeat = eventRepeat,
                        onRepeatChange = { eventRepeat = it },
                        repeatUntil = eventRepeatUntil,
                        onRepeatUntilChange = { eventRepeatUntil = it },
                        pickedWeeks = eventPickedWeeks,
                        onPickedWeeksChange = { eventPickedWeeks = it },
                        appearance = eventAppearance,
                        onAppearanceChange = { eventAppearance = it },
                        submitted = eventSubmitted,
                        weekAnchor = weekAnchor,
                        weekLimit = maxOf(maxWeekCount, eventPickedWeeks.maxOrNull() ?: 0),
                        locationOptions = locationOptions,
                        modifier = Modifier
                            .weight(1f)
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                    )
                } else {
                    CourseEditFormFields(
                        initial = initial,
                        editMode = editMode,
                        editHint = editHint,
                        copyFrom = copyFrom,
                        copyMode = copyFrom != null,
                        initialCategory = if (scheduleType == ScheduleItemType.Exam) CourseCategory.Exam else CourseCategory.Course,
                        existingCourses = existingCourses,
                        maxNodeCount = maxNodeCount,
                        maxWeekCount = maxWeekCount,
                        showCategorySelector = (initial != null || onConfirmEvent == null),
                        onDraftChange = { courses ->
                            drafts = courses
                            courses.firstOrNull()?.let {
                                sharedTitle = it.title
                                sharedLocation = it.location
                            }
                        },
                        onCategoryChange = { cat ->
                            scheduleType = if (cat == CourseCategory.Exam) ScheduleItemType.Exam else ScheduleItemType.Course
                        },
                        onSelectEvent = if (initial == null && onConfirmEvent != null) {
                            { scheduleType = ScheduleItemType.Event }
                        } else null,
                        modifier = Modifier
                            .weight(1f)
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                        slotTimes = slotTimes,
                        termStartDate = termStartDate,
                        defaultDate = defaultDate,
                    )
                }

            }
        }
    }
}

/**
 * Conflicts are advisory, using tertiary rather than error styling; saving remains available.
 */
@Composable
internal fun CourseConflictWarning(warning: AddCourseConflictWarning) {
    val text = LocalContext.current.addCourseConflictWarningText(warning)
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.tertiaryContainer,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(
                imageVector = Icons.Rounded.Warning,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onTertiaryContainer,
                modifier = Modifier.size(18.dp),
            )
            Text(
                text = text,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onTertiaryContainer,
            )
        }
    }
}
