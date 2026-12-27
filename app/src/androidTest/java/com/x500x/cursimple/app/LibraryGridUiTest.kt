package com.x500x.cursimple.app

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.espresso.Espresso
import androidx.test.platform.app.InstrumentationRegistry
import com.x500x.cursimple.BuildConfig
import com.x500x.cursimple.R
import com.x500x.cursimple.app.reminder.ForceStopMonitor
import com.x500x.cursimple.core.data.AppLanguage
import com.x500x.cursimple.core.data.AppLocale
import com.x500x.cursimple.core.data.DataStoreManualCourseRepository
import com.x500x.cursimple.core.data.DataStoreUserPreferencesRepository
import com.x500x.cursimple.core.data.ThemeAccent
import com.x500x.cursimple.core.data.ThemeMode
import com.x500x.cursimple.core.data.event.DataStoreScheduleEventRepository
import com.x500x.cursimple.core.data.navigation.BUILT_IN_BOTTOM_BAR
import com.x500x.cursimple.core.data.navigation.DrawerLayout
import com.x500x.cursimple.core.kernel.model.CourseItem
import com.x500x.cursimple.core.kernel.model.CourseTimeSlot
import com.x500x.cursimple.core.kernel.model.ScheduleEvent
import com.x500x.cursimple.core.kernel.model.weekdayNameRes
import com.x500x.cursimple.feature.schedule.R as ScheduleR
import java.io.File
import java.time.LocalDate
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.rules.RuleChain

/** Exercise the actual host toolbar and both library tabs on a disposable emulator. */
@OptIn(ExperimentalTestApi::class)
class LibraryGridUiTest {
    private val compose = createAndroidComposeRule<MainActivity>()
    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext
    private val args get() = InstrumentationRegistry.getArguments()
    private val dark = args.getString("qaDark") == "true"
    private val english = args.getString("qaLanguage") == "en"
    private val app get() = (context.applicationContext as ClassScheduleApplication).appContainer
    private val events by lazy { DataStoreScheduleEventRepository(context, app.termProfileRepository) }
    private val manual by lazy { DataStoreManualCourseRepository(context, app.termProfileRepository) }
    private fun tr(zh: String, en: String) = if (english) en else zh
    private val math = tr("高等数学", "Calculus")
    private val physics = tr("大学物理", "Physics")
    private val start = LocalDate.of(2026, 9, 7)
    private val fixture = object : ExternalResource() {
        private lateinit var restore: suspend () -> Unit
        override fun before() {
            assumeTrue(args.getString("gridQa") == "true")
            runBlocking {
                app.bootstrapJob.join()
                val prefs = DataStoreUserPreferencesRepository(context)
                val old = prefs.exportBackupSnapshot()
                val date = prefs.preferencesFlow.first().debugForcedDateTime
                val locale = AppLocale.current(context)
                val courses = manual.exportBackupSnapshot()
                val calendar = events.exportBackupSnapshot()
                val local = context.getSharedPreferences("settings_ui", android.content.Context.MODE_PRIVATE)
                val layout = local.getString("library_layout", null)
                restore = {
                    manual.restoreBackupSnapshot(courses)
                    events.restoreBackupSnapshot(calendar)
                    prefs.restoreBackupSnapshot(old)
                    prefs.setDebugForcedDateTime(date)
                    AppLocale.cache(context, locale)
                    local.edit().putString("library_layout", layout).apply()
                }
                local.edit().remove("library_layout").apply()
                val language = if (english) AppLanguage.English else AppLanguage.Chinese
                AppLocale.cache(context, language)
                prefs.apply {
                    setAppLanguage(language)
                    setDisclaimerAccepted(true)
                    markFirstRunPermissionsReviewed()
                    setFirstRunGuideCompleted(true)
                    markNotificationPermissionStartupAsked()
                    markIslandStartupPromptShown()
                    setLastSeenVersionCode(BuildConfig.VERSION_CODE)
                    setAutoUpdateEnabled(false)
                    setScheduleBannerEnabled(false)
                    setTermStartUserDecided(true)
                    setTermStartDate(start)
                    setDebugForcedDateTime(start.atTime(9, 0))
                    setAppLayout(if (dark) BUILT_IN_BOTTOM_BAR else null)
                    setDrawerLayout(DrawerLayout.DEFAULT)
                    setThemeMode(if (dark) ThemeMode.Dark else ThemeMode.Light)
                    setThemeAccent(if (dark) ThemeAccent.Purple else ThemeAccent.Green)
                }
                fun lesson(id: String, title: String, day: Int, node: Int, teacher: String, room: String) =
                    CourseItem(id, title, teacher, room, weeks = (1..16).toList(), time = CourseTimeSlot(day, node, node + 1))
                val algebra = lesson("grid-math", math, 1, 1, tr("王老师", "Prof. Wang"), "A101")
                manual.replaceAll(listOf(
                    algebra,
                    lesson("grid-physics", physics, 1, 3, tr("陈老师", "Dr. Chen"), "B305"),
                    lesson("grid-cs", tr("计算机组成原理", "Computer Architecture"), 2, 1, tr("周老师", "Dr. Zhou"), tr("理工楼 401", "Science 401")),
                    lesson("grid-english", tr("大学英语", "English"), 2, 5, tr("刘老师", "Ms. Liu"), "C201"),
                    algebra.copy(id = "grid-math-2", time = CourseTimeSlot(3, 3, 4)),
                    lesson("grid-art", tr("设计基础", "Design"), 3, 5, tr("孙老师", "Ms. Sun"), tr("美术楼 106", "Arts 106")),
                    lesson("grid-net", tr("计算机网络与信息安全实验", "Computer Networks and Security Lab"), 4, 1, tr("李老师", "Mr. Li"), tr("网络实验中心 206", "Networking Lab 206")),
                    lesson("grid-pe", tr("体育", "PE"), 5, 5, "", ""),
                ))
                listOf(tr("小组讨论", "Discussion"), tr("社团例会", "Club meeting"), tr("英语角", "English corner"), tr("借书到期", "Return books"))
                    .forEachIndexed { i, title ->
                        events.upsert(ScheduleEvent("grid-event-$i", title, start.plusDays(i + 1L).toString(), "12:10", "13:00",
                            location = listOf("B204", "A102", "C303", tr("图书馆", "Library"))[i]))
                    }
            }
            ForceStopMonitor.markPrompted(context)
        }
        override fun after() = runBlocking { restore() }
    }
    @get:Rule val rules: RuleChain = RuleChain.outerRule(fixture).around(compose)

    private fun await(tag: String) = compose.waitUntilAtLeastOneExists(hasTestTag(tag), 10_000)
    private fun capture(name: String) {
        compose.waitForIdle()
        ScreenshotCapture.save(ScreenshotCapture.take(), File(context.filesDir, "grid-qa/$name.png"))
    }
    private fun openLibrary() {
        if (dark) {
            await("bar-tab-courses")
            compose.onNodeWithTag("bar-tab-courses").performClick()
        } else {
            compose.onNodeWithContentDescription(compose.activity.getString(R.string.main_open_drawer)).performClick()
            compose.onNodeWithText(compose.activity.getString(R.string.screen_courses)).performScrollTo().performClick()
        }
        await("course-library-card")
    }
    private fun toggle(grid: Boolean) {
        compose.onNodeWithTag("library-layout-toggle").assertIsDisplayed().performTouchInput { click() }
        await(if (grid) "library-grid" else "library-list")
        compose.onNodeWithContentDescription(compose.activity.getString(
            if (grid) R.string.settings_layout_to_list else R.string.settings_layout_to_grid)).assertIsDisplayed()
    }
    private fun course(name: String) = compose.onNode(hasTestTag("course-library-card") and hasText(name))

    @Test fun courseLayoutRetainsSearchSelectionAndFilteredSlots() {
        val setting = GridPreference.Settings.load(context)
        openLibrary()
        capture("list")
        toggle(true)
        val first = course(math).getBoundsInRoot()
        val second = course(physics).getBoundsInRoot()
        assertTrue(first.top == second.top && first.right < second.left)
        assertEquals(first.bottom, second.bottom)
        capture("courses")
        compose.onNodeWithContentDescription(compose.activity.getString(ScheduleR.string.schedule_library_add)).performClick()
        await("course-title-field")
        Espresso.pressBack()
        compose.waitUntilDoesNotExist(hasTestTag("add-course-page"), 5_000)
        compose.onNodeWithTag("course-tile-details").performClick()
        compose.waitUntilNodeCount(hasTestTag("course-library-variant"), 2, 5_000)
        capture("slots")
        Espresso.pressBack()
        compose.waitUntilDoesNotExist(hasTestTag("course-library-variants"), 5_000)
        compose.onNodeWithTag("course-filter-ByWeekday").performClick()
        compose.onNode(hasTestTag("course-filter-choice") and hasText(compose.activity.getString(weekdayNameRes(1)))).performClick()
        compose.onNodeWithTag("course-filter-apply").performClick()
        compose.waitUntilDoesNotExist(hasTestTag("course-filter-apply"), 5_000)
        compose.onNodeWithTag("course-tile-details").assertDoesNotExist()
        compose.onNode(hasSetTextAction()).performTextReplacement("B305")
        Espresso.closeSoftKeyboard()
        course(math).assertDoesNotExist()
        course(physics).performScrollTo().performTouchInput { longClick() }
        course(physics).assertIsSelected()
        toggle(false)
        course(physics).assertIsSelected()
        compose.onNode(hasSetTextAction()).assertTextContains("B305")
        compose.onNodeWithTag("course-filter-reset").assertExists()
        Espresso.pressBack()
        toggle(true)
        course(physics).performClick()
        compose.onNodeWithTag("course-title-field").assertTextContains(physics)
        compose.onNodeWithTag("course-title-field").performTextReplacement("Physics II")
        compose.onNodeWithTag("add-course-save").performClick()
        compose.waitUntilDoesNotExist(hasTestTag("add-course-page"), 10_000)
        course("Physics II").assertExists()
        assertEquals(setting, GridPreference.Settings.load(context))
        compose.activityRule.scenario.recreate()
        await("library-grid")
        compose.onNode(hasSetTextAction()).assertTextContains("B305")
    }

    @Test fun tabsRetainSeparateQueriesAndEmptyActionsRecoverResults() {
        openLibrary()
        toggle(true)
        val input = compose.onNode(hasSetTextAction())
        input.performTextReplacement("B305")
        Espresso.closeSoftKeyboard()
        val courses = compose.activity.getString(ScheduleR.string.schedule_library_filtered_count, 1, 7)
        compose.onNodeWithText(courses).assertIsDisplayed()
        course(physics).assertIsDisplayed()
        capture("search")
        compose.onNodeWithText(compose.activity.getString(ScheduleR.string.schedule_library_tab_events, 4)).performClick()
        await("event-library-card")
        input.performTextReplacement("missing")
        Espresso.closeSoftKeyboard()
        await("library-empty-action")
        val events = compose.activity.getString(ScheduleR.string.schedule_library_events_filtered, 0, 4)
        compose.onNodeWithText(events).assertIsDisplayed()
        compose.onNodeWithText(courses).performClick()
        await("course-library-card")
        input.assertTextContains("B305")
        course(physics).assertExists()
        compose.onNodeWithText(events).performClick()
        await("library-empty-action")
        input.assertTextContains("missing")
        capture("empty")
        compose.onNodeWithTag("library-empty-action").performClick()
        await("event-library-card")
        compose.onNodeWithText(courses).performClick()
        await("course-library-card")
        input.performTextReplacement("missing")
        Espresso.closeSoftKeyboard()
        await("library-empty-action")
        compose.onNodeWithTag("library-empty-action").performScrollTo().performClick()
        course(math).assertExists()
    }

    @Test fun gridEventsCanBeReorderedAcrossColumnsAndEdited() {
        openLibrary()
        compose.onNodeWithText(compose.activity.getString(ScheduleR.string.schedule_library_tab_events, 4)).performClick()
        await("event-library-card")
        toggle(true)
        capture("events")
        compose.onNodeWithContentDescription(compose.activity.getString(ScheduleR.string.schedule_library_add_event)).performClick()
        await("event-title-field")
        Espresso.pressBack()
        compose.waitUntilDoesNotExist(hasTestTag("event-title-field"), 5_000)
        val cards = compose.onAllNodesWithTag("event-library-card")
        val delta = cards[1].fetchSemanticsNode().boundsInRoot.center - cards[0].fetchSemanticsNode().boundsInRoot.center
        assertTrue(delta.x > 0)
        cards[0].performTouchInput {
            down(center)
            advanceEventTime(viewConfiguration.longPressTimeoutMillis + 100)
            moveTo(center + delta, delayMillis = 100)
            up()
        }
        compose.waitUntil(5_000) { runBlocking { events.eventsFlow.first().first().id == "grid-event-1" } }
        toggle(false)
        cards[0].assertTextContains(tr("社团例会", "Club meeting"))
        toggle(true)
        cards[0].performClick()
        compose.onNodeWithTag("event-title-field").assertTextContains(tr("社团例会", "Club meeting"))
    }
}
