package com.x500x.cursimple.app

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.lifecycle.ViewModelProvider
import androidx.test.espresso.Espresso.pressBack
import androidx.test.platform.app.InstrumentationRegistry
import com.x500x.cursimple.BuildConfig
import com.x500x.cursimple.R
import com.x500x.cursimple.app.reminder.ForceStopMonitor
import com.x500x.cursimple.app.util.ScheduleShareCodec
import com.x500x.cursimple.app.util.ScheduleSharePayload
import com.x500x.cursimple.core.data.AppBackupPayload
import com.x500x.cursimple.core.data.AppLanguage
import com.x500x.cursimple.core.data.AppLocale
import com.x500x.cursimple.core.data.DataStoreManualCourseRepository
import com.x500x.cursimple.core.data.DataStoreScheduleRepository
import com.x500x.cursimple.core.data.DataStoreUserPreferencesRepository
import com.x500x.cursimple.core.data.ThemeAccent
import com.x500x.cursimple.core.data.ThemeMode
import com.x500x.cursimple.core.kernel.model.CourseItem
import com.x500x.cursimple.core.kernel.model.CourseTimeSlot
import com.x500x.cursimple.core.plugin.school.SchoolPortalEntry
import com.x500x.cursimple.core.plugin.web.WebSessionPacket
import com.x500x.cursimple.feature.schedule.ScheduleViewModel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.rules.RuleChain
import org.junit.rules.TestName
import java.io.File
import java.time.LocalDate

@OptIn(ExperimentalTestApi::class)
class TermStartImportUiTest {
    private val compose = createAndroidComposeRule<MainActivity>()
    private val args get() = InstrumentationRegistry.getArguments()
    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext
    private val app get() = (context.applicationContext as ClassScheduleApplication).appContainer
    private val terms get() = app.termProfileRepository
    private val imports get() = app.scheduleImports
    private val prefs get() = app.userPreferencesRepository
    private val testName = TestName()
    private val course = CourseItem("qa-math", "高等数学", time = CourseTimeSlot(1, 1, 2), weeks = (1..16).toList())
    private val fixture = object : ExternalResource() {
        private var restore: suspend () -> Unit = {}

        override fun before() {
            assumeTrue(args.getString("termStartQa") == "true" && context.packageName.endsWith(".ci"))
            val dark = args.getString("qaDark") == "true"
            runBlocking {
                app.bootstrapJob.join()
                val preferences = DataStoreUserPreferencesRepository(context)
                val manual = DataStoreManualCourseRepository(context, terms)
                val schedules = DataStoreScheduleRepository(context, terms)
                val savedPreferences = preferences.exportBackupSnapshot()
                val savedManual = manual.exportBackupSnapshot()
                val savedSchedules = schedules.exportBackupSnapshot()
                val savedLanguage = AppLocale.current(context)
                val savedTerms = terms.termsFlow.first().map { it.id }.toSet()
                val previous = terms.activeTermId()
                restore = {
                    terms.setActiveTerm(previous)
                    terms.termsFlow.first().filterNot { it.id in savedTerms }.forEach { terms.deleteTerm(it.id) }
                    manual.restoreBackupSnapshot(savedManual)
                    schedules.restoreBackupSnapshot(savedSchedules)
                    preferences.restoreBackupSnapshot(savedPreferences)
                    AppLocale.cache(context, savedLanguage)
                }
                terms.setActiveTerm(terms.createTerm("测试学期", null).id)
                prefs.setTermStartUserDecided(true)
                prefs.setTermStartDate(null)
                prefs.setDisclaimerAccepted(true)
                prefs.setFirstRunGuideCompleted(testName.methodName != "firstRunImportWaitsForGuide")
                prefs.markFirstRunPermissionsReviewed()
                prefs.markNotificationPermissionStartupAsked()
                prefs.markIslandStartupPromptShown()
                prefs.setLastSeenVersionCode(BuildConfig.VERSION_CODE)
                prefs.setAutoUpdateEnabled(false)
                prefs.setAppLanguage(AppLanguage.Chinese)
                prefs.setThemeMode(if (dark) ThemeMode.Dark else ThemeMode.Light)
                prefs.setThemeAccent(if (dark) ThemeAccent.Blue else ThemeAccent.Green)
            }
            AppLocale.cache(context, AppLanguage.Chinese)
            ForceStopMonitor.markPrompted(context)
        }
        override fun after() = runBlocking { restore() }
    }
    @get:Rule val rules: RuleChain = RuleChain.outerRule(testName).around(fixture).around(compose)

    private fun text(resource: Int) = compose.activity.getString(resource)
    private fun waitFor(resource: Int) {
        compose.waitUntilAtLeastOneExists(hasText(text(resource)), 15_000)
        compose.onNodeWithText(text(resource)).assertIsDisplayed()
    }
    private fun click(resource: Int) = compose.onNode(hasText(text(resource)) and hasClickAction()).performClick()
    private fun later() {
        waitFor(R.string.main_term_start_missing_title)
        click(R.string.main_later)
        compose.waitUntilDoesNotExist(hasText(text(R.string.main_term_start_missing_title)))
    }
    private fun noPrompt() {
        compose.mainClock.advanceTimeBy(600)
        compose.onNodeWithText(text(R.string.main_term_start_missing_title)).assertDoesNotExist()
        compose.onNodeWithText(text(R.string.main_term_start_review_title)).assertDoesNotExist()
    }
    private fun capture(name: String) {
        compose.waitForIdle()
        ScreenshotCapture.save(ScreenshotCapture.take(), File(context.filesDir, "term-qa/$name.png"))
    }
    private fun openImport() {
        compose.onNodeWithContentDescription(text(R.string.main_add_to_schedule)).performClick()
        click(R.string.main_import_export)
        compose.waitUntilAtLeastOneExists(hasText(text(R.string.ie_text_import_title)), 10_000)
    }
    private fun preview(date: LocalDate? = null) {
        val payload = ScheduleSharePayload(termName = "秋季课表", termStartDate = date?.toString(), manualCourses = listOf(course))
        compose.onNode(hasText(text(R.string.ie_text_import_title)) and hasClickAction()).performScrollTo().performClick()
        compose.onNodeWithTag("schedule-text-input").performTextReplacement(ScheduleShareCodec.encode(payload))
        compose.onNodeWithTag("schedule-text-import").performClick()
        waitFor(R.string.ie_import_confirm_title)
    }
    private fun confirmImport() {
        click(R.string.ie_import_confirm_action)
        compose.waitUntilDoesNotExist(hasText(text(R.string.ie_import_confirm_title)), 15_000)
        assertNotNull(runBlocking { imports.pendingStartReviews.first()[terms.activeTermId()] })
        noPrompt()
        pressBack()
    }

    @Test fun shareCodeWaitsForReturnAndLaterLeavesTheToolbarAvailable() {
        later()
        val initial = runBlocking { terms.activeTermId() }
        openImport()
        preview()
        click(R.string.ie_cancel)
        noPrompt()
        assertEquals(initial, runBlocking { terms.activeTermId() })
        assertNull(runBlocking { imports.pendingStartReviews.first()[initial] })
        preview()
        confirmImport()
        waitFor(R.string.main_term_start_missing_title)
        capture("missing")
        later()
        openImport()
        pressBack()
        noPrompt()
        val warning = compose.onNodeWithContentDescription(text(R.string.main_set_term_start))
        warning.assertIsDisplayed().performClick()
        click(R.string.main_go_to_settings)
        waitFor(R.string.main_pick_term_start)
        capture("picker")
        click(R.string.main_cancel)
        noPrompt()
        warning.performClick()
        click(R.string.main_go_to_settings)
        val today = LocalDate.now()
        val lastDay = today.withDayOfMonth(today.lengthOfMonth())
        compose.onNodeWithTag("calendar-day-$lastDay").assertIsDisplayed().performClick()
        click(R.string.main_confirm)
        compose.waitUntilDoesNotExist(hasContentDescription(text(R.string.main_set_term_start)), 10_000)
        val saved = runBlocking { prefs.preferencesFlow.first().termStartDate }
        assertEquals(lastDay, saved)
        openImport()
        preview()
        confirmImport()
        waitFor(R.string.main_term_start_missing_title)
        assertNull(runBlocking { prefs.preferencesFlow.first().termStartDate })
        pressBack()
        noPrompt()
    }

    @Test fun datedImportOffersReviewAndKeepsTheActualImportedDate() {
        later()
        val start = LocalDate.of(2026, 9, 7)
        val previous = runBlocking { terms.activeTermId() }
        openImport()
        preview(start)
        confirmImport()
        waitFor(R.string.main_term_start_review_title)
        compose.onNodeWithText("2026 年 9 月 7 日", substring = true).assertIsDisplayed()
        capture("review")
        click(R.string.main_term_start_keep)
        noPrompt()
        compose.onNodeWithContentDescription(text(R.string.main_set_term_start)).assertDoesNotExist()
        runBlocking {
            assertNull(app.readTermProfile(previous)?.termStartDate)
            assertEquals(start.toString(), app.readTermProfile(terms.activeTermId())?.termStartDate)
            assertEquals(start, prefs.preferencesFlow.first().termStartDate)
        }
        openImport()
        pressBack()
        noPrompt()
        // Re-importing the exact same courses without a major change should not re-prompt.
        runBlocking { imports.save(null, listOf(course), null, null) {} }
        noPrompt()
        // Replacing the timetable with different courses (a major change) prompts to review the start date.
        val replacement = CourseItem("qa-linear", "线性代数", time = CourseTimeSlot(2, 3, 4), weeks = (1..16).toList())
        runBlocking { imports.save(null, listOf(replacement), null, null) {} }
        waitFor(R.string.main_term_start_review_title)
        click(R.string.main_term_start_edit)
        waitFor(R.string.main_pick_term_start)
        click(R.string.main_cancel)
        noPrompt()
        assertEquals(start, runBlocking { prefs.preferencesFlow.first().termStartDate })
    }

    @Test fun reviewedAiImportWaitsForItsOwnTermAndSkipsDuplicates() {
        later()
        val id = runBlocking {
            val target = terms.createTerm("AI 测试", null)
            val tools = app.scheduleMcpTools
            assertEquals(1, tools.appendReviewedCourses(tools.timetable(target.id), listOf(course)))
            target.id
        }
        noPrompt()
        runBlocking {
            terms.setActiveTerm(id)
            app.syncActiveTerm()
        }
        later()
        runBlocking {
            val tools = app.scheduleMcpTools
            assertEquals(0, tools.appendReviewedCourses(tools.timetable(id), listOf(course)))
            // Appending another course incrementally to a populated term should not re-prompt.
            val extra = CourseItem("qa-physics", "大学物理", time = CourseTimeSlot(3, 5, 6), weeks = (1..16).toList())
            assertEquals(1, tools.appendReviewedCourses(tools.timetable(id), listOf(extra)))
        }
        noPrompt()
    }

    @Test fun failureAndStaleAcknowledgementCannotConsumeTheNextImport() {
        later()
        openImport()
        runBlocking {
            val id = terms.activeTermId()
            val result = runCatching { imports.save(null, listOf(course), null, null) { error("test failure") } }
            assertTrue(result.isFailure)
            assertNull(imports.pendingStartReviews.first()[id])
            imports.completed(id)
            val first = imports.pendingStartReviews.first().getValue(id)
            imports.completed(id)
            imports.dismissStartReview(id, first)
            assertNotEquals(first, imports.pendingStartReviews.first().getValue(id))
        }
        noPrompt()
        pressBack()
        later()
        noPrompt()
    }

    @Test fun firstRunImportWaitsForGuide() {
        compose.waitUntilAtLeastOneExists(hasTestTag("first-run-guide"), 15_000)
        runBlocking { imports.save(null, listOf(course), null, null) {} }
        noPrompt()
        click(R.string.guide_skip)
        later()
        noPrompt()
    }

    @Test fun portalImportWaitsForOverwriteOrNewTermApproval() {
        later()
        val model = compose.runOnIdle { ViewModelProvider(compose.activity)[ScheduleViewModel::class.java] }
        val url = "https://example.org/schedule"
        fun submit(title: String) {
            compose.runOnIdle { model.startSchoolPortal(SchoolPortalEntry("qa", "测试学校", url)) }
            compose.waitUntil(10_000) { model.uiState.value.pendingWebSession != null }
            val draft = """{"termId":"school-id","courses":[{"title":"$title","dayOfWeek":1,"startNode":1,"endNode":2,"weeks":[1,2]}]}"""
            compose.runOnIdle {
                model.completeWebSession(WebSessionPacket(url, scheduleDraftJson = draft, timestamp = "2026-09-07T10:00:00Z"))
            }
            compose.waitUntil(15_000) { !model.uiState.value.isSyncing && model.uiState.value.pendingWebSession == null }
        }
        val original = runBlocking { terms.activeTermId() }
        submit("高等数学")
        later()
        submit("线性代数")
        waitFor(R.string.import_diff_title)
        noPrompt()
        click(R.string.import_diff_cancel)
        noPrompt()
        assertEquals("高等数学", runBlocking { app.readTermSnapshot(original)?.courses?.single()?.title })
        submit("线性代数")
        waitFor(R.string.import_diff_title)
        click(R.string.import_diff_overwrite)
        later()
        assertEquals(original, runBlocking { terms.activeTermId() })
        submit("大学英语")
        waitFor(R.string.import_diff_title)
        click(R.string.import_diff_new_term)
        click(R.string.import_diff_new_term_confirm)
        later()
        assertNotEquals(original, runBlocking { terms.activeTermId() })
        assertEquals("线性代数", runBlocking { app.readTermSnapshot(original)?.courses?.single()?.title })
        noPrompt()
    }

    @Test fun mcpShareCodeAndRestoringItsCoursesEachPromptOnce() {
        later()
        val id = runBlocking {
            val payload = ScheduleSharePayload(termName = "导入测试", manualCourses = listOf(course))
            val result = app.scheduleMcpTools.call("import_schedule_code", buildJsonObject {
                put("code", ScheduleShareCodec.encode(payload))
            }) { true }
            result.getValue("id").jsonPrimitive.content
        }
        noPrompt()
        runBlocking {
            terms.setActiveTerm(id)
            app.syncActiveTerm()
        }
        later()
        openImport()
        runBlocking {
            val manual = DataStoreManualCourseRepository(context, terms)
            val snapshot = manual.exportBackupSnapshot()
            val target = snapshot.copy(entries = snapshot.entries.filter { it.name.endsWith("__$id") })
            val backup = AppBackupPayload(AppBackupPayload.CURRENT_VERSION, stores = listOf(target))
            manual.replaceAll(emptyList())
            app.restoreAppBackup(backup)
            assertEquals(course.title, manual.coursesFor(id).single().title)
        }
        noPrompt()
        pressBack()
        later()
        noPrompt()
    }
}
