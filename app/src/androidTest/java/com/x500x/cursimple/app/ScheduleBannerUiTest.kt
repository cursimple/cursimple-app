package com.x500x.cursimple.app

import android.content.res.Configuration
import android.os.LocaleList
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeRight
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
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
import com.x500x.cursimple.feature.schedule.ScheduleScreen
import com.x500x.cursimple.feature.schedule.ScheduleUiState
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
    private fun ZhTheme(dark: Boolean = false, accent: ThemeAccent = ThemeAccent.Green, content: @Composable () -> Unit) {
        val resultRegistryOwner = checkNotNull(androidx.activity.compose.LocalActivityResultRegistryOwner.current)
        CompositionLocalProvider(
            androidx.activity.compose.LocalActivityResultRegistryOwner provides resultRegistryOwner,
            LocalContext provides zhContext,
            LocalConfiguration provides zhContext.resources.configuration,
            LocalResources provides zhContext.resources,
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

    @Test fun scheduleShowsUpcomingClassSolarTermAndFestivalBannersAndDismissesCleanly() {
        val courses = sampleCourses()
        val state = sampleState(courses)
        val termStart = LocalDate.of(2026, 2, 23)
        val forcedNow = mutableStateOf(LocalDateTime.of(LocalDate.of(2026, 3, 5), LocalTime.of(7, 45)))
        val dark = mutableStateOf(false)
        val accent = mutableStateOf(ThemeAccent.Green)

        compose.setContent {
            ZhTheme(dark = dark.value, accent = accent.value) {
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
            ZhTheme {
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
            ZhTheme(dark = dark.value, accent = if (dark.value) ThemeAccent.Purple else ThemeAccent.Green) {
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

        compose.onNodeWithTag("reminders-banner-card").assertIsDisplayed()
        compose.onNodeWithTag("reminders-banner-upcoming-switch").assertIsDisplayed()
        compose.onNodeWithTag("reminders-banner-festivals-switch").assertIsDisplayed()
        compose.onNodeWithTag("reminders-banner-solar-terms-switch").assertIsDisplayed()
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
