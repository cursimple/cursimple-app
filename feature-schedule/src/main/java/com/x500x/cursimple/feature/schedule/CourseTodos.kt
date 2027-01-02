package com.x500x.cursimple.feature.schedule

import com.x500x.cursimple.feature.plugin.ui.AppOutlinedTextField
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.material3.TextButton
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material3.AlertDialog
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.x500x.cursimple.core.kernel.model.CourseItem
import com.x500x.cursimple.core.kernel.model.MemoNote
import com.x500x.cursimple.core.kernel.model.HolidayCalendarSettings
import com.x500x.cursimple.core.kernel.model.TemporaryScheduleOverride
import com.x500x.cursimple.core.kernel.model.memoCourseKey
import com.x500x.cursimple.feature.plugin.ui.AppFilterChip
import com.x500x.cursimple.feature.plugin.ui.AppOutlinedButton
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.util.UUID
import com.x500x.cursimple.feature.plugin.ui.AppAlertDialog
import com.x500x.cursimple.feature.plugin.ui.AppDialogPrimaryButton
import com.x500x.cursimple.feature.plugin.ui.AppDialogSecondaryButton
import androidx.compose.material.icons.rounded.Checklist

/** To-dos filed under the course's notebook; open ones first, soonest deadline first. */
internal fun courseTodosFor(memos: List<MemoNote>, course: CourseItem): List<MemoNote> {
    val key = memoCourseKey(course.title)
    return memos.filterTo(ArrayList()) { it.courseKey == key }.apply {
        sortWith(compareBy<MemoNote>({ it.completed }, { it.dueDateTime ?: LocalDateTime.MAX }, { -it.updatedAt }))
    }
}

/** Open to-do count per course notebook key, for the small number on each course card. */
internal fun pendingTodoCountsByCourse(memos: List<MemoNote>): Map<String, Int> = buildMap {
    for (memo in memos) {
        val key = memo.courseKey ?: continue
        if (!memo.completed) put(key, (get(key) ?: 0) + 1)
    }
}
/** Find the next actual occurrence of this course, excluding holidays. */
internal fun nextFormalCourseDate(
    selected: CourseItem,
    after: LocalDate,
    courses: List<CourseItem>,
    termStartDate: LocalDate?,
    overrides: List<TemporaryScheduleOverride>,
    holidayCalendar: HolidayCalendarSettings,
    lookaheadDays: Long = 370,
): LocalDate? {
    if (lookaheadDays <= 0) return null
    val matching = courses.ifEmpty { listOf(selected) }.filter {
        it.id == selected.id && !it.hidden && !it.reminderOnly
    }
    forEachCourseMeeting(matching, after.plusDays(1), lookaheadDays, termStartDate, overrides, holidayCalendar) { date, course ->
        if (course.time.startNode == selected.time.startNode && course.time.endNode == selected.time.endNode) return date
    }
    return null
}


/** A new to-do in the course's notebook; [due] null means no deadline. */
internal fun newCourseTodo(course: CourseItem, title: String, due: LocalDate?, nowMillis: Long = System.currentTimeMillis()): MemoNote =
    MemoNote(
        id = "memo-${UUID.randomUUID()}",
        courseKey = memoCourseKey(course.title),
        courseTitle = course.title.trim(),
        title = title.trim(),
        dueAt = due?.atTime(LocalTime.of(23, 59))?.toString(),
        createdAt = nowMillis,
        updatedAt = nowMillis,
    )

/**
 * Homework and to-dos of one course inside its detail: tick them off, add a new one with a quick deadline.
 * They are ordinary notes in the course's notebook, so they also show up in Notes and on the to-do widget.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun CourseTodosSection(
    course: CourseItem,
    todos: List<MemoNote>,
    onSave: (MemoNote) -> Unit,
    /** The day of the class being viewed; "next class" deadlines count from here. */
    classDate: LocalDate?,
    nextClassDate: LocalDate? = classDate,
    readOnly: Boolean,
    today: LocalDate,
) {
    var adding by rememberSaveable(course.id) { mutableStateOf(false) }
    var pendingComplete by remember(course.id) { mutableStateOf<MemoNote?>(null) }
    val visibleOpen = remember(todos) {
        var count = 0
        val shown = ArrayList<MemoNote>(minOf(todos.size, MAX_SHOWN_TODOS))
        for (todo in todos) {
            if (todo.completed) continue
            count++
            if (shown.size < MAX_SHOWN_TODOS) shown.add(todo)
        }
        count to shown
    }
    val openCount = visibleOpen.first
    val open = visibleOpen.second
    val doneCount = todos.size - openCount
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth().testTag("course-todos-section"),
    ) {
        Column(
            modifier = Modifier.padding(start = 14.dp, end = 6.dp, top = 6.dp, bottom = 10.dp).padding(end = 6.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            // Title group and Add button sit on one line while they fit; on a narrow screen or a large font the
            // button drops to its own line (right-aligned) instead of squeezing the title or being clipped.
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                itemVerticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    modifier = Modifier.padding(vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        Icons.Rounded.Checklist,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(16.dp),
                    )
                    Text(
                        text = stringResource(R.string.course_todos_title),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (openCount > 0) {
                        Text(
                            text = stringResource(R.string.course_todos_open_count, openCount),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.tertiary,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            modifier = Modifier.testTag("course-todos-count"),
                        )
                    }
                }
                if (!readOnly) {
                    TextButton(
                        onClick = { adding = true },
                        modifier = Modifier.heightIn(min = 40.dp).testTag("course-todo-add"),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Text(
                            stringResource(R.string.course_todos_add),
                            modifier = Modifier.padding(start = 4.dp),
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            // Never wraps inside the button: the row moves the whole button to the next line instead.
                            softWrap = false,
                        )
                    }
                }
            }
            if (openCount == 0) {
                Text(
                    text = stringResource(R.string.course_todos_none),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(bottom = 4.dp),
                )
            }
            open.forEach { todo ->
                CourseTodoRow(todo, today, readOnly) { pendingComplete = todo }
            }
            if (openCount > MAX_SHOWN_TODOS) {
                Text(
                    text = stringResource(R.string.course_todos_more, openCount - MAX_SHOWN_TODOS),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (doneCount > 0) {
                Text(
                    text = stringResource(R.string.course_todos_done_count, doneCount),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
    pendingComplete?.let { todo ->
        val label = todo.title.ifBlank { todo.body.lineSequence().firstOrNull().orEmpty() }
        AppAlertDialog(
            onDismissRequest = { pendingComplete = null },
            icon = { Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(22.dp)) },
            title = { Text(stringResource(R.string.course_todo_complete_title, label)) },
            text = { Text(stringResource(R.string.course_todo_complete_body)) },
            confirmButton = {
                AppDialogPrimaryButton(
                    onClick = {
                        onSave(todo.copy(completed = true, updatedAt = System.currentTimeMillis()))
                        pendingComplete = null
                    },
                    shape = CircleShape,
                    modifier = Modifier.heightIn(min = 48.dp).testTag("course-todo-complete-confirm"),
                ) { Text(stringResource(R.string.course_todo_complete_confirm)) }
            },
            dismissButton = {
                AppDialogSecondaryButton(
                    onClick = { pendingComplete = null },
                    shape = CircleShape,
                    modifier = Modifier.heightIn(min = 48.dp),
                ) { Text(stringResource(R.string.schedule_action_cancel)) }
            },
        )
    }
    if (adding) {
        CourseTodoDialog(
            courseTitle = course.title,
            classDate = classDate ?: today,
            nextClassDate = nextClassDate,
            today = today,
            onDismiss = { adding = false },
            onConfirm = { title, due ->
                onSave(newCourseTodo(course, title, due))
                adding = false
            },
        )
    }
}

private const val MAX_SHOWN_TODOS = 4

@Composable
private fun CourseTodoRow(todo: MemoNote, today: LocalDate, readOnly: Boolean, onComplete: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val due = todo.dueDateTime
    val overdue = due != null && due.toLocalDate().isBefore(today)
    val markDone = stringResource(R.string.course_todos_mark_done)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 44.dp)
            .clip(RoundedCornerShape(12.dp))
            .let { if (readOnly) it else it.clickable(role = Role.Checkbox, onClickLabel = markDone, onClick = onComplete) }
            .testTag("course-todo-row-${todo.id}"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        // A bordered empty box reads as "tick me"; the row itself is the single touch target.
        Box(
            modifier = Modifier
                .size(20.dp)
                .border(1.5.dp, scheme.outline, RoundedCornerShape(6.dp))
                .semantics { contentDescription = markDone },
        )
        Text(
            text = todo.title.ifBlank { todo.body.lineSequence().firstOrNull().orEmpty() },
            style = MaterialTheme.typography.bodyMedium,
            maxLines = 2,
            modifier = Modifier.weight(1f).padding(vertical = 6.dp),
        )
        if (due != null) {
            Surface(
                shape = CircleShape,
                color = if (overdue) scheme.errorContainer else scheme.surfaceVariant,
            ) {
                Text(
                    text = stringResource(R.string.course_todos_due, due.monthValue, due.dayOfMonth),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = if (overdue) scheme.onErrorContainer else scheme.onSurfaceVariant,
                    maxLines = 1,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CourseTodoDialog(
    courseTitle: String,
    classDate: LocalDate,
    nextClassDate: LocalDate?,
    today: LocalDate,
    onDismiss: () -> Unit,
    onConfirm: (title: String, due: LocalDate?) -> Unit,
) {
    var title by rememberSaveable { mutableStateOf("") }
    // Offsets from today; -1 stands for "no deadline" and 0 for the next class below.
    var choice by rememberSaveable { mutableStateOf(DueChoice.NextClass) }
    var picked by rememberSaveable { mutableStateOf<String?>(null) }
    var pickingDate by remember { mutableStateOf(false) }
    val nextClass = nextClassDate
    val due: LocalDate? = when (choice) {
        DueChoice.None -> null
        DueChoice.Tomorrow -> today.plusDays(1)
        DueChoice.NextClass -> nextClass
        DueChoice.Custom -> picked?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
    }
    AppAlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Rounded.Checklist, contentDescription = null, modifier = Modifier.size(22.dp)) },
        title = { Text(stringResource(R.string.course_todos_dialog_title, courseTitle)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                AppOutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text(stringResource(R.string.course_todos_field)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("course-todo-title"),
                )
                Text(stringResource(R.string.course_todos_deadline), style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    AppFilterChip(
                        selected = choice == DueChoice.NextClass,
                        onClick = { if (nextClass != null) choice = DueChoice.NextClass },
                        enabled = nextClass != null,
                        label = { Text(stringResource(R.string.course_todos_due_next_class)) },
                        modifier = Modifier.testTag("course-todo-due-next"),
                    )
                    AppFilterChip(
                        selected = choice == DueChoice.Tomorrow,
                        onClick = { choice = DueChoice.Tomorrow },
                        label = { Text(stringResource(R.string.course_todos_due_tomorrow)) },
                        modifier = Modifier.testTag("course-todo-due-tomorrow"),
                    )
                    AppFilterChip(
                        selected = choice == DueChoice.Custom,
                        onClick = { choice = DueChoice.Custom; pickingDate = true },
                        label = {
                            Text(picked?.takeIf { choice == DueChoice.Custom } ?: stringResource(R.string.course_todos_due_pick))
                        },
                        modifier = Modifier.testTag("course-todo-due-custom"),
                    )
                    AppFilterChip(
                        selected = choice == DueChoice.None,
                        onClick = { choice = DueChoice.None },
                        label = { Text(stringResource(R.string.course_todos_due_none)) },
                        modifier = Modifier.testTag("course-todo-due-none"),
                    )
                }
                if (due != null) {
                    Text(
                        text = stringResource(R.string.course_todos_due, due.monthValue, due.dayOfMonth),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        },
        confirmButton = {
            AppDialogPrimaryButton(
                onClick = { onConfirm(title, due) },
                enabled = title.isNotBlank() && (choice != DueChoice.Custom || due != null),
                modifier = Modifier.testTag("course-todo-save"),
            ) { Text(stringResource(R.string.schedule_action_save)) }
        },
        dismissButton = { AppDialogSecondaryButton(onClick = onDismiss) { Text(stringResource(R.string.schedule_action_cancel)) } },
    )
    if (pickingDate) {
        AlarmDatePickerDialog(
            initial = picked?.let { runCatching { LocalDate.parse(it) }.getOrNull() } ?: nextClass ?: classDate,
            onDismiss = { pickingDate = false },
            onPick = { date -> picked = date.toString(); pickingDate = false },
        )
    }
}

private enum class DueChoice { NextClass, Tomorrow, Custom, None }
