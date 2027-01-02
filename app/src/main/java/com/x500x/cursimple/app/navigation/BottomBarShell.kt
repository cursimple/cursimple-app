package com.x500x.cursimple.app.navigation

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.Storefront
import androidx.compose.material.icons.rounded.Style
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.Wallpaper
import androidx.compose.material.icons.rounded.Widgets
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBarDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.surfaceColorAtElevation
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.x500x.cursimple.R
import com.x500x.cursimple.app.UpdateBadgeDot
import com.x500x.cursimple.app.extensionEntryItems
import com.x500x.cursimple.core.data.navigation.BottomBarSize
import com.x500x.cursimple.core.data.navigation.NavDestination
import com.x500x.cursimple.feature.plugin.ui.AppAtomicText
import com.x500x.cursimple.feature.plugin.ui.AppOutlinedButton
import com.x500x.cursimple.feature.plugin.ui.AppMotion
import com.x500x.cursimple.feature.plugin.ui.pressFeedback
import com.x500x.cursimple.feature.plugin.ui.rememberAppHaptics

sealed interface BarTab {
    data class Destination(val destination: NavDestination) : BarTab
    data object Me : BarTab
}

/**
 * Bar destinations select their own tab; everything else (the me page and pages listed on it)
 * selects "me". [current] is null on the me page.
 */
fun selectedBarTab(items: List<NavDestination>, current: NavDestination?): BarTab =
    current?.takeIf { it in items }?.let(BarTab::Destination) ?: BarTab.Me

/** Bar metrics per size; [BottomBarSize.Large] matches the stock Material bar. */
private data class BarMetrics(val height: Dp, val icon: Dp, val indicatorWidth: Dp, val indicatorHeight: Dp, val label: TextUnit)

private fun BottomBarSize.metrics(): BarMetrics = when (this) {
    BottomBarSize.Small -> BarMetrics(56.dp, 20.dp, 48.dp, 26.dp, 11.sp)
    BottomBarSize.Medium -> BarMetrics(64.dp, 22.dp, 56.dp, 28.dp, 12.sp)
    BottomBarSize.Large -> BarMetrics(80.dp, 24.dp, 64.dp, 32.dp, 12.sp)
}

@Composable
fun AppBottomBar(
    items: List<NavDestination>,
    selected: BarTab,
    meBadge: Boolean,
    onSelect: (BarTab) -> Unit,
    modifier: Modifier = Modifier,
    size: BottomBarSize = BottomBarSize.Medium,
    pluginBadge: Boolean = false,
) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 3.dp,
        modifier = modifier.testTag("bottom-bar"),
    ) {
        Box(Modifier.fillMaxWidth().windowInsetsPadding(NavigationBarDefaults.windowInsets), contentAlignment = Alignment.Center) {
            BottomBarContent(items, selected, meBadge, pluginBadge, size, onSelect)
        }
    }
}

@Composable
internal fun BottomBarPreview(items: List<NavDestination>, size: BottomBarSize) {
    Box(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceContainer)) {
        BottomBarContent(items, BarTab.Destination(NavDestination.Schedule), false, false, size, onSelect = null)
    }
}

@Composable
private fun BottomBarContent(
    items: List<NavDestination>,
    selected: BarTab,
    meBadge: Boolean,
    pluginBadge: Boolean,
    size: BottomBarSize,
    onSelect: ((BarTab) -> Unit)?,
) {
    val metrics = size.metrics()
    val selectedIndex = when (selected) {
        is BarTab.Destination -> items.indexOf(selected.destination).takeIf { it >= 0 } ?: items.size
        BarTab.Me -> items.size
    }
    val motionEnabled = AppMotion.isMotionEnabled(LocalContext.current)
    val position by animateFloatAsState(
        targetValue = selectedIndex.toFloat(),
        animationSpec = if (motionEnabled) {
            spring(dampingRatio = 0.78f, stiffness = 420f)
        } else snap(),
        label = "bottom_bar_indicator_position",
    )
    val indicatorColor = MaterialTheme.colorScheme.primaryContainer
    BoxWithConstraints(Modifier.widthIn(max = 600.dp).fillMaxWidth()) {
        val density = LocalDensity.current
        val count = items.size + 1
        val minWidth = 48.dp * count
        val cell = maxWidth / count
        val compactLabels = cell.value < 78f * density.fontScale
        val tight = cell.value < 60f * density.fontScale
        val labelSize = if (tight) 10.sp else metrics.label
        val labelSpace = with(density) { (labelSize * 1.4f).toDp() }
        val barHeight = maxOf(metrics.height, metrics.indicatorHeight + labelSpace + 10.dp)
        val rowWidth = if (maxWidth < minWidth && onSelect != null) {
            Modifier.horizontalScroll(rememberScrollState()).width(minWidth)
        } else Modifier.fillMaxWidth()
        Row(
            modifier = rowWidth.height(barHeight).drawBehind {
                val cellWidth = this.size.width / count
                if (cellWidth <= 8.dp.toPx()) return@drawBehind
                val index = if (layoutDirection == LayoutDirection.Rtl) items.size - position else position
                val width = minOf(metrics.indicatorWidth.toPx(), cellWidth - 8.dp.toPx())
                val height = metrics.indicatorHeight.toPx()
                val top = (this.size.height - height - labelSpace.toPx() - 2.dp.toPx()) / 2f
                drawRoundRect(
                    color = indicatorColor,
                    topLeft = Offset((index + 0.5f) * cellWidth - width / 2, top),
                    size = Size(width, height),
                    cornerRadius = CornerRadius(height / 2),
                )
            }.selectableGroup(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            repeat(count) { index ->
                val destination = items.getOrNull(index)
                val tab = if (destination != null) BarTab.Destination(destination) else BarTab.Me
                val label = stringResource(destination?.labelRes ?: R.string.nav_me)
                val shortLabel = if (compactLabels && (tight || label.length > 5)) when (destination) {
                    NavDestination.Schedule -> stringResource(R.string.nav_tab_schedule_short)
                    NavDestination.Courses -> stringResource(R.string.nav_tab_courses_short)
                    NavDestination.Assistant -> "AI"
                    NavDestination.Reminders -> stringResource(R.string.nav_tab_reminders_short)
                    NavDestination.Components -> stringResource(R.string.nav_tab_components_short)
                    else -> null
                } else null
                BarItem(
                    selected = selected == tab,
                    label = label,
                    shortLabel = shortLabel,
                    metrics = metrics,
                    labelSize = labelSize,
                    labelSpace = labelSpace,
                    tab = tab,
                    onSelect = onSelect,
                    modifier = Modifier.weight(1f).then(
                        if (onSelect != null) Modifier.testTag("bar-tab-${destination?.id ?: "me"}") else Modifier,
                    ),
                    icon = destination?.icon ?: Icons.Rounded.AccountCircle,
                    badgeTag = when {
                        destination == NavDestination.Plugins && pluginBadge -> "plugins-update-dot"
                        destination == null && meBadge -> "me-update-dot"
                        else -> null
                    },
                )
            }
        }
    }
}

@Composable
private fun BarItem(
    selected: Boolean,
    label: String,
    shortLabel: String?,
    metrics: BarMetrics,
    labelSize: TextUnit,
    labelSpace: Dp,
    tab: BarTab,
    onSelect: ((BarTab) -> Unit)?,
    modifier: Modifier,
    icon: ImageVector,
    badgeTag: String?,
) {
    val colors = MaterialTheme.colorScheme
    val haptics = rememberAppHaptics()
    val motionEnabled = AppMotion.isMotionEnabled(LocalContext.current)
    val colorSpec = if (motionEnabled) {
        androidx.compose.animation.core.tween<Color>(AppMotion.SWITCH_MILLIS, easing = AppMotion.EmphasizedDecelerate)
    } else snap()
    val content by animateColorAsState(
        targetValue = if (selected) colors.onPrimaryContainer else colors.onSurfaceVariant,
        animationSpec = colorSpec,
        label = "bottom_bar_icon_color",
    )
    val labelColor by animateColorAsState(
        targetValue = if (selected) colors.primary else colors.onSurfaceVariant,
        animationSpec = colorSpec,
        label = "bottom_bar_label_color",
    )
    val iconScale by animateFloatAsState(
        targetValue = if (selected) 1.08f else 1f,
        animationSpec = if (motionEnabled) spring(dampingRatio = 0.78f, stiffness = 420f) else snap(),
        label = "bottom_bar_icon_scale",
    )
    val iconLift by animateFloatAsState(
        targetValue = if (selected) -1f else 0f,
        animationSpec = if (motionEnabled) spring(dampingRatio = 0.78f, stiffness = 420f) else snap(),
        label = "bottom_bar_icon_lift",
    )
    // The rounded cell is both the press surface and the click target.
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically),
        modifier = modifier
            .fillMaxHeight()
            .clip(RoundedCornerShape(16.dp))
            .then(
                if (onSelect == null) Modifier else Modifier.selectable(selected = selected, role = Role.Tab) {
                    haptics.click()
                    onSelect(tab)
                },
            )
            .semantics { if (shortLabel != null && label != shortLabel) contentDescription = label }
            .padding(horizontal = 2.dp, vertical = 4.dp),
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .fillMaxWidth()
                .height(metrics.indicatorHeight),
        ) {
            Box(
                modifier = Modifier.graphicsLayer {
                    scaleX = iconScale
                    scaleY = iconScale
                    translationY = iconLift.dp.toPx()
                },
            ) {
                BadgedBox(badge = { if (badgeTag != null) UpdateBadgeDot(Modifier.testTag(badgeTag)) }) {
                    Icon(icon, contentDescription = null, tint = content, modifier = Modifier.size(metrics.icon))
                }
            }
        }
        AppAtomicText(
            text = shortLabel ?: label,
            style = MaterialTheme.typography.labelMedium.copy(
                fontSize = labelSize,
                lineHeight = labelSize * 1.4f,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                textAlign = TextAlign.Center,
            ),
            color = labelColor,
            modifier = Modifier.heightIn(min = labelSpace),
        )
    }
}

/** Shortcut actions shared with the sidebar; ids are the public layout vocabulary. */
private data class MeShortcut(val id: String, val icon: ImageVector, val labelRes: Int)

private val meShortcuts = listOf(
    MeShortcut("action.theme", Icons.Rounded.Style, R.string.main_drawer_theme_shortcut),
    MeShortcut("action.background", Icons.Rounded.Wallpaper, R.string.main_drawer_background_shortcut),
    MeShortcut("action.overrides", Icons.Rounded.SwapHoriz, R.string.main_drawer_overrides_shortcut),
    MeShortcut("action.update", Icons.Rounded.SystemUpdate, R.string.main_drawer_update_shortcut),
)

/** An undated timetable has a preview week, but no current teaching week. */
internal fun isExamPrepWeek(currentWeek: Int?, totalWeeks: Int): Boolean =
    currentWeek != null && currentWeek > 0 && totalWeeks - currentWeek in 0..1

/** "Me" tab: app summary, shortcuts and every destination that is not on the bar. */
@Composable
fun MeScreen(
    overflow: List<NavDestination>,
    weekLabel: String,
    termLabel: String,
    examPrep: Boolean,
    versionName: String,
    updateBadge: Boolean,
    badgeFor: (NavDestination) -> Boolean,
    onOpen: (NavDestination) -> Unit,
    onShortcut: (String) -> Unit,
    onOpenUpdate: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptics = rememberAppHaptics()
    val colors = MaterialTheme.colorScheme
    val type = MaterialTheme.typography
    LazyColumn(
        modifier = modifier.fillMaxSize().testTag("me-screen"),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(key = "summary") { MeTermCard(weekLabel, termLabel, examPrep) }
        item(key = "shortcuts") {
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                val shortLabels = meShortcuts.all { stringResource(it.labelRes).length <= 4 }
                val columns = if (maxWidth / LocalDensity.current.fontScale < (if (shortLabels) 216.dp else 312.dp)) 2 else 4
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    meShortcuts.chunked(columns).forEach { group ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            group.forEach { shortcut ->
                                val label = stringResource(shortcut.labelRes)
                                val press = remember { MutableInteractionSource() }
                                Surface(
                                    onClick = { haptics.click(); onShortcut(shortcut.id) },
                                    interactionSource = press,
                                    color = colors.surface,
                                    shape = RoundedCornerShape(16.dp),
                                    modifier = Modifier.weight(1f).pressFeedback(press)
                                        .semantics { contentDescription = label }.testTag("me-${shortcut.id}"),
                                ) {
                                    Column(Modifier.fillMaxWidth().padding(horizontal = 2.dp, vertical = 10.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Box {
                                            Icon(shortcut.icon, null, Modifier.size(24.dp), tint = colors.primary)
                                            if (updateBadge && shortcut.id == "action.update") {
                                                UpdateBadgeDot(Modifier.align(Alignment.TopEnd))
                                            }
                                        }
                                        AppAtomicText(label, style = type.labelMedium, color = colors.onSurface)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
        overflow.groupBy { it == NavDestination.Settings || it == NavDestination.About }.values.forEach { section ->
            item(key = "group-${section.first().id}") {
                Surface(color = colors.surface, shape = RoundedCornerShape(20.dp)) {
                    Column {
                        section.forEachIndexed { index, destination ->
                            if (index > 0) HorizontalDivider(Modifier.padding(start = 54.dp, end = 16.dp),
                                color = colors.outlineVariant.copy(alpha = 0.48f))
                            Surface(
                                onClick = { haptics.click(); onOpen(destination) },
                                color = Color.Transparent,
                                modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp).testTag("me-item-${destination.id}"),
                            ) {
                                Row(Modifier.padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Icon(destination.icon, null, Modifier.size(22.dp), tint = colors.primary)
                                    Spacer(Modifier.width(16.dp))
                                    Text(stringResource(destination.labelRes), Modifier.weight(1f), style = type.bodyLarge,
                                        fontWeight = FontWeight.Medium)
                                    if (badgeFor(destination) && !(updateBadge && destination == NavDestination.About)) {
                                        UpdateBadgeDot()
                                        Spacer(Modifier.width(8.dp))
                                    }
                                    Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null,
                                        Modifier.size(20.dp), tint = colors.onSurfaceVariant.copy(alpha = 0.72f))
                                }
                            }
                        }
                    }
                }
            }
        }
        item(key = "version") {
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                Surface(
                    onClick = { haptics.click(); onOpenUpdate() }, shape = MaterialTheme.shapes.large,
                    color = Color.Transparent, modifier = Modifier.heightIn(min = 48.dp).testTag("me-version"),
                ) {
                    Row(Modifier.padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("${stringResource(R.string.main_app_name)}  ${stringResource(R.string.me_version, versionName)}",
                            Modifier.weight(1f, fill = false), style = type.bodySmall, color = colors.onSurfaceVariant,
                            textAlign = TextAlign.Center)
                        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, Modifier.size(16.dp), tint = colors.onSurfaceVariant)
                    }
                }
            }
        }
    }
}

@Composable
private fun MeTermCard(weekLabel: String, termLabel: String, examPrep: Boolean) {
    val colors = MaterialTheme.colorScheme
    Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(22.dp),
        color = lerp(colors.surface, colors.primaryContainer, 0.72f)) {
        Row(Modifier.padding(start = 20.dp, end = 8.dp, top = 12.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(weekLabel.ifBlank { stringResource(R.string.main_app_name) },
                    style = if (weekLabel.length > 10) MaterialTheme.typography.titleLarge else MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold, color = colors.onPrimaryContainer)
                if (termLabel.isNotBlank()) {
                    Text(termLabel, style = MaterialTheme.typography.bodyMedium, color = colors.onPrimaryContainer)
                }
            }
            val compact = LocalDensity.current.fontScale > 1.15f
            val illustration = Modifier.size(if (compact) 84.dp else 112.dp, if (compact) 80.dp else 96.dp)
            val examLabel = if (examPrep) stringResource(R.string.me_exam_prep) else null
            Canvas(if (examLabel == null) illustration else illustration.semantics { contentDescription = examLabel }) {
                val ink = colors.primary
                val paper = colors.surface
                val binding = lerp(colors.primary, colors.primaryContainer, 0.44f)
                scale(minOf(size.width / 112f, size.height / 96f), pivot = Offset.Zero) {
                    drawCircle(ink.copy(alpha = 0.08f), 43f, Offset(58f, 49f))
                    drawOval(ink.copy(alpha = 0.14f), Offset(12f, 80f), Size(88f, 7f))
                    if (examPrep) {
                        drawExamPrep(ink, paper, binding, colors.tertiary)
                        return@scale
                    }
                    fun book(x: Float, y: Float, width: Float, color: Color, reverse: Boolean) {
                        drawRoundRect(color, Offset(x, y), Size(width, 16f), CornerRadius(6f))
                        drawRoundRect(paper, Offset(x + if (reverse) 1f else 6f, y + 3f), Size(width - 7f, 10f), CornerRadius(4f))
                        drawLine(color.copy(alpha = 0.42f), Offset(x + 11f, y + 8f), Offset(x + width - 12f, y + 8f), 1.2f)
                    }
                    book(18f, 65f, 77f, ink, false)
                    book(25f, 49f, 71f, binding, true)
                    rotate(-8f, Offset(84f, 49f)) { book(15f, 33f, 72f, ink, false) }
                    drawPath(Path().apply {
                        moveTo(68f, 56f); lineTo(77f, 56f); lineTo(77f, 72f); lineTo(72.5f, 68f); lineTo(68f, 72f); close()
                    }, colors.tertiary)
                    drawLine(ink, Offset(52f, 36f), Offset(52f, 23f), 2.5f, StrokeCap.Round)
                    rotate(28f, Offset(44f, 23f)) { drawOval(ink, Offset(34f, 18f), Size(20f, 10f)) }
                    rotate(-38f, Offset(61f, 16f)) { drawOval(ink, Offset(49f, 10f), Size(24f, 12f)) }
                    drawCircle(ink, 3f, Offset(21f, 27f), style = Stroke(1.6f))
                    drawLine(ink, Offset(90f, 18f), Offset(90f, 30f), 2f, StrokeCap.Round)
                    drawLine(ink, Offset(84f, 24f), Offset(96f, 24f), 2f, StrokeCap.Round)
                }
            }
        }
    }
}

private fun DrawScope.drawExamPrep(ink: Color, paper: Color, binding: Color, accent: Color) {
    // A spiral-bound practice sheet, with one exercise left to do.
    rotate(-9f, Offset(45f, 48f)) {
        drawRoundRect(ink, Offset(18f, 15f), Size(54f, 65f), CornerRadius(7f))
        drawRoundRect(paper, Offset(21f, 18f), Size(48f, 58f), CornerRadius(5f))
        repeat(4) { index ->
            drawRoundRect(binding, Offset(27f + index * 11f, 11f), Size(4f, 11f), CornerRadius(2f))
        }
        drawRoundRect(ink, Offset(28f, 27f), Size(26f, 4f), CornerRadius(2f))
        repeat(3) { index ->
            val y = 40f + index * 12f
            drawLine(binding, Offset(42f, y), Offset(if (index == 1) 55f else 60f, y), 3f, StrokeCap.Round)
            if (index < 2) {
                drawLine(ink, Offset(28f, y), Offset(31f, y + 3f), 2.6f, StrokeCap.Round)
                drawLine(ink, Offset(31f, y + 3f), Offset(36f, y - 3f), 2.6f, StrokeCap.Round)
            } else {
                drawRoundRect(binding, Offset(29f, y - 3f), Size(6f, 6f), CornerRadius(1.5f), style = Stroke(1.6f))
            }
        }
    }
    // Pencil resting diagonally across the page.
    rotate(32f, Offset(62f, 56f)) {
        drawRoundRect(accent, Offset(57f, 4f), Size(10f, 44f), CornerRadius(3f))
        drawRect(paper, Offset(57f, 10f), Size(10f, 2.5f))
        drawLine(paper.copy(alpha = 0.5f), Offset(60f, 16f), Offset(60f, 43f), 1.5f, StrokeCap.Round)
        drawPath(Path().apply { moveTo(57f, 46f); lineTo(67f, 46f); lineTo(62f, 56f); close() }, accent)
    }
    val center = Offset(82f, 65f)
    for (side in -1..1 step 2) {
        val dx = 12f * side
        drawLine(ink, center + Offset(dx * 0.7f, 12f), center + Offset(dx, 18f), 4f, StrokeCap.Round)
        rotate(36f * side, center + Offset(dx, -15f)) {
            drawRoundRect(binding, center + Offset(dx - 7f, -20f), Size(14f, 9f), CornerRadius(4.5f))
        }
    }
    drawCircle(ink, 18f, center)
    drawCircle(paper, 14.5f, center)
    drawLine(ink, center, center + Offset(0f, -9f), 2.6f, StrokeCap.Round)
    drawLine(ink, center, center + Offset(7f, 4f), 2.6f, StrokeCap.Round)
    drawCircle(accent, 2.4f, center)
}

/** Components tab: enabled components shown in navigation, plus the component market. */
@Composable
fun ComponentsHubScreen(
    entries: List<Pair<String, String>>,
    current: String?,
    onOpen: (String) -> Unit,
    onOpenMarket: () -> Unit,
    modifier: Modifier = Modifier,
) {
    LazyColumn(
        modifier = modifier.fillMaxSize().testTag("components-hub"),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (entries.isEmpty()) {
            item(key = "empty") {
                Box(Modifier.fillParentMaxWidth().fillParentMaxHeight(0.85f), contentAlignment = Alignment.Center) {
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = MaterialTheme.colorScheme.surfaceColorAtElevation(1.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
                        modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(56.dp)
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    Icons.Rounded.Widgets,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(32.dp),
                                )
                            }
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = stringResource(R.string.components_hub_empty_title),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                textAlign = TextAlign.Center,
                            )
                            Text(
                                text = stringResource(R.string.components_hub_empty_desc),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                            )
                            Spacer(Modifier.height(6.dp))
                            Button(
                                onClick = onOpenMarket,
                                shape = RoundedCornerShape(50),
                                modifier = Modifier.testTag("components-hub-market"),
                            ) {
                                Icon(Icons.Rounded.Storefront, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text(stringResource(R.string.components_hub_market), fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }
            }
        } else {
            extensionEntryItems(entries, current, onOpen)
            item(key = "market") {
                AppOutlinedButton(
                    onClick = onOpenMarket,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp)
                        .testTag("components-hub-market"),
                ) {
                    Icon(Icons.Rounded.Storefront, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.components_hub_market), fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}
