package com.x500x.cursimple.app

import android.content.Intent
import android.text.format.Formatter
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.printToString
import androidx.core.content.FileProvider
import androidx.test.platform.app.InstrumentationRegistry
import com.x500x.cursimple.BuildConfig
import com.x500x.cursimple.R
import com.x500x.cursimple.core.data.DataStoreUserPreferencesRepository
import com.x500x.cursimple.core.data.ThemeMode
import com.x500x.cursimple.core.data.memo.DataStoreMemoRepository
import com.x500x.cursimple.core.data.memo.MemoDocumentStore
import com.x500x.cursimple.core.kernel.model.MemoNote
import com.x500x.cursimple.feature.widget.WidgetDeepLinks
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.rules.RuleChain
import java.io.File
import java.util.UUID
import com.x500x.cursimple.feature.plugin.R as PluginR
import com.x500x.cursimple.feature.schedule.R as ScheduleR

/** Opt-in with real files in `cache/memos/memo-attachment-fixtures`. */
class MemoAttachmentUiQaTest {
    private val compose = createAndroidComposeRule<MainActivity>()
    private val instrumentation get() = InstrumentationRegistry.getInstrumentation()
    private val context get() = instrumentation.targetContext
    private val prefs get() = DataStoreUserPreferencesRepository(context)
    private val notes get() = DataStoreMemoRepository(context)
    private val noteId = "qa-attachment-${UUID.randomUUID()}"
    private val enabled get() = InstrumentationRegistry.getArguments().getString("memoAttachmentQa") == "true"
    private var savedTheme: ThemeMode? = null
    private val setup = object : ExternalResource() {
        override fun before() {
            if (!enabled) return
            runBlocking {
                prefs.apply {
                    setDisclaimerAccepted(true)
                    setFirstRunGuideCompleted(true)
                    setLastSeenVersionCode(BuildConfig.VERSION_CODE)
                    markIslandStartupPromptShown()
                    markNotificationPermissionStartupAsked()
                    savedTheme = preferencesFlow.first().themeMode
                    setThemeMode(if (InstrumentationRegistry.getArguments().getString("memoAttachmentTheme") == "dark")
                        ThemeMode.Dark else ThemeMode.Light)
                }
            }
            com.x500x.cursimple.app.reminder.ForceStopMonitor.markPrompted(context)
        }
    }
    @get:Rule val rules: RuleChain = RuleChain.outerRule(setup).around(compose)

    @After fun cleanup() {
        if (!enabled) return
        runBlocking {
            notes.remove(noteId)
            savedTheme?.let { prefs.setThemeMode(it) }
        }
    }

    @Test fun wordPreviewsShowDocxTextPicturesAndLegacyDoc() {
        assumeTrue(enabled)
        openNote("handout.docx", "legacy.doc", "notes.txt")
        openAttachment("handout.docx")
        assertText("课简附件预览测试 · Memo document preview")
        compose.onNodeWithTag("memo-word-picture").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("表格单元格内容").performScrollTo().assertIsDisplayed()
        capture("docx.png")
        closePreview("handout.docx")

        openAttachment("legacy.doc")
        assertText("Memo legacy Word preview", substring = true)
        capture("doc.png")
        closePreview("legacy.doc")

        openAttachment("notes.txt")
        assertText("备忘录内嵌文本预览", substring = true)
    }

    @Test fun pdfStillRendersPagesAndHandlesPageNavigation() {
        assumeTrue(enabled)
        openNote("handout.pdf")
        openAttachment("handout.pdf")
        waitFor("pdf-page-0")
        compose.onNodeWithTag("pdf-page-0").assertIsDisplayed()
        compose.onNodeWithContentDescription(compose.activity.getString(PluginR.string.extension_pdf_next)).performClick()
        waitFor("pdf-page-1")
        capture("pdf.png")
    }

    @Test fun officeAttachmentsShowFileDetailsInTheNote() {
        assumeTrue(enabled)
        openNote("实验成绩汇总.xlsx", "期末复习课件.pptx")
        for ((name, type) in listOf(
            "实验成绩汇总.xlsx" to ScheduleR.string.memo_attachment_excel,
            "期末复习课件.pptx" to ScheduleR.string.memo_attachment_powerpoint,
        )) {
            val activity = compose.activity
            val extension = name.substringAfterLast('.').uppercase()
            val size = Formatter.formatShortFileSize(activity, fixture(name).length())
            val format = activity.getString(ScheduleR.string.memo_attachment_summary, activity.getString(type), extension)
            val cardSummary = activity.getString(ScheduleR.string.memo_attachment_summary, format, size)
            val card = hasAnyAncestor(hasTestTag("memo-document") and hasAnyDescendant(hasText(name)))
            compose.onNode(card and hasText(cardSummary) and hasAnyAncestor(isDialog()), useUnmergedTree = true)
                .performScrollTo().assertIsDisplayed()

            openAttachment(name)
            waitFor("memo-attachment-details")
            val details = hasAnyAncestor(hasTestTag("memo-attachment-details"))
            capture("details-$extension.png")
            compose.onNode(details and hasText(name), useUnmergedTree = true).assertIsDisplayed()
            compose.onNode(details and hasText(activity.getString(ScheduleR.string.memo_attachment_format, format)),
                useUnmergedTree = true).assertIsDisplayed()
            compose.onNode(details and hasText(activity.getString(ScheduleR.string.memo_attachment_size, size)),
                useUnmergedTree = true).assertIsDisplayed()
            compose.onNode(details and hasText(activity.getString(ScheduleR.string.memo_attachment_open_external)),
                useUnmergedTree = true).assertIsDisplayed()
            compose.onNode(details and hasText(activity.getString(ScheduleR.string.schedule_action_close))).performClick()
            compose.waitUntil(8_000) { compose.onAllNodes(hasTestTag("memo-attachment-details")).fetchSemanticsNodes().isEmpty() }
        }
    }

    @Test fun audioAndVideoStartPauseAndSeekInTheMemo() {
        assumeTrue(enabled)
        openNote("lecture.mp3", "lecture.mp4")
        for (name in listOf("lecture.mp3", "lecture.mp4")) {
            openAttachment(name)
            val toggle = inPreview(name, hasTestTag("memo-media-toggle"))
            compose.waitUntil(10_000) { compose.onAllNodes(toggle).fetchSemanticsNodes().isNotEmpty() }
            if (name.endsWith(".mp4")) compose.onNode(inPreview(name, hasTestTag("memo-video-surface"))).assertIsDisplayed()
            compose.onNode(toggle).performClick()
            val pause = compose.activity.getString(ScheduleR.string.memo_attachment_pause)
            compose.onNode(toggle and hasContentDescription(pause)).assertIsDisplayed()
            compose.waitUntil(10_000) {
                val advanced = inPreview(name, hasTestTag("memo-media-position") and hasText("0:00").not())
                compose.onAllNodes(advanced).fetchSemanticsNodes().isNotEmpty()
            }
            compose.onNode(toggle).performClick()
            val play = compose.activity.getString(ScheduleR.string.memo_attachment_play)
            compose.onNode(toggle and hasContentDescription(play)).assertIsDisplayed()
            compose.onNode(inPreview(name, hasTestTag("memo-media-seek")))
                .performSemanticsAction(SemanticsActions.SetProgress) { it(7_000f) }
            compose.onNode(inPreview(name, hasTestTag("memo-media-position") and hasText("0:07"))).assertIsDisplayed()
            capture(name.substringAfterLast('.') + ".png")
            closePreview(name)
        }
    }

    @Test fun damagedFilesShowAnErrorAndAllowReturningToTheNote() {
        assumeTrue(enabled)
        openNote("broken.docx", "broken.mp4")
        for ((name, message) in listOf(
            "broken.docx" to ScheduleR.string.memo_attachment_preview_error,
            "broken.mp4" to ScheduleR.string.memo_attachment_play_error,
        )) {
            openAttachment(name)
            assertText(compose.activity.getString(message), description = "$name error")
            capture(name.substringAfterLast('.') + "-error.png")
            compose.onNode(inPreview(name, hasText(compose.activity.getString(ScheduleR.string.memo_attachment_retry)))).performClick()
            assertText(compose.activity.getString(message), description = "$name error after retry")
            closePreview(name)
            attachment(name).assertIsDisplayed()
        }
    }

    private fun openNote(vararg names: String) {
        runBlocking {
            val store = MemoDocumentStore(context)
            val body = names.map { name ->
                val source = fixture(name)
                val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", source)
                store.importDocument(uri).markdown()
            }.joinToString("\n\n")
            notes.upsert(MemoNote(noteId, title = "QA 备忘录附件", body = body))
        }
        val activity = compose.activity
        context.startActivity(Intent(context, MainActivity::class.java)
            .putExtra(WidgetDeepLinks.EXTRA_OPEN_MEMO, noteId)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP))
        assertText(activity.getString(ScheduleR.string.memo_editor_view))
    }

    private fun fixture(name: String) = File(context.cacheDir, "memos/memo-attachment-fixtures/$name")

    private fun openAttachment(name: String) {
        attachment(name).performScrollTo().performClick()
        compose.waitForIdle()
    }
    private fun attachment(name: String) = compose.onNode(
        hasTestTag("memo-document") and hasAnyDescendant(hasText(name)) and hasAnyAncestor(isDialog()),
        useUnmergedTree = true,
    )
    private fun inPreview(name: String, matcher: SemanticsMatcher) =
        matcher and hasAnyAncestor(hasTestTag("memo-attachment-preview-$name"))
    private fun closePreview(name: String) {
        val close = compose.activity.getString(ScheduleR.string.schedule_action_close)
        compose.onNode(inPreview(name, hasContentDescription(close))).performClick()
        compose.waitUntil("Close $name", 8_000) {
            compose.onAllNodes(hasTestTag("memo-attachment-preview-$name")).fetchSemanticsNodes().isEmpty()
        }
    }
    private fun waitFor(tag: String) = compose.waitUntil(8_000) {
        compose.onAllNodes(hasTestTag(tag)).fetchSemanticsNodes().isNotEmpty()
    }
    private fun assertText(text: String, substring: Boolean = false, description: String = text) {
        val matcher = hasText(text, substring)
        try {
            compose.waitUntil(description, 12_000) { compose.onAllNodes(matcher).fetchSemanticsNodes().isNotEmpty() }
        } catch (error: androidx.compose.ui.test.ComposeTimeoutException) {
            throw AssertionError(compose.onAllNodes(isDialog(), useUnmergedTree = true).printToString(maxDepth = 5), error)
        }
        compose.onNode(matcher).assertIsDisplayed()
    }
    private fun capture(name: String) =
        ScreenshotCapture.save(ScreenshotCapture.take(), File(context.filesDir, "memo-attachment-qa/$name"))
}
