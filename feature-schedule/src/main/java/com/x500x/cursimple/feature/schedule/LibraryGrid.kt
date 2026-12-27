package com.x500x.cursimple.feature.schedule

import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridItemScope
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.Assignment
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Functions
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Place
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Science
import androidx.compose.material.icons.rounded.SportsBasketball
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.x500x.cursimple.core.kernel.model.CourseCategory
import com.x500x.cursimple.core.kernel.model.CourseItem
import com.x500x.cursimple.core.kernel.model.ScheduleEvent
import com.x500x.cursimple.core.kernel.model.weekdayNameRes
import com.x500x.cursimple.feature.plugin.ui.AppAtomicText
import com.x500x.cursimple.feature.plugin.ui.AppMotion
import com.x500x.cursimple.feature.plugin.ui.AppOutlinedButton
import com.x500x.cursimple.feature.schedule.theme.CoursePaletteEntry
import com.x500x.cursimple.feature.schedule.theme.LocalScheduleAccents
import java.time.LocalDate

@Composable
internal fun libraryColumns(grid: Boolean): GridCells {
    if (!grid) return GridCells.Fixed(1)
    val width = LocalConfiguration.current.screenWidthDp
    val target = 180 * LocalDensity.current.fontScale.coerceAtLeast(1f)
    return GridCells.Fixed(((width - 20) / (target + 12)).toInt().coerceIn(2, 5))
}

@Composable
internal fun LazyGridItemScope.libraryItemMotion(): Modifier =
    if (AppMotion.isMotionEnabled(LocalContext.current)) {
        Modifier.animateItem(placementSpec = tween(AppMotion.SWITCH_MILLIS, easing = AppMotion.EmphasizedDecelerate))
    } else Modifier

@Composable
internal fun libraryPalette(course: CourseItem): CoursePaletteEntry {
    val accents = LocalScheduleAccents.current
    return remember(course.title, course.colorArgb, course.colorEndArgb, accents) {
        courseColor(course.title, accents.coursePalette, course.colorArgb, course.colorEndArgb)
    }
}

// Decorative only: never use title matches for grouping, filtering or editing.
private fun coverIcon(title: String, exam: Boolean): ImageVector {
    if (exam) return Icons.Rounded.Assignment
    val name = title.lowercase()
    fun matches(vararg terms: String) = terms.any { it in name }
    return when {
        matches("数学", "數學", "代数", "代數", "统计", "統計", "概率", "微积分", "微積分", "math", "calculus", "algebra") -> Icons.Rounded.Functions
        matches("物理", "化学", "化學", "生物", "physics", "chemistry", "biology") -> Icons.Rounded.Science
        matches("计算机", "計算機", "程序", "程式", "编程", "编译", "編譯", "数据", "資料", "网络", "網路", "computer", "programming") -> Icons.Rounded.Memory
        matches("英语", "英語", "外语", "外語", "日语", "日語", "english", "language") -> Icons.Rounded.Translate
        matches("体育", "體育", "运动", "運動", "sports") || name == "pe" -> Icons.Rounded.SportsBasketball
        matches("美术", "美術", "艺术", "藝術", "设计", "設計", "绘画", "繪畫", "design") -> Icons.Rounded.Palette
        matches("音乐", "音樂", "music") -> Icons.Rounded.MusicNote
        else -> Icons.AutoMirrored.Rounded.MenuBook
    }
}

private fun coverInk(palette: CoursePaletteEntry): Color {
    val bg = palette.container.luminance() + 0.05f
    val ink = palette.onContainer.luminance() + 0.05f
    if (maxOf(bg, ink) / minOf(bg, ink) >= 4.5f) return palette.onContainer
    // User-picked fills can have a different contrast from the original blended timetable card.
    return if (bg >= 0.23f) Color.Black else Color.White
}

@Composable
private fun TileTitle(title: String, color: Color) {
    val style = MaterialTheme.typography.titleMedium
    val twoLines = with(LocalDensity.current) { style.lineHeight.toDp() * 2 }
    Box(Modifier.fillMaxWidth().heightIn(min = twoLines), contentAlignment = Alignment.CenterStart) {
        Text(title, style = style, color = color, fontWeight = FontWeight.Bold, maxLines = 2,
            overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun TileFact(icon: ImageVector, text: String, maxLines: Int = 1) {
    val color = MaterialTheme.colorScheme.onSurfaceVariant
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Icon(icon, null, Modifier.size(16.dp), tint = color)
        Text(text, style = MaterialTheme.typography.bodySmall, color = color, maxLines = maxLines, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
internal fun CourseTileContent(
    group: CourseLibraryGroup,
    course: CourseItem,
    palette: CoursePaletteEntry,
    noteCount: Int,
    actions: @Composable () -> Unit,
    onDetails: (() -> Unit)?,
) {
    val day = stringResource(weekdayNameRes(course.time.dayOfWeek))
    val exam = course.category == CourseCategory.Exam
    val flag = when {
        exam -> stringResource(R.string.schedule_category_exam)
        group.isVariant -> stringResource(R.string.schedule_library_variant)
        else -> null
    }
    val title = course.title
    val subject = remember(title, exam) { coverIcon(title, exam) }
    val ink = coverInk(palette)
    val type = MaterialTheme.typography
    val colors = MaterialTheme.colorScheme
    val compact = LocalConfiguration.current.screenWidthDp < 360 || LocalDensity.current.fontScale > 1.15f
    val start = course.reminderStartTime
    val end = course.reminderEndTime
    val time = if (!start.isNullOrBlank() && !end.isNullOrBlank()) "$start–$end"
        else schedulePeriodText(course.time.startNode, course.time.endNode)
    Box(Modifier.fillMaxWidth().background(palette.container).clipToBounds()) {
        Icon(subject, null, Modifier.align(Alignment.BottomEnd).offset(x = 10.dp, y = 8.dp).size(72.dp).rotate(-12f),
            tint = ink.copy(alpha = 0.11f))
        Column(Modifier.padding(start = 12.dp, top = 4.dp, end = 4.dp, bottom = 8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                val label = type.labelMedium.copy(fontWeight = FontWeight.SemiBold)
                if (compact || time.length > 10) {
                    Column(Modifier.weight(1f)) {
                        AppAtomicText(day, style = label, color = ink)
                        AppAtomicText(time, style = label, color = ink)
                    }
                } else {
                    AppAtomicText("$day · $time", Modifier.weight(1f), style = label, color = ink)
                }
                actions()
            }
            Box(Modifier.padding(end = 8.dp)) { TileTitle(title, ink) }
        }
    }
    Column(Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, bottom = 8.dp)) {
        val unset = stringResource(R.string.schedule_metadata_unset)
        Column(Modifier.padding(vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            TileFact(Icons.Rounded.Place, course.location.ifBlank { unset })
            TileFact(Icons.Rounded.Person, course.teacher.ifBlank { unset })
        }
        val details = group.hasVariants || noteCount > 0
        if (details && onDetails != null) {
            val countLabel = when {
                group.hasVariants -> pluralStringResource(R.plurals.schedule_library_variant_count, group.variants.size, group.variants.size)
                noteCount == 1 -> stringResource(R.string.schedule_library_note_badge)
                else -> stringResource(R.string.schedule_library_note_badge_count, noteCount)
            }
            val label = if (flag == null) countLabel else "$flag · $countLabel"
            AppOutlinedButton(onClick = onDetails,
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("course-tile-details")) {
                AppAtomicText(label, Modifier.weight(1f, fill = false), style = type.labelMedium)
                Icon(Icons.Rounded.ChevronRight, null, Modifier.size(16.dp))
            }
        } else {
            val weeks = when {
                group.hasVariants -> pluralStringResource(R.plurals.schedule_library_variant_count, group.variants.size, group.variants.size)
                course.weeks.isNotEmpty() -> LocalContext.current.weekRangesText(compactWeekRanges(course.weeks))
                group.variants.first().hasOtherWeeks -> stringResource(R.string.schedule_library_variant_other_weeks)
                else -> stringResource(R.string.schedule_library_variant_all_weeks)
            }
            val source = stringResource(group.main.sourceKind.libraryLabelRes())
            val caption = if (flag == null) source else "$flag · $source"
            Box(Modifier.fillMaxWidth().heightIn(min = 48.dp), contentAlignment = Alignment.CenterStart) {
                HorizontalDivider(Modifier.align(Alignment.TopCenter), color = colors.outlineVariant.copy(alpha = 0.55f))
                if (compact || caption.length > 6 || weeks.length > 8) {
                    Column(Modifier.padding(top = 4.dp)) {
                        Text(weeks, style = type.labelMedium, color = colors.onSurface,
                            maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Text(caption, style = type.labelSmall, color = colors.onSurfaceVariant,
                            maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                } else {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween) {
                        AppAtomicText(weeks, Modifier.weight(1f, fill = false), style = type.labelMedium, color = colors.onSurface)
                        Text(caption, style = type.labelSmall, color = colors.onSurfaceVariant)
                    }
                }
            }
        }
    }
}

@Composable
internal fun EventTileContent(
    event: ScheduleEvent,
    palette: CoursePaletteEntry,
    date: LocalDate?,
    past: Boolean,
    actions: @Composable () -> Unit,
) {
    val ink = coverInk(palette)
    val colors = MaterialTheme.colorScheme
    val type = MaterialTheme.typography
    Column(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth().background(palette.container).padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically) {
            val label = date?.let { stringResource(R.string.schedule_month_day, it.monthValue, it.dayOfMonth) } ?: event.date
            Column(Modifier.weight(1f)) {
                AppAtomicText(label, style = type.titleMedium.copy(fontWeight = FontWeight.Bold), color = ink)
                if (date != null) {
                    AppAtomicText(stringResource(weekdayNameRes(date.dayOfWeek.value)), style = type.labelMedium, color = ink)
                }
            }
            actions()
        }
        Column(Modifier.padding(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            TileTitle(event.title, colors.onSurface)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(Icons.Rounded.Schedule, null, Modifier.size(16.dp), tint = colors.onSurfaceVariant)
                AppAtomicText(event.timeRangeText(), style = type.bodySmall, color = colors.onSurfaceVariant)
            }
            TileFact(Icons.Rounded.Place, event.location.ifBlank { stringResource(R.string.schedule_location_tbd) })
            if (event.isRecurring) TileFact(Icons.Rounded.Repeat, repeatText(event), maxLines = 2)
            if (past) Text(stringResource(R.string.schedule_event_past), style = type.labelMedium)
        }
    }
}
