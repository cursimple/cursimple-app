package com.x500x.cursimple.app.guide

import android.graphics.Paint
import androidx.compose.animation.core.withInfiniteAnimationFrameNanos
import androidx.compose.foundation.Canvas
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.EventNote
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.x500x.cursimple.R
import com.x500x.cursimple.core.kernel.model.weekdayNarrowRes
import com.x500x.cursimple.core.kernel.model.weekdayNameRes
import com.x500x.cursimple.feature.plugin.R as PluginR
import com.x500x.cursimple.feature.plugin.ui.AppMotion
import com.x500x.cursimple.feature.schedule.R as ScheduleR
import com.x500x.cursimple.feature.schedule.theme.LocalScheduleAccents

internal const val GUIDE_LOOP_MS = 7200
private const val GUIDE_LOOP_NS = GUIDE_LOOP_MS * 1_000_000L

/** The real labels and glyphs, drawn on a fixed illustrative canvas with no live screens or account data. */
@Composable
internal fun GuideAnimation(
    step: GuideStep,
    active: Boolean,
    paused: Boolean,
    description: String,
    modifier: Modifier = Modifier,
    bottomBar: Boolean = false,
    nested: Boolean = false,
) {
    val lifecycle by LocalLifecycleOwner.current.lifecycle.currentStateFlow.collectAsState()
    val playing = active && !paused && lifecycle.isAtLeast(Lifecycle.State.RESUMED)
    val reducedMotion = !AppMotion.isMotionEnabled(LocalContext.current)
    var positionNs by remember(step) { mutableLongStateOf(0L) }
    // The demo runs in real time. Only spatial transitions follow the system motion preference.
    LaunchedEffect(step, playing) {
        if (!playing) return@LaunchedEffect
        val startNs = withInfiniteAnimationFrameNanos { it } - positionNs
        while (true) {
            withInfiniteAnimationFrameNanos { now -> positionNs = (now - startNs) % GUIDE_LOOP_NS }
        }
    }
    val colors = MaterialTheme.colorScheme
    val resources = LocalResources.current
    val palette = LocalScheduleAccents.current.coursePalette
    val symbols = remember(step) {
        with(Icons.Rounded) {
            val toolbar = listOf(Menu, Add, ArrowDropDown, Search, Close, Icons.AutoMirrored.Rounded.ArrowBack)
            toolbar + when (step) {
                GuideStep.Schedule -> listOf(Schedule, CalendarMonth, Place, Person, Edit, Palette, NotificationsActive, Delete)
                GuideStep.Import -> listOf(School, CalendarMonth, Event, CleaningServices, SwapHoriz, Refresh,
                    ImageSearch, Language, ChevronRight)
                GuideStep.Manage -> listOf(GridView, Icons.AutoMirrored.Rounded.Sort, MoreVert, RadioButtonUnchecked, CheckCircle)
                GuideStep.Reminder -> listOf(NotificationsActive, Alarm, Icons.AutoMirrored.Rounded.EventNote,
                    Schedule, Remove, TipsAndUpdates)
            }
        }
    }
    val painters = symbols.associateWith { rememberVectorPainter(it) }
    val art = remember(step, colors, palette, resources, resources.configuration.locales, bottomBar, nested, reducedMotion) {
        GuideArt(colors, palette, resources, painters, bottomBar, nested, reducedMotion)
    }
    Canvas(modifier.semantics { contentDescription = description }) {
        with(art) { scene(step, positionNs.toFloat() / GUIDE_LOOP_NS) }
    }
}

private class GuideArt(
    private val scheme: ColorScheme,
    private val palette: List<com.x500x.cursimple.feature.schedule.theme.CoursePaletteEntry>,
    res: android.content.res.Resources,
    private val icons: Map<ImageVector, Painter>,
    private val bottomBar: Boolean,
    private val nested: Boolean,
    private val reducedMotion: Boolean,
) {
    private val paper = scheme.surface
    private val ink = scheme.onSurface
    private val muted = scheme.onSurfaceVariant
    private val accent = scheme.primary
    private val soft = scheme.primaryContainer
    private val line = scheme.outlineVariant
    private val base = scheme.background
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val course = res.getString(R.string.class_notice_preview_course)
    private val physics = res.getString(R.string.guide_example_physics)
    private val english = res.getString(R.string.guide_example_english)
    private val teacher = res.getString(R.string.guide_example_teacher)
    private val weekdays = (1..7).map { res.getString(weekdayNarrowRes(it)) }
    private val week = res.getString(R.string.ie_week_label, 3)
    private val term = res.getString(R.string.main_term_first, 2026, 2027)
    private val weekMode = res.getString(R.string.schedule_view_mode_week)
    private val current = res.getString(R.string.main_this_week)
    private val sessions = res.getString(ScheduleR.string.schedule_course_session_progress, 3, 16)
    private val period = res.getString(ScheduleR.string.schedule_node_range, 1, 2)
    private val courseRows = listOf(
        Triple(Icons.Rounded.Schedule, res.getString(ScheduleR.string.schedule_course_detail_class_time), "${res.getString(weekdayNameRes(1))} $period  08:00 – 09:40"),
        Triple(Icons.Rounded.CalendarMonth, res.getString(ScheduleR.string.schedule_course_detail_weeks), res.getString(R.string.guide_example_weeks)),
        Triple(Icons.Rounded.Place, res.getString(ScheduleR.string.schedule_course_detail_location), "A201"),
        Triple(Icons.Rounded.Person, res.getString(ScheduleR.string.schedule_course_detail_teacher), teacher),
    )
    private val actions = listOf(
        Icons.Rounded.Edit to res.getString(ScheduleR.string.schedule_action_edit),
        Icons.Rounded.Palette to res.getString(ScheduleR.string.schedule_action_color),
        Icons.Rounded.NotificationsActive to res.getString(ScheduleR.string.schedule_action_reminder),
        Icons.Rounded.Close to res.getString(ScheduleR.string.schedule_course_detail_temp_cancel),
        Icons.Rounded.Delete to res.getString(ScheduleR.string.schedule_action_delete),
    )
    private val importMenu = listOf(
        Icons.Rounded.School to res.getString(R.string.main_import_from_school),
        Icons.Rounded.CalendarMonth to res.getString(R.string.main_manage_terms),
        Icons.Rounded.Add to res.getString(R.string.main_add_course_manually),
        Icons.Rounded.Event to res.getString(R.string.main_add_event_manually),
        Icons.Rounded.CleaningServices to res.getString(R.string.main_clear_schedule),
        Icons.Rounded.SwapHoriz to res.getString(R.string.main_import_export),
    )
    private val schoolTitle = res.getString(PluginR.string.school_import_title)
    private val schoolSearch = res.getString(PluginR.string.school_import_search_label)
    private val schoolHint = res.getString(PluginR.string.school_portal_search_hint)
    private val portalType = res.getString(PluginR.string.school_portal_badge_portal)
    private val schools = listOf(R.string.guide_example_school, R.string.guide_example_college, R.string.guide_example_institute)
        .map { res.getString(it) }
    private val methods = res.getString(PluginR.string.school_import_more_methods)
    private val ai = res.getString(PluginR.string.school_import_option_ai_title)
    private val url = res.getString(PluginR.string.school_import_option_portal_url_title)
    private val urlTitle = res.getString(PluginR.string.school_portal_manual_title)
    private val urlField = res.getString(PluginR.string.school_portal_url_label)
    private val open = res.getString(PluginR.string.school_portal_action_open)
    private val close = res.getString(PluginR.string.school_portal_manual_close)
    private val manager = res.getString(R.string.screen_courses)
    private val courseTab = res.getString(ScheduleR.string.schedule_library_tab_courses, 3)
    private val eventTab = res.getString(ScheduleR.string.schedule_library_tab_events, 0)
    private val search = res.getString(ScheduleR.string.schedule_library_search)
    private val filters = listOf(ScheduleR.string.schedule_library_weekday, ScheduleR.string.schedule_library_title,
        ScheduleR.string.schedule_library_source).map { res.getString(it) }
    private val one = res.getString(ScheduleR.string.library_management_count, 1)
    private val two = res.getString(ScheduleR.string.library_management_count, 2)
    private val all = res.getString(ScheduleR.string.library_management_select_all)
    private val delete = res.getString(ScheduleR.string.library_management_delete_selected)
    private val addClass = res.getString(ScheduleR.string.schedule_library_add)
    private val source = res.getString(ScheduleR.string.schedule_source_manual)
    private val monday = res.getString(weekdayNameRes(1)) + "   " +
        res.getQuantityString(ScheduleR.plurals.schedule_library_group_count, 3, 3)
    private val courseNames = listOf(course, physics, english)
    private val metadata = List(3) { i ->
        val range = res.getString(ScheduleR.string.schedule_node_range, 1 + i * 2, 2 + i * 2)
        "${res.getString(weekdayNameRes(1))} $range   A20${i + 1}   $teacher"
    }
    private val reminders = res.getString(R.string.screen_reminders)
    private val notifications = res.getString(R.string.reminders_tab_notice)
    private val alarms = res.getString(R.string.reminders_tab_alarms)
    private val banner = res.getString(R.string.reminders_banner_title)
    private val eventNotice = res.getString(R.string.settings_dest_event_reminder)
    private val basics = res.getString(R.string.settings_class_notice_group_basic)
    private val enable = res.getString(R.string.settings_class_notice_enable_title)
    private val systemSettings = res.getString(R.string.settings_class_notice_open_system)
    private val advance = res.getString(R.string.settings_class_notice_advance)
    private val times = (9..10).map { res.getString(R.string.settings_number_tap_to_edit, it, res.getString(R.string.settings_class_notice_minute_unit)) }
    private val popups = res.getString(R.string.settings_class_notice_guide_row_title)
    private val eventSummary = res.getString(R.string.schedule_event_reminder_summary_minutes, 20)
    private val bannerSummary = res.getString(R.string.reminders_banner_more_summary)

    private fun Float.transition(from: Float, to: Float): Float =
        if (!reducedMotion) during(from, to) else if (this < (from + to) / 2f) 0f else 1f

    private fun Float.during(from: Float, to: Float): Float {
        val x = ((this - from) / (to - from)).coerceIn(0f, 1f)
        return x * x * (3f - 2f * x)
    }

    private fun DrawScope.box(x: Float, y: Float, w: Float, h: Float, color: Color, r: Float = 6f) =
        drawRoundRect(color, Offset(x, y), Size(w, h), CornerRadius(r))

    private fun DrawScope.panel(x: Float, y: Float, w: Float, h: Float, r: Float = 12f) {
        box(x, y + 2f, w, h, scheme.scrim.copy(alpha = 0.09f), r)
        box(x, y, w, h, paper, r)
    }

    private fun DrawScope.label(text: String, x: Float, y: Float, width: Float, font: Float = 11f,
        color: Color = ink, bold: Boolean = false, center: Boolean = false) {
        paint.apply {
            this.color = color.toArgb()
            isFakeBoldText = bold
            textAlign = if (center) Paint.Align.CENTER else Paint.Align.LEFT
            textSize = font
            val measured = measureText(text)
            if (measured > width) textSize *= width / measured
        }
        drawContext.canvas.nativeCanvas.drawText(text, x, y - (paint.ascent() + paint.descent()) / 2, paint)
    }

    private fun DrawScope.icon(symbol: ImageVector, x: Float, y: Float, side: Float = 14f, color: Color = accent) {
        translate(x - side / 2, y - side / 2) {
            with(icons.getValue(symbol)) { draw(Size(side, side), colorFilter = ColorFilter.tint(color)) }
        }
    }

    private fun DrawScope.tool(symbol: ImageVector, x: Float, y: Float, primary: Boolean = false) {
        drawCircle(if (primary) accent else paper, 11f, Offset(x, y))
        if (!primary) drawCircle(line, 11f, Offset(x, y), style = Stroke(0.8f))
        icon(symbol, x, y, 15f, if (primary) scheme.onPrimary else accent)
    }

    private fun DrawScope.gesture(x: Float, y: Float, t: Float, hold: Boolean = false) {
        if (t <= 0f || t >= 1f) return
        val at = Offset(x, y)
        val alpha = minOf(t * 6f, (1f - t) * 6f, 1f)
        drawCircle(accent.copy(alpha = alpha * 0.24f), 16f, at)
        drawArc(accent.copy(alpha = alpha), -90f, if (hold) t * 360f else 360f, false,
            Offset(x - 14f, y - 14f), Size(28f, 28f), style = Stroke(2f, cap = StrokeCap.Round))
        drawCircle(scheme.onPrimary.copy(alpha = alpha), 7f, at)
        drawCircle(accent.copy(alpha = alpha), 4.5f, at)
    }

    private fun DrawScope.pill(text: String, x: Float, y: Float, w: Float, selected: Boolean = false, danger: Boolean = false) {
        val fill = if (selected) soft else paper
        val color = if (danger) scheme.error else if (selected) scheme.onPrimaryContainer else muted
        box(x, y, w, 19f, fill, 10f)
        drawRoundRect(if (selected || danger) color.copy(alpha = 0.6f) else line, Offset(x,y), Size(w,19f), CornerRadius(10f), style = Stroke(0.8f))
        label(text, x + w / 2, y + 9.5f, w - 10f, 10f, color, true, true)
    }

    fun DrawScope.scene(step: GuideStep, t: Float) {
        drawRect(base)
        scale(minOf(size.width / 320f, size.height / 224f), Offset.Zero) {
            clipRect(0f, 0f, 320f, 224f) {
                when (step) {
                    GuideStep.Schedule -> timetable(t)
                    GuideStep.Import -> school(t)
                    GuideStep.Manage -> manage(t)
                    GuideStep.Reminder -> reminder(t)
                }
            }
        }
    }

    private fun DrawScope.week() {
        if (!bottomBar) tool(Icons.Rounded.Menu, 21f, 21f)
        label(week, 147f, 14f, 78f, 13f, ink, true, true)
        icon(Icons.Rounded.ArrowDropDown, 190f, 14f, 16f, ink)
        label(term, 160f, 30f, 145f, 9f, muted, center = true)
        pill(weekMode, 244f, 11f, 34f, selected = true)
        tool(Icons.Rounded.Add, 298f, 21f, primary = true)
        box(6f, 42f, 308f, 186f, paper, 12f)
        for (day in 0..6) {
            val x = 48f + 40.5f * day
            if (day == 0) box(x - 16f, 44f, 32f, 27f, accent, 8f)
            val color = if (day == 0) scheme.onPrimary else muted
            label(weekdays[day], x, 51f, 34f, 9f, color, true, true)
            label((21 + day).toString(), x, 63f, 32f, 9f, color, center = true)
        }
        for (row in 0..3) {
            val y = 75f + row * 37f
            box(9f, y, 16f, 34f, scheme.surfaceContainer, 5f)
            label((1 + row).toString(), 17f, y + 17f, 13f, 10f, ink, true, true)
            if (row > 0) box(28f, y - 2f, 280f, 0.7f, line.copy(alpha = 0.5f), 0f)
        }
        fun lesson(day: Int, period: Int, name: String, room: String, colorIndex: Int) {
            val x = 48f + 40.5f * day
            val y = 75f + 37f * period
            val pair = palette[colorIndex % palette.size]
            box(x - 19f, y, 38f, 71f, pair.container, 6f)
            if (name.length == 4 && name.first().code > 255) {
                label(name.take(2), x, y + 16f, 35f, 12f, pair.onContainer, true, true)
                label(name.takeLast(2), x, y + 31f, 35f, 12f, pair.onContainer, true, true)
            } else label(name, x, y + 22f, 36f, 10f, pair.onContainer, true, true)
            label(room, x, y + 54f, 34f, 9f, pair.onContainer, center = true)
        }
        lesson(0, 0, course, "A201", 0)
        lesson(1, 2, physics, "B305", 2)
        lesson(2, 0, english, "C102", 3)
        lesson(3, 2, course, "A201", 0)
        lesson(4, 0, physics, "B305", 2)
    }

    private fun DrawScope.timetable(t: Float) {
        week()
        gesture(48f, 109f, t.during(0.09f, 0.27f))
        val open = t.transition(0.24f, 0.32f) * (1f - t.transition(0.89f, 0.97f))
        if (open <= 0f) return
        drawRect(scheme.scrim.copy(alpha = 0.42f * open))
        translate(0f, 220f * (1f - open)) {
            val color = palette.first()
            box(24f, 9f, 272f, 206f, base, 17f)
            box(24f, 9f, 272f, 50f, color.container, 17f)
            box(24f, 32f, 272f, 27f, color.container, 0f)
            label(course, 37f, 23f, 199f, 14f, color.onContainer, true)
            label("$current   $sessions", 37f, 41f, 190f, 10f, color.onContainer)
            box(37f, 51f, 243f, 3f, color.onContainer.copy(alpha = 0.18f))
            box(37f, 51f, 46f, 3f, color.onContainer)
            tool(Icons.Rounded.Close, 274f, 26f)
            box(32f, 66f, 256f, 103f, paper, 10f)
            courseRows.forEachIndexed { i, (symbol, title, value) ->
                val y = 79f + 25f * i
                icon(symbol, 47f, y, 13f)
                label(title, 60f, y, 62f, 10f, muted)
                label(value, 128f, y, 150f, 11f, ink, true)
            }
            actions.forEachIndexed { i, (symbol, title) ->
                val x = 56f + i * 52f
                val tint = if (i == 4) scheme.error else accent
                box(x - 23f, 175f, 46f, 34f, if (i == 4) scheme.errorContainer else paper, 10f)
                icon(symbol, x, 185f, 13f, tint)
                label(title, x, 200f, 41f, 9f, tint, center = true)
            }
            gesture(274f, 26f, t.during(0.81f, 0.91f))
        }
    }

    private fun DrawScope.school(t: Float) {
        val page = t.transition(0.315f, 0.38f)
        if (page < 1f || t > 0.94f) {
            week()
            gesture(298f, 21f, t.during(0.03f, 0.14f))
            val menu = t.transition(0.115f, 0.175f) * (1f - t.transition(0.31f, 0.36f))
            if (menu > 0f) {
                scale(menu, Offset(308f, 37f)) {
                    panel(110f, 37f, 198f, 181f)
                    importMenu.forEachIndexed { i, (symbol, title) ->
                        val y = 55f + 29f * i
                        if (i == 0 && t > 0.26f) box(114f, y - 13f, 190f, 26f, soft)
                        icon(symbol, 130f, y, 15f, muted)
                        label(title, 147f, y, 155f, 11.5f, ink, i == 0)
                    }
                    gesture(247f, 55f, t.during(0.21f, 0.33f))
                }
            }
        }
        if (page == 0f) return
        translate(left = 320f * (1f - page + t.transition(0.94f, 1f))) {
            drawRect(base, size = Size(320f, 224f))
            tool(Icons.AutoMirrored.Rounded.ArrowBack, 21f, 22f)
            label(schoolTitle, 43f, 22f, 190f, 13f, ink, true)
            tool(Icons.Rounded.Add, 261f, 22f)
            tool(Icons.Rounded.Refresh, 297f, 22f)
            box(13f, 44f, 294f, 31f, paper, 10f)
            icon(Icons.Rounded.Search, 31f, 59f, 15f, muted)
            label(schoolSearch, 47f, 52f, 236f, 10f, accent, true)
            label(schoolHint, 47f, 66f, 244f, 10f, muted)
            label("A", 20f, 90f, 28f, 11f, accent, true)
            repeat(3) { i ->
                val y = 119f + i * 43f
                box(13f, y - 19f, 273f, 38f, paper, 9f)
                icon(Icons.Rounded.School, 33f, y, 18f)
                label(schools[i], 53f, y - 6f, 148f, 11.5f, ink, true)
                label(portalType, 53f, y + 8f, 148f, 9f, muted)
                pill(open, 214f, y - 9f, 66f)
            }
            for (i in 0..6) label(('A' + i).toString(), 302f, 99f + i * 18f, 12f, 8f, accent, center = true)
            gesture(261f, 22f, t.during(0.44f, 0.56f))
            val sheet = t.transition(0.53f, 0.59f) * (1f - t.transition(0.735f, 0.79f))
            val dialog = t.transition(0.74f, 0.80f)
            drawRect(scheme.scrim.copy(alpha = 0.4f * maxOf(sheet, dialog)), size = Size(320f, 224f))
            if (sheet > 0f) translate(0f, (1f - sheet) * 154f) {
                box(0f, 78f, 320f, 170f, paper, 18f)
                box(143f, 86f, 34f, 3f, line)
                label(methods, 18f, 107f, 275f, 14f, ink, true)
                box(15f, 123f, 290f, 90f, scheme.surfaceContainer, 12f)
                repeat(2) { i ->
                    val y = 145f + 44f * i
                    icon(if (i == 0) Icons.Rounded.ImageSearch else Icons.Rounded.Language, 36f, y, 18f)
                    label(if (i == 0) ai else url, 54f, y, 208f, 12f, ink, true)
                    icon(Icons.Rounded.ChevronRight, 284f, y, 16f, muted)
                }
                gesture(187f, 189f, t.during(0.63f, 0.75f))
            }
            if (dialog > 0f) scale(dialog, Offset(160f,112f)) {
                panel(30f, 39f, 260f, 151f, 17f)
                label(urlTitle, 48f, 62f, 224f, 15f, ink, true)
                drawRoundRect(line, Offset(48f, 81f), Size(224f, 33f), CornerRadius(9f), style = Stroke(1f))
                label(urlField, 59f, 97f, 202f, 11f, muted)
                box(48f, 125f, 224f, 29f, scheme.surfaceVariant, 15f)
                label(open, 160f, 139f, 200f, 12f, muted, center = true)
                label(close, 248f, 172f, 50f, 11f, accent, true, true)
            }
        }
    }

    private fun DrawScope.manage(t: Float) {
        navigationIcon()
        label(manager, 160f, 18f, 210f, 14f, ink, true, true)
        tool(Icons.Rounded.GridView, 298f, 18f)
        pill(courseTab, 12f, 37f, 74f, selected = true)
        pill(eventTab, 92f, 37f, 68f)
        tool(Icons.AutoMirrored.Rounded.Sort, 294f, 46f)
        box(12f, 63f, 296f, 27f, paper, 11f)
        icon(Icons.Rounded.Search, 28f, 76f, 14f, muted)
        label(search, 43f, 76f, 246f, 11f, muted)
        val select = t.transition(0.29f, 0.36f) * (1f - t.transition(0.91f, 0.98f))
        val second = t.during(0.58f, 0.63f) * select
        if (select > 0f) {
            clipRect(0f, 92f, 320f, 93f + 31f * select) {
                tool(Icons.Rounded.Close, 24f, 108f)
                label(if (second < 0.5f) one else two, 45f, 108f, 83f, 11f, ink, true)
                pill(all, 132f, 98f, 69f)
                pill(delete, 207f, 98f, 101f, danger = true)
            }
        }
        val swipe = t.transition(0.38f, 0.49f) * (1f - t.transition(0.90f, 0.98f))
        val scroll = 31f * select - 44f * swipe
        clipRect(0f, 93f + 31f * select, 320f, 224f) {
            translate(0f, scroll) {
                filters.forEachIndexed { i, name ->
                    val x = 12f + i * 74f
                    pill(name, x, 97f, 67f)
                    icon(Icons.Rounded.ArrowDropDown, x + 56f, 106f, 12f, muted)
                }
                label(monday, 16f, 129f, 128f, 10f, accent, true)
                repeat(3) { i ->
                    val y = 161f + 46f * i
                    val amount = when (i) { 0 -> select; 1 -> second; else -> 0f }
                    val name = courseNames[i]
                    val color = palette[i % palette.size]
                    box(12f, y - 21f, 296f, 42f, lerp(paper, soft, amount), 11f)
                    if (amount > 0f) drawRoundRect(accent.copy(alpha = amount), Offset(12f,y - 21f), Size(296f,42f),
                        CornerRadius(11f), style = Stroke(1.1f))
                    drawCircle(color.container, 6f, Offset(30f, y - 7f))
                    drawCircle(color.onContainer, 6f, Offset(30f, y - 7f), style = Stroke(1f))
                    label(name, 44f, y - 7f, 105f, 12f, ink, true)
                    label(source, 143f, y - 7f, 69f, 9f, muted)
                    label(metadata[i], 25f, y + 10f, 178f, 10f, muted)
                    if (select < 0.5f) tool(Icons.Rounded.MoreVert, 286f, y)
                    else icon(if (amount >= 0.5f) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                        286f, y, 18f, if (amount > 0.5f) accent else muted)
                }
                gesture(112f, 161f, t.during(0.08f, 0.30f), hold = true)
                gesture(185f, 173f, t.during(0.36f, 0.51f))
                gesture(286f, 207f, t.during(0.51f, 0.65f))
            }
        }
        if (select == 0f) {
            box(216f, 183f, 92f, 30f, accent, 13f)
            icon(Icons.Rounded.Add, 231f, 198f, 13f, scheme.onPrimary)
            label(addClass, 243f, 198f, 59f, 10f, scheme.onPrimary, true)
        }
        gesture(24f, 108f, t.during(0.81f, 0.93f))
    }

    private fun DrawScope.navigationIcon() {
        if (nested) tool(Icons.AutoMirrored.Rounded.ArrowBack, 21f, 18f)
        else if (!bottomBar) tool(Icons.Rounded.Menu, 21f, 18f)
    }

    private fun DrawScope.reminder(t: Float) {
        navigationIcon()
        label(reminders, 160f, 18f, 191f, 14f, ink, true, true)
        box(12f, 37f, 296f, 30f, scheme.surfaceVariant, 15f)
        box(15f, 40f, 145f, 24f, accent, 12f)
        icon(Icons.Rounded.NotificationsActive, 37f, 52f, 14f, scheme.onPrimary)
        label(notifications, 97f, 52f, 98f, 11f, scheme.onPrimary, true, true)
        icon(Icons.Rounded.Alarm, 182f, 52f, 14f, muted)
        label(alarms, 242f, 52f, 97f, 11f, muted, true, true)
        val enabled = t.transition(0.40f, 0.48f) * (1f - t.transition(0.90f, 0.98f))
        val card = paper
        clipRect(0f, 70f, 320f, 224f) {
            box(12f, 78f, 296f, 78f, card, 12f)
            icon(Icons.Rounded.NotificationsActive, 32f, 98f, 16f)
            label(enable, 50f, 94f, 175f, 12f, ink, true)
            label(times[if (t >= 0.70f && t < 0.88f) 1 else 0], 50f, 114f, 170f, 10f, muted)
            toggle(98f, enabled)
            gesture(276f, 98f, t.during(0.31f, 0.46f))
            if (enabled > 0f) {
                box(49f, 127f, 244f, 1f, line)
                icon(Icons.Rounded.Schedule, 32f, 143f)
                label(advance, 50f, 138f, 150f, 12f, ink, true)
                tool(Icons.Rounded.Remove, 248f, 143f)
                tool(Icons.Rounded.Add, 284f, 143f)
                gesture(284f, 143f, t.during(0.60f, 0.74f))
            }
            box(12f, 166f, 296f, 42f, card, 12f)
            icon(Icons.AutoMirrored.Rounded.EventNote, 32f, 187f, 16f)
            label(eventNotice, 50f, 181f, 180f, 12f, ink, true)
            label(eventSummary, 50f, 198f, 170f, 10f, muted)
            toggle(187f, 1f)
            box(12f, 216f, 296f, 42f, card, 12f)
            icon(Icons.Rounded.TipsAndUpdates, 32f, 237f, 16f)
            label(banner, 50f, 231f, 180f, 12f, ink, true)
            label(bannerSummary, 50f, 248f, 190f, 10f, muted)
            toggle(237f, 1f)
        }
    }

    private fun DrawScope.toggle(y: Float, amount: Float) {
        box(260f, y - 9f, 32f, 18f, lerp(line, accent, amount), 9f)
        drawCircle(lerp(muted, scheme.onPrimary, amount), 6f, Offset(269f + 14f * amount, y))
    }
}
