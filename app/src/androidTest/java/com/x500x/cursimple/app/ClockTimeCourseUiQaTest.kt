package com.x500x.cursimple.app

import android.graphics.Bitmap
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.Density
import androidx.test.platform.app.InstrumentationRegistry
import com.x500x.cursimple.app.theme.ClassScheduleTheme
import com.x500x.cursimple.core.data.ThemeAccent
import com.x500x.cursimple.core.data.ThemeMode
import com.x500x.cursimple.core.data.AppLanguage
import com.x500x.cursimple.core.data.AppLocale
import com.x500x.cursimple.core.kernel.model.ClassSlotTime
import com.x500x.cursimple.core.kernel.model.CourseCategory
import com.x500x.cursimple.core.kernel.model.CourseDetailField
import com.x500x.cursimple.core.kernel.model.CourseItem
import com.x500x.cursimple.core.kernel.model.CourseTimeSlot
import com.x500x.cursimple.core.kernel.model.ScheduleEvent
import com.x500x.cursimple.core.kernel.model.TermTimingProfile
import com.x500x.cursimple.core.kernel.time.BeijingTime
import com.x500x.cursimple.feature.schedule.ScheduleScreen
import com.x500x.cursimple.feature.schedule.AddCourseDialog
import com.x500x.cursimple.feature.schedule.ScheduleUiState
import com.x500x.cursimple.feature.schedule.ScheduleViewMode
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import java.io.File
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters
import com.x500x.cursimple.feature.schedule.R as ScheduleR

/** Opt-in QA for typed course times and picked-week events; in-memory data only. */
class ClockTimeCourseUiQaTest {
    @get:Rule val compose = createComposeRule()
    private val instrumentation get() = InstrumentationRegistry.getInstrumentation()
    private val args get() = InstrumentationRegistry.getArguments()
    private val context get() = instrumentation.targetContext
    private val releaseLanguage get() = AppLanguage.entries.firstOrNull {
        it != AppLanguage.System && it.tag == args.getString("releaseShotLanguage")
    }
    private val localizedContext by lazy { releaseLanguage?.let { AppLocale.wrap(context, it) } ?: context }
    private fun text(id: Int) = localizedContext.getString(id)
    private fun sample(english: String, chinese: String, traditional: String) = when (releaseLanguage) {
        AppLanguage.Chinese -> chinese
        AppLanguage.TraditionalChinese -> traditional
        else -> english
    }

    private val today = BeijingTime.today()
    private val monday = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
    private val timing = TermTimingProfile(monday.toString(), listOf(
        ClassSlotTime(1, 2, "08:00", "09:40", "1–2"), ClassSlotTime(3, 4, "10:10", "11:50", "3–4"),
        ClassSlotTime(5, 6, "14:00", "15:40", "5–6"), ClassSlotTime(7, 8, "16:10", "17:50", "7–8")))
    private val regular = CourseItem("regular", "Regular course", location = "A101",
        weeks = (1..16).toList(), time = CourseTimeSlot(1, 1, 2))
    private val lunch = CourseItem("lunch", "Lunch seminar", location = "B202",
        weeks = (1..16).toList(), time = CourseTimeSlot(1, 3, 4),
        reminderStartTime = "12:10", reminderEndTime = "13:30")
    private val event = ScheduleEvent("meet", "Group meeting", date = monday.plusDays(2).toString(),
        startTime = "12:30", endTime = "13:15",
        weekDates = listOf(monday.plusDays(2), monday.plusDays(16)).map { it.toString() })

    @Test fun weekViewPlacesTypedCourseAtItsClockTime() {
        assumeTrue(args.getString("clockTimeQa") == "true")
        show(ScheduleViewMode.Week)
        save("week")
        // Truncation shrinks the visible text, so match what is on screen rather than the full title.
        val lunchTop = node("Lunch").fetchSemanticsNode().boundsInRoot.top
        val regularTop = node("Regular").fetchSemanticsNode().boundsInRoot.top
        assertTrue("lunch band $lunchTop must sit below the 1–2 band $regularTop", lunchTop > regularTop)
    }

    @Test fun dayViewPlacesTypedCourseAtItsClockTime() {
        assumeTrue(args.getString("clockTimeQa") == "true")
        show(ScheduleViewMode.Day)
        save("day")
        node(lunch.title).assertIsDisplayed()
        // The rail already shows the typed clock time; a period badge would point at the wrong period.
        compose.onAllNodesWithText(context.getString(ScheduleR.string.schedule_period_compact, 1)).assertCountEquals(1)
        compose.onAllNodesWithText(context.getString(ScheduleR.string.schedule_period_compact, 3)).assertCountEquals(0)
        save("day")
    }

    @Test fun eventEditorOffersPickedWeeks() {
        assumeTrue(args.getString("clockTimeQa") == "true")
        var saved: ScheduleEvent? = null
        show(ScheduleViewMode.Week, onSaveEvent = { saved = it }, showWeekEvents = true)
        node(event.title).performClick()
        save("event-detail")
        compose.onNode(hasClickAction() and hasText(text(ScheduleR.string.schedule_action_edit))).performClick()
        compose.onNodeWithTag("event-repeat-weeks").performScrollTo().assertIsSelected()
        save("event-editor")
        compose.onNodeWithTag("event-repeat-weekly").performClick()
        save("event-editor-weekly")
        compose.onNodeWithTag("event-repeat-weeks").performClick()
        compose.onNode(hasClickAction() and hasText(text(ScheduleR.string.schedule_week_custom_edit)))
            .performScrollTo().performClick()
        save("event-weeks-matrix")
        compose.onAllNodes(hasClickAction() and hasText("5")).onLast().performClick()
        compose.onAllNodes(hasClickAction() and hasText(text(ScheduleR.string.schedule_action_save))).onLast().performClick()
        compose.onNode(hasClickAction() and hasText(text(ScheduleR.string.schedule_action_save))).performClick()
        compose.runOnIdle {
            val result = requireNotNull(saved)
            assertEquals(listOf(monday.plusDays(2), monday.plusDays(16), monday.plusDays(30)).map { it.toString() },
                result.weekDates)
        }
    }

    @Test fun quickAddOffersClockTime() {
        assumeTrue(args.getString("clockTimeQa") == "true")
        var added: CourseItem? = null
        show(ScheduleViewMode.Week, onAdd = { added = it })
        node(regular.title).performTouchInput { longClick() }
        compose.onNodeWithText(text(ScheduleR.string.schedule_course_action_add_at_position)).performScrollTo().performClick()
        compose.onNodeWithText(text(ScheduleR.string.schedule_course_time_by_clock)).performScrollTo().performClick()
        compose.onNodeWithText(text(ScheduleR.string.schedule_course_clock_hint)).performScrollTo()
        save("quick-add-by-time")
        for ((label, value) in listOf(ScheduleR.string.schedule_course_name_label to "Typed course",
            ScheduleR.string.schedule_week_start_label to "1", ScheduleR.string.schedule_week_end_label to "1")) {
            compose.onNode(hasSetTextAction() and hasText(text(label))).performScrollTo().performTextReplacement(value)
        }
        compose.onNode(hasClickAction() and hasText(text(ScheduleR.string.schedule_action_save))).performClick()
        compose.runOnIdle {
            val result = requireNotNull(added)
            assertNotNull(result.reminderStartTime)
            assertNotNull(result.reminderEndTime)
        }
    }

    @Test fun courseFormSavesIndependentPeriodsAcrossMonths() {
        assumeTrue(args.getString("clockTimeQa") == "true")
        val termStart = LocalDate.of(2026, 9, 7)
        val targetDate = termStart.plusDays(9)
        val laterWednesday = LocalDate.of(2026, 10, 7)
        val friday = LocalDate.of(2026, 10, 2)
        val occupiedTitle = sample("Studio already booked", "设计实验", "設計實驗")
        val studioLabel = sample("Studio block", "工作坊", "工作坊")
        val morningLabel = sample("Morning lab", "上午实验", "上午實驗")
        var added = emptyList<CourseItem>()
        compose.setContent {
            val dark = args.getString("qaDark") == "true"
            CompositionLocalProvider(
                LocalContext provides localizedContext,
                LocalConfiguration provides localizedContext.resources.configuration,
                LocalResources provides localizedContext.resources,
            ) {
                ClassScheduleTheme(
                    themeMode = if (dark) ThemeMode.Dark else ThemeMode.Light,
                    themeAccent = if (dark) ThemeAccent.Blue else ThemeAccent.Green,
                ) {
                    AddCourseDialog(
                        onDismiss = {},
                        onConfirm = { error("Expected one batch") },
                        onConfirmBatch = { added = it },
                        termStartDate = termStart,
                        maxWeekCount = 18,
                        defaultDate = targetDate.minusDays(1),
                        existingCourses = listOf(CourseItem("occupied", occupiedTitle,
                            weeks = listOf(5), time = CourseTimeSlot(3, 3, 4))),
                        slotTimes = listOf(
                            ClassSlotTime(1, 2, "08:00", "09:40", morningLabel),
                            ClassSlotTime(3, 4, "10:10", "11:50", studioLabel),
                        ),
                    )
                }
            }
        }
        compose.onNode(hasSetTextAction() and hasText(text(ScheduleR.string.schedule_course_name_label)))
            .performScrollTo().performTextReplacement(sample("Design workshop", "设计工作坊", "設計工作坊"))
        compose.onNodeWithTag("course-by-date").performScrollTo().performClick()
        compose.onNode(hasClickAction() and hasText(text(ScheduleR.string.schedule_course_pick_dates)))
            .performScrollTo().performClick()
        compose.onNodeWithTag("calendar-day-$targetDate").performClick()
        compose.onNodeWithTag("calendar-day-$targetDate").assertIsSelected()
        compose.onNodeWithTag("calendar-next-month").performClick()
        compose.onNodeWithTag("calendar-day-$laterWednesday").performClick()
        compose.onNodeWithTag("calendar-day-$friday").performClick()
        compose.onNodeWithTag("calendar-day-$laterWednesday").assertIsSelected()
        compose.onNodeWithTag("calendar-day-$friday").assertIsSelected()
        save("course-date-picker")
        compose.onNodeWithTag("calendar-prev-month").performClick()
        compose.onNodeWithTag("calendar-day-$targetDate").assertIsSelected()
        compose.onAllNodes(hasClickAction() and hasText(text(ScheduleR.string.schedule_action_save))).onLast().performClick()
        compose.onNodeWithTag("calendar-month-picker").assertDoesNotExist()
        compose.onNodeWithText(occupiedTitle, substring = true).assertDoesNotExist()
        compose.onNodeWithTag("course-edit-date-$laterWednesday").performScrollTo().performClick().assertIsSelected()
        compose.onNode(hasClickAction() and hasText(text(ScheduleR.string.schedule_node_start_label)))
            .performScrollTo().performClick()
        save("course-named-period-picker")
        compose.onNode(hasClickAction() and hasText(studioLabel)).performClick()
        compose.onNodeWithText(occupiedTitle, substring = true).performScrollTo().assertIsDisplayed()
        if (releaseLanguage != null) save("course-assigned-periods")
        compose.onNode(hasClickAction() and hasText(text(ScheduleR.string.schedule_action_save))).performClick()
        compose.runOnIdle {
            assertEquals(3, added.map { it.id }.distinct().size)
            assertEquals(
                mapOf(CourseTimeSlot(3, 1, 2) to listOf(2), CourseTimeSlot(3, 3, 4) to listOf(5),
                    CourseTimeSlot(5, 1, 2) to listOf(4)),
                added.associate { it.time to it.weeks },
            )
        }
    }

    @Test fun copyingAnExamPreservesItsDetailsAndCreatesANewCourse() {
        assumeTrue(args.getString("clockTimeQa") == "true")
        val source = regular.copy(category = CourseCategory.Exam, teacher = "Test teacher",
            details = listOf(CourseDetailField("Notes", "Bring your calculator")), colorArgb = 0xFFCDDDFF)
        val targetDate = monday.plusDays(2)
        var added: CourseItem? = null
        show(ScheduleViewMode.Week, onAdd = { added = it }, initialCourses = listOf(source))
        node(source.title).performTouchInput { longClick() }
        compose.onNodeWithText(text(ScheduleR.string.schedule_course_action_copy)).performScrollTo().performClick()
        compose.onNode(hasClickAction() and hasText(text(ScheduleR.string.schedule_course_pick_dates)))
            .performScrollTo().performClick()
        if (targetDate.month != today.month) {
            val direction = if (targetDate.isAfter(today)) "next" else "prev"
            compose.onNodeWithTag("calendar-$direction-month").performClick()
        }
        compose.onNodeWithTag("calendar-day-$targetDate").performClick()
        compose.onAllNodes(hasClickAction() and hasText(text(ScheduleR.string.schedule_action_save))).onLast().performClick()
        compose.onNodeWithTag("add-course-save").performClick()
        compose.runOnIdle {
            val copy = requireNotNull(added)
            assertNotEquals(source.id, copy.id)
            assertEquals(source.copy(id = copy.id, weeks = listOf(1), time = CourseTimeSlot(3, 1, 2)), copy)
        }
        compose.onNode(hasTestTag("schedule-course-${source.id}") and
            hasAnyAncestor(hasTestTag("schedule-current-week"))).assertIsDisplayed()
    }

    @Test fun dateHeaderShowsTheEventCountAtLargeFontSizes() {
        assumeTrue(args.getString("clockTimeQa") == "true")
        val events = (1..12).map { index ->
            event.copy(id = "badge-event-$index", title = "Event $index", weekDates = emptyList())
        }
        show(ScheduleViewMode.Week, initialEvents = events)
        val badge = hasTestTag("schedule-day-event-count") and hasAnyDescendant(hasText("9+"))
        val matches = compose.onAllNodes(badge, useUnmergedTree = true)
        assertTrue(matches.fetchSemanticsNodes().indices.any { matches[it].isDisplayed() })
        save("date-event-badge")
    }

    @Test fun quickAddCanChooseADifferentDateAndPeriod() {
        assumeTrue(args.getString("clockTimeQa") == "true")
        var added: CourseItem? = null
        val targetDate = monday.plusDays(8)
        show(ScheduleViewMode.Week, onAdd = { added = it })
        node(regular.title).performTouchInput { longClick() }
        compose.onNodeWithText(text(ScheduleR.string.schedule_course_action_add_at_position))
            .performScrollTo().performClick()
        compose.onNode(hasSetTextAction() and hasText(text(ScheduleR.string.schedule_course_name_label)))
            .performScrollTo().performTextReplacement("Quick one-day course")
        compose.onNodeWithTag("course-by-date").performScrollTo().performClick()
        compose.onNode(hasClickAction() and hasText(text(ScheduleR.string.schedule_course_pick_dates)))
            .performScrollTo().performClick()
        if (monday.month != targetDate.month) {
            compose.onNodeWithTag("calendar-next-month").performClick()
        }
        compose.onNodeWithTag("calendar-day-$targetDate").performClick()
        compose.onNode(hasClickAction() and hasText(text(ScheduleR.string.schedule_action_save)) and isEnabled()).performClick()
        compose.onNode(hasClickAction() and hasText(text(ScheduleR.string.schedule_node_start_label)))
            .performScrollTo().performClick()
        val period = compose.onNodeWithTag("course-period-option-5-6", useUnmergedTree = true)
        if (!period.isDisplayed()) period.performScrollTo()
        period.performClick()
        compose.onNode(hasClickAction() and hasText(text(ScheduleR.string.schedule_action_save))).performClick()
        compose.runOnIdle {
            assertEquals(listOf(2), requireNotNull(added).weeks)
            assertEquals(CourseTimeSlot(2, 5, 6), requireNotNull(added).time)
        }
    }

    @Test fun quickAddRepeatsOnAllSelectedWeekdays() {
        assumeTrue(args.getString("clockTimeQa") == "true")
        val added = mutableListOf<CourseItem>()
        show(ScheduleViewMode.Week, onAdd = { added.add(it) })
        node(regular.title).performTouchInput { longClick() }
        compose.onNodeWithText(text(ScheduleR.string.schedule_course_action_add_at_position))
            .performScrollTo().performClick()
        compose.onNode(hasSetTextAction() and hasText(text(ScheduleR.string.schedule_course_name_label)))
            .performScrollTo().performTextReplacement("Repeat on two days")
        compose.onNodeWithTag("course-weeks-fill-term").performScrollTo().performClick()
        compose.onNode(hasSetTextAction() and hasText(text(ScheduleR.string.schedule_week_end_label)))
            .performScrollTo().performTextReplacement("4")
        compose.onNodeWithTag("course-day-3").performScrollTo().performClick().assertIsOn()
        compose.onNodeWithTag("course-day-5").performScrollTo().performClick().assertIsOn()
        compose.onNodeWithTag("course-day-3").performClick().assertIsOff()
        compose.onNodeWithTag("course-day-1").assertIsOn()
        compose.onNode(hasClickAction() and hasText(text(ScheduleR.string.schedule_action_save))).performClick()
        compose.runOnIdle {
            assertEquals(listOf(1, 5), added.map { it.time.dayOfWeek })
            assertEquals(listOf((1..4).toList(), (1..4).toList()), added.map { it.weeks })
        }
    }

    private fun show(
        mode: ScheduleViewMode,
        onAdd: (CourseItem) -> Unit = {},
        onSaveEvent: (ScheduleEvent) -> Unit = {},
        initialCourses: List<CourseItem> = listOf(regular, lunch),
        initialEvents: List<ScheduleEvent> = listOf(event),
        showWeekEvents: Boolean = false,
    ) {
        val courses = mutableStateOf(initialCourses)
        compose.setContent {
            ClassScheduleTheme(themeMode = if (args.getString("qaDark") == "true") ThemeMode.Dark else ThemeMode.Light,
                themeAccent = ThemeAccent.Green) {
                CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density,
                    args.getString("qaFontScale")?.toFloatOrNull() ?: 1f)) {
                    ScheduleScreen(state = ScheduleUiState(initialized = true, timingProfile = timing,
                        manualCourses = courses.value, events = initialEvents),
                        onAddManualCourse = { onAdd(it); courses.value = courses.value + it },
                        onSaveCourse = {}, onSaveEvent = onSaveEvent,
                        onCreateCourseReminder = { _, _, _ -> }, onMuteExamReminder = {}, onRestoreExamReminder = {},
                        onRemoveReminderRule = {}, onRemoveManualCourse = {}, onCreateBulkReminder = { _, _, _ -> },
                        onPrevWeek = {}, onNextWeek = {}, onPrevDay = {}, onNextDay = {}, onResetDay = {},
                        onOpenPluginMarket = {}, overrideTermStart = monday, viewMode = mode, showEvents = showWeekEvents,
                        weekOffset = 0, minWeekOffset = 0, maxWeekOffset = 16, termWeekCount = 16,
                        onWeekOffsetChange = {}, onAddWeek = {},
                        dayOffset = ChronoUnit.DAYS.between(today, monday).toInt())
                }
            }
        }
        compose.waitForIdle()
    }

    // The pager also composes the neighbouring pages, so pick the copy that is on screen.
    private fun node(title: String): SemanticsNodeInteraction {
        val all = compose.onAllNodesWithText(title, substring = true)
        return (0 until all.fetchSemanticsNodes().size).map { all[it] }.firstOrNull { it.isDisplayed() } ?: all.onFirst()
    }

    private fun save(name: String) {
        compose.waitForIdle()
        Thread.sleep(400)
        val bitmap = checkNotNull((1..5).firstNotNullOfOrNull {
            instrumentation.uiAutomation.takeScreenshot() ?: run { Thread.sleep(300); null }
        })
        val file = File(context.filesDir, "clock-time/${args.getString("qaVariant") ?: "normal"}/$name.png")
        file.parentFile?.mkdirs()
        file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }; bitmap.recycle()
    }
}
