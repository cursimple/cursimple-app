package com.x500x.cursimple.app

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.util.Log
import androidx.test.platform.app.InstrumentationRegistry
import com.x500x.cursimple.core.kernel.model.CourseItem
import com.x500x.cursimple.core.kernel.model.CourseTimeSlot
import com.x500x.cursimple.feature.widget.CourseCapsuleWidgetReceiver
import com.x500x.cursimple.feature.widget.ScheduleWidgetUpdater
import com.x500x.cursimple.feature.widget.WidgetGuardHooks
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.concurrent.atomic.AtomicInteger

class WidgetClockQaTest {
    @Test fun launcherCapsuleFollowsActualCourseClockWithoutRunningMaintenance() = runBlocking<Unit> {
        assumeTrue(InstrumentationRegistry.getArguments().getString("widgetClockQa") == "true")
        val app = InstrumentationRegistry.getInstrumentation().targetContext.applicationContext as ClassScheduleApplication
        val container = app.appContainer
        container.bootstrapJob.join()
        val manager = AppWidgetManager.getInstance(app)
        val ids = manager.getAppWidgetIds(ComponentName(app, CourseCapsuleWidgetReceiver::class.java))
        check(ids.isNotEmpty()) { "请先在测试桌面添加课程胶囊" }
        val deadlines = app.getSharedPreferences("widget_refresh_deadlines", Context.MODE_PRIVATE)
        val terms = container.termProfileRepository
        val originalTerm = terms.activeTermId()
        val preferences = container.userPreferencesRepository
        val original = preferences.preferencesFlow.first()
        val zone = listOf("Asia/Shanghai", "Europe/London", "America/New_York").map(ZoneId::of)
            .first { ZonedDateTime.now(it).hour in 1..21 && it != ZoneId.systemDefault() }
        val start = ZonedDateTime.now(zone).plusSeconds(14).withNano(0)
        val end = start.plusSeconds(12)
        val term = terms.createTerm("桌面计时测试", start.toLocalDate().toString())
        val hook = WidgetGuardHooks.onGuardTick
        val checks = AtomicInteger()
        suspend fun awaitDeadline(expected: Long) {
            withTimeout(20_000L) {
                while (ids.any { deadlines.getLong("capsule:$it", 0L) != expected }) delay(10)
            }
        }
        try {
            preferences.setClassNoticeEnabled(false)
            preferences.setAppTimeZoneId(zone.id)
            preferences.setDebugForcedDateTime(null)
            preferences.setHolidayCalendarBuiltInEnabled(false)
            terms.setActiveTerm(term.id)
            container.manualCourseRepository.replaceAll(listOf(CourseItem(
                id = "widget-clock", title = "课程计时测试", weeks = listOf(1),
                time = CourseTimeSlot(start.dayOfWeek.value, 1, 2),
                reminderStartTime = start.toLocalTime().toString(),
                reminderEndTime = end.toLocalTime().toString(),
            )))
            ScheduleWidgetUpdater.refreshAll(app)
            awaitDeadline(start.toInstant().toEpochMilli())
            WidgetGuardHooks.onGuardTick = { checks.incrementAndGet() }
            awaitDeadline(end.toInstant().toEpochMilli())
            val startLag = System.currentTimeMillis() - start.toInstant().toEpochMilli()
            awaitDeadline(start.toLocalDate().plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli())
            val endLag = System.currentTimeMillis() - end.toInstant().toEpochMilli()
            Log.i("WidgetClockQa", "startUpdateMs=$startLag endUpdateMs=$endLag checks=${checks.get()}")
            assertTrue(startLag in 0L..5_000L && endLag in 0L..5_000L)
            assertEquals(0, checks.get())
        } finally {
            WidgetGuardHooks.onGuardTick = hook
            terms.setActiveTerm(originalTerm)
            terms.deleteTerm(term.id)
            preferences.setAppTimeZoneId(original.appTimeZoneId)
            preferences.setDebugForcedDateTime(original.debugForcedDateTime)
            preferences.setHolidayCalendarBuiltInEnabled(original.holidayCalendar.builtInEnabled)
            preferences.setClassNoticeEnabled(original.classNotice.enabled)
            ScheduleWidgetUpdater.refreshAll(app)
        }
    }
}
