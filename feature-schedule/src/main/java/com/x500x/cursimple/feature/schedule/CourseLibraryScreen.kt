package com.x500x.cursimple.feature.schedule

import androidx.activity.compose.BackHandler
import com.x500x.cursimple.feature.plugin.ui.AppMotion
import com.x500x.cursimple.feature.plugin.ui.AppMotion.sharedAxisX
import androidx.compose.animation.AnimatedContent
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.rememberModalBottomSheetState
import com.x500x.cursimple.feature.plugin.ui.AppModalBottomSheet
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.StickyNote2
import androidx.compose.material.icons.rounded.Add
import androidx.compose.foundation.shape.CircleShape
import com.x500x.cursimple.core.data.note.COURSE_NOTE_MAX_LENGTH
import com.x500x.cursimple.core.data.note.CourseNote
import com.x500x.cursimple.core.data.note.CourseNoteIndex
import com.x500x.cursimple.core.data.note.CourseNoteInput
import com.x500x.cursimple.core.data.note.courseNoteLength
import com.x500x.cursimple.core.data.note.validateCourseNote
import com.x500x.cursimple.feature.plugin.ui.AppOutlinedTextField
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Place
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.automirrored.rounded.EventNote
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.x500x.cursimple.core.kernel.model.CourseCategory
import com.x500x.cursimple.core.kernel.model.CourseItem
import com.x500x.cursimple.core.kernel.model.CourseTimeSlot
import com.x500x.cursimple.core.kernel.model.ScheduleEvent
import com.x500x.cursimple.core.kernel.model.weekdayNameRes
import com.x500x.cursimple.feature.plugin.ui.AppAssistChip
import com.x500x.cursimple.feature.plugin.ui.AppAtomicText
import com.x500x.cursimple.feature.plugin.ui.AppCircleIconButton
import com.x500x.cursimple.feature.plugin.ui.AppFilterChip
import com.x500x.cursimple.feature.plugin.ui.rememberAppHaptics
import com.x500x.cursimple.feature.plugin.ui.AppOutlinedButton
import com.x500x.cursimple.feature.plugin.ui.AppSearchField
import com.x500x.cursimple.feature.plugin.ui.pressFeedback
import com.x500x.cursimple.feature.schedule.time.LocalAppZone
import com.x500x.cursimple.feature.schedule.time.today
import java.time.LocalDate
import androidx.compose.foundation.interaction.MutableInteractionSource
import com.x500x.cursimple.feature.plugin.ui.AppAlertDialog
import com.x500x.cursimple.feature.plugin.ui.AppDialogPrimaryButton
import com.x500x.cursimple.feature.plugin.ui.AppDialogSecondaryButton
import com.x500x.cursimple.feature.plugin.ui.AppDialogDangerButton
import com.x500x.cursimple.feature.plugin.ui.AppDialogTone
import androidx.compose.material.icons.rounded.OpenWith

private const val COMPACT_HEADER_MAX_HEIGHT_DP = 500

internal fun libraryTabMovesForward(initial: LibraryTab, target: LibraryTab): Boolean =
    target == LibraryTab.Events && initial == LibraryTab.Courses

/** Searchable term-wide course list with reversible manual overrides for plugin courses. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun CourseLibraryScreen(
    entries: List<CourseLibraryEntry>,
    grid: Boolean,
    columnDayOfWeeks: List<Int>,
    onAddCourses: (List<CourseItem>) -> Unit,
    onUpdateCourses: (List<CourseItem>, (Boolean) -> Unit) -> Unit,
    onRemoveCourse: (String) -> Unit,
    maxNodeCount: Int,
    maxWeekCount: Int,
    termStartDate: LocalDate? = null,
    slotTimes: List<com.x500x.cursimple.core.kernel.model.ClassSlotTime> = emptyList(),
    /** Deleted-course tombstones enable the restoration entry point. */
    hiddenCourses: List<CourseItem> = emptyList(),
    onRestoreCourse: (String) -> Unit = {},
    onPurgeCourse: (String) -> Unit = {},
    /** Courses deleted by hand and kept for restore. */
    deletedCourses: List<com.x500x.cursimple.core.data.DeletedCourse> = emptyList(),
    onRestoreDeleted: (String) -> Unit = {},
    onClearRecycleBin: () -> Unit = {},
    onSetReminder: (CourseItem) -> Unit = {},
    events: List<ScheduleEvent> = emptyList(),
    onSaveEvent: (ScheduleEvent) -> Unit = {},
    onRemoveEvent: (String) -> Unit = {},
    onRemoveCourses: (Set<String>) -> Unit,
    onRemoveEvents: (Set<String>) -> Unit,
    onReorderEvents: (List<String>) -> Unit,
    eventCustomOrder: Boolean,
    eventOrderSaving: Boolean,
    libraryTermId: String,
    courseNotes: CourseNoteIndex = CourseNoteIndex(),
    onSaveCourseNote: (CourseItem, String, LocalDate?) -> Unit = { _, _, _ -> },
    modifier: Modifier = Modifier,
) {
    val haptics = rememberAppHaptics()
    val focus = LocalFocusManager.current
    var tab by rememberSaveable { mutableStateOf(LibraryTab.Courses) }
    val courseSearch = rememberSaveable(libraryTermId) { mutableStateOf("") }
    val eventSearch = rememberSaveable(libraryTermId) { mutableStateOf("") }
    var query by if (tab == LibraryTab.Courses) courseSearch else eventSearch
    val courseQuery = courseSearch.value.trim()
    val eventQuery = eventSearch.value.trim()
    var selection by remember(libraryTermId) { mutableStateOf(emptySet<String>()) }
    var batchDelete by remember(libraryTermId) { mutableStateOf<Set<String>?>(null) }
    var selectedEventSourceNames by rememberSaveable(libraryTermId) {
        mutableStateOf(EventSourceKind.entries.map { it.name })
    }
    var eventEditing by remember { mutableStateOf<ScheduleEvent?>(null) }
    var addingEvent by remember { mutableStateOf(false) }
    val appZone = LocalAppZone.current
    val today = remember(appZone) { appZone.today() }
    if (addingEvent || eventEditing != null) {
        ScheduleEventEditorDialog(
            initial = eventEditing,
            defaultDate = today,
            onDismiss = {
                addingEvent = false
                eventEditing = null
            },
            onSave = { event ->
                onSaveEvent(event)
                addingEvent = false
                eventEditing = null
                tab = LibraryTab.Events
            },
            termStartDate = termStartDate,
            maxWeekCount = maxWeekCount,
        )
    }
    val orderedEvents = remember(events, today, eventCustomOrder) {
        if (eventCustomOrder) events else chronologicalLibraryEvents(events, today)
    }
    val showEventSourceFilters = remember(events) {
        events.any { it.eventSourceKind() == EventSourceKind.Plugin }
    }
    val selectedEventSources = remember(selectedEventSourceNames) {
        selectedEventSourceNames.mapNotNull { name -> EventSourceKind.entries.firstOrNull { it.name == name } }.toSet()
    }
    val sourceMatchedEvents = remember(orderedEvents, selectedEventSources, showEventSourceFilters) {
        if (showEventSourceFilters) filterLibraryEvents(orderedEvents, selectedEventSources) else orderedEvents
    }
    val matchedEvents = remember(sourceMatchedEvents, eventQuery) {
        if (eventQuery.isEmpty()) sourceMatchedEvents else sourceMatchedEvents.filter { matchesEventQuery(it, eventQuery) }
    }
    var sortMode by rememberSaveable { mutableStateOf(CourseSortMode.ByWeekday) }
    var filters by rememberSaveable(libraryTermId) { mutableStateOf(CourseLibraryFilters()) }
    var editing by remember(libraryTermId) { mutableStateOf<CourseEditTarget?>(null) }
    var adding by remember { mutableStateOf(false) }
    var pendingDelete by remember { mutableStateOf<CourseLibraryEntry?>(null) }
    var pendingRestore by remember { mutableStateOf<CourseLibraryEntry?>(null) }
    var moving by remember { mutableStateOf<CourseItem?>(null) }
    var pendingMove by remember { mutableStateOf<Pair<CourseItem, CourseTimeSlot>?>(null) }
    var showHidden by rememberSaveable { mutableStateOf(false) }
    var pendingPurge by remember { mutableStateOf<CourseItem?>(null) }
    var showBin by remember { mutableStateOf(false) }
    var pendingBinRestore by remember { mutableStateOf<Pair<String, CourseItem>?>(null) }
    var pendingClearBin by remember { mutableStateOf(false) }
    var binDetail by remember { mutableStateOf<Pair<String, CourseItem>?>(null) }
    var onlyNoted by rememberSaveable(libraryTermId) { mutableStateOf(false) }
    var editingNoteTarget by remember { mutableStateOf<Pair<CourseItem, CourseNote>?>(null) }

    val allCourses = remember(entries) { entries.map { it.course } }
    val notedIds = remember(entries, courseNotes) {
        if (courseNotes.byCourseId.isEmpty() && courseNotes.sessionNotesByCourseId.isEmpty()) emptySet()
        else buildSet { for (entry in entries) if (courseNotes.hasNote(entry.course.id)) add(entry.course.id) }
    }
    val notedEntryCount = notedIds.size
    LaunchedEffect(notedEntryCount) {
        if (notedEntryCount == 0 && onlyNoted) onlyNoted = false
    }
    val noteMatches = remember(notedIds, courseQuery, courseNotes) {
        if (courseQuery.isEmpty() || notedIds.isEmpty()) emptySet() else notedIds.filterTo(hashSetOf()) { id ->
            courseNotes.textOf(id).contains(courseQuery, ignoreCase = true) ||
                courseNotes.sessionNotesOf(id).any {
                    it.text.contains(courseQuery, ignoreCase = true) || it.sessionDate.orEmpty().contains(courseQuery)
                }
        }
    }
    val catalog = remember(entries, sortMode, columnDayOfWeeks) {
        prepareCourseCatalog(entries, sortMode, columnDayOfWeeks)
    }
    val totalCards = catalog.size
    val cards = remember(catalog, filters, courseQuery, noteMatches, onlyNoted, notedIds) {
        filterCourseCards(catalog, filters, courseQuery, noteMatches, onlyNoted, notedIds)
    }
    val searchResults = remember(entries, courseQuery, noteMatches, onlyNoted, notedIds) {
        if (!onlyNoted && courseQuery.isEmpty()) entries else entries.filter { entry ->
            (!onlyNoted || entry.course.id in notedIds) &&
                (entry.course.id in noteMatches || matchesCourseQuery(entry.course, courseQuery))
        }
    }
    val courseListState = rememberSaveable(libraryTermId, courseQuery, filters, onlyNoted, sortMode, saver = LazyGridState.Saver) {
        LazyGridState()
    }
    val matchingIds = remember(tab, cards, matchedEvents, selection.isEmpty()) {
        when {
            selection.isEmpty() -> emptySet()
            tab == LibraryTab.Courses -> buildSet { cards.forEach { group -> group.entries.forEach { add(it.course.id) } } }
            else -> matchedEvents.mapTo(hashSetOf()) { it.id }
        }
    }
    val selectedIds = remember(selection, matchingIds) {
        if (matchingIds.containsAll(selection)) selection else selection.intersect(matchingIds)
    }
    val selecting = selectedIds.isNotEmpty()
    if (selectedIds !== selection) LaunchedEffect(selectedIds) { selection = selectedIds }

    // Register on entry so this handler takes precedence over the host page's Back action.
    if (selecting) {
        BackHandler { selection = emptySet() }
    }
    val toggleSelection = { ids: Set<String> ->
        selection = if (selectedIds.containsAll(ids)) selectedIds - ids else selectedIds + ids
    }
    batchDelete?.let { ids ->
        val courses = tab == LibraryTab.Courses
        AppAlertDialog(
            onDismissRequest = { batchDelete = null },
            tone = AppDialogTone.Danger,
            icon = { Icon(Icons.Rounded.DeleteOutline, contentDescription = null, modifier = Modifier.size(22.dp)) },
            title = { Text(stringResource(R.string.library_management_delete_selected)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        pluralStringResource(
                            if (courses) R.plurals.library_management_delete_courses else R.plurals.library_management_delete_events,
                            ids.size,
                            ids.size,
                        ),
                    )
                    if (courses && entries.any { it.course.id in ids && it.course.hasWeekSettings() }) {
                        Text(stringResource(R.string.schedule_library_delete_weeks_hint))
                    }
                }
            },
            confirmButton = {
                AppDialogDangerButton(
                    modifier = Modifier.testTag("library-confirm-delete"),
                    onClick = {
                        if (courses) onRemoveCourses(ids) else onRemoveEvents(ids)
                        batchDelete = null
                        selection = emptySet()
                    },
                ) { Text(stringResource(R.string.schedule_action_delete)) }
            },
            dismissButton = {
                AppDialogSecondaryButton(
                    onClick = { batchDelete = null },
                    modifier = Modifier.testTag("library-cancel-delete"),
                ) {
                    Text(stringResource(R.string.schedule_action_cancel))
                }
            },
        )
    }

    if (adding || editing != null) {
        val target = editing
        val initial = target?.initial
        AddCourseDialog(
            onDismiss = { adding = false; editing = null },
            editMode = target?.mode ?: CourseEditMode.Slot,
            editHint = target?.hint(),
            onConfirm = { onUpdateCourses(listOf(it)) {} },
            onConfirmBatch = { courses ->
                if (target == null) {
                    onAddCourses(courses)
                    adding = false
                    editing = null
                } else {
                    onUpdateCourses(target.save(courses.single())) { ok ->
                        if (ok) {
                            adding = false
                            editing = null
                        }
                    }
                }
            },
            onConfirmEvent = if (initial == null) { event ->
                onSaveEvent(event)
                adding = false
                tab = LibraryTab.Events
            } else null,
            existingCourses = allCourses.filterNot { it.id == initial?.id },
            maxNodeCount = maxNodeCount,
            slotTimes = slotTimes,
            maxWeekCount = maxWeekCount,
            initial = initial,
            termStartDate = termStartDate,
        )
    }

    pendingDelete?.let { target ->
        AppAlertDialog(
            onDismissRequest = { pendingDelete = null },
            tone = AppDialogTone.Danger,
            icon = { Icon(Icons.Rounded.DeleteOutline, contentDescription = null, modifier = Modifier.size(22.dp)) },
            title = { Text(stringResource(R.string.schedule_library_delete_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(R.string.schedule_library_delete_body, target.course.title))
                    if (target.course.hasWeekSettings()) {
                        Text(stringResource(R.string.schedule_library_delete_weeks_hint))
                    }
                }
            },
            confirmButton = {
                AppDialogDangerButton(onClick = {
                    onRemoveCourse(target.course.id)
                    pendingDelete = null
                }) { Text(stringResource(R.string.schedule_library_delete_confirm)) }
            },
            dismissButton = {
                AppDialogSecondaryButton(onClick = { pendingDelete = null }) {
                    Text(stringResource(R.string.schedule_library_delete_cancel))
                }
            },
        )
    }

    // Removing a manual override reveals the plugin original; label this as restoration.
    pendingRestore?.let { target ->
        AppAlertDialog(
            onDismissRequest = { pendingRestore = null },
            icon = { Icon(Icons.Rounded.Restore, contentDescription = null, modifier = Modifier.size(22.dp)) },
            title = { Text(stringResource(R.string.schedule_library_restore_title)) },
            text = { Text(stringResource(R.string.schedule_library_restore_body, target.course.title)) },
            confirmButton = {
                AppDialogPrimaryButton(onClick = {
                    onRestoreCourse(target.course.id)
                    pendingRestore = null
                }) { Text(stringResource(R.string.schedule_library_restore_confirm)) }
            },
            dismissButton = {
                AppDialogSecondaryButton(onClick = { pendingRestore = null }) {
                    Text(stringResource(R.string.schedule_library_delete_cancel))
                }
            },
        )
    }

    if (showBin) {
        val binCount = deletedCourses.size + hiddenCourses.size
        AppAlertDialog(
            onDismissRequest = { showBin = false },
            icon = { Icon(Icons.Rounded.DeleteOutline, contentDescription = null, modifier = Modifier.size(22.dp)) },
            title = { Text(stringResource(R.string.schedule_library_bin_title, binCount)) },
            text = {
                Column(
                    modifier = Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    if (binCount == 0) {
                        Text(stringResource(R.string.schedule_library_bin_empty), style = MaterialTheme.typography.bodyMedium)
                    }
                    deletedCourses.forEach { deleted ->
                        BinRow(
                            course = deleted.course,
                            onOpen = { binDetail = "deleted" to deleted.course },
                            onRestore = { pendingBinRestore = "deleted" to deleted.course },
                        )
                    }
                    hiddenCourses.forEach { course ->
                        BinRow(
                            course = course,
                            onOpen = { binDetail = "hidden" to course },
                            onRestore = { pendingBinRestore = "hidden" to course },
                        )
                    }
                }
            },
            confirmButton = {
                AppDialogPrimaryButton(onClick = { showBin = false }) { Text(stringResource(R.string.schedule_action_close)) }
            },
            dismissButton = if (binCount > 0) {
                {
                    AppDialogSecondaryButton(onClick = { pendingClearBin = true }) {
                        Text(stringResource(R.string.schedule_library_bin_clear))
                    }
                }
            } else null,
        )
    }

    editingNoteTarget?.let { (noteCourse, note) ->
        val parsedDate = remember(note.sessionDate) {
            note.sessionDate?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
        }
        CourseLibraryNoteEditDialog(
            course = noteCourse,
            sessionDate = parsedDate,
            initialText = note.text,
            onDismiss = { editingNoteTarget = null },
            onSave = { updatedText ->
                onSaveCourseNote(noteCourse, updatedText, parsedDate)
                editingNoteTarget = null
            },
        )
    }

    binDetail?.let { (_, course) ->
        AppAlertDialog(
            onDismissRequest = { binDetail = null },
            icon = { Icon(Icons.Rounded.Info, contentDescription = null, modifier = Modifier.size(22.dp)) },
            title = { Text(course.title) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(stringResource(R.string.schedule_library_bin_detail_weekday, binWeekdayText(course)))
                    Text(stringResource(R.string.schedule_library_bin_detail_period_line, binPeriodText(course)))
                    binClockText(course)?.let { clock ->
                        Text(stringResource(R.string.schedule_library_bin_detail_clock, clock))
                    }
                    Text(stringResource(R.string.schedule_library_bin_detail_weeks, binWeeksText(course)))
                    if (course.location.isNotBlank()) {
                        Text(stringResource(R.string.schedule_library_bin_detail_location, course.location))
                    }
                    if (course.teacher.isNotBlank()) {
                        Text(stringResource(R.string.schedule_library_bin_detail_teacher, course.teacher))
                    }
                }
            },
            confirmButton = {
                AppDialogPrimaryButton(onClick = { binDetail = null }) { Text(stringResource(R.string.schedule_action_close)) }
            },
        )
    }

    pendingBinRestore?.let { (kind, course) ->
        AppAlertDialog(
            onDismissRequest = { pendingBinRestore = null },
            icon = { Icon(Icons.Rounded.Restore, contentDescription = null, modifier = Modifier.size(22.dp)) },
            title = { Text(stringResource(R.string.schedule_library_bin_restore_title)) },
            text = { Text(stringResource(R.string.schedule_library_bin_restore_body, course.title)) },
            confirmButton = {
                AppDialogPrimaryButton(onClick = {
                    pendingBinRestore = null
                    if (kind == "deleted") onRestoreDeleted(course.id) else onRestoreCourse(course.id)
                }) { Text(stringResource(R.string.schedule_library_bin_restore)) }
            },
            dismissButton = {
                AppDialogSecondaryButton(onClick = { pendingBinRestore = null }) { Text(stringResource(R.string.schedule_action_cancel)) }
            },
        )
    }

    if (pendingClearBin) {
        AppAlertDialog(
            onDismissRequest = { pendingClearBin = false },
            icon = { Icon(Icons.Rounded.DeleteForever, contentDescription = null, modifier = Modifier.size(22.dp)) },
            title = { Text(stringResource(R.string.schedule_library_bin_clear_title)) },
            text = { Text(stringResource(R.string.schedule_library_bin_clear_body)) },
            confirmButton = {
                AppDialogPrimaryButton(onClick = {
                    pendingClearBin = false
                    onClearRecycleBin()
                    hiddenCourses.forEach { onPurgeCourse(it.id) }
                }) { Text(stringResource(R.string.schedule_library_bin_clear_confirm)) }
            },
            dismissButton = {
                AppDialogSecondaryButton(onClick = { pendingClearBin = false }) { Text(stringResource(R.string.schedule_action_cancel)) }
            },
        )
    }

    pendingPurge?.let { target ->
        AppAlertDialog(
            onDismissRequest = { pendingPurge = null },
            tone = AppDialogTone.Danger,
            icon = { Icon(Icons.Rounded.DeleteOutline, contentDescription = null, modifier = Modifier.size(22.dp)) },
            title = { Text(stringResource(R.string.schedule_library_purge_title)) },
            text = { Text(stringResource(R.string.schedule_library_purge_body, target.title)) },
            confirmButton = {
                AppDialogDangerButton(
                    onClick = {
                        onPurgeCourse(target.id)
                        pendingPurge = null
                    },
                    ) { Text(stringResource(R.string.schedule_library_purge)) }
            },
            dismissButton = {
                AppDialogSecondaryButton(onClick = { pendingPurge = null }) {
                    Text(stringResource(R.string.schedule_library_delete_cancel))
                }
            },
        )
    }

    moving?.let { course ->
        MoveCourseDialog(
            course = course,
            maxNodeCount = maxNodeCount,
            slotTimes = slotTimes,
            existingCourses = allCourses,
            onDismiss = { moving = null },
            onConfirm = { time ->
                moving = null
                pendingMove = course to time
            },
        )
    }

    pendingMove?.let { (course, time) ->
        AppAlertDialog(
            onDismissRequest = { pendingMove = null },
            icon = { Icon(Icons.Rounded.OpenWith, contentDescription = null, modifier = Modifier.size(22.dp)) },
            title = { Text(stringResource(R.string.schedule_drag_confirm_title)) },
            text = {
                Text(
                    stringResource(
                        R.string.schedule_drag_confirm_move,
                        course.title,
                        stringResource(weekdayNameRes(time.dayOfWeek)),
                        time.startNode,
                        time.endNode,
                    ),
                )
            },
            confirmButton = {
                AppDialogPrimaryButton(onClick = {
                    onUpdateCourses(listOf(course.copy(time = time))) { ok ->
                        if (ok) pendingMove = null
                    }
                }) { Text(stringResource(R.string.schedule_move_dialog_confirm)) }
            },
            dismissButton = {
                AppDialogSecondaryButton(onClick = { pendingMove = null }) {
                    Text(stringResource(R.string.schedule_action_cancel))
                }
            },
        )
    }

    // Compact landscape puts search above the tabs to preserve list height.
    val compactHeader = LocalConfiguration.current.screenHeightDp < COMPACT_HEADER_MAX_HEIGHT_DP
    val addLabel = stringResource(if (tab == LibraryTab.Courses) R.string.schedule_library_add else R.string.schedule_library_add_event)
    val addItem = {
        haptics.click()
        if (tab == LibraryTab.Courses) adding = true else addingEvent = true
    }
    val gridAddButton = @Composable {
        if (grid && !selecting) {
            val colors = MaterialTheme.colorScheme
            AppCircleIconButton(
                onClick = addItem,
                size = 48.dp,
                containerColor = colors.primary,
                borderColor = colors.primary,
                contentColor = colors.onPrimary,
            ) { Icon(Icons.Rounded.Add, contentDescription = addLabel) }
        }
    }
    val resetCourseFilters = {
        filters = CourseLibraryFilters()
        onlyNoted = false
    }
    val shortHint = LocalConfiguration.current.let { it.screenWidthDp < 360 || it.fontScale > 1.15f || compactHeader }
    val searchField = @Composable { fieldModifier: Modifier ->
        AppSearchField(
            query = query,
            onQueryChange = { query = it },
            hint = stringResource(when {
                tab == LibraryTab.Events && shortHint -> R.string.schedule_library_search_events_short
                tab == LibraryTab.Events -> R.string.schedule_library_event_search
                shortHint -> R.string.schedule_library_search_courses_short
                else -> R.string.schedule_library_search
            }),
            clearLabel = stringResource(R.string.memo_search_clear),
            modifier = fieldModifier,
            onClear = { query = "" },
            onSearch = { focus.clearFocus() },
            cornerRadius = 18.dp,
            minHeight = 52.dp,
            borderWidth = 1.5.dp,
        )
    }
    val tabSwitch = @Composable { switchModifier: Modifier ->
        FlowRow(
            modifier = switchModifier,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            LibraryTab.entries.forEach { entry ->
                AppFilterChip(
                    selected = tab == entry,
                    onClick = {
                        haptics.click()
                        if (tab != entry) {
                            focus.clearFocus()
                            selection = emptySet()
                            tab = entry
                        }
                    },
                    label = {
                        val label = when {
                            entry == LibraryTab.Events && matchedEvents.size != events.size ->
                                stringResource(R.string.schedule_library_events_filtered, matchedEvents.size, events.size)
                            entry == LibraryTab.Events -> stringResource(R.string.schedule_library_tab_events, events.size)
                            filters.active || onlyNoted || courseQuery.isNotEmpty() ->
                                stringResource(R.string.schedule_library_filtered_count, cards.size, totalCards)
                            else -> stringResource(R.string.schedule_library_tab_courses, totalCards)
                        }
                        Text(label, maxLines = 1)
                    },
                )
            }
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        Column(Modifier.fillMaxSize()) {
            val binCount = deletedCourses.size + hiddenCourses.size
            val libraryActions = @Composable {
                if (tab == LibraryTab.Courses) {
                    CourseLibrarySortMenu(sortMode) { sortMode = it }
                }
                if (binCount > 0) {
                    AppCircleIconButton(onClick = { showBin = true }) {
                        Icon(
                            Icons.Rounded.DeleteOutline,
                            contentDescription = stringResource(R.string.schedule_library_bin_open, binCount),
                        )
                    }
                }
            }
            if (compactHeader) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        searchField(Modifier.weight(1f))
                        libraryActions()
                        gridAddButton()
                    }
                    tabSwitch(Modifier.fillMaxWidth())
                }
            } else {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        tabSwitch(Modifier.weight(1f))
                        libraryActions()
                    }
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        searchField(Modifier.weight(1f))
                        gridAddButton()
                    }
                }
            }

            val motionEnabled = AppMotion.isMotionEnabled(LocalContext.current)
            val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
            AnimatedContent(
                targetState = tab,
                transitionSpec = {
                    sharedAxisX(libraryTabMovesForward(initialState, targetState), motionEnabled, rtl)
                },
                label = "library_tab_transition",
                modifier = Modifier.weight(1f).fillMaxWidth().clipToBounds(),
            ) { currentTab ->
                Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
                    if (currentTab == LibraryTab.Events && showEventSourceFilters) {
                        EventSourceFilters(
                            selectedSources = selectedEventSources,
                            onSelectionChange = { sources ->
                                haptics.click()
                                selectedEventSourceNames = sources.map { it.name }
                                selection = emptySet()
                            },
                            modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp),
                        )
                    }

                    if (selecting && currentTab == tab) {
                        LibrarySelectionBar(
                            count = selectedIds.size,
                            allSelected = selectedIds.size == matchingIds.size,
                            onClear = { selection = emptySet() },
                            onSelectAll = { selection = matchingIds },
                            onDelete = { batchDelete = selectedIds },
                        )
                    }

                    Box(Modifier.weight(1f).fillMaxWidth()) {
                        if (currentTab == LibraryTab.Events) {
                            when {
                                matchedEvents.isEmpty() -> {
                                    val empty = events.isEmpty()
                                    val bySource = sourceMatchedEvents.isEmpty()
                                    Box(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), contentAlignment = Alignment.Center) {
                                        LibraryHint(
                                            message = when {
                                                empty -> R.string.schedule_library_events_empty
                                                bySource -> R.string.schedule_library_event_source_no_match
                                                else -> R.string.schedule_library_event_no_match
                                            },
                                            action = when {
                                                empty -> R.string.schedule_library_add_event
                                                bySource -> R.string.schedule_library_show_sources
                                                else -> R.string.memo_search_clear
                                            },
                                            icon = if (empty) Icons.AutoMirrored.Rounded.EventNote else Icons.Rounded.Search,
                                        ) {
                                            focus.clearFocus()
                                            when {
                                                empty -> addingEvent = true
                                                bySource -> selectedEventSourceNames = EventSourceKind.entries.map { it.name }
                                                else -> eventSearch.value = ""
                                            }
                                        }
                                    }
                                }
                                else -> EventLibraryList(
                                    events = matchedEvents,
                                    grid = grid,
                                    today = today,
                                    selectedIds = if (tab == currentTab) selectedIds else emptySet(),
                                    reorderEnabled = tab == currentTab && !eventOrderSaving,
                                    onSelect = { id -> if (tab == currentTab) selection = selectedIds + id },
                                    onClearDragSelection = { id -> if (selection == setOf(id)) selection = emptySet() },
                                    onToggleSelection = { id -> if (tab == currentTab) toggleSelection(setOf(id)) },
                                    onMove = { source, target ->
                                        val order = moveLibraryEvent(orderedEvents, matchedEvents, source, target)
                                        if (order.isNotEmpty()) onReorderEvents(order)
                                    },
                                    onEdit = { eventEditing = it },
                                    onDelete = onRemoveEvent,
                                    contentPadding = libraryPadding(grid),
                                )
                            }
                        } else {
                            CourseLibraryList(
                                entries = entries,
                                grid = grid,
                                cards = cards,
                                selectedIds = if (tab == currentTab) selectedIds else emptySet(),
                                onSelect = { ids -> if (tab == currentTab) selection = selectedIds + ids },
                                onToggleSelection = { ids -> if (tab == currentTab) toggleSelection(ids) },
                                listState = courseListState,
                                searching = courseQuery.isNotEmpty(),
                                onResolveEmpty = {
                                    focus.clearFocus()
                                    when {
                                        entries.isEmpty() -> adding = true
                                        courseQuery.isNotEmpty() -> courseSearch.value = ""
                                        else -> resetCourseFilters()
                                    }
                                },
                                sortMode = sortMode,
                                compactHeader = compactHeader,
                                controls = {
                                    CourseLibraryFilterBar(
                                        entries = entries,
                                        candidates = searchResults,
                                        columnDayOfWeeks = columnDayOfWeeks,
                                        filters = filters,
                                        onChange = { filters = it },
                                        notedEntryCount = notedEntryCount,
                                        onlyNoted = onlyNoted,
                                        onToggleOnlyNoted = { onlyNoted = !onlyNoted },
                                        onReset = resetCourseFilters,
                                    )
                                },
                                hiddenCourses = hiddenCourses,
                                showHidden = showHidden,
                                onToggleHidden = { showHidden = !showHidden },
                                onRestoreHidden = onRestoreCourse,
                                onPurgeHidden = { pendingPurge = it },
                                onEdit = { editing = it },
                                onDelete = { pendingDelete = it },
                                onDeleteGroup = { batchDelete = it },
                                onRestore = { pendingRestore = it },
                                onMove = { moving = it },
                                onSetReminder = onSetReminder,
                                courseNotes = courseNotes,
                                showNotedEmpty = onlyNoted && courseQuery.isEmpty() && !filters.active,
                                onEditNote = { courseItem, note -> editingNoteTarget = courseItem to note },
                            )
                        }
                    }
                }
            }
        }
        // The add action follows the visible tab, as on the notes page.
        if (!grid && !selecting) ExtendedFloatingActionButton(
            onClick = addItem,
            icon = { Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp)) },
            text = {
                Text(
                    addLabel,
                    style = MaterialTheme.typography.labelLarge.copy(fontSize = 12.5.sp),
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                )
            },
            shape = RoundedCornerShape(21.dp),
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
            elevation = FloatingActionButtonDefaults.elevation(
                defaultElevation = 2.dp,
                pressedElevation = 2.dp,
                focusedElevation = 2.dp,
                hoveredElevation = 2.dp,
            ),
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(20.dp),
        )
    }
}

@Composable
private fun EventSourceFilters(
    selectedSources: Set<EventSourceKind>,
    onSelectionChange: (Set<EventSourceKind>) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        EventSourceKind.entries.forEach { source ->
            val labelRes = when (source) {
                EventSourceKind.Plugin -> R.string.library_management_event_source_plugin
                EventSourceKind.UserCreated -> R.string.library_management_event_source_user
            }
            val selected = source in selectedSources
            AppFilterChip(
                selected = selected,
                onClick = {
                    onSelectionChange(if (selected) selectedSources - source else selectedSources + source)
                },
                label = { Text(stringResource(labelRes), maxLines = 1) },
                modifier = Modifier.testTag("event-source-${source.name}"),
            )
        }
        val clearDescription = stringResource(R.string.library_management_event_source_clear_content_description)
        AppAssistChip(
            onClick = { onSelectionChange(EventSourceKind.entries.toSet()) },
            label = { Text(stringResource(R.string.library_management_event_source_all), maxLines = 1) },
            modifier = Modifier.testTag("event-source-all").height(36.dp),
            enabled = selectedSources.size < EventSourceKind.entries.size,
        )
        AppAssistChip(
            onClick = { onSelectionChange(emptySet()) },
            label = { Text(stringResource(R.string.library_management_event_source_clear), maxLines = 1) },
            modifier = Modifier
                .testTag("event-source-clear")
                .semantics {
                    contentDescription = clearDescription
                }
                .height(36.dp),
            enabled = selectedSources.isNotEmpty(),
            colors = AssistChipDefaults.assistChipColors(
                containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.72f),
                labelColor = MaterialTheme.colorScheme.onSecondaryContainer,
                leadingIconContentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                disabledContainerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f),
                disabledLabelColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f),
                disabledLeadingIconContentColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f),
            ),
            border = AssistChipDefaults.assistChipBorder(
                enabled = selectedSources.isNotEmpty(),
                borderColor = MaterialTheme.colorScheme.secondary.copy(alpha = 0.48f),
                disabledBorderColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.38f),
            ),
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LibrarySelectionBar(
    count: Int,
    allSelected: Boolean,
    onClear: () -> Unit,
    onSelectAll: () -> Unit,
    onDelete: () -> Unit,
) {
    val error = MaterialTheme.colorScheme.error
    FlowRow(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        AppCircleIconButton(onClick = onClear) {
            Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.library_management_clear))
        }
        Text(
            stringResource(R.string.library_management_count, count),
            style = MaterialTheme.typography.labelLarge,
        )
        AppOutlinedButton(onClick = onSelectAll, enabled = !allSelected, modifier = Modifier.heightIn(min = 48.dp)) {
            Text(stringResource(R.string.library_management_select_all))
        }
        AppOutlinedButton(
            onClick = onDelete,
            modifier = Modifier.heightIn(min = 48.dp),
            colors = ButtonDefaults.outlinedButtonColors(contentColor = error),
            border = BorderStroke(1.dp, error),
        ) {
            Text(stringResource(R.string.library_management_delete_selected))
        }
    }
}

@Composable
internal fun LibrarySelectionMark(isSelected: Boolean) {
    Icon(
        if (isSelected) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
        contentDescription = null,
        tint = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
        modifier = Modifier.size(24.dp),
    )
}

/** Leaves room under the last card for the floating add button. */
private fun libraryPadding(grid: Boolean) = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = if (grid) 16.dp else 96.dp)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CourseLibraryList(
    entries: List<CourseLibraryEntry>,
    grid: Boolean,
    cards: List<CourseLibraryGroup>,
    selectedIds: Set<String>,
    onSelect: (Set<String>) -> Unit,
    onToggleSelection: (Set<String>) -> Unit,
    listState: LazyGridState,
    searching: Boolean,
    onResolveEmpty: () -> Unit,
    sortMode: CourseSortMode,
    compactHeader: Boolean,
    controls: @Composable () -> Unit,
    hiddenCourses: List<CourseItem>,
    showHidden: Boolean,
    onToggleHidden: () -> Unit,
    onRestoreHidden: (String) -> Unit,
    onPurgeHidden: (CourseItem) -> Unit,
    onEdit: (CourseEditTarget) -> Unit,
    onDelete: (CourseLibraryEntry) -> Unit,
    onDeleteGroup: (Set<String>) -> Unit,
    onRestore: (CourseLibraryEntry) -> Unit,
    onMove: (CourseItem) -> Unit,
    onSetReminder: (CourseItem) -> Unit,
    courseNotes: CourseNoteIndex = CourseNoteIndex(),
    showNotedEmpty: Boolean = false,
    onEditNote: (CourseItem, CourseNote) -> Unit = { _, _ -> },
) {
    val grouped = remember(cards, sortMode, grid) {
        when {
            sortMode == CourseSortMode.ByTitle -> mapOf(null to cards.sortedBy { it.variants.first().title })
            grid -> mapOf(null to cards)
            sortMode == CourseSortMode.ByWeekday -> cards.groupBy { weekdayNameRes(it.main.course.time.dayOfWeek) }
            else -> cards.groupBy { it.main.sourceKind.libraryLabelRes() }
        }
    }
    val hasPluginCourses = remember(cards) { cards.any { group -> group.entries.any { it.source == CourseSource.Plugin } } }
    var detailKey by rememberSaveable(grid) { mutableStateOf<String?>(null) }
    val detail = detailKey?.let { key -> cards.firstOrNull { it.key == key } }
    if (detail != null && grid) {
        AppModalBottomSheet(
            onDismissRequest = { detailKey = null },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        ) {
            Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp)) {
                CourseLibraryRow(detail, selectedIds,
                    onSelect = { detailKey = null; onSelect(it) },
                    onToggleSelection = { detailKey = null; onToggleSelection(it) },
                    onEdit = { detailKey = null; onEdit(it) },
                    onDelete = { detailKey = null; onDelete(it) },
                    onDeleteGroup = { detailKey = null; onDeleteGroup(it) },
                    onRestore = { detailKey = null; onRestore(it) },
                    onMove = { detailKey = null; onMove(it) },
                    onSetReminder = { detailKey = null; onSetReminder(it) },
                    courseNotes = courseNotes,
                    onEditNote = { item, note -> detailKey = null; onEditNote(item, note) },
                    initiallyExpanded = true,
                )
            }
        }
    }
    val emptyHeight = (LocalConfiguration.current.screenHeightDp * 0.38f).dp
    LazyVerticalGrid(
        columns = libraryColumns(grid),
        modifier = Modifier.fillMaxSize().testTag(if (grid) "library-grid" else "library-list"),
        state = listState,
        contentPadding = libraryPadding(grid),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(if (grid) 12.dp else 8.dp),
    ) {
        if (compactHeader) {
            item(key = "controls", span = { GridItemSpan(maxLineSpan) }) { controls() }
        } else {
            stickyHeader(key = "controls") {
                Box(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.background)) { controls() }
            }
        }
        if (selectedIds.isEmpty() && showHidden && hiddenCourses.isNotEmpty()) {
            items(hiddenCourses, key = { "hidden-${it.id}" }, span = { GridItemSpan(maxLineSpan) }) { course ->
                Box(libraryItemMotion()) {
                    HiddenCourseRow(
                        course = course,
                        onRestore = { onRestoreHidden(course.id) },
                        onPurge = onPurgeHidden,
                    )
                }
            }
        }
        when {
            cards.isEmpty() -> item(key = "empty", span = { GridItemSpan(maxLineSpan) }) {
                Box(Modifier.fillMaxWidth().heightIn(min = emptyHeight), contentAlignment = Alignment.Center) {
                    LibraryHint(
                        message = when {
                            entries.isEmpty() -> R.string.schedule_library_empty
                            showNotedEmpty -> R.string.schedule_library_noted_empty
                            else -> R.string.schedule_library_no_match
                        },
                        action = when {
                            entries.isEmpty() -> R.string.schedule_library_add
                            searching -> R.string.memo_search_clear
                            else -> R.string.schedule_library_filter_reset
                        },
                        icon = if (entries.isEmpty()) Icons.Rounded.Schedule else Icons.Rounded.Search,
                        onClick = onResolveEmpty,
                    )
                }
            }
            else -> {
                // Said once for the list instead of on every synced card.
                if (hasPluginCourses) {
                    item(key = "plugin-hint", span = { GridItemSpan(maxLineSpan) }) { PluginEditableHint() }
                }
                grouped.forEach { (header, groups) ->
                    if (header != null) {
                        item(key = "header-$header") {
                            Row(
                                // Headers glide and fade with their cards, so every sort mode moves the list the same way.
                                modifier = Modifier.fillMaxWidth().padding(top = 8.dp, start = 4.dp).then(libraryItemMotion()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = stringResource(header),
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontSize = 12.5.sp,
                                        letterSpacing = 0.5.sp,
                                    ),
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                                Text(
                                    text = pluralStringResource(R.plurals.schedule_library_group_count, groups.size, groups.size),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                    items(groups, key = { it.key }) { group ->
                        Box(libraryItemMotion()) {
                            CourseLibraryRow(group, selectedIds, onSelect, onToggleSelection, onEdit, onDelete, onDeleteGroup,
                                onRestore, onMove, onSetReminder, courseNotes, onEditNote,
                                grid = grid, onDetails = { detailKey = group.key })
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PluginEditableHint() {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f))
            .padding(horizontal = 12.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(
            Icons.Rounded.Info,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(16.dp),
        )
        Text(
            text = stringResource(R.string.schedule_library_plugin_editable_hint),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CourseLibraryRow(
    group: CourseLibraryGroup,
    selectedIds: Set<String>,
    onSelect: (Set<String>) -> Unit,
    onToggleSelection: (Set<String>) -> Unit,
    onEdit: (CourseEditTarget) -> Unit,
    onDelete: (CourseLibraryEntry) -> Unit,
    onDeleteGroup: (Set<String>) -> Unit,
    onRestore: (CourseLibraryEntry) -> Unit,
    onMove: (CourseItem) -> Unit,
    onSetReminder: (CourseItem) -> Unit,
    courseNotes: CourseNoteIndex = CourseNoteIndex(),
    onEditNote: (CourseItem, CourseNote) -> Unit,
    grid: Boolean = false,
    onDetails: (() -> Unit)? = null,
    initiallyExpanded: Boolean = false,
) {
    val entry = group.main
    val arrangement = group.variants.first()
    val course = remember(arrangement) { arrangement.displayCourse }
    val originalTitle = entry.course.variantOf ?: entry.course.title
    val groupNotes = remember(group, courseNotes) {
        if (group.entries.none { courseNotes.hasNote(it.course.id) }) return@remember emptyList()
        group.entries.flatMap { e ->
            val sessionNotes = courseNotes.sessionNotesOf(e.course.id)
                .filter { it.text.isNotBlank() }
                .map { e.course to it }
            val courseWide = courseNotes.byCourseId[e.course.id]
                ?.takeIf { it.text.isNotBlank() }
                ?.let { listOf(e.course to it) }
                .orEmpty()
            sessionNotes + courseWide
        }.sortedWith(
            compareBy<Pair<CourseItem, CourseNote>>(
                { it.second.sessionDate == null },
                { it.second.sessionDate.orEmpty() },
                { it.second.updatedAt },
            ),
        )
    }
    val shared = group.entries.size > 1
    var expanded by rememberSaveable(group.key) { mutableStateOf(initiallyExpanded) }
    val press = remember { MutableInteractionSource() }
    val haptics = rememberAppHaptics()
    val motionEnabled = AppMotion.isMotionEnabled(LocalContext.current)
    val variantRotation by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        animationSpec = if (motionEnabled) {
            tween(AppMotion.SWITCH_MILLIS, easing = AppMotion.EmphasizedDecelerate)
        } else snap(),
        label = "course_library_variant_rotation",
    )
    val ids = remember(group) { group.entries.mapTo(hashSetOf()) { it.course.id } }
    val selecting = selectedIds.isNotEmpty()
    val isSelected = selectedIds.containsAll(ids)
    val shape = RoundedCornerShape(20.dp)
    val actions = @Composable {
        if (selecting) {
            Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) { LibrarySelectionMark(isSelected) }
        } else if (shared) {
            LibraryCardMenu(
                onEdit = { onEdit(group.editTarget) },
                onSelect = { onSelect(ids) },
                onDelete = { onDeleteGroup(ids) },
                inGrid = grid,
            )
        } else {
            CourseEntryMenu(entry, { onEdit(group.editTarget) }, onDelete, onRestore,
                onSelect = { onSelect(ids) }, onMove = onMove, onSetReminder = onSetReminder, grid = grid)
        }
    }
    val palette = if (grid) libraryPalette(course) else null
    Surface(
        modifier = Modifier.fillMaxWidth().pressFeedback(press),
        shape = shape,
        color = if (isSelected) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surface,
        border = when {
            isSelected -> BorderStroke(2.dp, MaterialTheme.colorScheme.primary)
            grid -> BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.42f))
            else -> BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(shape)
                .testTag("course-library-card")
                .then(if (selecting) Modifier.semantics { selected = isSelected } else Modifier)
                .combinedClickable(
                    interactionSource = press,
                    indication = ripple(),
                    enabled = entry.editable,
                    role = Role.Button,
                    onLongClickLabel = stringResource(R.string.library_management_select),
                    hapticFeedbackEnabled = false,
                    onLongClick = { haptics.heavy(); onSelect(ids) },
                    onClick = {
                        if (selecting) onToggleSelection(ids) else {
                            haptics.click()
                            onEdit(group.editTarget)
                        }
                    },
                )
                .padding(if (grid) PaddingValues(0.dp) else PaddingValues(start = 16.dp, end = 8.dp, top = 10.dp, bottom = 12.dp)),
            verticalArrangement = Arrangement.spacedBy(if (grid) 0.dp else 8.dp),
        ) {
            if (palette != null) {
                CourseTileContent(group, course, palette, groupNotes.size, actions, if (selecting) null else onDetails)
                return@Column
            }
            Row(verticalAlignment = Alignment.Top) {
                CourseLibrarySwatch(course)
                FlowRow(
                    modifier = Modifier.weight(1f).padding(top = 2.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    itemVerticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = course.title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(end = 2.dp),
                    )
                    if (group.isVariant) {
                        CourseLibraryTag(
                            stringResource(R.string.schedule_library_variant),
                            container = MaterialTheme.colorScheme.tertiaryContainer,
                            content = MaterialTheme.colorScheme.onTertiaryContainer,
                        )
                    }
                    val sources = remember(group) { group.entries.mapTo(linkedSetOf()) { it.sourceKind } }
                    sources.forEach { kind ->
                        val editedByUser = kind == CourseDetailSourceKind.ManualEdited
                        CourseLibraryTag(
                            stringResource(kind.libraryLabelRes()),
                            container = if (editedByUser) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                            content = if (editedByUser) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    if (course.category == CourseCategory.Exam) {
                        CourseLibraryTag(
                            stringResource(R.string.schedule_category_exam),
                            container = MaterialTheme.colorScheme.errorContainer,
                            content = MaterialTheme.colorScheme.onErrorContainer,
                        )
                    }
                    if (groupNotes.isNotEmpty()) {
                        CourseLibraryTag(
                            if (groupNotes.size == 1) {
                                stringResource(R.string.schedule_library_note_badge)
                            } else {
                                stringResource(R.string.schedule_library_note_badge_count, groupNotes.size)
                            },
                            container = MaterialTheme.colorScheme.tertiaryContainer,
                            content = MaterialTheme.colorScheme.onTertiaryContainer,
                        )
                    }
                    if (group.hasVariants) {
                        CourseLibraryTag(
                            pluralStringResource(R.plurals.schedule_library_variant_count, group.variants.size, group.variants.size),
                            container = MaterialTheme.colorScheme.tertiaryContainer,
                            content = MaterialTheme.colorScheme.onTertiaryContainer,
                        )
                    }
                }
                actions()
            }
            FlowRow(
                modifier = Modifier.padding(end = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                if (group.isVariant && originalTitle != course.title) {
                    CourseLibraryFact(Icons.Rounded.Edit, stringResource(R.string.schedule_course_override_default, originalTitle))
                }
                CourseLibraryFact(Icons.Rounded.Schedule, courseTimeText(course.time))
                if (!shared && (course.weeks.isNotEmpty() || arrangement.hasOtherWeeks)) {
                    Text(
                        if (course.weeks.isEmpty()) stringResource(R.string.schedule_library_variant_other_weeks)
                        else LocalContext.current.weekRangesText(compactWeekRanges(course.weeks)),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                course.location.takeIf { it.isNotBlank() }?.let { CourseLibraryFact(Icons.Rounded.Place, it) }
                course.teacher.takeIf { it.isNotBlank() }?.let { CourseLibraryFact(Icons.Rounded.Person, it) }
            }
            if (groupNotes.isNotEmpty()) {
                CourseLibraryNotesBlock(
                    notes = groupNotes,
                    onEditNote = onEditNote,
                    modifier = Modifier.padding(end = 8.dp),
                )
            }
            if (group.hasVariants) {
                AppOutlinedButton(
                    onClick = {
                        haptics.click()
                        expanded = !expanded
                    },
                    modifier = Modifier.heightIn(min = 48.dp).testTag("course-library-variants-toggle"),
                ) {
                    Icon(
                        Icons.Rounded.ExpandMore,
                        contentDescription = null,
                        modifier = Modifier
                            .size(16.dp)
                            .graphicsLayer { rotationZ = variantRotation },
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(stringResource(
                        if (expanded) R.string.schedule_library_variants_collapse else R.string.schedule_library_variants_expand,
                    ))
                }
            }
            AnimatedVisibility(
                visible = expanded && group.hasVariants,
                enter = if (motionEnabled) AppMotion.revealEnter else androidx.compose.animation.EnterTransition.None,
                exit = if (motionEnabled) AppMotion.revealExit else androidx.compose.animation.ExitTransition.None,
            ) {
                Column(
                    modifier = Modifier.padding(end = 8.dp).testTag("course-library-variants"),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        stringResource(R.string.schedule_library_variants_hint),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    group.variants.forEach { variant ->
                        val variantIds = setOf(variant.entry.course.id)
                        CourseVariantRow(
                            variant = variant,
                            otherWeeks = variant.hasOtherWeeks,
                            showActions = shared,
                            selecting = selecting,
                            isSelected = variant.entry.course.id in selectedIds,
                            onSelect = { onSelect(variantIds) },
                            onToggleSelection = { onToggleSelection(variantIds) },
                            onEdit = { onEdit(CourseEditTarget(listOf(it), separateSlot = true)) },
                            onDelete = onDelete,
                            onRestore = onRestore,
                            onMove = onMove,
                            onSetReminder = onSetReminder,
                        )
                    }
                }
            }
        }
    }
}

/** The course colour as a rounded swatch, so rows can be scanned by colour like the grid. */
@Composable
private fun CourseLibrarySwatch(course: CourseItem) {
    val palette = libraryPalette(course)
    val shape = RoundedCornerShape(8.dp)
    Box(
        modifier = Modifier
            .padding(top = 4.dp, end = 12.dp)
            .size(16.dp)
            .clip(shape)
            .background(palette.container)
            .border(2.dp, palette.onContainer.copy(alpha = 0.85f), shape),
    )
}

@Composable
private fun CourseEntryMenu(
    entry: CourseLibraryEntry,
    onEdit: (CourseItem) -> Unit,
    onDelete: (CourseLibraryEntry) -> Unit,
    onRestore: (CourseLibraryEntry) -> Unit,
    onSelect: () -> Unit,
    onMove: ((CourseItem) -> Unit)? = null,
    onSetReminder: ((CourseItem) -> Unit)? = null,
    grid: Boolean = false,
) {
    LibraryCardMenu(onEdit = { onEdit(entry.course) }, onSelect = onSelect, onDelete = { onDelete(entry) }, inGrid = grid) { dismiss ->
        onMove?.let { move ->
            LibraryMenuAction(stringResource(R.string.schedule_course_action_move), Icons.Rounded.Schedule) {
                dismiss()
                move(entry.course)
            }
        }
        onSetReminder?.let { remind ->
            LibraryMenuAction(stringResource(R.string.schedule_action_reminder), Icons.Rounded.Notifications) {
                dismiss()
                remind(entry.course)
            }
        }
        if (entry.restorable) {
            LibraryMenuAction(stringResource(R.string.schedule_action_restore_plugin), Icons.Rounded.Restore) {
                dismiss()
                onRestore(entry)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CourseVariantRow(
    variant: CourseVariant,
    otherWeeks: Boolean,
    showActions: Boolean,
    selecting: Boolean,
    isSelected: Boolean,
    onSelect: () -> Unit,
    onToggleSelection: () -> Unit,
    onEdit: (CourseItem) -> Unit,
    onDelete: (CourseLibraryEntry) -> Unit,
    onRestore: (CourseLibraryEntry) -> Unit,
    onMove: (CourseItem) -> Unit,
    onSetReminder: (CourseItem) -> Unit,
) {
    val context = LocalContext.current
    val weeksText = when {
        variant.weeks.isNotEmpty() -> context.weekRangesText(compactWeekRanges(variant.weeks))
        otherWeeks -> stringResource(R.string.schedule_library_variant_other_weeks)
        else -> stringResource(R.string.schedule_library_variant_all_weeks)
    }
    val unset = stringResource(R.string.schedule_library_variant_unset)
    val press = remember { MutableInteractionSource() }
    val shape = RoundedCornerShape(16.dp)
    val haptics = rememberAppHaptics()
    Surface(
        modifier = Modifier.fillMaxWidth().pressFeedback(press),
        shape = shape,
        color = if (isSelected) MaterialTheme.colorScheme.secondaryContainer
            else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
        border = if (isSelected) BorderStroke(1.dp, MaterialTheme.colorScheme.primary) else null,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(shape)
                .testTag("course-library-variant")
                .then(if (selecting) Modifier.semantics { selected = isSelected } else Modifier)
                .combinedClickable(
                    interactionSource = press,
                    indication = ripple(),
                    role = Role.Button,
                    onLongClickLabel = stringResource(R.string.library_management_select),
                    hapticFeedbackEnabled = false,
                    onLongClick = { haptics.heavy(); onSelect() },
                    onClick = { if (selecting) onToggleSelection() else onEdit(variant.entry.course) },
                )
                .padding(start = 12.dp, end = 8.dp, top = 10.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        weeksText,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    // The other rows are compared against this one, so name it instead of leaving it blank.
                    if (variant.changed.isEmpty()) {
                        CourseLibraryTag(
                            stringResource(R.string.schedule_library_variant_main),
                            container = MaterialTheme.colorScheme.secondaryContainer,
                            content = MaterialTheme.colorScheme.onSecondaryContainer,
                        )
                    }
                }
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    if (VariantField.Title in variant.changed) {
                        VariantFact(Icons.Rounded.Edit, variant.title, changed = true)
                    }
                    VariantFact(Icons.Rounded.Schedule, courseTimeText(variant.time), VariantField.Time in variant.changed)
                    val locationChanged = VariantField.Location in variant.changed
                    if (variant.location.isNotBlank() || locationChanged) {
                        VariantFact(Icons.Rounded.Place, variant.location.ifBlank { unset }, locationChanged)
                    }
                    val teacherChanged = VariantField.Teacher in variant.changed
                    if (variant.teacher.isNotBlank() || teacherChanged) {
                        VariantFact(Icons.Rounded.Person, variant.teacher.ifBlank { unset }, teacherChanged)
                    }
                }
            }
            if (selecting) {
                Box(Modifier.padding(horizontal = 12.dp)) { LibrarySelectionMark(isSelected) }
            } else if (showActions) {
                CourseEntryMenu(variant.entry, onEdit, onDelete, onRestore, onSelect, onMove, onSetReminder)
            }
        }
    }
}

/** Facts that differ from the main arrangement get the accent container so they stand out. */
@Composable
private fun VariantFact(icon: ImageVector, text: String, changed: Boolean) {
    val content = if (changed) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(if (changed) MaterialTheme.colorScheme.primaryContainer else Color.Transparent)
            .padding(horizontal = if (changed) 8.dp else 0.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Icon(icon, contentDescription = null, tint = content, modifier = Modifier.size(13.dp))
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = if (changed) FontWeight.SemiBold else FontWeight.Normal,
            color = content,
        )
    }
}

@Composable
private fun courseTimeText(time: CourseTimeSlot): String =
    stringResource(weekdayNameRes(time.dayOfWeek)) + " " +
        schedulePeriodText(time.startNode, time.endNode)

@Composable
private fun CourseLibraryFact(icon: ImageVector, text: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(13.dp))
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun HiddenCourseRow(
    course: CourseItem,
    onRestore: (String) -> Unit,
    onPurge: (CourseItem) -> Unit,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(
            modifier = Modifier.padding(start = 14.dp, end = 10.dp, top = 10.dp, bottom = 10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                text = course.title,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = courseLibrarySubtitle(course),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
            ) {
                AppOutlinedButton(
                    onClick = { onPurge(course) },
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.6f)),
                ) {
                    AppAtomicText(stringResource(R.string.schedule_library_purge))
                }
                AppOutlinedButton(onClick = { onRestore(course.id) }) {
                    AppAtomicText(stringResource(R.string.schedule_action_restore))
                }
            }
        }
    }
}

@Composable
private fun CourseLibraryTag(
    text: String,
    container: Color = MaterialTheme.colorScheme.surfaceContainerHighest,
    content: Color = MaterialTheme.colorScheme.onSurfaceVariant,
) {
    Surface(
        shape = RoundedCornerShape(50),
        color = container,
    ) {
        Text(
            text = text,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
            style = MaterialTheme.typography.labelSmall,
            color = content,
        )
    }
}

@Composable
private fun LibraryHint(message: Int, action: Int, icon: ImageVector, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(icon, null, Modifier.size(32.dp), tint = colors.primary)
        Text(stringResource(message), style = MaterialTheme.typography.bodyLarge,
            color = colors.onSurface, textAlign = TextAlign.Center)
        AppOutlinedButton(onClick = onClick, modifier = Modifier.heightIn(min = 48.dp).testTag("library-empty-action")) {
            Text(stringResource(action))
        }
    }
}

@Composable
private fun courseLibrarySubtitle(course: CourseItem): String {
    val weekday = stringResource(weekdayNameRes(course.time.dayOfWeek))
    val nodes = schedulePeriodText(course.time.startNode, course.time.endNode)
    val parts = buildList {
        add("$weekday $nodes")
        course.location.takeIf { it.isNotBlank() }?.let(::add)
        course.teacher.takeIf { it.isNotBlank() }?.let(::add)
    }
    return parts.joinToString("  ")
}

/** One deleted course in the recycle bin: readable summary, tap for details, restore on the side. */
@Composable
private fun BinRow(course: CourseItem, onOpen: () -> Unit, onRestore: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onOpen),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(course.title, style = MaterialTheme.typography.bodyLarge, maxLines = 1)
            // One label per fact instead of a dotted line, so each value stays readable on its own.
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                BinTag(binWeekdayText(course))
                BinTag(binPeriodText(course))
                binClockText(course)?.let { BinTag(it) }
                if (course.location.isNotBlank()) BinTag(stringResource(R.string.schedule_library_bin_tag_location, course.location))
                if (course.teacher.isNotBlank()) BinTag(stringResource(R.string.schedule_library_bin_tag_teacher, course.teacher))
            }
        }
        AppOutlinedButton(onClick = onRestore, modifier = Modifier.heightIn(min = 44.dp)) {
            Text(stringResource(R.string.schedule_library_bin_restore))
        }
    }
}

/** A small grey label for one fact in a bin row. */
@Composable
private fun BinTag(text: String) {
    Surface(shape = androidx.compose.foundation.shape.RoundedCornerShape(8.dp), color = MaterialTheme.colorScheme.surfaceContainerLow) {
        Text(
            text,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
        )
    }
}

@Composable
private fun binWeekdayText(course: CourseItem): String =
    stringResource(scheduleWeekdayFullRes(course.time.dayOfWeek))

@Composable
private fun binPeriodText(course: CourseItem): String =
    schedulePeriodText(course.time.startNode, course.time.endNode)

/** Typed clock times when the course has them; the period row already covers the timetable slot. */
@Composable
private fun binClockText(course: CourseItem): String? {
    val start = course.reminderStartTime?.takeIf { it.isNotBlank() } ?: return null
    val end = course.reminderEndTime?.takeIf { it.isNotBlank() }
    return if (end != null) "$start-$end" else start
}

@Composable
private fun binWeeksText(course: CourseItem): String {
    val weeks = course.weeks.filter { it > 0 }.sorted()
    return if (weeks.isEmpty()) {
        stringResource(R.string.schedule_library_bin_detail_weeks_unknown)
    } else {
        LocalContext.current.weeksDetailText(describeWeeksDetail(weeks))
    }
}

@Composable
private fun CourseLibraryNotesBlock(
    notes: List<Pair<CourseItem, CourseNote>>,
    onEditNote: (CourseItem, CourseNote) -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val haptics = rememberAppHaptics()
    Column(
        modifier = modifier.fillMaxWidth().testTag("course-library-notes"),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        notes.forEach { (noteCourse, note) ->
            val press = remember { MutableInteractionSource() }
            val parsedDate = remember(note.sessionDate) {
                note.sessionDate?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
            }
            val scopeLabel = if (parsedDate != null) {
                stringResource(R.string.schedule_library_note_date, parsedDate.monthValue, parsedDate.dayOfMonth)
            } else {
                stringResource(R.string.schedule_note_scope_course)
            }
            Surface(
                onClick = {
                    haptics.click()
                    onEditNote(noteCourse, note)
                },
                interactionSource = press,
                shape = RoundedCornerShape(14.dp),
                color = scheme.tertiaryContainer.copy(alpha = 0.55f),
                border = BorderStroke(1.dp, scheme.tertiary.copy(alpha = 0.28f)),
                modifier = Modifier.fillMaxWidth().pressFeedback(press, 0.98f),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.StickyNote2,
                        contentDescription = null,
                        tint = scheme.tertiary,
                        modifier = Modifier.size(15.dp),
                    )
                    Surface(
                        shape = CircleShape,
                        color = scheme.surface.copy(alpha = 0.78f),
                    ) {
                        Text(
                            text = scopeLabel,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = scheme.onTertiaryContainer,
                            maxLines = 1,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                        )
                    }
                    Text(
                        text = note.text,
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onTertiaryContainer,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Icon(
                        imageVector = Icons.Rounded.Edit,
                        contentDescription = stringResource(R.string.schedule_action_edit),
                        tint = scheme.onTertiaryContainer.copy(alpha = 0.72f),
                        modifier = Modifier.size(15.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun CourseLibraryNoteEditDialog(
    course: CourseItem,
    sessionDate: LocalDate?,
    initialText: String,
    onDismiss: () -> Unit,
    onSave: (String) -> Unit,
) {
    var draft by remember(course.id, sessionDate, initialText) { mutableStateOf(initialText) }
    val draftLength = courseNoteLength(draft)
    val tooLong = draftLength > COURSE_NOTE_MAX_LENGTH
    val haptics = rememberAppHaptics()
    val scopeTitle = if (sessionDate != null) {
        stringResource(R.string.schedule_note_scope_session_date, sessionDate.monthValue, sessionDate.dayOfMonth)
    } else {
        stringResource(R.string.schedule_note_scope_course)
    }
    AppAlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.AutoMirrored.Rounded.StickyNote2, contentDescription = null, modifier = Modifier.size(22.dp)) },
        title = { Text(stringResource(R.string.schedule_library_note_edit_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "${course.title} $scopeTitle",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                AppOutlinedTextField(
                    value = draft,
                    onValueChange = { draft = it },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 96.dp),
                    placeholder = { Text(stringResource(R.string.schedule_note_hint)) },
                    isError = tooLong,
                    supportingText = {
                        Text(
                            if (tooLong) {
                                stringResource(R.string.schedule_note_over_limit, draftLength - COURSE_NOTE_MAX_LENGTH, COURSE_NOTE_MAX_LENGTH)
                            } else {
                                "$draftLength / $COURSE_NOTE_MAX_LENGTH"
                            },
                        )
                    },
                )
            }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (initialText.isNotBlank()) {
                    AppDialogSecondaryButton(onClick = { haptics.click(); onSave("") }) {
                        Text(stringResource(R.string.schedule_action_clear))
                    }
                }
                AppDialogPrimaryButton(
                    enabled = !tooLong,
                    onClick = {
                        if (validateCourseNote(draft) is CourseNoteInput.Accepted) {
                            haptics.confirm()
                            onSave(draft)
                        }
                    },
                ) { Text(stringResource(R.string.schedule_action_save)) }
            }
        },
        dismissButton = {
            AppDialogSecondaryButton(onClick = onDismiss) {
                Text(stringResource(R.string.schedule_action_cancel))
            }
        },
    )
}
