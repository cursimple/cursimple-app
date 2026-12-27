package com.x500x.cursimple.feature.schedule

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.x500x.cursimple.core.kernel.model.weekdayNameRes
import com.x500x.cursimple.feature.plugin.ui.AppCircleIconButton
import com.x500x.cursimple.feature.plugin.ui.AppModalBottomSheet
import com.x500x.cursimple.feature.plugin.ui.AppOutlinedButton
import com.x500x.cursimple.feature.plugin.ui.rememberAppHaptics
import java.time.DayOfWeek
import kotlin.math.roundToInt

@Composable
private fun Heading(title: String, trailing: String? = null) {
    FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
        verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        if (trailing != null) Text(trailing, Modifier.padding(top = 2.dp),
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
internal fun DayDistribution(stats: TermStats, week: Int?, filter: ClassFilter) {
    val colors = MaterialTheme.colorScheme
    val type = MaterialTheme.typography
    val haptics = rememberAppHaptics()
    val peak = checkNotNull(stats.peakDay).value - 1
    var day by rememberSaveable { mutableIntStateOf(peak) }
    val peakCount = stats.perDay[peak]
    val name = stringResource(weekdayNameRes(peak + 1))
    val label = if (filter == ClassFilter.All) stringResource(R.string.stats_day_load)
        else stringResource(R.string.stats_distribution, stringResource(filter.label))
    Column(Modifier.fillMaxWidth().testTag("term-stats-highlight-detail"), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Heading(label, stringResource(R.string.stats_busiest_day, name, peakCount))
        if (filter == ClassFilter.Early || filter == ClassFilter.Evening) {
            Text(stringResource(if (filter == ClassFilter.Early) R.string.stats_early_rule else R.string.stats_evening_rule),
                style = type.bodySmall, color = colors.onSurfaceVariant)
        }
        BoxWithConstraints(Modifier.fillMaxWidth().testTag("stats-day-chart")) {
            val compact = maxWidth < 48.dp * 7
            @Composable fun DayBar(index: Int, modifier: Modifier) {
                val count = stats.perDay[index]
                val selected = day == index
                val weekday = stringResource(weekdayNameRes(index + 1))
                val fullLabel = stringResource(R.string.stats_day_count, weekday, count)
                val fraction = count.toFloat() / peakCount
                val tint = when {
                    count == 0 -> colors.outlineVariant
                    selected -> colors.primary
                    else -> colors.primary.copy(alpha = 0.42f)
                }
                Surface(
                    selected = selected,
                    onClick = { haptics.tick(); day = index },
                    modifier = modifier.testTag("stats-day-${index + 1}").semantics { contentDescription = fullLabel },
                    shape = RoundedCornerShape(12.dp),
                    color = if (selected) colors.primaryContainer.copy(alpha = 0.48f) else Color.Transparent,
                    contentColor = if (selected) colors.primary else colors.onSurfaceVariant,
                ) {
                    if (compact) {
                        Row(Modifier.heightIn(min = 48.dp).padding(horizontal = 12.dp),
                            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(weekday, Modifier.weight(0.34f), style = type.labelMedium)
                            Box(Modifier.weight(0.66f)) {
                                val bar = if (count == 0) Modifier.width(2.dp) else Modifier.fillMaxWidth(fraction)
                                Box(bar.height(12.dp).background(tint, RoundedCornerShape(6.dp)))
                            }
                            Box(Modifier.width(36.dp), contentAlignment = Alignment.CenterEnd) {
                                Text(count.toString(), style = type.labelMedium, fontWeight = FontWeight.Bold)
                            }
                        }
                    } else {
                        Column(Modifier.padding(vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(count.toString(), style = type.labelMedium, fontWeight = FontWeight.Bold)
                            Box(Modifier.height(68.dp).width(20.dp), contentAlignment = Alignment.BottomCenter) {
                                Box(Modifier.fillMaxWidth().height((68f * fraction).coerceAtLeast(if (count == 0) 2f else 6f).dp)
                                    .background(tint, RoundedCornerShape(6.dp)))
                            }
                            Text(stringResource(shortWeekdayRes(DayOfWeek.of(index + 1))), style = type.labelMedium)
                        }
                    }
                }
            }
            if (compact) {
                Column { repeat(7) { DayBar(it, Modifier.fillMaxWidth()) } }
            } else {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
                    repeat(7) { DayBar(it, Modifier.weight(1f)) }
                }
            }
        }
        key(day) { DayFocus(stats, week, day) }
    }
}

/** One recurring slot at a time. A changed title, room or teacher is its own slot. */
private data class Slot(
    val title: String, val room: String, val teacher: String,
    val first: Int, val last: Int, val clock: String?,
)

@Composable
private fun DayFocus(stats: TermStats, week: Int?, day: Int) {
    val appContext = LocalContext.current
    val slots = remember(stats, day) {
        stats.sessions.asSequence().filter { it.weekday == day }.groupBy({ session ->
            val lesson = session.occurrence
            val time = lesson.course.time
            Slot(session.title, lesson.location, lesson.teacher, time.startNode, time.endNode,
                if (lesson.hasTime) "${lesson.start}–${lesson.end}" else null)
        }, { it.week }).entries.sortedByDescending { it.value.size }
    }
    val colors = MaterialTheme.colorScheme
    val type = MaterialTheme.typography
    var index by rememberSaveable { mutableIntStateOf(0) }
    val text = stringResource(weekdayNameRes(day + 1))
    val date = week?.let { stats.firstMonday.plusWeeks((it - 1).toLong()).plusDays(day.toLong()) }
    val dayLabel = if (date == null) text else stringResource(R.string.schedule_day_sheet_title, date.monthValue, date.dayOfMonth, text)
    Surface(Modifier.fillMaxWidth().testTag("stats-day-focus"), shape = MaterialTheme.shapes.large,
        color = colors.surfaceContainer, contentColor = colors.onSurface) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            if (slots.isEmpty()) {
                Text(stringResource(R.string.stats_no_match_day, dayLabel), style = type.bodyMedium)
            } else {
                val selected = index.coerceIn(slots.indices)
                val (slot, weeks) = slots[selected]
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(dayLabel, color = colors.primary, style = type.labelLarge)
                        Text(slot.title, style = type.titleMedium, fontWeight = FontWeight.SemiBold)
                    }
                    if (slots.size > 1) {
                        AppCircleIconButton(onClick = { index = (selected + slots.size - 1) % slots.size },
                            modifier = Modifier.testTag("stats-slot-prev")) {
                            Icon(Icons.Rounded.ChevronLeft, stringResource(R.string.stats_prev_slot))
                        }
                        Text("${selected + 1}/${slots.size}", style = type.labelSmall, modifier = Modifier.padding(horizontal = 4.dp))
                        AppCircleIconButton(onClick = { index = (selected + 1) % slots.size },
                            modifier = Modifier.testTag("stats-slot-next")) {
                            Icon(Icons.Rounded.ChevronRight, stringResource(R.string.stats_next_slot))
                        }
                    }
                }
                val range = if (week == null) appContext.weekRangesText(compactWeekRanges(weeks)) else null
                val time = slot.clock ?: schedulePeriodText(slot.first, slot.last)
                Text(listOfNotNull(time, range).joinToString("  ·  "), color = colors.onSurfaceVariant, style = type.bodyMedium)
                val place = listOf(slot.room, slot.teacher).filter(String::isNotBlank).joinToString("  ·  ")
                if (place.isNotEmpty()) Text(place, color = colors.onSurfaceVariant, style = type.bodyMedium)
            }
        }
    }
}

@Composable
internal fun WeekDistribution(stats: TermStats, current: Int, filter: ClassFilter, open: (Int) -> Unit) {
    val peak = checkNotNull(stats.peakWeekIndex)
    var showWeeks by rememberSaveable { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.testTag("term-stats-weeks")) {
        Heading(stringResource(R.string.stats_per_week), stringResource(R.string.stats_busiest_week, peak + 1, stats.perWeek[peak]))
        Text(stringResource(R.string.stats_week_hint), color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodySmall)
        val limit = 24
        WeekGrid(stats.perWeek, current, null, open, limit)
        if (stats.perWeek.size > limit) {
            AppOutlinedButton(onClick = { showWeeks = true }, modifier = Modifier.align(Alignment.CenterHorizontally)) {
                Text(stringResource(R.string.stats_pick_week))
            }
        }
    }
    if (showWeeks) StatsWeekPicker(stats, current, null, filter, open) { showWeeks = false }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun StatsWeekPicker(stats: TermStats, current: Int, selected: Int?, filter: ClassFilter, open: (Int) -> Unit, dismiss: () -> Unit) {
    AppModalBottomSheet(onDismissRequest = dismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.stats_pick_week), Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
                if (current in 1..stats.perWeek.size) {
                    AppOutlinedButton(onClick = { open(current) }, modifier = Modifier.testTag("stats-current-week")) {
                        Text(stringResource(R.string.schedule_status_this_week))
                    }
                }
            }
            if (filter != ClassFilter.All) {
                Text(stringResource(R.string.stats_distribution, stringResource(filter.label)),
                    style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
            }
            WeekGrid(stats.perWeek, current, selected, open)
        }
    }
}

@Composable
private fun WeekGrid(counts: List<Int>, current: Int, selected: Int?, open: (Int) -> Unit, limit: Int? = null) {
    val colors = MaterialTheme.colorScheme
    val peak = counts.maxOrNull()?.coerceAtLeast(1) ?: 1
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val spacing = 8.dp
        val cols = ((maxWidth + spacing) / (60.dp * LocalDensity.current.fontScale.coerceAtLeast(1f) + spacing)).toInt().coerceIn(2, 8)
        val count = if (limit == null) counts.size else minOf(limit, counts.size)
        val rows = (count + cols - 1) / cols
        @Composable fun WeekRow(row: Int) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(spacing)) {
                repeat(cols) { column ->
                    val number = row * cols + column + 1
                    if (number > count) {
                        Spacer(Modifier.weight(1f))
                    } else {
                        val value = counts[number - 1]
                        val label = stringResource(R.string.stats_week_detail, number, value)
                        Surface(
                            onClick = { open(number) },
                            modifier = Modifier.weight(1f).testTag("term-stats-week-$number").semantics { contentDescription = label },
                            shape = RoundedCornerShape(12.dp),
                            color = when {
                                number == selected -> colors.primary
                                value == 0 -> colors.surfaceContainer
                                else -> colors.primary.copy(alpha = 0.06f + 0.25f * value / peak)
                            },
                            contentColor = if (number == selected) colors.onPrimary else colors.onSurface,
                            border = if (number == current) BorderStroke(1.5.dp, colors.primary) else null,
                        ) {
                            Column(Modifier.heightIn(min = 54.dp).padding(vertical = 6.dp), horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center) {
                                Text(stringResource(R.string.stats_week_short, number), style = MaterialTheme.typography.labelSmall)
                                Text(value.toString(), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }
        if (limit == null) {
            val start = ((selected ?: current).coerceIn(1, count) - 1) / cols
            LazyColumn(Modifier.heightIn(max = 460.dp), state = rememberLazyListState(initialFirstVisibleItemIndex = start),
                verticalArrangement = Arrangement.spacedBy(spacing), contentPadding = PaddingValues(bottom = 16.dp)) {
                items(rows) { WeekRow(it) }
            }
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(spacing)) { repeat(rows) { WeekRow(it) } }
        }
    }
}

@Composable
internal fun CourseProgress(stats: TermStats) {
    val colors = MaterialTheme.colorScheme
    val type = MaterialTheme.typography
    var expanded by rememberSaveable { mutableStateOf(false) }
    val limit = 3
    Column(Modifier.fillMaxWidth().testTag("stats-progress"), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Heading(stringResource(R.string.stats_by_course), stringResource(R.string.stats_done_over_total))
        val count = if (expanded) stats.courses.size else minOf(limit, stats.courses.size)
        repeat(count) { index ->
            val course = stats.courses[index]
            val percent = (course.total * 100f / stats.totalSessions).roundToInt()
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(course.title, Modifier.weight(1f), style = type.bodyMedium, fontWeight = FontWeight.Medium)
                    Text(stringResource(R.string.stats_percent, percent), style = type.labelLarge, color = colors.primary)
                    Text("${course.done} / ${course.total}", style = type.bodySmall, color = colors.onSurfaceVariant)
                }
                Box(Modifier.fillMaxWidth().height(7.dp).clip(RoundedCornerShape(4.dp)).background(colors.surfaceContainerHighest)) {
                    Box(Modifier.fillMaxWidth(course.progressFraction()).height(7.dp).background(colors.primary))
                }
            }
        }
        if (stats.courses.size > limit) {
            AppOutlinedButton(onClick = { expanded = !expanded }, modifier = Modifier.align(Alignment.CenterHorizontally).testTag("stats-course-toggle")) {
                Text(if (expanded) stringResource(R.string.stats_collapse) else stringResource(R.string.stats_show_courses, stats.courses.size))
                Icon(if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore, null, Modifier.size(20.dp))
            }
        }
    }
}

@Composable
internal fun AttendanceBreakdown(stats: TermStats) {
    val colors = MaterialTheme.colorScheme
    val rate = stats.attendanceRate
    Column(Modifier.fillMaxWidth().testTag("term-stats-rate"), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        HorizontalDivider(color = colors.outlineVariant)
        Heading(stringResource(R.string.stats_attendance), rate?.let { stringResource(R.string.stats_attendance_rate, (it * 100).roundToInt()) })
        if (rate == null) {
            Text(stringResource(R.string.stats_attendance_none), style = MaterialTheme.typography.bodyMedium,
                color = colors.onSurfaceVariant)
        } else {
            val parts = listOf(
                Triple(R.string.attendance_present, stats.attended, colors.primary),
                Triple(R.string.attendance_absent, stats.missed, colors.error),
                Triple(R.string.attendance_leave, stats.leave, colors.tertiary),
            )
            Row(Modifier.fillMaxWidth().height(12.dp).clip(RoundedCornerShape(6.dp))) {
                parts.forEach { (_, value, color) ->
                    if (value > 0) Spacer(Modifier.weight(value.toFloat()).height(12.dp).background(color))
                }
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                parts.forEach { (label, value, color) ->
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Box(Modifier.size(9.dp).background(color, RoundedCornerShape(3.dp)))
                        Text("${stringResource(label)} $value", style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        }
    }
}
