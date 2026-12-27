package com.x500x.cursimple.feature.schedule

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.x500x.cursimple.core.kernel.model.CourseItem
import com.x500x.cursimple.core.kernel.model.locationForWeek
import com.x500x.cursimple.core.kernel.model.teacherForWeek
import com.x500x.cursimple.core.kernel.model.titleForWeek
import com.x500x.cursimple.feature.plugin.ui.AppAlertDialog
import com.x500x.cursimple.feature.plugin.ui.AppDialogPrimaryButton
import com.x500x.cursimple.feature.plugin.ui.AppDialogSecondaryButton

enum class CourseEditMode { Slot, Shared, Weeks }

/** Capture the actual records at edit time. Never look them up by the new name on save. */
internal data class CourseEditTarget(
    val courses: List<CourseItem>,
    val weeks: List<Int> = emptyList(),
    val separateSlot: Boolean = false,
) {
    val mode = when {
        weeks.isNotEmpty() -> CourseEditMode.Weeks
        courses.size > 1 -> CourseEditMode.Shared
        else -> CourseEditMode.Slot
    }
    val initial: CourseItem = courses.first().let { course ->
        val week = weeks.firstOrNull()
        if (mode == CourseEditMode.Slot) course else course.copy(
            title = course.titleForWeek(week),
            teacher = course.teacherForWeek(week),
            location = course.locationForWeek(week),
            weekTitles = emptyMap(),
            weekLocations = emptyMap(),
            weekTeachers = emptyMap(),
        )
    }

    fun save(draft: CourseItem): List<CourseItem> = when (mode) {
        CourseEditMode.Weeks -> {
            val course = courses.single()
            val updated = weeks.fold(course) { current, week ->
                applyDraftToTargetWeek(
                    current,
                    current.copy(title = draft.title, teacher = draft.teacher, location = draft.location),
                    week,
                )
            }
            listOf(updated)
        }
        CourseEditMode.Slot -> {
            val course = courses.single()
            val sharedChanged = draft.title.trim() != course.title.trim() ||
                draft.teacher.trim() != course.teacher.trim() || draft.location.trim() != course.location.trim() ||
                draft.category != course.category || draft.appearance() != course.appearance()
            val origin = course.variantOf ?: course.title.takeIf { separateSlot && sharedChanged }
            listOf(draft.copy(variantOf = origin))
        }
        CourseEditMode.Shared -> {
            // The gradient endpoints form one fill, independent of the border.
            val fillChanged = draft.colorArgb != initial.colorArgb || draft.colorEndArgb != initial.colorEndArgb
            courses.map { course ->
                val updatedTitle = if (draft.title != initial.title) draft.title else course.title
                course.copy(
                    title = updatedTitle,
                    teacher = if (draft.teacher != initial.teacher) draft.teacher else course.teacher,
                    location = if (draft.location != initial.location) draft.location else course.location,
                    category = draft.category,
                    colorArgb = if (fillChanged) draft.colorArgb else course.colorArgb,
                    colorEndArgb = if (fillChanged) draft.colorEndArgb else course.colorEndArgb,
                    borderArgb = if (draft.borderArgb != initial.borderArgb) draft.borderArgb else course.borderArgb,
                    variantOf = course.variantOf?.takeUnless { it.trim() == updatedTitle.trim() },
                )
            }
        }
    }
}

internal data class CourseEditOptions(val single: CourseEditTarget, val whole: CourseEditTarget?)

internal fun timetableEditOptions(
    selected: CourseItem,
    available: List<CourseItem>,
    sourceWeek: Int?,
    colors: Map<String, Long> = emptyMap(),
): CourseEditOptions {
    // Moved-in lessons may display a temporary time. Always edit the stored slot.
    val course = available.firstOrNull { it.id == selected.id } ?: selected
    val others = available.filter {
        it.id != course.id && !it.hidden && !it.purged && !it.reminderOnly &&
            it.title.trim() == course.title.trim() && it.category == course.category
    }.distinctBy { it.id }
    val recurring = course.weeks.isEmpty() || course.weeks.distinct().size > 1
    val weekOnly = sourceWeek != null && course.isActiveInWeek(sourceWeek) &&
        (course.hasWeekOverride(sourceWeek) || (recurring && others.isEmpty()))
    val slot = course.withLegacyColor(colors)
    val single = CourseEditTarget(
        listOf(if (weekOnly) course else slot),
        weeks = if (weekOnly) listOfNotNull(sourceWeek) else emptyList(),
        separateSlot = others.isNotEmpty(),
    )
    val whole = if (others.isEmpty() && !weekOnly) null else CourseEditTarget(
        listOf(slot) + others.map { it.withLegacyColor(colors) },
    )
    return CourseEditOptions(single, whole)
}

internal fun CourseItem.hasWeekOverride(week: Int?): Boolean =
    titleForWeek(week) != title || teacherForWeek(week) != teacher || locationForWeek(week) != location

@Composable
internal fun CourseEditScopeDialog(
    options: CourseEditOptions,
    onChoose: (CourseEditTarget) -> Unit,
    onDismiss: () -> Unit,
) {
    val whole = options.whole ?: return
    val week = options.single.weeks.firstOrNull()
    AppAlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Rounded.Edit, contentDescription = null) },
        title = { Text(stringResource(R.string.schedule_edit_course_title)) },
        text = {
            Text(
                when {
                    week == null -> stringResource(R.string.schedule_edit_scope_slots, whole.courses.size)
                    whole.courses.size > 1 -> stringResource(R.string.schedule_edit_scope_week_and_slots, week, whole.courses.size)
                    else -> stringResource(R.string.schedule_edit_scope_week, week)
                },
            )
        },
        stackActions = true,
        confirmButton = {
            AppDialogPrimaryButton(
                onClick = { onChoose(options.single) },
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("course-edit-single"),
                adaptiveHeight = true,
            ) { Text(stringResource(R.string.schedule_edit_single)) }
        },
        dismissButton = {
            AppDialogSecondaryButton(
                onClick = { onChoose(whole) },
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("course-edit-whole"),
                adaptiveHeight = true,
            ) { Text(stringResource(R.string.schedule_edit_whole)) }
        },
    )
}

@Composable
internal fun CourseEditTarget.hint(): String? = when (mode) {
    CourseEditMode.Shared -> stringResource(R.string.schedule_edit_shared_hint, courses.size)
    CourseEditMode.Weeks -> stringResource(
        R.string.schedule_edit_weeks_hint,
        LocalContext.current.weekRangesText(compactWeekRanges(weeks)),
    )
    CourseEditMode.Slot -> null
}

internal fun CourseItem.withLegacyColor(colors: Map<String, Long>): CourseItem {
    if (colorArgb != null) return this
    val legacy = colors[id] ?: colors[title] ?: return this
    return copy(colorArgb = legacy)
}

/** Preserve the old shared title colour on siblings when one slot resets to the palette. */
internal fun clearEditedLegacyColors(
    updates: List<CourseItem>,
    allCourses: List<CourseItem>,
    colors: Map<String, Long>,
    setColor: (String, Long?) -> Unit,
) {
    if (colors.isEmpty()) return
    val ids = updates.mapTo(hashSetOf()) { it.id }
    val reset = updates.filter { it.colorArgb == null }
    reset.filter { it.id in colors }.forEach { setColor(it.id, null) }
    reset.map { it.title }.distinct().forEach { title ->
        val color = colors[title] ?: return@forEach
        allCourses.filter { it.title == title && it.id !in ids && it.id !in colors && it.colorArgb == null }
            .forEach { setColor(it.id, color) }
        setColor(title, null)
    }
}
