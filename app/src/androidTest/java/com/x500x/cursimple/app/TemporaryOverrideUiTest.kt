package com.x500x.cursimple.app

import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.unit.dp
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.text.TextLayoutResult
import androidx.test.platform.app.InstrumentationRegistry
import com.x500x.cursimple.R
import com.x500x.cursimple.app.theme.ClassScheduleTheme
import com.x500x.cursimple.core.data.InactiveCourseDisplayMode
import com.x500x.cursimple.core.data.ScheduleDisplayPreferences
import com.x500x.cursimple.core.data.ThemeAccent
import com.x500x.cursimple.core.data.ThemeMode
import com.x500x.cursimple.core.kernel.model.ClassSlotTime
import com.x500x.cursimple.core.kernel.model.CourseItem
import com.x500x.cursimple.core.kernel.model.CourseTimeSlot
import com.x500x.cursimple.core.kernel.model.TemporaryScheduleOverride
import com.x500x.cursimple.core.kernel.model.TemporaryScheduleOverrideType
import com.x500x.cursimple.core.kernel.model.TermTimingProfile
import com.x500x.cursimple.core.kernel.time.BeijingTime
import com.x500x.cursimple.feature.schedule.CourseDetailDialog
import com.x500x.cursimple.feature.schedule.ScheduleScreen
import com.x500x.cursimple.feature.schedule.ScheduleUiState
import com.x500x.cursimple.feature.schedule.ScheduleViewMode
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import java.io.File
import java.time.LocalDate
import com.x500x.cursimple.feature.schedule.R as ScheduleR

class TemporaryOverrideUiTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private val instrumentation get() = InstrumentationRegistry.getInstrumentation()
    private val context get() = compose.activity
    private val termStart = LocalDate.of(2026, 9, 7)
    private val source = LocalDate.of(2026, 12, 10)
    private val destination = LocalDate.of(2026, 12, 24)
    private val slots = (1..5).map { index -> ClassSlotTime(index, index, "${index + 7}:00", "${index + 7}:45") }
        .map { it.copy(startTime = it.startTime.padStart(5, '0'), endTime = it.endTime.padStart(5, '0')) }
    private val timing = TermTimingProfile(termStart.toString(), slots)
    private val course = CourseItem(
        "logic", "可编程逻辑", time = CourseTimeSlot(4, 1, 1), weeks = (13..15).toList(),
        location = "通用教室", weekLocations = mapOf(14 to "实验楼 110"), weekTeachers = mapOf(14 to "张老师"),
    )
    private val dark get() = InstrumentationRegistry.getArguments().getString("overrideDark") == "true"
    @org.junit.Before fun enableDrawing() {
        if (android.os.Build.VERSION.SDK_INT >= 33) {
            instrumentation.runOnMainSync { android.graphics.HardwareRenderer.setDrawingEnabled(true) }
        }
    }

    @After fun clearClock() { BeijingTime.setForcedNow(null) }

    @Test fun movedCourseIsActiveWhenOtherWeeksAreHidden() {
        val move = TemporaryScheduleOverride(
            id = "move", type = TemporaryScheduleOverrideType.MoveCourse,
            sourceDate = source.toString(), targetDate = destination.toString(), moveCourseId = course.id,
            moveToStartNode = 1, moveToEndNode = 1,
        )
        BeijingTime.setForcedNow(destination.minusDays(14).atTime(12, 0))
        compose.setContent {
            LocalizedTheme {
                ScheduleScreen(
                    state = ScheduleUiState(initialized = true, timingProfile = timing, manualCourses = listOf(course)),
                    onCreateCourseReminder = { _, _, _ -> }, onMuteExamReminder = {}, onRestoreExamReminder = {},
                    onRemoveReminderRule = {}, onRemoveManualCourse = {}, onCreateBulkReminder = { _, _, _ -> },
                    onPrevWeek = {}, onNextWeek = {}, onPrevDay = {}, onNextDay = {}, onResetDay = {},
                    onOpenPluginMarket = {}, overrideTermStart = termStart, viewMode = ScheduleViewMode.Week,
                    weekOffset = 2, minWeekOffset = -13, maxWeekOffset = 6, termWeekCount = 20,
                    temporaryScheduleOverrides = listOf(move),
                    scheduleDisplay = ScheduleDisplayPreferences(
                        totalScheduleDisplayEnabled = true, inactiveCourseDisplayMode = InactiveCourseDisplayMode.Hidden,
                    ),
                )
            }
        }
        val moved = compose.onNode(hasTestTag("schedule-course-${course.id}") and
            hasAnyAncestor(hasTestTag("schedule-current-week")), useUnmergedTree = true)
        moved.assertIsDisplayed()
        moved.assert(SemanticsMatcher.expectValue(
            SemanticsProperties.StateDescription, context.getString(ScheduleR.string.schedule_moved_description),
        ))
        capture("week-16")
        moved.performClick()
        compose.onNodeWithText(context.getString(ScheduleR.string.schedule_status_week_active, 16)).assertIsDisplayed()
        capture("week-16-detail")
        listOf("实验楼 110", "张老师").forEach { value ->
            val layouts = mutableListOf<TextLayoutResult>()
            compose.onNodeWithText(value).performScrollTo().assertIsDisplayed()
                .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
            assertEquals("Unexpected wrapping for $value", 1, layouts.single().lineCount)
        }
        val badge = context.getString(ScheduleR.string.schedule_course_override_badge)
        compose.onAllNodesWithText(badge).assertCountEquals(2)
        val unset = context.getString(ScheduleR.string.schedule_metadata_unset)
        listOf(course.location, unset).forEach { baseValue ->
            compose.onNodeWithText(context.getString(ScheduleR.string.schedule_course_override_default, baseValue))
                .assertDoesNotExist()
        }
        capture("week-16-metadata")
    }

    @Test fun ordinaryCourseDetailsShowBaseValuesWithoutOverrideBadges() {
        compose.setContent {
            LocalizedTheme {
                CourseDetailDialog(
                    courses = listOf(course),
                    timingProfile = timing,
                    visibleWeekNumber = 15,
                    isManual = { true },
                    targetDate = source.plusWeeks(1),
                    termStartDate = termStart,
                    onDismiss = {},
                    onSetReminder = {},
                    onDelete = {},
                )
            }
        }
        compose.onNodeWithText(course.location).performScrollTo().assertIsDisplayed()
        val unset = context.getString(ScheduleR.string.schedule_metadata_unset)
        compose.onNodeWithText(unset).performScrollTo().assertIsDisplayed()
        compose.onNodeWithText(context.getString(ScheduleR.string.schedule_course_override_badge)).assertDoesNotExist()
        compose.onNodeWithText("实验楼 110").assertDoesNotExist()
        compose.onNodeWithText("张老师").assertDoesNotExist()
        capture("week-15-metadata")
    }

    @Test fun courseDetailsListSpecificWeeksForShortSchedules() {
        val weeks = mutableStateOf(listOf(14))
        compose.setContent {
            LocalizedTheme {
                val firstWeek = weeks.value.min()
                CourseDetailDialog(
                    courses = listOf(course.copy(weeks = weeks.value)),
                    timingProfile = timing,
                    visibleWeekNumber = firstWeek,
                    isManual = { true },
                    targetDate = termStart.plusWeeks(firstWeek.toLong() - 1).plusDays(3),
                    termStartDate = termStart,
                    onDismiss = {},
                    onSetReminder = {},
                    onDelete = {},
                )
            }
        }
        val separator = context.getString(ScheduleR.string.schedule_weeks_detail_separator)
        val shortSchedules = listOf(
            listOf(1, 1) to listOf(1),
            listOf(14) to listOf(14),
            listOf(15, 13, 13) to listOf(13, 15),
            listOf(2, 4) to listOf(2, 4),
        )
        shortSchedules.forEach { (stored, displayed) ->
            compose.runOnIdle { weeks.value = stored }
            val expected = context.resources.getQuantityString(
                ScheduleR.plurals.schedule_weeks_detail_explicit,
                displayed.size,
                displayed.joinToString(separator),
            )
            compose.onNode(
                hasAnyAncestor(hasTestTag("course-detail-facts")) and hasText(expected),
            ).performScrollTo().assertIsDisplayed()
            if (displayed == listOf(1)) capture("single-week")
            if (displayed == listOf(2, 4)) capture("explicit-weeks")
        }
        val paritySchedules = listOf(
            listOf(1, 3, 5) to ScheduleR.string.schedule_weeks_detail_odd,
            listOf(2, 4, 6) to ScheduleR.string.schedule_weeks_detail_even,
        )
        paritySchedules.forEach { (scheduledWeeks, summaryRes) ->
            compose.runOnIdle { weeks.value = scheduledWeeks }
            val expected = context.getString(summaryRes, scheduledWeeks.first(), scheduledWeeks.last(), scheduledWeeks.size)
            compose.onNodeWithText(expected).performScrollTo().assertIsDisplayed()
            if (summaryRes == ScheduleR.string.schedule_weeks_detail_odd) capture("odd-weeks-summary")
        }
    }

    @Test fun courseImportSummaryUsesOneNumberForOnePeriod() {
        compose.setContent {
            LocalizedTheme {
                androidx.compose.foundation.layout.Column {
                    com.x500x.cursimple.app.ai.AiCourseSummary(course.copy(weeks = listOf(1, 1)))
                    com.x500x.cursimple.app.ai.AiCourseSummary(
                        course.copy(time = course.time.copy(endNode = 2), weeks = listOf(1, 2)),
                    )
                }
            }
        }
        val onePeriod = context.getString(ScheduleR.string.schedule_node_single, 1)
        val twoPeriods = context.getString(ScheduleR.string.schedule_node_range, 1, 2)
        compose.onNodeWithText(onePeriod, substring = true).assertIsDisplayed()
        compose.onNodeWithText(twoPeriods, substring = true).assertIsDisplayed()
        compose.onNodeWithText("1-1", substring = true).assertDoesNotExist()
        compose.onNodeWithText("1–1", substring = true).assertDoesNotExist()
        capture("import-single-period")
    }

    @Test fun weekAndCalendarSelectSourceAndDestinationAndPreviewTheResult() {
        BeijingTime.setForcedNow(source.atTime(12, 0))
        var saved: TemporaryScheduleOverride? = null
        compose.setContent {
            LocalizedTheme {
                androidx.compose.foundation.layout.Column(
                    Modifier.fillMaxSize().background(androidx.compose.material3.MaterialTheme.colorScheme.background)
                        .verticalScroll(rememberScrollState()).padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    TemporaryOverrideSettingsSection(
                        overrides = emptyList(), onUpsert = { saved = it }, onRemove = {}, onClear = {},
                        courses = listOf(course), timingProfile = timing, termStartDate = termStart, termWeekCount = 20,
                    )
                }
            }
        }
        text(R.string.settings_override_source_day).performClick()
        compose.onNodeWithTag("override-day-$source").performScrollTo().performClick()
        compose.onNodeWithText(course.title).assertIsDisplayed()
        capture("source-by-week")
        text(R.string.settings_override_by_date).performClick()
        compose.onNodeWithTag("calendar-day-${source.minusDays(1)}").performScrollTo().performClick().assertIsSelected()
        compose.onNodeWithTag("calendar-day-$source").performScrollTo().performClick().assertIsSelected()
        capture("source-by-date")
        text(R.string.settings_confirm).performClick()
        text(R.string.settings_override_target_makeup).performScrollTo().performClick()
        compose.onNodeWithTag("override-day-$source").performScrollTo().performClick()
        text(R.string.settings_confirm).performClick()
        text(R.string.settings_override_same_day).performScrollTo().assertIsDisplayed()
        text(R.string.settings_override_add).assertIsNotEnabled()
        text(R.string.settings_override_target_makeup).performScrollTo().performClick()
        compose.onNodeWithTag("override-week-menu").performClick()
        compose.onNodeWithTag("override-pick-week-16").performScrollTo().performClick()
        compose.onNodeWithTag("override-day-$destination").performScrollTo().performClick()
        text(R.string.settings_confirm).performClick()
        compose.onNodeWithTag("override-date-picker").assertDoesNotExist()
        compose.onNodeWithTag("override-destination-preview").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("实验楼 110", substring = true).assertIsDisplayed()
        capture("destination-preview")
        text(R.string.settings_override_target_makeup).performScrollTo().performClick()
        text(R.string.settings_cancel).performClick()
        compose.onNodeWithTag("override-destination-preview").performScrollTo().assertIsDisplayed()
        text(R.string.settings_override_add).performScrollTo().performClick()
        compose.runOnIdle {
            assertEquals(source.toString(), saved?.sourceDate)
            assertEquals(destination.toString(), saved?.targetDate)
        }
    }

    @Test fun notificationTabIsFirstAndSelectedOnEntry() {
        compose.setContent {
            LocalizedTheme {
                RemindersScreen(
                    classNotice = com.x500x.cursimple.core.data.ClassNoticePreferences(),
                    onClassNoticeEnabledChange = {}, onClassNoticeAdvanceMinutesChange = {},
                    onClassNoticeHeadsUpChange = {}, onClassNoticeLockScreenChange = {}, onClassNoticeFocusChange = {},
                    onClassNoticeSkinChange = {}, onClassNoticeAnimationChange = {}, onClassNoticeBlurChange = {},
                    onClassNoticeBlurStrengthChange = {}, onClassNoticeBannerDurationChange = {},
                    alarmsContent = { androidx.compose.material3.Text("QA alarm content", modifier = it) },
                )
            }
        }
        val notice = text(R.string.reminders_tab_notice)
        val alarms = text(R.string.reminders_tab_alarms)
        notice.assertIsSelected()
        alarms.assertIsNotSelected()
        org.junit.Assert.assertTrue(notice.fetchSemanticsNode().boundsInRoot.left < alarms.fetchSemanticsNode().boundsInRoot.left)
        capture("reminder-tabs")
        alarms.performClick().assertIsSelected()
        compose.onNodeWithText("QA alarm content").assertIsDisplayed()
        notice.performClick().assertIsSelected()
    }

    @Test fun dragFromOriginalDateToDestinationPeriod() {
        var saved: Pair<LocalDate, LocalDate>? = null
        var period: Pair<Int, Int>? = null
        compose.setContent {
            LocalizedTheme {
                com.x500x.cursimple.feature.schedule.CourseSwapScreen(
                    sourceDate = source, destinationDate = destination, timingProfile = timing, termStartDate = termStart,
                    allCourses = listOf(course), overrides = emptyList(),
                    holidayCalendar = com.x500x.cursimple.core.kernel.model.HolidayCalendarSettings.NONE,
                    onPickSourceDate = {}, onPickDestinationDate = {}, onBack = {},
                    onMove = { _, from, to, startNode, endNode ->
                        saved = from to to
                        period = startNode to endNode
                    },
                )
            }
        }
        compose.onNodeWithText(context.getString(ScheduleR.string.schedule_swap_source_date)).assertIsDisplayed()
        compose.onNodeWithText(context.getString(ScheduleR.string.schedule_swap_destination_date)).assertIsDisplayed()
        val card = compose.onNodeWithTag("course-swap-course-${course.id}")
        val origin = card.fetchSemanticsNode().boundsInRoot
        val target = compose.onNodeWithTag("course-swap-destination-2").fetchSemanticsNode().boundsInRoot
        card.performTouchInput {
            down(center)
            advanceEventTime(viewConfiguration.longPressTimeoutMillis + 100)
            moveTo(center + Offset(target.center.x - origin.center.x, target.center.y - origin.center.y))
            up()
        }
        compose.onNodeWithText(context.getString(ScheduleR.string.schedule_swap_confirm_title)).assertIsDisplayed()
        capture("drag-confirmation")
        compose.onNodeWithText(context.getString(ScheduleR.string.schedule_swap_confirm_action)).performClick()
        compose.runOnIdle {
            assertEquals(source to destination, saved)
            assertEquals(2 to 2, period)
        }
    }

    @androidx.compose.runtime.Composable
    private fun LocalizedTheme(content: @androidx.compose.runtime.Composable () -> Unit) {
        ClassScheduleTheme(if (dark) ThemeMode.Dark else ThemeMode.Light, if (dark) ThemeAccent.Blue else ThemeAccent.Green, content = content)
    }

    private fun text(id: Int) = compose.onNodeWithText(context.getString(id))

    private fun capture(name: String) {
        compose.waitForIdle()
        instrumentation.waitForIdleSync()
        Thread.sleep(300)
        val file = File(instrumentation.targetContext.filesDir, "override-qa/${if (dark) "dark" else "light"}/$name.png")
        file.parentFile?.mkdirs()
        val bitmap = instrumentation.uiAutomation.takeScreenshot() ?: return
        file.outputStream().use { bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
        bitmap.recycle()
    }
}
