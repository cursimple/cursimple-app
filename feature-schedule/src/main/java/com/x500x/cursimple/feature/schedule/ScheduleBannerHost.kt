package com.x500x.cursimple.feature.schedule

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.x500x.cursimple.core.data.UserPreferences
import com.x500x.cursimple.core.kernel.model.CourseOccurrenceIndex
import com.x500x.cursimple.core.kernel.model.allCoursesWith
import com.x500x.cursimple.core.kernel.model.courseWeekPreview
import com.x500x.cursimple.core.kernel.model.visibleScheduleCourses
import com.x500x.cursimple.core.kernel.time.BeijingTime
import com.x500x.cursimple.feature.schedule.time.LocalAppZone
import java.time.LocalDate
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.flow

@Composable
fun ScheduleBannerHost(
    state: ScheduleUiState,
    prefs: UserPreferences,
    details: ScheduleDetailState,
    onShown: (LocalDate, String) -> Unit,
    modifier: Modifier = Modifier,
    suppressUpcomingClass: Boolean = false,
) {
    val settings = prefs.scheduleBanner
    if (!state.initialized || !settings.enabled || details.request.value != null) return
    if (!settings.upcomingClassEnabled && !settings.festivalsEnabled && !settings.solarTermsEnabled && !settings.dailyTipsEnabled) return
    val zone = LocalAppZone.current
    val forced = prefs.debugForcedDateTime
    val instant = forced ?: remember(zone) {
        flow {
            while (true) {
                val current = BeijingTime.nowDateTimeIn(zone)
                emit(current.withSecond(0).withNano(0))
                delay(millisToNextMinute(current))
            }
        }
    }.collectAsStateWithLifecycle(initialValue = remember(zone) { BeijingTime.nowDateTimeIn(zone).withSecond(0).withNano(0) }).value
    val date = instant.toLocalDate()
    val start = prefs.termStartDate
    val overrides = prefs.temporaryScheduleOverrides
    val holidays = prefs.holidayCalendar
    val courses = remember(state.schedule, state.manualCourses, start) {
        val all = state.schedule.allCoursesWith(state.manualCourses).visibleScheduleCourses()
        val preview = if (start == null) courseWeekPreview(all) else null
        if (preview == null) all else activeCoursesForWeek(all, preview.firstCourseWeek)
    }
    val occurrenceIndex = remember(date, courses, state.timingProfile, start, overrides, holidays) {
        CourseOccurrenceIndex(courses, state.timingProfile, start, overrides, holidays)
    }
    val today = remember(occurrenceIndex) { occurrenceIndex.on(date) }
    val tomorrowCourses = remember(occurrenceIndex) { occurrenceIndex.on(date.plusDays(1)) }
    val resolvedDay = remember(occurrenceIndex) { occurrenceIndex.resolve(date) }
    // Record on exposure so leaving before the timeout cannot replay a tip on every visit.
    var activeId by remember(date) { mutableStateOf<String?>(null) }
    var seen by remember(date) { mutableStateOf(emptySet<String>()) }
    val stored = prefs.dismissedScheduleBanners.dismissedFor(date)
    val tip = remember(instant, courses, today, tomorrowCourses, resolvedDay, state.timingProfile, start, overrides, holidays, settings, stored, seen, activeId, suppressUpcomingClass) {
        val exclude = stored + seen
        resolveScheduleBannerTip(
            instant, courses, state.timingProfile, start, overrides, holidays, settings,
            dismissedIds = activeId?.let { exclude - it } ?: exclude,
            suppressUpcomingClass = suppressUpcomingClass,
            todayCourses = today,
            tomorrowCourses = tomorrowCourses,
            resolvedDay = resolvedDay,
        )
    }
    LaunchedEffect(tip?.id) {
        activeId = tip?.id
        if (tip != null) {
            seen = seen + tip.id
            onShown(date, tip.id)
        }
    }
    ScheduleHintBanner(
        tip = tip,
        display = prefs.scheduleDisplay,
        onOpenCourse = { course, targetDate ->
            details.request.value = CourseDetailRequest(listOf(course), targetDate)
        },
        onDismiss = { if (activeId == it.id) activeId = null },
        modifier = modifier.fillMaxWidth().clipToBounds(),
    )
}
