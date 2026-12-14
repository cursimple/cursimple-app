package com.x500x.cursimple.app

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.x500x.cursimple.R
import com.x500x.cursimple.core.kernel.model.ScheduledCourseOccurrence
import com.x500x.cursimple.core.kernel.model.termWeekLabel
import com.x500x.cursimple.core.kernel.model.termWeekText
import com.x500x.cursimple.core.kernel.time.WeekStartDay
import com.x500x.cursimple.core.kernel.time.displayWeekStartOf
import com.x500x.cursimple.core.kernel.time.displayWeekTermIndex
import com.x500x.cursimple.feature.plugin.ui.AppAlertDialog
import com.x500x.cursimple.feature.plugin.ui.AppCircleIconButton
import com.x500x.cursimple.feature.plugin.ui.AppDialogPrimaryButton
import com.x500x.cursimple.feature.plugin.ui.AppDialogSecondaryButton
import com.x500x.cursimple.feature.plugin.ui.AppOutlinedButton
import com.x500x.cursimple.feature.schedule.CalendarMonthPicker
import com.x500x.cursimple.feature.schedule.time.LocalAppZone
import com.x500x.cursimple.feature.schedule.time.today
import java.time.LocalDate

/** Both picker modes edit the same day. Browsing a different week keeps the selection intact. */
@Composable
internal fun OverrideDatePicker(
    title: String,
    initial: LocalDate?,
    termStart: LocalDate?,
    termWeekCount: Int,
    weekStartDay: WeekStartDay,
    preview: (LocalDate) -> List<ScheduledCourseOccurrence>,
    onConfirm: (LocalDate) -> Unit,
    onDismiss: () -> Unit,
) {
    val today = LocalAppZone.current.today()
    var selected by rememberSaveable(initial) { mutableStateOf(initial ?: today) }
    var weekStart by rememberSaveable(initial, weekStartDay) { mutableStateOf(displayWeekStartOf(selected, weekStartDay)) }
    var byWeek by rememberSaveable { mutableStateOf(true) }
    fun select(day: LocalDate) {
        selected = day
        weekStart = displayWeekStartOf(day, weekStartDay)
    }

    AppAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        modifier = Modifier.testTag("override-date-picker"),
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                    listOf(R.string.settings_override_by_week, R.string.settings_override_by_date).forEachIndexed { index, label ->
                        SegmentedButton(
                            selected = byWeek == (index == 0),
                            onClick = { byWeek = index == 0 },
                            shape = SegmentedButtonDefaults.itemShape(index, 2),
                        ) { Text(stringResource(label)) }
                    }
                }
                Text(formatLongDate(selected), style = MaterialTheme.typography.titleSmall, modifier = Modifier.testTag("override-selected-date"))
                if (byWeek) {
                    OverrideWeekPreview(weekStart, selected, termStart, termWeekCount, weekStartDay, preview, { weekStart = it }, ::select)
                } else {
                    Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        CalendarMonthPicker(selected, ::select, weekStartDayOfWeek = weekStartDay.dayOfWeek.value, title = {})
                        val courses = remember(selected, preview) { preview(selected) }
                        OverridePreviewCourses(courses)
                    }
                }
            }
        },
        confirmButton = {
            AppDialogPrimaryButton(onClick = { onConfirm(selected) }) { Text(stringResource(R.string.settings_confirm)) }
        },
        dismissButton = {
            AppDialogSecondaryButton(onClick = onDismiss) { Text(stringResource(R.string.settings_cancel)) }
        },
    )
}

@Composable
private fun OverrideWeekPreview(
    weekStart: LocalDate,
    selected: LocalDate,
    termStart: LocalDate?,
    termWeekCount: Int,
    weekStartDay: WeekStartDay,
    preview: (LocalDate) -> List<ScheduledCourseOccurrence>,
    onWeek: (LocalDate) -> Unit,
    onSelect: (LocalDate) -> Unit,
) {
    val context = LocalContext.current
    val week = termStart?.let { displayWeekTermIndex(it, weekStart) }
    val range = "${formatShortDate(weekStart)}–${formatShortDate(weekStart.plusDays(6))}"
    var choosingWeek by remember { mutableStateOf(false) }
    val previews = remember(weekStart, preview) {
        (0L..6L).map { offset -> weekStart.plusDays(offset).let { it to preview(it) } }
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        AppCircleIconButton(onClick = { onWeek(weekStart.minusWeeks(1)) }) {
            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, stringResource(R.string.settings_override_previous_week))
        }
        Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
            if (termStart != null && week != null) {
                AppOutlinedButton(onClick = { choosingWeek = true }, modifier = Modifier.fillMaxWidth().testTag("override-week-menu")) {
                    Text(context.termWeekText(termWeekLabel(week)))
                }
                DropdownMenu(expanded = choosingWeek, onDismissRequest = { choosingWeek = false }, modifier = Modifier.heightIn(max = 320.dp)) {
                    val firstWeek = displayWeekStartOf(displayWeekStartOf(termStart, WeekStartDay.Monday), weekStartDay)
                    (1..termWeekCount.coerceAtLeast(1)).forEach { index ->
                        DropdownMenuItem(
                            text = { Text(context.termWeekText(termWeekLabel(index))) },
                            onClick = { choosingWeek = false; onWeek(firstWeek.plusWeeks(index - 1L)) },
                            modifier = Modifier.testTag("override-pick-week-$index"),
                        )
                    }
                }
            } else {
                Text(range, style = MaterialTheme.typography.titleSmall)
            }
        }
        AppCircleIconButton(onClick = { onWeek(weekStart.plusWeeks(1)) }) {
            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, stringResource(R.string.settings_override_next_week))
        }
    }
    if (week != null) Text(range, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    val daysScroll = remember(weekStart) { androidx.compose.foundation.ScrollState(0) }
    Column(Modifier.verticalScroll(daysScroll).selectableGroup(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        previews.forEach { (day, occurrences) ->
            val active = day == selected
            val shape = RoundedCornerShape(12.dp)
            Surface(
                color = if (active) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                contentColor = if (active) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                shape = shape,
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).clip(shape)
                    .testTag("override-day-$day").selectable(active, role = Role.RadioButton, onClick = { onSelect(day) }),
            ) {
                Column(Modifier.padding(horizontal = 12.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(formatLongDate(day), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                    if (active) {
                        OverridePreviewCourses(occurrences)
                    } else {
                        Text(
                            if (occurrences.isEmpty()) stringResource(R.string.settings_override_preview_empty)
                            else occurrences.joinToString(", ", limit = 2, truncated = "…") { it.title },
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun OverridePreviewCourses(courses: List<ScheduledCourseOccurrence>) {
    if (courses.isEmpty()) {
        Text(stringResource(R.string.settings_override_preview_empty), style = MaterialTheme.typography.bodySmall)
    } else {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            courses.forEach { occurrence ->
                val course = occurrence.course
                val time = occurrence.start?.let { "${it}–${occurrence.end}" } ?: stringResource(
                    R.string.settings_override_cancel_course_nodes, nodeSpanText(course.time.startNode, course.time.endNode),
                )
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(occurrence.title, style = MaterialTheme.typography.bodyMedium)
                    Text(
                        listOf(time, occurrence.location).filter(String::isNotBlank).joinToString("  "),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}
