package com.x500x.cursimple.app.notice

import android.app.NotificationManager
import android.os.SystemClock
import android.util.Log
import androidx.test.platform.app.InstrumentationRegistry
import com.x500x.cursimple.app.ClassScheduleApplication
import com.x500x.cursimple.core.kernel.model.CourseItem
import com.x500x.cursimple.core.kernel.model.CourseTimeSlot
import com.x500x.cursimple.core.reminder.permission.canScheduleExactAlarms
import com.x500x.cursimple.feature.widget.ScheduleWidgetUpdater
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.time.ZoneId
import java.time.ZonedDateTime

class ClassNoticeClockQaTest {
    @Test fun realAlarmRechecksTheCourseAndRespectsNotificationAccess() = runBlocking<Unit> {
        assumeTrue(InstrumentationRegistry.getArguments().getString("classNoticeClockQa") == "true")
        val app = InstrumentationRegistry.getInstrumentation().targetContext.applicationContext as ClassScheduleApplication
        val container = app.appContainer
        container.bootstrapJob.join()
        val preferences = container.userPreferencesRepository
        val original = preferences.preferencesFlow.first()
        val courses = container.manualCourseRepository
        val initialCourses = courses.manualCoursesFlow.first()
        val manager = app.getSystemService(NotificationManager::class.java)
        val allowed = ClassNoticeNotifier.canPostNotifications(app)
        assertTrue(canScheduleExactAlarms(app))
        val zone = listOf("Asia/Shanghai", "Europe/London", "America/New_York").map(ZoneId::of)
            .first { ZonedDateTime.now(it).hour in 1..21 && it != ZoneId.systemDefault() }
        try {
            preferences.setClassNoticeEnabled(false)
            preferences.setDebugForcedDateTime(null)
            preferences.setAppTimeZoneId(zone.id)
            preferences.setHolidayCalendarBuiltInEnabled(false)
            preferences.setClassNoticeAdvanceMinutes(1)
            val start = ZonedDateTime.now(zone).plusSeconds(72).withNano(0)
            val startMillis = start.toInstant().toEpochMilli()
            val trigger = startMillis - 60_000L
            val course = CourseItem(
                id = "clock-qa-$startMillis",
                title = "Clock QA",
                time = CourseTimeSlot(start.dayOfWeek.value, 1, 2),
                weeks = listOf(1),
                reminderStartTime = start.toLocalTime().toString(),
                reminderEndTime = start.plusMinutes(20).toLocalTime().toString(),
            )
            preferences.setTermStartDate(start.toLocalDate())
            courses.replaceAll(listOf(course))
            preferences.setClassNoticeEnabled(true)
            ClassNoticeGateway.reschedule(app)
            val updated = course.copy(title = "Clock QA updated")
            courses.updateCourse(updated)
            if (InstrumentationRegistry.getArguments().getString("repeatBeforeTrigger") == "true") {
                delay((trigger - 2_000L - System.currentTimeMillis()).coerceAtLeast(0L))
                repeat(5) { ClassNoticeGateway.reschedule(app, syncVendor = false) }
            }
            val deadline = SystemClock.elapsedRealtime() + 24_000L
            while (ClassNoticeScheduler.lastWakeup(app)?.first != trigger && SystemClock.elapsedRealtime() < deadline) {
                delay(100)
            }
            val wakeup = requireNotNull(ClassNoticeScheduler.lastWakeup(app))
            assertEquals(trigger, wakeup.first)
            val delayMillis = wakeup.second - trigger
            Log.i("ClassNoticeClockQa", "alarmDelayMs=$delayMillis notificationsAllowed=$allowed")
            assertTrue("Alarm delay was $delayMillis ms", delayMillis in 0L..5_000L)
            val key = ClassNoticeScheduler.postedKey(updated.title, startMillis)
            fun notification() = manager.activeNotifications.firstOrNull {
                it.id == ClassNoticeNotifier.NOTIFICATION_ID &&
                    it.notification.extras.getLong(ClassNoticeNotifier.EXTRA_COURSE_START) == startMillis
            }
            delay(1_000)
            assertEquals(allowed, ClassNoticeScheduler.lastPostedKey(app) == key)
            assertEquals(allowed, notification() != null)
            val firstPosted = notification()?.postTime
            ClassNoticeGateway.catchUpIfMissed(app)
            delay(300)
            assertEquals(firstPosted, notification()?.postTime)
        } finally {
            preferences.setClassNoticeEnabled(false)
            ClassNoticeGateway.reschedule(app)
            courses.replaceAll(initialCourses)
            preferences.setTermStartDate(original.termStartDate)
            preferences.setHolidayCalendarBuiltInEnabled(original.holidayCalendar.builtInEnabled)
            preferences.setAppTimeZoneId(original.appTimeZoneId)
            preferences.setDebugForcedDateTime(original.debugForcedDateTime)
            preferences.setClassNoticeAdvanceMinutes(original.classNotice.advanceMinutes)
            preferences.setClassNoticeEnabled(original.classNotice.enabled)
            ClassNoticeGateway.reschedule(app)
            ScheduleWidgetUpdater.refreshAll(app)
        }
    }
}
