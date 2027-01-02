package com.x500x.cursimple.app.ai

import com.x500x.cursimple.R
import com.x500x.cursimple.app.TermProfileUiState
import com.x500x.cursimple.app.mcp.McpToolFailure
import com.x500x.cursimple.app.mcp.scheduleMcpToolsByName
import com.x500x.cursimple.core.data.term.TermProfile
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import java.time.LocalDate
import org.junit.Assert.*
import org.junit.Test
import kotlinx.coroutines.runBlocking
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer

class AiScheduleConversationTest {
    private val example = """{"reply":"Wednesday draft","courses":[{"id":"untrusted-id","title":"Math","weeks":[2],"time":{"dayOfWeek":3,"startNode":2,"endNode":3}}]}"""

    @Test fun `batch requests send one source with position and use the complete import schema`() = runBlocking {
        for (route in listOf("responses", "chat/completions")) {
            val prompt = "这两张课表请分别识别"
            var calls = 0
            val client = AiScheduleImportClient(errorClient { _, body ->
                calls++
                assertTrue("attachment $calls of 2" in body)
                assertTrue("image-$calls" in body && "image-${3 - calls}" !in body)
                assertTrue("complete unsaved draft" in body)
                assertTrue("tools" !in Json.parseToJsonElement(body).jsonObject)
                assertTrue("old response" !in body)
                200 to """{"output_text":${JsonPrimitive(example)}}"""
            })
            val config = AiImportConfig("https://example.org/v1/$route", "key", "model")
            val previous = AiScheduleTurn("Image", "old response", emptyList(), false, sourceKey = "other-image")
            for (index in 1..2) {
                val turn = client.recognizeStreaming(PreparedAiScheduleImage("image-$index"), config,
                    listOf(previous).filter(AiScheduleTurn::isOrdinaryMessage), prompt, "", true,
                    position = AiAttachmentPosition("group", index, 2)) {}
                assertEquals("Math", turn.courses.single().title)
            }
            assertEquals(2, calls)
        }
    }

    @Test fun `conversation retains normal turns across tool boundaries and keeps private data out`() = runBlocking {
        val turns = List(16) { AiScheduleTurn("Remember $it", "Answer $it", emptyList(), false) } +
            AiScheduleTurn("read notes", "secret", emptyList(), false, mcpCalls = listOf("get_memo")) +
            AiScheduleTurn("查课", "Wednesday A203", emptyList(), false, mcpCalls = listOf("get_schedule"))
        for (route in listOf("responses", "chat/completions")) {
            val client = AiScheduleImportClient(errorClient { _, body ->
                assertTrue("Remember 0" in body && "Answer 15" in body && "Wednesday A203" in body)
                assertFalse("secret" in body || "read notes" in body || "tools" in Json.parseToJsonElement(body).jsonObject)
                200 to """{"output_text":"Understood"}"""
            })
            val config = AiImportConfig("https://example.org/v1/$route", "key", "model")
            client.recognizeStreaming(null, config, turns, "把刚才的结果做成表格", "", false) {}
        }
        val large = List(80) { AiScheduleTurn("Question $it", "a".repeat(4000), emptyList(), false) }
        val history = large.withinChatBudget(false)
        assertTrue(history.size in 1..6)
        assertEquals(large.takeLast(history.size), history)
    }

    @Test fun `old draft shares the turn and text budgets with newest complete pairs`() {
        val old = parseAiScheduleTurn("superseded", example)
        val draft = old.copy(prompt = "current", reply = "d".repeat(5_000))
        val recent = List(70) { AiScheduleTurn("Question $it", "answer", emptyList(), false) }
        val turns = listOf(old, draft) + recent
        val intent = AiChatIntent(aiImportTools)
        val kept = turns.chatContext("继续修改", intent, newAttachment = false, freshRead = false)
        assertEquals(listOf(draft) + recent.takeLast(39), kept)
        val verbose = recent.map { it.copy(reply = "x".repeat(4_000)) }
        val limited = (listOf(old, draft) + verbose).chatContext("继续修改", intent, false, false)
        assertEquals(listOf(draft) + verbose.takeLast(4), limited)
        assertEquals(recent.takeLast(40), recent.chatContext("continue", AiChatIntent(), false, false))
    }

    @Test fun `private lookups and failed attachments prevent fallback to unrelated older results`() {
        val ordinary = AiScheduleTurn("question", "answer", emptyList(), false)
        val schedule = ordinary.copy(reply = "stale", mcpCalls = listOf("get_schedule"))
        val previousFile = ordinary.copy(reply = "first-file", sourceKey = "first")
        val privateRead = ordinary.copy(reply = "do not send", mcpCalls = listOf("get_memo"))
        val failure = ordinary.copy(reply = "error", sourceKey = "second", attachmentFailed = true)
        val history = listOf(ordinary, schedule, previousFile, privateRead, failure)
        assertEquals(listOf(ordinary), history.chatContext("continue", AiChatIntent(), false, false))
        assertEquals(listOf(ordinary), listOf(ordinary, schedule).chatContext("continue", AiChatIntent(), false, true))
    }

    @Test fun `course and period follow ups retain the original scope without enabling writes`() = runBlocking {
        val today = LocalDate.of(2026, 12, 14)
        val previous = AiScheduleTurn("明天第3节是什么课", "Math", emptyList(), false, mcpCalls = listOf("get_schedule"),
            lookup = AiCourseLookup(periods = 3..3), queryDate = "2026-12-15")
        val restored = Json.decodeFromString<AiScheduleTurn>(Json.encodeToString(AiScheduleTurn.serializer(), previous))
        assertEquals(previous, restored)
        for ((prompt, expected) in listOf(
            "老师呢" to (3..3),
            "那第4节呢" to (4..4),
            "那第3-4节呢" to (3..4),
            "what about periods 5-6?" to (5..6),
            "在哪上课？" to (3..3),
            "where is it?" to (3..3),
        )) {
            val intent = aiChatIntent(prompt, listOf(restored), false)
            assertEquals(expected, intent.courseLookup?.periods)
            val period = expected.first
            assertTrue(intent.tools.none { aiInternalTools[it]?.write == true })
            val data = intent.readScheduleSource(prompt, today.plusDays(1), "") { name, args ->
                assertEquals("get_schedule", name)
                assertEquals("2026-12-15", args["date"]?.jsonPrimitive?.content)
                Json.parseToJsonElement("""{"days":[{"date":"2026-12-15","courses":[{"title":"Class $period","startNode":$period,"endNode":$period}]}]}""").jsonObject
            }
            assertTrue("Class $period" in data!!.context)
        }
        val course = previous.copy(lookup = AiCourseLookup("Physics", timetableName = "Spring"), queryDate = null)
        assertEquals(course.lookup, aiChatIntent("教室呢", listOf(course), false).courseLookup)
        assertEquals("2026-12-21", requestedAiScheduleRange("那下周呢", today)?.start.toString())
        assertEquals("2026-12-16", requestedAiScheduleRange("那周三呢", today)?.start.toString())
        assertTrue(aiChatIntent("不要查了", listOf(previous), false).tools.isEmpty())
    }

    @Test fun `attachment follow up only revisits the addressed file and excludes sibling drafts`() = runBlocking {
        val first = parseAiScheduleTurn("导入课表", example).copy(id = 1, arrivedWithImage = true, sourceKey = "first",
            batch = AiAttachmentPosition("test", 1, 2))
        val second = first.copy(id = 2, sourceKey = "second", reply = "unrelated", batch = AiAttachmentPosition("test", 2, 2))
        val turns = listOf(first, second)
        assertEquals(first, turns.attachmentAt("第一张".attachmentOrdinal()!!))
        assertEquals(second, turns.attachmentAt("第二張".attachmentOrdinal()!!))
        assertNull(turns.attachmentAt(3))
        assertEquals(2, "image 2".attachmentOrdinal())
        val client = AiScheduleImportClient(errorClient { _, body ->
            assertTrue("first-image" in body && "Wednesday draft" in body)
            assertFalse("unrelated" in body || "second-image" in body || "tools" in Json.parseToJsonElement(body).jsonObject)
            200 to """{"output_text":"A203"}"""
        })
        val reply = client.recognizeStreaming(PreparedAiScheduleImage("first-image"), AiImportConfig("https://example.org", "key", "model"),
            turns.forAttachment("first"), "第一张在哪上课？", "", false, position = first.batch) {}
        assertEquals("A203", reply.reply)
        assertFalse(reply.updatesDraft)
    }

    @Test fun `short messages go to the selected model without private data or tools`() = runBlocking {
        val query = AiScheduleTurn("整理课表", "A203", emptyList(), false, mcpCalls = listOf("get_schedule"))
        val draft = parseAiScheduleTurn("导入", example).copy(sourceKey = "old")
        val local = AiScheduleTurn("a", "old-local-answer", emptyList(), false, localSchedule = true)
        val settings = AiScheduleTurn("查看设置", "old-settings", emptyList(), false, settings = listOf(AiSetting.ThemeMode))
        for ((route, key) in listOf("responses" to "input", "chat/completions" to "messages")) {
            var requests = 0
            val client = AiScheduleImportClient(errorClient { path, body ->
                requests++
                val payload = Json.parseToJsonElement(body).jsonObject
                assertEquals("/v1/$route", path)
                assertEquals("selected", payload.getValue("model").jsonPrimitive.content)
                assertEquals(JsonPrimitive(true), payload["stream"])
                assertTrue("zh-CN" in body && "tools" !in payload)
                assertTrue(listOf("A203", "Math", "old-attachment", "term-private", "old-local-answer", "old-settings")
                    .none { it in body })
                val messages = payload.getValue(key).jsonArray
                assertEquals(2, messages.size)
                val prompt = messages.last().jsonObject.getValue("content").jsonPrimitive.content
                val reply = "response $requests to $prompt"
                val answer = if (route == "responses") """"output_text":"$reply""""
                    else """"choices":[{"message":{"content":"$reply"}}]"""
                200 to """{$answer,"usage":{"total_tokens":42}}"""
            })
            val config = AiImportConfig("https://example.org/v1/$route", "key", "selected")
            for (prior in listOf(emptyList(), listOf(query), listOf(draft), listOf(local), listOf(settings))) {
                for (prompt in listOf("hhh", "jj", "A", "a", "嗯", "？", "123", "测试", "查一下")) {
                    val expected = "response ${requests + 1} to $prompt"
                    val result = client.recognizeStreaming(PreparedAiScheduleImage("old-attachment"), config, prior,
                        prompt, "term-private", false, mcpToolExecutor = { _, _ -> error("Unexpected query") },
                        replyLanguage = "zh-CN") {}
                    assertEquals(expected, result.reply)
                    assertEquals(42L, result.usage?.total)
                    assertFalse(result.updatesDraft || result.localSchedule)
                    assertTrue(result.mcpCalls.isEmpty())
                    assertEquals(prior.currentAiDraft(), (prior + result).currentAiDraft())
                }
            }
        }
    }

    @Test fun `missing configuration and service failures do not produce a chat reply`() = runBlocking {
        var requests = 0
        val client = AiScheduleImportClient(errorClient { _, _ ->
            requests++
            503 to """{"error":{"message":"Unavailable"}}"""
        })
        suspend fun attempt(config: AiImportConfig) = runCatching {
            client.recognizeStreaming(null, config, emptyList(), "hhh", "", false) {}
        }.exceptionOrNull()
        val missing = attempt(AiImportConfig("", "", ""))
        assertEquals(R.string.ai_error_config_incomplete, (missing as AiImportException).messageRes)
        assertEquals(0, requests)
        val failure = attempt(AiImportConfig("https://example.org/v1/responses", "key", "selected"))
        assertEquals(503, (failure as AiUpstreamException).status)
        assertEquals(1, requests)
    }

    @Test fun `choice answers continue their own import without granting access to stored timetables`() = runBlocking {
        val question = AiScheduleTurn("导入图片", "", emptyList(), false, sourceKey = "attachment",
            question = AiScheduleQuestion("哪个班？", listOf("A", "B"), false))
        val client = AiScheduleImportClient(errorClient { _, body ->
            assertTrue("哪个班？" in body && "timetable-attachment" in body)
            assertFalse("get_schedule" in body || "list_terms" in body || "show_settings" in body)
            200 to """{"output_text":${JsonPrimitive(example)}}"""
        })
        val result = client.recognizeStreaming(PreparedAiScheduleImage("timetable-attachment"),
            AiImportConfig("https://example.org/v1/responses", "key", "model"), listOf(question), "A", "", false,
            mcpToolExecutor = { _, _ -> error("Unexpected read") }) {}
        assertEquals("Math", result.courses.single().title)
        assertEquals(aiImportTools, aiChatIntent("a", emptyList(), newAttachment = true).tools)
        assertEquals(aiImportTools, aiChatIntent("哪个班？\n我的选择：\n查询课表", listOf(question), false).tools)
    }

    @Test fun `text only course details survive successive short answers without querying the device`() = runBlocking {
        val config = AiImportConfig("https://example.org/v1/responses", "key", "test")
        val turns = mutableListOf<AiScheduleTurn>()
        val client = AiScheduleImportClient(errorClient { _, body ->
            assertFalse("get_schedule" in body || "list_terms" in body)
            val reply = when (turns.size) {
                0 -> """{"question":{"text":"课程叫什么？"},"courses":[]}"""
                1 -> """{"question":{"text":"从第几节开始？"},"courses":[]}"""
                else -> example.replace("Math", "A")
            }
            200 to """{"output_text":${JsonPrimitive(reply)}}"""
        })
        for (text in listOf("添加一门课", "A", "2")) {
            turns += client.recognizeStreaming(null, config, turns, text, "", false,
                mcpToolExecutor = { _, _ -> error("Unexpected query") }) {}
        }
        assertEquals("A", turns.last().courses.single().title)
        assertTrue(aiChatIntent("a", turns, false).tools.isEmpty())
        val unrelated = AiScheduleTurn("你好", "", emptyList(), false,
            question = AiScheduleQuestion("想聊什么？", listOf("A", "B"), false))
        assertTrue(aiChatIntent("A", turns + unrelated, false).tools.isEmpty())
    }

    @Test fun `mixed tool batches and later rounds cannot expand the scope of a schedule request`() = runBlocking {
        val calls = mutableListOf<String>()
        val settings = """{"type":"function_call","call_id":"prefs","name":"get_settings","arguments":{"topic":"ThemeMode"}}"""
        val schedule = """{"type":"function_call","call_id":"today","name":"get_schedule","arguments":{}}"""
        val client = AiScheduleImportClient(errorClient { _, body ->
            if ("function_call_output" in body) {
                assertTrue("not requested" in body)
                200 to """{"output":[$settings]}"""
            } else 200 to """{"output":[$settings,$schedule]}"""
        })
        val failure = runCatching {
            client.recognizeStreaming(null, AiImportConfig("https://example.org/v1/responses", "key", "test"),
                emptyList(), "查看课程的教室", "", false, mcpToolExecutor = { name, _ ->
                    calls += name
                    JsonObject(emptyMap())
                }) { assertFalse("get_settings" in it.mcpCalls) }
        }.exceptionOrNull()
        assertEquals(listOf("get_schedule"), calls)
        assertEquals(R.string.ai_chat_tool_blocked, (failure as AiImportException).messageRes)
    }

    @Test fun `chat explanations refusals and reports do not authorize actions`() {
        for (prompt in listOf("hello", "你好", "课表", "我的课表很好看", "我刚看过课表", "我已经修改了课程",
            "不用帮我查课表", "我没让你查询课表", "请不要打开通知权限", "别打开设置", "我不想查询课表",
            "请解释如何整理课表", "为什么查询课表", "如何导入课表", "我只是在测试查询课表",
            "How do I delete a course?", "Don't show my schedule", "I looked at my schedule", "我喜欢深色模式",
            "我刚打开了课程设置", "今天有课", "课程设置很方便", "能举例说明怎么查课表吗")) {
            assertEquals(prompt, emptySet<String>(), aiChatIntent(prompt, emptyList(), false).tools)
        }
    }

    @Test fun `direct requests get only relevant tools and simple follow ups stay scoped`() {
        fun tools(prompt: String) = aiChatIntent(prompt, emptyList(), false).tools
        for (prompt in listOf("帮我整理本周课表", "查看下週課表", "看本周课表", "明天有什么课", "我明天有課嗎？",
            "检查课程时间冲突", "What classes do I have tomorrow?", "Organize this week’s timetable")) {
            assertTrue(prompt, "get_schedule" in tools(prompt))
            assertTrue(prompt, tools(prompt).all { it in setOf("list_terms", "get_schedule", "list_courses") })
        }
        assertEquals(setOf("list_terms"), tools("查询上学期"))
        assertEquals(setOf("list_terms"), tools("查看所有课表"))
        for (prompt in listOf("修改开学日期", "查看设置", "幫我切換成深色模式", "Help with notifications")) {
            assertEquals(prompt, aiSettingsTools.keys, tools(prompt))
        }
        for (prompt in listOf("导入这张表", "识别这张课表", "幫我辨識課表", "提取截图里的课程", "Add course")) {
            assertEquals(prompt, aiImportTools, tools(prompt))
        }
        assertTrue("list_memos" in tools("List my notes"))
        assertTrue("remove_course" in tools("删除这门课"))
        assertTrue("get_schedule" !in tools("查看我的备忘录"))
        val last = AiScheduleTurn("今天有什么课", "today", emptyList(), false, mcpCalls = listOf("get_schedule"))
        assertEquals(setOf("get_schedule"), aiChatIntent("那明天呢？", listOf(last), false).tools)
        assertTrue(tools("那明天呢？").isEmpty())
    }

    @Test fun `providers cannot call unrequested tools through either protocol or reuse earlier private context`() = runBlocking {
        val previous = parseAiScheduleTurn("Read", example).copy(sourceKey = "old")
        for (responses in listOf(true, false)) for (prompt in listOf("你好呀", "查看课程的教室", "Show settings")) {
            val tool = if (prompt == "查看课程的教室") "get_settings" else "get_schedule"
            var requests = 0
            val client = AiScheduleImportClient(errorClient { _, body ->
                requests++
                val payload = Json.parseToJsonElement(body).jsonObject
                val names = payload["tools"]?.jsonArray.orEmpty().map {
                    (if (responses) it else it.jsonObject.getValue("function")).jsonObject.getValue("name").jsonPrimitive.content
                }.toSet()
                assertEquals(aiChatIntent(prompt, listOf(previous), false).tools, names)
                assertFalse(tool in names)
                assertFalse("old-attachment" in body || "Math" in body)
                if (prompt != "查看课程的教室") assertFalse("term-private" in body)
                if (prompt == "你好呀") assertFalse("tools" in payload)
                val call = """"name":"$tool","arguments":"{}""""
                200 to if (responses) """{"output":[{"type":"function_call","call_id":"x",$call}]}"""
                else """{"choices":[{"message":{"tool_calls":[{"id":"x","function":{$call}}]}}]}"""
            })
            val route = if (responses) "responses" else "chat/completions"
            val failure = runCatching {
                client.recognizeStreaming(PreparedAiScheduleImage("old-attachment"),
                    AiImportConfig("https://example.org/v1/$route", "fixture", "test"), listOf(previous), prompt,
                    "term-private", false, mcpToolExecutor = { _, _ -> error("Unrequested tool") }) {
                    assertTrue(it.mcpCalls.isEmpty())
                }
            }.exceptionOrNull()
            assertEquals(1, requests)
            assertEquals(R.string.ai_chat_tool_blocked, (failure as AiImportException).messageRes)
        }
    }

    @Test fun `decorative separators are removed without changing code names and decimals`() {
        val text = "周一 · **第一节** • A101，3.14，艾米·李，`a · b`\n\n```\nx · y\n```"
        assertEquals("周一   **第一节**   A101，3.14，艾米·李，`a · b`\n\n```\nx · y\n```", text.withoutAiDividers())
    }

    @Test fun `local settings shortcuts match a specific destination without taking over normal questions`() {
        assertEquals(AiSetting.Permissions, localAiSetting("帮我打开通知权限"))
        assertEquals(AiSetting.ThemeMode, localAiSetting("幫我切換成深色模式"))
        assertEquals(AiSetting.WidgetBackground, localAiSetting("Change widget background"))
        assertEquals(AiSetting.ClassNotice, localAiSetting("打开上课通知"))
        assertEquals(AiSetting.EventReminder, localAiSetting("设置事务提醒"))
        assertEquals(AiSetting.ImportExport, localAiSetting("打开导入导出"))
        assertEquals(AiSetting.Layout, localAiSetting("设置周六显示"))
        assertEquals(AiSetting.Sidebar, localAiSetting("打开导航布局"))
        assertEquals(AiSetting.Sidebar, localAiSetting("開啟導覽版面"))
        assertEquals(AiSetting.Sidebar, localAiSetting("Open navigation layout"))
        assertNull(localAiSetting("设置周六第1节的高数"))
        assertNull(localAiSetting("给数学设置上课提醒"))
        assertNull(localAiSetting("幫我設定週六 08:30 上課提醒"))
        assertNull(localAiSetting("Set a class reminder for algebra"))
        assertNull(localAiSetting("不要打开相机权限"))
        assertNull(localAiSetting("帮我整理课表"))
        assertNull(localAiSetting("打开上课通知，然后查看周末课程"))
        assertTrue(AiSetting.entries.none { it.page?.name?.startsWith("Dev") == true })
        assertTrue(aiSettingsTools.keys.none { it in scheduleMcpToolsByName })
        assertTrue(aiInternalTools.keys.containsAll(listOf("show_settings", "get_settings", "copy_term", "activate_term",
            "merge_terms", "update_term", "restore_course", "remove_event", "set_attendance")))
        assertTrue(listOf("get_memo_attachment", "import_schedule_code", "remove_term", "grant_permission").none { it in aiInternalTools })
        assertFalse("removeAttachments" in aiInternalTools.getValue("update_memo").fields)
        assertTrue("removeAttachments" in scheduleMcpToolsByName.getValue("update_memo").fields)
        assertTrue(aiInternalTools.all { (name, definition) ->
            definition.write == (scheduleMcpToolsByName[name]?.write ?: false)
        })
    }

    @Test fun `weekly schedule and edit receipts omit private notes while explicit reads require permission`() {
        val empty = JsonObject(emptyMap())
        val schedule = Json.parseToJsonElement("""{"days":[{"events":[{"title":"Lab","note":"private"}]}]}""").jsonObject
        val change = Json.parseToJsonElement("""{"item":{"title":"Lab","note":"private"}}""").jsonObject
        val memo = Json.parseToJsonElement("""{"created":true,"memo":{"id":"123","body":"private"}}""").jsonObject
        assertTrue(listOf("list_events", "list_memos", "get_memo", "list_course_notes", "list_attendance", "get_term_stats")
            .all { it in aiPrivateReads })
        listOf("get_schedule" to schedule, "update_event" to change, "add_event" to change, "add_memo" to memo).forEach { (name, payload) ->
            val response = aiToolResult(name, empty, payload).toString()
            assertFalse("private" in response)
            assertTrue(if (name == "add_memo") "123" in response else "Lab" in response)
            assertTrue("private" in payload.toString())
        }
    }

    @Test fun `preview never dispatches other tools and asks about missing periods without losing exact times`() = runBlocking {
        val deletion = """{"type":"function_call","call_id":"delete","name":"remove_course","arguments":{"id":"sample"}}"""
        val exact = """{"title":"Lab","dayOfWeek":4,"startTime":"14:10","endTime":"15:20","weekLocations":{"3":"East"}}"""
        val missing = """{"title":"Seminar","dayOfWeek":1}"""
        var calls = 0
        for (incomplete in listOf(false, true)) {
            val rows = if (incomplete) "$exact,$missing" else exact
            val client = AiScheduleImportClient(errorClient { _, _ ->
                200 to """{"output":[$deletion,{"type":"function_call","call_id":"import","name":"add_courses","arguments":{"courses":[$rows]}}]}"""
            })
            val turn = client.recognizeStreaming(null, AiImportConfig("https://example.org/v1/responses", "key", "model"),
                emptyList(), "Import", "", false, mcpToolExecutor = { _, _ -> calls++; JsonObject(emptyMap()) },
                clarificationText = { failure ->
                    assertEquals(R.string.ai_error_missing_start_node, failure.messageRes)
                    "When is ${failure.formatArgs.single()}?"
                }) {}
            assertEquals(listOf("add_courses"), turn.mcpCalls)
            if (incomplete) {
                assertEquals("When is Seminar?", turn.question?.text)
                assertFalse(turn.updatesDraft)
                assertTrue(turn.courses.isEmpty())
            } else {
                val course = turn.courses.single()
                assertEquals("14:10", course.reminderStartTime)
                assertEquals("15:20", course.reminderEndTime)
                assertEquals("East", course.weekLocations[3])
            }
        }
        assertEquals(0, calls)
        assertTrue("startNode" in scheduleMcpToolsByName.getValue("add_course").required)
        assertFalse("startNode" in aiInternalTools.getValue("add_course").required)
    }

    @Test fun `standalone settings entry completes locally without returning preferences to the model`() = runBlocking {
        var requests = 0
        val client = AiScheduleImportClient(errorClient { _, _ ->
            requests++
            200 to """{"output":[{"type":"function_call","call_id":"prefs","name":"show_settings","arguments":{"topic":"ClassNotice"}}]}"""
        })
        val turn = client.recognizeStreaming(null, AiImportConfig("https://example.org/v1/responses", "key", "model"),
            emptyList(), "Help with notifications", "", false, mcpToolExecutor = { _, _ ->
                JsonObject(mapOf("current" to JsonPrimitive("device-only")))
            }) {}
        assertEquals(1, requests)
        assertTrue(turn.localSchedule)
        assertFalse(turn.updatesDraft)
        assertEquals(listOf("show_settings"), turn.mcpCalls)
        assertFalse("device-only" in turn.reply)
    }

    @Test fun `writes target exact IDs even for same-name archived terms and reject inactive adjustments`() {
        val first = TermProfile("old", "Spring", archived = true)
        val second = TermProfile("current", "Spring")
        val state = TermProfileUiState(listOf(first, second), second.id)
        val input = JsonObject(mapOf("id" to JsonPrimitive("math")))
        val inactive = JsonObject(input + ("termId" to JsonPrimitive(first.id)))
        val tool = aiInternalTools.getValue("remove_course")
        val bound = bindAiTerm(tool, input, state)
        assertEquals(second.id, bound["termId"]?.jsonPrimitive?.content)
        assertEquals(bound, bindAiTerm(tool, bound, state.copy(activeTermId = first.id)))
        assertEquals(inactive, bindAiTerm(tool, inactive, state))
        assertThrows(McpToolFailure::class.java) { bindAiTerm(tool, inactive, state.copy(terms = listOf(second))) }
        aiActiveOnlyTools.forEach { name ->
            assertThrows(McpToolFailure::class.java) { bindAiTerm(aiInternalTools.getValue(name), inactive, state) }
        }
    }

    @Test fun `both tool protocols convert every direct course addition to an unsaved draft`() = runBlocking {
        var writes = 0
        val row = """{"title":"Lab","weeks":[2],"dayOfWeek":3,"startNode":2,"endNode":3,"startTime":"08:10","endTime":"09:20"}"""
        for (responses in listOf(true, false)) for (name in aiImportTools) {
            val args = if (name == "add_course") """{"termId":"other",${row.drop(1)}""" else """{"termId":"other","courses":[$row]}"""
            val call = """"name":"$name","arguments":${JsonPrimitive(args)}"""
            val client = AiScheduleImportClient(errorClient { _, _ ->
                200 to if (responses) """{"output":[{"type":"function_call","call_id":"id",$call}]}"""
                else """{"choices":[{"message":{"tool_calls":[{"id":"id","function":{$call}}]}}]}"""
            })
            val endpoint = if (responses) "responses" else "chat/completions"
            val turn = client.recognizeStreaming(null, AiImportConfig("https://example.org/v1/$endpoint", "key", "model"),
                emptyList(), "Add Lab", "", false, mcpToolExecutor = { _, _ -> writes++; JsonObject(emptyMap()) }) {}
            assertTrue(turn.updatesDraft)
            assertEquals("other", turn.targetTermId)
            assertEquals("Lab", turn.courses.single().title)
            assertTrue(turn.courses.single().aiRecognized)
            assertEquals("08:10", turn.courses.single().reminderStartTime)
        }
        assertEquals(0, writes)
    }

    @Test fun `incomplete model drafts ask one question and keep the last valid draft`() = runBlocking {
        val previous = parseAiScheduleTurn("Wednesday", example)
        for ((incomplete, expected) in listOf(
            example.replace("\"title\":\"Math\",", "") to R.string.ai_error_missing_title,
            example.replace("\"dayOfWeek\":3,", "") to R.string.ai_error_missing_weekday,
            example.replace("\"startNode\":2,", "") to R.string.ai_error_missing_start_node,
            example.replace("\"startNode\":2", "\"startTime\":\"08:30\"") to R.string.ai_error_invalid_clock,
        )) {
            val client = AiScheduleImportClient(errorClient { _, _ ->
                200 to """{"output_text":${JsonPrimitive(incomplete)},"usage":{"input_tokens":8,"output_tokens":5}}"""
            })
            val turn = client.recognizeStreaming(null, AiImportConfig("https://example.org/v1/responses", "fixture", "test"),
                listOf(previous), "Add course", "", false, clarificationText = { failure ->
                    assertEquals(expected, failure.messageRes)
                    "Please clarify ${failure.formatArgs.single()}"
                }) {}
            assertFalse(turn.updatesDraft)
            assertTrue(turn.courses.isEmpty())
            assertTrue(requireNotNull(turn.question).text.startsWith("Please clarify"))
            assertEquals(13L, turn.usage?.total)
            val history = listOf(previous, turn)
            assertEquals(previous.courses, history.currentAiDraft())
            val next = buildAiConversationRequest("https://example.org/v1/responses", "test", null, history, "08:30–11:30", "")
            assertTrue(next.toString().contains("Please clarify"))
        }
    }

    @Test fun `explicit period labels work alongside nullable clocks and short time fields`() {
        fun singleCourse(slot: String) = parseAiScheduleTurn("导入",
            """{"courses":[{"title":"实验课","weeks":[1],"dayOfWeek":2,$slot}]}""").courses.single()
        val periods = singleCourse(""""time":{"开始节次":"第十一节","结束节次":"第十二节","startTime":null,"endTime":null}""")
        assertEquals(11, periods.time.startNode)
        assertEquals(12, periods.time.endNode)
        assertEquals(3, singleCourse(""""start_node":"第3节（10:00）"""").time.startNode)
        assertEquals(4, singleCourse(""""time":"第三至四節"""").time.endNode)
        val timed = singleCourse(""""time":"08:20–09:40"""")
        assertEquals("08:20", timed.reminderStartTime)
        assertEquals("09:40", timed.reminderEndTime)
        assertThrows(AiImportException::class.java) { singleCourse(""""startNode":"08：20"""") }
    }

    @Test fun `weekly requests respect the app date without hijacking imports`() {
        val sunday = LocalDate.of(2026, 12, 13)
        val monday = LocalDate.of(2026, 12, 7)
        for (prompt in listOf("整理课表", "帮我整理一下本周的课表", "幫我整理本週課表", "Organize this week’s timetable")) {
            assertEquals(monday, requestedAiWeek(prompt, sunday))
        }
        assertEquals(monday.plusWeeks(1), requestedAiWeek("查看下周课表", sunday))
        assertNull(requestedAiWeek("帮我整理这张截图里的课表", sunday))
        assertNull(requestedAiWeek("如何整理课表", sunday))
    }

    @Test fun `day questions ground the response without requiring provider function calling`() = runBlocking {
        val today = LocalDate.of(2026, 12, 13)
        val client = AiScheduleImportClient(errorClient { _, body ->
            val request = Json.parseToJsonElement(body).jsonObject
            assertFalse("tools" in request)
            assertTrue("Field Study" in body && "2026-12-14" in body)
            assertFalse("private-note" in body)
            200 to """{"output_text":"Field Study is tomorrow."}"""
        })
        val turn = client.recognizeStreaming(null, AiImportConfig("https://example.org/v1/responses", "test", "model"),
            emptyList(), "我明天有什么课？", "", false, today = today, mcpToolExecutor = { name, args ->
                assertEquals("get_schedule", name)
                assertEquals("""{"date":"2026-12-14","days":1}""", args.toString())
                Json.parseToJsonElement("""{"termId":"active","days":[{"date":"2026-12-14","week":2,"courses":[{"title":"Field Study"}],"events":[{"title":"Exam","note":"private-note"}]}]}""").jsonObject
            }) {}
        assertEquals(listOf("get_schedule"), turn.mcpCalls)
        assertEquals(2, turn.previewWeek)
        assertEquals("active", turn.targetTermId)
        assertFalse(turn.updatesDraft)
    }

    @Test fun `named classes and periods are read only while vague inputs don't search`() {
        for (prompt in listOf("高等数学老师是谁？", "查看高等数学课程信息", "明天第三节是什么课？",
            "在所有课表里查高等数学", "查看「秋季」课表的第3周周三第2节")) {
            val intent = aiChatIntent(prompt, emptyList(), false)
            assertNotNull(prompt, intent.courseLookup)
            assertFalse(prompt, intent.tools.any { aiInternalTools.getValue(it).write })
        }
        for (prompt in listOf("A", "你好", "看一下天气", "不要查高等数学", "如何查高等数学老师是谁")) {
            assertTrue(prompt, aiChatIntent(prompt, emptyList(), false).tools.isEmpty())
        }
        assertNull(aiChatIntent("把明天第三节课移到后天", emptyList(), false).courseLookup)
        assertEquals("高等数学", requestedCourseLookup("高等数学的老师是谁？")?.search)
        assertEquals("高等数学", requestedCourseLookup("我想知道高等数学在哪上课")?.search)
        assertEquals(3..4, requestedCourseLookup("明天第三至第四节是什么课？")?.periods)
    }

    @Test fun `course lookup searches each timetable separately for an explicit all term request`() = runBlocking {
        val prompt = "在所有课表里查高等数学"
        val calls = mutableListOf<String>()
        val client = AiScheduleImportClient(errorClient { _, body ->
            assertTrue("Old room" in body && "New room" in body && "Fall" in body && "Spring" in body)
            assertTrue("Week room" in body)
            assertFalse("private-" in body || "\"tools\"" in body)
            200 to """{"output_text":"There are two timetable matches."}"""
        })
        val result = client.recognizeStreaming(null, AiImportConfig("https://example.org/v1/responses", "key", "test"),
            emptyList(), prompt, "", false, mcpToolExecutor = { name, args ->
                calls += name
                val data = if (name == "list_terms") {
                    """{"activeTermId":"private-spring","terms":[{"id":"private-fall","name":"Fall","archived":true},{"id":"private-spring","name":"Spring"}]}"""
                } else {
                    assertEquals("list_courses", name)
                    assertEquals("高等数学", args.getValue("query").jsonPrimitive.content)
                    val id = args.getValue("termId").jsonPrimitive.content
                    val room = if (id == "private-fall") "Old room" else "New room"
                    """{"termId":"$id","total":1,"courses":[{"id":"private-item","title":"高等数学","location":"$room","weekLocations":{"2":"Week room"}}]}"""
                }
                Json.parseToJsonElement(data).jsonObject
            }) {}
        assertEquals(listOf("list_terms", "list_courses", "list_courses"), calls)
        assertNull(result.targetTermId)
        assertFalse(result.updatesDraft)
    }

    @Test fun `an archived teaching week resolves to the actual date and only overlapping periods`() = runBlocking {
        val prompt = "查看「秋季」课表的第3周周三第2节"
        val source = aiChatIntent(prompt, emptyList(), false).readScheduleSource(prompt, LocalDate.of(2026, 12, 13), "") { name, args ->
            val data = if (name == "list_terms") {
                """{"activeTermId":"active","terms":[{"id":"archive","name":"秋季","startDate":"2026-09-08","archived":true}]}"""
            } else {
                assertEquals("get_schedule", name)
                assertEquals("""{"termId":"archive","date":"2026-09-23","days":1}""", args.toString())
                """{"termId":"archive","days":[{"date":"2026-09-23","week":3,"courses":[{"title":"Moved lab","startNode":1,"endNode":2,"location":"Revised room","teacher":"Replacement","sourceDate":"2026-09-21"},{"title":"Unrelated class","startNode":3,"endNode":4}]}]}"""
            }
            Json.parseToJsonElement(data).jsonObject
        }
        assertEquals(3, source?.previewWeek)
        assertEquals("archive", source?.targetTermId)
        val result = requireNotNull(source?.lookup).groups.single().courses.single()
        assertEquals("Moved lab", result.getValue("title").jsonPrimitive.content)
        assertEquals("Revised room", result.getValue("location").jsonPrimitive.content)
        assertEquals("Replacement", result.getValue("teacher").jsonPrimitive.content)
    }

    @Test fun `ambiguous term and missing period date do not read any courses`() = runBlocking {
        for (prompt in listOf("查「秋季」课表第3周", "第3节是什么课？")) {
            val source = aiChatIntent(prompt, emptyList(), false).readScheduleSource(prompt, LocalDate.of(2026, 12, 13), "") { name, _ ->
                assertEquals("list_terms", name)
                Json.parseToJsonElement("""{"terms":[{"id":"one","name":"秋季"},{"id":"two","name":"秋季"}]}""").jsonObject
            }
            assertNotNull(source?.lookup?.clarification)
            assertNull(source?.previewWeek)
        }
    }

    @Test fun `attachment extraction uses a complete draft without import tools and summaries stay read only`() = runBlocking {
        var reads = 0
        val client = AiScheduleImportClient(errorClient { _, body ->
            assertFalse("\"tools\"" in body)
            assertTrue("image-fixture" in body)
            200 to """{"output_text":${JsonPrimitive(example)}}"""
        })
        for (prompt in listOf("导入这张课表", "概括这张截图")) {
            val result = client.recognizeStreaming(PreparedAiScheduleImage("image-fixture"),
                AiImportConfig("https://example.org/v1/responses", "test", "model"), emptyList(), prompt, "", true,
                mcpToolExecutor = { _, _ -> reads++; error("Do not call tools for this attachment") }) {}
            assertEquals(prompt.startsWith("导入"), result.courses.isNotEmpty())
        }
        assertEquals(0, reads)
    }

    private fun weekData(title: String) = Json.parseToJsonElement(
        (7..13).joinToString(",", """{"termId":"private-term","days":[""", "]}") { day ->
            val courses = if (day == 7) """{"title":"$title","id":"private-course","location":"West"}""" else ""
            val events = if (day == 8) """{"title":"Concert","note":"private-note"}""" else ""
            """{"week":2,"date":"2026-12-${day.toString().padStart(2, '0')}","courses":[$courses],"events":[$events]}"""
        },
    ).jsonObject

    @Test fun `weekly summaries use live data and the selected model on both routes`() = runBlocking {
        val previous = AiScheduleTurn("整理课表", "outdated", emptyList(), false, mcpCalls = listOf("get_schedule"))
        for (route in listOf("responses", "chat/completions")) {
            val requests = mutableListOf<String>()
            var reads = 0
            val client = AiScheduleImportClient(errorClient { path, body ->
                requests += body
                assertEquals("/v1/$route", path)
                val payload = Json.parseToJsonElement(body).jsonObject
                assertEquals("chosen", payload.getValue("model").jsonPrimitive.content)
                assertEquals("true", payload.getValue("stream").jsonPrimitive.content)
                assertFalse("tools" in payload)
                assertTrue("West" in body && "Concert" in body && "Class-$reads" in body)
                assertFalse("outdated" in body || "private-" in body)
                if (reads == 1) 503 to """{"error":{"message":"Offline"}}"""
                else 200 to """{"output_text":"From provider $reads","usage":{"input_tokens":80,"output_tokens":12}}"""
            })
            suspend fun attempt(prompt: String) = client.recognizeStreaming(
                PreparedAiScheduleImage("private-file"), AiImportConfig("https://example.org/v1/$route", "fixture", "chosen"),
                listOf(previous), prompt, "private-timing", false, today = LocalDate.of(2026, 12, 13),
                mcpToolExecutor = { name, args ->
                    assertEquals("get_schedule", name)
                    assertEquals("""{"date":"2026-12-07","days":7}""", args.toString())
                    weekData("Class-${++reads}")
                },
            ) {}
            val failure = runCatching { attempt("帮我整理本周课表") }.exceptionOrNull()
            assertEquals(503, (failure as? AiUpstreamException)?.status)
            for (prompt in listOf("帮我整理本周课表", "幫我整理本週課表", "Organize this week’s timetable")) {
                val turn = attempt(prompt)
                assertEquals("From provider $reads", turn.reply)
                assertEquals(listOf("get_schedule"), turn.mcpCalls)
                assertEquals(2, turn.previewWeek)
                assertEquals("private-term", turn.targetTermId)
                assertEquals(92L, turn.usage?.total)
                assertFalse(turn.localSchedule || turn.updatesDraft || turn.showTimetables)
            }
            assertEquals(4, requests.size)
            assertEquals(4, reads)
        }
    }

    @Test fun `all timetables use a fresh read without allowing more actions`() = runBlocking {
        val calls = mutableListOf<String>()
        val config = AiImportConfig("https://example.org/v1/responses", "fixture", "chosen")
        val client = AiScheduleImportClient(errorClient { _, body ->
            assertTrue("Spring" in body && "archived" in body && "active" in body)
            assertFalse("private-" in body || "tools" in Json.parseToJsonElement(body).jsonObject)
            200 to when (calls.size) {
                1 -> """{"output":[{"type":"function_call","call_id":"bad","name":"activate_term","arguments":{}}]}"""
                2 -> """{"output_text":"{\"courses\":[{\"title\":\"Ignored\"}]}"}"""
                else -> """{"output_text":"Spring is active."}"""
            }
        })
        suspend fun load(prompt: String) = client.recognizeStreaming(
            null, config, emptyList(), prompt, "private-term", false,
            mcpToolExecutor = { name, args ->
                calls += name
                assertTrue(args.isEmpty())
                Json.parseToJsonElement("""{"activeTermId":"private-id","terms":[{"id":"private-id","name":"Spring","archived":false}]}""").jsonObject
            },
        ) {}
        for (prompt in listOf("查看所有课表", "Show all timetables")) {
            assertTrue(runCatching { load(prompt) }.exceptionOrNull() is AiImportException)
        }
        val turn = load("查看所有課表")
        assertTrue(turn.showTimetables)
        assertFalse(turn.updatesDraft || turn.localSchedule)
        assertEquals("Spring is active.", turn.reply)
        assertEquals(listOf("list_terms", "list_terms", "list_terms"), calls)
    }

    @Test fun `read only markdown is not interpreted as a schedule or a json envelope`() {
        val link = "[课简](https://cursimple.github.io/)"
        assertEquals(link, aiStreamPreview(link))
        for (text in listOf(link, "```kotlin\nfun example() { return }\n```", "```json\n{\"room\":\"A203\"}\n```",
            "下面是示例\n```json\n{\"courses\":[]}\n```")) {
            val turn = parseAiScheduleTurn("Explain", text, readOnly = true)
            assertEquals(text, turn.reply)
            assertFalse(turn.updatesDraft)
            assertTrue(turn.courses.isEmpty())
        }
        val wrapped = "```json\n{\"reply\":\"**OK**\",\"courses\":[]}\n```"
        assertEquals("**OK**", parseAiScheduleTurn("Explain", wrapped, readOnly = true).reply)
    }

    @Test fun `read only answers never parse echoed course data as imports`() {
        val answer = parseAiScheduleTurn("整理课表",
            """{"reply":"光学实验在周三","courses":[{"title":"光学实验","date":"2026-12-09"}]}""", readOnly = true)
        assertEquals("光学实验在周三", answer.reply)
        assertFalse(answer.updatesDraft)
        assertTrue(answer.courses.isEmpty())
    }

    @Test fun `conflict shortcuts read the entire active timetable without unrelated details`() = runBlocking {
        val config = AiImportConfig("https://example.org/v1/responses", "fixture", "chosen")
        val calls = mutableListOf<String>()
        val client = AiScheduleImportClient(errorClient { _, body ->
            assertTrue("Physics" in body && "Biology" in body && "10:00" in body)
            assertFalse("private-" in body || "tools" in Json.parseToJsonElement(body).jsonObject)
            200 to """{"output_text":"They overlap in week 4."}"""
        })
        for (prompt in listOf("检查当前课表的时间冲突", "檢查目前課表的時間衝突", "Check my current timetable for conflicts")) {
            assertEquals(setOf("list_courses"), aiChatIntent(prompt, emptyList(), false).tools)
            val answer = client.recognizeStreaming(null, config, emptyList(), prompt, "Period 3 starts at 10:00", false,
                mcpToolExecutor = { name, args ->
                    calls += name
                    val offset = args.getValue("offset").jsonPrimitive.content.toInt()
                    val page = when (offset) {
                        0 -> {
                            assertFalse("termId" in args)
                            """"courses":[{"title":"Physics","weeks":[3,4],"teacher":"private-teacher"}],"nextOffset":1"""
                        }
                        else -> {
                            assertEquals("private-term", args.getValue("termId").jsonPrimitive.content)
                            """"courses":[{"title":"Biology","weeks":[4,5],"location":"private-room"}]"""
                        }
                    }
                    Json.parseToJsonElement("""{"termId":"private-term","total":2,$page}""").jsonObject
                }) {}
            assertEquals("They overlap in week 4.", answer.reply)
            assertEquals(listOf("list_courses"), answer.mcpCalls)
            assertFalse(answer.updatesDraft || answer.localSchedule)
        }
        assertEquals(List(6) { "list_courses" }, calls)
    }

    @Test fun `extraction shortcuts go to the model without reading a timetable`() = runBlocking {
        val client = AiScheduleImportClient(errorClient { _, body ->
            assertFalse("get_schedule" in body || "list_terms" in body || "list_courses" in body)
            assertTrue("add_courses" in body)
            200 to """{"output_text":"Please attach a screenshot."}"""
        })
        for (prompt in listOf("提取截图里的课程", "擷取截圖裡的課程", "Extract classes from an image")) {
            val answer = client.recognizeStreaming(null, AiImportConfig("https://example.org/v1/responses", "fixture", "vision"),
                emptyList(), prompt, "", false, mcpToolExecutor = { _, _ -> error("Unexpected lookup") }) {}
            assertEquals("Please attach a screenshot.", answer.reply)
            assertTrue(answer.mcpCalls.isEmpty() && !answer.localSchedule)
        }
    }

    @Test fun `unconfigured channels and incomplete schedules never produce a local answer`() = runBlocking {
        var reads = 0
        val client = AiScheduleImportClient(errorClient { _, _ -> error("Unexpected provider request") })
        for (key in listOf("", "fixture")) {
            val failure = runCatching {
                client.recognizeStreaming(null, AiImportConfig("https://example.org", key, "chosen"),
                    emptyList(), "整理课表", "", false, mcpToolExecutor = { _, _ ->
                        reads++
                        Json.parseToJsonElement("""{"days":[]}""").jsonObject
                    }) {}
            }.exceptionOrNull()
            assertEquals(if (key.isEmpty()) R.string.ai_error_config_incomplete else R.string.ai_chat_schedule_unavailable,
                (failure as? AiImportException)?.messageRes)
        }
        assertEquals(1, reads)
    }

    @Test fun `only exposed tools with valid arguments reach the internal executor`() = runBlocking {
        var executed = 0
        val executor: AiMcpToolExecutor = { _, _ ->
            executed++
            JsonObject(mapOf("data" to JsonPrimitive("课".repeat(24_001))))
        }
        for ((name, args) in listOf("remove_term" to """{"termId":"demo"}""", "get_schedule" to "[]",
            "list_terms" to """{"unexpected":true}""", "update_course" to "{}")) {
            val result = executeAiMcpToolCall(AiPendingToolCall("id", name, args), executor, Json)
            assertTrue("error" in Json.parseToJsonElement(result).jsonObject)
        }
        assertEquals(0, executed)
        val oversized = executeAiMcpToolCall(AiPendingToolCall("id", "get_schedule", "{}"), executor, Json)
        assertTrue("error" in Json.parseToJsonElement(oversized).jsonObject)
        assertEquals(1, executed)
    }

    @Test fun `streamed tool argument fragments are combined once in both formats`() {
        val expected = listOf(AiPendingToolCall("abc", "get_schedule", """{"days":7}"""))
        val chat = listOf(
            """{"choices":[{"delta":{"tool_calls":[{"index":0,"id":"abc","function":{"name":"get_schedule","arguments":"{\"days\":"}}]}}]}""",
            """{"choices":[{"delta":{"tool_calls":[{"index":0,"function":{"arguments":"7}"}}]},"finish_reason":"tool_calls"}]}""",
        )
        val responses = listOf(
            """{"type":"response.output_item.added","output_index":1,"item":{"type":"function_call","name":"get_schedule","call_id":"abc"}}""",
            """{"type":"response.function_call_arguments.delta","output_index":1,"delta":"{\"days\":"}""",
            """{"type":"response.function_call_arguments.delta","output_index":1,"delta":"7}"}""",
            """{"type":"response.completed","response":{"usage":{"input_tokens":90}}}""",
        )
        for (events in listOf(chat, responses)) {
            val buffer = Buffer()
            events.forEach { buffer.writeUtf8("data: $it\n\n") }
            assertEquals(expected, readAiEventStream(buffer, Json, 8192) {}.toolCalls)
        }
    }

    @Test fun `tool calls retain results during fallback and repeated IDs do not write twice`() = runBlocking {
        for (responses in listOf(false, true)) {
            var writes = 0
            val requests = mutableListOf<String>()
            val tool = if (responses) {
                """{"output":[{"type":"function_call","call_id":"call-1","name":"remove_course","arguments":"{\"id\":\"fixture\"}"}],"usage":{"input_tokens":9,"output_tokens":1}}"""
            } else {
                """{"choices":[{"message":{"role":"assistant","tool_calls":[{"id":"call-1","function":{"name":"remove_course","arguments":"{\"id\":\"fixture\"}"}}]}}],"usage":{"prompt_tokens":9,"completion_tokens":1}}"""
            }
            val client = AiScheduleImportClient(errorClient { _, body ->
                requests += body
                when (requests.size) {
                    1, 3 -> 200 to tool
                    2 -> 400 to """{"error":{"param":"stream","message":"streaming not supported"}}"""
                    else -> 200 to """{"output_text":"Done","usage":{"input_tokens":4,"output_tokens":3}}"""
                }
            })
            val route = if (responses) "responses" else "chat/completions"
            val result = client.recognizeStreaming(null, AiImportConfig("https://example.org/v1/$route", "fixture", "test"),
                emptyList(), "Remove course", "", false, mcpToolExecutor = { _, _ ->
                    writes++
                    JsonObject(mapOf("removed" to JsonPrimitive(true)))
                }) {}
            assertEquals(1, writes)
            assertEquals(4, requests.size)
            assertTrue(requests.first().contains("\"tools\"") && requests.first().contains("\"stream\":true"))
            assertTrue(requests.drop(1).all { it.contains("removed") })
            assertEquals(27L, result.usage?.total)
            assertEquals(listOf("remove_course"), result.mcpCalls)
            assertEquals("Done", result.reply)
        }
    }

    @Test fun `rejecting tools removes tool instructions and keeps streaming`() = runBlocking {
        val requests = mutableListOf<String>()
        val client = AiScheduleImportClient(errorClient { _, body ->
            requests += body
            if (requests.size == 1) 400 to """{"error":{"message":"Tools not supported","param":"tools"}}"""
            else 200 to """{"output_text":"OK"}"""
        })
        val answer = client.recognizeStreaming(null, AiImportConfig("https://example.org", "fixture", "test"),
            emptyList(), "Show the rooms for my classes", "", false, mcpToolExecutor = { _, _ -> error("Unexpected tool") }) {}
        assertEquals(2, requests.size)
        assertTrue(requests.first().contains("get_schedule"))
        assertTrue(requests.last().contains("\"stream\":true"))
        assertFalse(requests.last().contains("get_schedule"))
        assertEquals("OK", answer.reply)
    }

    @Test fun `import preview flags only weeks covered by the pending courses`() {
        val schedule = example.replace("\"weeks\":[2]", "\"weeks\":[5,2,5]")
        val course = parseAiScheduleTurn("Read this", schedule).courses.single()
        assertEquals(listOf(2, 5), importPreviewWeeks(listOf(course), 8).toList())
        assertEquals(listOf(2), importPreviewWeeks(listOf(course), 3).toList())
        assertEquals((1..8).toSet(), importPreviewWeeks(listOf(course.copy(weeks = emptyList())), 8))
        assertTrue(importPreviewWeeks(emptyList(), 8).isEmpty())
    }

    @Test fun `replies can ask a question with no proposed classes`() {
        val turn = parseAiScheduleTurn("Which day?", """{"reply":"Please specify a day.","status":"clarification","courses":[]}""")
        assertTrue(turn.courses.isEmpty())
        assertFalse(turn.updatesDraft)
        assertEquals("Please specify a day.", turn.reply)
    }

    @Test fun `structured questions keep valid choices and the response is sent with their labels`() {
        val choice = parseAiScheduleTurn("读这一张", """{
            "status":"clarification","courses":[],
            "question":{"text":"选择教学周","options":["第15周","第16周","第16周","",7],"multiple":true}
        }""")
        assertEquals(AiScheduleQuestion("选择教学周", listOf("第15周", "第16周"), true), choice.question)
        assertFalse(choice.updatesDraft)
        val request = buildAiConversationRequest("https://example.org/v1/responses", "vision", "data:image/jpeg;base64,current",
            listOf(choice), "第15周和第16周", "", previousDataUrl = "data:image/jpeg;base64,earlier")
        val messages = request.getValue("input").jsonArray
        assertTrue(messages[0].toString().contains("base64,current"))
        assertTrue(messages[1].toString().contains("Earlier attachment"))
        assertTrue(messages[1].toString().contains("base64,earlier"))
        val assistant = messages.first { it.jsonObject.getValue("role").jsonPrimitive.content == "assistant" }
        assertTrue(assistant.toString().contains("选择教学周"))
        assertEquals("第15周和第16周", messages.last().jsonObject.getValue("content").jsonPrimitive.content)
    }

    @Test fun `clock based courses retain valid clock times and reject partial or reversed ranges`() {
        val times = example.replace("\"startNode\":2", "\"startTime\":\"08:30\",\"endTime\":\"11:30\",\"startNode\":2")
        val course = parseAiScheduleTurn("Extract the morning block", times).courses.single()
        assertEquals("08:30", course.reminderStartTime)
        assertEquals("11:30", course.reminderEndTime)
        for (bad in listOf(times.replace("\"endTime\":\"11:30\",", ""), times.replace("11:30", "08:00"), times.replace("11:30", "24:30"))) {
            assertThrows(AiImportException::class.java) { parseAiScheduleTurn("Morning only", bad) }
        }
    }

    @Test fun `both event formats stream reply text without exposing course JSON`() {
        val chat = Buffer().writeUtf8(
            "data: {\"choices\":[{\"delta\":{\"content\":\"{\\\"reply\\\":\\\"**Hello**\"}}]}\n\n" +
                "data: {\"choices\":[{\"delta\":{\"content\":\"\\\",\\\"courses\\\":[]}\"},\"finish_reason\":\"stop\"}]}\n\n",
        )
        val output = mutableListOf<AiChatStreamUpdate>()
        assertEquals(AiTextResponse("""{"reply":"**Hello**","courses":[]}"""), readAiEventStream(chat, Json, 4096, publish = output::add))
        assertTrue(output.isNotEmpty())
        assertTrue(output.all { it == AiChatStreamUpdate(reply = "**Hello**") })

        val responses = Buffer().writeUtf8(
            "event: response.output_text.delta\r\ndata: {\"type\":\"response.output_text.delta\",\"delta\":\"Hello\"}\r\n\r\n" +
                "event: response.completed\r\ndata: {\"type\":\"response.completed\"}\r\n\r\n",
        )
        assertEquals(AiTextResponse("Hello"), readAiEventStream(responses, Json, 4096) {})
        assertThrows(AiUpstreamException::class.java) {
            readAiEventStream(Buffer().writeUtf8("data: {\"type\":\"response.failed\"}\n\n"), Json, 4096) {}
        }
        assertEquals("课表\n*预览*", aiStreamPreview("""{"reply":"\u8bfe表\n*预览*","courses":"""))
    }

    @Test fun `usage sent after the last completion choice is retained`() {
        val chat = Buffer().writeUtf8(
            """data: {"choices":[{"delta":{"content":"Hello"},"finish_reason":"stop"}],"usage":null}""" + "\n\n" +
                """data: {"choices":[],"usage":{"prompt_tokens":1200,"completion_tokens":34,"total_tokens":1234}}""" + "\n\n" +
                "data: [DONE]\n\n",
        )
        assertEquals(AiTextResponse("Hello", AiTokenUsage(1200, 34, 1234)), readAiEventStream(chat, Json, 4096) {})
    }

    @Test fun `every growing reply snapshot reaches the UI collector even after an empty prefix`() {
        val responses = Buffer().writeUtf8(
            """data: {"type":"response.output_text.delta","delta":"{\""}""" + "\n\n" +
                """data: {"type":"response.output_text.delta","delta":"reply\":\"先显示"}""" + "\n\n" +
                """data: {"type":"response.output_text.delta","delta":"再更新\"}"}""" + "\n\n" +
                """data: {"type":"response.completed"}""" + "\n\n",
        )
        val output = mutableListOf<AiChatStreamUpdate>()
        readAiEventStream(responses, Json, 4096, publish = output::add)
        assertEquals(listOf(AiChatStreamUpdate(reply = "先显示"), AiChatStreamUpdate(reply = "先显示再更新")), output)
        assertEquals("", aiStreamPreview("```JS".lowercase()))
        assertEquals("先显示", aiStreamPreview("```JSON\n{\"reply\":\"先显示"))
        assertEquals("选哪一周", aiStreamPreview("""{"reply":"","question":{"text":"选哪一周"""))
    }

    @Test fun `reasoning streams separately from the answer and completion does not duplicate it`() {
        val responses = Buffer().writeUtf8(
            """data: {"type":"response.reasoning_summary_text.delta","summary_index":0,"delta":"核对"}""" + "\n\n" +
                """data: {"type":"response.reasoning_summary_text.done","summary_index":0,"text":"核对星期。"}""" + "\n\n" +
                """data: {"type":"response.output_text.delta","delta":"确认完毕。"}""" + "\n\n" +
                """data: {"type":"response.completed","response":{"output":[{"type":"reasoning","summary":[{"type":"summary_text","text":"核对星期。"}]}]}}""" + "\n\n",
        )
        val output = mutableListOf<AiChatStreamUpdate>()
        val result = readAiEventStream(responses, Json, 8192, publish = output::add)
        assertEquals(listOf(
            AiChatStreamUpdate(reasoning = "核对"),
            AiChatStreamUpdate(reasoning = "核对星期。"),
            AiChatStreamUpdate(reply = "确认完毕。", reasoning = "核对星期。"),
        ), output)
        assertEquals(AiTextResponse("确认完毕。", reasoning = "核对星期。"), result)

        val chat = Buffer().writeUtf8(
            """data: {"choices":[{"delta":{"reasoning_content":"Check the source."}}]}""" + "\n\n" +
                """data: {"choices":[{"delta":{"content":"Ready."},"finish_reason":"stop"}]}""" + "\n\n",
        )
        val completion = readAiEventStream(chat, Json, 4096) {}
        assertEquals(AiTextResponse("Ready.", reasoning = "Check the source."), completion)
    }

    @Test fun `rejecting the reasoning summary option still allows a reply`() = runBlocking {
        val bodies = mutableListOf<String>()
        val client = AiScheduleImportClient(errorClient { _, body ->
            bodies += body
            if (body.contains("\"summary\":\"auto\"")) {
                400 to """{"error":{"message":"Unknown parameter: reasoning.summary","param":"reasoning.summary"}}"""
            } else {
                200 to """{"output":[{"type":"reasoning","summary":[{"type":"summary_text","text":"Compare weeks."}]},{"type":"message","content":[{"type":"output_text","text":"Ready."}]}]}"""
            }
        })
        val result = client.recognizeStreaming(null, AiImportConfig("https://example.org/v1/responses", "test-key", "vision"),
            emptyList(), "Read Monday", "", false) {}
        assertEquals(2, bodies.size)
        assertTrue(bodies.last().contains("\"stream\":true"))
        assertFalse(bodies.last().contains("\"reasoning\""))
        assertEquals("Compare weeks.", result.reasoning)
        assertEquals("Ready.", result.reply)
    }

    @Test fun `responses usage is read from the completed response without double counting cached tokens`() {
        val responses = Buffer().writeUtf8(
            """data: {"type":"response.output_text.delta","delta":"Hello"}""" + "\n\n" +
                """data: {"type":"response.completed","response":{"usage":{"input_tokens":4000,"output_tokens":21,"input_tokens_details":{"cached_tokens":2000}}}}""" + "\n\n",
        )
        val usage = readAiEventStream(responses, Json, 4096) {}.usage
        assertEquals(AiTokenUsage(4000, 21, null), usage)
        assertEquals(4021L, usage?.total)
        assertNull(AiTokenUsage(10, null, null).total)
    }

    @Test fun `rejecting usage options still allows streaming without token totals`() = runBlocking {
        val bodies = mutableListOf<String>()
        val client = AiScheduleImportClient(errorClient { _, body ->
            bodies += body
            if (body.contains("\"include_usage\":true")) {
                400 to """{"error":{"message":"Unknown parameter: stream_options","param":"stream_options"}}"""
            } else {
                200 to """{"choices":[{"message":{"content":"Ready."}}]}"""
            }
        })
        val result = client.recognizeStreaming(null, AiImportConfig("https://example.org", "test-key", "vision"),
            emptyList(), "Read Monday", "", false) {}
        assertEquals(2, bodies.size)
        assertTrue(bodies.last().contains("\"stream\":true"))
        assertFalse(bodies.last().contains("\"stream_options\""))
        assertNull(result.usage)
    }

    @Test fun `regular JSON responses retain reported usage`() = runBlocking {
        val client = AiScheduleImportClient(errorClient { _, _ ->
            200 to """{"choices":[{"message":{"content":"Ready."}}],"usage":{"prompt_tokens":90,"completion_tokens":5,"total_tokens":95}}"""
        })
        val result = client.recognize(null, AiImportConfig("https://example.org", "test-key", "vision"),
            emptyList(), "Read Monday", "", false)
        assertEquals(AiTokenUsage(90, 5, 95), result.usage)
    }

    @Test fun `HTTP errors retain provider diagnosis and redact echoed credentials`() {
        val error = parseAiUpstreamError(Json, """
            {"error":{"code":"rate_limit_exceeded","message":"Too many requests. Authorization: Bearer magpie-test-secret",
            "metadata":{"provider_name":"Demo upstream","raw":"{\"error\":{\"message\":\"The provider has exhausted its quota\"}}"}}}
        """.trimIndent(), 429, "magpie-test-secret", "req-42", "30")
        assertEquals(429, error.status)
        assertEquals("rate_limit_exceeded", error.gatewayCode)
        assertEquals("Demo upstream", error.provider)
        assertEquals("req-42", error.requestId)
        assertEquals("30", error.retryAfter)
        assertTrue(error.detail.orEmpty().contains("Too many requests"))
        assertTrue(error.detail.orEmpty().contains("The provider has exhausted its quota"))
        assertFalse(error.detail.orEmpty().contains("magpie-test-secret"))
        assertNull(error.message)
        assertFalse(error.streamUnsupported)
        assertNull(parseAiUpstreamError(Json, "<html>Gateway error</html>", 502).detail)
        assertEquals("Upstream timed out", parseAiUpstreamError(Json, "Upstream timed out", 504).detail)
    }

    @Test fun `SSE errors preserve details from the response error object`() {
        val event = Buffer().writeUtf8(
            "event: response.failed\n" +
                """data: {"response":{"error":{"code":"server_error","message":"Upstream model temporarily unavailable."}}}""" + "\n\n",
        )
        val failure = assertThrows(AiUpstreamException::class.java) {
            readAiEventStream(event, Json, 4096, requestId = "req-stream") {}
        }
        assertNull(failure.status)
        assertEquals("server_error", failure.gatewayCode)
        assertEquals("Upstream model temporarily unavailable.", failure.detail)
        assertEquals("req-stream", failure.requestId)
    }

    @Test fun `a real model error is not retried as an unsupported streaming request`() {
        var attempts = 0
        val client = AiScheduleImportClient(errorClient { _, _ ->
            attempts++
            404 to """{"error":{"message":"The model no longer exists","code":"model_not_found"}}"""
        })
        val failure = assertThrows(AiUpstreamException::class.java) {
            runBlocking {
                client.recognizeStreaming(null, AiImportConfig("https://example.org", "test-key", "vision"),
                    emptyList(), "Read Monday", "", false) {}
            }
        }
        assertEquals(1, attempts)
        assertEquals(404, failure.status)
        assertEquals("model_not_found", failure.gatewayCode)
    }

    @Test fun `explicit stream incompatibility falls back to a regular response`() = runBlocking {
        val bodies = mutableListOf<String>()
        val client = AiScheduleImportClient(errorClient { _, body ->
            bodies += body
            if (body.contains("\"stream\":true")) {
                400 to """{"error":{"message":"Streaming is not supported","param":"stream"}}"""
            } else {
                200 to """{"choices":[{"message":{"content":"Send me the timetable."}}]}"""
            }
        })
        val turn = client.recognizeStreaming(null, AiImportConfig("https://example.org", "test-key", "vision"),
            emptyList(), "Read Monday", "", false) {}
        assertEquals(2, bodies.size)
        assertFalse(bodies.last().contains("\"stream\""))
        assertEquals("Send me the timetable.", turn.reply)
    }

    @Test fun `model lists retain friendly names and providers from compatible gateways`() = runBlocking {
        val client = AiScheduleImportClient(errorClient { path, _ ->
            assertEquals("/gateway/v1/models", path)
            200 to """{"data":[{"id":"lab/vision-v2","display_name":"Vision 2","owned_by":"Lab"},{"id":"vision-lite"}]}"""
        })
        assertEquals(listOf(AiAvailableModel("vision-lite", "vision-lite", null), AiAvailableModel("lab/vision-v2", "Vision 2", "Lab")),
            client.listModels(AiImportConfig("https://example.org/gateway/v1/responses", "test-key", "")))
    }

    @Test fun `model discovery keeps every unique model in the returned list`() = runBlocking {
        val ids = List(450) { "model-${it.toString().padStart(3, '0')}" }
        val payload = (ids + ids.first()).joinToString(",", prefix = "{\"data\":[", postfix = "]}") { "{\"id\":\"$it\"}" }
        val client = AiScheduleImportClient(errorClient { _, _ -> 200 to payload })
        val models = client.listModels(AiImportConfig("https://example.org/v1", "test-key", ""))
        assertEquals(ids, models.map(AiAvailableModel::id))
    }

    private fun errorClient(answer: (String, String) -> Pair<Int, String>): OkHttpClient = OkHttpClient.Builder()
        .addInterceptor { chain ->
            val request = chain.request()
            val body = Buffer().also { request.body?.writeTo(it) }.readUtf8()
            val (status, payload) = answer(request.url.encodedPath, body)
            Response.Builder().request(request).protocol(Protocol.HTTP_1_1).code(status).message("Fixture")
                .body(payload.toResponseBody("application/json".toMediaType())).build()
        }
        .build()

    @Test fun `model discovery uses the configured origin and respects endpoint prefixes`() {
        assertEquals("https://example.org/gateway/v1/models?route=a",
            aiModelListEndpoint("https://example.org/gateway/v1/responses?route=a"))
        assertEquals("https://example.org/v1/models", aiModelListEndpoint("https://example.org"))
        assertEquals("https://dashscope.aliyuncs.com/compatible-mode/v1/models",
            aiModelListEndpoint(AiImportPreset.Qwen.endpoint))
        assertNull(safeMarkdownLink("javascript:alert(1)"))
        assertNull(safeMarkdownLink("https://trusted.example@other.example"))
        assertEquals("https://example.org/guide", safeMarkdownLink("https://example.org/guide"))
    }

    @Test fun `empty revised draft supersedes older courses while clarification preserves the current draft`() {
        val first = parseAiScheduleTurn("Wednesday", example)
        val question = parseAiScheduleTurn("What time?", """{"reply":"Which period?","status":"clarification","courses":[]}""")
        val noMatch = parseAiScheduleTurn("Sunday only", """{"reply":"No Sunday classes","status":"draft","courses":[]}""")
        assertEquals(first.courses, listOf(first, question).currentAiDraft())
        assertTrue(listOf(first, question, noMatch, question).currentAiDraft().isEmpty())
        val history = listOf(first, noMatch) + List(15) { question }
        assertTrue(history.currentAiDraft().isEmpty())
        val request = buildAiConversationRequest("https://example.org/v1/responses", "test", null, history, "Next", "")
        assertEquals(34, request.getValue("input").jsonArray.size)
        assertTrue("Sunday only" in request.toString())
        assertFalse("Wednesday" in request.toString())
    }

    @Test fun `saved class ids are stable and provenance is assigned by the host`() {
        val first = parseAiScheduleTurn("Wednesday", example).courses.single()
        val second = parseAiScheduleTurn("Wednesday again", example.replace("untrusted-id", "other")).courses.single()
        assertEquals(first, second)
        assertTrue(first.aiRecognized)
        assertTrue(first.id.startsWith("ai-image-"))
        assertEquals(3, recognizedTerm(listOf(first), "AI").dailySchedules.single().dayOfWeek)
    }

    @Test fun `malformed weeks do not become every week`() {
        for (weeks in listOf("[62]", """{"start":1,"end":2147483647}""", "\"unclear\"")) {
            assertThrows(AiImportException::class.java) {
                parseAiScheduleTurn("Wednesday", example.replace("[2]", weeks))
            }
        }
    }

    @Test fun `both request formats send one image with the prior draft and new instructions`() {
        val turn = parseAiScheduleTurn("Wednesday", example)
        val clarification = parseAiScheduleTurn("Which term?", """{"reply":"I need a start date.","status":"clarification","courses":[]}""")
        for ((endpoint, key, imageType) in listOf(
            Triple("https://example.org/v1/responses", "input", "input_image"),
            Triple("https://example.org/v1/chat/completions", "messages", "image_url"),
        )) {
            val request = buildAiConversationRequest(endpoint, "vision", "data:image/jpeg;base64,fixture", listOf(turn, clarification), "Move it to Thursday", "Term starts September 1.")
            val messages = request.getValue(key).jsonArray
            assertEquals(imageType, messages.first().jsonObject.getValue("content").jsonArray[1].jsonObject.getValue("type").jsonPrimitive.content)
            assertEquals("Move it to Thursday", messages.last().jsonObject.getValue("content").jsonPrimitive.content)
            assertTrue(messages.any { it.jsonObject["role"]?.jsonPrimitive?.content == "assistant" && it.toString().contains("Math") })
            assertEquals(1, Regex("data:image/jpeg").findAll(request.toString()).count())
        }
    }

    @Test fun `text chat and an image attached mid conversation use the same message history`() {
        val earlier = parseAiScheduleTurn("How do I start?", "Send a screenshot when ready.")
        assertFalse(earlier.updatesDraft)
        assertEquals("Send a screenshot when ready.", earlier.reply)
        val plainMarkdown = parseAiScheduleTurn("Help", "See [Settings](https://example.org) for your connection options.")
        assertFalse(plainMarkdown.updatesDraft)
        assertTrue(plainMarkdown.reply.startsWith("See [Settings]"))
        for ((route, key) in listOf("responses" to "input", "chat/completions" to "messages")) {
            val endpoint = "https://example.org/v1/$route"
            val textRequest = buildAiConversationRequest(endpoint, "vision", null, listOf(earlier), "What about Friday?", "")
            val messages = textRequest.getValue(key).jsonArray
            assertFalse(textRequest.toString().contains("image_url"))
            assertEquals("What about Friday?", messages.last().jsonObject.getValue("content").jsonPrimitive.content)
            assertTrue(textRequest.toString().contains(earlier.reply))
            val imageRequest = buildAiConversationRequest(endpoint, "vision", "data:image/jpeg;base64,fixture",
                listOf(earlier), "Read this image", "", newAttachment = true)
            val attachment = imageRequest.getValue(key).jsonArray.last().jsonObject.getValue("content").jsonArray
            assertEquals("Read this image", attachment.first().jsonObject.getValue("text").jsonPrimitive.content)
            assertEquals(1, Regex("data:image/jpeg").findAll(imageRequest.toString()).count())
        }
    }

    @Test fun `text chat reaches the configured HTTPS endpoint and accepts a plain answer`() = runBlocking {
        val client = AiScheduleImportClient(OkHttpClient.Builder().addInterceptor { chain ->
            val request = chain.request()
            assertEquals("/v1/chat/completions", request.url.encodedPath)
            assertEquals("Bearer test-key", request.header("Authorization"))
            val buffer = Buffer()
            request.body!!.writeTo(buffer)
            val body = buffer.readUtf8()
            assertTrue(body.contains("How do I start?"))
            assertFalse(body.contains("image_url"))
            Response.Builder()
                .request(request).protocol(Protocol.HTTP_1_1).code(200).message("OK")
                .body("""{"choices":[{"message":{"content":"Please send a screenshot when ready."}}]}"""
                    .toResponseBody("application/json".toMediaType()))
                .build()
        }.build())
        val answer = client.recognize(null, AiImportConfig("https://example.org/v1", "test-key", "vision"),
            emptyList(), "How do I start?", "", false)
        assertEquals("Please send a screenshot when ready.", answer.reply)
        assertFalse(answer.updatesDraft)
    }

    @Test fun `endpoints reject embedded credentials and fragments and keep query after the route`() {
        assertThrows(AiImportException::class.java) { normalizeAiEndpoint("https://name@host.example/v1") }
        assertThrows(AiImportException::class.java) { normalizeAiEndpoint("https://host.example/#part") }
        assertThrows(AiImportException::class.java) { normalizeAiEndpoint("https://host.example:70000/v1") }
        assertEquals("https://host.example/v1/chat/completions?route=west", normalizeAiEndpoint("https://host.example/v1?route=west"))
        assertFalse(okhttp3.OkHttpClient().withAiImportTimeout(30).followRedirects)
    }

    @Test fun `official presets normalize their base URLs and build image requests`() {
        val dataUrl = "data:image/jpeg;base64,fixture"
        val history = listOf(parseAiScheduleTurn("Wednesday", example))
        for (preset in AiImportPreset.entries) {
            val root = "https://${preset.origin.host}"
            assertEquals(preset.endpoint, normalizeAiEndpoint(root))
            assertEquals(preset.endpoint, normalizeAiEndpoint(preset.endpoint.removeSuffix("/chat/completions")))
            val request = buildAiConversationRequest(preset.endpoint, "", dataUrl, history, "Only Friday", "")
            assertEquals(preset.model, request.getValue("model").jsonPrimitive.content)
            val messages = request.getValue("messages").jsonArray
            val image = messages.first().jsonObject.getValue("content").jsonArray[1].jsonObject
            val field = image.getValue("image_url").jsonObject.getValue("url").jsonPrimitive.content
            assertEquals(if (preset == AiImportPreset.Zhipu) "fixture" else dataUrl, field)
            if (preset == AiImportPreset.DeepSeek) {
                assertEquals("disabled", request.getValue("thinking").jsonObject.getValue("type").jsonPrimitive.content)
            } else {
                assertFalse(request.containsKey("thinking"))
            }
            assertEquals("Only Friday", messages.last().jsonObject.getValue("content").jsonPrimitive.content)
        }
    }

    @Test fun `lookalike hosts keep the generic request format and explicit models`() {
        val endpoint = normalizeAiEndpoint("https://api.deepseek.com.example.org/team/v1")
        assertEquals("https://api.deepseek.com.example.org/team/v1/chat/completions", endpoint)
        val request = buildAiConversationRequest(endpoint, "private-vision", "data:image/jpeg;base64,fixture", emptyList(), "Read Monday", "")
        assertEquals("private-vision", request.getValue("model").jsonPrimitive.content)
        assertFalse(request.containsKey("thinking"))
    }

    @Test fun `non-streaming truncated or filtered finishes report upstream errors and chat record checks extra attachments`() = runBlocking {
        for (reason in listOf("length", "content_filter")) {
            val client = AiScheduleImportClient(errorClient { _, _ ->
                200 to """{"choices":[{"finish_reason":"$reason","message":{"content":"partial"}}]}"""
            })
            val failure = try {
                client.recognizeStreaming(null, AiImportConfig("https://example.org/v1/chat/completions", "key", "model"),
                    emptyList(), "Hi", "", false) {}
                null
            } catch (error: AiUpstreamException) {
                error
            }
            assertEquals(reason, failure?.gatewayCode)
        }
        assertTrue(AiChatRecord(extraAttachments = listOf("extra-1")).hasContent)
        assertFalse(AiChatRecord().hasContent)
    }

    @Test fun `course lookup preserves multiple periods and weekdays and resolves course or timetable clarifications`() {
        val multi = requestedCourseLookup("查看第3周周一和周三第1节和第3-4节的课")
        assertEquals(3, multi?.teachingWeek)
        assertEquals(listOf(1, 3), multi?.effectiveWeekdays)
        assertEquals(listOf(1..1, 3..4), multi?.effectivePeriodRanges)

        val askedDate = AiScheduleTurn(
            prompt = "第3节有什么课",
            reply = "",
            courses = emptyList(),
            awaitingLookupDate = true,
            lookup = requestedCourseLookup("第3节有什么课"),
        )
        val byCourse = periodLookupFollowUp("高等数学", askedDate)
        assertEquals("高等数学", byCourse?.search)
        assertEquals(listOf(3..3), byCourse?.effectivePeriodRanges)

        val askedTerm = AiScheduleTurn(
            prompt = "查上学期的高等数学",
            reply = "",
            courses = emptyList(),
            awaitingLookupTimetable = true,
            lookup = requestedCourseLookup("查上学期的高等数学"),
        )
        val byTerm = periodLookupFollowUp("「2026春」课表", askedTerm)
        assertEquals("2026春", byTerm?.timetableName)
        assertFalse(byTerm?.needsTimetableName ?: true)
    }

    @Test fun `document truncation distinguishes exact limit from overflow and preserves pre-normalization truncation`() {
        val exact = "a".repeat(24_000)
        val exactResult = normalizeExtractedDocument(ExtractedDocumentText(exact, truncated = false))
        assertEquals(24_000, exactResult.text.length)
        assertFalse(exactResult.truncated)

        val over = "a".repeat(24_001)
        val overResult = normalizeExtractedDocument(ExtractedDocumentText(over, truncated = false))
        assertEquals(24_000, overResult.text.length)
        assertTrue(overResult.truncated)

        val collapsedButTruncated = normalizeExtractedDocument(
            ExtractedDocumentText("line1\n\n\n\n\nline2", truncated = true),
        )
        assertEquals("line1\n\nline2", collapsedButTruncated.text)
        assertTrue(collapsedButTruncated.truncated)
    }
}
