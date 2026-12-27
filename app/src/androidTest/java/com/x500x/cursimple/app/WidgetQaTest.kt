package com.x500x.cursimple.app

import androidx.activity.compose.setContent
import androidx.test.core.app.ActivityScenario
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.isDialog
import android.app.Activity
import android.appwidget.AppWidgetHost
import android.appwidget.AppWidgetHostView
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.ContentValues
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Bundle
import android.provider.MediaStore
import android.view.View
import android.view.ViewGroup
import android.widget.ListView
import android.widget.LinearLayout
import android.widget.TextView
import android.graphics.Rect
import androidx.test.platform.app.InstrumentationRegistry
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.graphics.asAndroidBitmap
import com.x500x.cursimple.core.data.AppLanguage
import com.x500x.cursimple.R
import com.x500x.cursimple.core.data.AppLocale
import com.x500x.cursimple.core.data.ThemeMode
import com.x500x.cursimple.core.kernel.model.ClassSlotTime
import com.x500x.cursimple.core.kernel.model.CourseCategory
import com.x500x.cursimple.core.kernel.model.CourseItem
import com.x500x.cursimple.core.kernel.model.CourseTimeSlot
import com.x500x.cursimple.core.kernel.model.ScheduleEvent
import com.x500x.cursimple.core.kernel.model.TermTimingProfile
import com.x500x.cursimple.feature.widget.CalendarWidgetReceiver
import com.x500x.cursimple.feature.widget.MemoTodoWidgetReceiver
import com.x500x.cursimple.feature.widget.ScheduleGlanceWidgetReceiver
import com.x500x.cursimple.core.kernel.model.MemoNote
import com.x500x.cursimple.feature.widget.ComponentWidgetAvailability
import com.x500x.cursimple.feature.widget.WidgetCatalog
import com.x500x.cursimple.feature.widget.WidgetGuardHooks
import com.x500x.cursimple.feature.widget.PendingTaskWidgetReceiver
import com.x500x.cursimple.feature.widget.WidgetDeepLinks
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.flow.first
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import org.junit.Rule
import java.io.File
import java.time.LocalDate
import java.time.LocalDateTime
import com.x500x.cursimple.feature.widget.R as WidgetR

/**
 * Requires widgetQa=true and appwidget grantbind on a dedicated QA emulator. Exercises
 * providers, RemoteViews and click dispatch through AppWidgetHost.
 */
class WidgetQaTest {
    @get:Rule val compose = createEmptyComposeRule()
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context: Context get() = instrumentation.targetContext
    private lateinit var host: AppWidgetHost
    private val boundIds = mutableListOf<Int>()

    @Before fun setUp() {
        assumeTrue(InstrumentationRegistry.getArguments().getString("widgetQa") == "true")
        seed()
        if (android.os.Build.VERSION.SDK_INT >= 33) instrumentation.runOnMainSync { android.graphics.HardwareRenderer.setDrawingEnabled(true) }
        host = AppWidgetHost(context, HOST_ID)
        instrumentation.runOnMainSync { host.startListening() }
    }

    @After fun tearDown() {
        if (!::host.isInitialized) return
        boundIds.forEach { host.deleteAppWidgetId(it) }
        instrumentation.runOnMainSync { host.stopListening() }
    }

    @Test fun calendarWeekMonthAndDayDeepLink() {
        val (id, view) = bind(CalendarWidgetReceiver::class.java, 330, 360)
        refresh { CalendarWidgetReceiver.updateWidgets(context, intArrayOf(id)) }
        capture(view, 330, 360, "widget-calendar-week.png")

        click(view, WidgetR.id.calendar_mode)
        capture(view, 330, 360, "widget-calendar-month.png")
        click(view, WidgetR.id.calendar_next)
        capture(view, 330, 360, "widget-calendar-month-next.png")
        click(view, WidgetR.id.calendar_reset)
        click(view, WidgetR.id.calendar_mode)
        capture(view, 330, 360, "widget-calendar-week-again.png")

        val (todayId, today) = bind(com.x500x.cursimple.feature.widget.ScheduleGlanceWidgetReceiver::class.java, 330, 200)
        refresh { com.x500x.cursimple.feature.widget.ScheduleGlanceWidgetReceiver.updateWidgets(context, intArrayOf(todayId)) }
        capture(today, 330, 200, "widget-today.png")

        val (smallId, small) = bind(CalendarWidgetReceiver::class.java, 250, 190)
        refresh { CalendarWidgetReceiver.updateWidgets(context, intArrayOf(smallId)) }
        capture(small, 250, 190, "widget-calendar-small.png")
        val (tallId, tall) = bind(CalendarWidgetReceiver::class.java, 330, 600)
        refresh { CalendarWidgetReceiver.updateWidgets(context, intArrayOf(tallId)) }
        capture(tall, 330, 600, "widget-calendar-four-column-tall.png")

        // Week cells open course details; only month cells deep-link to a day.
        click(view, WidgetR.id.calendar_mode)
        val monitor = instrumentation.addMonitor(MainActivity::class.java.name, null, false)
        click(view, WidgetR.id.calendar_hit_2_3, waitMs = 0)
        val activity = instrumentation.waitForMonitorWithTimeout(monitor, 10_000)
        assertNotNull("点日期没有打开应用", activity)
        assertEquals("2026-09-17", activity!!.intent.getStringExtra(WidgetDeepLinks.EXTRA_OPEN_SCHEDULE_DATE))
        Thread.sleep(2500)
        captureActivity(activity, "widget-calendar-open-day.png")
        activity.finishAndWait()
    }

    @Test fun dayWidgetsKeepDistinctDatesAcrossSharedRefreshes() {
        val widgets = (context.applicationContext as ClassScheduleApplication).appContainer.widgetPreferencesRepository
        val (first, firstView) = bind(ScheduleGlanceWidgetReceiver::class.java, 330, 148)
        val (second, secondView) = bind(ScheduleGlanceWidgetReceiver::class.java, 330, 148)
        fun title(view: AppWidgetHostView) = view.findViewById<android.widget.TextView>(WidgetR.id.widget_title).text.toString()
        fun update(secondOffset: Int) = refresh {
            widgets.setWidgetDayOffset(first, 0, "2026-09-15")
            widgets.setWidgetDayOffset(second, secondOffset, "2026-09-15")
            ScheduleGlanceWidgetReceiver.updateWidgets(context, intArrayOf(first, second))
        }
        update(1)
        instrumentation.runOnMainSync {
            assertTrue(title(firstView).contains("15"))
            assertTrue(title(secondView).contains("16"))
        }
        update(0)
        instrumentation.runOnMainSync { assertEquals(title(firstView), title(secondView)) }
    }

    @Test fun todayWidgetHeaderPicksDateAndBodyUsesPreferredScheduleView() {
        val repository = (context.applicationContext as ClassScheduleApplication)
            .appContainer.widgetPreferencesRepository
        val original = runBlocking { repository.themePreferencesFlow.first() }
        val today = LocalDate.of(2026, 9, 15)
        val (id, view) = bind(ScheduleGlanceWidgetReceiver::class.java, 330, 148)
        try {
            refresh {
                repository.setWidgetOpenAppOnDoubleClickEnabled(true)
                repository.setOpenTodayWidgetInDayView(false)
                ScheduleGlanceWidgetReceiver.updateWidgets(context, intArrayOf(id))
            }
            capture(view, 330, 148, "widget-today-two-rows.png")
            instrumentation.runOnMainSync {
                val header = view.findViewById<ViewGroup>(WidgetR.id.widget_date_header)
                assertTrue(header.isClickable)
                assertTrue(header.findViewById<View>(WidgetR.id.widget_title).width > 0)
                val subtitle = header.findViewById<View>(WidgetR.id.widget_subtitle)
                assertEquals(View.VISIBLE, subtitle.visibility)
                assertTrue(subtitle.height > 0)
            }
            val pickerMonitor = instrumentation.addMonitor(WidgetDatePickerActivity::class.java.name, null, false)
            click(view, WidgetR.id.widget_date_header, waitMs = 0)
            val picker = instrumentation.waitForMonitorWithTimeout(pickerMonitor, 10_000)
            assertNotNull("Widget header did not open the date picker", picker)
            assertEquals(today.toString(), picker!!.intent.getStringExtra(WidgetDeepLinks.EXTRA_SHOWN_DATE))
            picker.finishAndWait()

            refresh {
                repository.setWidgetDayOffset(id, 1, today.toString())
                ScheduleGlanceWidgetReceiver.updateWidgets(context, intArrayOf(id))
            }
            val weekMonitor = instrumentation.addMonitor(MainActivity::class.java.name, null, false)
            click(view, WidgetR.id.widget_root, waitMs = 0)
            val week = instrumentation.waitForMonitorWithTimeout(weekMonitor, 10_000)
            assertNotNull("Widget body did not open the timetable", week)
            assertEquals(today.plusDays(1).toString(), week!!.intent.getStringExtra(WidgetDeepLinks.EXTRA_OPEN_SCHEDULE_DATE))
            compose.onNodeWithTag("schedule-current-week").assertIsDisplayed()
            week.finishAndWait()

            runBlocking { repository.setOpenTodayWidgetInDayView(true) }
            val dayMonitor = instrumentation.addMonitor(MainActivity::class.java.name, null, false)
            click(view, WidgetR.id.widget_root, waitMs = 0)
            val day = instrumentation.waitForMonitorWithTimeout(dayMonitor, 10_000)
            assertNotNull("Widget body did not open the selected day view", day)
            compose.waitUntil(10_000) {
                compose.onAllNodesWithTag("schedule-current-week").fetchSemanticsNodes().isEmpty() &&
                    compose.onAllNodesWithText("近代史纲要").fetchSemanticsNodes().isNotEmpty()
            }
            compose.onNodeWithText("近代史纲要").assertIsDisplayed()
            day!!.finishAndWait()
        } finally {
            runBlocking {
                repository.setOpenTodayWidgetInDayView(original.openTodayWidgetInDayView)
                repository.setWidgetOpenAppOnDoubleClickEnabled(original.openAppOnDoubleClickEnabled)
            }
        }
    }

    @Test fun transparentBackgroundKeepsContentOpaqueAndRestoresOpacity() = runBlocking {
        val repo = (context.applicationContext as ClassScheduleApplication).appContainer.widgetPreferencesRepository
        val old = repo.themePreferencesFlow.first()
        try {
            repo.clearWidgetBackgroundImage()
            val (id, view) = bind(com.x500x.cursimple.feature.widget.CourseCapsuleWidgetReceiver::class.java, 180, 80)
            refresh { com.x500x.cursimple.feature.widget.CourseCapsuleWidgetReceiver.updateWidgets(context, intArrayOf(id)) }
            capture(view, 180, 80, "capsule-opacity-before.png")
            for (percent in listOf(0, 50, 100)) {
                instrumentation.runOnMainSync {
                    // Reapplying an update must also clear the old implementation's root state.
                    view.findViewById<View>(WidgetR.id.capsule_root).apply {
                        if (android.os.Build.VERSION.SDK_INT >= 31) alpha = 0.3f
                        setBackgroundColor(android.graphics.Color.MAGENTA)
                    }
                }
                repo.setWidgetBackgroundOpacityPercent(percent)
                refresh { com.x500x.cursimple.feature.widget.CourseCapsuleWidgetReceiver.updateWidgets(context, intArrayOf(id)) }
                capture(view, 180, 80, "capsule-opacity-$percent.png")
                instrumentation.runOnMainSync {
                    val root = view.findViewById<View>(WidgetR.id.capsule_root)
                    assertEquals("Background opacity must not fade the text", 1f, root.alpha)
                    val bitmap = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888)
                    root.draw(Canvas(bitmap))
                    val pixel = bitmap.getPixel(root.width / 2, root.height - (6 * context.resources.displayMetrics.density).toInt())
                    assertTrue("The rendered background must follow the opacity setting",
                        kotlin.math.abs(android.graphics.Color.alpha(pixel) - percent * 255 / 100) <= 1)
                    bitmap.recycle()
                }
            }
        } finally {
            repo.setWidgetBackgroundOpacityPercent(old.backgroundOpacityPercent)
            old.backgroundImageUri?.takeIf { old.backgroundMode == com.x500x.cursimple.core.data.widget.WidgetBackgroundMode.Image }
                ?.let { repo.setWidgetBackgroundImageUri(it) }
        }
    }

    @Test fun independentDarkModeColorsHeaderAndListRows() = runBlocking {
        val repo = (context.applicationContext as ClassScheduleApplication).appContainer.widgetPreferencesRepository
        val old = repo.themePreferencesFlow.first()
        try {
            repo.setWidgetBackgroundOpacityPercent(100)
            val (id, view) = bind(com.x500x.cursimple.feature.widget.NextCourseGlanceWidgetReceiver::class.java, 330, 230)
            for (dark in listOf(true, false)) {
                repo.setWidgetThemeMode(if (dark) com.x500x.cursimple.core.data.widget.WidgetThemeMode.Dark else com.x500x.cursimple.core.data.widget.WidgetThemeMode.Light)
                refresh { com.x500x.cursimple.feature.widget.NextCourseGlanceWidgetReceiver.updateWidgets(context, intArrayOf(id)) }
                capture(view, 330, 230, "next-independent-${if (dark) "dark" else "light"}.png")
                instrumentation.runOnMainSync {
                    val expected = if (dark) 0xFFE6E1E5.toInt() else 0xFF20242A.toInt()
                    assertEquals(expected, view.findViewById<TextView>(WidgetR.id.next_course_title).currentTextColor)
                    val list = view.findViewById<ListView>(WidgetR.id.next_course_list)
                    assertTrue("Next-course fixture must have a row", list.childCount > 0)
                    assertEquals(expected, list.getChildAt(0).findViewById<TextView>(WidgetR.id.next_course_name).currentTextColor)
                    for (surface in listOf(view.findViewById<View>(WidgetR.id.widget_surface_background),
                        list.getChildAt(0).findViewById<View>(WidgetR.id.widget_surface_background))) {
                        assertNotNull("The card and row must both render their independent background", surface)
                        val bitmap = Bitmap.createBitmap(surface.width, surface.height, Bitmap.Config.ARGB_8888)
                        surface.draw(Canvas(bitmap))
                        val background = bitmap.getPixel(bitmap.width / 2, bitmap.height / 2)
                        assertEquals(255, android.graphics.Color.alpha(background))
                        val contrast = androidx.core.graphics.ColorUtils.calculateContrast(expected, background)
                        assertTrue("Unreadable independent ${if (dark) "dark" else "light"} palette: $contrast", contrast >= 4.5)
                        bitmap.recycle()
                    }
                }
            }
        } finally {
            repo.setWidgetThemeMode(old.widgetThemeMode)
            repo.setWidgetBackgroundOpacityPercent(old.backgroundOpacityPercent)
        }
    }

    @Test fun imageBackgroundBlurAndFailureKeepWidgetReadable() = runBlocking {
        val repo = (context.applicationContext as ClassScheduleApplication).appContainer.widgetPreferencesRepository
        val old = repo.themePreferencesFlow.first()
        val file = File(context.filesDir, "widget-background-fixture.png")
        val fixture = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888)
        for (y in 0 until 64) for (x in 0 until 64) {
            fixture.setPixel(x, y, if ((x + y) % 2 == 0) android.graphics.Color.BLACK else android.graphics.Color.WHITE)
        }
        file.outputStream().use { fixture.compress(Bitmap.CompressFormat.PNG, 100, it) }
        fixture.recycle()
        try {
            repo.setWidgetBackgroundOpacityPercent(100)
            repo.setWidgetBackgroundImageTransparencyPercent(0)
            repo.setWidgetBackgroundImageUri(android.net.Uri.fromFile(file).toString())
            val (id, view) = bind(com.x500x.cursimple.feature.widget.CourseCapsuleWidgetReceiver::class.java, 180, 80)
            var sharpPixel = 0
            for (blur in listOf(false, true)) {
                repo.setWidgetFrostedGlassEnabled(blur)
                refresh { com.x500x.cursimple.feature.widget.CourseCapsuleWidgetReceiver.updateWidgets(context, intArrayOf(id)) }
                capture(view, 180, 80, "capsule-image-${if (blur) "blur" else "sharp"}.png")
                instrumentation.runOnMainSync {
                    val image = view.findViewById<android.widget.ImageView>(WidgetR.id.widget_background_image)
                    assertEquals(View.VISIBLE, image.visibility)
                    val bitmap = (image.drawable as android.graphics.drawable.BitmapDrawable).bitmap
                    val pixel = bitmap.getPixel(bitmap.width / 2, bitmap.height / 2)
                    if (!blur) sharpPixel = pixel
                    else {
                        assertTrue("Frosted background must smooth the checkerboard", pixel != sharpPixel)
                        assertTrue(android.graphics.Color.red(pixel) in 80..180)
                    }
                    assertEquals(View.GONE, view.findViewById<View>(WidgetR.id.widget_background_error).visibility)
                    assertEquals(1f, view.findViewById<View>(WidgetR.id.capsule_root).alpha)
                }
            }
            repo.setWidgetBackgroundImageUri(android.net.Uri.fromFile(File(context.filesDir, "missing-widget-background.png")).toString())
            refresh { com.x500x.cursimple.feature.widget.CourseCapsuleWidgetReceiver.updateWidgets(context, intArrayOf(id)) }
            capture(view, 180, 80, "capsule-image-unavailable.png")
            instrumentation.runOnMainSync {
                assertEquals(View.GONE, view.findViewById<View>(WidgetR.id.widget_background_image).visibility)
                assertEquals(View.VISIBLE, view.findViewById<View>(WidgetR.id.widget_background_error).visibility)
                assertEquals(1f, view.findViewById<View>(WidgetR.id.capsule_root).alpha)
            }
        } finally {
            repo.setWidgetBackgroundOpacityPercent(old.backgroundOpacityPercent)
            repo.setWidgetBackgroundImageTransparencyPercent(old.backgroundImageTransparencyPercent)
            repo.setWidgetFrostedGlassEnabled(old.frostedGlassEnabled)
            if (old.backgroundMode == com.x500x.cursimple.core.data.widget.WidgetBackgroundMode.Image && old.backgroundImageUri != null)
                repo.setWidgetBackgroundImageUri(requireNotNull(old.backgroundImageUri))
            else repo.clearWidgetBackgroundImage()
            file.delete()
        }
    }

    @Test fun calendarCurrentTimeCrosshairFollowsSlotsAndWeekNavigation() = runBlocking {
        val container = (context.applicationContext as ClassScheduleApplication).appContainer
        val prefs = container.userPreferencesRepository
        val widgetPrefs = container.widgetPreferencesRepository
        widgetPrefs.setWidgetThemeAccent(com.x500x.cursimple.core.data.ThemeAccent.Pink)
        val profile = InstrumentationRegistry.getArguments().getString("widgetQaProfile", "normal")
        val (id, view) = bind(CalendarWidgetReceiver::class.java, 320, 600)
        fun rowBandPresent(): Boolean {
            var found = false
            instrumentation.runOnMainSync {
                val bitmap = (view.findViewById<android.widget.ImageView>(WidgetR.id.calendar_grid).drawable as android.graphics.drawable.BitmapDrawable).bitmap
                found = (0 until bitmap.height).any { y -> android.graphics.Color.alpha(bitmap.getPixel(1, y)) > 0 }
            }
            return found
        }
        suspend fun at(hour: Int, minute: Int, label: String, active: Boolean) {
            prefs.setDebugForcedDateTime(LocalDateTime.of(2026, 9, 14, hour, minute))
            refresh { CalendarWidgetReceiver.updateWidgets(context, intArrayOf(id)) }
            assertEquals("Incorrect time band at $hour:$minute", active, rowBandPresent())
            capture(view, 320, 600, "widget-crosshair-$profile-$label.png")
        }
        try {
            at(8, 20, "first-period", true)
            at(8, 45, "break", false)
            at(8, 50, "second-period", true)
            click(view, WidgetR.id.calendar_next)
            assertFalse("Other weeks must not show the current-time row", rowBandPresent())
            capture(view, 320, 600, "widget-crosshair-$profile-other-week.png")
            click(view, WidgetR.id.calendar_reset)
            assertTrue(rowBandPresent())
            widgetPrefs.setWidgetThemeAccent(com.x500x.cursimple.core.data.ThemeAccent.Blue)
            refresh { CalendarWidgetReceiver.updateWidgets(context, intArrayOf(id)) }
            capture(view, 320, 600, "widget-crosshair-$profile-blue.png")
            val (smallId, small) = bind(CalendarWidgetReceiver::class.java, 180, 140)
            refresh { CalendarWidgetReceiver.updateWidgets(context, intArrayOf(smallId)) }
            instrumentation.runOnMainSync {
                val bitmap = (small.findViewById<android.widget.ImageView>(WidgetR.id.calendar_grid).drawable as android.graphics.drawable.BitmapDrawable).bitmap
                assertTrue("Compact timetable collapsed below its weekday header", bitmap.height > 32 * context.resources.displayMetrics.density)
            }
            capture(small, 180, 140, "widget-crosshair-$profile-small.png")
            prefs.setDebugForcedDateTime(LocalDateTime.of(2026, 9, 18, 11, 40))
            refresh { CalendarWidgetReceiver.updateWidgets(context, intArrayOf(id)) }
            assertTrue(rowBandPresent())
            capture(view, 320, 600, "widget-crosshair-$profile-exam.png")
            at(20, 0, "night", true)
            at(20, 35, "after-night", false)
        } finally {
            widgetPrefs.followAppThemeAccent()
            prefs.setDebugForcedDateTime(null)
        }
    }

    @Test fun guardAlarmAlsoChecksComponentSync() {
        val appHook = WidgetGuardHooks.onGuardTick
        assertNotNull("App 没有把组件同步挂到守护闹钟上", appHook)
        val fired = java.util.concurrent.CountDownLatch(1)
        WidgetGuardHooks.onGuardTick = { fired.countDown() }
        try {
            context.sendBroadcast(
                android.content.Intent("com.x500x.cursimple.feature.widget.action.ALARM_GUARD_TICK")
                    .setClassName(context, "com.x500x.cursimple.feature.widget.WidgetAlarmGuardReceiver"),
            )
            assertTrue("守护闹钟响了却没有检查组件同步", fired.await(15, java.util.concurrent.TimeUnit.SECONDS))
        } finally {
            WidgetGuardHooks.onGuardTick = appHook
        }
    }

    @Test fun memoCanScrollPastSixtyRowsAndOpenTheLastNote() = runBlocking {
        fun allText(view: View): List<String> = when (view) {
            is TextView -> listOf(view.text.toString())
            is ViewGroup -> (0 until view.childCount).flatMap { allText(view.getChildAt(it)) }
            else -> emptyList()
        }
        val repo = com.x500x.cursimple.core.data.memo.DataStoreMemoRepository(context)
        val previous = repo.notesFlow.first()
        previous.forEach { repo.remove(it.id) }
        val monitor = instrumentation.addMonitor(MemoTodoQuickEditActivity::class.java.name, null, false)
        try {
            repeat(61) { i -> repo.upsert(MemoNote("memo-scroll-$i", title = "滚动笔记 $i", body = "第 $i 条内容", updatedAt = (61 - i).toLong())) }
            val (id, view) = bind(MemoTodoWidgetReceiver::class.java, 330, 230)
            refresh { MemoTodoWidgetReceiver.updateWidgets(context, intArrayOf(id)) }
            capture(view, 330, 230, "widget-memo-sixty-one-start.png")
            compose.waitUntil(10_000) {
                var count = 0
                instrumentation.runOnMainSync { count = view.findViewById<ListView>(WidgetR.id.memo_scroll_list).adapter?.count ?: 0 }
                count == 61
            }
            instrumentation.runOnMainSync { view.findViewById<ListView>(WidgetR.id.memo_scroll_list).setSelection(60) }
            compose.waitUntil(10_000) {
                var found = false
                instrumentation.runOnMainSync {
                    val list = view.findViewById<ListView>(WidgetR.id.memo_scroll_list)
                    list.measure(View.MeasureSpec.makeMeasureSpec(list.width, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(list.height, View.MeasureSpec.EXACTLY))
                    list.layout(list.left, list.top, list.right, list.bottom)
                    found = list.lastVisiblePosition == 60 && allText(list).any { it.contains("滚动笔记 60") }
                }
                found
            }
            capture(view, 330, 230, "widget-memo-sixty-one-end.png")
            instrumentation.runOnMainSync {
                val list = view.findViewById<ListView>(WidgetR.id.memo_scroll_list)
                val row = list.getChildAt(60 - list.firstVisiblePosition)
                row.findViewById<View>(WidgetR.id.memo_row_edit).performClick()
            }
            val activity = instrumentation.waitForMonitorWithTimeout(monitor, 10_000)
            assertNotNull("The last row must open its own note", activity)
            compose.waitUntil(10_000) { compose.onAllNodesWithText("滚动笔记 60").fetchSemanticsNodes(atLeastOneRootRequired = false).isNotEmpty() }
            instrumentation.runOnMainSync { activity!!.finish() }
        } finally {
            instrumentation.removeMonitor(monitor)
            repo.notesFlow.first().forEach { repo.remove(it.id) }
            previous.forEach { repo.upsert(it) }
        }
    }

    @Test fun memoTodosCompleteAndEditOnTheDesktop() = runBlocking {
        ComponentWidgetAvailability.update(context, emptyList())
        assertTrue(WidgetCatalog.pickerEntries(context).any { it.id == "memo" && !it.fromComponents })
        val repo = com.x500x.cursimple.core.data.memo.DataStoreMemoRepository(context)
        val previous = repo.notesFlow.first()
        val widgetHostScreen = ActivityScenario.launch(androidx.activity.ComponentActivity::class.java)
        previous.forEach { repo.remove(it.id) }
        val mainMonitor = instrumentation.addMonitor(MainActivity::class.java.name, null, false)
        try {
            repo.upsert(MemoNote("memo-widget-qa", courseTitle = "数据结构", courseKey = com.x500x.cursimple.core.kernel.model.memoCourseKey("数据结构"),
                priority = com.x500x.cursimple.core.kernel.model.MemoPriority.High, title = "第三次实验",
                body = "- [x] 整理代码\n- [ ] 整理实验报告\n- [ ] 提交附件", pinned = true))
            repo.upsert(MemoNote("memo-widget-plain", title = "准备参考资料", body = "带上实验讲义"))
            val (id, view) = bind(MemoTodoWidgetReceiver::class.java, 330, 230)
            // Collection adapters need an attached host to receive layout traversals
            // when repository observers replace their rows during desktop actions.
            widgetHostScreen.onActivity { activity ->
                activity.setContentView(view, ViewGroup.LayoutParams(
                    (330 * context.resources.displayMetrics.density).toInt(),
                    (230 * context.resources.displayMetrics.density).toInt()))
            }
            refresh { MemoTodoWidgetReceiver.updateWidgets(context, intArrayOf(id)) }
            capture(view, 330, 230, "widget-memo-todos.png")
            instrumentation.runOnMainSync {
                // Two rows fill the widget exactly; the header must say a third waits below.
                val subtitle = view.findViewById<android.widget.TextView>(WidgetR.id.memo_subtitle).text.toString()
                assertEquals(AppLocale.wrap(context).getString(WidgetR.string.widget_memo_scroll_more), subtitle)
                val list = view.findViewById<android.widget.ListView>(WidgetR.id.memo_scroll_list)
                assertTrue(list.isVerticalScrollBarEnabled && !list.isScrollbarFadingEnabled)
            }
            val (smallId, small) = bind(MemoTodoWidgetReceiver::class.java, 180, 110)
            refresh { MemoTodoWidgetReceiver.updateWidgets(context, intArrayOf(smallId)) }
            capture(small, 180, 110, "widget-memo-compact.png")
            instrumentation.runOnMainSync {
                val list = small.findViewById<android.widget.ListView>(WidgetR.id.memo_scroll_list)
                assertEquals(View.VISIBLE, list.visibility)
                assertEquals("Compact list must hold every open task", 3, list.adapter.count)
                assertTrue("Compact list must scroll to the hidden tasks", list.canScrollVertically(1))
                assertTrue(list.getChildAt(0).findViewById<View>(WidgetR.id.memo_checkbox).height >= 48 * context.resources.displayMetrics.density)
            }
            if (InstrumentationRegistry.getArguments().getString("memoLayoutOnly") == "true") return@runBlocking
            suspend fun confirmWidgetTask(cancelFirst: Boolean = false) {
                val before = repo.notesFlow.first()
                fun openConfirmation(): android.app.Activity {
                    val confirmationMonitor = instrumentation.addMonitor(MemoTodoQuickEditActivity::class.java.name, null, false)
                    val confirming = try {
                        click(view, WidgetR.id.memo_checkbox, waitMs = 0)
                        instrumentation.waitForMonitorWithTimeout(confirmationMonitor, 10_000)
                    } finally { instrumentation.removeMonitor(confirmationMonitor) }
                    assertNotNull(confirming)
                    compose.waitUntil(10_000) {
                        compose.onAllNodesWithTag("memo-complete-confirmation").fetchSemanticsNodes(atLeastOneRootRequired = false).isNotEmpty()
                    }
                    compose.onNodeWithTag("memo-quick-editor").assertDoesNotExist()
                    assertEquals(0, mainMonitor.hits)
                    return confirming!!
                }
                if (cancelFirst) {
                    val cancelled = openConfirmation()
                    assertEquals(before, repo.notesFlow.first())
                    captureActivity(cancelled, "widget-memo-completion-confirmation.png")
                    compose.onNodeWithTag("memo-complete-cancel").performClick()
                    compose.waitUntil(10_000) { cancelled.isFinishing || cancelled.isDestroyed }
                    assertEquals(before, repo.notesFlow.first())
                }
                val confirming = openConfirmation()
                assertEquals(before, repo.notesFlow.first())
                compose.onNodeWithTag("memo-complete-confirm").performClick()
                compose.waitUntil(10_000) { confirming.isFinishing || confirming.isDestroyed }
                refresh { MemoTodoWidgetReceiver.updateWidgets(context, intArrayOf(id)) }
            }
            confirmWidgetTask(cancelFirst = true)
            assertEquals("- [x] 整理代码\n- [x] 整理实验报告\n- [ ] 提交附件", repo.notesFlow.first().first { it.id == "memo-widget-qa" }.body)
            assertEquals(0, mainMonitor.hits)
            capture(view, 330, 230, "widget-memo-completed-item.png")
            val monitor = instrumentation.addMonitor(MemoTodoQuickEditActivity::class.java.name, null, false)
            click(view, WidgetR.id.memo_row_edit, waitMs = 0)
            val activity = instrumentation.waitForMonitorWithTimeout(monitor, 10_000)
            assertNotNull(activity)
            compose.waitUntil(30_000) { compose.onAllNodesWithTag("memo-quick-editor").fetchSemanticsNodes(atLeastOneRootRequired = false).isNotEmpty() }
            assertEquals(0, mainMonitor.hits)
            val decorHeight = activity!!.window.decorView.height
            val screenHeight = context.resources.displayMetrics.heightPixels
            assertTrue("Quick edit must stay in a floating window ($decorHeight of $screenHeight px)", decorHeight < screenHeight)
            captureActivity(activity!!, "widget-memo-quick-editor.png")
            // Existing notes open read-only; the header button switches to editing.
            compose.onNodeWithTag("memo-quick-edit").performClick()
            compose.onNodeWithTag("memo-quick-text").performClick()
            compose.onNodeWithTag("memo-quick-save").assertIsDisplayed()
            compose.onNodeWithTag("memo-quick-body-2").performTextReplacement("提交附件和实验截图")
            compose.onNodeWithTag("memo-quick-more").performClick()
            compose.onNodeWithText(AppLocale.wrap(context).getString(R.string.memo_quick_priority)).performScrollTo().assertIsDisplayed()
            captureActivity(activity, "widget-memo-quick-options.png")
            compose.onNodeWithTag("memo-quick-save").performClick()
            val localized = AppLocale.wrap(context)
            compose.onNodeWithText(localized.getString(R.string.memo_quick_confirm_title)).assertIsDisplayed()
            compose.onNode(hasText(localized.getString(R.string.memo_quick_cancel)) and hasAnyAncestor(isDialog())).performClick()
            assertFalse(repo.notesFlow.first().first { it.id == "memo-widget-qa" }.body.contains("实验截图"))
            compose.onNodeWithTag("memo-quick-save").performClick()
            compose.onNode(hasText(localized.getString(R.string.memo_quick_save)) and hasAnyAncestor(isDialog())).performClick()
            compose.waitUntil(10_000) { activity.isFinishing || activity.isDestroyed }
            val saved = repo.notesFlow.first().first { it.id == "memo-widget-qa" }.body
            assertTrue("Quick edit saved: $saved", saved.contains("- [ ] 提交附件和实验截图"))
            assertEquals(0, mainMonitor.hits)
            Thread.sleep(600)
            capture(view, 330, 230, "widget-memo-after-edit.png")
            val cancelMonitor = instrumentation.addMonitor(MemoTodoQuickEditActivity::class.java.name, null, false)
            click(view, WidgetR.id.memo_row_edit, waitMs = 0)
            val cancelled = instrumentation.waitForMonitorWithTimeout(cancelMonitor, 10_000)
            assertNotNull(cancelled)
            compose.waitUntil(10_000) { compose.onAllNodesWithTag("memo-quick-editor").fetchSemanticsNodes(atLeastOneRootRequired = false).isNotEmpty() }
            // Existing notes open read-only; the header button switches to editing.
            compose.onNodeWithTag("memo-quick-edit").performClick()
            compose.onNodeWithTag("memo-quick-body-1").performTextReplacement("不应保存的修改")
            compose.onNodeWithTag("memo-quick-close").performClick()
            compose.onNodeWithText(localized.getString(R.string.memo_quick_discard_title)).assertIsDisplayed()
            compose.onNodeWithText(localized.getString(R.string.memo_quick_discard)).performClick()
            compose.waitUntil(10_000) { cancelled!!.isFinishing || cancelled.isDestroyed }
            assertFalse(repo.notesFlow.first().first { it.id == "memo-widget-qa" }.body.contains("不应保存"))
            confirmWidgetTask()
            assertEquals(3, repo.notesFlow.first().first { it.id == "memo-widget-qa" }.checklist.done)
            // The remaining plain task uses note completion, not Markdown mutation.
            confirmWidgetTask()
            assertTrue(repo.notesFlow.first().first { it.id == "memo-widget-plain" }.completed)
            assertEquals(0, mainMonitor.hits)
            capture(view, 330, 230, "widget-memo-all-done.png")
            // Add from the compact widget and choose a current timetable course.
            val addMonitor = instrumentation.addMonitor(MemoTodoQuickEditActivity::class.java.name, null, false)
            click(small, WidgetR.id.memo_add_small, waitMs = 0)
            val adding = instrumentation.waitForMonitorWithTimeout(addMonitor, 10_000)
            assertNotNull(adding)
            compose.waitUntil(10_000) { compose.onAllNodesWithTag("memo-quick-editor").fetchSemanticsNodes(atLeastOneRootRequired = false).isNotEmpty() }
            compose.onNodeWithTag("memo-quick-course").performClick()
            val englishKey = com.x500x.cursimple.core.kernel.model.memoCourseKey("大学英语")
            compose.onNodeWithText("大学英语").performScrollTo().performClick()
            compose.onNodeWithTag("memo-quick-text").performTextReplacement("桌面新增待办")
            compose.onNodeWithTag("memo-quick-body").performTextReplacement("周五带上学习资料")
            compose.onNodeWithTag("memo-quick-body").assertTextContains("周五带上学习资料", substring = true)
            captureActivity(adding!!, "widget-memo-add-course.png")
            compose.onNodeWithTag("memo-quick-save").performClick()
            compose.onNode(hasText(localized.getString(R.string.memo_quick_save)) and hasAnyAncestor(isDialog())).performClick()
            compose.waitUntil(10_000) { adding.isFinishing || adding.isDestroyed }
            val created = repo.notesFlow.first().single { it.title == "桌面新增待办" }
            assertEquals(englishKey, created.courseKey)
            assertEquals("大学英语", created.courseTitle)
            assertEquals("周五带上学习资料", created.body)
            assertEquals(0, mainMonitor.hits)
            Thread.sleep(700)
            capture(view, 330, 230, "widget-memo-added.png")
            repo.remove(created.id)
            instrumentation.removeMonitor(monitor)
        } finally {
            widgetHostScreen.close()
            instrumentation.removeMonitor(mainMonitor)
            val previousIds = previous.map { it.id }.toSet()
            repo.notesFlow.first().filter { it.id !in previousIds }.forEach { repo.remove(it.id) }
            previous.forEach { repo.upsert(it) }
        }
    }

    @Test fun nextCourseHighlightsTheComingCourseAndShowsItsScrollbar() {
        val (id, view) = bind(com.x500x.cursimple.feature.widget.NextCourseGlanceWidgetReceiver::class.java, 330, 230)
        refresh { com.x500x.cursimple.feature.widget.NextCourseGlanceWidgetReceiver.updateWidgets(context, intArrayOf(id)) }
        capture(view, 330, 230, "widget-next-focus.png")
        instrumentation.runOnMainSync {
            val list = view.findViewById<android.widget.ListView>(WidgetR.id.next_course_list)
            assertTrue(list.isVerticalScrollBarEnabled && !list.isScrollbarFadingEnabled)
            assertTrue("Tuesday 10:00 leaves two courses", list.childCount >= 2)
            fun label(index: Int) = list.getChildAt(index).findViewById<android.widget.TextView>(WidgetR.id.next_course_label)
            assertNotNull("The coming course carries the live badge", label(0).background)
            assertNull("Later courses stay plain", label(1).background)
            assertTrue(list.getChildAt(0).findViewById<android.widget.TextView>(WidgetR.id.next_course_name).text.contains("程序设计"))
        }
    }

    @Test fun capsuleCompactKeepsTimeAndUrgentBadgeReadable() = runBlocking {
        val preferences = (context.applicationContext as ClassScheduleApplication).appContainer.userPreferencesRepository
        try {
            val now = LocalDateTime.of(2026, 9, 15, 11, 30)
            preferences.setDebugForcedDateTime(now)
            com.x500x.cursimple.core.kernel.time.BeijingTime.setForcedNow(now)
            val (id, view) = bind(com.x500x.cursimple.feature.widget.CourseCapsuleWidgetReceiver::class.java, 100, 80)
            refresh { com.x500x.cursimple.feature.widget.CourseCapsuleWidgetReceiver.updateWidgets(context, intArrayOf(id)) }
            compose.waitUntil(10_000) {
                var iconReady = false
                instrumentation.runOnMainSync {
                    iconReady = view.findViewById<View>(WidgetR.id.capsule_notification_icon)?.visibility == View.VISIBLE
                }
                iconReady
            }
            capture(view, 100, 80, "widget-capsule-icon-urgent.png")
            instrumentation.runOnMainSync {
                val title = view.findViewById<TextView>(WidgetR.id.capsule_text)
                val detail = view.findViewById<TextView>(WidgetR.id.capsule_detail)
                val tag = view.findViewById<TextView>(WidgetR.id.capsule_tag)
                assertEquals("程序设计", title.text.toString())
                assertTrue(detail.text.toString().startsWith("11:35"))
                assertTrue("Course time must occupy its own visible line", detail.height > 0 && detail.bottom <= view.height)
                assertEquals(AppLocale.wrap(context).getString(WidgetR.string.widget_countdown_minutes, 5), tag.text.toString())
                assertEquals(View.VISIBLE, view.findViewById<View>(WidgetR.id.capsule_notification_icon).visibility)
                assertEquals(0xFFBA1A1A.toInt(), tag.currentTextColor)
                val background = Bitmap.createBitmap(4, 4, Bitmap.Config.ARGB_8888)
                val badge = view.findViewById<View>(WidgetR.id.capsule_badge)
                val bounds = android.graphics.Rect(badge.background.bounds)
                badge.background.setBounds(0, 0, 4, 4)
                badge.background.draw(Canvas(background))
                badge.background.bounds = bounds
                assertEquals(0xFFFBE3E3.toInt(), background.getPixel(2, 2))
                background.recycle()
            }
            val later = now.withHour(12).withMinute(0)
            preferences.setDebugForcedDateTime(later)
            com.x500x.cursimple.core.kernel.time.BeijingTime.setForcedNow(later)
            refresh { com.x500x.cursimple.feature.widget.CourseCapsuleWidgetReceiver.updateWidgets(context, intArrayOf(id)) }
            capture(view, 100, 80, "widget-capsule-compact-live.png")
            instrumentation.runOnMainSync {
                val tag = view.findViewById<TextView>(WidgetR.id.capsule_tag)
                assertTrue(tag.text.contains(AppLocale.wrap(context).getString(WidgetR.string.widget_status_live)))
                assertTrue("Urgent colors must reset", tag.currentTextColor != 0xFFBA1A1A.toInt())
                assertEquals(View.GONE, view.findViewById<View>(WidgetR.id.capsule_notification_icon).visibility)
                val background = Bitmap.createBitmap(4, 4, Bitmap.Config.ARGB_8888)
                val badge = view.findViewById<View>(WidgetR.id.capsule_badge)
                val bounds = android.graphics.Rect(badge.background.bounds)
                badge.background.setBounds(0, 0, 4, 4)
                badge.background.draw(Canvas(background))
                badge.background.bounds = bounds
                val contrast = androidx.core.graphics.ColorUtils.calculateContrast(tag.currentTextColor, background.getPixel(2, 2))
                background.recycle()
                assertTrue("Live badge must remain readable: $contrast", contrast >= 4.5)
            }
        } finally {
            val normal = LocalDateTime.of(2026, 9, 15, 10, 0)
            preferences.setDebugForcedDateTime(normal)
            com.x500x.cursimple.core.kernel.time.BeijingTime.setForcedNow(normal)
        }
    }

    @Test fun componentWidgetsOnlyAppearWithComponents() {
        val pm = context.packageManager
        val provider = ComponentName(context, PendingTaskWidgetReceiver::class.java)
        ComponentWidgetAvailability.update(context, emptyList())
        assertEquals(PackageManager.COMPONENT_ENABLED_STATE_DISABLED, pm.getComponentEnabledSetting(provider))
        for (slot in 0 until com.x500x.cursimple.feature.widget.ComponentWidgetSlots.COUNT) {
            com.x500x.cursimple.feature.widget.ComponentWidgetSlots.providers(context, slot).forEach {
                assertEquals(PackageManager.COMPONENT_ENABLED_STATE_DISABLED, pm.getComponentEnabledSetting(it))
            }
        }
        assertFalse(WidgetCatalog.pickerEntries(context).any { it.fromComponents })
        assertTrue(WidgetCatalog.pickerEntries(context).any { it.id == "calendar" })
        assertFalse(WidgetCatalog.pickerEntries(context).any { it.fromComponents })
        // A declaration, not merely an enabled extension, creates a picker entry.
    }

    @Test fun emptyStatesSpeakWithMood() = runBlocking {
        val preferences = (context.applicationContext as ClassScheduleApplication).appContainer.userPreferencesRepository
        val (todayId, today) = bind(com.x500x.cursimple.feature.widget.ScheduleGlanceWidgetReceiver::class.java, 330, 200)
        val (nextId, next) = bind(com.x500x.cursimple.feature.widget.NextCourseGlanceWidgetReceiver::class.java, 330, 160)
        val (calendarId, calendar) = bind(CalendarWidgetReceiver::class.java, 330, 360)
        suspend fun shoot(suffix: String) {
            refresh { com.x500x.cursimple.feature.widget.ScheduleGlanceWidgetReceiver.updateWidgets(context, intArrayOf(todayId)) }
            refresh { com.x500x.cursimple.feature.widget.NextCourseGlanceWidgetReceiver.updateWidgets(context, intArrayOf(nextId)) }
            capture(today, 330, 200, "widget-mood-today-$suffix.png")
            capture(next, 330, 160, "widget-mood-next-$suffix.png")
        }
        preferences.setDebugForcedDateTime(LocalDateTime.of(2026, 9, 19, 10, 0))
        shoot("weekend")
        preferences.setHolidayCalendarBuiltInEnabled(true)
        preferences.setDebugForcedDateTime(LocalDateTime.of(2026, 10, 2, 10, 0))
        shoot("national")
        preferences.setHolidayCalendarBuiltInEnabled(false)
        preferences.setAppTimeZoneId("Asia/Shanghai")
        preferences.setDebugForcedDateTime(LocalDateTime.of(2027, 1, 6, 10, 0))
        refresh { CalendarWidgetReceiver.updateWidgets(context, intArrayOf(calendarId)) }
        capture(calendar, 330, 360, "widget-mood-calendar-empty-week.png")
    }

    @Test fun dayWidgetListsEventsAmongCoursesUntilTurnedOff() = runBlocking {
        val container = (context.applicationContext as ClassScheduleApplication).appContainer
        val widgetPreferences = container.widgetPreferencesRepository
        val events = container.scheduleEventRepository
        // Seeded Tuesday 10:00 has 线性代数 at 08:00 and two classes from 11:35.
        val fixtures = listOf(
            ScheduleEvent("qa-w-day-live", "社团例会", "2026-09-15", "09:45", "10:30", location = "学生活动中心"),
            ScheduleEvent("qa-w-day-weekly", "实验室周会", "2026-09-08", "12:30", "13:00", note = "带上周报\n第二行不显示", repeatWeekly = true),
            ScheduleEvent("qa-w-day-night", "夜跑", "2026-09-15", "21:00", "21:30"),
            ScheduleEvent("qa-w-day-other", "别的日子", "2026-09-17", "09:00", "10:00"),
        )
        fixtures.forEach { events.upsert(it) }
        val provider = com.x500x.cursimple.feature.widget.ScheduleGlanceWidgetReceiver::class.java
        val (id, view) = bind(provider, 330, 460)
        val (smallId, small) = bind(provider, 180, 110)
        fun titles(): List<String> {
            val found = mutableListOf<String>()
            instrumentation.runOnMainSync {
                val list = view.findViewById<ListView>(WidgetR.id.widget_course_list)
                for (i in 0 until list.childCount) {
                    found += list.getChildAt(i).findViewById<TextView>(WidgetR.id.course_title).text.toString()
                }
            }
            return found
        }
        suspend fun shoot(suffix: String, expectedTitles: List<String>) {
            refresh { com.x500x.cursimple.feature.widget.ScheduleGlanceWidgetReceiver.updateWidgets(context, intArrayOf(id, smallId)) }
            val density = context.resources.displayMetrics.density
            val width = (330 * density).toInt()
            val height = (460 * density).toInt()
            val deadline = android.os.SystemClock.uptimeMillis() + 8_000
            do {
                instrumentation.runOnMainSync {
                    view.measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
                        View.MeasureSpec.makeMeasureSpec(height, View.MeasureSpec.EXACTLY))
                    view.layout(0, 0, width, height)
                }
                if (titles() == expectedTitles) break
                Thread.sleep(100)
            } while (android.os.SystemClock.uptimeMillis() < deadline)
            assertEquals(suffix, expectedTitles, titles())
            capture(view, 330, 460, "widget-day-events-$suffix.png")
            capture(small, 180, 110, "widget-day-events-$suffix-small.png")
        }
        try {
            widgetPreferences.setWidgetShowEvents(true)
            shoot("on", listOf("线性代数", "社团例会", "程序设计", "物理实验", "实验室周会", "夜跑"))
            instrumentation.runOnMainSync {
                val list = view.findViewById<ListView>(WidgetR.id.widget_course_list)
                val live = list.getChildAt(1)
                assertEquals(View.VISIBLE, live.findViewById<View>(WidgetR.id.course_badge).visibility)
                assertEquals("学生活动中心", live.findViewById<TextView>(WidgetR.id.course_subtitle).text.toString())
                assertEquals("带上周报", list.getChildAt(4).findViewById<TextView>(WidgetR.id.course_subtitle).text.toString())
                // No place and no note: the line collapses instead of leaving a gap.
                assertEquals(View.GONE, list.getChildAt(5).findViewById<View>(WidgetR.id.course_subtitle).visibility)
            }
            widgetPreferences.setWidgetShowEvents(false)
            shoot("off", listOf("线性代数", "程序设计", "物理实验"))
            // A day with nothing but an event keeps the list instead of the empty state.
            widgetPreferences.setWidgetShowEvents(true)
            container.manualCourseRepository.replaceAll(emptyList())
            assertTrue(container.manualCourseRepository.manualCoursesFlow.first().isEmpty())
            shoot("events-only", listOf("社团例会", "实验室周会", "夜跑"))
            fixtures.forEach { events.remove(it.id) }
            shoot("empty", emptyList())
            fun openedDate(): String? {
                val monitor = instrumentation.addMonitor(MainActivity::class.java.name, null, false)
                click(view, WidgetR.id.widget_root, waitMs = 0)
                val activity = instrumentation.waitForMonitorWithTimeout(monitor, 10_000)
                instrumentation.removeMonitor(monitor)
                assertNotNull("点小组件没有打开应用", activity)
                return activity!!.intent.getStringExtra(WidgetDeepLinks.EXTRA_OPEN_SCHEDULE_DATE).also { activity.finishAndWait() }
            }
            // Today keeps the plain launch; a paged-to day opens on that date.
            assertEquals(null, openedDate())
            click(view, WidgetR.id.widget_next)
            assertEquals("2026-09-16", openedDate())
            click(view, WidgetR.id.widget_reset)
            assertEquals(null, openedDate())
        } finally {
            fixtures.forEach { events.remove(it.id) }
            widgetPreferences.setWidgetShowEvents(true)
            seed()
        }
    }

    @Test fun captureReleaseWidgets() = runBlocking {
        Thread.sleep(2000)
        val reminderRepo = (context.applicationContext as ClassScheduleApplication).appContainer.reminderRepository
        fun rule(id: String, day: Int, from: Int, to: Int) = com.x500x.cursimple.core.reminder.model.ReminderRule(
            ruleId = id, pluginId = "qa", scopeType = com.x500x.cursimple.core.reminder.model.ReminderScopeType.FirstCourseOfPeriod,
            displayName = "课程提醒", advanceMinutes = 10,
            firstCourseCandidate = com.x500x.cursimple.core.reminder.model.FirstCourseCandidateScope(
                daysOfWeek = listOf(day), nodeRange = com.x500x.cursimple.core.reminder.model.ReminderNodeRange(from, to)),
            actions = listOf(com.x500x.cursimple.core.reminder.model.ReminderAction(
                type = com.x500x.cursimple.core.reminder.model.ReminderActionType.RemindFirstCandidate)),
            createdAt = "2026-09-15T00:00:00Z", updatedAt = "2026-09-15T00:00:00Z")
        try {
            reminderRepo.saveReminderRule(rule("release-widget-1", 2, 5, 7))
            reminderRepo.saveReminderRule(rule("release-widget-2", 3, 3, 4))
            // Sizes are the smallest at which each widget shows complete rows.
            val (nextId, next) = bind(com.x500x.cursimple.feature.widget.NextCourseGlanceWidgetReceiver::class.java, 330, 150)
            refresh { com.x500x.cursimple.feature.widget.NextCourseGlanceWidgetReceiver.updateWidgets(context, intArrayOf(nextId)) }
            capture(next, 330, 150, "release-widget-next.png")
            val (remindId, remind) = bind(com.x500x.cursimple.feature.widget.ReminderGlanceWidgetReceiver::class.java, 330, 130)
            refresh { com.x500x.cursimple.feature.widget.ReminderGlanceWidgetReceiver.updateWidgets(context, intArrayOf(remindId)) }
            capture(remind, 330, 130, "release-widget-reminder.png")
        } finally {
            reminderRepo.getReminderRules().filter { it.ruleId.startsWith("release-widget-") }.forEach { reminderRepo.removeReminderRule(it.ruleId) }
        }
    }

    @Test fun captureSiteWidgets() = runBlocking {
        val language = InstrumentationRegistry.getArguments().getString("widgetQaLanguage") ?: "zh-CN"
        fun value(chinese: String, traditional: String, english: String) = when (language) {
            "zh-TW" -> traditional
            "en" -> english
            else -> chinese
        }
        val container = (context.applicationContext as ClassScheduleApplication).appContainer
        val names = listOf(
            Triple("高等数学", "高等數學", "Calculus"),
            Triple("线性代数", "線性代數", "Linear algebra"),
            Triple("数据结构", "資料結構", "Data structures"),
            Triple("大学物理", "大學物理", "Physics"),
            Triple("程序设计", "程式設計", "Programming"),
        )
        container.manualCourseRepository.replaceAll((1..5).flatMap { day ->
            listOf(1, 3, 5).map { period ->
                val (chinese, traditional, english) = names[(day + period) % names.size]
                CourseItem(
                    id = "site-$day-$period", title = value(chinese, traditional, english),
                    teacher = value("林老师", "林老師", "Prof. Lin"), location = "B20$day",
                    weeks = (1..16).toList(), time = CourseTimeSlot(day, period, period + 1),
                )
            }
        })
        val (todayId, today) = bind(com.x500x.cursimple.feature.widget.ScheduleGlanceWidgetReceiver::class.java, 330, 200)
        refresh { com.x500x.cursimple.feature.widget.ScheduleGlanceWidgetReceiver.updateWidgets(context, intArrayOf(todayId)) }
        capture(today, 330, 200, "site-$language-widget-today.png")
        val (calendarId, calendar) = bind(CalendarWidgetReceiver::class.java, 330, 490)
        refresh { CalendarWidgetReceiver.updateWidgets(context, intArrayOf(calendarId)) }
        capture(calendar, 330, 490, "site-$language-widget-calendar.png")
    }

    @Test fun everyWidgetRendersAcrossSizesAndEmptyStates() = runBlocking {
        Thread.sleep(4000)
        val widgetHostScreen = ActivityScenario.launch(androidx.activity.ComponentActivity::class.java)
        val app = context.applicationContext as ClassScheduleApplication
        val preferences = app.appContainer.userPreferencesRepository
        val widgetPreferences = app.appContainer.widgetPreferencesRepository
        val notes = app.appContainer.memoRepository
        val oldNotes = notes.notesFlow.first()
        oldNotes.forEach { notes.remove(it.id) }
        notes.upsert(MemoNote("matrix-note", courseTitle = "程序设计与数据结构", title = "实验材料与复习清单",
            body = "- [ ] 整理带有较长标题的实验报告并补充代码说明\n- [ ] Review algorithm notes and submit supporting files\n- [x] 完成预习", pinned = true))
        val reminderRepo = app.appContainer.reminderRepository
        val oldRules = reminderRepo.getReminderRules()
        reminderRepo.saveReminderRule(com.x500x.cursimple.core.reminder.model.ReminderRule(
            ruleId = "widget-matrix", pluginId = "qa", scopeType = com.x500x.cursimple.core.reminder.model.ReminderScopeType.FirstCourseOfPeriod,
            displayName = "课程提醒", advanceMinutes = 15,
            firstCourseCandidate = com.x500x.cursimple.core.reminder.model.FirstCourseCandidateScope(
                daysOfWeek = listOf(2), nodeRange = com.x500x.cursimple.core.reminder.model.ReminderNodeRange(5, 7)),
            actions = listOf(com.x500x.cursimple.core.reminder.model.ReminderAction(
                type = com.x500x.cursimple.core.reminder.model.ReminderActionType.RemindFirstCandidate)),
            createdAt = "2026-09-15T00:00:00Z", updatedAt = "2026-09-15T00:00:00Z"))
        val issues = mutableListOf<String>()
        val profile = InstrumentationRegistry.getArguments().getString("widgetQaProfile", "default")
            .replace(Regex("[^A-Za-z0-9_-]"), "_")
        val summary = org.json.JSONArray()
        val dimensions = mapOf(
            "capsule" to listOf(100 to 80, 180 to 80, 330 to 80),
            "today" to listOf(180 to 110, 330 to 230, 420 to 280),
            "next" to listOf(180 to 110, 330 to 180, 420 to 240),
            "reminder" to listOf(180 to 110, 330 to 200, 420 to 260),
            "calendar" to listOf(180 to 140, 330 to 360, 330 to 600),
            "memo" to listOf(180 to 110, 330 to 148, 330 to 230),
        )
        suspend fun update(kind: String, id: Int) {
            when (kind) {
                "capsule" -> com.x500x.cursimple.feature.widget.CourseCapsuleWidgetReceiver.updateWidgets(context, intArrayOf(id))
                "today" -> com.x500x.cursimple.feature.widget.ScheduleGlanceWidgetReceiver.updateWidgets(context, intArrayOf(id))
                "next" -> com.x500x.cursimple.feature.widget.NextCourseGlanceWidgetReceiver.updateWidgets(context, intArrayOf(id))
                "reminder" -> com.x500x.cursimple.feature.widget.ReminderGlanceWidgetReceiver.updateWidgets(context, intArrayOf(id))
                "calendar" -> CalendarWidgetReceiver.updateWidgets(context, intArrayOf(id))
                "memo" -> MemoTodoWidgetReceiver.updateWidgets(context, intArrayOf(id))
            }
        }
        fun checkLayout(view: AppWidgetHostView, name: String, strictList: Boolean) {
            var textCount = 0
            instrumentation.runOnMainSync {
                fun inspect(node: View) {
                    if (node.visibility != View.VISIBLE) return
                    if (node is TextView && node.text.isNotEmpty() && node.width > 0 && node.height > 0) {
                        textCount++
                        if (node.id == WidgetR.id.capsule_tag) {
                            val background = Bitmap.createBitmap(4, 4, Bitmap.Config.ARGB_8888)
                            val badge = view.findViewById<View>(WidgetR.id.capsule_badge).background
                            val bounds = android.graphics.Rect(badge.bounds)
                            badge.setBounds(0, 0, 4, 4)
                            badge.draw(Canvas(background))
                            badge.bounds = bounds
                            val contrast = androidx.core.graphics.ColorUtils.calculateContrast(node.currentTextColor, background.getPixel(2, 2))
                            background.recycle()
                            if (contrast < 4.5) issues += "$name: unreadable capsule badge contrast=$contrast"
                        }
                        val layout = node.layout
                        val lines = minOf(layout?.lineCount ?: 0, node.maxLines)
                        if (node.id == WidgetR.id.widget_title && lines > 0 && layout!!.getEllipsisCount(0) > 0) {
                            issues += "$name: date header truncated (${node.text})"
                        }
                        if (layout != null && lines > 0 && layout.getLineBottom(lines - 1) > node.height - node.totalPaddingTop - node.totalPaddingBottom + 2) {
                            issues += "$name: clipped text ${node.resources.getResourceEntryName(node.id)} (${node.text.take(24)}) height=${node.height} padding=${node.totalPaddingTop + node.totalPaddingBottom} line=${layout.getLineBottom(lines - 1)}"
                        }
                    }
                    if (strictList && node is ListView && node.childCount > 0) {
                        val child = node.getChildAt(node.childCount - 1)
                        // Service adapters wrap rows and include their external bottom margin.
                        // Check the visible card, excluding that blank trailing spacing.
                        fun cardBottom(view: View, top: Int): Int? {
                            if (view.id == WidgetR.id.reminder_row_root) return top + view.height
                            if (view is ViewGroup) for (i in 0 until view.childCount) {
                                val nested = view.getChildAt(i)
                                cardBottom(nested, top + nested.top)?.let { return it }
                            }
                            return null
                        }
                        val bottom = cardBottom(child, child.top) ?: child.bottom
                        if (bottom > node.height + 2) {
                            issues += "$name: partial final row (card=$bottom, wrapper=${child.bottom}, viewport=${node.height})"
                        }
                    }
                    if (node is ViewGroup) for (i in 0 until node.childCount) inspect(node.getChildAt(i))
                }
                inspect(view)
            }
            assertTrue("Widget has no rendered text: $name", textCount > 0)
            summary.put(org.json.JSONObject().put("name", name).put("textViews", textCount))
        }
        try {
            for (entry in WidgetCatalog.entries(context).filterNot { it.fromComponents }) {
                for ((index, size) in dimensions.getValue(entry.id).withIndex()) {
                    val (width, height) = size
                    val (id, view) = bind(Class.forName(entry.provider.className), width, height)
                    widgetHostScreen.onActivity { activity ->
                        val density = context.resources.displayMetrics.density
                        activity.setContentView(view, ViewGroup.LayoutParams(
                            (width * density).toInt(), (height * density).toInt()))
                    }
                    refresh { update(entry.id, id) }
                    val name = "matrix-$profile-${entry.id}-$width-$height"
                    capture(view, width, height, "$name.png")
                    // Memo rows scroll on every supported API; a peeking final row is intended.
                    checkLayout(view, name, entry.id == "reminder")
                    if (entry.id == "reminder") instrumentation.runOnMainSync {
                        assertTrue("Reminder fixture did not produce rows", view.findViewById<ListView>(WidgetR.id.reminder_list).adapter?.count?.let { it > 0 } == true)
                    }
                    if (entry.id == "calendar") {
                        click(view, WidgetR.id.calendar_mode)
                        capture(view, width, height, "$name-month.png")
                        checkLayout(view, "$name-month", false)
                    }
                    if (index == dimensions.getValue(entry.id).lastIndex) {
                        if (entry.id == "memo") notes.remove("matrix-note")
                        if (entry.id == "reminder") reminderRepo.removeReminderRule("widget-matrix")
                        if (entry.id in setOf("today", "next", "calendar")) {
                            app.appContainer.manualCourseRepository.replaceAll(emptyList())
                            app.appContainer.scheduleEventRepository.remove("qa-w-event-1")
                            app.appContainer.scheduleEventRepository.remove("qa-w-event-2")
                        }
                        refresh { update(entry.id, id) }
                        capture(view, width, height, "$name-empty.png")
                        checkLayout(view, "$name-empty", false)
                        if (entry.id in setOf("today", "next", "calendar")) seed()
                    }
                }
            }
            File(context.filesDir, "matrix-$profile.json").writeText(summary.toString(2))
            File(context.filesDir, "matrix-$profile-issues.txt").writeText(issues.joinToString("\n"))
            assertTrue(issues.joinToString("\n"), issues.isEmpty())
        } finally {
            widgetHostScreen.close()
            notes.remove("matrix-note")
            oldNotes.forEach { notes.upsert(it) }
            reminderRepo.removeReminderRule("widget-matrix")
            oldRules.forEach { reminderRepo.saveReminderRule(it) }
            widgetPreferences.followAppThemeAccent()
        }
    }

    @Test fun overdueEventsExpireLocallyAndCanBeRestored() = runBlocking {
        val container = (context.applicationContext as ClassScheduleApplication).appContainer
        container.userPreferencesRepository.setDebugForcedDateTime(null)
        com.x500x.cursimple.core.kernel.time.BeijingTime.setForcedNow(null)
        val manager = container.pluginManager
        val zip = File(context.filesDir, "qa-component.zip")
        assumeTrue(zip.isFile)
        val installed = manager.installPackage(zip.readBytes(), com.x500x.cursimple.core.plugin.install.PluginInstallSource.Local)
        assertTrue(installed.toString(), installed is com.x500x.cursimple.core.plugin.install.PluginInstallResult.Success)
        val record = (installed as com.x500x.cursimple.core.plugin.install.PluginInstallResult.Success).record
        container.userPreferencesRepository.setPluginEnabled(record.installKey, true)
        val due = System.currentTimeMillis() + 8_000L
        val store = com.x500x.cursimple.feature.plugin.extension.ExtensionStore.get(context)
        try {
            store.update(record.pluginId) { it.copy(
                loginState = com.x500x.cursimple.feature.plugin.extension.ExtensionLoginState.Expired,
                host = it.host.copy(ignoreOverdue = true, dueReminderHours = 0, addToSchedule = true,
                    schedule = it.host.schedule.copy(includeCompleted = true)),
                items = listOf(
                    com.x500x.cursimple.feature.plugin.extension.ExtensionFeedItem("qa-pending", "homework", "Report", kind = "task", dueAt = due),
                    com.x500x.cursimple.feature.plugin.extension.ExtensionFeedItem("qa-complete", "exam", "Exam", kind = "task", dueAt = due, done = true),
                )) }
            kotlinx.coroutines.withTimeout(7_000) { container.scheduleEventRepository.eventsFlow.first { events -> events.count { it.source?.componentId == record.pluginId } == 2 } }
            kotlinx.coroutines.withTimeout(15_000) { container.scheduleEventRepository.eventsFlow.first { events -> events.none { it.source?.componentId == record.pluginId } } }
            assertEquals(2, store.get(record.pluginId).items.size)
            container.extensionCoordinator.setItemIgnored(record, "qa-pending", false)
            kotlinx.coroutines.withTimeout(5_000) { container.scheduleEventRepository.eventsFlow.first { events -> events.count { it.source?.componentId == record.pluginId } == 1 } }
        } finally { manager.removePlugin(record.installKey) }
        Unit
    }

    @Test fun componentOwnedWidgetsInstallRenderNavigateAndDisappear() = runBlocking {
        val app = context.applicationContext as ClassScheduleApplication
        val manager = app.appContainer.pluginManager
        val zip = File(context.filesDir, "qa-component.zip")
        assumeTrue("Push a component ZIP to files/qa-component.zip", zip.isFile)
        val installed = manager.installPackage(zip.readBytes(), com.x500x.cursimple.core.plugin.install.PluginInstallSource.Local)
        assertTrue(installed.toString(), installed is com.x500x.cursimple.core.plugin.install.PluginInstallResult.Success)
        val record = (installed as com.x500x.cursimple.core.plugin.install.PluginInstallResult.Success).record
        app.appContainer.userPreferencesRepository.setPluginEnabled(record.installKey, true)
        val widgets = manager.loadExtensionPackage(record).first.extension!!.widgets
        assertTrue(widgets.isNotEmpty())
        val store = com.x500x.cursimple.feature.plugin.extension.ExtensionStore.get(context)
        store.update(record.pluginId) { it.copy(
            loginState = com.x500x.cursimple.feature.plugin.extension.ExtensionLoginState.Expired,
            notificationTargets = listOf(com.x500x.cursimple.core.data.notification.NotificationTarget("qa-target", "学习群")),
            items = listOf(
                com.x500x.cursimple.feature.plugin.extension.ExtensionFeedItem("widget-task-1", "homework", "整理实验报告", course = "程序设计", dueAt = com.x500x.cursimple.core.kernel.time.BeijingTime.nowMillis(com.x500x.cursimple.core.kernel.time.BeijingTime.zone) + 3_600_000),
                com.x500x.cursimple.feature.plugin.extension.ExtensionFeedItem("widget-task-2", "exam", "章节测验", course = "高等数学"),
                com.x500x.cursimple.feature.plugin.extension.ExtensionFeedItem("widget-read", "announcement", "已读公告", done = true),
            )) }
        try {
            awaitWidgetCondition { com.x500x.cursimple.core.data.widget.ComponentWidgetRegistry.read(context).any { it.componentId == record.pluginId } }
            val entry = WidgetCatalog.pickerEntries(context).first { it.componentWidgetKey == "${record.pluginId}/${widgets.first().id}" }
            assertEquals(widgets.first().title, entry.title)
            val slotProvider = Class.forName(entry.provider.className)
            awaitProvider(slotProvider)
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.VANILLA_ICE_CREAM) {
                // The system picker shows the owner's render, not a host placeholder.
                val widgetManager = AppWidgetManager.getInstance(context)
                awaitWidgetCondition(30_000) {
                    widgetManager.getWidgetPreview(entry.provider, null, android.appwidget.AppWidgetProviderInfo.WIDGET_CATEGORY_HOME_SCREEN) != null
                }
                val preview = requireNotNull(widgetManager.getWidgetPreview(entry.provider, null, android.appwidget.AppWidgetProviderInfo.WIDGET_CATEGORY_HOME_SCREEN))
                instrumentation.runOnMainSync {
                    val density = context.resources.displayMetrics.density
                    val w = (330 * density).toInt(); val h = (148 * density).toInt()
                    val view = preview.apply(context, android.widget.FrameLayout(context))
                    view.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY))
                    view.layout(0, 0, w, h)
                    val image = view.findViewById<android.widget.ImageView>(WidgetR.id.component_widget_image)
                    assertNotNull("System preview carries no owner render", (image.drawable as? android.graphics.drawable.BitmapDrawable)?.bitmap)
                    saveBitmap(Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).also { view.draw(android.graphics.Canvas(it)) }, "widget-system-preview.png")
                }
            }
            var last: AppWidgetHostView? = null
            val profile = InstrumentationRegistry.getArguments().getString("widgetQaProfile", "default").replace(Regex("[^A-Za-z0-9_-]"), "_")
            for ((width, height) in listOf(180 to 110, 330 to 148, 330 to 230)) {
                // A slot placement binds to its owner without a chooser.
                val (id, view) = bind(slotProvider, width, height)
                refresh { com.x500x.cursimple.feature.widget.ComponentWidgetReceiver.updateWidgets(context, intArrayOf(id)) }
                assertEquals(entry.componentWidgetKey, com.x500x.cursimple.core.data.widget.ComponentWidgetBindings.get(context, id))
                capture(view, width, height, "widget-owned-$profile-$width-$height.png")
                instrumentation.runOnMainSync {
                    assertEquals(View.GONE, view.findViewById<View>(WidgetR.id.component_widget_error).visibility)
                    val drawable = view.findViewById<android.widget.ImageView>(WidgetR.id.component_widget_image).drawable
                    assertNotNull("Owned HTML produced no image", drawable)
                    val pixels = (drawable as android.graphics.drawable.BitmapDrawable).bitmap
                    val colors = mutableSetOf<Int>()
                    for (x in 0 until pixels.width step 8) for (y in 0 until pixels.height step 8) colors += pixels.getPixel(x, y)
                    assertTrue("Owned widget image is blank", colors.size > 8 && colors.any { android.graphics.Color.alpha(it) > 0 })
                }
                last = view
            }
            ActivityScenario.launch(MainActivity::class.java).use { scenario ->
                scenario.onActivity { activity -> activity.setContent {
                    com.x500x.cursimple.app.theme.ClassScheduleTheme(themeMode = ThemeMode.Light) {
                        WidgetPickerSheet(onDismiss = {}, onShowMessage = {})
                    }
                } }
                val tag = "widget-preview-${entry.componentWidgetKey}"
                compose.waitUntil(20_000) { compose.onAllNodesWithTag(tag, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty() }
                compose.onNodeWithTag(tag, useUnmergedTree = true).performScrollTo().assertIsDisplayed()
                saveBitmap(compose.onNodeWithTag(tag, useUnmergedTree = true).captureToImage().asAndroidBitmap(), "widget-picker-$profile.png")
            }
            val monitor = instrumentation.addMonitor(MainActivity::class.java.name, null, false)
            instrumentation.runOnMainSync {
                val regions = requireNotNull(last).findViewById<ViewGroup>(WidgetR.id.component_widget_hits)
                assertTrue("Component supplied no clickable regions", regions.childCount > 0)
                regions.getChildAt(0).findViewById<View>(WidgetR.id.component_widget_hit_target).performClick()
            }
            val activity = instrumentation.waitForMonitorWithTimeout(monitor, 10_000)
            assertNotNull(activity)
            assertEquals(record.pluginId, activity!!.intent.getStringExtra(WidgetDeepLinks.EXTRA_OPEN_COMPONENT_PAGE))
            activity.finishAndWait()
        } finally {
            manager.removePlugin(record.installKey)
            awaitWidgetCondition { WidgetCatalog.pickerEntries(context).none { it.componentWidgetKey?.startsWith(record.pluginId + "/") == true } }
            assertTrue("Uninstalled component widget remained in picker", WidgetCatalog.pickerEntries(context).none { it.componentWidgetKey?.startsWith(record.pluginId + "/") == true })
        }
    }

    @Test fun independentWidgetsKeepTheirOwnersAcrossDisableUpdateAndRemoval() = runBlocking {
        val container = (context.applicationContext as ClassScheduleApplication).appContainer
        val registry = com.x500x.cursimple.core.data.widget.ComponentWidgetRegistry
        val bindings = com.x500x.cursimple.core.data.widget.ComponentWidgetBindings
        val manager = container.pluginManager
        val installed = mutableListOf<com.x500x.cursimple.core.plugin.install.InstalledPluginRecord>()
        suspend fun install(id: String, color: String, hasWidget: Boolean = true, version: Int = 1) {
            val result = manager.installPackage(widgetFixture(id, color, hasWidget, version),
                com.x500x.cursimple.core.plugin.install.PluginInstallSource.Local)
            assertTrue(result.toString(), result is com.x500x.cursimple.core.plugin.install.PluginInstallResult.Success)
            val record = (result as com.x500x.cursimple.core.plugin.install.PluginInstallResult.Success).record
            installed.removeAll { it.pluginId == id }
            installed += record
            container.userPreferencesRepository.setPluginEnabled(record.installKey, true)
        }
        try {
            install("qa.no-widget", "#ff0000", hasWidget = false)
            install("qa.board", "#b82b8a")
            install("qa.weather", "#0b7357")
            awaitWidgetCondition { registry.read(context).size == 2 }
            assertEquals(setOf("qa.board", "qa.weather"), registry.read(context).map { it.componentId }.toSet())
            assertFalse(WidgetCatalog.pickerEntries(context).any { it.componentWidgetKey?.startsWith("qa.no-widget/") == true })
            // Each declared widget is its own launcher entry.
            val owned = WidgetCatalog.pickerEntries(context).filter { it.componentWidgetKey != null }
            assertEquals(2, owned.map { it.provider }.toSet().size)
            val boardProvider = Class.forName(owned.first { it.componentWidgetKey == "qa.board/surface" }.provider.className)
            awaitProvider(boardProvider)
            val (id, view) = bind(boardProvider, 330, 148)
            fun assertColor(hex: String) = instrumentation.runOnMainSync {
                assertEquals(View.GONE, view.findViewById<View>(WidgetR.id.component_widget_error).visibility)
                val bitmap = (view.findViewById<android.widget.ImageView>(WidgetR.id.component_widget_image).drawable as android.graphics.drawable.BitmapDrawable).bitmap
                assertEquals("Pixels came from the wrong owner", android.graphics.Color.parseColor(hex), bitmap.getPixel(bitmap.width / 2, bitmap.height / 2))
            }
            bindings.set(context, id, "qa.board/surface")
            refresh { com.x500x.cursimple.feature.widget.ComponentWidgetReceiver.updateWidgets(context, intArrayOf(id)) }
            assertColor("#b82b8a")
            capture(view, 330, 148, "widget-independent-board.png")
            val board = installed.first { it.pluginId == "qa.board" }
            val pm = context.packageManager
            val boardSlot = ComponentName(context, boardProvider)
            // Disabling the owner frees its slot, so the system drops its placements and picker entry.
            container.userPreferencesRepository.setPluginEnabled(board.installKey, false)
            awaitWidgetCondition { registry.read(context).none { it.componentId == "qa.board" } }
            awaitWidgetCondition { pm.getComponentEnabledSetting(boardSlot) == PackageManager.COMPONENT_ENABLED_STATE_DISABLED }
            awaitWidgetCondition { AppWidgetManager.getInstance(context).getAppWidgetInfo(id) == null }
            assertFalse(WidgetCatalog.pickerEntries(context).any { it.componentWidgetKey == "qa.board/surface" })
            // Re-enabling reclaims the same slot.
            container.userPreferencesRepository.setPluginEnabled(board.installKey, true)
            awaitWidgetCondition { WidgetCatalog.pickerEntries(context).any { it.componentWidgetKey == "qa.board/surface" && it.provider == boardSlot } }
            val weatherProvider = Class.forName(WidgetCatalog.pickerEntries(context).first { it.componentWidgetKey == "qa.weather/surface" }.provider.className)
            val (weatherId, weatherView) = bind(weatherProvider, 330, 148)
            refresh { com.x500x.cursimple.feature.widget.ComponentWidgetReceiver.updateWidgets(context, intArrayOf(weatherId)) }
            assertEquals("qa.weather/surface", bindings.get(context, weatherId))
            fun assertWeather(hex: String) = instrumentation.runOnMainSync {
                val bitmap = (weatherView.findViewById<android.widget.ImageView>(WidgetR.id.component_widget_image).drawable as android.graphics.drawable.BitmapDrawable).bitmap
                assertEquals("Pixels came from the wrong owner", android.graphics.Color.parseColor(hex), bitmap.getPixel(bitmap.width / 2, bitmap.height / 2))
            }
            assertWeather("#0b7357")
            capture(weatherView, 330, 148, "widget-independent-weather.png")
            install("qa.weather", "#152aba", version = 2)
            awaitWidgetCondition { registry.read(context).any { it.componentId == "qa.weather" && it.revision == installed.last().packageRevision } }
            refresh { com.x500x.cursimple.feature.widget.ComponentWidgetReceiver.updateWidgets(context, intArrayOf(weatherId)) }
            assertWeather("#152aba")
            install("qa.weather", "#152aba", hasWidget = false, version = 3)
            awaitWidgetCondition { registry.read(context).none { it.componentId == "qa.weather" } }
            awaitWidgetCondition { AppWidgetManager.getInstance(context).getAppWidgetInfo(weatherId) == null }
        } finally {
            installed.forEach { manager.removePlugin(it.installKey) }
            awaitWidgetCondition { registry.read(context).isEmpty() }
        }
    }

    private fun awaitWidgetCondition(timeoutMillis: Long = 10_000, condition: () -> Boolean) {
        val until = android.os.SystemClock.uptimeMillis() + timeoutMillis
        while (!condition() && android.os.SystemClock.uptimeMillis() < until) Thread.sleep(100)
        assertTrue("Widget lifecycle did not settle", condition())
    }

    private fun widgetFixture(id: String, color: String, hasWidget: Boolean, version: Int): ByteArray {
        val widgets = if (hasWidget) """{"id":"surface","title":"$id dashboard","entry":"ui/widget.html"}""" else ""
        val files = linkedMapOf("manifest.json" to """{
            "id":"$id","name":"$id","version":"1.0.$version","versionCode":$version,
            "apiVersion":9,"kind":"extension","entry":"main.js","allowedHosts":["example.invalid"],
            "extension":{"loginUrl":"https://example.invalid/","runUrl":"https://example.invalid/","widgets":[$widgets],"feedTypes":[{"id":"task","label":"Task","kind":"task"}]}}
        """.trimIndent(), "main.js" to "export async function sync() { return {}; }")
        if (hasWidget) files["ui/widget.html"] = """<!doctype html><html><head>
            <meta name="viewport" content="width=device-width, initial-scale=1">
            <style>html,body{margin:0;width:100%;height:100%;background:$color;color:white;font:20px sans-serif}</style>
            </head><body>$id owns this view<script>
            CurSimpleWidget.ready([{x:0,y:0,width:CurSimpleWidget.state.context.width,height:CurSimpleWidget.state.context.height,action:'settings'}]);
            </script></body></html>""".trimIndent()
        val sums = org.json.JSONObject()
        files.forEach { (path, content) -> sums.put(path, java.security.MessageDigest.getInstance("SHA-256").digest(content.toByteArray()).joinToString("") { "%02x".format(it) }) }
        files["checksums.json"] = org.json.JSONObject().put("algorithm", "SHA-256").put("files", sums).toString()
        val output = java.io.ByteArrayOutputStream()
        java.util.zip.ZipOutputStream(output).use { zip -> files.forEach { (path, content) ->
            zip.putNextEntry(java.util.zip.ZipEntry(path)); zip.write(content.toByteArray()); zip.closeEntry()
        } }
        return output.toByteArray()
    }

    private fun bind(provider: Class<*>, widthDp: Int, heightDp: Int): Pair<Int, AppWidgetHostView> {
        val manager = AppWidgetManager.getInstance(context)
        val id = host.allocateAppWidgetId()
        boundIds += id
        val options = Bundle().apply {
            putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, widthDp)
            putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH, widthDp)
            putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, heightDp)
            putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, heightDp)
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) {
                putParcelableArrayList(AppWidgetManager.OPTION_APPWIDGET_SIZES,
                    arrayListOf(android.util.SizeF(widthDp.toFloat(), heightDp.toFloat())))
            }
        }
        check(manager.bindAppWidgetIdIfAllowed(id, ComponentName(context, provider), options)) {
            "绑定失败：先执行 adb shell appwidget grantbind --package ${context.packageName}"
        }
        lateinit var view: AppWidgetHostView
        instrumentation.runOnMainSync {
            view = host.createView(context, id, manager.getAppWidgetInfo(id))
            // The dimensions above describe widget content, as launcher options do.
            // Exclude host padding and avoid a second options update during binding.
            view.setPadding(0, 0, 0, 0)
        }
        return id to view
    }

    private fun awaitProvider(provider: Class<*>) {
        val manager = AppWidgetManager.getInstance(context)
        val component = ComponentName(context, provider)
        repeat(50) {
            if (manager.installedProviders.any { it.provider == component }) return
            Thread.sleep(200)
        }
        error("小组件提供方 ${component.className} 没有登记")
    }

    private fun refresh(block: suspend () -> Unit) {
        runBlocking { block() }
        Thread.sleep(1200)
        instrumentation.waitForIdleSync()
    }

    private fun click(view: AppWidgetHostView, id: Int, waitMs: Long = 1800) {
        // RemoteViews collection rows are root namespaces; parent.findViewById
        // deliberately stops at that boundary, so inspect each visible row.
        fun action(node: View): View? {
            if (node.visibility != View.VISIBLE) return null
            if (node.id == id && node.width > 0 && node.height > 0) return node
            if (node is ViewGroup) for (index in 0 until node.childCount) {
                action(node.getChildAt(index))?.let { return it }
            }
            return null
        }
        // Off-screen collection hosts need layout to request replacement rows after refresh.
        try { compose.waitUntil(10_000) {
            var ready = false
            instrumentation.runOnMainSync {
                if (view.width > 0 && view.height > 0) {
                    view.measure(View.MeasureSpec.makeMeasureSpec(view.width, View.MeasureSpec.EXACTLY),
                        View.MeasureSpec.makeMeasureSpec(view.height, View.MeasureSpec.EXACTLY))
                    view.layout(0, 0, view.width, view.height)
                }
                ready = action(view) != null
            }
            ready
        } } catch (error: Throwable) {
            instrumentation.runOnMainSync {
                val dump = StringBuilder()
                fun inspect(node: View, depth: Int) {
                    dump.append(" ".repeat(depth)).append(node.javaClass.simpleName)
                        .append(" id=").append(runCatching { node.resources.getResourceEntryName(node.id) }.getOrDefault("none"))
                        .append(" visibility=").append(node.visibility)
                        .append(" size=").append(node.width).append('x').append(node.height)
                    if (node is ListView) dump.append(" count=").append(node.adapter?.count).append(" children=").append(node.childCount)
                    dump.append('\n')
                    if (node is ViewGroup) for (index in 0 until node.childCount) inspect(node.getChildAt(index), depth + 1)
                }
                inspect(view, 0)
                File(context.filesDir, "widget-click-failure.txt").writeText(dump.toString())
            }
            throw error
        }
        instrumentation.runOnMainSync {
            val target = requireNotNull(action(view)) { "找不到控件 $id" }
            assertTrue("控件没有响应点击 $id", target.performClick())
        }
        if (waitMs > 0) {
            Thread.sleep(waitMs)
            instrumentation.waitForIdleSync()
        }
    }

    private fun capture(view: AppWidgetHostView, widthDp: Int, heightDp: Int, name: String) {
        val density = context.resources.displayMetrics.density
        val w = (widthDp * density).toInt()
        val h = (heightDp * density).toInt()
        val margin = (12 * density).toInt()
        // A service collection requests its visible rows only after its first layout.
        compose.waitUntil(10_000) {
            var ready = false
            instrumentation.runOnMainSync {
                view.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
                    View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY))
                view.layout(0, 0, w, h)
                val list = view.findViewById<ListView>(WidgetR.id.memo_scroll_list)
                ready = list == null || list.visibility != View.VISIBLE ||
                    ((list.adapter?.count ?: 0) > 0 && list.childCount > 0 &&
                        (0 until list.childCount).all { index ->
                            list.getChildAt(index).findViewById<View>(WidgetR.id.memo_checkbox)?.height?.let { it > 0 } == true
                        })
            }
            ready
        }
        lateinit var bitmap: Bitmap
        instrumentation.runOnMainSync {
            if (view.layoutParams == null) view.layoutParams = ViewGroup.LayoutParams(w, h)
            view.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY))
            view.layout(0, 0, w, h)
            view.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY))
            view.layout(0, 0, w, h)
            bitmap = Bitmap.createBitmap(w + margin * 2, h + margin * 2, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bitmap)
            canvas.drawColor(0xFFD9E3DC.toInt())
            canvas.translate(margin.toFloat(), margin.toFloat())
            view.draw(canvas)
        }
        saveBitmap(bitmap, name)
    }

    private fun saveBitmap(bitmap: Bitmap, name: String) {
        val safeName = name.replace('/', '_')
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, "widget-qa-$safeName")
            put(MediaStore.Images.Media.MIME_TYPE, "image/png")
            put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/CurSimple QA")
        }
        val uri = context.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
            ?: error("Could not create widget screenshot entry")
        context.contentResolver.openOutputStream(uri).use { output ->
            checkNotNull(output) { "Could not open widget screenshot entry" }
                .also { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
        bitmap.recycle()
    }

    /** Capture only the test window without competing for UiAutomation. */
    private fun captureActivity(activity: Activity, name: String) {
        compose.waitForIdle()
        instrumentation.waitForIdleSync()
        Thread.sleep(350)
        val ready = java.util.concurrent.CountDownLatch(1)
        var result = android.view.PixelCopy.ERROR_UNKNOWN
        lateinit var bitmap: Bitmap
        instrumentation.runOnMainSync {
            val decor = activity.window.decorView
            assertTrue("Activity window must be visible", decor.isShown)
            decor.invalidate()
            bitmap = Bitmap.createBitmap(decor.width, decor.height, Bitmap.Config.ARGB_8888)
            android.view.PixelCopy.request(activity.window, bitmap, { status -> result = status; ready.countDown() },
                android.os.Handler(android.os.Looper.getMainLooper()))
        }
        val copied = ready.await(5, java.util.concurrent.TimeUnit.SECONDS)
        if (copied && result == android.view.PixelCopy.SUCCESS) saveBitmap(bitmap, name)
        else {
            bitmap.recycle()
            ScreenshotCapture.save(ScreenshotCapture.take(), File(context.filesDir, name))
        }
    }

    private fun Activity.finishAndWait() {
        finish()
        Thread.sleep(800)
    }

    private fun seed() = runBlocking {
        val app = context.applicationContext as ClassScheduleApplication
        val container = app.appContainer
        container.bootstrapJob.join()
        val preferences = container.userPreferencesRepository
        AppLanguage.entries.firstOrNull { it.tag.isNotEmpty() && it.tag == InstrumentationRegistry.getArguments().getString("widgetQaLanguage") }
            ?.let { language ->
                preferences.setAppLanguage(language)
                AppLocale.cache(context, language)
            }
        val termStart = LocalDate.of(2026, 9, 7)
        val term = container.termProfileRepository.createTerm("2026 秋季", termStart.toString())
        container.termProfileRepository.setActiveTerm(term.id)
        preferences.setTermStartDate(termStart)
        preferences.setTermStartUserDecided(true)
        preferences.setDisclaimerAccepted(true)
        preferences.setFirstRunGuideCompleted(true)
        preferences.markNotificationPermissionStartupAsked()
        preferences.markIslandStartupPromptShown()
        com.x500x.cursimple.app.reminder.ForceStopMonitor.markPrompted(context)
        preferences.setLastSeenVersionCode(com.x500x.cursimple.BuildConfig.VERSION_CODE)
        preferences.setAutoUpdateEnabled(false)
        preferences.setPluginUpdateOptions(false, true, 6)
        preferences.setAlarmKeepAliveEnabled(false)
        preferences.setClassNoticeEnabled(false)
        preferences.setThemeMode(if (InstrumentationRegistry.getArguments().getString("widgetQaTheme") == "dark") ThemeMode.Dark else ThemeMode.Light)
        com.x500x.cursimple.core.data.ThemeAccent.entries.firstOrNull {
            it.name == InstrumentationRegistry.getArguments().getString("widgetQaAccent")
        }?.let { preferences.setThemeAccent(it) }
        preferences.setDebugForcedDateTime(LocalDateTime.of(2026, 9, 15, 10, 0))
        preferences.resetScheduleAppearanceAndDisplay()
        preferences.setHolidayCalendarBuiltInEnabled(false)
        container.widgetPreferencesRepository.saveManualTimingProfile(TermTimingProfile(
            termStart.toString(), listOf(
                ClassSlotTime(1, 1, "08:00", "08:45", label = "第一节"), ClassSlotTime(2, 2, "08:50", "09:35", label = "第二节"),
                ClassSlotTime(3, 3, "09:55", "10:40", label = "第三节"), ClassSlotTime(4, 4, "10:45", "11:30", label = "第四节"),
                ClassSlotTime(5, 5, "11:35", "12:20", label = "第五节"), ClassSlotTime(6, 6, "12:25", "13:10", label = "午间课"),
                ClassSlotTime(7, 7, "14:00", "14:45", label = "第七节"), ClassSlotTime(8, 8, "14:50", "15:35", label = "第八节"),
                ClassSlotTime(9, 9, "15:55", "16:40", label = "第九节"), ClassSlotTime(10, 10, "16:45", "17:30", label = "第十节"),
                ClassSlotTime(11, 12, "19:00", "20:35", label = "晚课"),
            ),
        ))
        fun course(id: String, title: String, day: Int, start: Int, end: Int, location: String, weeks: List<Int> = (1..16).toList(), category: CourseCategory = CourseCategory.Course) =
            CourseItem(id, title, teacher = "张老师", location = location, weeks = weeks, time = CourseTimeSlot(day, start, end), category = category)
        container.manualCourseRepository.replaceAll(listOf(
            course("qa-w-math-mon", "高等数学", 1, 1, 2, "A101"),
            course("qa-w-english", "大学英语", 1, 3, 4, "B202"),
            course("qa-w-sport", "体育", 1, 7, 8, "体育馆"),
            course("qa-w-algebra", "线性代数", 2, 1, 2, "A203"),
            course("qa-w-program", "程序设计", 2, 5, 5, "机房 3"),
            course("qa-w-lab", "物理实验", 2, 5, 7, "").copy(teacher = "李老师", weekLocations = mapOf(2 to "实验楼 204", 3 to "实验楼 305")),
            course("qa-w-history", "近代史纲要", 3, 3, 4, "C301"),
            course("qa-w-math-thu", "高等数学", 4, 3, 4, "A101"),
            course("qa-w-circuit", "电路分析", 4, 7, 9, "D105"),
            course("qa-w-physics", "大学物理", 5, 1, 2, "B305"),
            course("qa-w-midterm", "线性代数期中", 5, 5, 6, "A203", weeks = listOf(2), category = CourseCategory.Exam),
            course("qa-w-elective", "影视鉴赏", 3, 11, 12, "报告厅"),
        ))
        container.scheduleEventRepository.upsert(ScheduleEvent("qa-w-event-1", "社团例会", "2026-09-16", "19:00", "20:00"))
        container.scheduleEventRepository.upsert(ScheduleEvent("qa-w-event-2", "实验报告提交", "2026-09-24", "12:00", "12:30"))
    }

    private companion object {
        const val HOST_ID = 7301
    }
}
