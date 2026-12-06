package com.x500x.cursimple.app

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performImeAction
import androidx.test.platform.app.InstrumentationRegistry
import com.x500x.cursimple.BuildConfig
import com.x500x.cursimple.R
import com.x500x.cursimple.core.data.AppLanguage
import com.x500x.cursimple.core.data.AppLocale
import com.x500x.cursimple.core.data.DataStoreUserPreferencesRepository
import com.x500x.cursimple.core.data.memo.DataStoreMemoRepository
import com.x500x.cursimple.core.kernel.model.MemoNote
import com.x500x.cursimple.core.kernel.model.memoCourseKey
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.rules.RuleChain
import java.util.UUID
import java.io.File
import com.x500x.cursimple.feature.schedule.R as ScheduleR

class MemoSearchUiQaTest {
    private val compose = createAndroidComposeRule<MainActivity>()
    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext
    private val prefix = "qa-memo-search-${UUID.randomUUID()}"
    private val releaseLanguage = InstrumentationRegistry.getArguments().getString("releaseShotLanguage")
    private var originalLanguage: AppLanguage? = null
    private val checklistText = when (releaseLanguage) {
        AppLanguage.TraditionalChinese.tag -> "繳交報告"
        AppLanguage.English.tag -> "Submit the report"
        else -> "提交报告"
    }
    private val releaseTitle = when (releaseLanguage) {
        AppLanguage.Chinese.tag -> "实验报告"
        AppLanguage.TraditionalChinese.tag -> "實驗報告"
        AppLanguage.English.tag -> "Lab report"
        else -> null
    }
    private val notes = listOf(
        MemoNote("$prefix-title", title = releaseTitle ?: "QA Memo 标题定位",
            body = if (releaseTitle == null) "正文里面写着 PAPAYA_TOKEN。\n- [x] $checklistText" else "- [x] $checklistText"),
        MemoNote("$prefix-done", title = "QA Memo 已完成笔记", completed = true,
            courseKey = memoCourseKey("查找课程 QACOURSE"), courseTitle = "查找课程 QACOURSE",
            body = (1..20).joinToString("\n") { "第 $it 行普通正文" } + "\n- [x] DEEP_SEARCH_TOKEN"),
    )
    private fun enabled() = InstrumentationRegistry.getArguments().getString("memoSearchQa") == "true"
    private val setup = object : ExternalResource() {
        override fun before() {
            if (!enabled()) return
            runBlocking {
                DataStoreUserPreferencesRepository(context).apply {
                    setDisclaimerAccepted(true)
                    setFirstRunGuideCompleted(true)
                    setLastSeenVersionCode(BuildConfig.VERSION_CODE)
                    markIslandStartupPromptShown()
                    markNotificationPermissionStartupAsked()
                    AppLanguage.entries.firstOrNull { it != AppLanguage.System && it.tag == releaseLanguage }
                        ?.let { language ->
                            originalLanguage = preferencesFlow.first().appLanguage
                            setAppLanguage(language)
                            AppLocale.cache(context, language)
                        }
                }
                notes.forEach { DataStoreMemoRepository(context).upsert(it) }
            }
            com.x500x.cursimple.app.reminder.ForceStopMonitor.markPrompted(context)
        }
    }
    @get:Rule val rules: RuleChain = RuleChain.outerRule(setup).around(compose)

    @After fun removeFixtures() {
        if (enabled()) runBlocking {
            notes.forEach { DataStoreMemoRepository(context).remove(it.id) }
            originalLanguage?.let {
                DataStoreUserPreferencesRepository(context).setAppLanguage(it)
                AppLocale.cache(context, it)
            }
        }
    }

    @Test fun toolbarSearchFindsTitleFullBodyAndCompletedCourseNotesAndRestoresFilter() {
        assumeTrue(enabled())
        val context = compose.activity
        compose.onNodeWithContentDescription(context.getString(R.string.main_open_drawer)).performClick()
        compose.onNodeWithText(context.getString(R.string.screen_memos)).performClick()
        compose.onNodeWithText(context.getString(ScheduleR.string.memo_stat_todo)).performClick()
        compose.onNodeWithTag("memo-search-action").assertIsDisplayed().performClick()
        compose.onNodeWithTag("memo-search-field").performTextInput("标题定位")
        compose.onNodeWithText(notes[0].title).performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag("memo-search-field").performTextReplacement("papaya_token")
        compose.onNodeWithText(notes[0].title).performScrollTo().assertIsDisplayed().performClick()
        compose.onNodeWithText(context.getString(ScheduleR.string.memo_editor_view)).assertIsDisplayed()
        compose.onNodeWithContentDescription(context.getString(ScheduleR.string.schedule_action_close)).performClick()
        compose.onNodeWithTag("memo-search-field").performTextReplacement("deep_search_token")
        compose.onNodeWithText(notes[1].title).performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag("memo-search-field").performTextReplacement("qacourse")
        compose.onNodeWithText(notes[1].title).performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag("memo-search-field").performTextReplacement("$prefix-no-match")
        compose.onNodeWithTag("memo-search-empty").assertIsDisplayed()
        compose.onNodeWithTag("memo-search-clear").performClick()
        compose.onNodeWithText(notes[1].title).assertDoesNotExist()
        compose.onNodeWithTag("memo-search-close").performClick()
        compose.onNodeWithTag("memo-search-field").assertDoesNotExist()
        compose.onNodeWithTag("memo-search-action").assertIsDisplayed()
    }

    @Test fun noteAndChecklistCompletionRequireConfirmationInBothDirections() {
        assumeTrue(enabled())
        val activity = compose.activity
        val note = notes.first()
        val repository = DataStoreMemoRepository(context)
        fun saved() = runBlocking { repository.notesFlow.first().single { it.id == note.id } }
        fun dialogButton(resource: Int) = compose.onNode(
            hasText(activity.getString(resource)) and hasClickAction() and hasAnyAncestor(isDialog()) and
                !hasTestTag("memo-complete-confirmation"),
        )
        fun assertPrompt(message: Int, label: String) {
            compose.onNodeWithTag("memo-complete-confirmation").assertIsDisplayed()
            val text = activity.getString(message, label)
            compose.onNode(hasText(text) and hasAnyAncestor(isDialog())).assertIsDisplayed()
        }
        fun capture(name: String) {
            ScreenshotCapture.save(ScreenshotCapture.take(), File(context.filesDir, "memo-qa/$name.png"))
        }

        if (compose.onAllNodesWithText(activity.getString(R.string.main_term_start_missing_title))
                .fetchSemanticsNodes().isNotEmpty()
        ) {
            dialogButton(R.string.main_later).performClick()
        }
        compose.onNodeWithContentDescription(activity.getString(R.string.main_open_drawer)).performClick()
        compose.onNodeWithText(activity.getString(R.string.screen_memos)).performClick()
        compose.onNodeWithTag("memo-search-action").performClick()
        compose.onNodeWithTag("memo-search-field").performTextInput(releaseTitle ?: "PAPAYA_TOKEN")
        if (releaseTitle != null) compose.onNodeWithTag("memo-search-field").performImeAction()
        compose.onNode(hasText(note.title) and !hasSetTextAction()).performScrollTo()

        compose.onNodeWithContentDescription(activity.getString(ScheduleR.string.memo_mark_done)).performClick()
        assertPrompt(ScheduleR.string.memo_complete_confirm_body, note.title)
        assertEquals(note, saved())
        capture("complete-note")
        dialogButton(ScheduleR.string.schedule_action_cancel).performClick()
        assertEquals(note, saved())
        compose.onNodeWithContentDescription(activity.getString(ScheduleR.string.memo_mark_done)).performClick()
        dialogButton(ScheduleR.string.memo_complete_confirm_action).performClick()
        compose.waitUntil(5_000) { saved().completed }

        compose.onNodeWithContentDescription(activity.getString(ScheduleR.string.memo_mark_undone)).performClick()
        assertPrompt(ScheduleR.string.memo_reopen_confirm_body, note.title)
        assertEquals(true, saved().completed)
        capture("reopen-note")
        dialogButton(ScheduleR.string.schedule_action_cancel).performClick()
        assertEquals(true, saved().completed)
        compose.onNodeWithContentDescription(activity.getString(ScheduleR.string.memo_more)).performClick()
        compose.onNodeWithText(activity.getString(ScheduleR.string.memo_mark_undone)).performClick()
        dialogButton(ScheduleR.string.memo_reopen_confirm_action).performClick()
        compose.waitUntil(5_000) { !saved().completed }
        assertEquals(note.body, saved().body)

        val checklistItem = compose.onNode(hasText(checklistText) and hasClickAction())
        checklistItem.performClick()
        assertPrompt(ScheduleR.string.memo_reopen_confirm_body, checklistText)
        dialogButton(ScheduleR.string.schedule_action_cancel).performClick()
        assertEquals(note.body, saved().body)
        checklistItem.performClick()
        dialogButton(ScheduleR.string.memo_reopen_confirm_action).performClick()
        compose.waitUntil(5_000) { saved().checklist.done == 0 }
        checklistItem.performClick()
        assertPrompt(ScheduleR.string.memo_complete_confirm_body, checklistText)
        dialogButton(ScheduleR.string.memo_complete_confirm_action).performClick()
        compose.waitUntil(5_000) { saved().body == note.body }
        assertEquals(false, saved().completed)
    }
}
