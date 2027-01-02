package com.x500x.cursimple.feature.widget

import com.x500x.cursimple.core.kernel.mood.dayMoodLine
import com.x500x.cursimple.core.kernel.mood.DayMood
import com.x500x.cursimple.core.kernel.model.ScheduleAdjustmentIndex
import android.content.Context
import com.x500x.cursimple.core.data.DataStoreUserPreferencesRepository
import com.x500x.cursimple.core.data.reminder.DataStoreReminderRepository
import com.x500x.cursimple.core.data.term.DataStoreTermProfileRepository
import com.x500x.cursimple.core.data.widget.WidgetThemePreferences
import com.x500x.cursimple.core.data.widget.slotLabelText
import com.x500x.cursimple.core.kernel.model.CourseCategory
import com.x500x.cursimple.core.kernel.model.CourseItem
import com.x500x.cursimple.core.kernel.model.CourseEndWarning
import com.x500x.cursimple.core.kernel.model.courseEndWarning
import com.x500x.cursimple.core.kernel.model.HolidayCalendarSettings
import com.x500x.cursimple.core.kernel.model.ScheduleEvent
import com.x500x.cursimple.core.kernel.model.TemporaryScheduleOverride
import com.x500x.cursimple.core.kernel.model.TermTimingProfile
import com.x500x.cursimple.core.kernel.model.occurrencesOn
import com.x500x.cursimple.core.kernel.model.slotsCovering
import com.x500x.cursimple.core.reminder.model.ReminderRule
import kotlinx.coroutines.flow.first
import java.time.Duration
import java.time.LocalDate
import java.time.LocalTime

internal data class ScheduleWidgetCourseRow(
    val id: String,
    val nodeRange: String,
    val timeRange: String,
    val title: String,
    val subtitle: String,
    val hasReminder: Boolean,
    val onHoliday: Boolean = false,
    val status: CourseStatus? = null,
    val isExam: Boolean = false,
    val slotLabel: String? = null,
    /** Optional period range from a matching timing slot; otherwise use [nodeRange]. */
    val nodeNumbers: String = "",
    /** Event rows carry a tag in [nodeRange] and their own clock in [timeRange]. */
    val isEvent: Boolean = false,
    val endWarning: CourseEndWarning = CourseEndWarning.None,
) {
    val stableId: Long = id.hashCode().toLong()
}

internal data class ScheduleWidgetDayData(
    val offset: Int,
    val manualOffset: Int,
    val targetDate: LocalDate,
    val sourceDate: LocalDate,
    val rows: List<ScheduleWidgetCourseRow>,
    val widgetTheme: WidgetThemePreferences = WidgetThemePreferences(),
    val beforeTermStart: Boolean = false,
    val termStartMissing: Boolean = false,
    val termStartDate: LocalDate? = null,
    val holidayLabel: WidgetHolidayLabel? = null,
    val moodLine: String? = null,
    val refreshAtMillis: Long? = null,
)

internal object ScheduleWidgetDataSource {
    private val dayCache = WidgetDataCache<ScheduleWidgetDayData>(capacity = 8)

    suspend fun loadDay(context: Context, appWidgetId: Int): ScheduleWidgetDayData {
        dayCache.get(appWidgetId, System.nanoTime())?.let { return it }
        return dayLoader(context.widgetLocaleContext(), WidgetScheduleBatch())(appWidgetId)
    }

    fun invalidate() = dayCache.clear()

    suspend fun dayLoader(context: Context, batch: WidgetScheduleBatch): suspend (Int) -> ScheduleWidgetDayData {
        val snapshot = batch.read(context)
        val sources = DaySources(
            courseIndex = snapshot.courseIndex,
            reminderRules = DataStoreReminderRepository(context).reminderRulesFlow.first().filter { it.enabled },
            temporaryScheduleOverrides = snapshot.prefs.temporaryScheduleOverrides,
            holidayCalendar = snapshot.prefs.holidayCalendar,
            events = batch.events(context),
            adjustments = ScheduleAdjustmentIndex(snapshot.prefs.temporaryScheduleOverrides),
        )
        val today = snapshot.clock.today
        val todayIso = today.toString()
        val days = mutableMapOf<Int, ScheduleWidgetDayData>()
        fun dayAt(offset: Int, manualOffset: Int) = loadDate(
            context = context,
            targetDate = today.plusDays(offset.toLong()),
            clock = snapshot.clock,
            offset = offset,
            manualOffset = manualOffset,
            termStart = snapshot.termStart,
            timingProfile = snapshot.timing,
            sources = sources,
            widgetTheme = snapshot.theme,
            courseEndWarningMode = snapshot.prefs.scheduleDisplay.courseEndWarningMode,
        )
        return { id ->
            val offset = snapshot.widgets.effectiveWidgetDayOffset(id, todayIso)
            val data = days.getOrPut(offset) {
                val day = dayAt(offset, offset)
                if (offset != 0 || !shouldShowNextDayAtNight(snapshot.clock.now.toLocalTime(), day.courses, snapshot.timing)) {
                    day.data
                } else {
                    val tomorrow = dayAt(1, 0)
                    (tomorrow.takeIf { it.rows.isNotEmpty() && !it.onHoliday }
                        ?: (2..AUTO_ADVANCE_MAX_DAYS).firstNotNullOfOrNull { next ->
                            dayAt(next, 0).takeIf { it.rows.isNotEmpty() && !it.onHoliday }
                        } ?: tomorrow).data
                }
            }
            dayCache.put(id, System.nanoTime(), data)
            data
        }
    }

    private class DaySources(
        val courseIndex: WidgetCourseIndex,
        val reminderRules: List<ReminderRule>,
        val temporaryScheduleOverrides: List<TemporaryScheduleOverride>,
        val holidayCalendar: HolidayCalendarSettings,
        val events: List<ScheduleEvent>,
        val adjustments: ScheduleAdjustmentIndex,
    )

    private const val AUTO_ADVANCE_MAX_DAYS = 7

    private fun loadDate(
        context: Context,
        targetDate: LocalDate,
        clock: WidgetClock,
        offset: Int,
        manualOffset: Int,
        termStart: LocalDate?,
        timingProfile: TermTimingProfile?,
        sources: DaySources,
        widgetTheme: WidgetThemePreferences,
        courseEndWarningMode: com.x500x.cursimple.core.kernel.model.CourseEndWarningMode,
    ): LoadedDay {
        val today = clock.today
        val now = clock.now.toLocalTime()
        val day = resolveWidgetScheduleDay(
            targetDate = targetDate,
            termStart = termStart,
            temporaryScheduleOverrides = sources.temporaryScheduleOverrides,
            holidayCalendar = sources.holidayCalendar,
            courseIndex = sources.courseIndex,
            adjustments = sources.adjustments,
        )
        val measureRefresh = targetDate == today && !day.onHoliday
        val courseSpans = if (measureRefresh) ArrayList<Pair<LocalTime?, LocalTime?>>(day.courses.size) else null
        val courseRows = day.courses.map {
            val slots = CourseSlotLookup(it, timingProfile)
            val start = timingProfile.courseStartTime(it, slots)
            courseSpans?.add(start to timingProfile.courseEndTime(it, slots))
            start?.toSecondOfDay()?.div(60) to it.toRow(
                context = context,
                timingProfile = timingProfile,
                slots = slots,
                reminderRules = sources.reminderRules,
                onHoliday = day.onHoliday,
                status = widgetRowStatus(
                    course = it,
                    today = today,
                    targetDate = targetDate,
                    now = now,
                    timingProfile = timingProfile,
                    onHoliday = day.onHoliday,
                    slots = slots,
                ),
                endWarning = if (courseEndWarningMode != com.x500x.cursimple.core.kernel.model.CourseEndWarningMode.Off) {
                    courseEndWarning(day.weekIndex, it.weeks, courseEndWarningMode)
                } else {
                    CourseEndWarning.None
                },
            )
        }
        // Events follow the calendar date, not the teaching day a holiday or swap resolves to.
        val events = sources.events.occurrencesOn(targetDate)
        val eventRows = events.map {
            (it.startMinute ?: 0) to it.toRow(context, widgetEventStatus(it, today, targetDate, now))
        }
        val rows = mergeWidgetDayRows(courseRows, eventRows)

        val weekKnown = day.weekIndex != null && !isBeforeTermStart(day.weekIndex)
        val moodLine = if (rows.isEmpty() && weekKnown && targetDate == today.plusDays(1) && day.holidayLabel == null) {
            context.dayMoodLine(today, DayMood.TomorrowFree)
        } else if (targetDate == today && rows.isEmpty() && weekKnown) {
            context.widgetTodayMood(
                today = today,
                now = now,
                holidayLabel = day.holidayLabel,
                tomorrowHoliday = sources.adjustments.resolve(today.plusDays(1), sources.holidayCalendar).isHoliday,
                tomorrowHasClasses = resolveWidgetScheduleDay(
                    targetDate = today.plusDays(1),
                    termStart = termStart,
                    temporaryScheduleOverrides = sources.temporaryScheduleOverrides,
                    holidayCalendar = sources.holidayCalendar,
                    courseIndex = sources.courseIndex,
                    adjustments = sources.adjustments,
                ).courses.isNotEmpty(),
                totalCourses = 0,
            )
        } else {
            null
        }
        return LoadedDay(
            data = ScheduleWidgetDayData(
                offset = offset,
                manualOffset = manualOffset,
                targetDate = targetDate,
                sourceDate = day.sourceDate,
                rows = rows,
                widgetTheme = widgetTheme,
                beforeTermStart = isBeforeTermStart(day.weekIndex),
                termStartMissing = day.weekIndex == null,
                termStartDate = termStart,
                holidayLabel = day.holidayLabel,
                moodLine = moodLine,
                refreshAtMillis = clock.nextRefresh {
                    if (targetDate == today) {
                        courseSpans?.forEach { (start, end) -> span(start, end) }
                        events.forEach { span(it.startLocalTime, it.endLocalTime) }
                    }
                },
            ),
            courses = day.courses,
            onHoliday = day.onHoliday,
        )
    }

    private data class LoadedDay(
        val data: ScheduleWidgetDayData,
        val courses: List<CourseItem>,
        val onHoliday: Boolean,
    ) {
        val rows: List<ScheduleWidgetCourseRow> get() = data.rows
    }

    private fun CourseItem.toRow(
        context: Context,
        timingProfile: TermTimingProfile?,
        slots: CourseSlotLookup,
        reminderRules: List<ReminderRule>,
        onHoliday: Boolean,
        status: CourseStatus?,
        endWarning: CourseEndWarning = CourseEndWarning.None,
    ): ScheduleWidgetCourseRow {
        val nodeRange = context.widgetNodeRangeText(time.startNode, time.endNode)
        val timeRange = timingProfile.courseClockRange(this, slots = slots) ?: nodeRange
        val subtitle = listOf(
            location.ifBlank { context.getString(R.string.widget_location_unset) },
            teacher.ifBlank { context.getString(R.string.widget_teacher_unset) },
        )
            .filter { it.isNotBlank() }
            .joinToString("\n")
            .ifBlank { context.getString(R.string.widget_course_subtitle_placeholder) }
        val covering = timingProfile?.slotsCovering(time.startNode, time.endNode).orEmpty()
        return ScheduleWidgetCourseRow(
            id = id,
            nodeRange = nodeRange,
            timeRange = timeRange,
            title = context.widgetCourseTitleText(title, category == CourseCategory.Exam),
            subtitle = subtitle,
            hasReminder = reminderRules.any { it.matchesWidgetCourse(this, timingProfile) },
            onHoliday = onHoliday,
            status = status,
            isExam = category == CourseCategory.Exam,
            slotLabel = context.slotLabelText(covering),
            nodeNumbers = widgetNodeNumbersText(covering.isNotEmpty(), time.startNode, time.endNode),
            endWarning = endWarning,
        )
    }

    private fun ScheduleEvent.toRow(context: Context, status: CourseStatus?): ScheduleWidgetCourseRow =
        ScheduleWidgetCourseRow(
            // Prefixed so an event can never collide with a course ID in the list adapter.
            id = "event:$id",
            nodeRange = context.getString(R.string.widget_row_event_tag),
            timeRange = "$startTime–$endTime",
            title = title,
            subtitle = location.ifBlank { note.lineSequence().firstOrNull().orEmpty().trim() },
            hasReminder = false,
            status = status,
            isEvent = true,
        )
}

/**
 * Interleave by clock start, courses first on a tie. Courses without a known clock time cannot
 * be placed among events, so they keep their period order ahead of them.
 */
internal fun <T> mergeWidgetDayRows(courses: List<Pair<Int?, T>>, events: List<Pair<Int, T>>): List<T> {
    if (events.isEmpty()) return courses.map { it.second }
    if (courses.any { it.first == null }) return (courses + events).map { it.second }
    return (courses + events).sortedBy { it.first ?: 0 }.map { it.second }
}

/** Events run on their own clock, so holidays and missing class timing do not hide their status. */
internal fun widgetEventStatus(
    event: ScheduleEvent,
    today: LocalDate,
    targetDate: LocalDate,
    now: LocalTime,
): CourseStatus? {
    if (targetDate != today) return null
    val start = event.startLocalTime ?: return null
    val end = event.endLocalTime ?: return null
    return when {
        !now.isBefore(end) -> CourseStatus.Past
        !now.isBefore(start) -> CourseStatus.Live
        Duration.between(now, start) <= Duration.ofMinutes(SOON_THRESHOLD_MINUTES) -> CourseStatus.Soon
        else -> CourseStatus.Upcoming
    }
}

/** Widget today honors the debug clock so offset anchors and displayed dates agree. */
internal suspend fun widgetTodayIso(context: Context): String {
    val prefs = DataStoreUserPreferencesRepository(context.applicationContext).preferencesFlow.first()
    return prefs.widgetClock().today.toString()
}

/** Class status requires today, a working date and known timing boundaries. */
internal fun widgetRowStatus(
    course: CourseItem,
    today: LocalDate,
    targetDate: LocalDate,
    now: LocalTime,
    timingProfile: TermTimingProfile?,
    onHoliday: Boolean,
    slots: CourseSlotLookup? = null,
): CourseStatus? {
    if (onHoliday || targetDate != today || timingProfile == null && timingProfile.courseStartTime(course, slots) == null) return null
    return resolveCourseStatus(
        course = course,
        today = today,
        targetDate = targetDate,
        now = now,
        timingProfile = timingProfile,
        slots = slots,
    )
}

/** Shared term-date resolution keeps widget teaching weeks consistent. */
internal suspend fun resolveWidgetTermStartDate(
    termProfileRepository: DataStoreTermProfileRepository,
    timingProfile: TermTimingProfile?,
    preferenceTermStartDate: LocalDate?,
    termId: String? = null,
): LocalDate? {
    val activeTermId = termId ?: termProfileRepository.activeTermId()
    val activeTermStartIso = termProfileRepository.termsFlow.first()
        .firstOrNull { it.id == activeTermId }
        ?.termStartDate
    return selectTermStartDate(
        activeTermStartIso = activeTermStartIso,
        timingProfileTermStartIso = timingProfile?.termStartDate,
        preferenceTermStartDate = preferenceTermStartDate,
    )
}

internal fun TermTimingProfile.withTermStartDate(termStartDate: LocalDate?): TermTimingProfile {
    val iso = termStartDate?.toString() ?: return this
    return if (iso == this.termStartDate) this else copy(termStartDate = iso)
}

fun selectTermStartDate(
    activeTermStartIso: String?,
    timingProfileTermStartIso: String?,
    preferenceTermStartDate: LocalDate?,
): LocalDate? =
    activeTermStartIso?.let(::parseIsoDate)
        ?: timingProfileTermStartIso?.let(::parseIsoDate)
        ?: preferenceTermStartDate

private fun parseIsoDate(value: String): LocalDate? =
    runCatching { LocalDate.parse(value) }.getOrNull()
