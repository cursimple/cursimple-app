package com.x500x.cursimple.app

import android.content.res.Configuration
import android.os.LocaleList
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.assertTouchHeightIsEqualTo
import androidx.compose.ui.test.click
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeRight
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.x500x.cursimple.R
import com.x500x.cursimple.app.theme.ClassScheduleTheme
import com.x500x.cursimple.core.data.ClassNoticePreferences
import com.x500x.cursimple.core.data.ScheduleBannerPreferences
import com.x500x.cursimple.core.data.ThemeAccent
import com.x500x.cursimple.core.data.ThemeMode
import com.x500x.cursimple.core.data.UserPreferences
import com.x500x.cursimple.feature.schedule.ScheduleBannerHost
import com.x500x.cursimple.feature.schedule.ScheduleDetailState
import com.x500x.cursimple.core.kernel.model.ClassSlotTime
import com.x500x.cursimple.core.kernel.model.CourseItem
import com.x500x.cursimple.core.kernel.model.CourseTimeSlot
import com.x500x.cursimple.core.kernel.model.DailySchedule
import com.x500x.cursimple.core.kernel.model.HolidayCalendarSettings
import com.x500x.cursimple.core.kernel.model.TermSchedule
import com.x500x.cursimple.core.kernel.model.TermTimingProfile
import com.x500x.cursimple.feature.schedule.R as ScheduleR
import com.x500x.cursimple.feature.schedule.ScheduleScreen
import com.x500x.cursimple.feature.schedule.ScheduleUiState
import com.x500x.cursimple.feature.schedule.ScheduleViewMode
import com.x500x.cursimple.core.kernel.calendar.ChineseCalendarSignals
import com.x500x.cursimple.core.kernel.calendar.SolarTerm
import com.x500x.cursimple.core.kernel.time.BeijingTime
import com.x500x.cursimple.feature.plugin.ui.AppMotion
import com.x500x.cursimple.core.data.ScheduleDisplayPreferences
import com.x500x.cursimple.core.kernel.calendar.CalendarFestival
import androidx.compose.runtime.key
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import kotlinx.coroutines.flow.first
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.util.Locale

@RunWith(AndroidJUnit4::class)
class ScheduleBannerUiTest {
    @get:Rule val compose = createComposeRule()
    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext
    private val zhContext by lazy {
        context.createConfigurationContext(
            Configuration(context.resources.configuration).apply {
                setLocales(LocaleList(Locale.SIMPLIFIED_CHINESE))
            },
        )
    }

    @Composable
    private fun ScheduleTestTheme(
        dark: Boolean = false,
        accent: ThemeAccent = ThemeAccent.Green,
        localeContext: android.content.Context = zhContext,
        content: @Composable () -> Unit,
    ) {
        val resultRegistryOwner = checkNotNull(androidx.activity.compose.LocalActivityResultRegistryOwner.current)
        CompositionLocalProvider(
            androidx.activity.compose.LocalActivityResultRegistryOwner provides resultRegistryOwner,
            LocalContext provides localeContext,
            LocalConfiguration provides localeContext.resources.configuration,
            LocalResources provides localeContext.resources,
        ) {
            ClassScheduleTheme(if (dark) ThemeMode.Dark else ThemeMode.Light, accent, content = content)
        }
    }

    private fun capture(name: String) {
        compose.waitForIdle()
        ScreenshotCapture.save(
            ScreenshotCapture.take(),
            File(context.filesDir, "schedule-banner-qa/$name.png"),
        )
    }

    private fun sampleState(courses: List<CourseItem>): ScheduleUiState {
        val timing = TermTimingProfile(
            termStartDate = "2026-02-23",
            slotTimes = listOf(
                ClassSlotTime(1, 2, "08:00", "09:40", "1-2"),
                ClassSlotTime(3, 4, "10:00", "11:40", "3-4"),
                ClassSlotTime(5, 6, "14:00", "15:40", "5-6"),
                ClassSlotTime(7, 8, "16:00", "17:40", "7-8"),
                ClassSlotTime(9, 10, "19:00", "20:40", "9-10"),
            ),
        )
        val byDay = (1..7).map { day -> DailySchedule(day, courses.filter { it.time.dayOfWeek == day }) }
        return ScheduleUiState(
            initialized = true,
            schedule = TermSchedule(termId = "2026-1", updatedAt = "2026-03-01T00:00:00Z", dailySchedules = byDay),
            timingProfile = timing,
        )
    }

    private fun sampleCourses(): List<CourseItem> = listOf(
        CourseItem("c1", "高等数学", "李老师", "教一-201", time = CourseTimeSlot(4, 1, 2), weeks = (1..20).toList()),
        CourseItem("c2", "数据结构与算法", "王老师", "信息楼-305", time = CourseTimeSlot(4, 3, 4), weeks = (1..20).toList()),
        CourseItem("c3", "大学英语", "陈老师", "外语楼-108", time = CourseTimeSlot(2, 1, 2), weeks = (1..20).toList()),
        CourseItem("c4", "计算机网络", "张老师", "实验楼-402", time = CourseTimeSlot(5, 5, 6), weeks = (1..20).toList()),
    )

    private fun showWeekPager(addWeek: (() -> Unit)? = null, narrow: Boolean = false) {
        val state = sampleState(sampleCourses())
        compose.setContent {
            var week by remember { mutableStateOf(0) }
            ScheduleTestTheme(narrow, if (narrow) ThemeAccent.Blue else ThemeAccent.Green) {
                val density = LocalDensity.current
                CompositionLocalProvider(LocalDensity provides if (narrow) Density(density.density, 1.3f) else density) {
                    ScheduleScreen(
                        state = state, overrideTermStart = LocalDate.of(2026, 2, 23),
                        weekOffset = week, onWeekOffsetChange = { week = it },
                        minWeekOffset = 0, maxWeekOffset = 1, termWeekCount = 2, onAddWeek = addWeek,
                        scheduleDisplay = ScheduleDisplayPreferences(todayOverviewEnabled = false),
                        scheduleBanner = ScheduleBannerPreferences(enabled = false),
                        onCreateCourseReminder = { _, _, _ -> }, onMuteExamReminder = {}, onRestoreExamReminder = {},
                        onRemoveReminderRule = {}, onRemoveManualCourse = {}, onCreateBulkReminder = { _, _, _ -> },
                        onPrevWeek = {}, onNextWeek = {}, onPrevDay = {}, onNextDay = {}, onResetDay = {},
                        onOpenPluginMarket = {}, modifier = if (narrow) Modifier.width(320.dp) else Modifier.fillMaxSize(),
                    )
                }
            }
        }
    }

    @Test fun weekEdgesOnlyNotifyAfterReleaseAndDoNotQueueHints() {
        showWeekPager()
        val pager = compose.onNodeWithTag("schedule-week-pager")
        val first = compose.onNodeWithText(zhContext.getString(ScheduleR.string.schedule_edge_first_week))
        val last = compose.onNodeWithText(zhContext.getString(ScheduleR.string.schedule_edge_last_week))
        pager.performTouchInput { swipeUp() }
        first.assertDoesNotExist()
        pager.performTouchInput {
            down(center)
            moveBy(Offset(width * 0.2f, 0f))
        }
        compose.mainClock.advanceTimeBy(1_700)
        pager.performTouchInput { repeat(12) { moveBy(Offset(width * 0.02f, 0f), delayMillis = 16) } }
        first.assertDoesNotExist()
        pager.performTouchInput { up() }
        first.assertIsDisplayed()
        if (InstrumentationRegistry.getArguments().getString("edgeCapture") == "true") capture("first-week")
        pager.performTouchInput { swipeRight() }
        first.assertIsDisplayed()
        compose.mainClock.advanceTimeBy(2_000)
        first.assertDoesNotExist()
        pager.performTouchInput { swipeLeft(durationMillis = 450) }
        last.assertDoesNotExist()
        pager.performTouchInput { swipeLeft() }
        last.assertIsDisplayed()
        pager.performTouchInput { swipeRight(durationMillis = 450) }
        last.assertDoesNotExist()
        first.assertDoesNotExist()
    }

    @Test fun addWeekEdgeRespectsCancellationReversalAndTaps() {
        var additions = 0
        showWeekPager(addWeek = { additions++ }, narrow = true)
        val pager = compose.onNodeWithTag("schedule-week-pager")
        val last = compose.onNodeWithText(zhContext.getString(ScheduleR.string.schedule_edge_last_week))
        val add = compose.onNodeWithText(zhContext.getString(ScheduleR.string.schedule_add_week))
        repeat(2) { pager.performTouchInput { swipeLeft(durationMillis = 450) } }
        add.assertIsDisplayed()
        last.assertDoesNotExist()
        pager.performTouchInput {
            down(center)
            moveBy(Offset(-width * 0.25f, 0f))
            cancel()
        }
        last.assertDoesNotExist()
        pager.performTouchInput {
            down(center)
            repeat(20) { moveBy(Offset(-width * 0.02f, 0f), delayMillis = 20) }
        }
        compose.mainClock.advanceTimeBy(1_700)
        last.assertDoesNotExist()
        pager.performTouchInput { up() }
        last.assertIsDisplayed()
        if (InstrumentationRegistry.getArguments().getString("edgeCapture") == "true") capture("add-week")
        assertEquals(0, additions)
        pager.performTouchInput { click(center) }
        compose.runOnIdle { assertEquals(1, additions) }
        compose.mainClock.advanceTimeBy(2_000)
        pager.performTouchInput {
            down(center)
            moveBy(Offset(-width * 0.25f, 0f), delayMillis = 80)
            moveBy(Offset(width * 0.35f, 0f), delayMillis = 80)
            moveBy(Offset(width * 0.37f, 0f), delayMillis = 80)
            up()
        }
        last.assertDoesNotExist()
        compose.onNodeWithTag("schedule-current-week").assertIsDisplayed()
        assertEquals(1, additions)
    }

    @Test fun dayIllustrationOpensOnlyItsOwnStoryAndDismissesBackToTheSameDay() {
        val args = InstrumentationRegistry.getArguments()
        val dark = args.getString("qaDark") == "true"
        val locale = Locale.forLanguageTag(args.getString("qaLanguage") ?: "zh-CN")
        val localized = context.createConfigurationContext(Configuration(context.resources.configuration).apply {
            setLocales(LocaleList(locale))
        })
        val originalTime = kotlinx.coroutines.runBlocking {
            (context.applicationContext as ClassScheduleApplication).appContainer.userPreferencesRepository.preferencesFlow.first().debugForcedDateTime
        }
        var date by mutableStateOf(LocalDate.of(2026, 9, 25))
        var offset by mutableStateOf(0)
        val courses = sampleState(sampleCourses())
        val prefix = "info-${locale.toLanguageTag()}-$dark"
        try {
            BeijingTime.setForcedToday(date)
            compose.setContent {
                ScheduleTestTheme(dark, if (dark) ThemeAccent.Purple else ThemeAccent.Green, localized) {
                    key(date) {
                        ScheduleScreen(
                            state = courses, viewMode = ScheduleViewMode.Day, overrideTermStart = date.minusWeeks(3),
                            dayOffset = offset, onDayOffsetChange = { offset = it },
                            scheduleDisplay = ScheduleDisplayPreferences(todayOverviewEnabled = false),
                            onCreateCourseReminder = { _, _, _ -> }, onMuteExamReminder = {}, onRestoreExamReminder = {},
                            onRemoveReminderRule = {}, onRemoveManualCourse = {}, onCreateBulkReminder = { _, _, _ -> },
                            onPrevWeek = {}, onNextWeek = {}, onPrevDay = {}, onNextDay = {}, onResetDay = {},
                            onOpenPluginMarket = {}, modifier = Modifier.fillMaxSize().padding(top = 36.dp),
                        )
                    }
                }
            }
            fun button() = compose.onNodeWithTag("schedule-seasonal-$date").assertIsDisplayed().assertTouchHeightIsEqualTo(48.dp)
            fun checkStory(name: Int, story: Int, tip: Int) {
                button().performTouchInput { click() }
                compose.onNodeWithTag("seasonal-info-card").assertIsDisplayed()
                val day = java.time.format.DateTimeFormatter.ofLocalizedDate(java.time.format.FormatStyle.MEDIUM)
                    .withLocale(locale).format(date)
                compose.onNodeWithText(day, substring = true, useUnmergedTree = true).assertIsDisplayed()
                compose.onNodeWithText(localized.getString(name)).assertIsDisplayed()
                compose.onNodeWithText(localized.getString(story)).assertIsDisplayed()
                compose.onNodeWithText(localized.getString(tip)).performScrollTo().assertIsDisplayed()
                compose.onNodeWithTag("seasonal-info-close")
                    .assertContentDescriptionEquals(localized.getString(ScheduleR.string.schedule_action_close))
                    .assertTouchHeightIsEqualTo(48.dp)
                    .assertIsDisplayed()
            }
            button()
            val header = compose.onNodeWithTag("schedule-grid").captureToImage().asAndroidBitmap()
            File(context.filesDir, "schedule-banner-qa").apply { mkdirs() }
                .resolve("$prefix-header.png").outputStream().use {
                    header.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it)
                }
            checkStory(CalendarFestival.MidAutumn.nameRes, ScheduleR.string.story_mid_autumn, CalendarFestival.MidAutumn.tipRes)
            capture("$prefix-festival")
            compose.onNodeWithTag("seasonal-info-close").performTouchInput { click() }
            compose.onNodeWithTag("seasonal-info-card").assertDoesNotExist()
            button().performTouchInput { click() }
            compose.onNodeWithTag("seasonal-info-card").assertIsDisplayed()
            androidx.test.espresso.Espresso.pressBack()
            compose.onNodeWithTag("seasonal-info-card").assertDoesNotExist()
            compose.onNodeWithTag("schedule-day-pager").performTouchInput { swipeLeft(durationMillis = 450) }
            compose.waitForIdle()
            assertEquals(1, offset)
            compose.onNodeWithTag("schedule-seasonal-$date").assertDoesNotExist()
            compose.runOnIdle {
                val winter = ChineseCalendarSignals.solarTermDate(2026, SolarTerm.WinterSolstice)
                BeijingTime.setForcedToday(winter)
                date = winter
                offset = 0
            }
            checkStory(SolarTerm.WinterSolstice.nameRes, ScheduleR.string.story_winter_solstice, SolarTerm.WinterSolstice.tipRes)
            capture("$prefix-term")
            compose.onNodeWithTag("seasonal-info-close").performTouchInput { click() }
            compose.onNodeWithTag("seasonal-info-card").assertDoesNotExist()
            button()
        } finally {
            BeijingTime.setForcedNow(originalTime)
        }
    }

    @Test fun dayBorderMovesOnlyOnSpecialDatesAndSettlesWithoutBlockingSwipes() {
        val originalTime = kotlinx.coroutines.runBlocking {
            (context.applicationContext as ClassScheduleApplication).appContainer.userPreferencesRepository.preferencesFlow.first().debugForcedDateTime
        }
        try {
            checkSeasonalFrames()
        } finally {
            BeijingTime.setForcedNow(originalTime)
        }
    }

    private fun checkSeasonalFrames() {
        val winter = ChineseCalendarSignals.solarTermDate(2026, SolarTerm.WinterSolstice)
        var today by mutableStateOf(winter)
        var mode by mutableStateOf(ScheduleViewMode.Day)
        var dayOffset by mutableStateOf(0)
        var weekOffset by mutableStateOf(0)
        var enabled by mutableStateOf(true)
        val motion = AppMotion.isMotionEnabled(context)
        val args = InstrumentationRegistry.getArguments()
        val dark = args.getString("qaDark") == "true"
        val saveFrames = args.getString("seasonalQa") == "true"
        val dir = File(context.filesDir, "seasonal-qa/today-$dark-$motion")
        val state = sampleState(sampleCourses())
        fun setToday(date: LocalDate) {
            BeijingTime.setForcedToday(date)
            today = date
        }
        setToday(winter)
        compose.mainClock.autoAdvance = false
        compose.setContent {
            ScheduleTestTheme(dark, if (dark) ThemeAccent.Purple else ThemeAccent.Green) {
                key(today) {
                    ScheduleScreen(
                        state = state, viewMode = mode, overrideTermStart = today.minusWeeks(3),
                        dayOffset = dayOffset, onDayOffsetChange = { dayOffset = it },
                        weekOffset = weekOffset, onWeekOffsetChange = { weekOffset = it },
                        minWeekOffset = -3, maxWeekOffset = 16,
                        scheduleDisplay = ScheduleDisplayPreferences(todayOverviewEnabled = false),
                        scheduleBanner = ScheduleBannerPreferences(enabled = enabled),
                        onCreateCourseReminder = { _, _, _ -> }, onMuteExamReminder = {}, onRestoreExamReminder = {},
                        onRemoveReminderRule = {}, onRemoveManualCourse = {}, onCreateBulkReminder = { _, _, _ -> },
                        onPrevWeek = {}, onNextWeek = {}, onPrevDay = {}, onNextDay = {}, onResetDay = {},
                        onOpenPluginMarket = {}, modifier = Modifier.fillMaxSize().padding(top = 36.dp),
                    )
                }
            }
        }
        val grid = compose.onNodeWithTag("schedule-grid")
        fun frame(name: String, advance: Long): android.graphics.Bitmap {
            compose.mainClock.advanceTimeBy(advance)
            val image = grid.captureToImage().asAndroidBitmap()
            if (saveFrames) {
                dir.mkdirs()
                File(dir, "$name.png").outputStream().use { image.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
            }
            return image
        }
        fun checkVisible() = compose.onNodeWithTag("schedule-seasonal-$today").assertIsDisplayed()
        val start = frame("winter", 700)
        checkVisible()
        assertEquals(!motion, start.sameAs(frame("lift", 1100)))
        val settled = frame("settled", 4000)
        assertTrue(settled.sameAs(frame("still", 900)))
        compose.onNodeWithTag("schedule-day-pager").performTouchInput { swipeLeft(durationMillis = 450) }
        compose.mainClock.advanceTimeBy(900)
        assertEquals(1, dayOffset)
        compose.onNodeWithTag("schedule-seasonal-$winter").assertDoesNotExist()
        compose.onNodeWithTag("schedule-day-pager").performTouchInput { swipeRight(durationMillis = 450) }
        compose.mainClock.advanceTimeBy(900)
        assertEquals(0, dayOffset)
        checkVisible()
        enabled = false
        compose.mainClock.advanceTimeBy(700)
        compose.onNodeWithTag("schedule-seasonal-$winter").assertDoesNotExist()
        enabled = true
        dayOffset = 3 // Christmas is in the same week as the winter solstice.
        frame("future", 900)
        compose.onNodeWithTag("schedule-seasonal-${winter.plusDays(3)}").assertDoesNotExist()
        compose.onNodeWithTag("schedule-seasonal-$winter").assertDoesNotExist()
        dayOffset = -15 // Major Snow has already passed.
        frame("past", 900)
        compose.onNodeWithTag("schedule-seasonal-${winter.minusDays(15)}").assertDoesNotExist()
        dayOffset = 0
        mode = ScheduleViewMode.Week
        val week = frame("week", 1000)
        val rim = checkVisible().getBoundsInRoot()
        val pager = compose.onNodeWithTag("schedule-week-pager").getBoundsInRoot()
        assertTrue(rim.left < pager.left && rim.right > pager.right)
        assertTrue(rim.top < pager.top && rim.bottom > pager.bottom)
        compose.onNodeWithTag("schedule-seasonal-${winter.plusDays(3)}").assertDoesNotExist()
        val later = frame("week-later", 900)
        assertEquals(!motion, week.sameAs(later))
        if (motion) {
            // Only the outer rim should animate, even on a day with a course in today's column.
            val inset = with(compose.density) { 16.dp.roundToPx() }
            fun interior(image: android.graphics.Bitmap) = android.graphics.Bitmap.createBitmap(
                image, inset, inset, image.width - 2 * inset, image.height - 2 * inset,
            )
            assertTrue(interior(week).sameAs(interior(later)))
        }
        compose.onNodeWithTag("schedule-week-pager").performTouchInput { swipeLeft(durationMillis = 450) }
        frame("other-week", 900)
        assertEquals(1, weekOffset)
        compose.onNodeWithTag("schedule-seasonal-$winter").assertDoesNotExist()
        compose.onNodeWithTag("schedule-week-pager").performTouchInput { swipeRight(durationMillis = 450) }
        compose.mainClock.advanceTimeBy(900)
        assertEquals(0, weekOffset)
        checkVisible()
        enabled = false
        compose.mainClock.advanceTimeBy(900)
        compose.onNodeWithTag("schedule-seasonal-$winter").assertDoesNotExist()
        enabled = true
        setToday(winter.plusDays(1))
        frame("ordinary-week", 900)
        compose.onNodeWithTag("schedule-seasonal-$winter").assertDoesNotExist()
        compose.onNodeWithTag("schedule-seasonal-$today").assertDoesNotExist()
        if (saveFrames) {
            val dates = SolarTerm.entries.associate { ChineseCalendarSignals.solarTermDate(2026, it) to zhContext.getString(it.nameRes) }.toMutableMap()
            val festivals = mutableSetOf<CalendarFestival>()
            for (day in 1..365) {
                val date = LocalDate.ofYearDay(2026, day)
                val festival = ChineseCalendarSignals.festivalOn(date) ?: continue
                festivals.add(festival)
                dates[date] = zhContext.getString(festival.nameRes)
            }
            assertEquals(CalendarFestival.entries.toSet(), festivals)
            for ((date, name) in dates.toSortedMap()) {
                setToday(date)
                for (view in listOf(ScheduleViewMode.Week, ScheduleViewMode.Day)) {
                    mode = view
                    frame("$date-$name-$view", 1350).recycle()
                    checkVisible()
                    if (view == ScheduleViewMode.Day && ChineseCalendarSignals.festivalOn(date) != null) {
                        val icon = compose.onNodeWithTag("seasonal-illustration", useUnmergedTree = true).captureToImage().asAndroidBitmap()
                        File(dir, "$date-$name-Icon.png").outputStream().use {
                            icon.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it)
                        }
                    }
                }
            }
        }
    }

    @Test fun scheduleShowsUpcomingClassSolarTermAndFestivalBannersAndDismissesCleanly() {
        val courses = sampleCourses()
        val state = sampleState(courses)
        val termStart = LocalDate.of(2026, 2, 23)
        val forcedNow = mutableStateOf(LocalDateTime.of(LocalDate.of(2026, 3, 5), LocalTime.of(7, 45)))
        val dark = mutableStateOf(false)
        val accent = mutableStateOf(ThemeAccent.Green)

        compose.setContent {
            ScheduleTestTheme(dark = dark.value, accent = accent.value) {
                val details = remember { ScheduleDetailState() }
                Box {
                    ScheduleScreen(
                        state = state,
                        onCreateCourseReminder = { _, _, _ -> },
                        onMuteExamReminder = {},
                        onRestoreExamReminder = {},
                        onRemoveReminderRule = {},
                        onRemoveManualCourse = {},
                        onCreateBulkReminder = { _, _, _ -> },
                        onPrevWeek = {},
                        onNextWeek = {},
                        onPrevDay = {},
                        onNextDay = {},
                        onResetDay = {},
                        onOpenPluginMarket = {},
                        overrideTermStart = termStart,
                        holidayCalendar = HolidayCalendarSettings.NONE,
                        detailState = details,
                        modifier = Modifier.fillMaxSize().padding(top = 64.dp),
                    )
                    ScheduleBannerHost(
                        state = state,
                        prefs = UserPreferences(termStartDate = termStart, debugForcedDateTime = forcedNow.value, holidayCalendar = HolidayCalendarSettings.NONE),
                        details = details, onShown = { _, _ -> },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }

        // Text may wrap below the toolbar, but courses stay clear.
        compose.onNodeWithTag("schedule-hint-banner").assertIsDisplayed()
        compose.onNode(hasAnyAncestor(hasTestTag("schedule-hint-banner")) and hasText("15 分钟后上课", substring = true))
            .assertIsDisplayed()
        val grid = compose.onNodeWithTag("schedule-grid").fetchSemanticsNode().boundsInRoot
        val gridHeightWithBanner = grid.height
        capture("banner-upcoming-class-light")
        val firstPeriod = compose.onNode(
            hasTestTag("schedule-time-column") and hasAnyAncestor(hasTestTag("schedule-current-week")),
            useUnmergedTree = true,
        ).assertIsDisplayed().fetchSemanticsNode().boundsInRoot.top
        val banner = compose.onNodeWithTag("schedule-hint-banner").fetchSemanticsNode().boundsInRoot
        org.junit.Assert.assertTrue("Banner $banner overlaps first period at $firstPeriod", banner.bottom <= firstPeriod)

        // Gentle short drag below dismiss threshold should spring back and stay visible.
        compose.onNodeWithTag("schedule-hint-banner").performTouchInput {
            val start = center
            down(start)
            moveBy(Offset(width * 0.14f, 0f), delayMillis = 250L)
            up()
        }
        compose.waitForIdle()
        compose.onNodeWithTag("schedule-hint-banner").assertIsDisplayed()

        // Swipe left -> dismisses smoothly and grid height remains identical (not compressed).
        compose.onNodeWithTag("schedule-hint-banner").performTouchInput {
            swipeLeft(startX = width * 0.82f, endX = width * 0.12f)
        }
        compose.waitUntil(3_000) {
            compose.onAllNodes(hasTestTag("schedule-hint-banner")).fetchSemanticsNodes().isEmpty()
        }
        val gridHeightWithoutBanner = compose.onNodeWithTag("schedule-grid").fetchSemanticsNode().boundsInRoot.height
        org.junit.Assert.assertEquals(gridHeightWithBanner, gridHeightWithoutBanner, 1f)

        // 2. Solar term banner (2026-12-22 Winter Solstice / 冬至) -> dismiss via swipe right.
        compose.runOnIdle {
            forcedNow.value = LocalDateTime.of(LocalDate.of(2026, 12, 22), LocalTime.of(10, 30))
        }
        compose.waitUntil(3_000) {
            compose.onAllNodes(hasTestTag("schedule-hint-banner")).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNode(hasAnyAncestor(hasTestTag("schedule-hint-banner")) and hasText("今日节气 冬至"))
            .assertIsDisplayed()
        capture("banner-solar-term-light")

        compose.onNodeWithTag("schedule-hint-banner").performTouchInput {
            swipeRight(startX = width * 0.18f, endX = width * 0.88f)
        }
        compose.waitUntil(3_000) {
            compose.onAllNodes(hasTestTag("schedule-hint-banner")).fetchSemanticsNodes().isEmpty()
        }

        // 3. Festival banner in Dark theme (2026-09-25 Mid-Autumn Festival / 中秋节) -> dismiss via X button.
        compose.runOnIdle {
            dark.value = true
            accent.value = ThemeAccent.Purple
            forcedNow.value = LocalDateTime.of(LocalDate.of(2026, 9, 25), LocalTime.of(10, 30))
        }
        compose.waitUntil(3_000) {
            compose.onAllNodes(hasAnyAncestor(hasTestTag("schedule-hint-banner")) and hasText("今日中秋节"))
                .fetchSemanticsNodes().isNotEmpty()
        }
        capture("banner-festival-dark")

        compose.onNodeWithTag("schedule-banner-dismiss").performClick()
        compose.waitUntil(3_000) {
            compose.onAllNodes(hasTestTag("schedule-hint-banner")).fetchSemanticsNodes().isEmpty()
        }

        compose.runOnIdle { forcedNow.value = LocalDateTime.of(2026, 3, 12, 7, 45) }
        compose.onNodeWithTag("schedule-hint-banner").performClick()
        compose.onNodeWithTag("course-detail-card").assertIsDisplayed()
        compose.onNodeWithTag("schedule-hint-banner").assertDoesNotExist()
    }

    @Test fun autoHideRestoresTheToolbarAndReturningDoesNotReplayTheTip() {
        val state = sampleState(sampleCourses())
        val now = LocalDateTime.of(2026, 3, 5, 7, 45)
        var prefs by mutableStateOf(UserPreferences(termStartDate = LocalDate.of(2026, 2, 23), debugForcedDateTime = now,
            holidayCalendar = HolidayCalendarSettings.NONE))
        var visible by mutableStateOf(true)
        compose.setContent {
            ScheduleTestTheme {
                if (visible) ScheduleBannerHost(state, prefs, remember { ScheduleDetailState() }, { date, id ->
                    prefs = prefs.copy(dismissedScheduleBanners = com.x500x.cursimple.core.data.DismissedScheduleBanners(date.toString(), setOf(id)))
                }, Modifier.fillMaxWidth())
            }
        }
        compose.onNodeWithTag("schedule-hint-banner").assertIsDisplayed()
        compose.mainClock.advanceTimeBy(7_000)
        compose.onNodeWithTag("schedule-hint-banner").assertDoesNotExist()
        compose.runOnIdle { visible = false }
        compose.runOnIdle { visible = true }
        compose.onNodeWithTag("schedule-hint-banner").assertDoesNotExist()
    }

    @Test fun remindersScreenDisplaysAndTogglesBannerSettings() {
        val dark = mutableStateOf(false)
        compose.setContent {
            ScheduleTestTheme(dark = dark.value, accent = if (dark.value) ThemeAccent.Purple else ThemeAccent.Green) {
                var bannerPrefs by remember { mutableStateOf(ScheduleBannerPreferences()) }
                RemindersScreen(
                    classNotice = ClassNoticePreferences(),
                    scheduleBanner = bannerPrefs,
                    onScheduleBannerEnabledChange = { bannerPrefs = bannerPrefs.copy(enabled = it) },
                    onScheduleBannerUpcomingClassEnabledChange = { bannerPrefs = bannerPrefs.copy(upcomingClassEnabled = it) },
                    onScheduleBannerUpcomingClassMinutesChange = { bannerPrefs = bannerPrefs.copy(upcomingClassMinutes = it) },
                    onScheduleBannerFestivalsEnabledChange = { bannerPrefs = bannerPrefs.copy(festivalsEnabled = it) },
                    onScheduleBannerSolarTermsEnabledChange = { bannerPrefs = bannerPrefs.copy(solarTermsEnabled = it) },
                    onScheduleBannerDailyTipsEnabledChange = { bannerPrefs = bannerPrefs.copy(dailyTipsEnabled = it) },
                    onClassNoticeEnabledChange = {},
                    onClassNoticeAdvanceMinutesChange = {},
                    onClassNoticeHeadsUpChange = {},
                    onClassNoticeLockScreenChange = {},
                    onClassNoticeFocusChange = {},
                    onClassNoticeSkinChange = {},
                    onClassNoticeAnimationChange = {},
                    onClassNoticeBlurChange = {},
                    onClassNoticeBlurStrengthChange = {},
                    onClassNoticeBannerDurationChange = {},
                    alarmsContent = {},
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }

        compose.onNodeWithTag("reminders-banner-card").performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag("reminders-banner-upcoming-switch").assertIsDisplayed()
        compose.onNodeWithTag("reminders-banner-festivals-switch").assertDoesNotExist()
        compose.onNodeWithTag("reminders-banner-solar-terms-switch").assertDoesNotExist()
        compose.onNodeWithTag("reminders-banner-daily-tips-switch").assertDoesNotExist()
        compose.onNodeWithTag("reminders-banner-more").performScrollTo().performClick()
        compose.onNodeWithTag("reminders-banner-festivals-switch").performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag("reminders-banner-solar-terms-switch").performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag("reminders-banner-daily-tips-switch").performScrollTo().assertIsDisplayed()
        capture("reminders-banner-settings-light")

        compose.runOnIdle { dark.value = true }
        compose.waitForIdle()
        capture("reminders-banner-settings-dark")

        // Turning off the master switch hides sub-toggles cleanly.
        compose.onNodeWithTag("reminders-banner-master-switch").performScrollTo().performClick()
        compose.waitUntil(3_000) {
            compose.onAllNodes(hasTestTag("reminders-banner-solar-terms-switch")).fetchSemanticsNodes().isEmpty()
        }
    }
}
