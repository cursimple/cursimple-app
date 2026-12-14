package com.x500x.cursimple.feature.widget

import com.x500x.cursimple.core.kernel.mood.dayMoodLine
import com.x500x.cursimple.core.kernel.mood.DayMood
import com.x500x.cursimple.core.kernel.model.resolveScheduleDay
import android.content.Context
import com.x500x.cursimple.core.data.DataStoreManualCourseRepository
import com.x500x.cursimple.core.data.DataStoreScheduleRepository
import com.x500x.cursimple.core.data.DataStoreUserPreferencesRepository
import com.x500x.cursimple.core.data.ThemeAccent
import com.x500x.cursimple.core.data.term.DataStoreTermProfileRepository
import com.x500x.cursimple.core.data.widget.DataStoreWidgetPreferencesRepository
import com.x500x.cursimple.core.data.widget.WidgetThemePreferences
import com.x500x.cursimple.core.data.widget.courseSlotLabelText
import com.x500x.cursimple.core.data.widget.resolveAccent
import com.x500x.cursimple.core.data.widget.resolveThemeMode
import com.x500x.cursimple.core.kernel.model.CourseCategory
import com.x500x.cursimple.core.kernel.model.CourseItem
import com.x500x.cursimple.core.kernel.model.TermTimingProfile
import com.x500x.cursimple.core.kernel.model.allCoursesWith
import com.x500x.cursimple.core.kernel.model.endLocalTimeOrNull
import com.x500x.cursimple.core.kernel.model.startLocalTimeOrNull
import com.x500x.cursimple.core.kernel.model.typedClock
import kotlinx.coroutines.flow.first
import java.time.LocalDate
import java.time.LocalDateTime

internal data class NextCourseRow(
    val id: String,
    val label: String,
    val period: String,
    val title: String,
    val time: String,
    val sub: String,
    val isFocus: Boolean,
    val isPast: Boolean,
    val slotLabel: String? = null,
    /**
     * Optional numeric span when the timing profile supplies a slot; otherwise use [period].
     */
    val nodeNumbers: String = "",
    val startAt: LocalDateTime? = null,
    val endAt: LocalDateTime? = null,
) {
    val stableId: Long = id.hashCode().toLong()
}

internal data class NextCourseWidgetData(
    val widgetTheme: WidgetThemePreferences,
    val headerLabel: String,
    val badgeText: String?,
    val emptyTitle: String,
    val rows: List<NextCourseRow>,
    val clock: WidgetClock,
    val countdownAtMillis: Long?,
) {
    val themeAccent: ThemeAccent = widgetTheme.themeAccent
}

internal fun nextCourseDateTimes(
    course: CourseItem,
    timingProfile: TermTimingProfile?,
    targetDate: LocalDate,
): Pair<LocalDateTime, LocalDateTime>? {
    val typed = course.typedClock()
    val start = typed?.first ?: timingProfile?.startSlotFor(course.time.startNode)?.startLocalTimeOrNull() ?: return null
    val end = typed?.second ?: timingProfile?.endSlotFor(course.time.endNode)?.endLocalTimeOrNull() ?: return null
    if (start == end) return null
    val endDate = if (end < start) targetDate.plusDays(1) else targetDate
    return targetDate.atTime(start) to endDate.atTime(end)
}

internal object NextCourseDataSource {
    private val cache = WidgetDataCache<NextCourseWidgetData>()

    /** [reuseRecent] shares one read between header and list. */
    fun invalidate() {
        cache.clear()
    }

    suspend fun load(context: Context, reuseRecent: Boolean = false): NextCourseWidgetData {
        if (reuseRecent) {
            cache.get(WIDGET_SHARED_CACHE_KEY, System.nanoTime())?.let { return it }
        }
        return loadFresh(context)
            .also { cache.put(WIDGET_SHARED_CACHE_KEY, System.nanoTime(), it) }
    }

    private suspend fun loadFresh(context: Context): NextCourseWidgetData {
        val appContext = context.widgetLocaleContext()
        val termProfileRepository = DataStoreTermProfileRepository(appContext)
        val scheduleRepository = DataStoreScheduleRepository(appContext, termProfileRepository)
        val manualCourseRepository = DataStoreManualCourseRepository(appContext, termProfileRepository)
        val userPreferencesRepository = DataStoreUserPreferencesRepository(appContext)
        val widgetPreferencesRepository = DataStoreWidgetPreferencesRepository(appContext)
        val schedule = scheduleRepository.scheduleFlow.first()
        val manualCourses = manualCourseRepository.manualCoursesFlow.first()
        val timingProfile = widgetPreferencesRepository.timingProfileFlow.first()
        val userPrefs = userPreferencesRepository.preferencesFlow.first()
        val widgetTheme = widgetPreferencesRepository.themePreferencesFlow.first()
            .resolveAccent(userPrefs.themeAccent, userPrefs.themeCustomColorArgb)
            .resolveThemeMode(userPrefs.themeMode)
        val clock = userPrefs.widgetClock()
        val today = clock.today
        val now = clock.now.toLocalTime()
        val termStart = resolveWidgetTermStartDate(
            termProfileRepository = termProfileRepository,
            timingProfile = timingProfile,
            preferenceTermStartDate = userPrefs.termStartDate,
        )

        val courseIndex = WidgetCourseIndex(schedule.allCoursesWith(manualCourses))
        fun coursesForDate(targetDate: LocalDate): WidgetScheduleDay = resolveWidgetScheduleDay(
            targetDate = targetDate,
            termStart = termStart,
            temporaryScheduleOverrides = userPrefs.temporaryScheduleOverrides,
            holidayCalendar = userPrefs.holidayCalendar,
            courseIndex = courseIndex,
        )

        val todayDay = coursesForDate(today)
        val displayDay = if (shouldShowNextDayAtNight(now, todayDay.courses, timingProfile)) {
            coursesForDate(today.plusDays(1))
        } else {
            todayDay
        }
        val targetDate = displayDay.targetDate
        val sourceDate = displayDay.sourceDate
        val displayCourses = displayDay.courses

        val carryOver = if (targetDate == today && timingProfile?.slotTimes.orEmpty().any { slot ->
                val end = slot.endLocalTimeOrNull() ?: return@any false
                val start = slot.startLocalTimeOrNull() ?: return@any false
                now < end && end < start
            }) {
            val yesterday = coursesForDate(today.minusDays(1))
            if (yesterday.onHoliday) emptyList()
            else visibleNextCourseEntries(yesterday.courses, today, yesterday.targetDate, now, timingProfile)
        } else emptyList()
        val visibleEntries = carryOver + if (displayDay.onHoliday) {
            emptyList()
        } else {
            visibleNextCourseEntries(
                courses = displayCourses,
                today = today,
                targetDate = targetDate,
                now = now,
                timingProfile = timingProfile,
            )
        }
        val live = visibleEntries.firstOrNull { it.status == CourseStatus.Live }?.course
        val firstUpcoming = visibleEntries.firstOrNull { it.status != CourseStatus.Live }?.course

        val countdown = visibleEntries.firstOrNull()?.takeIf { live == null }?.times
            ?.let { clock.millis(it.first) }
            ?.takeIf { remainingMinutes(it - clock.nowMillis) in 1..NEXT_COUNTDOWN_MINUTES }
        val badgeText: String? = when {
            live != null -> appContext.getString(R.string.widget_status_live)
            countdown != null -> appContext.countdownText(remainingMinutes(countdown - clock.nowMillis))
            else -> null
        }

        val dayHeader = nextCourseDayHeader(
            targetDate = targetDate,
            sourceDate = sourceDate,
            today = today,
            holidayLabel = displayDay.holidayLabel,
        )
        val dayHeaderText = appContext.nextCourseDayHeaderText(dayHeader)
        val plainToday = dayHeader is NextCourseDayHeader.Plain && !dayHeader.tomorrow
        val nextCourseLabel = appContext.getString(R.string.widget_label_next)
        val headerLabel = when {
            live != null -> appContext.getString(
                R.string.widget_next_header_status,
                dayHeaderText,
                appContext.getString(
                    widgetCourseStatusRes(CourseStatus.Live, live.category == CourseCategory.Exam),
                ),
            )

            firstUpcoming != null -> if (plainToday) nextCourseLabel else dayHeaderText
            displayCourses.isNotEmpty() -> appContext.getString(
                R.string.widget_next_header_status,
                dayHeaderText,
                appContext.getString(R.string.widget_status_finished),
            )

            else -> if (plainToday) nextCourseLabel else dayHeaderText
        }
        val weekKnown = displayDay.weekIndex != null && !isBeforeTermStart(displayDay.weekIndex)
        val todayMood = if (targetDate == today && weekKnown && live == null && firstUpcoming == null) {
            appContext.widgetTodayMood(
                today = today,
                now = now,
                holidayLabel = displayDay.holidayLabel,
                tomorrowHoliday = resolveScheduleDay(
                    today.plusDays(1),
                    userPrefs.temporaryScheduleOverrides,
                    userPrefs.holidayCalendar,
                ).isHoliday,
                tomorrowHasClasses = coursesForDate(today.plusDays(1)).courses.isNotEmpty(),
                totalCourses = displayCourses.size,
            )
        } else if (targetDate == today.plusDays(1) && weekKnown && displayCourses.isEmpty() && displayDay.holidayLabel == null) {
            appContext.dayMoodLine(today, DayMood.TomorrowFree)
        } else {
            null
        }
        val emptyTitle = todayMood ?: appContext.nextCourseEmptyText(
            nextCourseEmptyLabel(
                weekIndex = displayDay.weekIndex,
                termStartDate = termStart,
                targetDate = targetDate,
                today = today,
                hasCourses = displayCourses.isNotEmpty(),
                holidayLabel = displayDay.holidayLabel,
            ),
        )

        val rows = visibleEntries.map { entry ->
            val course = entry.course
            val period = appContext.widgetNodeRangeText(course.time.startNode, course.time.endNode)
            val dateTimes = entry.times
            val timeRange = dateTimes?.let { "${it.first.toLocalTime()} – ${it.second.toLocalTime()}" } ?: period
            val exam = course.category == CourseCategory.Exam
            val label = appContext.getString(widgetCourseStatusRes(entry.status, exam))
            val sub = listOf(course.location, course.teacher)
                .filter { it.isNotBlank() }
                .joinToString(" ")
                .ifBlank { appContext.getString(R.string.widget_course_subtitle_placeholder) }
            NextCourseRow(
                id = course.id,
                label = label,
                period = period,
                title = appContext.widgetCourseTitleText(course.title, exam),
                time = timeRange,
                sub = sub,
                isFocus = course === live || (live == null && course === firstUpcoming),
                isPast = entry.status == CourseStatus.Past,
                slotLabel = appContext.courseSlotLabelText(
                    timingProfile,
                    course.time.startNode,
                    course.time.endNode,
                ),
                nodeNumbers = widgetNodeNumbersText(timingProfile, course.time.startNode, course.time.endNode),
                startAt = dateTimes?.first,
                endAt = dateTimes?.second,
            )
        }

        return NextCourseWidgetData(
            widgetTheme = widgetTheme,
            headerLabel = headerLabel,
            badgeText = badgeText,
            emptyTitle = emptyTitle,
            rows = rows,
            clock = clock,
            countdownAtMillis = countdown?.takeUnless { clock.simulated },
        )
    }

    private fun Context.countdownText(minutes: Long): String {
        if (minutes < 60) return getString(R.string.widget_countdown_minutes, minutes.toInt())
        val h = (minutes / 60).toInt()
        val m = (minutes % 60).toInt()
        return if (m == 0) {
            getString(R.string.widget_countdown_hours, h)
        } else {
            getString(R.string.widget_countdown_hours_minutes, h, m)
        }
    }
}
