package com.x500x.cursimple.app

import androidx.activity.compose.setContent
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.espresso.Espresso
import androidx.test.platform.app.InstrumentationRegistry
import com.x500x.cursimple.BuildConfig
import com.x500x.cursimple.app.theme.ClassScheduleTheme
import com.x500x.cursimple.app.util.ScheduleShareCodec
import com.x500x.cursimple.app.util.ScheduleSharePayload
import com.x500x.cursimple.app.webdav.WebDavClient
import com.x500x.cursimple.app.webdav.WebDavConfig
import com.x500x.cursimple.core.data.*
import com.x500x.cursimple.core.kernel.model.*
import com.x500x.cursimple.core.kernel.time.BeijingTime
import com.x500x.cursimple.feature.schedule.R as ScheduleR
import java.io.File
import java.time.LocalDate
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.rules.RuleChain

/** Real share codes through the share page. Only run on a disposable test device. */
@OptIn(ExperimentalTestApi::class)
class SharedFreeTimeUiQaTest {
    private val compose = createAndroidComposeRule<MainActivity>()
    private val args get() = InstrumentationRegistry.getArguments()
    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext
    private val language = when (args.getString("qaLanguage")) {
        "en" -> AppLanguage.English
        "zh-TW" -> AppLanguage.TraditionalChinese
        else -> AppLanguage.Chinese
    }
    private val start = LocalDate.of(2026, 9, 14)
    private val dark = args.getString("qaDark") == "true"
    private val setup = object : ExternalResource() {
        private lateinit var restore: suspend () -> Unit
        override fun before() {
            assumeTrue(args.getString("freeTimeQa") == "true")
            val prefs = DataStoreUserPreferencesRepository(context)
            runBlocking {
                val snapshot = prefs.exportBackupSnapshot()
                val original = AppLocale.current(context)
                restore = { prefs.restoreBackupSnapshot(snapshot); AppLocale.cache(context, original) }
                prefs.apply {
                    setAppLanguage(language)
                    setDisclaimerAccepted(true)
                    markFirstRunPermissionsReviewed()
                    setFirstRunGuideCompleted(true)
                    setLastSeenVersionCode(BuildConfig.VERSION_CODE)
                    markIslandStartupPromptShown()
                    markNotificationPermissionStartupAsked()
                    setAutoUpdateEnabled(false)
                }
            }
            AppLocale.cache(context, language)
            com.x500x.cursimple.app.reminder.ForceStopMonitor.markPrompted(context)
            BeijingTime.setForcedNow(start.plusDays(2).atTime(10, 0))
        }
        override fun after() {
            BeijingTime.setForcedNow(null)
            runBlocking { restore() }
        }
    }
    @get:Rule val rules: RuleChain = RuleChain.outerRule(setup).around(compose)

    private fun course(id: String, zh: String, en: String, day: Int, first: Int, room: String = "A201") =
        CourseItem(id, if (language == AppLanguage.English) en else zh, "Chen", room,
            weeks = (1..16).toList(), time = CourseTimeSlot(day, first, first + 1))
    private val mine = listOf(
        course("m1", "高等数学", "Calculus", 1, 1), course("m2", "大学英语", "English", 1, 5),
        course("m3", "计算机组成原理", "Architecture", 2, 3), course("m4", "数据结构", "Algorithms", 3, 3),
        course("m5", "线性代数", "Algebra", 4, 1), course("m6", "大学物理", "Physics", 5, 5),
        course("m7", "体育", "Sports", 2, 7), course("m8", "通识选修", "Art", 4, 9),
    )
    private val theirs = listOf(
        course("t1", "概率论", "Statistics", 1, 3), course("t2", "大学英语", "English", 2, 1),
        course("t3", "操作系统", "Systems", 3, 3, "B305"), course("t4", "计算机网络", "Networks", 3, 7),
        course("t5", "设计基础", "Design", 4, 5), course("t6", "体育", "Sports", 5, 1),
        course("t7", "音乐鉴赏", "Music", 5, 9), course("t8", "美术", "Painting", 6, 3),
    )
    private val slots = listOf("08:00", "08:55", "10:00", "10:55", "14:00", "14:55", "16:00", "16:55", "19:00", "19:55").mapIndexed { i, time ->
        ClassSlotTime(i + 1, i + 1, time, java.time.LocalTime.parse(time).plusMinutes(45).toString())
    }
    private fun showSharePage() {
        compose.activity.setContent {
            ClassScheduleTheme(themeMode = if (dark) ThemeMode.Dark else ThemeMode.Light,
                themeAccent = if (dark) ThemeAccent.Purple else ThemeAccent.Green) {
                ImportExportScreen(schedule = null, manualCourses = mine, termName = null, termStartDate = start,
                    timingProfile = TermTimingProfile(start.toString(), slots), temporaryScheduleOverrides = emptyList(),
                    holidayCalendar = HolidayCalendarSettings.NONE,
                    webDavConfig = WebDavConfig("", "", ""), webDavClient = WebDavClient(),
                    onApplyImport = { _, _, _, _, _ -> error("Comparison must not import") },
                    onCreateAppBackup = { error("Not used") }, onRestoreAppBackup = {},
                    onOpenWebDavSettings = {}, onOpenAiImport = {}, onBack = {})
            }
        }
    }
    private fun shot(name: String) {
        compose.waitForIdle()
        ScreenshotCapture.save(ScreenshotCapture.take(), File(context.filesDir, "free-time-qa/$name.png"))
    }
    private fun node(tag: String) = compose.onNodeWithTag("shared-free-$tag")
    private fun tap(tag: String) {
        val target = node(tag)
        if (!target.isDisplayed()) target.performScrollTo()
        target.assertIsDisplayed().performClick()
    }
    private fun open() {
        showSharePage()
        compose.onNodeWithText(compose.activity.getString(ScheduleR.string.free_time_entry)).performScrollTo().performClick()
        node("week-grid").assertIsDisplayed()
        node("summary").assertDoesNotExist()
    }
    private fun compare() {
        val code = ScheduleShareCodec.encode(ScheduleSharePayload(termStartDate = start.toString(), manualCourses = theirs,
            timingSlots = slots, termName = "2026"))
        node("code").performTextReplacement(code)
        Espresso.closeSoftKeyboard()
        tap("decode")
        compose.waitUntilDoesNotExist(hasTestTag("shared-free-code"), 8_000)
        node("summary").assertIsDisplayed().assertTextEquals(compose.activity.getString(ScheduleR.string.free_time_total, 40))
    }
    @Test fun classDuringLunchAppearsInDayDetailsAndSplitsTheGap() {
        open()
        tap("add")
        val lunch = course("t9", "午间研讨", "Seminar", 7, 1).copy(reminderStartTime = "12:15", reminderEndTime = "13:00")
        val code = ScheduleShareCodec.encode(ScheduleSharePayload(termStartDate = start.toString(), manualCourses = listOf(lunch), timingSlots = slots))
        node("code").performTextReplacement(code)
        Espresso.closeSoftKeyboard()
        tap("decode")
        compose.waitUntilDoesNotExist(hasTestTag("shared-free-code"), 8_000)
        tap("day-7")
        compose.onAllNodesWithTag("shared-free-run").assertCountEquals(2)
        compose.onNodeWithText(lunch.title).performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("12:15 – 13:00", substring = true).assertIsDisplayed()
        shot("lunch")
    }

    @Test fun anInvalidCodeCanBeCorrectedInPlace() {
        open()
        tap("add")
        node("code").performTextInput("这不是课表")
        Espresso.closeSoftKeyboard()
        tap("decode")
        compose.waitUntilAtLeastOneExists(hasTestTag("shared-free-error"), 8_000)
        node("error").assertIsDisplayed()
        shot("invalid-code")
        compare()
        node("error").assertDoesNotExist()
    }
    @Test fun twoTimetablesShareOneGridWithFreeAndBusyDetails() {
        open()
        shot("initial")
        tap("add")
        shot("paste")
        compare()
        shot("merged")
        tap("filter")
        node("filter").assertIsSelected()
        node("slot-3-3").assertDoesNotExist()
        node("slot-3-5").assertExists()
        shot("only")
        tap("filter")
        tap("slot-3-3")
        val details = hasAnyAncestor(hasTestTag("shared-free-detail"))
        compose.onNode(hasText("A201", substring = true) and details).performScrollTo().assertIsDisplayed()
        compose.onNode(hasText("B305", substring = true) and details).performScrollTo().assertIsDisplayed()
        node("detail-close").assertIsDisplayed()
        shot("overlap")
        tap("detail-close")
        tap("slot-3-5")
        compose.onNodeWithText("14:00 – 15:40").assertIsDisplayed()
        shot("free")
        tap("detail-close")
        tap("day-3")
        compose.onAllNodesWithTag("shared-free-run").assertCountEquals(3)
        shot("day")
        tap("copy")
        val clipboard = compose.activity.getSystemService(android.content.ClipboardManager::class.java)
        val lines = compose.runOnIdle { clipboard.primaryClip!!.getItemAt(0).text!!.toString().lines() }
        assertEquals(4, lines.size)
        assertEquals(listOf("08:00 – 09:40", "14:00 – 15:40", "19:00 – 20:40"), lines.drop(1).map { it.substringAfter("  ") })
        tap("detail-close")
        tap("next")
        compose.onNodeWithText("9/21", substring = true).assertIsDisplayed()
        tap("prev")
        compose.onNodeWithText("9/14", substring = true).assertIsDisplayed()
        tap("day-7")
        compose.onAllNodesWithTag("shared-free-run").assertCountEquals(1)
        tap("detail-close")
        tap("close")
        node("dialog").assertDoesNotExist()
    }
}
