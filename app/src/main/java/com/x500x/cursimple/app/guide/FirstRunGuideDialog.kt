package com.x500x.cursimple.app.guide

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.EventNote
import androidx.compose.material.icons.rounded.AccessTime
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.GridOn
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.NotificationsOff
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Today
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import com.x500x.cursimple.R
import com.x500x.cursimple.app.SettingsSwitchRow
import com.x500x.cursimple.app.ThemeColorPickerDialog
import com.x500x.cursimple.app.navigation.NavigationLayoutPicker
import com.x500x.cursimple.app.theme.LocalAppThemeChoice
import com.x500x.cursimple.app.theme.appColorScheme
import com.x500x.cursimple.core.data.CoursePaletteStyle
import com.x500x.cursimple.core.data.InactiveCourseDisplayMode
import com.x500x.cursimple.core.data.ThemeAccent
import com.x500x.cursimple.core.data.ThemeMode
import com.x500x.cursimple.core.data.UserPreferences
import com.x500x.cursimple.core.data.navigation.AppLayoutSelection
import com.x500x.cursimple.core.kernel.model.CourseEndWarningMode
import com.x500x.cursimple.core.kernel.model.CourseItem
import com.x500x.cursimple.core.kernel.model.CourseTimeSlot
import com.x500x.cursimple.core.kernel.time.ScheduleRowFitMode
import com.x500x.cursimple.core.kernel.time.WeekStartDay
import com.x500x.cursimple.feature.plugin.ui.AppOutlinedButton
import com.x500x.cursimple.feature.plugin.ui.AppCircleIconButton
import com.x500x.cursimple.feature.schedule.ScheduleAppearancePreview
import com.x500x.cursimple.feature.schedule.ScheduleViewMode
import com.x500x.cursimple.feature.schedule.theme.coursePaletteForStyle
import kotlinx.coroutines.launch

internal data class GuidePreferenceActions(
    val appLayout: (AppLayoutSelection?) -> Unit,
    val themeMode: (ThemeMode) -> Unit,
    val themeAccent: (ThemeAccent) -> Unit,
    val customAccent: (Int) -> Unit,
    val totalSchedule: (Boolean) -> Unit,
    val inactiveCourses: (InactiveCourseDisplayMode) -> Unit,
    val palette: (CoursePaletteStyle) -> Unit,
    val rowFit: (ScheduleRowFitMode) -> Unit,
    val weekStart: (WeekStartDay) -> Unit,
    val saturday: (Boolean) -> Unit,
    val sunday: (Boolean) -> Unit,
    val location: (Boolean) -> Unit,
    val teacher: (Boolean) -> Unit,
    val periodTimes: (Boolean) -> Unit,
    val gridLines: (Boolean) -> Unit,
    val courseTextSize: (Int) -> Unit,
    val courseEndWarning: (CourseEndWarningMode) -> Unit,
    val todayOverview: (Boolean) -> Unit,
    val dayEvents: (Boolean) -> Unit,
    val classNotice: (Boolean) -> Unit,
    val eventReminder: (Boolean) -> Unit,
)

private enum class GuidePage(val titleRes: Int, val previewMode: ScheduleViewMode? = null) {
    Navigation(R.string.guide_navigation_title),
    Scope(R.string.guide_scope_title, ScheduleViewMode.Week),
    Theme(R.string.guide_theme_title, ScheduleViewMode.Week),
    Layout(R.string.guide_layout_title, ScheduleViewMode.Week),
    Daily(R.string.guide_daily_title, ScheduleViewMode.Day),
    Reminders(R.string.guide_reminders_title),
    Demos(R.string.guide_demos_title),
}

@Composable
internal fun FirstRunGuideDialog(
    preferences: UserPreferences,
    actions: GuidePreferenceActions,
    effectiveLayout: AppLayoutSelection? = preferences.appLayout,
    onFinish: () -> Unit,
) {
    val pages = GuidePage.entries
    val pager = rememberPagerState(pageCount = { pages.size })
    val scope = rememberCoroutineScope()
    val page = pages[pager.currentPage]
    val next = nextGuideIndex(pager.currentPage, pages.size)
    FirstRunPageDialog(onDismiss = onFinish) {
        BoxWithConstraints(Modifier.fillMaxSize().safeDrawingPadding(), contentAlignment = Alignment.TopCenter) {
            val fontScale = LocalDensity.current.fontScale.coerceAtLeast(1f)
            val compact = maxHeight < 440.dp * fontScale
            val previewHeight = (maxHeight * (.34f / fontScale)).coerceIn(96.dp, 270.dp)
            Column(Modifier.widthIn(max = 560.dp).fillMaxSize().testTag("first-run-guide")) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        if (!compact) Text(stringResource(R.string.guide_personalize_title), style = MaterialTheme.typography.titleLarge)
                        Text(
                            stringResource(R.string.guide_page_position, pager.currentPage + 1, pages.size),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    AppOutlinedButton(onClick = onFinish, modifier = Modifier.heightIn(min = 48.dp)) {
                        Text(stringResource(R.string.guide_skip))
                    }
                }
                LinearProgressIndicator(
                    progress = { (pager.currentPage + 1f) / pages.size },
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                )
                val preview: @Composable (ScheduleViewMode) -> Unit = { previewMode ->
                    val daily = previewMode == ScheduleViewMode.Day
                    val previewTitle = stringResource(if (daily) R.string.guide_daily_preview else R.string.guide_preview_label)
                    val previewLabel = if (daily) previewTitle else {
                        val scopeLabel = stringResource(
                            if (preferences.scheduleDisplay.totalScheduleDisplayEnabled) R.string.guide_scope_total
                            else R.string.guide_scope_current,
                        )
                        "$previewTitle $scopeLabel"
                    }
                    Column(
                        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)
                            .testTag("first-run-preview")
                            .clearAndSetSemantics { contentDescription = previewLabel },
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(previewTitle, style = MaterialTheme.typography.labelMedium)
                        Surface(
                            modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                            shape = RoundedCornerShape(20.dp),
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        ) {
                            ScheduleAppearancePreview(
                                scheduleTextStyle = preferences.scheduleTextStyle,
                                scheduleCardStyle = preferences.scheduleCardStyle,
                                scheduleBackground = preferences.scheduleBackground,
                                scheduleDisplay = preferences.scheduleDisplay,
                                customColorsAdaptToTheme = preferences.scheduleCustomColorsAdaptToTheme,
                                maxHeight = previewHeight,
                                modifier = Modifier.padding(8.dp),
                                viewMode = previewMode,
                                viewportHeight = 448.dp,
                                exampleCourses = guideExampleCourses(),
                            )
                        }
                    }
                }
                if (!compact && page.previewMode != null) preview(page.previewMode)
                HorizontalPager(
                    state = pager,
                    modifier = Modifier.weight(1f).fillMaxWidth().testTag("first-run-pages"),
                    verticalAlignment = Alignment.Top,
                ) { index ->
                    val current = pages[index]
                    Column(
                        Modifier.fillMaxSize().verticalScroll(rememberScrollState())
                            .padding(horizontal = 16.dp, vertical = 8.dp).testTag("first-run-${current.name.lowercase()}"),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        if (compact && current.previewMode != null) preview(current.previewMode)
                        Text(stringResource(current.titleRes), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                        when (current) {
                            GuidePage.Navigation -> {
                                Text(
                                    stringResource(R.string.guide_navigation_body),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                NavigationLayoutPicker(preferences.drawerLayout, effectiveLayout, preferences.bottomBarSize, actions.appLayout)
                            }
                            GuidePage.Scope -> ScopeOptions(preferences, actions)
                            GuidePage.Theme -> ThemeOptions(preferences, actions)
                            GuidePage.Layout -> LayoutOptions(preferences, actions)
                            GuidePage.Daily -> DailyOptions(preferences, actions)
                            GuidePage.Reminders -> ReminderOptions(preferences, actions)
                            GuidePage.Demos -> GuideDemos(active = pager.settledPage == index, layout = effectiveLayout)
                        }
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (pager.currentPage > 0) {
                        AppOutlinedButton(
                            onClick = { scope.launch { pager.animateScrollToPage(previousGuideIndex(pager.currentPage)) } },
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                        ) { Text(stringResource(R.string.guide_previous)) }
                    }
                    Button(
                        onClick = {
                            if (next == null) onFinish() else scope.launch { pager.animateScrollToPage(next) }
                        },
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                    ) { Text(stringResource(if (next == null) R.string.guide_done else R.string.guide_next)) }
                }
            }
        }
    }
}

@Composable
private fun guideExampleCourses(): List<CourseItem> {
    val math = stringResource(R.string.class_notice_preview_course)
    val physics = stringResource(R.string.guide_example_physics)
    val english = stringResource(R.string.guide_example_english)
    val design = stringResource(R.string.guide_example_design)
    val photography = stringResource(R.string.guide_example_photography)
    val teacher = stringResource(R.string.guide_example_teacher)
    return remember(math, physics, english, design, photography, teacher) {
        fun course(key: String, title: String, room: String, day: Int, start: Int, weeks: List<Int>) =
            CourseItem(
                id = "guide-$key",
                title = title,
                teacher = teacher,
                location = room,
                weeks = weeks,
                time = CourseTimeSlot(day, start, start + 1),
            )
        val regularWeeks = (1..16).toList()
        listOf(
            course("math", math, "A203", 1, 1, regularWeeks),
            course("physics", physics, "B105", 1, 4, listOf(1, 2)),
            course("english", english, "C201", 2, 2, regularWeeks),
            course("design", design, "D106", 4, 1, (2..16).toList()),
            course("final", physics, "B105", 4, 3, listOf(1)),
            course("weekend", photography, "A206", 6, 2, regularWeeks),
        )
    }
}

@Composable
private fun ScopeOptions(preferences: UserPreferences, actions: GuidePreferenceActions) {
    val display = preferences.scheduleDisplay
    Text(
        stringResource(R.string.guide_scope_body),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Row(Modifier.fillMaxWidth().selectableGroup(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf(false, true).forEach { total ->
            GuideIllustratedChoice(
                modifier = Modifier.weight(1f).testTag("guide-scope-$total"),
                title = stringResource(if (total) R.string.guide_scope_total else R.string.guide_scope_current),
                selected = display.totalScheduleDisplayEnabled == total,
                onClick = { actions.totalSchedule(total) },
            ) { ScopeIllustration(total) }
        }
    }
    if (display.totalScheduleDisplayEnabled) {
        GuideOptionGroup(
            title = stringResource(R.string.settings_inactive_course_mode_title),
            options = listOf(
                InactiveCourseDisplayMode.Dimmed to R.string.settings_inactive_course_mode_dimmed,
                InactiveCourseDisplayMode.Outline to R.string.settings_inactive_course_mode_outline,
                InactiveCourseDisplayMode.Hidden to R.string.settings_inactive_course_mode_hidden,
            ),
            selection = display.inactiveCourseDisplayMode,
            onSelect = actions.inactiveCourses,
        )
    }
}

@Composable
private fun ThemeOptions(preferences: UserPreferences, actions: GuidePreferenceActions) {
    val isSystemDark = isSystemInDarkTheme()
    val theme = LocalAppThemeChoice.current
    var showCustomColor by rememberSaveable { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth().selectableGroup(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf(
            ThemeMode.Light to R.string.main_theme_light,
            ThemeMode.Dark to R.string.main_theme_dark,
            ThemeMode.System to R.string.main_theme_system,
        ).forEach { (mode, label) ->
            val dark = mode == ThemeMode.Dark || (mode == ThemeMode.System && isSystemDark)
            val colors = appColorScheme(theme.accent, dark, theme.customArgb)
            GuideIllustratedChoice(
                modifier = Modifier.weight(1f).testTag("guide-theme-${mode.name.lowercase()}"),
                title = stringResource(label),
                selected = preferences.themeMode == mode,
                onClick = { actions.themeMode(mode) },
            ) {
                ScopeIllustration(total = true, panel = colors.background, accent = colors.primary, muted = colors.outlineVariant)
            }
        }
    }
    GuideOptionGroup(
        title = stringResource(R.string.guide_accent_title),
        options = listOf(
            ThemeAccent.Green to R.string.main_accent_green,
            ThemeAccent.Blue to R.string.main_accent_blue,
            ThemeAccent.Purple to R.string.main_accent_purple,
            ThemeAccent.Orange to R.string.main_accent_orange,
            ThemeAccent.Pink to R.string.main_accent_pink,
            ThemeAccent.Custom to R.string.main_accent_custom,
        ),
        selection = preferences.themeAccent,
        onSelect = { if (it == ThemeAccent.Custom) showCustomColor = true else actions.themeAccent(it) },
        swatches = { accent ->
            listOf(appColorScheme(accent, theme.dark, preferences.themeCustomColorArgb).primary)
        },
    )
    GuideOptionGroup(
        title = stringResource(R.string.settings_course_palette_title),
        options = listOf(
            CoursePaletteStyle.Default to R.string.settings_course_palette_default,
            CoursePaletteStyle.Morandi to R.string.settings_course_palette_morandi,
            CoursePaletteStyle.Macaron to R.string.settings_course_palette_macaron,
            CoursePaletteStyle.Vibrant to R.string.settings_course_palette_vibrant,
            CoursePaletteStyle.Vintage to R.string.settings_course_palette_vintage,
        ),
        selection = preferences.scheduleCardStyle.coursePaletteStyle,
        onSelect = actions.palette,
        swatches = { style -> coursePaletteForStyle(style, theme.dark).take(3).map { it.container } },
    )
    if (showCustomColor) {
        ThemeColorPickerDialog(
            initialArgb = preferences.themeCustomColorArgb,
            onDismiss = { showCustomColor = false },
            onConfirm = {
                actions.customAccent(it)
                showCustomColor = false
            },
        )
    }
}

@Composable
private fun LayoutOptions(preferences: UserPreferences, actions: GuidePreferenceActions) {
    val display = preferences.scheduleDisplay
    Row(Modifier.fillMaxWidth().selectableGroup(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf(
            ScheduleRowFitMode.Fit to R.string.settings_display_row_fit_fit,
            ScheduleRowFitMode.Scroll to R.string.settings_display_row_fit_scroll,
        ).forEach { (fit, label) ->
            GuideIllustratedChoice(
                modifier = Modifier.weight(1f),
                title = stringResource(label),
                selected = display.rowFitMode == fit,
                onClick = { actions.rowFit(fit) },
            ) { ScopeIllustration(total = true, tallRows = fit == ScheduleRowFitMode.Scroll) }
        }
    }
    GuideOptionGroup(
        title = stringResource(R.string.settings_display_week_start_title),
        options = listOf(
            WeekStartDay.Monday to R.string.settings_display_week_start_monday,
            WeekStartDay.Sunday to R.string.settings_display_week_start_sunday,
        ),
        selection = display.weekStartDay,
        onSelect = actions.weekStart,
    )
    GuideOptionGroup(
        title = stringResource(R.string.settings_display_days_title),
        options = listOf(
            5 to R.string.settings_display_days_five,
            6 to R.string.settings_display_days_six,
            7 to R.string.settings_display_days_seven,
        ),
        selection = when {
            display.weekendVisible -> 7
            display.saturdayVisible -> 6
            else -> 5
        },
        onSelect = { days ->
            actions.saturday(days >= 6)
            actions.sunday(days == 7)
        },
    )
    GuideSwitch(Icons.Rounded.LocationOn, R.string.settings_display_location_title, R.string.settings_display_location_subtitle, display.locationVisible, actions.location)
    GuideSwitch(Icons.Rounded.AccessTime, R.string.settings_display_node_time_title, R.string.settings_display_node_time_subtitle, display.nodeColumnTimeEnabled, actions.periodTimes)
    GuideSwitch(Icons.Rounded.GridOn, R.string.settings_grid_dashed_lines_title, R.string.settings_grid_dashed_lines_subtitle, display.gridDashedLinesEnabled, actions.gridLines)
    GuideOptionGroup(
        title = stringResource(R.string.settings_course_text_size),
        options = listOf(
            11 to R.string.guide_type_small,
            13 to R.string.guide_type_standard,
            16 to R.string.guide_type_large,
        ),
        selection = preferences.scheduleTextStyle.courseTextSizeSp,
        onSelect = actions.courseTextSize,
    )
    GuideOptionGroup(
        title = stringResource(R.string.settings_course_end_warning_menu_title),
        options = listOf(
            CourseEndWarningMode.Off to R.string.settings_course_end_warning_off,
            CourseEndWarningMode.FinalWeek to R.string.settings_course_end_warning_final_week,
            CourseEndWarningMode.TwoWeeks to R.string.settings_course_end_warning_two_weeks,
        ),
        selection = display.courseEndWarningMode,
        onSelect = actions.courseEndWarning,
    )
}

@Composable
private fun DailyOptions(preferences: UserPreferences, actions: GuidePreferenceActions) {
    GuideSwitch(
        Icons.Rounded.Today,
        R.string.settings_today_overview_title,
        R.string.settings_today_overview_desc,
        preferences.scheduleDisplay.todayOverviewEnabled,
        actions.todayOverview,
    )
    GuideSwitch(
        Icons.AutoMirrored.Rounded.EventNote,
        R.string.settings_display_day_events_title,
        R.string.settings_display_day_events_subtitle,
        preferences.scheduleDisplay.dayViewEventsEnabled,
        actions.dayEvents,
    )
    GuideSwitch(
        Icons.Rounded.Person,
        R.string.settings_display_teacher_title,
        R.string.guide_daily_teacher_body,
        preferences.scheduleDisplay.teacherVisible,
        actions.teacher,
    )
}

@Composable
private fun ReminderOptions(preferences: UserPreferences, actions: GuidePreferenceActions) {
    ReminderExample(
        title = stringResource(R.string.settings_class_notice_enable_title),
        enabled = preferences.classNotice.enabled,
        subject = stringResource(R.string.class_notice_preview_course),
        advanceMinutes = preferences.classNotice.advanceMinutes,
        modifier = Modifier.testTag("guide-class-notice-preview"),
    )
    GuideSwitch(Icons.Rounded.Notifications, R.string.settings_class_notice_enable_title, R.string.settings_class_notice_enable_subtitle, preferences.classNotice.enabled, actions.classNotice)
    ReminderExample(
        title = stringResource(R.string.settings_dest_event_reminder),
        enabled = preferences.scheduleEventReminder.enabled,
        subject = stringResource(R.string.guide_example_event),
        advanceMinutes = preferences.scheduleEventReminder.advanceMinutes,
        modifier = Modifier.testTag("guide-event-reminder-preview"),
    )
    GuideSwitch(Icons.Rounded.Notifications, R.string.settings_event_reminder_enabled_title, R.string.settings_event_reminder_enabled_subtitle, preferences.scheduleEventReminder.enabled, actions.eventReminder)
    Text(
        stringResource(R.string.guide_reminders_preview_body),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
private fun GuideDemos(active: Boolean, layout: AppLayoutSelection?) {
    var step by rememberSaveable { mutableStateOf(GuideStep.Schedule) }
    var paused by rememberSaveable { mutableStateOf(false) }
    val colors = MaterialTheme.colorScheme
    val large = LocalDensity.current.fontScale > 1.15f
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val columns = if (large || maxWidth < 324.dp) 2 else 4
        Column(Modifier.fillMaxWidth().selectableGroup(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            GuideStep.entries.chunked(columns).forEach { group ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    group.forEach { option ->
                        val selected = step == option
                        Surface(
                            selected = selected,
                            onClick = { step = option },
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("guide-demo-${option.ordinal}"),
                            shape = RoundedCornerShape(16.dp),
                            color = if (selected) colors.primary else colors.surfaceContainer,
                            contentColor = if (selected) colors.onPrimary else colors.onSurfaceVariant,
                        ) {
                            Box(Modifier.padding(horizontal = 4.dp, vertical = 8.dp), contentAlignment = Alignment.Center) {
                                Text(stringResource(option.tabRes), style = MaterialTheme.typography.labelLarge,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium)
                            }
                        }
                    }
                }
            }
        }
    }
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        Surface(Modifier.widthIn(max = if (large) 252.dp else 400.dp).fillMaxWidth().aspectRatio(320f / 224f),
            shape = RoundedCornerShape(24.dp), color = colors.surfaceContainerLow) {
            androidx.compose.runtime.key(step) {
                GuideAnimation(
                    step = step,
                    active = active,
                    paused = paused,
                    bottomBar = layout != null,
                    nested = layout != null && when (step) {
                        GuideStep.Manage -> com.x500x.cursimple.core.data.navigation.NavDestination.Courses !in layout.items
                        GuideStep.Reminder -> com.x500x.cursimple.core.data.navigation.NavDestination.Reminders !in layout.items
                        else -> false
                    },
                    description = stringResource(R.string.guide_animation_description, stringResource(step.titleRes)),
                    modifier = Modifier.fillMaxSize().testTag("first-run-animation-${step.ordinal}"),
                )
            }
        }
    }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(stringResource(step.titleRes), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold)
        AppCircleIconButton(
            onClick = { paused = !paused },
            modifier = Modifier.testTag("guide-demo-playback"),
        ) {
            Icon(
                if (paused) Icons.Rounded.PlayArrow else Icons.Rounded.Pause,
                stringResource(if (paused) R.string.guide_demo_play else R.string.guide_demo_pause),
            )
        }
    }
    Text(stringResource(step.bodyRes), style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
}

@Composable
private fun <Choice> GuideOptionGroup(
    title: String?,
    options: List<Pair<Choice, Int>>,
    selection: Choice,
    onSelect: (Choice) -> Unit,
    swatches: ((Choice) -> List<Color>)? = null,
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        if (title != null) Text(title, style = MaterialTheme.typography.titleSmall)
        FlowRow(
            modifier = Modifier.fillMaxWidth().selectableGroup(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            options.forEach { (option, label) ->
                FilterChip(
                    selected = option == selection,
                    onClick = { onSelect(option) },
                    label = { Text(stringResource(label)) },
                    modifier = Modifier.heightIn(min = 48.dp),
                    leadingIcon = swatches?.let { colors ->
                        {
                            Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                colors(option).forEach { color ->
                                    Box(Modifier.size(12.dp).background(color, CircleShape))
                                }
                            }
                        }
                    },
                )
            }
        }
    }
}

@Composable
private fun GuideIllustratedChoice(
    modifier: Modifier,
    title: String,
    selected: Boolean,
    onClick: () -> Unit,
    illustration: @Composable () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val fill by animateColorAsState(if (selected) colors.primaryContainer else colors.surface, label = "guide selection")
    Surface(
        selected = selected,
        onClick = onClick,
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        color = fill,
        contentColor = if (selected) colors.onPrimaryContainer else colors.onSurface,
        border = BorderStroke(if (selected) 2.dp else 1.dp, if (selected) colors.primary else colors.outlineVariant),
    ) {
        Column(
            Modifier.padding(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            illustration()
            Text(title, style = MaterialTheme.typography.labelLarge)
        }
    }
}

@Composable
private fun ScopeIllustration(
    total: Boolean,
    panel: Color = MaterialTheme.colorScheme.surface,
    accent: Color = MaterialTheme.colorScheme.primary,
    muted: Color = MaterialTheme.colorScheme.outlineVariant,
    tallRows: Boolean = false,
) {
    Row(
        Modifier.fillMaxWidth().height(42.dp).background(panel, RoundedCornerShape(8.dp)).padding(5.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        repeat(3) { column ->
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Box(Modifier.fillMaxWidth().height(if (tallRows) 20.dp else 12.dp).background(accent, RoundedCornerShape(3.dp)))
                if (column != 1 || total) {
                    Box(
                        Modifier.fillMaxWidth().height(if (tallRows) 9.dp else 7.dp)
                            .background(if (column == 1) muted else accent.copy(alpha = .55f), RoundedCornerShape(3.dp)),
                    )
                }
                if (total && !tallRows && column != 1) {
                    Box(Modifier.fillMaxWidth().height(6.dp).background(muted, RoundedCornerShape(3.dp)))
                }
            }
        }
    }
}

@Composable
private fun GuideSwitch(icon: ImageVector, title: Int, subtitle: Int, enabled: Boolean, onChange: (Boolean) -> Unit) {
    SettingsSwitchRow(
        icon = icon,
        title = stringResource(title),
        subtitle = stringResource(subtitle),
        checked = enabled,
        onCheckedChange = onChange,
    )
}

@Composable
private fun ReminderExample(
    title: String,
    enabled: Boolean,
    subject: String,
    advanceMinutes: Int,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = if (enabled) colors.primaryContainer else colors.surfaceVariant,
        contentColor = if (enabled) colors.onPrimaryContainer else colors.onSurfaceVariant,
    ) {
        Row(
            Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(if (enabled) Icons.Rounded.Notifications else Icons.Rounded.NotificationsOff, contentDescription = null)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(title, style = MaterialTheme.typography.labelMedium)
                Text(
                    if (enabled) subject else stringResource(R.string.settings_class_notice_off),
                    style = MaterialTheme.typography.titleSmall,
                )
                if (enabled) {
                    Text(
                        stringResource(
                            if (advanceMinutes == 0) R.string.schedule_event_reminder_on_time
                            else R.string.schedule_event_reminder_summary_minutes,
                            advanceMinutes,
                        ),
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
        }
    }
}

@Composable
internal fun FirstRunPageDialog(onDismiss: () -> Unit, content: @Composable () -> Unit) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false, dismissOnClickOutside = false),
    ) {
        val view = LocalView.current
        val background = MaterialTheme.colorScheme.background
        SideEffect {
            val window = (view.parent as? DialogWindowProvider)?.window ?: return@SideEffect
            val lightBars = background.luminance() > 0.5f
            WindowCompat.getInsetsController(window, view).apply {
                isAppearanceLightStatusBars = lightBars
                isAppearanceLightNavigationBars = lightBars
            }
        }
        Surface(Modifier.fillMaxSize(), color = background, content = content)
    }
}
