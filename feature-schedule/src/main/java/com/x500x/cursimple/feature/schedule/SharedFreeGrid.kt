package com.x500x.cursimple.feature.schedule

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.x500x.cursimple.core.kernel.model.ScheduledCourseOccurrence
import com.x500x.cursimple.core.kernel.model.formatScheduleNumberRange
import com.x500x.cursimple.core.kernel.model.weekdayNameRes
import com.x500x.cursimple.feature.plugin.ui.AppAtomicText
import com.x500x.cursimple.feature.plugin.ui.AppCircleIconButton
import com.x500x.cursimple.feature.plugin.ui.AppModalBottomSheet
import com.x500x.cursimple.feature.plugin.ui.AppFilterChip
import com.x500x.cursimple.feature.plugin.ui.AppOutlinedButton
import com.x500x.cursimple.feature.schedule.theme.CoursePaletteEntry
import com.x500x.cursimple.feature.schedule.theme.DefaultCoursePaletteDark
import com.x500x.cursimple.feature.schedule.theme.DefaultCoursePaletteLight
import java.time.LocalDate

private enum class Owner(val label: Int, val paletteIndex: Int) {
    Free(R.string.free_time_legend_both, 1),
    Mine(R.string.free_time_mine, 0),
    Theirs(R.string.free_time_theirs, 6),
    Both(R.string.free_time_busy_both, 3),
}

private val ComparisonBlock.owner: Owner get() = when {
    free -> Owner.Free
    theirs.isEmpty() -> Owner.Mine
    mine.isEmpty() -> Owner.Theirs
    else -> Owner.Both
}

private data class Selection(val day: ComparisonDay, val block: ComparisonBlock? = null)

@Composable
private fun Owner.colors(): CoursePaletteEntry {
    val dark = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    return (if (dark) DefaultCoursePaletteDark else DefaultCoursePaletteLight)[paletteIndex]
}

@Composable
private fun Owner.label(comparing: Boolean) = stringResource(when {
    comparing -> label
    this == Owner.Free -> R.string.free_time_empty_period
    else -> R.string.free_time_my_classes
})

@Composable
internal fun MergedWeekGrid(
    week: ComparisonWeek,
    today: LocalDate,
    comparing: Boolean,
    missingStart: Boolean,
    modifier: Modifier = Modifier,
) {
    var selection by remember(week) { mutableStateOf<Selection?>(null) }
    var freeOnly by rememberSaveable(comparing) { mutableStateOf(false) }
    val config = LocalConfiguration.current
    val inlineLegend = config.screenHeightDp < 500 && config.screenWidthDp >= 700
    val colors = MaterialTheme.colorScheme
    val type = MaterialTheme.typography
    val horizontal = rememberScrollState()
    val vertical = rememberScrollState()
    val scale = LocalDensity.current.fontScale
    val labelWidth = if (scale > 1.15f) 36.dp else 32.dp
    Column(modifier.fillMaxWidth().testTag("shared-free-week-grid")) {
        if (comparing) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (inlineLegend && !freeOnly) {
                    ComparisonLegend(comparing, Modifier.weight(1.5f))
                }
                Text(
                    text = if (week.freeCount == 0) stringResource(R.string.free_time_none)
                        else stringResource(R.string.free_time_total, week.freeCount),
                    modifier = Modifier.weight(1f)
                        .testTag(if (week.freeCount == 0) "shared-free-none" else "shared-free-summary"),
                    style = type.titleSmall, color = colors.primary, fontWeight = FontWeight.Bold,
                )
                if (week.freeCount > 0 || freeOnly) {
                    AppFilterChip(
                        selected = freeOnly, onClick = { freeOnly = !freeOnly },
                        label = { Text(stringResource(R.string.free_time_only)) },
                        leadingIcon = { Icon(if (freeOnly) Icons.Rounded.Check else Icons.Rounded.FilterList,
                            null, Modifier.size(18.dp)) },
                        modifier = Modifier.testTag("shared-free-filter"),
                    )
                }
            }
        }
        if (!freeOnly && !inlineLegend) {
            ComparisonLegend(comparing, Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp))
        }
        if (week.days.any { it.outside.isNotEmpty() }) {
            Text(stringResource(R.string.free_time_extra_hint), Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                color = colors.onSurfaceVariant, style = type.bodySmall)
        }
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 8.dp)) {
            val space = maxWidth - labelWidth
            // Show the full week if it fits. Otherwise leave the next day peeking into view.
            val fitsWeek = space >= 336.dp && (scale <= 1.15f || space >= 448.dp)
            val columns = if (fitsWeek) Modifier.fillMaxWidth() else Modifier.horizontalScroll(horizontal)
            val columnWidth = maxOf(48.dp, space / (if (scale > 1.15f) 4.25f else 5.25f))
            val rowHeight = maxOf(48.dp * scale.coerceAtLeast(1f), (maxHeight - 64.dp) / week.periods)
            Column(Modifier.fillMaxSize()) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.width(labelWidth), contentAlignment = Alignment.Center) {
                        Text(stringResource(R.string.free_time_period_axis), style = type.labelSmall, color = colors.onSurfaceVariant)
                    }
                    Row(columns.testTag("shared-free-days")) {
                        week.days.forEach { day ->
                            val current = day.date == today
                            val count = stringResource(R.string.free_time_day_count, day.freeCount)
                            val dateLabel = buildString {
                                append(day.label())
                                if (comparing) append(" · $count")
                                if (day.outside.isNotEmpty()) append(" · ${stringResource(R.string.free_time_outside)}")
                            }
                            Surface(
                                onClick = { selection = Selection(day) },
                                modifier = (if (fitsWeek) Modifier.weight(1f) else Modifier.width(columnWidth)).heightIn(min = 56.dp)
                                    .testTag("shared-free-day-${day.date.dayOfWeek.value}").semantics { contentDescription = dateLabel },
                                color = Color.Transparent, shape = MaterialTheme.shapes.medium,
                            ) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                                    Text(stringResource(shortWeekdayRes(day.date.dayOfWeek)), style = type.labelMedium,
                                        color = if (current) colors.primary else colors.onSurfaceVariant)
                                    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                                        Box(Modifier.size(28.dp).background(if (current) colors.primary else Color.Transparent, CircleShape),
                                            contentAlignment = Alignment.Center) {
                                            Text(day.date.dayOfMonth.toString(), style = type.labelLarge, fontWeight = FontWeight.Bold,
                                                color = if (current) colors.onPrimary else colors.onSurface)
                                        }
                                        if (day.outside.isNotEmpty()) {
                                            Icon(Icons.Rounded.Schedule, null, Modifier.align(Alignment.CenterEnd).size(12.dp), tint = colors.primary)
                                        }
                                    }
                                    if (freeOnly) AppAtomicText(count, style = type.labelSmall, color = colors.primary)
                                }
                            }
                        }
                    }
                }
                val startTimeByNode = remember(week.slots) {
                    buildMap { for (slot in week.slots) putIfAbsent(slot.startNode, slot.startTime) }
                }
                Column(Modifier.fillMaxWidth().verticalScroll(vertical)) {
                    Row(Modifier.fillMaxWidth()) {
                        Column(Modifier.width(labelWidth)) {
                            for (node in 1..week.periods) {
                                Column(Modifier.height(rowHeight).fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.Center) {
                                    Text(node.toString(), style = type.labelMedium, color = colors.onSurfaceVariant)
                                    val time = startTimeByNode[node]
                                    if (!time.isNullOrBlank() && scale <= 1.15f) {
                                        AppAtomicText(time, style = type.labelSmall, color = colors.onSurfaceVariant)
                                    }
                                }
                            }
                        }
                        Row(columns) {
                            week.days.forEach { day ->
                                Column(if (fitsWeek) Modifier.weight(1f) else Modifier.width(columnWidth)) {
                                    day.blocks.forEach { block ->
                                        if (freeOnly && !block.free) {
                                            Spacer(Modifier.fillMaxWidth().height(rowHeight * block.length).padding(2.dp)
                                                .background(colors.surfaceContainerLow, RoundedCornerShape(10.dp)))
                                        } else {
                                            WeekBlock(day, block, comparing, rowHeight, day.blocks.size == 1 && day.outside.isEmpty()) {
                                                selection = Selection(day, block)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                    Text(stringResource(if (comparing) R.string.free_time_scope else R.string.free_time_preview),
                        Modifier.padding(horizontal = 8.dp, vertical = 12.dp), style = type.bodySmall,
                        color = colors.onSurfaceVariant)
                    if (missingStart) Text(stringResource(R.string.free_time_missing_start),
                        Modifier.padding(horizontal = 8.dp).padding(bottom = 12.dp), style = type.bodySmall,
                        color = colors.onSurfaceVariant)
                }
            }
        }
    }
    selection?.let { choice ->
        ComparisonDetails(week, choice, comparing) { selection = null }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ComparisonLegend(comparing: Boolean, modifier: Modifier) {
    FlowRow(modifier, horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp), itemVerticalAlignment = Alignment.CenterVertically) {
        for (owner in Owner.entries) {
            if (!comparing && owner != Owner.Mine) continue
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                val key = owner.colors()
                Box(Modifier.size(10.dp).background(key.container, CircleShape)
                    .border(1.dp, key.onContainer.copy(alpha = 0.8f), CircleShape))
                Text(owner.label(comparing), style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun WeekBlock(
    day: ComparisonDay,
    block: ComparisonBlock,
    comparing: Boolean,
    rowHeight: Dp,
    fullDay: Boolean,
    onClick: () -> Unit,
) {
    val owner = block.owner
    val type = MaterialTheme.typography
    val colors = MaterialTheme.colorScheme
    val palette = owner.colors()
    val fill = when {
        !block.free -> palette.container
        !comparing -> colors.surfaceContainerLow
        else -> lerp(colors.surface, palette.container, 0.65f)
    }
    val ink = if (comparing || !block.free) palette.onContainer else colors.onSurfaceVariant
    val label = owner.label(comparing)
    val names = remember(block) { (block.mine + block.theirs).joinToString(" · ") { it.title } }
    val description = "${day.label()} ${block.periodLabel()} $label $names"
    Surface(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth().height(rowHeight * block.length)
            .testTag("shared-free-slot-${day.date.dayOfWeek.value}-${block.startNode}")
            .semantics { contentDescription = description },
        color = Color.Transparent, shape = RoundedCornerShape(10.dp),
    ) {
        Column(
            modifier = Modifier.fillMaxSize().padding(2.dp).background(fill, RoundedCornerShape(10.dp)).padding(2.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(3.dp, Alignment.CenterVertically),
        ) {
            if (block.free) {
                if (comparing) {
                    if (block.length >= 3) Icon(Icons.Rounded.EventAvailable, null, Modifier.size(18.dp), tint = ink)
                    AppAtomicText(stringResource(if (fullDay) R.string.free_time_whole_day else R.string.free_time_block_label),
                        style = type.labelMedium.copy(fontWeight = FontWeight.SemiBold), color = ink)
                    if (block.length >= 2 && !fullDay) AppAtomicText(formatScheduleNumberRange(block.startNode, block.endNode, "–"),
                        style = type.labelSmall, color = ink)
                }
            } else if (owner == Owner.Both) {
                Icon(Icons.Rounded.People, null, Modifier.size(18.dp), tint = ink)
                if (block.length >= 2) Text(label, style = type.labelSmall, textAlign = TextAlign.Center, color = ink)
            } else {
                if (comparing && block.length > 1) {
                    AppAtomicText(stringResource(if (owner == Owner.Mine) R.string.free_time_me_short else R.string.free_time_them_short),
                        style = type.labelSmall, color = ink)
                }
                Text(names, color = ink, style = type.labelMedium.copy(lineBreak = LineBreak.Heading), fontWeight = FontWeight.SemiBold,
                    textAlign = TextAlign.Center, overflow = TextOverflow.Ellipsis,
                    maxLines = if (block.length == 1) 2 else minOf(block.length * 2, 5))
            }
        }
    }
}

@Composable
private fun ComparisonDay.label() = stringResource(R.string.schedule_day_sheet_title, date.monthValue,
    date.dayOfMonth, stringResource(weekdayNameRes(date.dayOfWeek.value)))

@Composable
private fun ComparisonBlock.periodLabel(): String = if (startNode == endNode) {
    stringResource(R.string.free_time_one_period, startNode)
} else stringResource(R.string.free_time_periods, startNode, endNode)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ComparisonDetails(week: ComparisonWeek, choice: Selection, comparing: Boolean, close: () -> Unit) {
    val (day, block) = choice
    val colors = MaterialTheme.colorScheme
    val type = MaterialTheme.typography
    AppModalBottomSheet(onDismissRequest = close, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp).testTag("shared-free-detail"),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Column(Modifier.weight(1f)) {
                    Text(day.label(), style = type.titleLarge, fontWeight = FontWeight.Bold)
                    Text(if (block != null) block.periodLabel() else stringResource(
                        if (comparing) R.string.free_time_shared_title else R.string.free_time_empty_period),
                        style = type.bodyMedium, color = colors.onSurfaceVariant)
                }
                AppCircleIconButton(close, modifier = Modifier.testTag("shared-free-detail-close")) {
                    Icon(Icons.Rounded.Close, stringResource(R.string.schedule_action_close))
                }
            }
            Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()).padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (block == null || block.free) {
                    GapDetails(week, day, block, comparing)
                } else {
                    block.mine.forEach { LessonDetail(Owner.Mine, it) }
                    block.theirs.forEach { LessonDetail(Owner.Theirs, it) }
                }
            }
        }
    }
}

@Composable
private fun GapDetails(week: ComparisonWeek, day: ComparisonDay, block: ComparisonBlock?, comparing: Boolean) {
    val type = MaterialTheme.typography
    if (day.free.isEmpty()) Text(stringResource(R.string.free_time_day_full), style = type.bodyLarge)
    val runs = if (block == null) day.free else listOf(block)
    val lines = mutableListOf<String>()
    for (run in runs) {
        // A bundled slot such as periods 1–2 has no clock for the start of period 2.
        val clock = if (week.slots.any { it.startNode == run.startNode } &&
            week.slots.any { it.endNode == run.endNode }) {
            clockForNodes(week.slots, run.startNode, run.endNode)
        } else null
        val period = run.periodLabel()
        val hours = clock?.let { "${minuteText(it.first)} – ${minuteText(it.second)}" }
        lines.add(if (hours == null) period else "$period  $hours")
        val palette = Owner.Free.colors()
        Row(Modifier.fillMaxWidth().background(palette.container, MaterialTheme.shapes.large).padding(16.dp)
            .testTag("shared-free-run"), horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.EventAvailable, null, tint = palette.onContainer)
            Column(Modifier.weight(1f)) {
                Text(if (block == null) period else Owner.Free.label(comparing),
                    color = palette.onContainer, style = type.titleMedium, fontWeight = FontWeight.SemiBold)
                if (hours != null) Text(hours, style = type.bodyLarge, color = palette.onContainer)
            }
        }
    }
    if (lines.isNotEmpty()) {
        val context = LocalContext.current
        val title = stringResource(if (comparing) R.string.free_time_shared_title else R.string.free_time_empty_period)
        val heading = "${day.label()} · $title"
        AppOutlinedButton(
            onClick = { copyPlainText(context, title, lines.joinToString("\n", prefix = "$heading\n")) },
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("shared-free-copy"),
        ) {
            Icon(Icons.Rounded.ContentCopy, null, Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(stringResource(R.string.free_time_copy))
        }
    }
    if (block == null && day.outside.isNotEmpty()) {
        Text(stringResource(R.string.free_time_outside), style = type.titleMedium, fontWeight = FontWeight.SemiBold)
        for (item in day.outside) LessonDetail(if (item.mine) Owner.Mine else Owner.Theirs, item.lesson)
    }
}

@Composable
private fun LessonDetail(owner: Owner, lesson: ScheduledCourseOccurrence) {
    val type = MaterialTheme.typography
    val palette = owner.colors()
    Column(Modifier.fillMaxWidth().background(palette.container, MaterialTheme.shapes.large).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)) {
        val time = if (lesson.hasTime) "${lesson.start} – ${lesson.end}" else
            schedulePeriodText(lesson.course.time.startNode, lesson.course.time.endNode)
        Text("${owner.label(true)} · $time", style = type.labelLarge, color = palette.onContainer)
        Text(lesson.title, style = type.titleMedium, fontWeight = FontWeight.Bold, color = palette.onContainer)
        Text(stringResource(R.string.schedule_library_bin_detail_location,
            lesson.location.ifBlank { stringResource(R.string.schedule_metadata_unset) }), style = type.bodyMedium, color = palette.onContainer)
        Text(stringResource(R.string.schedule_library_bin_detail_teacher,
            lesson.teacher.ifBlank { stringResource(R.string.schedule_metadata_unset) }), style = type.bodyMedium, color = palette.onContainer)
    }
}
