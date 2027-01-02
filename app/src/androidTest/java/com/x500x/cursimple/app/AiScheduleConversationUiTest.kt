package com.x500x.cursimple.app

import android.app.Instrumentation
import android.content.ClipboardManager
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.net.Uri
import android.os.LocaleList
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.result.ActivityResultRegistry
import androidx.activity.result.ActivityResultRegistryOwner
import androidx.activity.result.contract.ActivityResultContract
import androidx.compose.runtime.mutableStateOf
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotFocused
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performScrollToKey
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.core.app.ActivityOptionsCompat
import androidx.test.platform.app.InstrumentationRegistry
import com.x500x.cursimple.R
import com.x500x.cursimple.app.ai.AiChatChannel
import com.x500x.cursimple.app.ai.AiChatChannelControls
import com.x500x.cursimple.app.ai.AiChatChannelPreferences
import com.x500x.cursimple.app.ai.AiChatHistory
import com.x500x.cursimple.app.ai.AiChatRecord
import com.x500x.cursimple.app.ai.AiChatSessions
import com.x500x.cursimple.app.ai.AiChatStore
import com.x500x.cursimple.app.ai.aiJpegUrl
import com.x500x.cursimple.app.ai.AiImportConfig
import com.x500x.cursimple.app.ai.AiImportPreset
import com.x500x.cursimple.app.ai.AiImportReceipt
import com.x500x.cursimple.app.ai.AiScheduleConversationScreen
import com.x500x.cursimple.app.ai.AiScheduleImportClient
import com.x500x.cursimple.app.ai.AiScheduleQuestion
import com.x500x.cursimple.app.ai.AiScheduleTurn
import com.x500x.cursimple.app.ai.AiSetting
import com.x500x.cursimple.app.ai.AiSettings
import com.x500x.cursimple.app.ai.AiTimetables
import com.x500x.cursimple.app.mcp.TimetableContent
import com.x500x.cursimple.core.data.UserPreferences
import com.x500x.cursimple.core.data.term.TermProfile
import com.x500x.cursimple.core.data.widget.WidgetThemePreferences
import com.x500x.cursimple.app.ai.AiTokenUsage
import com.x500x.cursimple.app.ai.AI_CHAT_IMAGE_MAX_HEIGHT
import com.x500x.cursimple.app.ai.PreparedAiScheduleImage
import com.x500x.cursimple.app.ai.recognizedTerm
import com.x500x.cursimple.app.util.AppDiagnosticsLogger
import com.x500x.cursimple.app.util.LogExporter
import com.x500x.cursimple.core.kernel.model.CourseItem
import com.x500x.cursimple.core.kernel.model.CourseTimeSlot
import com.x500x.cursimple.app.theme.ClassScheduleTheme
import com.x500x.cursimple.core.data.ThemeMode
import com.x500x.cursimple.core.data.ThemeAccent
import com.x500x.cursimple.core.data.ScheduleDisplayPreferences
import com.x500x.cursimple.feature.schedule.R as ScheduleR
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import okhttp3.Call
import okhttp3.EventListener
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer
import okio.Pipe
import okio.buffer
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.io.File
import java.time.LocalDate
import java.util.Locale
import java.util.UUID
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference

class AiScheduleConversationUiTest {
    @get:Rule val compose = createComposeRule()
    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext
    private val active = TermProfile("current", "Current term")
    private val archived = TermProfile("archive", "Earlier term", archived = true)
    private fun exampleTimetables(
        manual: () -> List<CourseItem> = { emptyList() },
        create: suspend (String, TimetableContent, List<CourseItem>) -> String = { _, _, _ -> error("Unexpected create") },
        append: suspend (TimetableContent, List<CourseItem>) -> Int = { _, _ -> error("Unexpected append") },
    ): AiTimetables {
        val state = TermProfileUiState(listOf(active, archived), active.id)
        return AiTimetables(state, load = { id ->
            val courses = manual().takeIf { id == active.id }.orEmpty()
            TimetableContent(state.terms.single { it.id == id }, id == active.id,
                TermSnapshot(null, courses, null, null, 0, courses), null, emptyList())
        }, append = append, create = create)
    }

    private fun waitForTag(tag: String) {
        compose.waitUntil(10_000) { compose.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty() }
    }

    @Test fun localTimetableCanBeReadWithoutAProviderOrExternalServer() {
        val today = LocalDate.of(2026, 12, 14)
        val reads = AtomicInteger()
        compose.setContent {
            ComposerTestLocale {
                ClassScheduleTheme(ThemeMode.Light) {
                    AiScheduleConversationScreen(AiImportConfig("", "", ""), AiScheduleImportClient(), "",
                        today = today, onOpenSettings = { error("A local read does not require provider settings") },
                        onDismiss = {}, mcpToolExecutor = { name, args ->
                            assertEquals("get_schedule", name)
                            assertEquals("""{"date":"2026-12-15","days":1}""", args.toString())
                            reads.incrementAndGet()
                            Json.parseToJsonElement("""{"days":[{"date":"2026-12-15","week":1,"courses":[
                                {"title":"Local calculus","startNode":2,"endNode":3,"location":"A203","teacher":"Lin"},
                                {"title":"Physics","startNode":5,"endNode":6}],"events":[]}]}""").jsonObject
                        })
                }
            }
        }
        compose.onNodeWithTag("ai-schedule-prompt").performTextInput("What classes do I have tomorrow?")
        compose.onNodeWithTag("ai-schedule-send").assertIsEnabled().performSemanticsAction(SemanticsActions.OnClick)
        compose.waitUntil(10_000) { compose.onAllNodesWithText("Local calculus", substring = true).fetchSemanticsNodes().isNotEmpty() }
        val weekday = composerContext.getString(com.x500x.cursimple.core.kernel.model.weekdayNameRes(2))
        compose.onNodeWithText("2026-12-15  $weekday").assertIsDisplayed()
        val course = compose.onNodeWithText("Local calculus", substring = true)
            .assertIsDisplayed().assertTextContains("\nA203  Lin", substring = true)
        val following = compose.onNodeWithText("Physics", substring = true).assertIsDisplayed()
        assertTrue(course.fetchSemanticsNode().boundsInRoot.bottom <= following.fetchSemanticsNode().boundsInRoot.top)
        ScreenshotCapture.save(ScreenshotCapture.take(), File(context.filesDir, "ai-chat-qa/local-timetable.png"))
        assertEquals(1, reads.get())
    }

    @Test fun periodLookupAsksWhichDayThenReadsTheMatchingClass() {
        val today = LocalDate.of(2026, 12, 14)
        val reads = AtomicInteger()
        compose.setContent {
            ComposerTestLocale {
                ClassScheduleTheme(ThemeMode.Dark, ThemeAccent.Purple) {
                    AiScheduleConversationScreen(AiImportConfig("", "", ""), AiScheduleImportClient(), "",
                        today = today, onOpenSettings = { error("A local read does not require provider settings") },
                        onDismiss = {}, mcpToolExecutor = { name, args ->
                            assertEquals("get_schedule", name)
                            assertEquals("""{"date":"2026-12-15","days":1}""", args.toString())
                            reads.incrementAndGet()
                            Json.parseToJsonElement("""{"days":[{"date":"2026-12-15","week":1,"courses":[{"title":"Local calculus","startNode":2,"endNode":3,"location":"Lab 203","teacher":"Prof. Lin"},{"title":"Other course","startNode":4,"endNode":5}],"events":[]}]}""").jsonObject
                        })
                }
            }
        }
        val prompt = compose.onNodeWithTag("ai-schedule-prompt")
        val send = compose.onNodeWithTag("ai-schedule-send")
        prompt.performTextInput("第3节是什么课？")
        send.performClick()
        compose.waitUntil(10_000) {
            compose.onAllNodesWithText(composerContext.getString(R.string.ai_chat_lookup_ask_date)).fetchSemanticsNodes().isNotEmpty()
        }
        assertEquals(0, reads.get())
        prompt.performTextInput("明天")
        send.performClick()
        compose.waitUntil(10_000) { compose.onAllNodesWithText("Local calculus", substring = true).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("Lab 203", substring = true).assertExists()
        compose.onNodeWithText("Prof. Lin", substring = true).assertExists()
        compose.onNodeWithText("Other course", substring = true).assertDoesNotExist()
        assertEquals(1, reads.get())
    }

    @Test fun savedImportListsTheCoursesAfterReopeningEncryptedHistory() {
        val directory = File(context.cacheDir, "import-receipts-${UUID.randomUUID()}")
        val store = AiChatStore(directory)
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
        val course = CourseItem("receipt", "Verified class", weeks = listOf(2), time = CourseTimeSlot(3, 2, 3))
        val receipt = AiImportReceipt("removed-timetable", "Previously saved timetable", listOf(course))
        val earlier = AiScheduleTurn("Earlier import", "Draft", listOf(course.copy(title = "Not confirmed")), id = 1)
        val chat = AiChatRecord(name = "Saved import", turns = listOf(earlier), imports = listOf(receipt))
        try {
            runBlocking { store.save(chat, emptyList()) }
            val chats = AiChatSessions(store, scope)
            compose.setContent {
                ClassScheduleTheme(ThemeMode.Dark, ThemeAccent.Purple) {
                    AiScheduleConversationScreen(AiImportConfig("", "", ""), AiScheduleImportClient(), "",
                        chats = chats, onOpenSettings = {}, onDismiss = {})
                }
            }
            waitForTag("ai-chat-import-history")
            compose.onNodeWithTag("ai-chat-import-history").performClick()
            compose.onNodeWithText("Previously saved timetable").assertIsDisplayed()
            compose.onNodeWithText("Verified class").assertIsDisplayed()
            compose.waitForIdle()
            ScreenshotCapture.save(ScreenshotCapture.take(), File(context.filesDir, "ai-chat-qa/saved-import-history.png"))
            compose.onNodeWithText("Not confirmed").assertDoesNotExist()
            compose.onNodeWithText(context.getString(R.string.settings_close)).performClick()
            compose.onNodeWithTag("ai-history-draft-1").performScrollTo().performClick()
            compose.onNodeWithText("Not confirmed").assertIsDisplayed()
            compose.onNodeWithText(context.getString(R.string.ai_chat_history_draft_note)).assertIsDisplayed()
        } finally {
            scope.cancel()
            directory.deleteRecursively()
        }
    }
    private val composerContext by lazy {
        val languageTag = InstrumentationRegistry.getArguments().getString("aiChatQaLanguage")
        if (languageTag == null) context
        else context.createConfigurationContext(Configuration(context.resources.configuration).apply {
            setLocales(LocaleList(Locale.forLanguageTag(languageTag)))
        })
    }

    @Composable
    private fun ComposerTestLocale(content: @Composable () -> Unit) {
        CompositionLocalProvider(
            LocalConfiguration provides composerContext.resources.configuration,
            LocalResources provides composerContext.resources,
            content = content,
        )
    }

    @Composable
    private fun NarrowScreen(content: @Composable () -> Unit) {
        val width = LocalWindowInfo.current.containerSize.width
        val density = if (width > 0) width / 320f else LocalDensity.current.density
        CompositionLocalProvider(LocalDensity provides Density(density, 1.3f), content = content)
    }

    @Test fun settingsStayLocalAndPermissionEntryRequiresATap() {
        val opened = mutableListOf<AiSetting>()
        val visible = mutableStateOf(true)
        val settings = AiSettings(UserPreferences(aiImportApiKey = "never-export", webDavPassword = "never-export"),
            WidgetThemePreferences(backgroundImageUri = "never-export")) { opened += it; visible.value = false }
        AiSetting.entries.forEach { topic ->
            val result = settings.query(buildJsonObject { put("topic", topic.name) }, context.resources) {}
            assertTrue("never-export" !in result.toString())
        }
        compose.setContent {
            NarrowScreen {
                ClassScheduleTheme(ThemeMode.Dark, ThemeAccent.Purple) {
                    AiScheduleConversationScreen(
                        AiImportConfig("", "", ""), AiScheduleImportClient(), "",
                        onOpenSettings = { error("No API key needed") }, onDismiss = {},
                        settings = settings, visible = visible.value, mcpToolExecutor = { _, _ -> error("No tool dispatch") },
                    )
                }
            }
        }
        compose.onNodeWithTag("ai-schedule-prompt").performTextInput("打开通知权限")
        compose.onNodeWithTag("ai-schedule-send").assertIsDisplayed().assertIsEnabled()
            .performSemanticsAction(SemanticsActions.OnClick)
        waitForTag("ai-setting-open")
        compose.onNodeWithTag("ai-setting-open").assertIsDisplayed()
        ScreenshotCapture.save(ScreenshotCapture.take(), File(context.filesDir, "ai-chat-qa/permission-entry.png"))
        compose.onNodeWithTag("ai-setting-cancel").performClick()
        compose.runOnIdle { assertTrue(opened.isEmpty()) }
        compose.onNodeWithTag("ai-setting-Permissions").performScrollTo().performClick()
        compose.onNodeWithTag("ai-setting-open").performClick()
        compose.onNodeWithTag("ai-chat-screen").assertDoesNotExist()
        compose.runOnIdle { assertEquals(listOf(AiSetting.Permissions), opened); visible.value = true }
        compose.onNodeWithTag("ai-setting-Permissions").performScrollTo().assertIsDisplayed()
    }

    @Test fun modelSettingsCardShowsOnlyRequestedValuesAndCannotGrantPermissions() {
        val opened = mutableListOf<AiSetting>()
        val requests = mutableListOf<String>()
        val client = OkHttpClient.Builder().addInterceptor { chain ->
            val body = Buffer().also { chain.request().body?.writeTo(it) }.readUtf8()
            requests += body
            val result = if ("function_call_output" in body) """{"output_text":"Ready for review"}""" else
                """{"output":[{"type":"function_call","call_id":"a","name":"show_settings","arguments":"{\"topic\":\"ClassNotice\"}"},{"type":"function_call","call_id":"b","name":"grant_permission","arguments":"{}"}]}"""
            Response.Builder().request(chain.request()).code(200).message("OK").protocol(Protocol.HTTP_1_1)
                .body(result.toResponseBody("application/json".toMediaType())).build()
        }.build()
        compose.setContent {
            ClassScheduleTheme(ThemeMode.Light) {
                AiScheduleConversationScreen(
                    AiImportConfig("https://example.org/v1/responses", "fixture", "test"), AiScheduleImportClient(client), "",
                    onOpenSettings = {}, onDismiss = {}, mcpToolExecutor = { _, _ -> error("Invalid dispatch") },
                    settings = AiSettings(UserPreferences(aiImportApiKey = "secret-string", webDavUsername = "secret-string"),
                        WidgetThemePreferences(), open = opened::add),
                )
            }
        }
        compose.onNodeWithTag("ai-schedule-prompt").performTextInput("I want a notification before every class")
        compose.onNodeWithTag("ai-schedule-send").performClick()
        waitForTag("ai-setting-open")
        compose.runOnIdle {
            assertTrue(opened.isEmpty())
            assertEquals(2, requests.size)
            assertTrue(requests.none { "secret-string" in it })
            assertTrue("manualChangeRequired" in requests.last() && "Unknown tool" in requests.last())
        }
        ScreenshotCapture.save(ScreenshotCapture.take(), File(context.filesDir, "ai-chat-qa/notice-entry.png"))
        compose.onNodeWithTag("ai-setting-open").performClick()
        compose.runOnIdle { assertEquals(listOf(AiSetting.ClassNotice), opened) }
    }

    @Test fun archivedPreviewCanBeChangedAndCancelledBeforeSaving() {
        val saved = mutableListOf<String>()
        val course = CourseItem("physics", "Physics", weeks = listOf(3), time = CourseTimeSlot(3, 2, 3))
        compose.setContent {
            NarrowScreen {
                ClassScheduleTheme(ThemeMode.Light) {
                    AiScheduleConversationScreen(
                        AiImportConfig("https://example.org", "fixture", "vision"), AiScheduleImportClient(), "",
                        onOpenSettings = {}, onDismiss = {}, timetables = exampleTimetables(
                            manual = { listOf(course.copy(id = "existing", title = "Existing")) },
                        ) { content, items ->
                            saved += content.term.id
                            items.size
                        },
                        recognize = { _, _, _, prompt, _, _ ->
                            AiScheduleTurn(prompt, "Draft", listOf(course), targetTermId = archived.id)
                        },
                    )
                }
            }
        }
        compose.onNodeWithTag("ai-schedule-prompt").performTextInput("Import into Earlier term")
        compose.onNodeWithTag("ai-schedule-send").performClick()
        waitForTag("ai-preview-target")
        compose.onNodeWithTag("ai-preview-target").assertTextContains(archived.name, substring = true).performClick()
        compose.onNodeWithTag("ai-preview-target-current").performClick()
        waitForTag("ai-preview-confirm")
        compose.onNodeWithTag("ai-preview-target").assertTextContains(active.name, substring = true)
        compose.onNodeWithTag("schedule-course-count-physics").assertIsDisplayed()
        compose.onNodeWithTag("ai-preview-confirm").performClick()
        compose.onNodeWithTag("ai-import-overlap", useUnmergedTree = true).assertTextContains("Existing", substring = true)
        ScreenshotCapture.save(ScreenshotCapture.take(), File(context.filesDir, "ai-chat-qa/conflict-preview.png"))
        compose.onNodeWithText(context.getString(R.string.ie_cancel)).performClick()
        compose.onNodeWithTag("ai-preview-target").performClick()
        compose.onNodeWithTag("ai-preview-target-archive").performClick()
        waitForTag("ai-preview-confirm")
        compose.onNodeWithTag("schedule-course-existing").assertDoesNotExist()
        compose.onNodeWithTag("ai-preview-confirm").assertIsDisplayed()
        ScreenshotCapture.save(ScreenshotCapture.take(), File(context.filesDir, "ai-chat-qa/archived-preview.png"))
        compose.onNodeWithTag("ai-preview-confirm").performClick()
        compose.onNodeWithTag("ai-import-overlap", useUnmergedTree = true).assertDoesNotExist()
        compose.onNodeWithText(context.getString(R.string.ie_cancel)).performClick()
        compose.runOnIdle { assertTrue(saved.isEmpty()) }
        compose.onNodeWithTag("ai-preview-confirm").performClick()
        compose.onNodeWithTag("ai-import-save").performClick()
        compose.runOnIdle { assertEquals(listOf("archive"), saved) }
    }

    @Test fun creatingTimetableRequiresSeparateConfirmationAndSavesOnce() {
        val saved = mutableListOf<String>()
        val course = CourseItem("math", "Math", weeks = listOf(1), time = CourseTimeSlot(3, 2, 3))
        val timetables = exampleTimetables(create = { name, content, items ->
            assertEquals(active, content.term)
            assertEquals(listOf(course), items)
            saved += name
            "created"
        })
        compose.setContent {
            ClassScheduleTheme(ThemeMode.Dark) {
                AiScheduleConversationScreen(
                    AiImportConfig("https://example.org", "fixture", "vision"), AiScheduleImportClient(), "",
                    onOpenSettings = {}, onDismiss = {}, timetables = timetables,
                    recognize = { _, _, _, prompt, _, _ -> AiScheduleTurn(prompt, "Draft", listOf(course)) },
                )
            }
        }
        compose.onNodeWithTag("ai-schedule-prompt").performTextInput("Import")
        compose.onNodeWithTag("ai-schedule-send").performClick()
        waitForTag("ai-preview-confirm")
        compose.onNodeWithText(context.getString(R.string.ai_chat_preview_new)).performClick()
        compose.onNodeWithTag("ai-preview-confirm").performClick()
        compose.onNodeWithText(context.getString(R.string.ie_cancel)).performClick()
        compose.runOnIdle { assertTrue(saved.isEmpty()) }
        compose.onNodeWithTag("ai-preview-confirm").performClick()
        compose.onNodeWithTag("ai-import-name").performTextReplacement("  ")
        compose.onNodeWithTag("ai-import-save").assertIsNotEnabled()
        compose.onNodeWithTag("ai-import-name").performTextReplacement("  Autumn  ")
        compose.onNodeWithTag("ai-import-save").assertIsEnabled().performClick()
        compose.runOnIdle { assertEquals(listOf("Autumn"), saved) }
    }

    @Test fun comparisonDefaultsToMissingWeeksAndMakesRepeatImportExplicit() {
        val original = CourseItem("manual", "大学英语", weeks = listOf(1, 2), time = CourseTimeSlot(1, 1, 2))
        val candidate = original.copy(id = "recognized", weeks = (1..4).toList())
        val lab = candidate.copy(id = "new-lab", title = "物理实验", time = CourseTimeSlot(3, 3, 4))
        val uncertain = original.copy(id = "alias", title = "大学英语 A")
        val existing = mutableStateOf(listOf(original))
        val saved = mutableListOf<List<CourseItem>>()
        val theme = if (InstrumentationRegistry.getArguments().getString("aiChatDark") == "true") ThemeMode.Dark else ThemeMode.Light
        compose.setContent {
            ComposerTestLocale {
                ClassScheduleTheme(theme, ThemeAccent.Purple) {
                    AiScheduleConversationScreen(
                        AiImportConfig("https://example.org", "fixture", "vision"), AiScheduleImportClient(), "",
                        timetables = exampleTimetables(manual = { existing.value }) { _, courses ->
                            saved += courses
                            existing.value += courses
                            courses.size
                        },
                        onOpenSettings = {}, onDismiss = {},
                        recognize = { _, _, _, prompt, _, _ ->
                            AiScheduleTurn(prompt, "课表已识别", listOf(candidate, lab, uncertain))
                        },
                    )
                }
            }
        }
        fun send(prompt: String) {
            compose.onNodeWithTag("ai-schedule-prompt").performTextInput(prompt)
            compose.onNodeWithTag("ai-schedule-send").performSemanticsAction(SemanticsActions.OnClick)
            waitForTag("ai-preview-select")
        }
        fun count(missing: Int, present: Int, uncertain: Int) {
            compose.onNodeWithText(composerContext.getString(R.string.ai_import_comparison_counts, missing, present, uncertain))
                .assertIsDisplayed()
        }
        fun details() = compose.onNodeWithTag("ai-preview-select").assertIsEnabled().performClick()
        fun row(id: String): androidx.compose.ui.test.SemanticsNodeInteraction {
            compose.onNodeWithTag("ai-import-comparison-list", useUnmergedTree = true).performScrollToKey(id)
            return compose.onNodeWithTag("ai-import-match-$id").performScrollTo()
        }

        send("导入这个完整课表，帮我检查有没有漏课")
        count(2, 1, 1)
        details()
        row("recognized-Missing").assertIsOn().assertTextContains("3–4", substring = true)
        row("new-lab-Missing").assertIsOn()
        row("alias-PossibleDuplicate").assertIsOff()
        row("recognized-AlreadyPresent").assertIsOff()
        ScreenshotCapture.save(ScreenshotCapture.take(), File(context.filesDir, "ai-chat-qa/import-comparison.png"))
        compose.onNodeWithTag("ai-import-comparison-done").performClick()
        compose.onNodeWithTag("ai-preview-confirm").performClick()
        compose.runOnIdle { assertTrue(saved.isEmpty()) }
        compose.onNodeWithTag("ai-import-save").performClick()
        compose.runOnIdle {
            assertEquals(listOf(3, 4), saved.single().first { it.title == candidate.title }.weeks)
            assertEquals(lab, saved.single().first { it.title == lab.title })
            assertEquals(original, existing.value.first())
        }

        send("再导入一次，核对有哪些重复")
        count(0, 2, 1)
        compose.onNodeWithTag("ai-preview-confirm").assertIsNotEnabled()
        details()
        row("recognized-AlreadyPresent").assertIsOff().performClick().assertIsOn()
        compose.onNodeWithTag("ai-import-comparison-done").performClick()
        compose.onNodeWithTag("ai-preview-confirm").assertIsEnabled().performClick()
        compose.onNodeWithTag("ai-import-confirm-duplicates", useUnmergedTree = true).assertIsDisplayed()
        compose.onNodeWithText(composerContext.getString(R.string.ie_cancel)).performClick()
        compose.runOnIdle { assertEquals(1, saved.size) }
        compose.onNodeWithTag("ai-preview-confirm").performClick()
        compose.onNodeWithTag("ai-import-save").performClick()
        compose.runOnIdle {
            assertEquals((1..4).toList(), saved.last().single().weeks)
            assertTrue(saved.last().single().id !in listOf(original.id, candidate.id))
            assertEquals(original, existing.value.first())
        }

        send("只核对这份课表，不导入")
        count(0, 2, 1)
        compose.onNodeWithTag("ai-preview-confirm").assertDoesNotExist()
        details()
        compose.onNodeWithTag("ai-import-comparison-list", useUnmergedTree = true)
            .performScrollToKey("recognized-AlreadyPresent")
        compose.onNodeWithTag("ai-import-match-recognized-AlreadyPresent", useUnmergedTree = true)
            .performScrollTo().assertIsDisplayed()
        compose.runOnIdle { assertEquals(2, saved.size) }
    }

    @Test fun inactiveImportRejectsStalePreviewAndLeavesActiveTermAlone() = runBlocking {
        val app = (context.applicationContext as ClassScheduleApplication).appContainer
        val terms = app.termProfileRepository
        app.bootstrapJob.join()
        val previous = terms.activeTermId()
        val target = terms.createTerm("Test ${UUID.randomUUID()}", "2026-09-07")
        try {
            val tools = app.scheduleMcpTools
            val before = tools.timetable(target.id)
            val course = CourseItem("fixture", "Physics", weeks = listOf(2), time = CourseTimeSlot(2, 3, 4), aiRecognized = true)
            terms.setTermArchived(target.id, true)
            assertTrue(runCatching { tools.appendReviewedCourses(before, listOf(course)) }.isFailure)
            val reviewed = tools.timetable(target.id)
            assertTrue(reviewed.snapshot.manualCourses.isEmpty())
            assertEquals(1, tools.appendReviewedCourses(reviewed, listOf(course)))
            assertTrue(runCatching { tools.appendReviewedCourses(reviewed, listOf(course.copy(id = "stale"))) }.isFailure)
            assertEquals(listOf(course), tools.timetable(target.id).snapshot.manualCourses)
            assertEquals(previous, terms.activeTermId())
        } finally {
            app.writeTermCopy(target.id, emptyList(), null)
            terms.deleteTerm(target.id)
        }
    }

    @Test fun unconfiguredQuickRequestsUseOnlyExplicitLocalLookups() {
        var opened = 0
        val chats = AiChatSessions()
        val monday = LocalDate.of(2026, 12, 7)
        val days = (0L..6L).joinToString(",") { index ->
            """{"date":"${monday.plusDays(index)}","week":2,"courses":[],"events":[]}"""
        }
        val calls = mutableListOf<String>()
        compose.setContent {
            ClassScheduleTheme(ThemeMode.Light) {
                AiScheduleConversationScreen(AiImportConfig("", "", ""), AiScheduleImportClient(), "",
                    timetables = exampleTimetables(), chats = chats, onOpenSettings = { opened++ }, onDismiss = {},
                    today = monday, mcpToolExecutor = { tool, _ ->
                        calls += tool
                        val response = when (tool) {
                            "list_terms" -> """{"terms":[]}"""
                            "get_schedule" -> """{"days":[$days]}"""
                            else -> error("Unexpected read")
                        }
                        Json.parseToJsonElement(response).jsonObject
                    })
            }
        }
        val send = compose.onNodeWithTag("ai-schedule-send")
        for (index in 0..1) {
            compose.onNodeWithTag("ai-chat-quick-$index").performScrollTo().performClick()
            send.performSemanticsAction(SemanticsActions.OnClick)
            compose.runOnIdle {
                assertEquals(index + 1, opened)
                assertTrue(chats.active.history.isEmpty())
            }
        }
        compose.onNodeWithTag("ai-schedule-prompt").performTextReplacement("hhh")
        send.performSemanticsAction(SemanticsActions.OnClick)
        compose.runOnIdle {
            assertEquals(3, opened)
            assertTrue(chats.active.history.isEmpty())
            assertTrue(calls.isEmpty())
        }
        for (index in 2..3) {
            compose.onNodeWithTag("ai-chat-quick-$index").performScrollTo().performClick()
            send.performSemanticsAction(SemanticsActions.OnClick)
            waitForTag("ai-chat-mcp-badge")
            compose.runOnIdle {
                assertTrue(chats.active.history.single().localSchedule)
                assertEquals(3, opened)
            }
            if (index == 2) compose.onNodeWithTag("ai-chat-new").performClick()
        }
        compose.runOnIdle { assertEquals(listOf("get_schedule", "list_terms"), calls) }
    }

    @Test fun allTermsRetryAndRegenerateReadAgainAndKeepTheListReadOnly() {
        val requests = mutableListOf<String>()
        val calls = mutableListOf<String>()
        val client = OkHttpClient.Builder().addInterceptor { chain ->
            requests += Buffer().also { chain.request().body?.writeTo(it) }.readUtf8()
            val failed = requests.size == 1
            val response = if (failed) """{"error":{"message":"Service unavailable"}}"""
                else """{"choices":[{"message":{"content":"Live answer ${requests.size}"}}]}"""
            Response.Builder().request(chain.request()).code(if (failed) 503 else 200).message("Fixture").protocol(Protocol.HTTP_1_1)
                .body(response.toResponseBody("application/json".toMediaType())).build()
        }.build()
        compose.setContent {
            ClassScheduleTheme(ThemeMode.Dark, ThemeAccent.Blue) {
                AiScheduleConversationScreen(
                    AiImportConfig("https://example.org/v1/chat/completions", "fixture", "selected"), AiScheduleImportClient(client), "",
                    timetables = exampleTimetables(), onOpenSettings = { error("Already configured") }, onDismiss = {},
                    mcpToolExecutor = { name, _ ->
                        calls += name
                        Json.parseToJsonElement("""{"activeTermId":"current","terms":[{"id":"current","name":"Term ${calls.size}"},{"id":"archive","name":"Earlier term","archived":true}]}""").jsonObject
                    })
            }
        }
        compose.onNodeWithTag("ai-chat-quick-3").performScrollTo().performClick()
        compose.onNodeWithTag("ai-schedule-send").performClick()
        val retry = context.getString(R.string.ai_chat_retry)
        compose.waitUntil(10_000) { compose.onAllNodesWithText(retry).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithTag("ai-term-archive").assertDoesNotExist()
        compose.onNodeWithText(retry).performClick()
        waitForTag("ai-term-archive")
        compose.onNodeWithText("Live answer 2").performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag("ai-assistant-actions-1").performScrollTo().performClick()
        compose.onNodeWithText(context.getString(R.string.ai_chat_regenerate)).performClick()
        compose.waitUntil(10_000) { compose.onAllNodesWithText("Live answer 3").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("Live answer 2").assertDoesNotExist()
        assertEquals(listOf("list_terms", "list_terms", "list_terms"), calls)
        assertEquals(3, requests.size)
        requests.forEachIndexed { index, body ->
            assertTrue("Term ${index + 1}" in body && "Earlier term" in body && "Live answer" !in body)
        }
        compose.onNodeWithTag("ai-term-archive").performScrollTo().performClick()
        waitForTag("ai-preview-grid")
        compose.onNode(hasText(archived.name, substring = true) and hasAnyAncestor(hasTestTag("ai-schedule-preview"))).assertIsDisplayed()
        compose.onNodeWithTag("ai-preview-confirm").assertDoesNotExist()
        compose.onNodeWithTag("ai-preview-close").performClick()
        compose.onNodeWithTag("ai-term-current").assertTextContains(context.getString(R.string.term_badge_current), substring = true)
    }

    @Test fun privateReadsStopBeforeDispatchWhenDeclined() {
        val calls = mutableListOf<String>()
        val client = OkHttpClient.Builder().addInterceptor { chain ->
            val reply = """{"output":[{"type":"function_call","call_id":"read","name":"list_memos","arguments":"{}"}]}"""
            Response.Builder().request(chain.request()).code(200).message("OK").protocol(Protocol.HTTP_1_1)
                .body(reply.toResponseBody("application/json".toMediaType())).build()
        }.build()
        compose.setContent {
            ClassScheduleTheme(ThemeMode.Light) {
                AiScheduleConversationScreen(
                    AiImportConfig("https://example.org/v1/responses", "fixture", "test"), AiScheduleImportClient(client), "",
                    onOpenSettings = {}, onDismiss = {},
                    mcpToolExecutor = { name, _ -> calls += name; buildJsonObject {} },
                )
            }
        }
        compose.onNodeWithTag("ai-schedule-prompt").performTextInput("List my notes")
        compose.onNodeWithTag("ai-schedule-send").performClick()
        waitForTag("ai-chat-decline-write")
        compose.onNodeWithText(context.getString(R.string.ai_private_read)).assertIsDisplayed()
        compose.onNodeWithTag("ai-chat-decline-write").performClick()
        waitForTag("ai-schedule-send")
        compose.runOnIdle { assertTrue(calls.isEmpty()) }
    }

    @Test fun shortMessagesUseTheSelectedModelWithoutCallingTools() {
        val chats = AiChatSessions()
        val dark = InstrumentationRegistry.getArguments().getString("qaDark") == "true"
        val requests = mutableListOf<String>()
        val tools = mutableListOf<String>()
        val received = CountDownLatch(1)
        val release = CountDownLatch(1)
        val client = OkHttpClient.Builder().addInterceptor { chain ->
            val body = Buffer().also { chain.request().body?.writeTo(it) }.readUtf8()
            requests += body
            if (requests.size == 1) {
                received.countDown()
                check(release.await(20, TimeUnit.SECONDS))
            }
            val reply = when {
                "function_call_output" in body -> """{"output_text":"周三 · 高数 • A203"}"""
                "tools" in Json.parseToJsonElement(body).jsonObject ->
                    """{"output":[{"type":"function_call","call_id":"a","name":"list_terms","arguments":"{}"},{"type":"function_call","call_id":"b","name":"get_schedule","arguments":"{}"}]}"""
                else -> """{"output_text":"Reply ${requests.size}","usage":{"input_tokens":25,"output_tokens":7}}"""
            }
            Response.Builder().request(chain.request()).code(200).message("OK").protocol(Protocol.HTTP_1_1)
                .body(reply.toResponseBody("application/json".toMediaType())).build()
        }.build()
        compose.setContent {
            ComposerTestLocale {
                ClassScheduleTheme(if (dark) ThemeMode.Dark else ThemeMode.Light, if (dark) ThemeAccent.Purple else ThemeAccent.Green) {
                    AiScheduleConversationScreen(
                        AiImportConfig("https://example.org/v1/responses", "fixture", "selected"), AiScheduleImportClient(client), "",
                        onOpenSettings = { error("Unexpected settings") }, onDismiss = {}, chats = chats,
                        mcpToolExecutor = { name, _ -> tools += name; buildJsonObject {} },
                    )
                }
            }
        }
        fun send(prompt: String) {
            compose.onNodeWithTag("ai-schedule-prompt").performTextReplacement(prompt)
            compose.onNodeWithTag("ai-schedule-send").performSemanticsAction(SemanticsActions.OnClick)
        }
        fun waitForAnswer(turn: Int) {
            compose.waitUntil(10_000) { chats.active.history.size == turn && chats.active.request == null }
            compose.onNodeWithTag("ai-chat-transcript").performScrollToKey("assistant-$turn")
        }
        try {
            send("hhh")
            compose.waitUntil(10_000) { received.count == 0L }
            compose.onNodeWithTag("ai-chat-waiting").assertIsDisplayed()
            compose.onNodeWithTag("ai-chat-stop").assertIsDisplayed()
            compose.onNodeWithTag("ai-chat-mcp-badge").assertDoesNotExist()
            compose.runOnIdle { assertTrue(chats.active.history.isEmpty()) }
            ScreenshotCapture.save(ScreenshotCapture.take(), File(context.filesDir, "ai-chat-qa/short-waiting.png"))
        } finally {
            release.countDown()
        }
        waitForAnswer(1)
        compose.onNodeWithText("Reply 1").assertIsDisplayed()
        send("jj")
        waitForAnswer(2)
        compose.onNodeWithText("Reply 2").assertIsDisplayed()
        compose.onNodeWithTag("ai-chat-mcp-badge").assertDoesNotExist()
        compose.onNodeWithTag("ai-chat-reasoning").assertDoesNotExist()
        compose.onNodeWithTag("ai-chat-question").assertDoesNotExist()
        assertTrue(tools.isEmpty())
        assertTrue("Reply 1" in requests[1])
        ScreenshotCapture.save(ScreenshotCapture.take(), File(context.filesDir, "ai-chat-qa/short-replies.png"))
        send("查询我的课表和教室")
        waitForAnswer(3)
        val toolNames = listOf(R.string.ai_tool_terms, R.string.ai_tool_schedule)
            .joinToString(composerContext.getString(R.string.settings_list_separator)) { composerContext.getString(it) }
        compose.onNodeWithText(composerContext.getString(R.string.ai_chat_mcp_used, toolNames)).assertIsDisplayed()
        compose.onNodeWithText("周三   高数   A203").assertIsDisplayed()
        ScreenshotCapture.save(ScreenshotCapture.take(), File(context.filesDir, "ai-chat-qa/tools.png"))
        send("A")
        waitForAnswer(4)
        compose.onNodeWithText("Reply 5").assertIsDisplayed()
        compose.runOnIdle {
            assertEquals(5, requests.size)
            for ((turn, request) in listOf(0 to 0, 1 to 1, 3 to 4)) {
                val answer = chats.active.history[turn]
                assertEquals("Reply ${request + 1}", answer.reply)
                assertEquals("selected", answer.modelLabel)
                assertNotNull(answer.elapsedMs)
                assertEquals(32L, answer.usage?.total)
                assertTrue(answer.mcpCalls.isEmpty() && !answer.updatesDraft && !answer.localSchedule)
                val body = requests[request]
                assertTrue("\"model\":\"selected\"" in body && "\"stream\":true" in body)
                assertTrue("tools" !in Json.parseToJsonElement(body).jsonObject)
                assertTrue("高数" !in body && "A203" !in body && "查询我的课表和教室" !in body)
            }
            assertEquals(listOf("list_terms", "get_schedule"), tools)
        }
    }

    @Test fun quickWeekQueryUsesInternalToolsAndOpensTheCorrectWeek() {
        val dark = InstrumentationRegistry.getArguments().getString("qaDark") == "true"
        val monday = LocalDate.of(2026, 12, 7)
        val request = AtomicReference<String>()
        val payload = AtomicReference<String>()
        val pipe = Pipe(64 * 1024L)
        val client = streamingClient(pipe) { payload.set(it) }
        val chats = AiChatSessions()
        val gate = CompletableDeferred<Unit>()
        val example = CourseItem("fixture", "Discrete Math", weeks = listOf(2), time = CourseTimeSlot(1, 1, 2))
        val days = (0L..6L).joinToString(",") { index ->
            val courses = if (index == 0L) """{"title":"Discrete Math","startNode":1,"endNode":2,"location":"A201","teacher":"Lin"}""" else ""
            """{"date":"${monday.plusDays(index)}","week":2,"courses":[$courses],"events":[]}"""
        }
        compose.setContent {
            ComposerTestLocale {
                ClassScheduleTheme(if (dark) ThemeMode.Dark else ThemeMode.Light, if (dark) ThemeAccent.Blue else ThemeAccent.Green) {
                    AiScheduleConversationScreen(
                        AiImportConfig("https://example.org/v1/responses", "fixture", "selected"), client, "",
                        onOpenSettings = {}, onDismiss = {}, chats = chats,
                        previewContext = com.x500x.cursimple.app.ai.AiSchedulePreviewContext(
                            manualCourses = listOf(example), termStart = monday.minusWeeks(1),
                        ),
                        today = monday.plusDays(6),
                        mcpToolExecutor = { name, arguments ->
                            request.set("$name $arguments")
                            gate.await()
                            Json.parseToJsonElement("""{"days":[$days]}""").jsonObject
                        },
                    )
                }
            }
        }
        compose.onNodeWithTag("ai-chat-quick-2").performScrollTo().performClick()
        compose.onNodeWithTag("ai-schedule-send").performClick()
        compose.waitUntil(8_000) { request.get() != null }
        assertEquals("""get_schedule {"date":"2026-12-07","days":7}""", request.get())
        compose.onNodeWithTag("ai-chat-welcome").assertDoesNotExist()
        val user = compose.onNodeWithTag("ai-chat-user-1").assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        val assistant = compose.onNodeWithTag("ai-chat-assistant-1").assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        val composer = compose.onNodeWithTag("ai-chat-composer").fetchSemanticsNode().boundsInRoot
        assertTrue(user.bottom <= assistant.top && assistant.bottom <= composer.top)
        ScreenshotCapture.save(ScreenshotCapture.take(), File(context.filesDir, "ai-chat-qa/week-pending.png"))
        pipe.sink.buffer().use { output ->
            assertEquals(null, payload.get())
            gate.complete(Unit)
            compose.waitUntil(10_000) { payload.get() != null }
            val body = payload.get()
            assertTrue("Discrete Math" in body && "A201" in body && "Lin" in body)
            assertTrue("\"model\":\"selected\"" in body && "\"stream\":true" in body)
            waitForTag("ai-chat-waiting")
            compose.onNodeWithText(composerContext.getString(R.string.ai_chat_model_waiting)).assertIsDisplayed()
            compose.onNodeWithTag("ai-chat-open-week").assertDoesNotExist()
            compose.onNodeWithTag("ai-chat-stop").assertIsDisplayed()
            ScreenshotCapture.save(ScreenshotCapture.take(), File(context.filesDir, "ai-chat-qa/week-waiting.png"))
            output.writeUtf8("data: ${delta("Monday in A201")}\n\n").flush()
            compose.waitUntil(10_000) { compose.onAllNodesWithText("Monday in A201").fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithTag("ai-chat-waiting").assertDoesNotExist()
            compose.onNodeWithTag("ai-chat-stop").assertIsDisplayed()
            compose.onNodeWithTag("ai-chat-open-week").assertDoesNotExist()
            output.writeUtf8("data: ${delta(" with Lin")}\n\n")
            output.writeUtf8("data: {\"type\":\"response.completed\",\"response\":{\"usage\":{\"input_tokens\":20,\"output_tokens\":7}}}\n\n").flush()
        }
        waitForTag("ai-chat-open-week")
        val answer = chats.active.history.single()
        assertEquals("selected", answer.modelLabel)
        assertEquals(27L, answer.usage?.total)
        assertTrue(answer.elapsedMs != null && !answer.localSchedule)
        compose.onNodeWithText("Monday in A201 with Lin").assertIsDisplayed()
        compose.onNodeWithTag("ai-chat-review").assertDoesNotExist()
        ScreenshotCapture.save(ScreenshotCapture.take(), File(context.filesDir, "ai-chat-qa/week-answer.png"))
        compose.onNodeWithTag("ai-chat-open-week").performClick()
        compose.onNodeWithTag("ai-preview-grid").assertIsDisplayed()
        compose.onNodeWithTag("ai-preview-week").assertTextContains(composerContext.getString(R.string.ai_chat_preview_week, 2))
        compose.onNodeWithTag("schedule-course-fixture").assertIsDisplayed()
    }

    @Test fun concurrentChatsKeepRepliesDraftsAndManagementSeparate() {
        val chats = AiChatSessions()
        val first = CompletableDeferred<Unit>()
        val second = CompletableDeferred<Unit>()
        val cancelled = CompletableDeferred<Unit>()
        val dark = InstrumentationRegistry.getArguments().getString("qaDark") == "true"
        compose.setContent {
            ComposerTestLocale {
                ClassScheduleTheme(if (dark) ThemeMode.Dark else ThemeMode.Light, if (dark) ThemeAccent.Purple else ThemeAccent.Green) {
                    AiScheduleConversationScreen(
                        AiImportConfig("https://example.org", "fixture", "test"), AiScheduleImportClient(), "",
                        onOpenSettings = {}, onDismiss = {}, chats = chats,
                        recognize = { _, _, previous, prompt, _, _ ->
                            when (prompt) {
                                "Physics" -> first.await()
                                "Cancel me" -> try {
                                    kotlinx.coroutines.awaitCancellation()
                                } finally {
                                    cancelled.complete(Unit)
                                }
                                else -> second.await()
                            }
                            AiScheduleTurn(prompt, "Result $prompt ${previous.size}", emptyList(), false)
                        },
                    )
                }
            }
        }
        fun click(tag: String) {
            waitForTag(tag)
            compose.onNodeWithTag(tag).assertIsDisplayed().assertIsEnabled().performSemanticsAction(SemanticsActions.OnClick)
        }
        val field = compose.onNodeWithTag("ai-schedule-prompt")
        field.performTextInput("Physics")
        click("ai-schedule-send")
        waitForTag("ai-chat-waiting")
        click("ai-chat-new")
        field.performTextInput("English")
        click("ai-schedule-send")
        waitForTag("ai-chat-waiting")
        compose.runOnIdle { assertEquals(2, chats.all.count { it.request?.isActive == true }) }
        second.complete(Unit)
        waitForTag("ai-assistant-actions-1")
        compose.onNodeWithText("Result English 0").assertIsDisplayed()
        field.performTextInput("Unsent")
        click("ai-chat-history")
        waitForTag("ai-history-search")
        ScreenshotCapture.save(ScreenshotCapture.take(), File(context.filesDir, "ai-chat-qa/chats.png"))
        first.complete(Unit)
        compose.waitUntil(5_000) { chats.all.none { it.request != null } }
        compose.runOnIdle { assertTrue(chats.all.first().record.unread) }
        compose.onNodeWithTag("ai-history-search").performTextInput("Result Physics")
        compose.onNodeWithTag("ai-history-actions").performClick()
        click("ai-history-pin")
        compose.runOnIdle { assertTrue(chats.all.first().record.pinned) }
        click("ai-history-actions")
        click("ai-history-rename")
        compose.onNodeWithTag("ai-history-name").performTextReplacement("Lab")
        click("ai-history-save")
        click("ai-history-row")
        compose.runOnIdle { assertTrue(!chats.active.record.unread) }
        compose.onNodeWithText("Result Physics 0").assertIsDisplayed()
        compose.onNodeWithText("Result English 0").assertDoesNotExist()
        field.assertTextContains("")
        click("ai-chat-history")
        compose.onNode(hasTestTag("ai-history-row") and hasText("English")).performClick()
        field.assertTextContains("Unsent")
        // Switching an already loaded conversation must not enter a second channel loading state.
        compose.onNodeWithTag("ai-schedule-send").assertIsEnabled().performSemanticsAction(SemanticsActions.OnClick)
        waitForTag("ai-assistant-actions-2")
        compose.onNodeWithText("Result Unsent 1").assertIsDisplayed()
        click("ai-chat-history")
        compose.onNodeWithTag("ai-history-search").performTextInput("Lab")
        click("ai-history-actions")
        click("ai-history-delete")
        click("ai-history-cancel-delete")
        compose.runOnIdle { assertEquals(2, chats.all.size) }
        click("ai-history-actions")
        click("ai-history-delete")
        click("ai-history-confirm-delete")
        compose.runOnIdle { assertEquals("English", chats.all.single().title) }
        click("ai-history-back")
        field.performTextInput("Cancel me")
        click("ai-schedule-send")
        waitForTag("ai-chat-stop")
        click("ai-chat-history")
        click("ai-history-clear")
        click("ai-history-confirm-delete")
        compose.waitUntil(5_000) { cancelled.isCompleted }
        waitForTag("ai-history-empty")
        click("ai-history-back")
        waitForTag("ai-chat-welcome")
    }

    @Test fun multiSelectProcessesEveryFileSeparatelyAndRetriesOnlyTheFailedOne() {
        val directory = File(context.cacheDir, "ai-import/multi-${UUID.randomUUID()}").apply { mkdirs() }
        fun fileUri(file: File) = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val photos = listOf(Color.RED, Color.BLUE, Color.GREEN).mapIndexed { index, color ->
            val file = File(directory, "photo$index.png")
            val bitmap = Bitmap.createBitmap(96, 96, Bitmap.Config.ARGB_8888)
            bitmap.eraseColor(color)
            file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
            bitmap.recycle()
            fileUri(file)
        }
        val docs = listOf("one.txt", "two.txt").map { name ->
            fileUri(File(directory, name).apply { writeText("Document $name") })
        }
        val picker = ChatImagePicker(*photos.toTypedArray(), documents = docs)
        val chats = AiChatSessions()
        val sent = mutableListOf<String>()
        val gate = CompletableDeferred<Unit>()
        val saved = mutableListOf<CourseItem>()
        val dark = InstrumentationRegistry.getArguments().getString("qaDark") == "true"
        try {
            compose.setContent {
                ComposerTestLocale {
                    CompositionLocalProvider(LocalActivityResultRegistryOwner provides picker) {
                        ClassScheduleTheme(if (dark) ThemeMode.Dark else ThemeMode.Light,
                            if (dark) ThemeAccent.Purple else ThemeAccent.Green) {
                            AiScheduleConversationScreen(
                                AiImportConfig("https://example.org", "fixture", "vision"), AiScheduleImportClient(), "",
                                chats = chats, onOpenSettings = {}, onDismiss = {},
                                timetables = exampleTimetables(append = { _, items -> saved.addAll(items); items.size }),
                                recognize = { image, _, previous, prompt, _, fresh ->
                                    val source = checkNotNull(image)
                                    assertNull(source.previousDataUrl)
                                    assertTrue(previous.all { it.sourceKey == source.key })
                                    sent += source.key
                                    if (sent.size == 1) gate.await()
                                    if (sent.size == 2) error("Second image unavailable")
                                    if (!fresh) {
                                        assertEquals("第一张在哪上课？", prompt)
                                        assertEquals("Math", previous.single().courses.single().title)
                                        AiScheduleTurn(prompt, "A201", emptyList(), updatesDraft = false)
                                    } else {
                                        val title = source.documentName ?: if (sent.size == 1) "Math" else "English"
                                        val item = CourseItem(title, title, teacher = "Teacher", location = "A201",
                                            time = CourseTimeSlot(1, 1, 2), weeks = listOf(1), aiRecognized = true)
                                        AiScheduleTurn(prompt, "Read $title", listOf(item))
                                    }
                                },
                            )
                        }
                    }
                }
            }
            val attach = compose.onNodeWithTag("ai-chat-attach")
            attach.performClick()
            compose.onNodeWithText(composerContext.getString(R.string.ai_chat_gallery)).performClick()
            compose.waitUntil(10_000) { chats.active.attachmentKeys.size == 3 && !chats.active.loadingImage }
            val original = chats.active.attachmentKeys
            compose.onNodeWithTag("ai-remove-attachment-1").performClick()
            compose.runOnIdle { assertEquals(listOf(original[0], original[2]), chats.active.attachmentKeys) }
            attach.performClick()
            compose.onNodeWithTag("ai-chat-attach-document").performClick()
            compose.waitUntil(10_000) { chats.active.attachmentKeys.size == 4 && !chats.active.loadingImage }
            val keys = chats.active.attachmentKeys
            compose.onNodeWithTag("ai-attachment-count").assertIsDisplayed()
            compose.waitForIdle()
            ScreenshotCapture.save(ScreenshotCapture.take(), File(context.filesDir, "ai-chat-qa/batch-selection.png"))
            compose.onNodeWithTag("ai-schedule-send").performClick()
            waitForTag("ai-attachment-progress")
            compose.onNodeWithTag("ai-attachment-progress").assertIsDisplayed()
            gate.complete(Unit)
            compose.waitUntil(10_000) { chats.active.history.size == 4 && chats.active.request == null }
            assertEquals(keys, sent)
            assertEquals(listOf("Math", null, "one.txt", "two.txt"), chats.active.history.map { it.courses.firstOrNull()?.title })
            assertTrue(chats.active.attachmentKeys.isEmpty())
            assertTrue(chats.active.history[1].attachmentFailed)
            val transcript = compose.onNodeWithTag("ai-chat-transcript")
            transcript.performScrollToKey("assistant-2")
            compose.onNodeWithTag("ai-retry-attachment-2").performScrollTo().performClick()
            waitForTag("ai-preview-close")
            compose.onNodeWithTag("ai-preview-close").performClick()
            assertEquals(keys + keys[1], sent)
            assertTrue(saved.isEmpty())
            transcript.performScrollToKey("user-1")
            compose.waitForIdle()
            ScreenshotCapture.save(ScreenshotCapture.take(), File(context.filesDir, "ai-chat-qa/batch-result.png"))
            transcript.performScrollToKey("assistant-1")
            compose.onNodeWithTag("ai-preview-attachment-1").performScrollTo().performClick()
            waitForTag("ai-preview-confirm")
            compose.onNodeWithTag("ai-preview-confirm").performClick()
            compose.onNodeWithTag("ai-import-save").performClick()
            compose.waitUntil(10_000) { saved.isNotEmpty() }
            assertEquals(listOf("Math"), saved.map { it.title })
            compose.onNodeWithTag("ai-schedule-prompt").performTextInput("第一张在哪上课？")
            compose.onNodeWithTag("ai-schedule-send").performSemanticsAction(SemanticsActions.OnClick)
            compose.waitUntil(10_000) { chats.active.history.size == 6 }
            assertEquals(keys.first(), sent.last())
            assertEquals("A201", chats.active.history.last().reply)
        } finally {
            gate.complete(Unit)
            directory.deleteRecursively()
        }
    }

    @Test fun stoppedBatchKeepsOnlyUnfinishedFilesAndEachQuestionUsesItsOwnSource() {
        val chats = AiChatSessions()
        val files = List(3) { PreparedAiScheduleImage("", documentName = "file$it.txt", documentText = "Week $it") }
        files.forEach(chats.active::attach)
        val inputs = mutableListOf<String>()
        val gate = CompletableDeferred<Unit>()
        compose.setContent {
            ClassScheduleTheme(ThemeMode.Light, ThemeAccent.Green) {
                AiScheduleConversationScreen(AiImportConfig("https://example.org", "fixture", "test"), AiScheduleImportClient(), "",
                    onOpenSettings = {}, onDismiss = {}, chats = chats, recognize = { source, _, history, prompt, _, fresh ->
                        val key = checkNotNull(source).key
                        inputs += key
                        if (inputs.size == 2) gate.await()
                        if (fresh) {
                            assertTrue(history.isEmpty())
                            AiScheduleTurn(prompt, "", emptyList(), false, question = AiScheduleQuestion(
                                "Which week for ${source.documentName}?", listOf("A", "B"), false), draftQuestion = true)
                        } else {
                            assertTrue(history.all { it.sourceKey == files.first().key })
                            assertEquals("A", prompt)
                            AiScheduleTurn(prompt, "Resolved", emptyList(), false)
                        }
                    })
            }
        }
        compose.onNodeWithTag("ai-schedule-prompt").performTextInput("请分别识别这几张课表")
        compose.onNodeWithTag("ai-schedule-send").performClick()
        compose.waitUntil(10_000) { chats.active.pending?.batch?.index == 2 }
        compose.onNodeWithTag("ai-chat-stop").performClick()
        waitForTag("ai-schedule-send")
        compose.runOnIdle {
            assertEquals(files.drop(1).map { it.key }, chats.active.attachmentKeys)
            assertEquals(listOf(2, 3), chats.active.record.pausedBatch.map { it.index })
            assertEquals(1, chats.active.history.size)
        }
        compose.onNodeWithTag("ai-schedule-send").performClick()
        compose.waitUntil(10_000) { chats.active.history.size == 3 && chats.active.request == null }
        assertEquals(listOf(1, 2, 3), chats.active.history.map { it.batch?.index })
        assertEquals(1, chats.active.history.map { it.batch?.batchId }.distinct().size)
        val transcript = compose.onNodeWithTag("ai-chat-transcript")
        transcript.performScrollToKey("assistant-1")
        compose.onNodeWithTag("ai-reply-attachment-1").performScrollTo().performClick()
        compose.runOnIdle { assertEquals(1L, chats.active.replyTo) }
        waitForTag("ai-chat-option-0")
        ScreenshotCapture.save(ScreenshotCapture.take(), File(context.filesDir, "ai-chat-qa/batch-question.png"))
        compose.onNodeWithTag("ai-chat-option-0").performScrollTo().performClick()
        compose.waitUntil(10_000) { chats.active.history.size == 4 && chats.active.request == null }
        assertEquals("Resolved", chats.active.history.last().reply)
        assertEquals(files.first().key, inputs.last())
        assertEquals(5, inputs.size)
    }

    @Test fun encryptedBatchRestoresPendingAttachmentsAndRetainsOnlyReferencedFiles() = runBlocking {
        val directory = File(context.cacheDir, "batch-${UUID.randomUUID()}")
        val store = AiChatStore(directory)
        val files = List(3) { PreparedAiScheduleImage("", documentName = "File $it", documentText = "test $it") }
        val keys = files.map { it.key }
        val chat = AiChatRecord(attachment = keys[0], extraAttachments = keys.drop(1))
        try {
            store.save(chat, files)
            val restored = checkNotNull(store.read()[chat.id])
            assertEquals(keys, restored.attachmentKeys)
            val turn = AiScheduleTurn("Read", "First", emptyList(), false, id = 1,
                sourceKey = keys[0], arrivedWithImage = true, batch = com.x500x.cursimple.app.ai.AiAttachmentPosition("test", 1, 3))
            val editing = restored.copy(attachment = keys[0], extraAttachments = emptyList(), turns = listOf(turn),
                beforeEdit = "Draft" to keys[1], beforeEditExtras = listOf(keys[2]))
            store.save(editing, emptyList(), restored)
            assertEquals(editing, store.read()[chat.id])
            val trimmed = editing.copy(beforeEditExtras = emptyList(), beforeEdit = null, attachment = null)
            store.save(trimmed, emptyList(), editing)
            assertEquals(files.first(), store.image(chat.id, keys.first(), false))
            assertTrue(keys.drop(1).none { File(directory, "${chat.id}/$it").exists() })
        } finally {
            directory.deleteRecursively()
        }
        Unit
    }

    @Test fun encryptedHistoryRestoresAttachmentsAndDraftsWithoutReplayingActions() {
        val root = File(context.noBackupFilesDir, "test-chats-${UUID.randomUUID()}")
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
        val store = AiChatStore(root)
        try {
            val bitmap = Bitmap.createBitmap(96, 64, Bitmap.Config.ARGB_8888)
            val image = PreparedAiScheduleImage(bitmap.aiJpegUrl(90, R.string.ai_error_image_format), bitmap)
            val file = PreparedAiScheduleImage("", documentName = "plan.docx", documentText = "confidential-attachment")
            val course = CourseItem("sample", "Physics", weeks = listOf(1), time = CourseTimeSlot(1, 1, 2))
            val longChat = AiChatRecord(name = "confidential-title", pinned = true, turns = List(18) { index ->
                AiScheduleTurn("Question $index", "confidential-answer", listOf(course), id = index.toLong() + 1,
                    sourceKey = image.key, arrivedWithImage = index == 0, targetTermId = "archive",
                    mcpCalls = listOf("remove_course"), settings = listOf(AiSetting.Permissions), usage = AiTokenUsage(1, 2, 3))
            }, draft = "Unsent", attachment = file.key, selection = setOf(course.id))
            runBlocking {
                store.save(longChat, listOf(image, file))
                assertEquals(longChat, store.read()[longChat.id])
                assertEquals(96, store.image(longChat.id, image.key, true).preview?.width)
                assertEquals(file, store.image(longChat.id, file.key, false))
                assertTrue(root.walkTopDown().filter { it.isFile }.none { "confidential-" in it.readBytes().decodeToString() })
            }
            val chats = AiChatSessions(store, scope)
            compose.setContent {
                ClassScheduleTheme(ThemeMode.Light) {
                    AiScheduleConversationScreen(
                        AiImportConfig("https://example.org", "fixture", "test"), AiScheduleImportClient(), "",
                        onOpenSettings = {}, onDismiss = {}, chats = chats,
                        mcpToolExecutor = { _, _ -> error("No automatic actions") },
                        recognize = { _, _, _, _, _, _ -> error("No automatic requests") },
                    )
                }
            }
            waitForTag("ai-chat-document-preview")
            compose.onNodeWithTag("ai-schedule-prompt").assertTextContains("Unsent")
            compose.onNodeWithTag("ai-chat-approve-write").assertDoesNotExist()
            compose.onNodeWithTag("ai-chat-transcript").performScrollToKey("user-1")
            compose.onNodeWithTag("ai-chat-user-1").assertIsDisplayed()
            val imageLabel = context.getString(R.string.ai_chat_image)
            compose.waitUntil(5_000) { compose.onAllNodesWithContentDescription(imageLabel).fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithContentDescription(imageLabel).performScrollTo().performClick()
            waitForTag("ai-chat-image-viewer")
            compose.onNodeWithTag("ai-chat-image-close").performClick()
            compose.runOnIdle {
                assertEquals("archive", chats.active.draftTarget)
                assertEquals(19L, chats.active.nextId)
                chats.active.attachmentKeys = emptyList()
                chats.active.rename("Changed")
            }
            compose.waitUntil(5_000) { root.walkTopDown().none { it.name == file.key } }
            assertEquals("Changed", runBlocking { store.read()[longChat.id]?.name })
            compose.runOnIdle { chats.remove(null) }
            compose.waitUntil(5_000) { root.listFiles()?.isEmpty() == true }
        } finally {
            scope.cancel()
            root.deleteRecursively()
        }
    }

    @Test fun unreadableChatCanBeRetriedWithoutReplacingAnActiveDraft() {
        val root = File(context.noBackupFilesDir, "test-chats-${UUID.randomUUID()}")
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
        val store = AiChatStore(root)
        val damaged = AiChatRecord(name = "Needs retry", draft = "Original")
        val healthy = AiChatRecord(name = "Available", draft = "Draft")
        try {
            runBlocking {
                store.save(damaged, emptyList())
                store.save(healthy, emptyList())
            }
            val file = File(root, "${damaged.id}/chat")
            val encrypted = file.readBytes()
            file.writeBytes(encrypted.take(12).toByteArray())
            val chats = AiChatSessions(store, scope)
            compose.setContent {
                ClassScheduleTheme(ThemeMode.Light) {
                    AiScheduleConversationScreen(
                        AiImportConfig("https://example.org", "fixture", "test"), AiScheduleImportClient(), "",
                        onOpenSettings = {}, onDismiss = {}, chats = chats,
                        recognize = { _, _, _, _, _, _ -> error("No automatic requests") },
                    )
                }
            }
            waitForTag("ai-schedule-prompt")
            compose.onNodeWithText(context.getString(R.string.ai_history_partial)).assertIsDisplayed()
            compose.onNodeWithTag("ai-schedule-prompt").performTextReplacement("Still editing")
            assertEquals(12L, file.length())
            file.writeBytes(encrypted)
            compose.onNodeWithText(context.getString(R.string.ie_retry)).performClick()
            compose.waitUntil(5_000) { !chats.failed && chats.all.size == 2 }
            compose.runOnIdle {
                assertEquals(healthy.id, chats.active.id)
                assertEquals("Still editing", chats.active.message)
                assertEquals(damaged, chats.all.single { it.id == damaged.id }.record)
            }
            val saved = runBlocking { store.read() }
            assertEquals("Still editing", saved[healthy.id]?.draft)
            assertEquals(damaged, saved[damaged.id])
        } finally {
            scope.cancel()
            root.deleteRecursively()
        }
    }

    @Test fun rapidEditsAndDeletesKeepOnlyTheLatestLiveDraftAfterReopening() {
        val root = File(context.noBackupFilesDir, "test-chats-${UUID.randomUUID()}")
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
        val store = AiChatStore(root)
        val first = AiChatRecord(draft = "Old draft")
        val other = AiChatRecord(draft = "Keep me")
        try {
            runBlocking {
                store.save(first, emptyList())
                store.save(other, emptyList())
            }
            val keptFile = File(root, "${other.id}/chat")
            val earlierBytes = keptFile.readBytes()
            val chats = AiChatSessions(store, scope)
            compose.setContent { ClassScheduleTheme(ThemeMode.Light) { AiChatHistory(chats) } }
            compose.waitUntil(5_000) { !chats.loading }
            compose.runOnIdle {
                val removed = chats.all.single { it.id == first.id }
                val kept = chats.all.single { it.id == other.id }
                repeat(80) {
                    removed.message = "Removed $it"
                    kept.message = "Saved $it"
                }
                chats.remove(removed)
                removed.message = "Late callback"
                kept.rename("Updated")
                kept.togglePin()
            }
            compose.waitUntil(5_000) {
                !File(root, first.id).exists() && keptFile.isFile && !keptFile.readBytes().contentEquals(earlierBytes)
            }
            val saved = runBlocking { AiChatStore(root).read() }
            assertEquals(setOf(other.id), saved.keys)
            assertEquals("Saved 79", saved[other.id]?.draft)
            assertEquals("Updated", saved[other.id]?.name)
            compose.runOnIdle { chats.remove(null) }
            compose.waitUntil(5_000) { root.listFiles()?.isEmpty() == true }
        } finally {
            scope.cancel()
            root.deleteRecursively()
        }
    }

    @Test fun oneMissingAttachmentDoesNotBlockSavingAnotherChat() {
        val root = File(context.noBackupFilesDir, "test-chats-${UUID.randomUUID()}")
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
        val store = AiChatStore(root)
        try {
            val chats = AiChatSessions(store, scope)
            compose.setContent { ClassScheduleTheme(ThemeMode.Light) { AiChatHistory(chats) } }
            compose.waitUntil(5_000) { !chats.loading }
            val first = chats.active
            compose.runOnIdle {
                first.message = "No file yet"
                first.attachmentKeys = listOf(UUID.randomUUID().toString())
                chats.create()
                chats.active.message = "Keep this draft"
            }
            compose.waitUntil(5_000) { chats.failed && File(root, "${chats.active.id}/chat").isFile }
            assertEquals("Keep this draft", runBlocking { store.read()[chats.active.id]?.draft })
            compose.runOnIdle { first.attachmentKeys = emptyList() }
            compose.waitUntil(5_000) { !chats.failed }
            assertEquals("No file yet", runBlocking { store.read()[first.id]?.draft })
        } finally {
            scope.cancel()
            root.deleteRecursively()
        }
    }

    @Test fun pendingApprovalBelongsOnlyToItsOriginalChat() {
        val chats = AiChatSessions()
        val first = chats.active
        val waiting = java.util.concurrent.CountDownLatch(1)
        val client = OkHttpClient.Builder().addInterceptor { chain ->
            check(waiting.await(20, java.util.concurrent.TimeUnit.SECONDS))
            val response = """{"output":[{"type":"function_call","call_id":"write","name":"remove_course","arguments":"{\"id\":\"sample\"}"}]}"""
            Response.Builder().request(chain.request()).code(200).message("OK").protocol(Protocol.HTTP_1_1)
                .body(response.toResponseBody("application/json".toMediaType())).build()
        }.build()
        val course = CourseItem("sample", "Sample course", weeks = listOf(3), time = CourseTimeSlot(3, 2, 3))
        compose.setContent {
            ClassScheduleTheme(ThemeMode.Light) {
                AiScheduleConversationScreen(
                    AiImportConfig("https://example.org/v1/responses", "fixture", "test"), AiScheduleImportClient(client), "",
                    onOpenSettings = {}, onDismiss = {}, chats = chats, timetables = exampleTimetables(manual = { listOf(course) }),
                    mcpToolExecutor = { _, _ -> error("No approval was granted") },
                )
            }
        }
        compose.onNodeWithTag("ai-schedule-prompt").performTextInput("Remove sample course")
        compose.onNodeWithTag("ai-schedule-send").performSemanticsAction(SemanticsActions.OnClick)
        waitForTag("ai-chat-stop")
        compose.onNodeWithTag("ai-chat-new").performClick()
        waitForTag("ai-chat-welcome")
        waiting.countDown()
        compose.waitUntil(8_000) { first.approval != null }
        compose.onNodeWithTag("ai-chat-approve-write").assertDoesNotExist()
        compose.onNodeWithTag("ai-chat-history").performClick()
        compose.onNodeWithTag("ai-history-row").performClick()
        waitForTag("ai-chat-decline-write")
        compose.onNodeWithTag("ai-chat-decline-write").performClick()
        compose.waitUntil(5_000) { first.request == null && first.approval == null }
        compose.onNodeWithTag("ai-schedule-prompt").assertTextContains("Remove sample course")
    }

    @Test fun editingEarlierMessageHidesSupersededRepliesAndStopRestoresThem() {
        val gate = CompletableDeferred<AiScheduleTurn>()
        compose.setContent {
            ClassScheduleTheme(ThemeMode.Light) {
                AiScheduleConversationScreen(
                    AiImportConfig("https://example.org", "fixture", "test"), AiScheduleImportClient(), "",
                    onOpenSettings = {}, onDismiss = {},
                    recognize = { _, _, _, prompt, _, _ ->
                        if (prompt == "Revised") gate.await() else AiScheduleTurn(prompt, "Previous answer", emptyList(), false)
                    },
                )
            }
        }
        val field = compose.onNodeWithTag("ai-schedule-prompt")
        field.performTextInput("Original")
        compose.onNodeWithTag("ai-schedule-send").performClick()
        compose.onNodeWithTag("ai-user-actions-1").performClick()
        compose.onNodeWithText(context.getString(R.string.ai_chat_edit)).performClick()
        field.performTextReplacement("Revised")
        compose.onNodeWithTag("ai-schedule-send").performClick()
        compose.onNodeWithTag("ai-chat-waiting").assertIsDisplayed()
        compose.onNodeWithText("Previous answer").assertDoesNotExist()
        compose.onNodeWithTag("ai-chat-user-1").assertDoesNotExist()
        compose.onNodeWithTag("ai-chat-stop").performClick()
        compose.onNodeWithText("Previous answer").assertIsDisplayed()
        field.assertTextContains("Revised")
    }

    @Test fun internalChangesRequireApprovalAndCancelDoesNotWrite() {
        val written = mutableListOf<String>()
        val course = CourseItem("sample", "Linear Algebra", weeks = listOf(3), time = CourseTimeSlot(3, 2, 3))
        val timetables = exampleTimetables(manual = { listOf(course) })
        val client = OkHttpClient.Builder().addInterceptor { chain ->
            val body = Buffer().also { chain.request().body?.writeTo(it) }.readUtf8()
            val result = if ("function_call_output" in body) """{"output_text":"Saved"}""" else
                """{"output":[{"type":"function_call","call_id":"write","name":"remove_course","arguments":"{\"id\":\"sample\"}"}]}"""
            Response.Builder().request(chain.request()).code(200).message("OK").protocol(Protocol.HTTP_1_1)
                .body(result.toResponseBody("application/json".toMediaType())).build()
        }.build()
        compose.setContent {
            ClassScheduleTheme(ThemeMode.Light) {
                AiScheduleConversationScreen(
                    AiImportConfig("https://example.org/v1/responses", "fixture", "test"), AiScheduleImportClient(client), "",
                    onOpenSettings = {}, onDismiss = {}, timetables = timetables,
                    mcpToolExecutor = { name, args ->
                        assertEquals(active.id, args.getValue("termId").jsonPrimitive.content)
                        written += name
                        buildJsonObject { put("removed", true) }
                    },
                )
            }
        }
        compose.onNodeWithTag("ai-schedule-prompt").performTextInput("Remove sample course")
        val send = compose.onNodeWithTag("ai-schedule-send")
        send.performClick()
        compose.waitUntil(8_000) { compose.onAllNodesWithTag("ai-chat-decline-write").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithTag("ai-chat-decline-write").performClick()
        compose.waitUntil(8_000) { compose.onAllNodesWithTag("ai-schedule-send").fetchSemanticsNodes().isNotEmpty() }
        assertTrue(written.isEmpty())
        send.performClick()
        compose.waitUntil(8_000) { compose.onAllNodesWithTag("ai-chat-approve-write").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("Linear Algebra", useUnmergedTree = true).assertIsDisplayed()
        compose.onNodeWithText(active.name, substring = true, useUnmergedTree = true).assertIsDisplayed()
        ScreenshotCapture.save(ScreenshotCapture.take(), File(context.filesDir, "ai-chat-qa/week-confirm.png"))
        compose.onNodeWithTag("ai-chat-approve-write").performClick()
        compose.waitUntil(8_000) { compose.onAllNodesWithText("Saved").fetchSemanticsNodes().isNotEmpty() }
        assertEquals(listOf("remove_course"), written)
    }

    @Test fun changedCourseCannotBeDeletedUsingAnEarlierApproval() {
        val original = CourseItem("sample", "Original", weeks = listOf(2), time = CourseTimeSlot(3, 1, 2))
        val current = AtomicReference(original)
        val timetables = exampleTimetables(manual = { listOf(current.get()) })
        val writes = mutableListOf<String>()
        val client = OkHttpClient.Builder().addInterceptor { chain ->
            val body = Buffer().also { chain.request().body?.writeTo(it) }.readUtf8()
            val result = if ("function_call_output" in body) {
                assertTrue("Timetable changed" in body)
                """{"output_text":"Review again"}"""
            } else """{"output":[{"type":"function_call","call_id":"op","name":"remove_course","arguments":{"id":"sample"}}]}"""
            Response.Builder().request(chain.request()).code(200).message("OK").protocol(Protocol.HTTP_1_1)
                .body(result.toResponseBody("application/json".toMediaType())).build()
        }.build()
        compose.setContent {
            ClassScheduleTheme(ThemeMode.Light) {
                AiScheduleConversationScreen(
                    AiImportConfig("https://example.org/v1/responses", "fixture", "test"), AiScheduleImportClient(client), "",
                    onOpenSettings = {}, onDismiss = {}, timetables = timetables,
                    mcpToolExecutor = { name, _ -> writes += name; buildJsonObject {} },
                )
            }
        }
        compose.onNodeWithTag("ai-schedule-prompt").performTextInput("Remove sample course")
        compose.onNodeWithTag("ai-schedule-send").performClick()
        waitForTag("ai-chat-approve-write")
        compose.onNodeWithText("Original", useUnmergedTree = true).assertIsDisplayed()
        current.set(original.copy(title = "Replacement"))
        compose.onNodeWithTag("ai-chat-approve-write").performClick()
        compose.waitUntil(10_000) { compose.onAllNodesWithText("Review again").fetchSemanticsNodes().isNotEmpty() }
        assertTrue(writes.isEmpty())
    }

    private fun streamingClient(pipe: Pipe, observe: (String) -> Unit = {}): AiScheduleImportClient {
        val eventType = "text/event-stream".toMediaType()
        return AiScheduleImportClient(OkHttpClient.Builder().addInterceptor { chain ->
            val request = chain.request()
            assertTrue(request.header("Accept").orEmpty().contains("text/event-stream"))
            observe(Buffer().also { request.body?.writeTo(it) }.readUtf8())
            Response.Builder().request(request).protocol(Protocol.HTTP_1_1).code(200).message("Fixture")
                .body(object : ResponseBody() {
                    private val input = pipe.source.buffer()
                    override fun contentType() = eventType
                    override fun contentLength() = -1L
                    override fun source() = input
                }).build()
        }.build())
    }

    private fun delta(text: String) = buildJsonObject {
        put("type", "response.output_text.delta")
        put("delta", text)
    }.toString()

    @Test fun assistantRendersTimetableTasksAndCopyableCode() {
        val reply = """
            ## 周三的安排

            上午有 **2 门课**，下午没有课。

            | 时间 | 课程 | 教室 |
            | :--- | :--- | ---: |
            | 08:00 | 高等数学 | A203 |
            | 10:00 | 大学英语 | B106 |

            > 英语课提前到上午，记得带听力材料。

            - [x] 核对教室
            - [ ] 复习 `Unit 3`

            ```json
            {"room": "B106"}
            ```
        """.trimIndent()
        val dark = InstrumentationRegistry.getArguments().getString("aiChatDark") == "true"
        compose.setContent {
            ComposerTestLocale {
                ClassScheduleTheme(if (dark) ThemeMode.Dark else ThemeMode.Light, if (dark) ThemeAccent.Purple else ThemeAccent.Green) {
                    AiScheduleConversationScreen(AiImportConfig("https://example.org", "fixture", "lab/vision"),
                        AiScheduleImportClient(), "", onOpenSettings = {}, onDismiss = {},
                        recognize = { _, _, _, prompt, _, _ -> AiScheduleTurn(prompt, reply, emptyList(),
                            updatesDraft = false, usage = AiTokenUsage(130, 86, 216)) })
                }
            }
        }
        compose.onNodeWithTag("ai-schedule-prompt").performTextInput("周三有什么课？帮我列个清单。")
        compose.onNodeWithTag("ai-schedule-send").performClick()
        waitForTag("ai-chat-table")
        compose.onNodeWithTag("ai-chat-transcript").performScrollToKey("assistant-1")
        compose.onNodeWithText("周三的安排").assertIsDisplayed()
        compose.onNodeWithText("上午有 2 门课，下午没有课。").assertIsDisplayed()
        compose.onNodeWithText("高等数学").assertIsDisplayed()
        compose.onNodeWithText("B106").assertIsDisplayed()
        compose.onNodeWithText("核对教室").assertExists()
        compose.onNodeWithText("复习 Unit 3").assertExists()
        ScreenshotCapture.save(ScreenshotCapture.take(), File(context.filesDir, "ai-chat-qa/rich-answer.png"))
        compose.onNodeWithContentDescription(composerContext.getString(R.string.ai_chat_copy_code)).performScrollTo().performClick()
        compose.runOnIdle {
            assertEquals("""{"room": "B106"}""", context.getSystemService(ClipboardManager::class.java)
                ?.primaryClip?.getItemAt(0)?.text?.toString())
        }
    }

    @Test fun selectedChannelTestsOnlyTheDraftAndClearsTheResultAfterEditing() {
        val probes = AtomicInteger()
        val ready = CountDownLatch(1)
        val config = AiImportConfig("https://lab.example/v1/responses", "test-channel-key", "lab/vision")
        val channel = AiChatChannel("lab", "Lab", config)
        val preferences = AiChatChannelPreferences(listOf(channel), activeId = channel.id)
        val client = AiScheduleImportClient(OkHttpClient.Builder().addInterceptor { chain ->
            val request = chain.request()
            assertEquals("Bearer test-channel-key", request.header("Authorization"))
            val (status, body) = if (request.method == "GET") {
                200 to """{"data":[{"id":"lab/vision"},{"id":"lab/second"},{"id":"lab/math"},{"id":"lab/text"},{"id":"lab/long-model-name-for-timetable-analysis"}]}"""
            } else {
                val payload = Buffer().also { request.body!!.writeTo(it) }.readUtf8()
                assertEquals("lab/second", Json.parseToJsonElement(payload).jsonObject["model"]?.jsonPrimitive?.content)
                if (probes.incrementAndGet() == 1) {
                    check(ready.await(12, TimeUnit.SECONDS))
                    429 to """{"error":{"message":"Too many requests"}}"""
                } else 200 to """{"output_text":"OK"}"""
            }
            Response.Builder().request(request).protocol(Protocol.HTTP_1_1).code(status).message("Fixture")
                .body(body.toResponseBody("application/json".toMediaType())).build()
        }.build())
        val dark = InstrumentationRegistry.getArguments().getString("aiChatDark") == "true"
        compose.setContent {
            ComposerTestLocale {
                ClassScheduleTheme(if (dark) ThemeMode.Dark else ThemeMode.Light, if (dark) ThemeAccent.Purple else ThemeAccent.Green) {
                    AiChatChannelControls(AiImportConfig("", "", ""), config, preferences, client, true,
                        onChange = { error("Test must not save the draft") }, onConfigureDefault = { error("Wrong channel") })
                }
            }
        }
        compose.onNodeWithTag("ai-chat-channel-model").performClick()
        waitForTag("ai-model-lab/vision")
        compose.onNodeWithTag("ai-model-lab/vision").assertIsSelected()
        compose.waitForIdle()
        ScreenshotCapture.save(ScreenshotCapture.take(), File(context.filesDir, "ai-chat-qa/model-list.png"))
        compose.onNodeWithTag("ai-channel-settings").performClick()
        waitForTag("ai-draft-model-picker")
        compose.onNodeWithTag("ai-draft-model-picker").performScrollTo().performClick()
        compose.onNodeWithTag("ai-model-search").performTextInput("second")
        compose.onNodeWithTag("ai-model-lab/second").assertIsDisplayed().performClick()
        val test = compose.onNodeWithTag("ai-channel-editor-test")
        try {
            test.assertIsDisplayed().performClick()
            waitForTag("ai-connection-testing")
            test.assertIsNotEnabled()
            compose.onNodeWithTag("ai-connection-testing").assertIsDisplayed()
        } finally {
            ready.countDown()
        }
        waitForTag("ai-chat-error")
        compose.onNodeWithTag("ai-chat-error").assertIsDisplayed()
        ScreenshotCapture.save(ScreenshotCapture.take(), File(context.filesDir, "ai-chat-qa/connection-failed.png"))
        test.performClick()
        waitForTag("ai-connection-success")
        compose.onNodeWithTag("ai-connection-success").assertIsDisplayed()
        compose.onNode(hasAnyAncestor(hasTestTag("ai-connection-success")) and hasText("lab/second")).assertIsDisplayed()
        ScreenshotCapture.save(ScreenshotCapture.take(), File(context.filesDir, "ai-chat-qa/connection-tested.png"))
        compose.onNodeWithTag("ai-channel-model").performScrollTo().performTextReplacement("changed")
        compose.onNodeWithTag("ai-connection-success").assertDoesNotExist()
        assertEquals(2, probes.get())
    }

    @Test fun responseTextGrowsWhileTheNetworkRequestIsStillOpen() {
        val pipe = Pipe(64 * 1024L)
        val client = streamingClient(pipe)
        pipe.sink.buffer().use { output ->
            fun sendEvent(text: String) { output.writeUtf8("data: $text\n\n").flush() }
            compose.setContent {
                ClassScheduleTheme(ThemeMode.Dark, com.x500x.cursimple.core.data.ThemeAccent.Purple) {
                    AiScheduleConversationScreen(
                        AiImportConfig("https://example.org/v1/responses", "fixture", "vision"), client, "",
                        onOpenSettings = {}, onDismiss = {},
                    )
                }
            }
            compose.onNodeWithTag("ai-schedule-prompt").performTextInput("请解释如何整理课表")
            compose.onNodeWithTag("ai-schedule-send").performClick()
            compose.onNodeWithTag("ai-chat-waiting").assertIsDisplayed()
            sendEvent("""{"type":"response.reasoning_summary_text.delta","delta":"先核对截图的日期。"}""")
            compose.waitUntil(8_000) { compose.onAllNodesWithTag("ai-chat-reasoning-text").fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithText("先核对截图的日期。").assertIsDisplayed()
            compose.onNodeWithTag("ai-chat-stop").assertIsDisplayed()
            ScreenshotCapture.save(ScreenshotCapture.take(), File(context.filesDir, "ai-chat-qa/reasoning-live.png"))
            sendEvent(delta("{\""))
            sendEvent(delta("reply\":\"**第一段已经到了。"))
            compose.waitUntil(8_000) { compose.onAllNodesWithText("第一段已经到了。").fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithText("第一段已经到了。").assertIsDisplayed()
            compose.onNodeWithTag("ai-chat-stop").assertIsDisplayed()
            compose.onNodeWithTag("ai-chat-reasoning-text").assertDoesNotExist()
            compose.onNodeWithTag("ai-chat-reasoning").performClick()
            compose.onNodeWithText("先核对截图的日期。").assertIsDisplayed()
            compose.onNodeWithTag("ai-chat-reasoning").performClick()
            ScreenshotCapture.save(ScreenshotCapture.take(), File(context.filesDir, "ai-chat-qa/stream-first-part.png"))

            val paragraphs = (1..36).joinToString("") { "\\n\\n第 $it 段，继续整理课程、教室和时间。" }
            sendEvent(delta("**" + paragraphs))
            compose.waitUntil(8_000) {
                compose.onAllNodesWithText("第 36 段，继续整理课程、教室和时间。").fetchSemanticsNodes().isNotEmpty()
            }
            compose.onNodeWithText("第 36 段，继续整理课程、教室和时间。").assertIsDisplayed()
            compose.onNodeWithTag("ai-chat-stop").assertIsDisplayed()
            ScreenshotCapture.save(ScreenshotCapture.take(), File(context.filesDir, "ai-chat-qa/stream-follow-tail.png"))

            sendEvent(delta("\",\"status\":\"clarification\",\"courses\":[]}"))
            sendEvent("""{"type":"response.completed","response":{"usage":{"input_tokens":150,"output_tokens":80}}}""")
            compose.waitUntil(8_000) { compose.onAllNodesWithTag("ai-schedule-send").fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithTag("ai-chat-stop").assertDoesNotExist()
            compose.onNodeWithText(context.getString(R.string.ai_chat_token_count, "230"), substring = true).assertIsDisplayed()
            compose.onNodeWithTag("ai-chat-transcript").performScrollToKey("assistant-1")
            compose.onNodeWithTag("ai-chat-reasoning").assertIsDisplayed().performClick()
            compose.onNodeWithText("先核对截图的日期。").assertIsDisplayed()
        }
    }

    @Test fun shortConversationSharesOnePngWithItsAttachment() {
        verifyConversationImageShare(longReply = false)
    }

    @Test fun longConversationSharesAllPngsInOrder() {
        verifyConversationImageShare(longReply = true)
    }

    private fun verifyConversationImageShare(longReply: Boolean) {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val chooser = AtomicReference<Intent>()
        val monitor = object : Instrumentation.ActivityMonitor() {
            override fun onStartActivity(intent: Intent): Instrumentation.ActivityResult? {
                if (intent.action == Intent.ACTION_CHOOSER) chooser.set(intent)
                return null
            }
        }
        val image = File(context.cacheDir, "ai-import/share-${UUID.randomUUID()}.png")
        image.parentFile?.mkdirs()
        val marker = Bitmap.createBitmap(144, 96, Bitmap.Config.ARGB_8888)
        try {
            marker.eraseColor(Color.MAGENTA)
            image.outputStream().use { check(marker.compress(Bitmap.CompressFormat.PNG, 100, it)) }
        } finally {
            marker.recycle()
        }
        val picker = ChatImagePicker(FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", image))
        val reply = if (longReply) (1..115).joinToString("\n\n", prefix = "# 课表识别结果\n\n", postfix = "\n\n**最后一行，识别完成。**") {
            "第 $it 行 · 星期三 · 高等数学 · A203"
        } else "# 课表识别结果\n\n| 课程 | 教室 |\n| --- | --- |\n| **高等数学** | A203 |"
        instrumentation.addMonitor(monitor)
        try {
            compose.setContent {
                CompositionLocalProvider(LocalActivityResultRegistryOwner provides picker) {
                    ClassScheduleTheme(if (longReply) ThemeMode.Dark else ThemeMode.Light,
                        if (longReply) com.x500x.cursimple.core.data.ThemeAccent.Purple
                        else com.x500x.cursimple.core.data.ThemeAccent.Green) {
                        AiScheduleConversationScreen(
                            AiImportConfig("https://example.org", "fixture", "vision"), AiScheduleImportClient(), "",
                            onOpenSettings = {}, onDismiss = {},
                            recognize = { _, _, previous, prompt, _, _ ->
                                AiScheduleTurn(prompt, if (previous.isEmpty()) reply else "**已核对最后一节课**",
                                    emptyList(), updatesDraft = false, usage = AiTokenUsage(410, 137, 547))
                            },
                        )
                    }
                }
            }
            val share = compose.onNodeWithTag("ai-chat-share-image")
            val prompt = compose.onNodeWithTag("ai-schedule-prompt")
            val send = compose.onNodeWithTag("ai-schedule-send")
            share.assertDoesNotExist()
            compose.onNodeWithTag("ai-chat-attach").performClick()
            compose.onNodeWithText(context.getString(R.string.ai_chat_gallery)).performClick()
            compose.waitUntil(8_000) {
                picker.opened && compose.onAllNodesWithTag("ai-chat-attachment-preview").fetchSemanticsNodes().isNotEmpty()
            }
            prompt.performTextInput("**请读取这张课表**")
            send.performSemanticsAction(SemanticsActions.OnClick)
            if (longReply) {
                prompt.performTextInput("请核对最后一节课")
                send.performSemanticsAction(SemanticsActions.OnClick)
                compose.onNodeWithText("已核对最后一节课").assertIsDisplayed()
            }
            prompt.performTextInput("未发出的草稿")
            share.assertIsDisplayed().assertIsEnabled().performClick()
            compose.waitUntil(20_000) { chooser.get() != null }
            val outer = chooser.get()
            @Suppress("DEPRECATION") val shared = checkNotNull(outer.getParcelableExtra<Intent>(Intent.EXTRA_INTENT))
            assertEquals(if (longReply) Intent.ACTION_SEND_MULTIPLE else Intent.ACTION_SEND, shared.action)
            assertEquals("image/png", shared.type)
            assertTrue(shared.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION != 0)
            val clip = checkNotNull(shared.clipData)
            val uris = List(clip.itemCount) { clip.getItemAt(it).uri }
            assertEquals(uris, if (longReply) {
                @Suppress("DEPRECATION")
                shared.getParcelableArrayListExtra<Uri>(Intent.EXTRA_STREAM)
            } else {
                @Suppress("DEPRECATION")
                listOf(shared.getParcelableExtra<Uri>(Intent.EXTRA_STREAM))
            })
            assertTrue(if (longReply) uris.size > 1 else uris.size == 1)
            val qaDir = File(context.filesDir, "ai-chat-qa/share-${if (longReply) "long" else "short"}").apply { mkdirs() }
            uris.forEachIndexed { index, uri ->
                val expected = "cursimple-chat-${(index + 1).toString().padStart(3, '0')}.png"
                assertEquals(expected, uri.lastPathSegment?.substringAfterLast('/'))
                val output = File(qaDir, expected)
                checkNotNull(context.contentResolver.openInputStream(uri)).use { input ->
                    output.outputStream().use { input.copyTo(it) }
                }
                val bitmap = checkNotNull(BitmapFactory.decodeFile(output.path))
                try {
                    assertTrue(bitmap.width in 1..1080 && bitmap.height in 1..AI_CHAT_IMAGE_MAX_HEIGHT)
                    val pixels = IntArray(bitmap.width * bitmap.height)
                    bitmap.getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
                    val baseColor = pixels.first()
                    assertTrue(pixels.count { it != baseColor } > 2_000)
                    if (index == 0) assertTrue("The first page includes the sent attachment",
                        pixels.count { Color.red(it) > 240 && Color.green(it) < 20 && Color.blue(it) > 240 } > 1_000)
                } finally {
                    bitmap.recycle()
                }
            }
            compose.waitUntil(5_000) { instrumentation.uiAutomation.rootInActiveWindow?.packageName == "com.android.intentresolver" }
            ScreenshotCapture.save(ScreenshotCapture.take(), File(qaDir, "android-share-sheet.png"))
            instrumentation.uiAutomation.executeShellCommand("input keyevent 4").close()
            compose.waitUntil(5_000) { instrumentation.uiAutomation.rootInActiveWindow?.packageName == context.packageName }
            prompt.assertTextContains("未发出的草稿")
            share.assertIsEnabled()
        } finally {
            instrumentation.removeMonitor(monitor)
            image.delete()
        }
    }

    @Test fun freshSettingsDefaultToDeepSeekAndSwitchingProvidersClearsTheKey() {
        var saved: AiImportConfig? = null
        val client = modelDiscoveryClient { 200 to """{"data":[]}""" }
        compose.setContent {
            val density = LocalDensity.current.density
            CompositionLocalProvider(LocalDensity provides Density(density, fontScale = 1.3f)) {
                com.x500x.cursimple.app.theme.ClassScheduleTheme(
                    com.x500x.cursimple.core.data.ThemeMode.Dark,
                    com.x500x.cursimple.core.data.ThemeAccent.Purple,
                ) {
                    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())) {
                        AiImportSettingsSection("", "", "", 180, onSave = { url, key, model, timeout ->
                            saved = AiImportConfig(url, key, model, timeout)
                        }, client = client)
                    }
                }
            }
        }
        compose.onNodeWithTag("ai-settings-url").assertTextContains(AiImportPreset.DeepSeek.endpoint)
        compose.onNodeWithTag("ai-settings-model").assertTextContains(AiImportPreset.DeepSeek.model)
        compose.onNodeWithTag("ai-settings-key").performTextInput("fixture-test-key")
        compose.onNodeWithText(context.getString(R.string.settings_ai_provider)).performScrollTo().performClick()
        val qwen = compose.onNodeWithText(context.getString(R.string.settings_ai_provider_qwen))
        qwen.assertIsDisplayed()
        qwen.performClick()
        compose.onNodeWithTag("ai-settings-url").assertTextContains(AiImportPreset.Qwen.endpoint)
        compose.onNodeWithTag("ai-settings-model").assertTextContains(AiImportPreset.Qwen.model)
        compose.onNodeWithText(context.getString(R.string.settings_save)).assertIsDisplayed().performClick()
        compose.runOnIdle { assertEquals("", saved?.apiKey) }
    }

    @Test fun existingCustomConnectionStaysEditableAndRejectsInvalidAddresses() {
        val saved = AiImportConfig("https://example.org/router/v1", "fixture-key", "my-vision", 180)
        var result: AiImportConfig? = null
        val client = modelDiscoveryClient { 200 to """{"data":[]}""" }
        compose.setContent {
            com.x500x.cursimple.app.theme.ClassScheduleTheme(com.x500x.cursimple.core.data.ThemeMode.Light) {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    AiImportSettingsSection(saved.apiUrl, saved.apiKey, saved.model, saved.timeoutSeconds,
                        onSave = { url, key, model, timeout -> result = AiImportConfig(url, key, model, timeout) }, client = client)
                }
            }
        }
        val url = compose.onNodeWithTag("ai-settings-url")
        val save = compose.onNodeWithText(context.getString(R.string.settings_save))
        url.assertTextContains(saved.apiUrl)
        compose.onNodeWithTag("ai-settings-model").assertTextContains(saved.model)
        save.assertIsDisplayed().performClick()
        compose.runOnIdle { assertEquals(saved, result) }
        url.performScrollTo().performTextReplacement("http://example.org/v1")
        save.assertIsDisplayed().assertIsNotEnabled()
    }

    @Test fun connectionSettingsAutomaticallyDiscoverSearchAndSaveModels() {
        val requests = AtomicInteger()
        val client = modelDiscoveryClient { request ->
            assertEquals("https://catalog.example/gateway/v1/models?route=personal", request.url.toString())
            assertEquals("Bearer fixture-catalog-key", request.header("Authorization"))
            requests.incrementAndGet()
            200 to """{"data":[{"id":"chat"},{"id":"lab/vision","display_name":"Vision 2"}]}"""
        }
        var saved: AiImportConfig? = null
        val url = "https://catalog.example/gateway/v1/responses?route=personal"
        compose.setContent {
            val density = LocalDensity.current.density
            CompositionLocalProvider(LocalDensity provides Density(density, fontScale = 1.3f)) {
                ClassScheduleTheme(ThemeMode.Dark, ThemeAccent.Purple) {
                    Column(Modifier.verticalScroll(rememberScrollState())) {
                        AiImportSettingsSection("", "", "", 180, onSave = { address, key, model, timeout ->
                            saved = AiImportConfig(address, key, model, timeout)
                        }, client = client)
                    }
                }
            }
        }
        compose.onNodeWithTag("ai-settings-url").performTextReplacement(url)
        compose.onNodeWithTag("ai-settings-model").assert(SemanticsMatcher.expectValue(
            SemanticsProperties.EditableText, AnnotatedString(""),
        ))
        assertEquals(0, requests.get())
        compose.onNodeWithTag("ai-draft-model-picker").assertDoesNotExist()
        compose.onNodeWithTag("ai-settings-key").performScrollTo().performTextInput("fixture-catalog-key")
        waitForModelDiscoveryTag("ai-draft-model-picker")
        compose.onNodeWithTag("ai-draft-model-picker").performScrollTo().performClick()
        compose.onNodeWithTag("ai-model-chat").assertIsDisplayed()
        compose.waitForIdle()
        ScreenshotCapture.save(ScreenshotCapture.take(), File(context.filesDir, "ai-chat-qa/auto-model-picker.png"))
        compose.onNodeWithTag("ai-model-search").performTextInput("Vision 2")
        compose.onNodeWithTag("ai-model-chat").assertDoesNotExist()
        compose.onNodeWithTag("ai-model-search").performImeAction()
        compose.onNodeWithTag("ai-model-lab/vision").assertIsDisplayed().performClick()
        waitForTag("ai-settings-model")
        compose.onNodeWithTag("ai-settings-model").performScrollTo().assertTextContains("lab/vision")
        compose.runOnIdle { assertEquals(null, saved) }
        compose.onNodeWithText(context.getString(R.string.settings_save)).assertIsDisplayed().performClick()
        compose.runOnIdle { assertEquals(AiImportConfig(url, "fixture-catalog-key", "lab/vision", 180), saved) }
        assertEquals(1, requests.get())
    }

    @Test fun addingChannelCanRetryDiscoveryAndSaveAManualModelWhenNoListIsReturned() {
        val requests = AtomicInteger()
        val client = modelDiscoveryClient { request ->
            assertEquals("https://catalog.example/v1/models", request.url.toString())
            assertEquals("Bearer fixture-channel-key", request.header("Authorization"))
            if (requests.incrementAndGet() == 1) 404 to """{"error":{"message":"No list"}}"""
            else 200 to """{"data":[]}"""
        }
        val empty = AiImportConfig("", "", "")
        var saved: AiChatChannelPreferences? = null
        compose.setContent {
            ClassScheduleTheme(ThemeMode.Light, ThemeAccent.Green) {
                AiChatChannelControls(empty, empty, AiChatChannelPreferences(), client, enabled = true,
                    onChange = { saved = it }, onConfigureDefault = {})
            }
        }
        compose.onNodeWithTag("ai-chat-channel-model").performClick()
        compose.onNodeWithTag("ai-chat-add-channel").performClick()
        waitForTag("ai-channel-name")
        compose.onNodeWithTag("ai-channel-name").performScrollTo().performTextInput("Custom")
        compose.onNodeWithTag("ai-channel-url").performScrollTo().performTextInput("https://catalog.example/v1")
        compose.onNodeWithTag("ai-channel-key").performScrollTo().performTextInput("fixture-channel-key")
        waitForModelDiscoveryTag("ai-draft-model-retry")
        compose.onNodeWithTag("ai-channel-key").performImeAction()
        compose.onNodeWithText(context.getString(R.string.ai_chat_models_failed)).assertExists()
        compose.onNodeWithTag("ai-draft-model-retry").performScrollTo().assertIsDisplayed()
        ScreenshotCapture.save(ScreenshotCapture.take(), File(context.filesDir, "ai-chat-qa/auto-model-fallback.png"))
        compose.onNodeWithTag("ai-draft-model-retry").performScrollTo().performClick()
        compose.waitUntil(10_000) {
            compose.onAllNodesWithText(context.getString(R.string.ai_chat_models_unavailable)).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithTag("ai-channel-model").performScrollTo().performTextInput("manual/vision")
        compose.onNodeWithText(context.getString(R.string.settings_save)).performClick()
        compose.runOnIdle {
            assertEquals(AiImportConfig("https://catalog.example/v1", "fixture-channel-key", "manual/vision"),
                saved?.channels?.single()?.config)
        }
        assertEquals(2, requests.get())
    }

    @Test fun editingTheKeyCancelsAnInFlightModelList() {
        val started = CountDownLatch(1)
        val cancelled = CountDownLatch(1)
        val client = modelDiscoveryClient(eventListener = object : EventListener() {
            override fun canceled(call: Call) {
                if (call.request().header("Authorization") == "Bearer first-key") cancelled.countDown()
            }
        }) { request ->
            if (request.header("Authorization") == "Bearer first-key") {
                started.countDown()
                check(cancelled.await(10, TimeUnit.SECONDS))
                200 to """{"data":[{"id":"old-model"}]}"""
            } else {
                assertEquals("Bearer next-key", request.header("Authorization"))
                200 to """{"data":[{"id":"new-model"}]}"""
            }
        }
        compose.setContent {
            ClassScheduleTheme(ThemeMode.Light, ThemeAccent.Green) {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    AiImportSettingsSection("https://catalog.example/v1", "first-key", "", 120,
                        onSave = { _, _, _, _ -> }, client = client)
                }
            }
        }
        compose.waitUntil(10_000) { started.count == 0L }
        compose.onNodeWithTag("ai-draft-model-loading").assertExists()
        compose.onNodeWithTag("ai-settings-key").performScrollTo().performTextReplacement("next-key")
        compose.waitUntil(10_000) { cancelled.count == 0L }
        waitForModelDiscoveryTag("ai-draft-model-picker")
        compose.onNodeWithTag("ai-draft-model-picker").performScrollTo().performClick()
        compose.onNodeWithTag("ai-model-new-model").assertIsDisplayed()
        compose.onNodeWithTag("ai-model-old-model").assertDoesNotExist()
    }

    private fun modelDiscoveryClient(
        eventListener: EventListener = EventListener.NONE,
        answer: (Request) -> Pair<Int, String>,
    ) = AiScheduleImportClient(OkHttpClient.Builder().eventListener(eventListener).addInterceptor { chain ->
            val request = chain.request()
            assertEquals("GET", request.method)
            val (status, body) = answer(request)
            Response.Builder().request(request).protocol(Protocol.HTTP_1_1).code(status).message("Fixture")
                .body(body.toResponseBody("application/json".toMediaType())).build()
        }.build())

    private fun waitForModelDiscoveryTag(tag: String) {
        compose.waitUntil(10_000) { compose.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty() }
    }

    @Test fun oneSheetSwitchesModelListsAndPassesUpstreamErrors() {
        val primary = AiImportConfig("https://primary.example/v1/responses", "fixture-key", "main/one")
        val secondary = AiChatChannel("lab", "Lab", AiImportConfig("https://lab.example/v1/responses", "lab-key", "lab/one"))
        val unavailable = AiChatChannel("limited", "Limited", AiImportConfig("https://limited.example/v1/responses", "limit-key", "limited/one"))
        val preferences = mutableStateOf(AiChatChannelPreferences(channels = listOf(secondary, unavailable)))
        val client = AiScheduleImportClient(OkHttpClient.Builder().addInterceptor { chain ->
            val request = chain.request()
            assertEquals("/v1/models", request.url.encodedPath)
            val (status, body) = when (request.url.host) {
                "primary.example" -> 200 to """{"data":[{"id":"main/one","display_name":"Main One"}]}"""
                "lab.example" -> 200 to """{"data":[{"id":"lab/one","display_name":"Lab One"},{"id":"lab/two","display_name":"Lab Two"}]}"""
                else -> 429 to """{"error":{"code":"rate_limit_exceeded","message":"Upstream quota reached. Bearer limit-key","metadata":{"provider_name":"Lab backend"}}}"""
            }
            Response.Builder().request(request).protocol(Protocol.HTTP_1_1).code(status).message("Fixture")
                .header("X-Request-ID", "model-req-17").header("Retry-After", "30")
                .body(body.toResponseBody("application/json".toMediaType())).build()
        }.build())
        compose.setContent {
            ClassScheduleTheme(ThemeMode.Dark, com.x500x.cursimple.core.data.ThemeAccent.Purple) {
                val active = preferences.value.channels.firstOrNull { it.id == preferences.value.activeId }?.config ?: primary
                AiChatChannelControls(primary, active, preferences.value, client, true, onChange = { preferences.value = it },
                    onConfigureDefault = { error("The default connection is configured") })
            }
        }
        fun waitTag(tag: String) {
            compose.waitUntil(10_000) { compose.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty() }
        }
        compose.onNodeWithTag("ai-chat-channel-model").performClick()
        waitTag("ai-model-main/one")
        compose.onNodeWithText("Lab").performClick()
        waitTag("ai-model-lab/two")
        compose.onNodeWithTag("ai-model-main/one").assertDoesNotExist()
        ScreenshotCapture.save(ScreenshotCapture.take(), File(context.filesDir, "ai-chat-qa/model-picker-dark.png"))
        compose.onNodeWithTag("ai-model-lab/two").performScrollTo().performClick()
        compose.runOnIdle {
            assertEquals("lab", preferences.value.activeId)
            assertEquals("lab/two", preferences.value.channels.first { it.id == "lab" }.config.model)
        }
        compose.onNodeWithTag("ai-chat-channel-model").performClick()
        compose.onNodeWithText("Limited").performClick()
        waitTag("ai-error-details")
        compose.onNodeWithTag("ai-error-details").performScrollTo().performClick()
        compose.onNodeWithText("rate_limit_exceeded", substring = true).assertIsDisplayed()
        compose.onNodeWithText("model-req-17", substring = true).assertIsDisplayed()
        compose.onNodeWithText("limit-key", substring = true).assertDoesNotExist()
        ScreenshotCapture.save(ScreenshotCapture.take(), File(context.filesDir, "ai-chat-qa/model-error.png"))
    }

    @Test fun tipsOpenAndReturnToAbout() {
        val dark = InstrumentationRegistry.getArguments().getString("qaDark") == "true"
        compose.setContent {
            ComposerTestLocale {
            ClassScheduleTheme(if (dark) ThemeMode.Dark else ThemeMode.Light, if (dark) ThemeAccent.Purple else ThemeAccent.Green) {
                AboutScreen(
                    advancedToolsEnabled = false, onSetAdvancedTools = {},
                    autoUpdateEnabled = false, updatePopupEnabled = false, betaUpdatesEnabled = false,
                    announcementAutoPlayEnabled = false,
                    updateNotice = com.x500x.cursimple.app.update.UpdateNoticeState(), discoveredUpdate = null,
                    onAutoUpdateEnabledChange = {}, onUpdatePopupEnabledChange = {}, onBetaUpdatesEnabledChange = {},
                    onAnnouncementAutoPlayEnabledChange = {}, onIgnoreUpdateVersion = {}, onDeferUpdateVersion = {},
                    onCheckForUpdates = {},
                )
            }
            }
        }
        compose.onNodeWithText(composerContext.getString(R.string.about_tips_title)).performScrollTo().performClick()
        compose.onNodeWithText(composerContext.getString(R.string.about_tip_week)).assertIsDisplayed()
        ScreenshotCapture.save(ScreenshotCapture.take(), File(context.filesDir, "ai-chat-qa/tips-week.png"))
        compose.onNodeWithTag("tip-week").performClick()
        compose.mainClock.advanceTimeBy(2300)
        compose.onNodeWithText(composerContext.getString(R.string.main_this_week), useUnmergedTree = true).assertIsDisplayed()
        for (topic in listOf(R.string.about_tip_export, R.string.about_tip_components, R.string.about_tip_ai, R.string.about_tip_backup)) {
            compose.onNodeWithTag("tip-steps-$topic").performScrollTo().assertIsDisplayed()
            if (topic == R.string.about_tip_ai) ScreenshotCapture.save(ScreenshotCapture.take(), File(context.filesDir, "ai-chat-qa/tips-ai.png"))
        }
        compose.onNodeWithTag("tip-widget").performScrollTo().assertIsDisplayed()
        ScreenshotCapture.save(ScreenshotCapture.take(), File(context.filesDir, "ai-chat-qa/tips-widget.png"))
        compose.onNodeWithTag("tip-courses").performScrollTo().performClick()
        compose.mainClock.advanceTimeBy(2300)
        compose.waitForIdle()
        ScreenshotCapture.save(ScreenshotCapture.take(), File(context.filesDir, "ai-chat-qa/tips-courses.png"))
        compose.onNodeWithText(composerContext.getString(ScheduleR.string.schedule_selected_count, 1), useUnmergedTree = true).assertIsDisplayed()
        InstrumentationRegistry.getInstrumentation().uiAutomation
            .executeShellCommand("input keyevent 4").close()
        compose.waitUntil(5_000) {
            compose.onAllNodesWithText(composerContext.getString(R.string.update_section_title)).fetchSemanticsNodes().isNotEmpty()
        }
    }

    @Test fun choiceCardsSendOneOrManyOptionsAndAllowATypedAnswer() {
        val prompts = mutableListOf<String>()
        val groups = listOf("计科 12401/2", "计科 12403/4", "计科 12405/6")
        val weeks = listOf("第16周", "第17周")
        val singleAnswer = CompletableDeferred<Unit>()
        compose.setContent {
            ClassScheduleTheme(ThemeMode.Dark, com.x500x.cursimple.core.data.ThemeAccent.Purple) {
                AiScheduleConversationScreen(
                    AiImportConfig("https://example.org", "fixture", "vision"), AiScheduleImportClient(), "",
                    onOpenSettings = {}, onDismiss = {},
                    recognize = { _, _, previous, prompt, _, _ ->
                        prompts += prompt
                        val question = when (previous.size) {
                            0 -> AiScheduleQuestion("选哪个班？", groups, false)
                            1 -> {
                                singleAnswer.await()
                                AiScheduleQuestion("选哪些周？", weeks, true)
                            }
                            2 -> AiScheduleQuestion("选哪几天？", listOf("星期三", "星期五"), true)
                            else -> null
                        }
                        AiScheduleTurn(prompt, "", emptyList(), updatesDraft = false, question = question)
                    },
                )
            }
        }
        compose.onNodeWithTag("ai-schedule-prompt").performTextInput("请读课表")
        compose.onNodeWithTag("ai-schedule-send").performSemanticsAction(SemanticsActions.OnClick)
        compose.onNodeWithTag("ai-chat-choice-confirm").assertDoesNotExist()
        compose.onNodeWithTag("ai-chat-option-2").performScrollTo().performClick()
        waitForTag("ai-chat-waiting")
        compose.onNodeWithTag("ai-chat-option-2").assertDoesNotExist()
        compose.runOnIdle { assertEquals(listOf("请读课表", groups.last()), prompts) }
        singleAnswer.complete(Unit)
        waitForTag("ai-chat-choice-confirm")
        compose.onNodeWithTag("ai-chat-choice-confirm").assertIsNotEnabled()
        compose.onNodeWithTag("ai-chat-option-0").performScrollTo().performClick()
        compose.onNodeWithTag("ai-chat-option-1").performScrollTo().performClick()
        compose.onNodeWithTag("ai-chat-choice-confirm").performScrollTo().performClick()
        compose.onNodeWithText(context.getString(R.string.ai_chat_choice_custom)).performScrollTo().performClick()
        compose.onNodeWithTag("ai-schedule-prompt").assertIsFocused().performTextInput("只要星期五上午")
        compose.onNodeWithTag("ai-schedule-send").performSemanticsAction(SemanticsActions.OnClick)
        compose.runOnIdle {
            assertEquals(listOf("请读课表",
                groups.last(),
                context.getString(R.string.ai_chat_choice_message, "选哪些周？", weeks.joinToString("\n")),
                "只要星期五上午"), prompts)
        }
    }

    @Test fun importLetsUsersFillMissingDetailsOrSaveThemBlank() {
        val math = CourseItem("missing-location", "Mathematics", teacher = "Dr. Chen",
            weeks = listOf(2), time = CourseTimeSlot(1, 1, 2))
        val lab = CourseItem("missing-teacher", "Physics lab", location = "L105",
            weeks = listOf(2), time = CourseTimeSlot(2, 3, 4))
        val music = CourseItem("weekly-details", "Music", weekTeachers = mapOf(2 to "Dr. Lin"),
            weekLocations = mapOf(2 to "A101"), weeks = listOf(2), time = CourseTimeSlot(3, 3, 4))
        val saved = mutableListOf<CourseItem>()
        val dark = InstrumentationRegistry.getArguments().getString("aiChatDark") == "true"
        compose.setContent {
            ComposerTestLocale {
                ClassScheduleTheme(if (dark) ThemeMode.Dark else ThemeMode.Light, ThemeAccent.Purple) {
                    AiScheduleConversationScreen(
                        AiImportConfig("https://example.org", "fixture", "vision"), AiScheduleImportClient(), "",
                        onOpenSettings = {}, onDismiss = {},
                        timetables = exampleTimetables { _, items ->
                            saved += items
                            items.size
                        },
                        recognize = { _, _, _, prompt, _, _ -> AiScheduleTurn(prompt, "Draft", listOf(math, lab, music)) },
                    )
                }
            }
        }
        compose.onNodeWithTag("ai-schedule-prompt").performTextInput("Import these courses")
        compose.onNodeWithTag("ai-schedule-send").performSemanticsAction(SemanticsActions.OnClick)
        waitForTag("ai-preview-confirm")
        compose.onNodeWithTag("ai-preview-confirm").performClick()
        compose.onNodeWithTag("ai-import-missing-details", useUnmergedTree = true).assertIsDisplayed()
        val list = compose.onNodeWithTag("ai-import-confirm-list", useUnmergedTree = true)
        fun fillRoom(room: String) {
            list.performScrollToKey(math.id)
            compose.onNodeWithTag("ai-import-teacher-${math.id}").assertDoesNotExist()
            compose.onNodeWithTag("ai-import-location-${math.id}").performScrollTo().performTextInput(room)
        }
        fillRoom("Discard this")
        compose.onNodeWithText(composerContext.getString(R.string.ie_cancel)).performClick()
        compose.runOnIdle { assertTrue(saved.isEmpty()) }
        compose.onNodeWithTag("ai-preview-confirm").performClick()
        fillRoom("  B402  ")
        list.performScrollToKey(lab.id)
        compose.onNodeWithTag("ai-import-teacher-${lab.id}").assertIsDisplayed()
        compose.onNodeWithTag("ai-import-location-${lab.id}").assertDoesNotExist()
        list.performScrollToKey(music.id)
        compose.onNodeWithTag("ai-import-teacher-${music.id}").assertDoesNotExist()
        compose.onNodeWithTag("ai-import-location-${music.id}").assertDoesNotExist()
        list.performScrollToIndex(0)
        ScreenshotCapture.save(ScreenshotCapture.take(), File(context.filesDir, "ai-chat-qa/import-fill-details.png"))
        compose.onNodeWithTag("ai-import-save").assertIsDisplayed().performClick()
        compose.runOnIdle { assertEquals(listOf(math.copy(location = "B402"), lab, music), saved) }
    }

    @Test fun markdownEditRegenerateAndPreviewUseTheCurrentDraft() {
        val requests = mutableListOf<Pair<String, List<String>>>()
        val saved = CourseItem("saved", "Existing class", weeks = listOf(1, 2, 3), time = CourseTimeSlot(1, 1, 1), aiRecognized = true)
        val imported = CourseItem("draft", "Preview math", weeks = listOf(2, 4), location = "A203",
            time = CourseTimeSlot(3, 2, 3), aiRecognized = true)
        val overlap = imported.copy(id = "overlap", title = "Earlier class", weeks = listOf(2))
        val theme = if (InstrumentationRegistry.getArguments().getString("aiChatDark") == "true") ThemeMode.Dark else ThemeMode.Light
        compose.setContent {
            ClassScheduleTheme(theme, com.x500x.cursimple.core.data.ThemeAccent.Purple) {
                AiScheduleConversationScreen(
                    AiImportConfig("https://example.org", "fixture", "vision"), AiScheduleImportClient(), "",
                    timetables = exampleTimetables(manual = { listOf(saved, overlap) }), onOpenSettings = {}, onDismiss = {},
                    previewContext = com.x500x.cursimple.app.ai.AiSchedulePreviewContext(
                        manualCourses = listOf(saved, overlap), display = ScheduleDisplayPreferences(totalScheduleDisplayEnabled = true),
                    ),
                    recognize = { _, _, previous, prompt, _, _ ->
                        requests += prompt to previous.map(AiScheduleTurn::prompt)
                        AiScheduleTurn(prompt, "# **Draft ready**\n\n- Check the `time`",
                            if (prompt == "Edited timetable") listOf(imported) else emptyList(),
                            usage = AiTokenUsage(1300, 41, 1341))
                    },
                )
            }
        }
        val composer = compose.onNodeWithTag("ai-schedule-prompt")
        val send = compose.onNodeWithTag("ai-schedule-send")
        val transcript = compose.onNodeWithTag("ai-chat-transcript")
        composer.performTextInput("**First request**")
        send.performSemanticsAction(SemanticsActions.OnClick)
        transcript.performScrollToKey("user-1")
        compose.onNodeWithText("First request").assertIsDisplayed()
        transcript.performScrollToKey("assistant-1")
        compose.onNodeWithText("Draft ready").assertIsDisplayed()
        compose.onNodeWithText("–").assertIsDisplayed()
        val numberFormat = java.text.NumberFormat.getIntegerInstance(context.resources.configuration.locales[0])
        compose.onNodeWithTag("ai-assistant-actions-1-copy").performScrollTo()
        ScreenshotCapture.save(ScreenshotCapture.take(), File(context.filesDir, "ai-chat-qa/request-footer.png"))
        val usage = context.getString(R.string.ai_chat_token_count, numberFormat.format(1341))
        val summary = compose.onNodeWithText(usage, substring = true).assertIsDisplayed()
        val layouts = mutableListOf<TextLayoutResult>()
        summary.performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
        val layout = layouts.single()
        assertEquals(1, layout.lineCount)
        assertTrue('·' !in layout.layoutInput.text.text)
        val contentRight = layout.getLineRight(0)
        assertTrue("Receipt text ends at $contentRight within ${layout.size.width} px", contentRight <= layout.size.width + 1f)
        compose.onNodeWithTag("ai-assistant-actions-1-copy").performClick()
        compose.runOnIdle {
            assertEquals("# **Draft ready**\n\n- Check the `time`",
                context.getSystemService(ClipboardManager::class.java)?.primaryClip?.getItemAt(0)?.text?.toString())
        }
        compose.onNodeWithTag("ai-assistant-actions-1").performClick()
        compose.onNodeWithText(context.getString(R.string.ai_chat_request_details)).performClick()
        compose.onNodeWithText(context.getString(R.string.ai_chat_input_tokens, numberFormat.format(1300))).assertIsDisplayed()
        compose.onNodeWithText(context.getString(R.string.settings_close)).performClick()
        composer.performTextInput("Later request")
        send.performSemanticsAction(SemanticsActions.OnClick)
        transcript.performScrollToKey("user-1")
        compose.onNodeWithTag("ai-user-actions-1").performClick()
        compose.onNodeWithText(context.getString(R.string.ai_chat_edit)).performClick()
        composer.assertIsFocused().performTextReplacement("Edited timetable")
        send.performSemanticsAction(SemanticsActions.OnClick)
        waitForTag("ai-preview-close")
        compose.onNodeWithTag("ai-preview-close").performClick()
        compose.onNodeWithText("Later request").assertDoesNotExist()
        compose.onNodeWithTag("ai-assistant-actions-3").performScrollTo().performClick()
        compose.onNodeWithText(context.getString(R.string.ai_chat_regenerate)).performClick()
        waitForTag("ai-preview-close")
        compose.onNodeWithTag("ai-preview-close").performClick()
        compose.onNodeWithTag("ai-chat-review").performScrollTo().performClick()
        compose.onNodeWithTag("ai-chat-preview").performClick()
        compose.onNodeWithTag("ai-preview-grid").assertIsDisplayed()
        val added = context.getString(ScheduleR.string.schedule_import_preview_added)
        val reference = context.getString(ScheduleR.string.schedule_import_preview_context)
        val newCard = compose.onNodeWithTag("schedule-course-draft")
        val existingCard = compose.onNodeWithTag("schedule-course-saved")
        existingCard.assertIsDisplayed().assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, reference))
        newCard.assertIsDisplayed().assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, added))
        compose.onNodeWithTag("schedule-course-count-draft").assertIsDisplayed()
        ScreenshotCapture.save(ScreenshotCapture.take(), File(context.filesDir, "ai-chat-qa/preview.png"))
        val weekButton = compose.onNodeWithTag("ai-preview-week")
        weekButton.assertTextContains(context.getString(R.string.ai_chat_preview_week, 2)).performClick()
        val otherWeek = compose.onNodeWithTag("ai-import-preview-week-3")
        compose.onNodeWithTag("ai-import-preview-week-2").assertIsSelected()
        otherWeek.assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription,
            context.getString(R.string.ai_chat_preview_week_no_import)))
        ScreenshotCapture.save(ScreenshotCapture.take(), File(context.filesDir, "ai-chat-qa/import-preview-weeks.png"))
        otherWeek.performScrollTo().performClick()
        weekButton.assertTextContains(context.getString(R.string.ai_chat_preview_week, 3))
        otherWeek.assertDoesNotExist()
        existingCard.assertIsDisplayed().assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, reference))
        compose.onNodeWithTag("schedule-course-overlap").assertIsDisplayed()
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, reference))
        ScreenshotCapture.save(ScreenshotCapture.take(), File(context.filesDir, "ai-chat-qa/import-preview-other-week.png"))
        weekButton.performClick()
        compose.onNodeWithTag("ai-import-preview-week-2").performScrollTo().performClick()
        weekButton.assertTextContains(context.getString(R.string.ai_chat_preview_week, 2))
        compose.onNodeWithText(context.getString(R.string.ai_chat_preview_new)).performClick()
        existingCard.assertDoesNotExist()
        newCard.performClick()
        compose.onNodeWithText("A203").assertIsDisplayed()
        ScreenshotCapture.save(ScreenshotCapture.take(), File(context.filesDir, "ai-chat-qa/course-detail.png"))
        compose.runOnIdle {
            assertEquals(listOf("**First request**" to emptyList(), "Later request" to listOf("**First request**"),
                "Edited timetable" to emptyList(), "Edited timetable" to emptyList()), requests)
        }
    }

    @Test fun reviewThenRefineAndAppendOnlyTheSelectedCourse() {
        val image = File(context.cacheDir, "ai-import/qa-timetable.jpg")
        image.parentFile?.mkdirs()
        val bitmap = Bitmap.createBitmap(600, 360, Bitmap.Config.ARGB_8888)
        try {
            bitmap.eraseColor(Color.WHITE)
            val canvas = Canvas(bitmap)
            val ink = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(22, 54, 43); textSize = 38f }
            canvas.drawText("Weekly timetable", 24f, 60f, ink)
            ink.textSize = 27f
            listOf("Wednesday  ·  2–3", "Mathematics  ·  A203", "Thursday  ·  4–5", "Physics Lab  ·  B106").forEachIndexed { index, line ->
                canvas.drawText(line, 24f, 125f + index * 55f, ink)
            }
            image.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 90, it) }
        } finally { bitmap.recycle() }
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", image)
        val math = CourseItem("math", "QA Math", weeks = listOf(2), time = CourseTimeSlot(3, 2, 3), aiRecognized = true)
        val other = math.copy(id = "lab", title = "QA Lab")
        val saved = math.copy(id = "saved-qa", title = "Existing class", time = CourseTimeSlot(1, 1, 1))
        val savedCourses = mutableStateOf(listOf(saved))
        val submitted = mutableListOf<CourseItem>()
        val visible = mutableStateOf(true)
        val picker = ChatImagePicker(uri)
        val requests = mutableListOf<Pair<PreparedAiScheduleImage?, Boolean>>()
        try {
            compose.setContent {
                CompositionLocalProvider(LocalActivityResultRegistryOwner provides picker) {
                    if (visible.value) ClassScheduleTheme(ThemeMode.Light) {
                        AiScheduleConversationScreen(AiImportConfig("https://example.org", "fixture", "vision"),
                            AiScheduleImportClient(), "Term starts September 1.",
                            timetables = exampleTimetables(manual = { savedCourses.value }) { content, courses ->
                                assertEquals(active, content.term)
                                submitted += courses
                                savedCourses.value += courses
                                courses.size
                            },
                            onOpenSettings = { error("Already configured") }, onDismiss = { visible.value = false },
                            previewContext = com.x500x.cursimple.app.ai.AiSchedulePreviewContext(manualCourses = savedCourses.value),
                            recognize = { attached, _, previous, prompt, _, isNewImage ->
                                requests += attached to isNewImage
                                when {
                                    previous.isEmpty() -> AiScheduleTurn(prompt, "Send a screenshot when ready.", emptyList(), false)
                                    isNewImage -> AiScheduleTurn(prompt, "I found two classes. You can review them or ask me to keep only Wednesday.", listOf(math, other))
                                    else -> AiScheduleTurn(prompt, "Revised draft", listOf(math))
                                }
                            },
                        )
                    }
                }
            }
            compose.onNodeWithTag("ai-schedule-prompt").assertIsEnabled().performTextInput("How do I import a timetable?")
            compose.onNodeWithTag("ai-schedule-send").assertIsEnabled().performSemanticsAction(SemanticsActions.OnClick)
            compose.onNodeWithText("Send a screenshot when ready.").assertIsDisplayed()
            compose.onNodeWithTag("ai-chat-attach").performClick()
            compose.onNodeWithText(context.getString(R.string.ai_chat_gallery)).performClick()
            compose.waitUntil(8_000) { picker.opened && compose.onAllNodes(androidx.compose.ui.test.hasTestTag("ai-chat-attachment-preview")).fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithTag("ai-schedule-send").assertIsDisplayed().assertIsEnabled()
                .performSemanticsAction(SemanticsActions.OnClick)
            waitForTag("ai-preview-close")
            compose.onNodeWithTag("ai-preview-close").performClick()
            compose.onNodeWithTag("ai-chat-review").assertIsDisplayed()
            ScreenshotCapture.save(ScreenshotCapture.take(), File(context.filesDir, "ai-chat-qa/conversation.png"))
            compose.onNodeWithTag("ai-schedule-prompt").performTextInput("Wednesday only")
            compose.onNodeWithTag("ai-schedule-send").assertIsEnabled().performSemanticsAction(SemanticsActions.OnClick)
            compose.waitUntil(8_000) { compose.onAllNodesWithText("Revised draft").fetchSemanticsNodes().isNotEmpty() }
            waitForTag("ai-preview-select")
            compose.onNodeWithTag("ai-preview-select").performClick()
            compose.onNode(hasText("QA Math") and hasClickAction()).performClick()
            compose.onNodeWithTag("ai-chat-preview").assertIsNotEnabled()
            compose.onNode(hasText("QA Math") and hasClickAction()).performClick()
            compose.onNodeWithTag("ai-chat-preview").performClick()
            waitForTag("ai-preview-confirm")
            compose.onNodeWithTag("ai-preview-confirm").performClick()
            compose.runOnIdle { assertTrue(submitted.isEmpty()) }
            compose.onNodeWithTag("ai-import-save").performClick()
            compose.runOnIdle {
                assertEquals(listOf(math), submitted)
                assertEquals(null to false, requests[0])
                assertTrue(requests[1].second && requests[1].first != null)
                assertTrue(!requests[2].second && requests[1].first === requests[2].first)
            }
            compose.onNodeWithTag("ai-chat-preview-added").performClick()
            compose.onNodeWithTag("ai-preview-week").assertTextContains(context.getString(R.string.ai_chat_preview_week, 2))
            compose.onNodeWithTag("schedule-course-math").assertIsDisplayed()
                .assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription,
                    context.getString(ScheduleR.string.schedule_import_preview_added)))
            compose.onNodeWithTag("schedule-course-saved-qa").assertIsDisplayed()
                .assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription,
                    context.getString(ScheduleR.string.schedule_import_preview_context)))
            ScreenshotCapture.save(ScreenshotCapture.take(), File(context.filesDir, "ai-chat-qa/import-preview-after-append.png"))
        } finally {
            image.delete()
        }
    }

    @Test fun stopAndFailedResponsesKeepTheDraftAvailableForRetry() {
        val firstRequest = CompletableDeferred<Unit>()
        var requests = 0
        compose.setContent {
            ComposerTestLocale {
                ClassScheduleTheme(ThemeMode.Dark, com.x500x.cursimple.core.data.ThemeAccent.Purple) {
                    AiScheduleConversationScreen(
                        AiImportConfig("https://example.org", "fixture", "vision"), AiScheduleImportClient(), "",
                        onOpenSettings = {}, onDismiss = {},
                        recognize = { _, _, _, prompt, _, _ ->
                            when (++requests) {
                                1 -> firstRequest.await()
                                2 -> error("QA response failure")
                            }
                            AiScheduleTurn(prompt, "- 这条消息还没有给出上课日期。", emptyList(), false)
                        },
                    )
                }
            }
        }
        val input = compose.onNodeWithTag("ai-schedule-prompt")
        val send = compose.onNodeWithTag("ai-schedule-send")
        val prompt = "这门课是哪天上？"
        input.performTextInput(prompt)
        send.performSemanticsAction(SemanticsActions.OnClick)
        compose.onNodeWithTag("ai-chat-waiting").assertIsDisplayed()
        send.assertDoesNotExist()
        ScreenshotCapture.save(ScreenshotCapture.take(), File(context.filesDir, "ai-chat-qa/composer-running.png"))
        compose.onNodeWithTag("ai-chat-stop").performClick()
        compose.onNodeWithText(composerContext.getString(R.string.ai_chat_request_stopped), substring = true).assertIsDisplayed()
        input.assertTextContains(prompt)
        send.performSemanticsAction(SemanticsActions.OnClick)
        compose.onNodeWithText(composerContext.getString(R.string.ai_chat_failed)).assertIsDisplayed()
        compose.onNode(
            hasAnyAncestor(hasTestTag("ai-chat-request-summary")) and
                hasText(composerContext.getString(R.string.ai_chat_request_failed), substring = true),
        ).assertIsDisplayed()
        ScreenshotCapture.save(ScreenshotCapture.take(), File(context.filesDir, "ai-chat-qa/composer-error.png"))
        input.assertTextContains(prompt)
        send.performSemanticsAction(SemanticsActions.OnClick)
        compose.onNodeWithText("这条消息还没有给出上课日期。").assertIsDisplayed()
        compose.onNodeWithText("•").assertDoesNotExist()
    }

    @Test fun composerKeepsModelAndActionsTogetherDuringMultilineEditing() {
        compose.setContent {
            ComposerTestLocale {
                ClassScheduleTheme(ThemeMode.Light) {
                    AiScheduleConversationScreen(
                        AiImportConfig("https://example.org", "fixture", "vision-example"), AiScheduleImportClient(), "",
                        onOpenSettings = {}, onDismiss = {},
                        recognize = { _, _, _, prompt, _, _ ->
                            AiScheduleTurn(prompt, "• 已找到这张表的上课时间。\n\n**周三**有一门课。", emptyList(),
                                updatesDraft = false, usage = AiTokenUsage(570, 74, 644))
                        },
                    )
                }
            }
        }
        compose.onNodeWithText(composerContext.getString(R.string.screen_ai_assistant)).assertIsDisplayed()
        compose.onNodeWithTag("ai-chat-composer").assertIsDisplayed()
        compose.onNodeWithTag("ai-chat-channel-model").assertIsDisplayed()
        val field = compose.onNodeWithTag("ai-schedule-prompt")
        val send = compose.onNodeWithTag("ai-schedule-send")
        field.performClick().assertIsFocused()
        field.performTextInput("先查周三的课。\n保留上课时间和教室。\n如果同一节有两门课，先问我。")
        send.assertIsDisplayed()
        compose.onNodeWithTag("ai-chat-attach").assertIsDisplayed()
        val controls = listOf("ai-chat-composer", "ai-schedule-prompt", "ai-chat-channel-model", "ai-schedule-send", "ai-chat-attach")
        val nodes = compose.onAllNodes(controls.map(::hasTestTag).reduce { left, right -> left or right }).fetchSemanticsNodes()
        val bounds = compose.runOnIdle { nodes.associate { it.config[SemanticsProperties.TestTag] to it.boundsInRoot } }
        val cardBounds = bounds.getValue("ai-chat-composer")
        val fieldBounds = bounds.getValue("ai-schedule-prompt")
        val modelBounds = bounds.getValue("ai-chat-channel-model")
        val actionBounds = bounds.getValue("ai-schedule-send")
        assertTrue(bounds.toString(), fieldBounds.top >= cardBounds.top && modelBounds.top >= fieldBounds.bottom)
        assertTrue(bounds.toString(), bounds.getValue("ai-chat-attach").right < modelBounds.left && modelBounds.right < actionBounds.left)
        assertEquals(actionBounds.center.y, modelBounds.center.y, 2f)
        assertTrue(bounds.toString(), actionBounds.top >= fieldBounds.bottom && actionBounds.bottom <= cardBounds.bottom)
        assertTrue(bounds.toString(), bounds.getValue("ai-chat-attach").right < actionBounds.left)
        val targetPx = 48f * composerContext.resources.displayMetrics.density
        for (tag in listOf("ai-chat-attach", "ai-schedule-send", "ai-chat-channel-model")) {
            val touch = compose.onNodeWithTag(tag).fetchSemanticsNode().touchBoundsInRoot
            assertTrue("$tag has touch bounds $touch", touch.width >= targetPx - 1 && touch.height >= targetPx - 1)
        }
        ScreenshotCapture.save(ScreenshotCapture.take(), File(context.filesDir, "ai-chat-qa/composer-typing.png"))
        send.performSemanticsAction(SemanticsActions.OnClick)
        field.assertIsNotFocused()
        compose.onNodeWithText("已找到这张表的上课时间。").assertIsDisplayed()
        compose.onNodeWithText("• 已找到这张表的上课时间。").assertDoesNotExist()
        compose.onNodeWithTag("ai-chat-privacy").assertDoesNotExist()
        ScreenshotCapture.save(ScreenshotCapture.take(), File(context.filesDir, "ai-chat-qa/composer-answer.png"))
    }

    private class ChatImagePicker(private vararg val images: Uri, private val documents: List<Uri> = emptyList()) : ActivityResultRegistryOwner {
        var opened = false
            private set
        override val activityResultRegistry = object : ActivityResultRegistry() {
            override fun <I, O> onLaunch(
                requestCode: Int, contract: ActivityResultContract<I, O>, input: I, options: ActivityOptionsCompat?,
            ) {
                opened = true
                val result = when (contract) {
                    is androidx.activity.result.contract.ActivityResultContracts.PickMultipleVisualMedia -> images.toList()
                    is androidx.activity.result.contract.ActivityResultContracts.OpenMultipleDocuments -> documents
                    else -> error("Expected multiple selection")
                }
                dispatchResult(requestCode, result)
            }
        }
    }

    @Test fun newTimetableAndSelectedCoursesReachTheirOwnStores() = runBlocking {
        val container = (context.applicationContext as ClassScheduleApplication).appContainer
        val terms = container.termProfileRepository
        container.bootstrapJob.join()
        val tools = container.scheduleMcpTools
        val previous = terms.activeTermId()
        val existing = container.scheduleRepository.scheduleFlow.first()
        val originalDate = container.userPreferencesRepository.preferencesFlow.first().termStartDate
        val course = CourseItem("qa-ai-${UUID.randomUUID()}", "QA Math", weeks = listOf(2),
            time = CourseTimeSlot(3, 2, 3), aiRecognized = true)
        val start = LocalDate.of(2026, 9, 1)
        val reference = terms.createTerm("Reference ${UUID.randomUUID()}", start.toString())
        var created: String? = null
        try {
            tools.createReviewedTerm("QA AI timetable", tools.timetable(reference.id), recognizedTerm(listOf(course), "AI"))
            val id = terms.activeTermId().also { created = it }
            assertTrue(id != previous)
            assertEquals(start, container.userPreferencesRepository.preferencesFlow.first().termStartDate)
            assertEquals(start.toString(), terms.termsFlow.first().first { it.id == id }.termStartDate)
            val saved = container.scheduleRepository.scheduleFlow.first()!!
            assertEquals(id, saved.termId)
            assertEquals(listOf(course), saved.dailySchedules.single().courses)
            val extra = course.copy(id = "qa-extra", title = "QA Extra")
            assertEquals(1, tools.appendReviewedCourses(tools.timetable(id), listOf(extra)))
            assertEquals(0, tools.appendReviewedCourses(tools.timetable(id), listOf(extra)))
            assertEquals(listOf(extra), container.manualCourseRepository.manualCoursesFlow.first())
            terms.setActiveTerm(previous)
            assertEquals(existing, container.scheduleRepository.scheduleFlow.first())
        } finally {
            terms.deleteTerm(reference.id)
            created?.let { id ->
                terms.setActiveTerm(id)
                container.manualCourseRepository.replaceAll(emptyList())
                container.scheduleRepository.clearSchedule()
                terms.setActiveTerm(previous)
                terms.deleteTerm(id)
                container.userPreferencesRepository.setTermStartDate(originalDate)
                container.applyActiveTermTimingProfile()
                container.refreshScheduleMcpOutputs()
            }
        }
    }

    @Test fun diagnosticsExportIncludesAppEventsAndRedactsCredentials() = runBlocking {
        val marker = "qa.diagnostics.${UUID.randomUUID()}"
        val credential = "fixture-${UUID.randomUUID()}"
        AppDiagnosticsLogger.warn(marker, mapOf("apiKey" to credential))
        val share = checkNotNull(LogExporter.exportRecentLogs(context))
        val uri = checkNotNull(share.clipData).getItemAt(0).uri
        try {
            val text = checkNotNull(context.contentResolver.openInputStream(uri)).bufferedReader().use { it.readText() }
            assertTrue(text.contains("# App diagnostics"))
            assertTrue(text.contains(marker))
            assertTrue(text.contains("# Logcat"))
            assertTrue(credential !in text)
        } finally {
            context.contentResolver.delete(uri, null, null)
        }
        Unit
    }
}
