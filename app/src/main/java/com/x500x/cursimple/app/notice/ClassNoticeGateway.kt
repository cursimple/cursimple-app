package com.x500x.cursimple.app.notice

import android.content.Context
import com.x500x.cursimple.core.data.ClassNoticePreferences
import com.x500x.cursimple.core.data.DataStoreManualCourseRepository
import com.x500x.cursimple.core.data.DataStoreScheduleRepository
import com.x500x.cursimple.core.data.DataStoreUserPreferencesRepository
import com.x500x.cursimple.core.data.UserPreferences
import com.x500x.cursimple.core.data.term.DataStoreTermProfileRepository
import com.x500x.cursimple.core.data.widget.DataStoreWidgetPreferencesRepository
import com.x500x.cursimple.core.data.widget.slotLabelText
import com.x500x.cursimple.core.kernel.model.CourseItem
import com.x500x.cursimple.core.kernel.model.TermTimingProfile
import com.x500x.cursimple.core.kernel.model.allCoursesWith
import com.x500x.cursimple.core.kernel.time.resolveAppTimeZone
import com.x500x.cursimple.core.reminder.logging.ReminderLogger
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.ZonedDateTime

/**
 * Load preferences and schedules directly so cold-start receivers do not depend on an Activity.
 */
object ClassNoticeGateway {

    // Serialize cancel-and-schedule sequences to prevent concurrent startup tasks invalidating each other.
    private val rescheduleLock = Mutex()

    suspend fun preferences(context: Context): ClassNoticePreferences =
        DataStoreUserPreferencesRepository(context.applicationContext)
            .preferencesFlow.first().classNotice

    suspend fun theme(context: Context): NoticeTheme =
        DataStoreUserPreferencesRepository(context.applicationContext).preferencesFlow.first().noticeTheme(context)

    private fun UserPreferences.noticeTheme(context: Context) =
        NoticeTheme.resolve(context, themeAccent, themeMode, themeCustomColorArgb)

    private class Schedule(
        val settings: UserPreferences,
        val courses: List<CourseItem>,
        val timing: TermTimingProfile?,
    ) {
        val zone = resolveAppTimeZone(settings.appTimeZoneId)
        val now = settings.debugForcedDateTime?.atZone(zone) ?: ZonedDateTime.now(zone)

        fun plan(advanceMinutes: Int) = ClassNoticePlanner.plan(
            now, courses, timing, settings.termStartDate, settings.temporaryScheduleOverrides,
            settings.holidayCalendar, advanceMinutes,
        )
    }

    private suspend fun loadSchedule(app: Context, settings: UserPreferences): Schedule {
        val terms = DataStoreTermProfileRepository(app)
        val schedule = DataStoreScheduleRepository(app, terms).scheduleFlow.first()
        val manual = DataStoreManualCourseRepository(app, terms).manualCoursesFlow.first()
        val timing = DataStoreWidgetPreferencesRepository(app).timingProfileFlow.first()
        return Schedule(settings, schedule.allCoursesWith(manual), timing)
    }

    suspend fun reschedule(context: Context, snoozedKey: String? = null, syncVendor: Boolean = true) {
        val app = context.applicationContext
        rescheduleLock.withLock {
            val settings = DataStoreUserPreferencesRepository(app).preferencesFlow.first()
            if (!settings.classNotice.enabled) {
                ClassNoticeScheduler.cancelAll(app)
                return@withLock
            }
            val schedule = loadSchedule(app, settings)
            refreshCourse(app, schedule, snoozedKey)
            rescheduleEveningBriefing(app, schedule)
            rescheduleTransit(app, schedule)
            rescheduleExam(app, schedule)
        }
        if (syncVendor) com.x500x.cursimple.app.vendor.VendorCourseSync.enqueue(app)
    }

    /** Preview the actual next course when available, otherwise use sample content. */
    suspend fun previewContent(context: Context): ClassNoticeNotifier.Content {
        val app = context.applicationContext
        val settings = DataStoreUserPreferencesRepository(app).preferencesFlow.first()
        val schedule = loadSchedule(app, settings)
        val upcoming = schedule.plan(advanceMinutes = 0).next
            ?: return ClassNoticeNotifier.previewContent(app)
        return upcoming.content(app, schedule, schedule.now.toInstant().toEpochMilli()).copy(startAtMillis = 0L, endAtMillis = 0L)
    }

    private fun UpcomingClass.content(app: Context, schedule: Schedule, nowMillis: Long): ClassNoticeNotifier.Content {
        val startMillis = startAt.atZone(schedule.zone).toInstant().toEpochMilli()
        return ClassNoticeNotifier.Content(
            courseTitle = displayTitle(),
            location = displayLocation(),
            timeRange = timeRangeText(),
            slotLabel = app.slotLabelText(slots).orEmpty(),
            minutesUntilStart = classNoticeMinutesUntil(startMillis, nowMillis),
            startAtMillis = startMillis,
            endAtMillis = endAt.atZone(schedule.zone).toInstant().toEpochMilli(),
        )
    }

    private fun rescheduleEveningBriefing(app: Context, schedule: Schedule) {
        val prefs = schedule.settings.classNotice
        if (!prefs.isEnabled(ScheduledClassNoticeKind.EveningBriefing)) {
            ClassNoticeScheduler.cancelEveningBriefing(app)
            return
        }
        val now = schedule.now.toLocalDateTime()
        var target = now.toLocalDate().atTime(prefs.eveningBriefingHour, prefs.eveningBriefingMinute)
        if (!target.isAfter(now)) {
            target = target.plusDays(1)
        }
        val triggerAtMillis = target.atZone(schedule.zone).toInstant().toEpochMilli()
        ClassNoticeScheduler.scheduleEveningBriefing(app, triggerAtMillis)
    }

    suspend fun deliverEveningBriefing(app: Context) {
        val userPreferences = DataStoreUserPreferencesRepository(app).preferencesFlow.first()
        if (!shouldDeliverScheduledClassNotice(
                userPreferences.classNotice, ScheduledClassNoticeKind.EveningBriefing, ClassNoticeNotifier.canPostNotifications(app),
            )) return
        val schedule = loadSchedule(app, userPreferences)
        val tomorrow = schedule.now.toLocalDate().plusDays(1)
        val tomorrowClasses = ClassNoticePlanner.classesOnDate(
            date = tomorrow,
            allCourses = schedule.courses,
            timingProfile = schedule.timing,
            termStartDate = userPreferences.termStartDate,
            overrides = userPreferences.temporaryScheduleOverrides,
            holidayCalendar = userPreferences.holidayCalendar,
        )
        val body = when {
            tomorrowClasses.isNotEmpty() -> {
                val first = tomorrowClasses.first()
                val time = String.format("%02d:%02d", first.startAt.hour, first.startAt.minute)
                val title = first.displayTitle()
                val loc = first.displayLocation().takeIf { it.isNotBlank() }
                    ?.let { app.getString(com.x500x.cursimple.R.string.notice_evening_location, it) }
                    .orEmpty()
                app.getString(com.x500x.cursimple.R.string.notice_evening_body, tomorrowClasses.size, time, title, loc)
            }
            schedule.timing?.slotTimes.isNullOrEmpty() -> app.getString(com.x500x.cursimple.R.string.notice_evening_unknown)
            else -> app.getString(com.x500x.cursimple.R.string.notice_evening_empty)
        }
        // Loading tomorrow's courses can suspend; use the latest switches before posting.
        if (shouldDeliverScheduledClassNotice(
                preferences(app), ScheduledClassNoticeKind.EveningBriefing, ClassNoticeNotifier.canPostNotifications(app),
            )) {
            ClassNoticeNotifier.notifyEveningBriefing(app, body)
        }
    }

    private fun rescheduleTransit(app: Context, schedule: Schedule) {
        val userPreferences = schedule.settings
        val prefs = userPreferences.classNotice
        if (!prefs.isEnabled(ScheduledClassNoticeKind.Transit)) {
            ClassNoticeScheduler.cancelTransitReminder(app)
            return
        }
        val transit = ClassNoticePlanner.nextTransit(
            now = schedule.now.toLocalDateTime(),
            allCourses = schedule.courses,
            timingProfile = schedule.timing,
            termStartDate = userPreferences.termStartDate,
            overrides = userPreferences.temporaryScheduleOverrides,
            holidayCalendar = userPreferences.holidayCalendar,
        )
        if (transit != null) {
            val triggerAt = transit.triggerAt.atZone(schedule.zone).toInstant().toEpochMilli()
            ClassNoticeScheduler.scheduleTransitReminder(app, triggerAt, transit.nextTitle, transit.nextLocation)
        } else {
            ClassNoticeScheduler.cancelTransitReminder(app)
        }
    }

    private fun rescheduleExam(app: Context, schedule: Schedule) {
        val userPreferences = schedule.settings
        val prefs = userPreferences.classNotice
        if (!prefs.isEnabled(ScheduledClassNoticeKind.Exam)) {
            ClassNoticeScheduler.cancelExamAlert(app)
            return
        }
        val exam = ClassNoticePlanner.nextExam(
            now = schedule.now.toLocalDateTime(),
            allCourses = schedule.courses,
            timingProfile = schedule.timing,
            termStartDate = userPreferences.termStartDate,
            overrides = userPreferences.temporaryScheduleOverrides,
            holidayCalendar = userPreferences.holidayCalendar,
            advanceMinutes = prefs.examAlertAdvanceMinutes,
            zone = schedule.zone,
        )
        if (exam != null) {
            val triggerAt = exam.startAt.atZone(schedule.zone).minusMinutes(prefs.examAlertAdvanceMinutes.toLong()).toInstant().toEpochMilli()
            val seat = exam.course.details.firstOrNull {
                it.label.contains("座") || it.label.contains("Seat", ignoreCase = true)
            }?.value.orEmpty()
            ClassNoticeScheduler.scheduleExamAlert(
                context = app,
                triggerAtMillis = triggerAt,
                examTitle = exam.displayTitle(),
                location = exam.displayLocation(),
                seat = seat,
                minutesUntil = prefs.examAlertAdvanceMinutes,
            )
        } else {
            ClassNoticeScheduler.cancelExamAlert(app)
        }
    }

    suspend fun catchUpIfMissed(context: Context) = rescheduleLock.withLock {
        val app = context.applicationContext
        val settings = DataStoreUserPreferencesRepository(app).preferencesFlow.first()
        if (settings.classNotice.enabled) refreshCourse(app, loadSchedule(app, settings))
    }

    private fun refreshCourse(app: Context, schedule: Schedule, snoozedKey: String? = null) {
        val notice = schedule.settings.classNotice
        val plan = schedule.plan(notice.advanceMinutes)
        val nextTrigger = plan.next?.startAt?.atZone(schedule.zone)?.minusMinutes(notice.advanceMinutes.toLong())
            ?.toInstant()?.toEpochMilli()
        val simulated = schedule.settings.debugForcedDateTime != null
        ClassNoticeScheduler.reschedule(app, nextTrigger?.takeIf { !simulated || it > System.currentTimeMillis() })
        val due = plan.due ?: return
        if (simulated || !ClassNoticeNotifier.canPostNotifications(app)) return
        val now = System.currentTimeMillis()
        val content = due.content(app, schedule, now)
        val key = ClassNoticeScheduler.postedKey(content.courseTitle, content.startAtMillis)
        if (content.minutesUntilStart !in 1..notice.advanceMinutes) return
        if (ClassNoticeScheduler.lastPostedKey(app) == key && snoozedKey != key) return
        val posted = ClassNoticeNotifier.notify(app, content, notice, schedule.settings.noticeTheme(app), forward = snoozedKey != key)
        if (posted) {
            ClassNoticeScheduler.recordLastPosted(app, key)
            ClassNoticeScheduler.scheduleTransitions(app, content)
            ReminderLogger.info("class_notice.post.submitted", mapOf(
                "leadMillis" to content.startAtMillis - now,
                "snoozed" to (snoozedKey == key),
            ))
        }
    }
}
