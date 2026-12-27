package com.x500x.cursimple.app.ai

import android.content.res.Resources
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.x500x.cursimple.R
import com.x500x.cursimple.app.SettingsDestination
import com.x500x.cursimple.app.title
import com.x500x.cursimple.app.mcp.McpToolDefinition
import com.x500x.cursimple.app.mcp.fail
import com.x500x.cursimple.app.mcp.required
import com.x500x.cursimple.core.data.AutoSilenceMode
import com.x500x.cursimple.core.data.ScheduleBackgroundType
import com.x500x.cursimple.core.data.ThemeAccent
import com.x500x.cursimple.core.data.ThemeMode
import com.x500x.cursimple.core.data.UserPreferences
import com.x500x.cursimple.core.data.navigation.BottomBarSize
import com.x500x.cursimple.core.data.widget.WidgetBackgroundMode
import com.x500x.cursimple.core.data.widget.WidgetThemePreferences
import com.x500x.cursimple.core.kernel.model.CourseEndWarningMode
import com.x500x.cursimple.core.kernel.model.TermTimingProfile
import com.x500x.cursimple.core.kernel.time.ScheduleRowFitMode
import com.x500x.cursimple.core.kernel.time.WeekStartDay
import com.x500x.cursimple.core.reminder.model.AlarmAlertMode
import com.x500x.cursimple.feature.schedule.R as ScheduleR
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

internal enum class AiSetting(
    aliases: String,
    val page: SettingsDestination? = null,
    val label: Int? = null,
) {
    Permissions("权限|權限|授权|授權|permission|悬浮窗|浮動視窗|自启动|自啟動|电池优化|電池最佳化|精确闹钟|精確鬧鐘|exact alarm|camera access", SettingsDestination.Permissions),
    ThemeMode("深色|暗色|浅色|淺色|亮色|夜间模式|夜間模式|dark mode|light mode|theme mode", label = R.string.settings_theme_mode_title),
    Accent("主题色|主題色|主题|主題|accent|theme color", label = R.string.settings_theme),
    Language("语言|語言|language", label = R.string.settings_language),
    TimeZone("时区|時區|time zone|timezone", label = R.string.settings_time_zone_title),
    TermStart("开学日期|開學日期|开学时间|開學時間|term start", label = R.string.settings_term_start_title),
    CurrentWeek("当前周|當前週|current week", label = R.string.settings_current_week_title),
    Timetables("课表管理|課表管理|学期管理|學期管理|manage timetables|manage terms", label = R.string.term_mgmt_title),
    ScheduleData("课表数据|課表資料|schedule data", SettingsDestination.ScheduleData),
    PeriodTimes("节次时间|節次時間|上课时间表|節次上課時間|节次上课时间|作息时间|作息時間|period times", SettingsDestination.TimingProfile),
    Adjustments("临时调课|臨時調課|调课设置|調課設定|adjustments", SettingsDestination.TemporaryOverrides),
    Holidays("节假日|節假日|假期设置|假期設定|holidays", SettingsDestination.Holidays),
    WidgetBackground("小组件背景|小工具背景|小元件背景|widget background", SettingsDestination.WidgetBackground),
    Widgets("小组件|小元件|小工具|widget", SettingsDestination.WidgetSettings),
    Background("课表背景|課表背景|背景图|背景圖|壁纸|桌布|background", SettingsDestination.ScheduleBackground),
    Cards("卡片高度|卡片圆角|卡片圓角|卡片样式|卡片樣式|透明度|配色|card style|card height|opacity", SettingsDestination.StyleCards),
    ExamText("考试文字|考試文字|考试字号|考試字級|exam text", SettingsDestination.StyleExamText),
    Header("表头|表頭|header", SettingsDestination.StyleHeader),
    Alignment("文字居中|文字置中|文字对齐|文字對齊|省略号|省略號|alignment", SettingsDestination.StyleAlignment),
    CourseText("课程文字|課程文字|课程字体|課程字型|字号|字級|字体大小|字體大小|font size|course text", SettingsDestination.StyleCourseText),
    Borders("边框|邊框|grid border", SettingsDestination.StyleGrid),
    ColorAdaptation("颜色自适应|顏色自適應|adapt colors", SettingsDestination.StyleColorAdapt),
    Appearance("课表样式|課表樣式|课表外观|課表外觀|schedule style", SettingsDestination.ScheduleAppearance),
    Sidebar("导航布局|導覽版面|侧边栏|側邊欄|底栏|底欄|底部导航|底部導覽|sidebar|bottom bar|navigation", SettingsDestination.Sidebar),
    Layout("周末|週末|周六|週六|周日|週日|每周起始|每週起始|显示天数|顯示天數|课表布局|課表佈局|weekend|week start|layout", SettingsDestination.DisplayLayout),
    CellInfo("教师姓名|教師姓名|显示教师|顯示教師|显示老师|顯示老師|显示地点|顯示地點|卡片信息|卡片資訊|show teachers|show rooms", SettingsDestination.DisplayCellInfo),
    GridTime("时间线|時間線|时间指示线|時間指示線|节次栏|節次欄|网格虚线|網格虛線|timeline", SettingsDestination.DisplayGridTime),
    Gestures("拖动调课|拖動調課|拖拽调课|缩放|縮放|pinch|drag courses", SettingsDestination.DisplayInteraction),
    Statistics("今日概览|今日概覽|课次统计|課次統計|today overview", SettingsDestination.DisplayStats),
    EndWarning("结课提醒|結課提醒|结课预警|結課預警|end warning", SettingsDestination.DisplayCourseEndWarning),
    Display("课表显示|課表顯示|schedule display", SettingsDestination.ScheduleDisplay),
    AutoSilence("自动静音|自動靜音|上课静音|上課靜音|auto silence|auto mute", SettingsDestination.AutoSilence),
    EventReminder("事务提醒|事務提醒|事项提醒|事項提醒|event reminder", SettingsDestination.EventReminder),
    ClassNotice("上课通知|上課通知|上课提醒|上課提醒|课程通知|課程通知|课前通知|課前通知|震动通知|震動通知|class notification|class reminder", SettingsDestination.ClassNotice),
    Banners("横幅提醒|橫幅提醒|课表横幅|課表橫幅|节气提示|節氣提示|日常轻提醒|日常輕提醒|banner", label = R.string.reminders_banner_title),
    Alarms("闹钟设置|鬧鐘設定|闹钟提醒|鬧鐘提醒|铃声|鈴聲|alarm settings|ringtone", label = R.string.reminders_tab_alarms),
    Plugins("插件源|外掛來源|插件设置|外掛設定|组件源|元件來源|plugin sources|plugin settings", SettingsDestination.Plugins),
    WebDav("webdav|云备份|雲端備份", SettingsDestination.WebDav),
    Backup("本地备份|本機備份|备份数据|備份資料|local backup", SettingsDestination.LocalBackup),
    ImportExport("导入导出|匯入匯出|导出课表|匯出課表|分享码|分享碼|export timetable", label = R.string.ie_screen_title),
    AiConnection("ai设置|ai 设置|ai設定|ai 設定|模型设置|模型設定|api key|api 密钥|ai connection", label = R.string.settings_ai_import_panel_title),
    ExternalMcp("对外mcp|对外 mcp|對外mcp|對外 mcp|external mcp", label = R.string.schedule_mcp_title),
    General("打开设置|打開設定|開啟設定|查看设置|查看設定|open settings|show settings", SettingsDestination.Root);

    val keywords = aliases.split('|')

    @Composable
    fun title(): String = if (label != null) stringResource(label) else checkNotNull(page).title()
}

private val settingAction = Regex(
    """打开|開啟|打開|启用|啟用|开启|关闭|關閉|设置|設定|调整|調整|切换|切換|改成|换成|換成|更改|修改|授权|授權|在哪|怎么改|怎麼改|哪里|哪裡|^(?:please )?(?:open|show|enable|disable|change|set|turn on|turn off|switch|where is)\b""",
    RegexOption.IGNORE_CASE,
)
private val otherIntent = Regex(
    """[，,。；;\n]|并且|並且|然后|然後|不要|别帮|別幫|不想|不能|提醒我|[课課]的|(?:导入|匯入)(?!导出|匯出)|(?:给|給|为|為)(?!我).+(?:提醒|通知)|\d[:：]\d|[一二三四五六七八九十\d]\s*[节節]|(?:周|週)[六日末]的?[课課](?!表)|\b(?:and|import|for my|remind me|class reminder for|do not|never)\b""",
    RegexOption.IGNORE_CASE,
)

internal fun localAiSetting(prompt: String): AiSetting? {
    if (prompt.length > 64 || !settingAction.containsMatchIn(prompt) || otherIntent.containsMatchIn(prompt.trimEnd('。'))) return null
    return AiSetting.entries.firstOrNull { setting ->
        setting.keywords.any { prompt.contains(it, ignoreCase = true) }
    }
}

private val topicField = mapOf("topic" to buildJsonObject {
    put("type", "string")
    put("enum", JsonArray(AiSetting.entries.map { JsonPrimitive(it.name) }))
})

internal val aiSettingsTools = listOf(
    McpToolDefinition("get_settings", "Read safe current preferences for one topic. Sensitive details stay on device.",
        topicField, listOf("topic")),
    McpToolDefinition("show_settings", "Offer a native settings entry for the user to review and change manually. Grants nothing.",
        topicField, listOf("topic")),
).associateBy { it.name }

internal class AiSettings(
    private val prefs: UserPreferences,
    private val widgets: WidgetThemePreferences,
    private val currentWeek: Int? = null,
    private val timing: TermTimingProfile? = null,
    private val bottomBarActive: Boolean = prefs.appLayout != null,
    val open: (AiSetting) -> Unit,
) {
    fun query(args: JsonObject, resources: Resources, offer: (AiSetting) -> Unit): JsonObject {
        val requested = args.required("topic", 64)
        val topic = AiSetting.entries.firstOrNull { it.name.equals(requested, true) } ?: fail("Unknown settings topic.")
        val summary = describe(topic, resources)
        offer(topic)
        return buildJsonObject {
            put("topic", topic.name)
            put("current", summary)
            put("manualChangeRequired", true)
            put("changed", false)
        }
    }

    fun describe(topic: AiSetting, resources: Resources): String = buildList {
        fun value(label: Int, content: Any) {
            val text = when (content) {
                true -> resources.getString(R.string.settings_permission_status_on)
                false -> resources.getString(R.string.settings_permission_status_off)
                else -> content.toString()
            }
            add("${resources.getString(label)}  $text")
        }
        val display = prefs.scheduleDisplay
        val style = prefs.scheduleTextStyle
        val cards = prefs.scheduleCardStyle
        val notice = prefs.classNotice
        val banner = prefs.scheduleBanner
        when (topic) {
            AiSetting.ThemeMode, AiSetting.Accent, AiSetting.General -> {
                value(R.string.settings_theme_mode_title, resources.getString(when (prefs.themeMode) {
                    ThemeMode.System -> R.string.settings_theme_mode_system
                    ThemeMode.Light -> R.string.settings_theme_mode_light
                    ThemeMode.Dark -> R.string.settings_theme_mode_dark
                }))
                value(R.string.settings_theme, resources.getString(when (prefs.themeAccent) {
                    ThemeAccent.Green -> R.string.settings_accent_green
                    ThemeAccent.Blue -> R.string.settings_accent_blue
                    ThemeAccent.Purple -> R.string.settings_accent_purple
                    ThemeAccent.Orange -> R.string.settings_accent_orange
                    ThemeAccent.Pink -> R.string.settings_accent_pink
                    ThemeAccent.Custom -> R.string.main_accent_custom
                }))
            }
            AiSetting.Language -> value(R.string.settings_language, prefs.appLanguage.tag.ifEmpty { resources.getString(R.string.settings_language_system) })
            AiSetting.TimeZone -> value(R.string.settings_time_zone_title, prefs.appTimeZoneId ?: resources.getString(R.string.settings_time_zone_system))
            AiSetting.ScheduleData, AiSetting.TermStart, AiSetting.CurrentWeek -> {
                value(R.string.settings_term_start_title, prefs.termStartDate ?: resources.getString(R.string.settings_term_start_unset))
                if (currentWeek != null && currentWeek > 0 && prefs.termStartDate != null) {
                    value(R.string.settings_current_week_title, resources.getString(R.string.ai_chat_preview_week, currentWeek))
                }
            }
            AiSetting.PeriodTimes -> timing?.slotTimes.orEmpty().take(64).forEach { slot ->
                val nodes = if (slot.startNode == slot.endNode) slot.startNode.toString() else "${slot.startNode}–${slot.endNode}"
                add("${resources.getString(R.string.settings_override_cancel_course_nodes, nodes)}  ${slot.startTime}–${slot.endTime}")
            }
            AiSetting.Adjustments -> value(R.string.settings_dest_temporary_overrides, prefs.temporaryScheduleOverrides.size)
            AiSetting.Holidays -> {
                value(R.string.settings_holiday_builtin_title, prefs.holidayCalendar.builtInEnabled)
                value(R.string.settings_holiday_skip_reminders_title, prefs.skipRemindersOnHoliday)
            }
            AiSetting.Background -> {
                value(R.string.settings_schedule_background, resources.getString(when (prefs.scheduleBackground.type) {
                    ScheduleBackgroundType.Header -> R.string.settings_background_summary_header
                    ScheduleBackgroundType.Color -> R.string.settings_background_color
                    ScheduleBackgroundType.Image -> R.string.settings_background_summary_image
                }))
                value(R.string.settings_background_image_transparency, "${prefs.scheduleBackground.imageTransparencyPercent}%")
            }
            AiSetting.Appearance, AiSetting.Cards -> {
                value(R.string.settings_card_corner_radius, "${cards.courseCornerRadiusDp} dp")
                value(R.string.settings_card_height, "${cards.courseCardHeightDp} dp")
                value(R.string.settings_schedule_opacity, "${cards.scheduleOpacityPercent}%")
            }
            AiSetting.CourseText -> value(R.string.settings_course_text_size, "${style.courseTextSizeSp} sp")
            AiSetting.ExamText -> value(R.string.settings_exam_text_size, "${style.examTextSizeSp} sp")
            AiSetting.Header -> value(R.string.settings_header_text_size, "${style.headerTextSizeSp} sp")
            AiSetting.Alignment -> {
                value(R.string.settings_text_center_horizontal_title, style.horizontalCenter)
                value(R.string.settings_text_center_vertical_title, style.verticalCenter)
                value(R.string.settings_auto_shrink_title, style.autoShrinkLongTitles)
                value(R.string.settings_truncation_ellipsis_title, style.truncationEllipsis)
            }
            AiSetting.Borders -> {
                value(R.string.settings_grid_border_width, "${cards.gridBorderWidthDp} dp")
                value(R.string.settings_grid_border_dashed_title, cards.gridBorderDashed)
            }
            AiSetting.ColorAdaptation -> value(R.string.settings_adapt_colors_title, prefs.scheduleCustomColorsAdaptToTheme)
            AiSetting.Display, AiSetting.Layout -> {
                value(R.string.settings_display_week_start_title, resources.getString(if (display.weekStartDay == WeekStartDay.Monday)
                    R.string.settings_display_week_start_monday else R.string.settings_display_week_start_sunday))
                value(R.string.settings_display_days_title, 5 + listOf(display.saturdayVisible, display.weekendVisible).count { it })
                value(R.string.settings_display_row_fit_title, resources.getString(if (display.rowFitMode == ScheduleRowFitMode.Fit)
                    R.string.settings_display_row_fit_fit else R.string.settings_display_row_fit_scroll))
                value(R.string.settings_display_auto_scroll_title, display.autoScrollWhenCrowded)
            }
            AiSetting.CellInfo -> {
                value(R.string.settings_display_teacher_title, display.teacherVisible)
                value(R.string.settings_display_location_title, display.locationVisible)
                value(R.string.settings_display_location_at_title, display.locationAtPrefix)
                value(R.string.settings_display_node_time_title, display.nodeColumnTimeEnabled)
                value(R.string.settings_display_total_title, display.totalScheduleDisplayEnabled)
            }
            AiSetting.GridTime -> {
                value(R.string.settings_timeline_indicator_title, display.timelineIndicatorEnabled)
                value(R.string.settings_grid_dashed_lines_title, display.gridDashedLinesEnabled)
                value(R.string.settings_period_break_dividers_title, display.periodBreakDividersEnabled)
            }
            AiSetting.Gestures -> {
                value(R.string.settings_display_course_drag_title, display.courseDragEnabled)
                value(R.string.settings_display_pinch_zoom_title, display.pinchZoomEnabled)
            }
            AiSetting.Statistics -> {
                value(R.string.settings_today_overview_title, display.todayOverviewEnabled)
                value(R.string.settings_course_session_holidays_title, display.courseSessionCountIncludeHolidays)
            }
            AiSetting.EndWarning -> value(R.string.settings_course_end_warning_title, resources.getString(when (display.courseEndWarningMode) {
                CourseEndWarningMode.Off -> R.string.settings_course_end_warning_off
                CourseEndWarningMode.FinalWeek -> R.string.settings_course_end_warning_final_week
                CourseEndWarningMode.TwoWeeks -> R.string.settings_course_end_warning_two_weeks
            }))
            AiSetting.ClassNotice -> {
                value(R.string.settings_class_notice_enable_title, notice.enabled)
                value(R.string.settings_class_notice_advance, resources.getString(R.string.reminders_banner_upcoming_minutes, notice.advanceMinutes))
                value(R.string.settings_class_notice_vibration_title, notice.vibrationEnabled)
                value(R.string.settings_class_notice_heads_up_title, notice.headsUpEnabled)
                value(R.string.settings_class_notice_lock_title, notice.lockScreenEnabled)
                value(R.string.settings_evening_briefing_title, notice.eveningBriefingEnabled)
                value(R.string.settings_exam_alert_title, notice.examAlertEnabled)
                value(R.string.settings_transit_reminder_title, notice.transitReminderEnabled)
            }
            AiSetting.EventReminder -> {
                value(R.string.settings_event_reminder_enabled_title, prefs.scheduleEventReminder.enabled)
                value(R.string.settings_event_reminder_advance_title, resources.getString(R.string.reminders_banner_upcoming_minutes, prefs.scheduleEventReminder.advanceMinutes))
            }
            AiSetting.AutoSilence -> {
                value(R.string.settings_dest_auto_silence, prefs.autoSilence.enabled)
                value(R.string.settings_auto_silence_mode_title, resources.getString(when (prefs.autoSilence.mode) {
                    AutoSilenceMode.Vibrate -> R.string.settings_silence_mode_vibrate
                    AutoSilenceMode.Silent -> R.string.settings_silence_mode_silent
                    AutoSilenceMode.DoNotDisturb -> R.string.settings_silence_mode_dnd
                }))
            }
            AiSetting.Banners -> {
                value(R.string.reminders_banner_title, banner.enabled)
                value(R.string.reminders_banner_upcoming_title, banner.upcomingClassEnabled)
                value(R.string.reminders_banner_upcoming_lead, resources.getString(R.string.reminders_banner_upcoming_minutes, banner.upcomingClassMinutes))
                value(R.string.reminders_banner_solar_terms_title, banner.solarTermsEnabled)
                value(R.string.reminders_banner_daily_tips_title, banner.dailyTipsEnabled)
            }
            AiSetting.Alarms -> value(R.string.reminders_tab_alarms, resources.getString(when (prefs.alarmAlertMode) {
                AlarmAlertMode.RingOnly -> ScheduleR.string.schedule_alert_mode_ring
                AlarmAlertMode.VibrateOnly -> ScheduleR.string.schedule_alert_mode_vibrate
                AlarmAlertMode.RingAndVibrate -> ScheduleR.string.schedule_alert_mode_ring_vibrate
            }))
            AiSetting.Widgets -> {
                value(R.string.settings_widget_show_events_title, widgets.showEvents)
                value(R.string.settings_widget_open_app_title, widgets.openAppOnDoubleClickEnabled)
                value(R.string.settings_widget_open_today_in_day_view, widgets.openTodayWidgetInDayView)
            }
            AiSetting.WidgetBackground -> {
                value(R.string.settings_dest_widget_background, resources.getString(if (widgets.backgroundMode == WidgetBackgroundMode.Theme)
                    R.string.settings_widget_background_theme else R.string.settings_background_summary_image))
                value(R.string.settings_background_image_transparency, "${widgets.backgroundImageTransparencyPercent}%")
            }
            AiSetting.Sidebar -> {
                value(R.string.settings_sidebar_title, resources.getString(
                    if (bottomBarActive) R.string.settings_bottom_bar_group else R.string.navigation_drawer,
                ))
                value(R.string.settings_bottom_bar_size, resources.getString(when (prefs.bottomBarSize) {
                    BottomBarSize.Small -> R.string.settings_bottom_bar_size_small
                    BottomBarSize.Medium -> R.string.settings_bottom_bar_size_medium
                    BottomBarSize.Large -> R.string.settings_bottom_bar_size_large
                }))
            }
            AiSetting.Plugins -> {
                value(R.string.market_sources_plugin_title, prefs.pluginSources.size)
                value(R.string.market_sources_component_title, prefs.componentSources.size)
            }
            AiSetting.Permissions, AiSetting.WebDav, AiSetting.AiConnection, AiSetting.ExternalMcp,
            AiSetting.Backup, AiSetting.ImportExport, AiSetting.Timetables -> Unit
        }
    }.joinToString("\n")
}
