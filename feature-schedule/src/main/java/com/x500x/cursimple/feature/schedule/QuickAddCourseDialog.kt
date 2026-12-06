package com.x500x.cursimple.feature.schedule

import com.x500x.cursimple.feature.schedule.theme.LocalScheduleAccents
import com.x500x.cursimple.core.kernel.model.DEFAULT_TERM_WEEK_COUNT
import com.x500x.cursimple.feature.plugin.ui.AppAssistChip
import com.x500x.cursimple.feature.plugin.ui.AppFilterChip
import com.x500x.cursimple.feature.plugin.ui.AppOutlinedButton
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.x500x.cursimple.core.kernel.model.ClassSlotTime
import com.x500x.cursimple.core.kernel.model.CourseCategory
import com.x500x.cursimple.core.kernel.model.CourseItem
import com.x500x.cursimple.core.kernel.model.CourseTimeSlot
import com.x500x.cursimple.core.kernel.model.ScheduleEvent
import com.x500x.cursimple.feature.schedule.time.LocalAppZone
import com.x500x.cursimple.feature.schedule.time.today
import java.time.LocalDate
import java.util.UUID

/**
 * Quick-add fixes the tapped day and defaults to its periods; typed times can replace them.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun QuickAddCourseDialog(
    dayOfWeek: Int,
    startNode: Int,
    endNode: Int,
    existingCourses: List<CourseItem> = emptyList(),
    maxWeekCount: Int = DEFAULT_TERM_WEEK_COUNT,
    slotLabel: String? = null,
    slotTimes: List<ClassSlotTime> = emptyList(),
    defaultDate: LocalDate? = null,
    termStartDate: LocalDate? = null,
    onDismiss: () -> Unit,
    onConfirm: (CourseItem) -> Unit,
    onConfirmEvent: ((ScheduleEvent) -> Unit)? = null,
    onConfirmBatch: (List<CourseItem>) -> Unit = { courses -> courses.forEach(onConfirm) },
) {
    var scheduleType by rememberSaveable { mutableStateOf(ScheduleItemType.Course) }
    val isEventMode = scheduleType == ScheduleItemType.Event && onConfirmEvent != null

    val reuse = rememberCourseReuseValues(existingCourses)
    var title by rememberSaveable { mutableStateOf("") }
    var weekTitlesRaw by rememberSaveable { mutableStateOf("") }
    var pickingWeekTitles by rememberSaveable { mutableStateOf(false) }
    var location by rememberSaveable { mutableStateOf("") }
    var weekLocationsRaw by rememberSaveable { mutableStateOf("") }
    var pickingWeekLocations by rememberSaveable { mutableStateOf(false) }
    var teacher by rememberSaveable { mutableStateOf("") }
    var weekTeachersRaw by rememberSaveable { mutableStateOf("") }
    var pickingWeekTeachers by rememberSaveable { mutableStateOf(false) }
    // Leave new-course weeks unset rather than assuming current-to-term-end coverage.
    var startWeekText by rememberSaveable { mutableStateOf("") }
    var endWeekText by rememberSaveable { mutableStateOf("") }
    var parity by rememberSaveable { mutableStateOf(WeekParity.All) }
    var customWeeksRaw by rememberSaveable { mutableStateOf("") }
    var pickingWeeks by rememberSaveable { mutableStateOf(false) }
    var category by rememberSaveable { mutableStateOf(CourseCategory.Course) }
    var byClock by rememberSaveable { mutableStateOf(false) }
    val periods = remember(slotTimes, endNode) { coursePeriodSlots(slotTimes, maxOf(8, endNode)) }
    var selectedStartNode by rememberSaveable(startNode) { mutableIntStateOf(startNode) }
    var selectedEndNode by rememberSaveable(endNode) { mutableIntStateOf(endNode) }
    var selectedDays by rememberSaveable(dayOfWeek) { mutableStateOf(listOf(dayOfWeek)) }
    val zone = LocalAppZone.current
    val eventDateDefault = remember(defaultDate, dayOfWeek, zone) {
        defaultDate ?: zone.today().let { today ->
            today.plusDays(Math.floorMod(dayOfWeek - today.dayOfWeek.value, 7).toLong())
        }
    }
    var byDate by rememberSaveable { mutableStateOf(false) }
    var pickedDates by rememberSaveable { mutableStateOf(emptyList<LocalDate>()) }
    var dateTimeOverrides by remember { mutableStateOf(emptyMap<Long, CourseTimeSlot>()) }
    var selectedDatesForTime by remember { mutableStateOf(emptyList<LocalDate>()) }
    val tappedClock = remember(slotTimes, startNode, endNode) { clockForNodes(slotTimes, startNode, endNode) }
    var clockStart by rememberSaveable { mutableIntStateOf(tappedClock?.first ?: DEFAULT_CLOCK_START) }
    var clockEnd by rememberSaveable { mutableIntStateOf(tappedClock?.second ?: (DEFAULT_CLOCK_START + DEFAULT_CLOCK_LENGTH)) }
    // Typed times move the course to the periods they overlap; the tapped cell is only the default.
    val clockValid = clockEnd > clockStart
    val clockNodes = if (byClock && clockValid) nodesForClock(slotTimes, clockStart, clockEnd) else null
    val nodes = clockNodes ?: (selectedStartNode to selectedEndNode)
    val defaultCourseTime = CourseTimeSlot(dayOfWeek, nodes.first, nodes.second)
    val dateSplits = if (byDate) splitCourseDates(
        dates = pickedDates,
        dateTimes = dateTimeOverrides,
        defaultTime = defaultCourseTime,
        termStart = termStartDate,
        maxWeekCount = maxWeekCount,
    ) else emptyList()

    val titleTrimmed = title.trim()
    val weekTitlesMap = remember(weekTitlesRaw) { decodeWeekLocations(weekTitlesRaw) }
    val weekLocationsMap = remember(weekLocationsRaw) { decodeWeekLocations(weekLocationsRaw) }
    val weekTeachersMap = remember(weekTeachersRaw) { decodeWeekLocations(weekTeachersRaw) }
    val startWeek = startWeekText.toIntOrNull()
    val endWeek = endWeekText.toIntOrNull()
    val customWeeks = remember(customWeeksRaw, maxWeekCount) { decodeCustomWeeks(customWeeksRaw, maxWeekCount) }
    val recurringWeeks = if (parity == WeekParity.Custom) {
        customWeeks.takeIf { it.isNotEmpty() }
    } else {
        manualCourseWeeksOrNull(startWeek, endWeek, parity, maxWeekCount)
    }
    val weeksByDay = if (byDate) courseWeeksByDate(termStartDate, pickedDates, maxWeekCount)
        else recurringWeeks?.let { selectedDays.sorted().associateWith { _ -> it } }.orEmpty()
    val weeks = if (byDate) weeksByDay.values.flatten().distinct().sorted().takeIf { it.isNotEmpty() } else recurringWeeks
    val canSave = titleTrimmed.isNotBlank() && weeksByDay.isNotEmpty() && (!byClock || clockValid)
    val courseTimings = if (byDate) dateSplits else weeksByDay.map { (day, dayWeeks) ->
        CourseDateSplit(day, defaultCourseTime.copy(dayOfWeek = day), dayWeeks)
    }
    val conflictWarning = remember(existingCourses, courseTimings, category, maxWeekCount) {
        addCourseConflictWarning(
            courseTimings.flatMap { timing ->
                draftCourseConflicts(
                    existingCourses = existingCourses,
                    dayOfWeek = timing.dayOfWeek,
                    startNode = timing.time.startNode,
                    endNode = timing.time.endNode,
                    weeks = timing.weeks,
                    category = category,
                    maxWeekCount = maxWeekCount,
                )
            },
        )
    }

    // Event state
    var eventDate by rememberSaveable { mutableStateOf(eventDateDefault) }
    var eventStart by rememberSaveable {
        mutableStateOf(tappedClock?.first?.let { minuteText(it) } ?: "08:00")
    }
    var eventEnd by rememberSaveable {
        mutableStateOf(tappedClock?.second?.let { minuteText(it) } ?: "09:35")
    }
    var eventNote by rememberSaveable { mutableStateOf("") }
    var eventRepeat by rememberSaveable { mutableStateOf(EventRepeat.Once) }
    var eventRepeatUntil by rememberSaveable { mutableStateOf<String?>(null) }
    val weekAnchor = remember { eventWeekAnchor(termStartDate, eventDateDefault) }
    var eventPickedWeeks by rememberSaveable { mutableStateOf(emptyList<Int>()) }
    var eventAppearance by rememberSaveable(stateSaver = ItemAppearanceSaver) { mutableStateOf(ItemAppearance()) }
    var courseAppearance by rememberSaveable(stateSaver = ItemAppearanceSaver) { mutableStateOf(ItemAppearance()) }
    var eventSubmitted by remember { mutableStateOf(false) }
    var eventSaving by remember { mutableStateOf(false) }

    val eventStartMinute = clockMinute(eventStart)
    val eventEndMinute = clockMinute(eventEnd)
    val eventTitleMissing = titleTrimmed.isBlank()
    val eventTimeInvalid = eventStartMinute == null || eventEndMinute == null || eventEndMinute <= eventStartMinute
    val eventWeeksMissing = eventRepeat == EventRepeat.Weeks && eventPickedWeeks.isEmpty()
    val canSaveEvent = !eventTitleMissing && !eventTimeInvalid && !eventWeeksMissing

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        KeepDialogAboveKeyboard()
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 24.dp)
                .heightIn(max = (androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp * 0.88f).dp),
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 4.dp,
        ) {
            Column(modifier = Modifier.padding(20.dp)) {
                Text(
                    text = stringResource(
                        if (isEventMode) R.string.schedule_event_add_title
                        else if (scheduleType == ScheduleItemType.Exam) R.string.schedule_quick_add_exam_title
                        else R.string.schedule_quick_add_title
                    ),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold,
                )

                if (onConfirmEvent != null) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        AppFilterChip(
                            selected = scheduleType == ScheduleItemType.Course,
                            onClick = {
                                scheduleType = ScheduleItemType.Course
                                category = CourseCategory.Course
                            },
                            label = { Text(stringResource(R.string.schedule_category_course)) },
                            modifier = Modifier.testTag("quick-add-type-course"),
                        )
                        AppFilterChip(
                            selected = scheduleType == ScheduleItemType.Exam,
                            onClick = {
                                scheduleType = ScheduleItemType.Exam
                                category = CourseCategory.Exam
                            },
                            label = { Text(stringResource(R.string.schedule_category_exam)) },
                            modifier = Modifier.testTag("quick-add-type-exam"),
                        )
                        AppFilterChip(
                            selected = scheduleType == ScheduleItemType.Event,
                            onClick = { scheduleType = ScheduleItemType.Event },
                            label = { Text(stringResource(R.string.schedule_category_event)) },
                            modifier = Modifier.testTag("quick-add-type-event"),
                        )
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))

                if (isEventMode) FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    AppAssistChip(
                        onClick = {},
                        enabled = false,
                        label = { Text(stringResource(scheduleWeekdayFullRes(dayOfWeek))) },
                        colors = AssistChipDefaults.assistChipColors(
                            disabledContainerColor = if (isEventMode) {
                                MaterialTheme.colorScheme.surfaceVariant
                            } else {
                                MaterialTheme.colorScheme.primaryContainer
                            },
                            disabledLabelColor = if (isEventMode) {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            } else {
                                MaterialTheme.colorScheme.onPrimaryContainer
                            },
                        ),
                    )
                    AppAssistChip(
                        onClick = {},
                        enabled = false,
                        label = {
                            val slotText = if (byClock) "${formatMinuteOfDay(clockStart)}–${formatMinuteOfDay(clockEnd)}"
                            else slotLabel
                                ?: if (startNode == endNode) stringResource(R.string.schedule_node_single, startNode)
                                else stringResource(R.string.schedule_node_range, startNode, endNode)
                            Text(
                                if (isEventMode) stringResource(R.string.schedule_event_preset_from_slot, slotText)
                                else slotText
                            )
                        },
                        colors = AssistChipDefaults.assistChipColors(
                            disabledContainerColor = if (isEventMode) {
                                MaterialTheme.colorScheme.surfaceVariant
                            } else {
                                MaterialTheme.colorScheme.primaryContainer
                            },
                            disabledLabelColor = if (isEventMode) {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            } else {
                                MaterialTheme.colorScheme.onPrimaryContainer
                            },
                        ),
                    )
                }

                Spacer(modifier = Modifier.height(14.dp))

                if (isEventMode) {
                    ScheduleEventEditForm(
                        title = title,
                        onTitleChange = { title = it },
                        date = eventDate,
                        onDateChange = { eventDate = it },
                        start = eventStart,
                        onStartChange = { eventStart = it },
                        end = eventEnd,
                        onEndChange = { eventEnd = it },
                        location = location,
                        onLocationChange = { location = it },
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
                        locationOptions = remember(reuse.locations) { reuse.locations.map { CourseReuseOption(it) } },
                        modifier = Modifier
                            .weight(1f, fill = false)
                            .verticalScroll(rememberScrollState()),
                    )
                } else {
                    Column(
                        modifier = Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        CourseTitleField(
                            value = title,
                            onChange = { title = it },
                            courses = reuse.courses,
                            onReuse = { course ->
                                title = course.title.trim()
                                teacher = course.teacher.trim()
                                location = course.location.trim()
                            },
                            weekTitles = weekTitlesMap,
                            onPickWeekTitles = { pickingWeekTitles = true },
                        )
                        if (onConfirmEvent == null) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                AppAssistChip(
                                    onClick = {
                                        category = CourseCategory.Course
                                        scheduleType = ScheduleItemType.Course
                                    },
                                    label = { Text(stringResource(R.string.schedule_category_course)) },
                                    colors = AssistChipDefaults.assistChipColors(
                                        containerColor = if (category == CourseCategory.Course) {
                                            MaterialTheme.colorScheme.primaryContainer
                                        } else {
                                            MaterialTheme.colorScheme.surfaceVariant
                                        },
                                        labelColor = if (category == CourseCategory.Course) {
                                            MaterialTheme.colorScheme.onPrimaryContainer
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        },
                                    ),
                                )
                                AppAssistChip(
                                    onClick = {
                                        category = CourseCategory.Exam
                                        scheduleType = ScheduleItemType.Exam
                                    },
                                    label = { Text(stringResource(R.string.schedule_category_exam)) },
                                    colors = AssistChipDefaults.assistChipColors(
                                        containerColor = if (category == CourseCategory.Exam) {
                                            MaterialTheme.colorScheme.errorContainer
                                        } else {
                                            MaterialTheme.colorScheme.surfaceVariant
                                        },
                                        labelColor = if (category == CourseCategory.Exam) {
                                            MaterialTheme.colorScheme.onErrorContainer
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        },
                                    ),
                                )
                            }
                        }

                        CourseDateMode(
                            byDate = byDate,
                            onModeChange = { byDate = it },
                            dates = pickedDates,
                            defaultDate = eventDateDefault,
                            termStart = termStartDate,
                            maxWeekCount = maxWeekCount,
                            onDatesChange = { dates ->
                                pickedDates = dates
                                selectedDatesForTime = selectedDatesForTime.filter { it in dates }
                            },
                            dateTimes = dateTimeOverrides,
                            defaultTime = defaultCourseTime,
                            datesBeingEdited = selectedDatesForTime,
                            onSetSelectedDates = { selectedDatesForTime = it },
                        )
                        if (!byDate) CourseWeeksSection(
                            parity = parity,
                            onParityChange = { p ->
                                parity = p
                                if (p == WeekParity.Custom) {
                                    if (customWeeksRaw.isBlank()) {
                                        customWeeksRaw = encodeCustomWeeks(
                                            manualCourseWeeksOrNull(startWeek, endWeek, WeekParity.All, maxWeekCount).orEmpty(),
                                        )
                                    }
                                    pickingWeeks = true
                                }
                            },
                            startWeekText = startWeekText,
                            onStartWeekChange = { startWeekText = it },
                            endWeekText = endWeekText,
                            onEndWeekChange = { endWeekText = it },
                            customWeeks = customWeeks,
                            onEditCustomWeeks = { pickingWeeks = true },
                            weeks = weeks,
                            maxWeekCount = maxWeekCount,
                        )
                        CourseFormSection(title = stringResource(R.string.schedule_add_course_time_label)) {
                            if (!byDate) {
                                WeekdaySelector(
                                    selectedDays = selectedDays,
                                    multiSelect = true,
                                    onSelect = { day ->
                                        selectedDays = if (day in selectedDays) selectedDays - day else selectedDays + day
                                    },
                                )
                                Text(
                                    stringResource(R.string.schedule_course_pick_weekdays),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            CourseTimeModeChips(byClock = byClock, onByClock = { useClock ->
                                if (useClock && !byClock) {
                                    clockForNodes(slotTimes, selectedStartNode, selectedEndNode)?.let { (start, end) ->
                                        clockStart = start
                                        clockEnd = end
                                    }
                                }
                                if (!useClock && byClock) clockNodes?.let { (start, end) ->
                                    selectedStartNode = start
                                    selectedEndNode = end
                                }
                                byClock = useClock
                            })
                            val selectedTime = selectedDatesForTime.firstOrNull()?.let { dateTimeOverrides[it.toEpochDay()] ?: defaultCourseTime }
                            if (byDate && selectedDatesForTime.isNotEmpty() && selectedTime != null) {
                                Text(
                                    stringResource(R.string.schedule_course_setting_selected_dates, selectedDatesForTime.size),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                                CoursePeriodRangeFields(periods, selectedTime.startNode, selectedTime.endNode) { start, end ->
                                    dateTimeOverrides = dateTimeOverrides + selectedDatesForTime.associate { date ->
                                        date.toEpochDay() to CourseTimeSlot(date.dayOfWeek.value, start, end)
                                    }
                                }
                            } else if (byClock) CourseClockFields(clockStart, clockEnd, onStartChange = { clockStart = it }, onEndChange = { clockEnd = it })
                            else CoursePeriodRangeFields(periods, selectedStartNode, selectedEndNode) { start, end ->
                                selectedStartNode = start
                                selectedEndNode = end
                            }
                        }

                        CourseFormSection(title = stringResource(R.string.schedule_course_place_section)) {
                            CourseLocationField(
                                location = location,
                                onLocationChange = { location = it },
                                weekLocations = weekLocationsMap,
                                onPickWeekLocations = { pickingWeekLocations = true },
                                suggestions = reuse.locations,
                            )
                            CourseTeacherField(
                                teacher = teacher,
                                onTeacherChange = { teacher = it },
                                weekTeachers = weekTeachersMap,
                                onPickWeekTeachers = { pickingWeekTeachers = true },
                                suggestions = reuse.teachers,
                            )
                        }

                        conflictWarning?.let { CourseConflictWarning(warning = it) }

                        ItemAppearanceSection(
                            appearance = courseAppearance,
                            onChange = { courseAppearance = it },
                            autoColor = courseColor(title, LocalScheduleAccents.current.coursePalette).container,
                            previewTitle = title,
                        )
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                ) {
                    AppOutlinedButton(onClick = onDismiss) { Text(stringResource(R.string.schedule_action_cancel)) }
                    Spacer(modifier = Modifier.width(8.dp))
                    Button(
                        enabled = if (isEventMode) canSubmitEvent(eventSaving, canSaveEvent) else canSave,
                        onClick = {
                            if (isEventMode) {
                                eventSubmitted = true
                                if (!canSaveEvent) return@Button
                                if (eventSaving) return@Button
                                eventSaving = true
                                val event = ScheduleEvent(
                                    id = "event-${UUID.randomUUID()}",
                                    title = titleTrimmed,
                                    date = eventDate.toString(),
                                    startTime = eventStart,
                                    endTime = eventEnd,
                                    location = location.trim(),
                                    note = eventNote.trim(),
                                    colorArgb = eventAppearance.fill,
                                    colorEndArgb = eventAppearance.fillEnd,
                                    borderArgb = eventAppearance.border,
                                ).withRepeat(eventRepeat, eventRepeatUntil, eventPickedWeeks, weekAnchor)
                                onConfirmEvent?.invoke(event)
                            } else {
                            val courses = courseTimings.map { split ->
                                val useClock = byClock && split.time.copy(dayOfWeek = dayOfWeek) == defaultCourseTime
                                CourseItem(
                                    id = "manual-" + UUID.randomUUID().toString().take(12),
                                    title = titleTrimmed,
                                    teacher = teacher.trim(),
                                    weekTeachers = weekTeachersMap.selectedWeekValues(split.weeks),
                                    location = location.trim(),
                                    weekLocations = weekLocationsMap.selectedWeekValues(split.weeks),
                                    weekTitles = weekTitlesMap.selectedWeekValues(split.weeks),
                                    weeks = split.weeks,
                                    category = category,
                                    time = split.time,
                                    reminderStartTime = formatMinuteOfDay(clockStart).takeIf { useClock },
                                    reminderEndTime = formatMinuteOfDay(clockEnd).takeIf { useClock },
                                    colorArgb = courseAppearance.fill,
                                    colorEndArgb = courseAppearance.fillEnd,
                                    borderArgb = courseAppearance.border,
                                )
                            }
                            onConfirmBatch(courses)
                        }
                    },
                ) { Text(stringResource(R.string.schedule_action_save)) }
                }
            }
        }
    }

    if (pickingWeeks) {
        WeekMatrixDialog(
            maxWeekCount = maxWeekCount,
            selected = customWeeks.toSet(),
            onConfirm = { picked ->
                customWeeksRaw = encodeCustomWeeks(picked)
                pickingWeeks = false
            },
            onDismiss = { pickingWeeks = false },
        )
    }

    if (pickingWeekTitles) {
        WeekTitleDialog(
            weeks = weeks ?: (1..maxWeekCount).toList(),
            courseTitle = title.trim(),
            baseTitle = title.trim(),
            weekTitles = weekTitlesMap,
            suggestions = reuse.courses.map { it.title }.distinct(),
            onConfirm = { values ->
                weekTitlesRaw = encodeWeekLocations(values)
                pickingWeekTitles = false
            },
            onDismiss = { pickingWeekTitles = false },
        )
    }

    if (pickingWeekTeachers) {
        WeekTeacherDialog(
            weeks = weeks ?: (1..maxWeekCount).toList(),
            courseTitle = title.trim(),
            baseTeacher = teacher.trim(),
            weekTeachers = weekTeachersMap,
            suggestions = reuse.teachers,
            onConfirm = { values ->
                weekTeachersRaw = encodeWeekLocations(values)
                pickingWeekTeachers = false
            },
            onDismiss = { pickingWeekTeachers = false },
        )
    }

    if (pickingWeekLocations) {
        WeekLocationDialog(
            weeks = weeks ?: (1..maxWeekCount).toList(),
            courseTitle = title.trim(),
            baseLocation = location.trim(),
            weekLocations = weekLocationsMap,
            suggestions = reuse.locations,
            onConfirm = { values ->
                weekLocationsRaw = encodeWeekLocations(values)
                pickingWeekLocations = false
            },
            onDismiss = { pickingWeekLocations = false },
        )
    }
}
