package com.x500x.cursimple.feature.schedule

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.School
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.x500x.cursimple.core.kernel.R as KernelR
import com.x500x.cursimple.core.kernel.model.resolveTermWeekNumber
import com.x500x.cursimple.feature.plugin.ui.AppCircleIconButton
import com.x500x.cursimple.feature.plugin.ui.rememberAppHaptics
import java.time.LocalDate
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TermStatsContent(stats: TermStats, modifier: Modifier = Modifier) {
    val weeks = stats.perWeek.size
    val current = resolveTermWeekNumber(stats.firstMonday, stats.today)
    var byWeek by rememberSaveable { mutableStateOf(false) }
    var week by rememberSaveable { mutableIntStateOf(current.coerceIn(1, weeks)) }
    var filter by rememberSaveable { mutableStateOf(ClassFilter.All) }
    var pickingWeek by rememberSaveable { mutableStateOf(false) }
    val haptics = rememberAppHaptics()
    val selection = if (byWeek) week.coerceIn(1, weeks) else null
    val period = remember(stats, selection) { if (selection == null) stats else stats.forWeek(selection) }
    val filtered = remember(period, filter) { period.filterBy(filter) }
    val scroll = rememberScrollState()
    fun openWeek(number: Int) {
        week = number
        byWeek = true
        pickingWeek = false
        haptics.tick()
    }
    androidx.compose.runtime.LaunchedEffect(selection) {
        if (scroll.value != 0) scroll.scrollTo(0)
    }
    Box(modifier, contentAlignment = Alignment.TopCenter) {
        Column(Modifier.widthIn(max = 720.dp).fillMaxSize().padding(horizontal = 16.dp).testTag("term-stats")) {
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                for (index in 0..1) {
                    val single = index == 1
                    SegmentedButton(
                        selected = byWeek == single,
                        onClick = { if (byWeek != single) { haptics.tick(); byWeek = single } },
                        shape = SegmentedButtonDefaults.itemShape(index, 2),
                        colors = SegmentedButtonDefaults.colors(
                            activeContainerColor = MaterialTheme.colorScheme.primaryContainer,
                            activeContentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        ),
                        modifier = Modifier.heightIn(min = 48.dp).testTag(if (single) "stats-single" else "stats-term"),
                        icon = {},
                    ) { Text(stringResource(if (single) R.string.stats_single else R.string.stats_term)) }
                }
            }
            Column(
                Modifier.weight(1f).fillMaxWidth().verticalScroll(scroll).padding(top = 12.dp, bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                if (selection != null) {
                    WeekNavigator(selection, weeks, stats.firstMonday, ::openWeek, onPick = { pickingWeek = true })
                }
                ProgressOverview(period, selection, stats.perWeek)
                if (stats.totalSessions == 0) {
                    EmptyStats(stringResource(R.string.stats_no_courses))
                } else {
                    FilterStrip(period, filter) { haptics.tick(); filter = it }
                    key(selection, filter) {
                        if (filtered.totalSessions == 0) {
                            EmptyStats(stringResource(if (filter == ClassFilter.All) R.string.stats_empty_week else R.string.stats_empty_filter))
                        } else {
                            DayDistribution(filtered, selection, filter)
                            if (selection == null) WeekDistribution(filtered, current, filter, ::openWeek)
                            CourseProgress(filtered)
                            AttendanceBreakdown(filtered)
                        }
                    }
                }
            }
        }
    }
    if (pickingWeek) {
        val timeline = remember(stats, filter) { stats.filterBy(filter) }
        StatsWeekPicker(timeline, current, selection, filter, ::openWeek) { pickingWeek = false }
    }
}

@Composable
private fun WeekNavigator(week: Int, weeks: Int, start: LocalDate, open: (Int) -> Unit, onPick: () -> Unit) {
    val monday = start.plusWeeks((week - 1).toLong())
    val sunday = monday.plusDays(6)
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
        AppCircleIconButton(onClick = { open(week - 1) }, enabled = week > 1, modifier = Modifier.testTag("stats-prev")) {
            Icon(Icons.Rounded.ChevronLeft, stringResource(R.string.free_time_prev_week))
        }
        Surface(onClick = onPick, modifier = Modifier.weight(1f).padding(horizontal = 8.dp).testTag("stats-pick-week"),
            shape = MaterialTheme.shapes.large, color = Color.Transparent) {
            Column(Modifier.heightIn(min = 48.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(KernelR.string.kernel_week_index, week), style = MaterialTheme.typography.titleMedium)
                    Icon(Icons.Rounded.ArrowDropDown, stringResource(R.string.stats_pick_week))
                }
                Text(stringResource(R.string.stats_dates, monday.monthValue, monday.dayOfMonth, sunday.monthValue, sunday.dayOfMonth),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        AppCircleIconButton(onClick = { open(week + 1) }, enabled = week < weeks, modifier = Modifier.testTag("stats-next")) {
            Icon(Icons.Rounded.ChevronRight, stringResource(R.string.free_time_next_week))
        }
    }
}

@Composable
private fun EmptyStats(message: String) {
    Column(Modifier.fillMaxWidth().padding(vertical = 20.dp).testTag("stats-empty-scope"),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Icon(Icons.Rounded.CalendarMonth, null, Modifier.size(32.dp), tint = MaterialTheme.colorScheme.primary)
        Text(message, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
    }
}

@Composable
private fun ProgressOverview(period: TermStats, week: Int?, allWeeks: List<Int>) {
    val colors = MaterialTheme.colorScheme
    val type = MaterialTheme.typography
    val total = period.totalSessions
    val fraction = if (total == 0) 0f else period.doneSessions.toFloat() / total
    Surface(Modifier.fillMaxWidth().testTag("stats-overview"), shape = RoundedCornerShape(20.dp),
        color = colors.primaryContainer.copy(alpha = 0.54f), contentColor = colors.onSurface) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                Box(contentAlignment = Alignment.Center) {
                    val diameter = if (LocalDensity.current.fontScale > 1.15f) 92.dp else 84.dp
                    CircularProgressIndicator(progress = { fraction }, modifier = Modifier.size(diameter), strokeWidth = 7.dp,
                        trackColor = colors.primary.copy(alpha = 0.15f), gapSize = 0.dp)
                    Text(if (total == 0) "—" else stringResource(R.string.stats_percent, (fraction * 100).roundToInt()),
                        style = type.titleMedium, fontWeight = FontWeight.Bold, color = colors.onSurface)
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(stringResource(R.string.stats_total_sessions), style = type.labelLarge, color = colors.onSurfaceVariant)
                    Text(stringResource(R.string.stats_count_sessions, total), style = type.headlineSmall,
                        fontWeight = FontWeight.Bold, modifier = Modifier.testTag("stats-total"))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(stringResource(R.string.stats_sessions_done, period.doneSessions), style = type.bodySmall)
                        Text(stringResource(R.string.stats_sessions_left, total - period.doneSessions), style = type.bodySmall)
                    }
                }
            }
            androidx.compose.material3.HorizontalDivider(color = colors.primary.copy(alpha = 0.15f))
            FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(stringResource(R.string.stats_courses, period.courses.size), style = type.labelLarge)
                Text(stringResource(R.string.stats_periods, period.totalPeriods), style = type.labelLarge)
                Text(stringResource(R.string.stats_days, period.classDays), style = type.labelLarge)
            }
            if (week != null && week > 1) {
                val difference = total - allWeeks[week - 2]
                val change = when {
                    difference > 0 -> stringResource(R.string.stats_more, difference)
                    difference < 0 -> stringResource(R.string.stats_less, -difference)
                    else -> stringResource(R.string.stats_same)
                }
                Text(change, style = type.bodyMedium, color = colors.primary, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
private fun FilterStrip(stats: TermStats, filter: ClassFilter, onSelect: (ClassFilter) -> Unit) {
    val colors = MaterialTheme.colorScheme
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val columns = if (maxWidth < 304.dp * LocalDensity.current.fontScale) 2 else 4
        Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.selectableGroup()) {
            for (row in ClassFilter.entries.chunked(columns)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (kind in row) {
                        val active = filter == kind
                        val icon = when (kind) {
                            ClassFilter.All -> Icons.Rounded.School
                            ClassFilter.Early -> Icons.Rounded.WbSunny
                            ClassFilter.Evening -> Icons.Rounded.Bedtime
                            ClassFilter.Weekend -> Icons.Rounded.CalendarMonth
                        }
                        val count = when (kind) {
                            ClassFilter.All -> stats.totalSessions
                            ClassFilter.Early -> stats.earlyMorningSessions
                            ClassFilter.Evening -> stats.eveningSessions
                            ClassFilter.Weekend -> stats.weekendSessions
                        }
                        Surface(selected = active, onClick = { onSelect(if (active) ClassFilter.All else kind) },
                            modifier = Modifier.weight(1f).testTag("stats-filter-${kind.name.lowercase()}"),
                            color = if (active) colors.primary else colors.surfaceContainer,
                            contentColor = if (active) colors.onPrimary else colors.onSurface,
                            shape = RoundedCornerShape(16.dp)) {
                            Column(Modifier.heightIn(min = 56.dp).padding(vertical = 10.dp, horizontal = 2.dp),
                                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Icon(icon, null, Modifier.size(16.dp), tint = if (active) colors.onPrimary else colors.primary)
                                    Text(count.toString(), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                }
                                Text(stringResource(kind.label), style = MaterialTheme.typography.labelMedium, textAlign = TextAlign.Center)
                            }
                        }
                    }
                }
            }
        }
    }
}

internal val ClassFilter.label: Int get() = when (this) {
    ClassFilter.All -> R.string.stats_all
    ClassFilter.Early -> R.string.stats_early_morning
    ClassFilter.Evening -> R.string.stats_evening
    ClassFilter.Weekend -> R.string.stats_weekend
}
