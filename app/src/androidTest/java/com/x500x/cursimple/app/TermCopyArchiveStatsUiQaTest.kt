package com.x500x.cursimple.app

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.unit.dp
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.test.platform.app.InstrumentationRegistry
import com.x500x.cursimple.BuildConfig
import com.x500x.cursimple.R
import com.x500x.cursimple.core.data.DataStoreManualCourseRepository
import com.x500x.cursimple.core.data.DataStoreUserPreferencesRepository
import com.x500x.cursimple.core.data.ThemeAccent
import com.x500x.cursimple.core.data.ThemeMode
import com.x500x.cursimple.core.data.AppLanguage
import com.x500x.cursimple.core.data.AppLocale
import com.x500x.cursimple.core.data.attendance.AttendanceStatus
import com.x500x.cursimple.core.data.attendance.DataStoreAttendanceRepository
import com.x500x.cursimple.core.kernel.model.memoCourseKey
import com.x500x.cursimple.core.data.term.DataStoreTermProfileRepository
import com.x500x.cursimple.core.kernel.model.CourseItem
import com.x500x.cursimple.core.kernel.model.CourseTimeSlot
import com.x500x.cursimple.core.kernel.model.HolidayCalendarEntry
import com.x500x.cursimple.core.kernel.model.HolidayEntryKind
import com.x500x.cursimple.core.kernel.model.weekdayNameRes
import kotlinx.coroutines.flow.first
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.int
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.rules.RuleChain
import java.io.File
import java.time.LocalDate
import com.x500x.cursimple.feature.schedule.R as ScheduleR

/**
 * Opt-in (`-e termQa true`): copy a term with its course, read its statistics, archive and unarchive it.
 * The fixture term is created in the throw-away app data and the copy is removed afterwards.
 */
class TermCopyArchiveStatsUiQaTest {
    private val compose = createAndroidComposeRule<MainActivity>()
    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext
    private fun enabled() = InstrumentationRegistry.getArguments().getString("termQa") == "true"
    private val termRepo by lazy { DataStoreTermProfileRepository(context) }
    private val manualRepo by lazy { DataStoreManualCourseRepository(context, termRepo) }
    private val sourceName = "QA甲学期"
    private val dark get() = InstrumentationRegistry.getArguments().getString("qaDark") == "true"
    private val language get() = when (InstrumentationRegistry.getArguments().getString("qaLanguage")) {
        "en" -> AppLanguage.English
        "zh-TW" -> AppLanguage.TraditionalChinese
        else -> AppLanguage.Chinese
    }
    private lateinit var restore: suspend () -> Unit
    private val setup = object : ExternalResource() {
        override fun before() {
            if (!enabled()) return
            runBlocking {
                (context.applicationContext as ClassScheduleApplication).appContainer.bootstrapJob.join()
                DataStoreUserPreferencesRepository(context).apply {
                    val old = exportBackupSnapshot()
                    val previous = preferencesFlow.first()
                    val originalTerm = termRepo.activeTermId()
                    restore = {
                        termRepo.setActiveTerm(originalTerm)
                        restoreBackupSnapshot(old)
                        setDebugForcedDateTime(previous.debugForcedDateTime)
                        AppLocale.cache(context, previous.appLanguage)
                    }
                    AppLocale.cache(context, language)
                    setAppLanguage(language)
                    setThemeMode(if (dark) ThemeMode.Dark else ThemeMode.Light)
                    setThemeAccent(if (dark) ThemeAccent.Purple else ThemeAccent.Green)
                    setDebugForcedDateTime(LocalDate.of(2026, 10, 21).atTime(11, 0))
                    setTermStartDate(LocalDate.of(2026, 9, 14))
                    setTermStartUserDecided(true)
                    setAppLayout(null)
                    setAutoUpdateEnabled(false)
                    setScheduleBannerEnabled(false)
                    setDisclaimerAccepted(true)
                    setFirstRunGuideCompleted(true)
                    setLastSeenVersionCode(BuildConfig.VERSION_CODE)
                    markIslandStartupPromptShown()
                    markNotificationPermissionStartupAsked()
                }
                val source = termRepo.createTerm(sourceName, LocalDate.of(2026, 9, 14).toString())
                termRepo.setActiveTerm(source.id)
                manualRepo.addCourse(CourseItem("qa-math", "高等数学", weeks = listOf(1, 2, 3), time = CourseTimeSlot(1, 1, 2), location = "理工楼110"))
            }
            com.x500x.cursimple.app.reminder.ForceStopMonitor.markPrompted(context)
        }
    }
    @get:org.junit.Rule val rules: RuleChain = RuleChain.outerRule(setup).around(compose)

    @After fun removeFixtures() {
        if (!enabled()) return
        runBlocking {
            if (::restore.isInitialized) restore()
            termRepo.termsFlow.first()
                .filter { it.name == sourceName || it.name == "QA副本学期" || it.name == "QA归档学期" || it.name in demoTermNames }
                .forEach { termRepo.deleteTerm(it.id) }
        }
    }

    private val demoTermNames = setOf("示例学期", "示例學期", "Sample term")

    private fun shot(name: String) {
        Thread.sleep(300)
        ScreenshotCapture.save(ScreenshotCapture.take(), File(context.filesDir, "term-qa/$name.png"))
    }

    private fun clickActionOfRow(termName: String, action: String) {
        val id = runBlocking { termRepo.termsFlow.first().single { it.name == termName }.id }
        val row = hasTestTag("term-row-$id")
        compose.onNodeWithTag("term-list").performScrollToNode(row)
        compose.onNode(hasText(action) and hasAnyAncestor(row)).performScrollTo().assertIsDisplayed().performClick()
    }

    private fun openTermManagement() {
        val activity = compose.activity
        compose.onNodeWithContentDescription(activity.getString(R.string.main_add_to_schedule)).performClick()
        compose.onNodeWithText(activity.getString(R.string.main_manage_terms)).performClick()
        compose.waitForIdle()
    }

    /** Release-note shot: a fuller demo term so the weekly bars and course shares have something to show. */
    @Test fun announcementStats() {
        assumeTrue(enabled())
        val tag = compose.activity.resources.configuration.locales[0].toLanguageTag()
        fun tr(zh: String, tw: String, en: String) = when { tag.startsWith("en") -> en; tag.contains("TW") || tag.contains("Hant") -> tw; else -> zh }
        val termName = tr("示例学期", "示例學期", "Sample term")
        val calculus = tr("高等数学", "高等數學", "Calculus")
        val algebra = tr("线性代数", "線性代數", "Linear Algebra")
        val english = tr("大学英语", "大學英語", "College English")
        runBlocking {
            val start = LocalDate.of(2026, 9, 14)
            val term = termRepo.createTerm(termName, start.toString())
            termRepo.setActiveTerm(term.id)
            listOf(
                Triple(calculus, (1..16).toList(), CourseTimeSlot(1, 1, 2)),
                Triple(algebra, (1..12).toList(), CourseTimeSlot(2, 1, 2)),
                Triple(tr("程序设计", "程式設計", "Programming"), (3..16).toList(), CourseTimeSlot(3, 3, 4)),
                Triple(english, (1..16).toList(), CourseTimeSlot(4, 3, 4)),
                Triple(tr("物理实验", "物理實驗", "Physics Lab"), (5..14).toList(), CourseTimeSlot(5, 5, 6)),
                Triple(tr("体育", "體育", "PE"), (1..8).toList(), CourseTimeSlot(5, 1, 2)),
                Triple(tr("音乐鉴赏", "音樂鑑賞", "Music"), (2..14 step 2).toList(), CourseTimeSlot(3, 9, 10)),
                Triple(tr("设计实践", "設計實作", "Design"), listOf(3, 6, 7, 8), CourseTimeSlot(6, 3, 5)),
            ).forEachIndexed { i, (name, weeks, slot) -> manualRepo.addCourse(CourseItem("demo-$i", name, weeks = weeks, time = slot)) }
            val attendance = DataStoreAttendanceRepository(context)
            val old = attendance.exportBackupSnapshot()
            val restoreSettings = restore
            restore = {
                attendance.restoreBackupSnapshot(old)
                restoreSettings()
            }
            repeat(3) { week ->
                val monday = start.plusWeeks(week.toLong())
                attendance.mark(memoCourseKey(calculus), monday.toString(), AttendanceStatus.Present)
                attendance.mark(memoCourseKey(algebra), monday.plusDays(1).toString(),
                    if (week == 2) AttendanceStatus.Absent else AttendanceStatus.Present)
                if (week < 2) attendance.mark(memoCourseKey(english), monday.plusDays(3).toString(),
                    if (week == 1) AttendanceStatus.Leave else AttendanceStatus.Present)
            }
        }
        openTermManagement()
        clickActionOfRow(termName, compose.activity.getString(R.string.term_action_stats))
        compose.onNodeWithTag("term-stats-dialog").assertIsDisplayed()
        compose.waitUntil(8_000) {
            compose.onAllNodesWithText(compose.activity.getString(ScheduleR.string.stats_total_sessions)).fetchSemanticsNodes().isNotEmpty()
        }
        shot("announce")
        val focus = hasAnyAncestor(hasTestTag("stats-day-focus"))
        compose.onNodeWithTag("stats-slot-next").performScrollTo().performClick()
        compose.onNode(hasText(tr("音乐鉴赏", "音樂鑑賞", "Music")) and focus).assertIsDisplayed()
        compose.onNodeWithTag("stats-slot-prev").performClick()
        compose.onNode(hasText(tr("程序设计", "程式設計", "Programming")) and focus).assertIsDisplayed()
        val sunday = compose.onNodeWithTag("stats-day-7").performScrollTo().assertIsDisplayed()
        val bounds = sunday.getBoundsInRoot()
        assertTrue(bounds.right - bounds.left >= 48.dp && bounds.bottom - bounds.top >= 48.dp)
        sunday.performClick()
        val emptyDay = compose.activity.getString(ScheduleR.string.stats_no_match_day, compose.activity.getString(weekdayNameRes(7)))
        compose.onNode(hasText(emptyDay) and focus).performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag("stats-filter-early").performScrollTo().performClick()
        compose.onNodeWithTag("stats-day-focus").performScrollTo().assertIsDisplayed()
        shot("announce-early")
        fun checkAttendance(percent: Int) {
            compose.onNodeWithTag("term-stats-rate").performScrollTo().assertIsDisplayed()
            compose.onNodeWithText(compose.activity.getString(ScheduleR.string.stats_attendance_rate, percent)).assertIsDisplayed()
        }
        checkAttendance(83)
        compose.onNodeWithTag("stats-filter-all").performScrollTo().performClick()
        compose.onNodeWithTag("term-stats-weeks").performScrollTo().assertIsDisplayed()
        shot("announce-weeks")
        compose.onNodeWithTag("stats-course-toggle").performScrollTo().performClick()
        checkAttendance(75)
        shot("announce-progress")
        compose.onNodeWithTag("stats-single").performClick()
        compose.onNodeWithTag("stats-pick-week").assertIsDisplayed()
        shot("announce-single")
        compose.onNodeWithTag("stats-pick-week").performClick()
        compose.onNodeWithTag("stats-current-week").assertIsDisplayed()
        shot("announce-picker")
        compose.onNodeWithTag("stats-current-week").performClick()
    }

    @Test fun theStatisticsOfATermShowItsTotalsAndCourseShares() {
        assumeTrue(enabled())
        openTermManagement()
        clickActionOfRow(sourceName, compose.activity.getString(R.string.term_action_stats))
        compose.onNodeWithTag("term-stats-dialog").assertIsDisplayed()
        // Statistics load asynchronously; wait for the totals to appear.
        try {
            compose.waitUntil(8_000) {
                compose.onAllNodesWithText(compose.activity.getString(ScheduleR.string.stats_total_sessions)).fetchSemanticsNodes().isNotEmpty()
            }
        } catch (error: Throwable) {
            shot("stats-not-loaded")
            throw error
        }
        compose.onNodeWithText(compose.activity.getString(ScheduleR.string.stats_total_sessions)).assertIsDisplayed()
        shot("stats")
        compose.onNodeWithText(compose.activity.getString(ScheduleR.string.stats_by_course)).performScrollTo().assertIsDisplayed()
        compose.onNode(hasText("高等数学") and hasAnyAncestor(hasTestTag("stats-progress")))
            .performScrollTo().assertIsDisplayed()
        compose.onNodeWithContentDescription(compose.activity.getString(ScheduleR.string.schedule_action_close)).performClick()
    }

    @Test fun filtersAndWeekNavigationFollowTheSameTimetableAsMcp() {
        assumeTrue(enabled())
        val source = runBlocking { termRepo.activeTermId() }
        runBlocking {
            // This Saturday is a national holiday but an explicit teaching day on the test timetable.
            DataStoreUserPreferencesRepository(context).upsertHolidayCalendarEntry(
                HolidayCalendarEntry("2026-10-03", HolidayEntryKind.Workday),
            )
            manualRepo.addCourse(CourseItem("qa-lab", "物理实验", weeks = listOf(1), time = CourseTimeSlot(3, 3, 4),
                reminderStartTime = "14:00", reminderEndTime = "15:30"))
            manualRepo.addCourse(CourseItem("qa-evening", "晚间选修", weeks = listOf(1, 3), time = CourseTimeSlot(6, 9, 10),
                reminderStartTime = "19:00", reminderEndTime = "20:30"))
            val app = (context.applicationContext as ClassScheduleApplication).appContainer
            val stats = app.scheduleMcpTools.call("get_term_stats", buildJsonObject { put("termId", source); put("week", 1) }) { false }
            assertEquals(3, stats.getValue("totalSessions").jsonPrimitive.int)
            assertEquals(6, stats.getValue("totalPeriods").jsonPrimitive.int)
            assertEquals(1, stats.getValue("eveningSessions").jsonPrimitive.int)
            assertEquals(1, stats.getValue("weekendSessions").jsonPrimitive.int)
        }
        openTermManagement()
        clickActionOfRow(sourceName, compose.activity.getString(R.string.term_action_stats))
        compose.waitUntil(10_000) { compose.onAllNodesWithTag("stats-total").fetchSemanticsNodes().isNotEmpty() }
        fun checkCount(n: Int) = compose.onNodeWithTag("stats-total").assertTextEquals(compose.activity.getString(ScheduleR.string.stats_count_sessions, n))
        fun tap(tag: String) = compose.onNodeWithTag(tag).performScrollTo().assertIsDisplayed().performClick()
        checkCount(6)
        tap("stats-filter-early")
        compose.onNodeWithTag("stats-filter-early").assertIsSelected()
        val inStats = hasAnyAncestor(hasTestTag("term-stats"))
        compose.onNode(hasText("晚间选修") and inStats).assertDoesNotExist()
        compose.onNode(hasText("物理实验") and inStats).assertDoesNotExist()
        compose.onNode(hasText("高等数学") and hasAnyAncestor(hasTestTag("stats-day-focus"))).performScrollTo().assertIsDisplayed()
        shot("early")
        tap("stats-filter-evening")
        compose.onNode(hasText("高等数学") and inStats).assertDoesNotExist()
        tap("term-stats-week-2")
        checkCount(1)
        compose.onNodeWithTag("stats-empty-scope").performScrollTo().assertIsDisplayed()
        tap("stats-prev")
        compose.onNodeWithTag("stats-prev").assertIsNotEnabled()
        checkCount(3)
        tap("stats-filter-weekend")
        compose.onNode(hasText("晚间选修") and hasAnyAncestor(hasTestTag("stats-day-focus"))).performScrollTo().assertIsDisplayed()
        tap("stats-pick-week")
        val caption = compose.activity.getString(ScheduleR.string.stats_distribution, compose.activity.getString(ScheduleR.string.stats_weekend))
        compose.onNode(hasText(caption) and inStats.not()).assertIsDisplayed()
        compose.onNodeWithTag("term-stats-week-3").performClick()
        checkCount(2)
        compose.onNodeWithTag("stats-next").assertIsNotEnabled()
        tap("stats-filter-all")
        tap("stats-day-1")
        compose.onNode(hasText("高等数学") and hasAnyAncestor(hasTestTag("stats-day-focus"))).performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag("stats-term").performClick()
        checkCount(6)
    }

    @Test fun settingMissingStartDateReloadsStatsForAnEmptyTerm() {
        assumeTrue(enabled())
        val name = "QA空学期"
        val term = runBlocking { termRepo.createTerm(name, null) }
        try {
            openTermManagement()
            clickActionOfRow(name, compose.activity.getString(R.string.term_action_stats))
            compose.waitUntil(8_000) { compose.onAllNodesWithTag("term-stats-empty").fetchSemanticsNodes().isNotEmpty() }
            compose.onNode(hasText(compose.activity.getString(R.string.term_action_date)) and
                hasAnyAncestor(hasTestTag("term-stats-empty"))).performClick()
            compose.onNodeWithText(compose.activity.getString(R.string.term_date_confirm)).performClick()
            compose.waitUntil(8_000) { compose.onAllNodesWithTag("stats-total").fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithTag("stats-total").assertTextEquals(compose.activity.getString(ScheduleR.string.stats_count_sessions, 0))
            compose.onNodeWithText(compose.activity.getString(ScheduleR.string.stats_no_courses)).performScrollTo().assertIsDisplayed()
        } finally {
            runBlocking { termRepo.deleteTerm(term.id) }
        }
    }

    @Test fun copyingATermBringsItsCourseIntoANewTermWithoutActivatingIt() {
        assumeTrue(enabled())
        openTermManagement()
        val activity = compose.activity
        clickActionOfRow(sourceName, activity.getString(R.string.term_action_copy))
        compose.onNodeWithTag("term-copy-name").performTextReplacement("QA副本学期")
        shot("copy-dialog")
        compose.onNodeWithTag("term-copy-confirm").performClick()
        compose.waitUntil(8_000) { runBlocking { termRepo.termsFlow.first().any { it.name == "QA副本学期" } } }
        val copy = runBlocking { termRepo.termsFlow.first().first { it.name == "QA副本学期" } }
        // The term appears first; its courses are written a moment later, so wait for them.
        compose.waitUntil(8_000) { runBlocking { manualRepo.coursesFor(copy.id).isNotEmpty() } }
        val source = runBlocking { termRepo.termsFlow.first().first { it.name == sourceName } }
        val copiedCourses = runBlocking { manualRepo.coursesFor(copy.id) }
        val diag = runBlocking {
            val parts = mutableListOf<String>()
            for (t in termRepo.termsFlow.first()) parts += "${t.name}[${t.id.take(6)}] courses=${manualRepo.coursesFor(t.id).size}"
            parts.joinToString("; ")
        }
        assertEquals("copied courses (terms: $diag)", listOf("高等数学"), copiedCourses.map { it.title })
        assertTrue("weeks are cleared for the new term", copiedCourses.single().weeks.isEmpty())
        assertTrue("the copy does not take over the active term", runBlocking { termRepo.activeTermIdFlow.first() } == source.id)
        assertEquals(copiedCourses.size, runBlocking { manualRepo.coursesFor(source.id) }.size)
        shot("copied")
    }

    @Test fun archivingHidesATermUnderArchivedAndCanBeUndone() {
        assumeTrue(enabled())
        val archiveName = "QA归档学期"
        runBlocking { termRepo.createTerm(archiveName, null) }
        openTermManagement()
        val activity = compose.activity
        clickActionOfRow(archiveName, activity.getString(R.string.term_action_archive))
        compose.waitUntil(8_000) { runBlocking { termRepo.termsFlow.first().any { it.name == archiveName && it.archived } } }
        compose.onNodeWithText(activity.getString(R.string.term_archived_title)).performScrollTo().assertIsDisplayed()
        shot("archived")
        clickActionOfRow(archiveName, activity.getString(R.string.term_action_unarchive))
        compose.waitUntil(8_000) { runBlocking { termRepo.termsFlow.first().any { it.name == archiveName && !it.archived } } }
    }
}
