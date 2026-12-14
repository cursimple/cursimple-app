package com.x500x.cursimple.feature.schedule

import com.x500x.cursimple.feature.plugin.ui.AppFilterChip
import com.x500x.cursimple.feature.plugin.ui.AppOutlinedButton
import com.x500x.cursimple.feature.plugin.ui.pressFeedback
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Checklist
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.OpenWith
import androidx.compose.material.icons.rounded.SettingsBackupRestore
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import com.x500x.cursimple.feature.plugin.ui.AppModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import java.time.LocalDate
import com.x500x.cursimple.core.kernel.model.CourseItem
import com.x500x.cursimple.core.kernel.model.ClassSlotTime
import com.x500x.cursimple.core.kernel.model.CourseTimeSlot
import com.x500x.cursimple.feature.plugin.ui.AppDialogTone
import com.x500x.cursimple.feature.plugin.ui.AppDialogDangerButton
import com.x500x.cursimple.feature.plugin.ui.AppAlertDialog
import com.x500x.cursimple.feature.plugin.ui.AppDialogPrimaryButton
import com.x500x.cursimple.feature.plugin.ui.AppDialogSecondaryButton
import androidx.compose.material.icons.rounded.Restore

/** Long-press actions expose editing, moving and removal alongside batch reminder selection. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun CourseActionSheet(
    course: CourseItem,
    manual: Boolean,
    pluginOverride: Boolean,
    onDismiss: () -> Unit,
    onEdit: () -> Unit,
    onMove: () -> Unit,
    onCopy: () -> Unit,
    onSetReminder: () -> Unit,
    onMultiSelect: () -> Unit,
    onDelete: () -> Unit,
    onDeleteCurrent: (() -> Unit)? = null,
    canDeleteCurrent: Boolean = onDeleteCurrent != null,
    onRestorePlugin: () -> Unit,
    onAddAtPosition: () -> Unit,
    position: CourseTimeSlot = course.time,
    /** Courses sharing the pressed cell; with two or more, the sheet shows a switcher. */
    siblings: List<CourseItem> = emptyList(),
    onSelectCourse: (CourseItem) -> Unit = {},
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var confirmDelete by remember { mutableStateOf(false) }
    var deleteChoiceOpen by remember { mutableStateOf(false) }
    var deleteScope by remember { mutableStateOf<CourseDeleteScope?>(null) }
    var confirmRestore by remember { mutableStateOf(false) }

    AppModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = course.title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                maxLines = 2,
            )
            Text(
                text = courseActionSubtitle(course, position),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (siblings.size > 1) {
                Spacer(Modifier.size(4.dp))
                Text(
                    text = stringResource(R.string.schedule_overlap_pick_title, siblings.size),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                FlowRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("course-action-switcher"),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    siblings.forEach { sibling ->
                        AppFilterChip(
                            selected = sibling.id == course.id,
                            onClick = { onSelectCourse(sibling) },
                            label = { Text(sibling.title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            modifier = Modifier.testTag("course-action-switch-${sibling.id}"),
                        )
                    }
                }
            }
            Spacer(Modifier.size(8.dp))

            CourseActionRow(
                icon = Icons.Rounded.Add,
                title = stringResource(R.string.schedule_course_action_add_at_position),
                subtitle = stringResource(R.string.schedule_course_action_add_at_position_desc),
                onClick = onAddAtPosition,
            )
            CourseActionRow(
                icon = Icons.Rounded.Edit,
                title = stringResource(R.string.schedule_action_edit),
                subtitle = stringResource(
                    if (manual) {
                        R.string.schedule_course_action_edit_desc
                    } else {
                        R.string.schedule_course_action_edit_plugin_desc
                    },
                ),
                onClick = onEdit,
            )
            CourseActionRow(
                icon = Icons.Rounded.OpenWith,
                title = stringResource(R.string.schedule_course_action_move),
                subtitle = stringResource(R.string.schedule_course_action_move_desc),
                onClick = onMove,
            )
            CourseActionRow(
                icon = Icons.Rounded.ContentCopy,
                title = stringResource(R.string.schedule_course_action_copy),
                subtitle = stringResource(R.string.schedule_course_action_copy_desc),
                onClick = onCopy,
            )
            CourseActionRow(
                icon = Icons.Rounded.NotificationsActive,
                title = stringResource(R.string.schedule_course_detail_set_reminder),
                subtitle = stringResource(R.string.schedule_course_action_reminder_desc),
                onClick = onSetReminder,
            )
            CourseActionRow(
                icon = Icons.Rounded.Checklist,
                title = stringResource(R.string.schedule_course_action_multi_select),
                subtitle = stringResource(R.string.schedule_course_action_multi_select_desc),
                onClick = onMultiSelect,
            )
            if (pluginOverride) {
                CourseActionRow(
                    icon = Icons.Rounded.SettingsBackupRestore,
                    title = stringResource(R.string.schedule_action_restore_plugin),
                    subtitle = stringResource(R.string.schedule_course_action_restore_desc),
                    onClick = { confirmRestore = true },
                )
            }
            if (canRemoveCourseFromSchedule(pluginOverride)) {
                CourseActionRow(
                    icon = Icons.Rounded.DeleteOutline,
                    title = stringResource(R.string.schedule_action_delete),
                    subtitle = stringResource(R.string.schedule_course_action_delete_desc),
                    tint = MaterialTheme.colorScheme.error,
                    onClick = {
                        if (canDeleteCurrent) deleteChoiceOpen = true else deleteScope = CourseDeleteScope.All
                    },
                )
            }
            Spacer(Modifier.size(8.dp))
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
                if (scope == CourseDeleteScope.Current) onDeleteCurrent?.invoke() else onDelete()
            },
        )
    }

    if (confirmRestore) {
        AppAlertDialog(
            onDismissRequest = { confirmRestore = false },
            icon = { Icon(Icons.Rounded.Restore, contentDescription = null, modifier = Modifier.size(22.dp)) },
            title = { Text(stringResource(R.string.schedule_course_detail_restore_plugin_title)) },
            text = { Text(stringResource(R.string.schedule_course_detail_restore_plugin_body, course.title)) },
            confirmButton = {
                AppDialogPrimaryButton(onClick = {
                    confirmRestore = false
                    onRestorePlugin()
                }) { Text(stringResource(R.string.schedule_action_restore_plugin)) }
            },
            dismissButton = {
                AppDialogSecondaryButton(onClick = { confirmRestore = false }) {
                    Text(stringResource(R.string.schedule_action_cancel))
                }
            },
        )
    }
}

internal enum class CourseDeleteScope { Current, All }

@Composable
internal fun CourseDeleteChoiceDialog(
    onDismiss: () -> Unit,
    onSelect: (CourseDeleteScope) -> Unit,
) {
    AppAlertDialog(
        onDismissRequest = onDismiss,
        tone = AppDialogTone.Danger,
        icon = { Icon(Icons.Rounded.DeleteOutline, contentDescription = null, modifier = Modifier.size(22.dp)) },
        title = { Text(stringResource(R.string.schedule_course_delete_scope_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                CourseActionRow(
                    icon = Icons.Rounded.DeleteOutline,
                    title = stringResource(R.string.schedule_course_delete_current),
                    subtitle = stringResource(R.string.schedule_course_delete_current_desc),
                    tint = MaterialTheme.colorScheme.error,
                    onClick = { onSelect(CourseDeleteScope.Current) },
                )
                CourseActionRow(
                    icon = Icons.Rounded.DeleteOutline,
                    title = stringResource(R.string.schedule_course_delete_all),
                    subtitle = stringResource(R.string.schedule_course_delete_all_desc),
                    tint = MaterialTheme.colorScheme.error,
                    onClick = { onSelect(CourseDeleteScope.All) },
                )
            }
        },
        confirmButton = {
            AppDialogSecondaryButton(onClick = onDismiss) { Text(stringResource(R.string.schedule_action_cancel)) }
        },
    )
}

@Composable
internal fun CourseDeleteConfirmDialog(
    courseTitle: String,
    scope: CourseDeleteScope,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    AppAlertDialog(
        onDismissRequest = onDismiss,
        tone = AppDialogTone.Danger,
        icon = { Icon(Icons.Rounded.DeleteOutline, contentDescription = null, modifier = Modifier.size(22.dp)) },
        title = {
            Text(
                stringResource(
                    if (scope == CourseDeleteScope.Current) R.string.schedule_course_delete_current_confirm_title
                    else R.string.schedule_library_delete_title,
                ),
            )
        },
        text = {
            Text(
                stringResource(
                    if (scope == CourseDeleteScope.Current) R.string.schedule_course_delete_current_confirm_body
                    else R.string.schedule_library_delete_body,
                    courseTitle,
                ),
            )
        },
        confirmButton = {
            AppDialogDangerButton(onClick = onConfirm) { Text(stringResource(R.string.schedule_library_delete_confirm)) }
        },
        dismissButton = {
            AppDialogSecondaryButton(onClick = onDismiss) { Text(stringResource(R.string.schedule_action_cancel)) }
        },
    )
}

internal fun canRemoveCourseFromSchedule(pluginOverride: Boolean): Boolean = true

@Composable
private fun CourseActionRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    tint: Color = MaterialTheme.colorScheme.onSurface,
) {
    val haptics = com.x500x.cursimple.feature.plugin.ui.rememberAppHaptics()
    val press = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    val colors = MaterialTheme.colorScheme
    val isDestructive = tint == colors.error
    val containerColor = if (isDestructive) {
        colors.errorContainer.copy(alpha = 0.55f)
    } else {
        colors.surfaceVariant.copy(alpha = 0.50f)
    }
    val borderColor = if (isDestructive) {
        colors.error.copy(alpha = 0.28f)
    } else {
        colors.outlineVariant.copy(alpha = 0.45f)
    }
    val iconBg = if (isDestructive) colors.error.copy(alpha = 0.14f) else colors.primary.copy(alpha = 0.12f)
    val iconTint = if (isDestructive) colors.error else colors.primary
    Surface(
        onClick = {
            haptics.click()
            onClick()
        },
        interactionSource = press,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 58.dp)
            .let { modifier -> with(modifier) { pressFeedback(press) } },
        shape = RoundedCornerShape(18.dp),
        color = containerColor,
        border = androidx.compose.foundation.BorderStroke(1.dp, borderColor),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .background(iconBg, androidx.compose.foundation.shape.CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = iconTint,
                    modifier = Modifier.size(20.dp),
                )
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = if (isDestructive) colors.onErrorContainer else colors.onSurface,
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (isDestructive) colors.onErrorContainer.copy(alpha = 0.8f) else colors.onSurfaceVariant,
                )
            }
            Icon(
                imageVector = androidx.compose.material.icons.Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                contentDescription = null,
                tint = colors.onSurfaceVariant.copy(alpha = 0.6f),
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

@Composable
private fun courseActionSubtitle(course: CourseItem, position: CourseTimeSlot): String {
    val weekday = stringResource(scheduleWeekdayFullRes(position.dayOfWeek))
    val nodes = schedulePeriodText(position.startNode, position.endNode)
    return listOfNotNull(
        "$weekday $nodes",
        course.location.takeIf { it.isNotBlank() },
    ).joinToString("  ")
}

/**
 * Moving preserves duration; overlapping destinations remain selectable with an advisory
 * conflict list.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun MoveCourseDialog(
    course: CourseItem,
    maxNodeCount: Int,
    existingCourses: List<CourseItem>,
    onDismiss: () -> Unit,
    onConfirm: (CourseTimeSlot) -> Unit,
    slotTimes: List<ClassSlotTime> = emptyList(),
) {
    val span = (course.time.endNode - course.time.startNode + 1).coerceAtLeast(1)
    // Preserve out-of-profile positions when opening the picker rather than silently clamping.
    val nodeCeiling = maxOf(slotTimes.maxOfOrNull { it.endNode } ?: maxNodeCount, course.time.endNode)
    val periods = remember(slotTimes, nodeCeiling) { coursePeriodSlots(slotTimes, nodeCeiling) }
    val maxStartNode = (nodeCeiling - span + 1).coerceAtLeast(1)
    var dayOfWeek by remember(course.id) { mutableIntStateOf(course.time.dayOfWeek.coerceIn(1, 7)) }
    var startNode by remember(course.id) {
        mutableIntStateOf(course.time.startNode.coerceIn(1, maxStartNode))
    }
    val endNode = startNode + span - 1
    val target = CourseTimeSlot(dayOfWeek = dayOfWeek, startNode = startNode, endNode = endNode)
    val unchanged = target == course.time

    // Report overlaps without blocking the move.
    val overlapping = remember(existingCourses, course.id, dayOfWeek, startNode, endNode) {
        existingCourses.filter {
            it.id != course.id &&
                it.time.dayOfWeek == dayOfWeek &&
                it.time.startNode <= endNode &&
                it.time.endNode >= startNode
        }
    }

    AppAlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Rounded.OpenWith, contentDescription = null, modifier = Modifier.size(22.dp)) },
        title = { Text(stringResource(R.string.schedule_move_dialog_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = course.title,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                )

                Text(
                    text = stringResource(R.string.schedule_move_dialog_weekday),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    (1..7).forEach { day ->
                        AppFilterChip(
                            selected = dayOfWeek == day,
                            onClick = { dayOfWeek = day },
                            label = { Text(stringResource(scheduleWeekdayFullRes(day)), maxLines = 1) },
                        )
                    }
                }

                CoursePeriodField(
                    label = stringResource(R.string.schedule_move_dialog_start_node),
                    slots = periods,
                    choices = periods.filter { it.startNode <= maxStartNode },
                    node = startNode,
                    onSelect = { startNode = it.startNode },
                )

                if (overlapping.isNotEmpty()) {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.tertiaryContainer,
                    ) {
                        Text(
                            text = stringResource(
                                R.string.schedule_move_dialog_overlap,
                                overlapping.joinToString("、") { it.title },
                            ),
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onTertiaryContainer,
                        )
                    }
                }
            }
        },
        confirmButton = {
            AppDialogPrimaryButton(onClick = { onConfirm(target) }, enabled = !unchanged) {
                Text(stringResource(R.string.schedule_move_dialog_confirm))
            }
        },
        dismissButton = {
            AppDialogSecondaryButton(onClick = onDismiss) { Text(stringResource(R.string.schedule_action_cancel)) }
        },
    )
}
