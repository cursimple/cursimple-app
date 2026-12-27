package com.x500x.cursimple.app.ai

import com.x500x.cursimple.R
import com.x500x.cursimple.core.kernel.model.ClassSlotTime
import com.x500x.cursimple.core.kernel.model.TermTimingProfile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

class AiScheduleImportClientTest {

    @Test
    fun `extracts chat completion message content and normalizes duplicate course ids`() {
        val content = """
            {
              "schedule": {
                "termId": "ai-image-import",
                "updatedAt": "",
                "dailySchedules": [
                  {
                    "dayOfWeek": 1,
                    "courses": [
                      {
                        "id": "776246",
                        "title": "高等数学A（下）",
                        "teacher": "黄晓娟",
                        "location": "西7-402c",
                        "weeks": [1, 2, 3, 4],
                        "category": "course",
                        "time": {"dayOfWeek": 1, "startNode": 1, "endNode": 1}
                      }
                    ]
                  },
                  {
                    "dayOfWeek": 3,
                    "courses": [
                      {
                        "id": "776246",
                        "title": "高等数学A（下）",
                        "teacher": "黄晓娟",
                        "location": "西7-402c",
                        "weeks": [1, 2, 3, 4],
                        "category": "course",
                        "time": {"dayOfWeek": 3, "startNode": 2, "endNode": 2}
                      }
                    ]
                  }
                ]
              },
              "manualCourses": []
            }
        """.trimIndent()
        val response = """
            {
              "choices": [
                {
                  "message": {
                    "content": ${quoteJson(content)}
                  }
                }
              ]
            }
        """.trimIndent()

        val extracted = extractAiTextContent(response)
        val payload = parseAiScheduleImportContent(extracted)
        val courses = payload.schedule!!.dailySchedules.flatMap { it.courses }

        assertEquals(2, courses.size)
        assertEquals("776246", courses[0].id)
        assertNotEquals(courses[0].id, courses[1].id)
        assertEquals(3, courses[1].time.dayOfWeek)
        assertEquals(2, courses[1].time.startNode)
    }

    @Test
    fun `parses flexible Chinese course list with odd and even weeks`() {
        val payload = parseAiScheduleImportContent(
            """
            ```json
            {
              "courses": [
                {
                  "课程名": "综合英语（发展）2",
                  "教师": "刘静",
                  "地点": "S2",
                  "周次": "单1-15周",
                  "星期": "星期四",
                  "节次": "第1节"
                },
                {
                  "课程名": "大学英语视听说（发展）2",
                  "教师": "刘静",
                  "地点": "西6-307c",
                  "周次": "双2-16周",
                  "星期": "星期四",
                  "节次": "1"
                },
                {
                  "课程名": "形势与政策 2",
                  "教师": "郭俊",
                  "地点": "西7-501c",
                  "周次": "8-12周",
                  "星期": "周四",
                  "节次": "晚间课8"
                }
              ]
            }
            ```
            """.trimIndent(),
        )

        val courses = payload.schedule!!.dailySchedules.single().courses
        val comprehensiveEnglish = courses.first { it.title == "综合英语（发展）2" }
        val listening = courses.first { it.title == "大学英语视听说（发展）2" }
        val policy = courses.first { it.title == "形势与政策 2" }

        assertEquals(listOf(1, 3, 5, 7, 9, 11, 13, 15), comprehensiveEnglish.weeks)
        assertEquals(listOf(2, 4, 6, 8, 10, 12, 14, 16), listening.weeks)
        assertEquals(listOf(8, 9, 10, 11, 12), policy.weeks)
        assertTrue(courses.all { it.time.dayOfWeek == 4 })
        assertEquals(8, policy.time.startNode)
    }

    @Test
    fun `applies configured timeout to all okhttp phases`() {
        val client = OkHttpClient().withAiImportTimeout(120)

        assertEquals(120_000, client.callTimeoutMillis.toLong())
        assertEquals(120_000, client.connectTimeoutMillis.toLong())
        assertEquals(120_000, client.readTimeoutMillis.toLong())
        assertEquals(120_000, client.writeTimeoutMillis.toLong())
    }

    @Test
    fun `clamps unsafe timeout before applying okhttp phases`() {
        val client = OkHttpClient().withAiImportTimeout(999)

        assertEquals(TimeUnit.SECONDS.toMillis(600), client.callTimeoutMillis.toLong())
        assertEquals(TimeUnit.SECONDS.toMillis(600), client.connectTimeoutMillis.toLong())
        assertEquals(TimeUnit.SECONDS.toMillis(600), client.readTimeoutMillis.toLong())
        assertEquals(TimeUnit.SECONDS.toMillis(600), client.writeTimeoutMillis.toLong())
    }

    @Test
    fun `normalizes ai endpoint to https when scheme is omitted`() {
        assertEquals(
            "https://api.example.com/v1/chat/completions",
            normalizeAiEndpoint("api.example.com"),
        )
    }

    @Test
    fun `downsamples oversized camera images before decoding`() {
        assertEquals(4, aiImageSampleSize(width = 12000, height = 9000, maxSide = 1800))
        assertEquals(16, aiImageSampleSize(width = 4000, height = 30000, maxSide = 1800))
    }

    @Test
    fun `keeps full resolution for images within the target side`() {
        assertEquals(1, aiImageSampleSize(width = 1600, height = 1200, maxSide = 1800))
        assertEquals(1, aiImageSampleSize(width = 3000, height = 2000, maxSide = 1800))
    }

    @Test
    fun `falls back to full resolution when image bounds are unknown`() {
        assertEquals(1, aiImageSampleSize(width = -1, height = -1, maxSide = 1800))
    }

    @Test
    fun `rejects cleartext ai endpoint`() {
        val error = runCatching {
            normalizeAiEndpoint("http://api.example.com/v1/chat/completions")
        }.exceptionOrNull()

        assertTrue(error is AiImportException)
        assertEquals(R.string.ai_error_https_required, (error as AiImportException).messageRes)
    }

    @Test
    fun `accepts an https ai endpoint`() {
        val normalized = normalizeAiEndpoint("https://api.example.com/v1/chat/completions")

        assertTrue(normalized.startsWith("https://"))
    }

    @Test
    fun `builds minimal connection test payload for chat completions and responses endpoints`() {
        val chat = buildAiConnectionTestRequest("https://api.deepseek.com/v1/chat/completions", "deepseek-flash")
        assertEquals("deepseek-flash", chat["model"]?.toString()?.trim('"'))
        assertTrue(chat.containsKey("messages"))
        assertEquals("16", chat["max_tokens"]?.toString())

        val responses = buildAiConnectionTestRequest("https://api.openai.com/v1/responses", "gpt-4o-mini")
        assertEquals("gpt-4o-mini", responses["model"]?.toString()?.trim('"'))
        assertTrue(responses.containsKey("input"))
        assertEquals("16", responses["max_output_tokens"]?.toString())
    }

    @Test
    fun `infers startNode and endNode when course provides only clock times`() {
        val raw = """
            {
              "reply": "已识别 3 节实验课",
              "status": "draft",
              "courses": [
                {
                  "title": "操作系统实验",
                  "weeks": [15],
                  "time": { "dayOfWeek": 1, "startTime": "8:30", "endTime": "11:30" }
                },
                {
                  "title": "操作系统实验",
                  "weeks": [15],
                  "time": { "dayOfWeek": 3, "timeRange": "14:30-17:30" }
                },
                {
                  "title": "操作系统实验",
                  "weeks": [16],
                  "time": { "dayOfWeek": 5, "startTime": "19:00", "endTime": "22:00" }
                }
              ]
            }
        """.trimIndent()
        val turn = parseAiScheduleTurn("导入", raw)
        assertEquals(3, turn.courses.size)
        assertEquals(1, turn.courses[0].time.startNode)
        assertEquals("08:30", turn.courses[0].reminderStartTime)
        assertEquals("11:30", turn.courses[0].reminderEndTime)
        assertEquals(5, turn.courses[1].time.startNode)
        assertEquals("14:30", turn.courses[1].reminderStartTime)
        assertEquals("17:30", turn.courses[1].reminderEndTime)
        assertEquals(9, turn.courses[2].time.startNode)
        assertEquals("19:00", turn.courses[2].reminderStartTime)
        assertEquals("22:00", turn.courses[2].reminderEndTime)
    }

    @Test
    fun `snaps exact period clock matches to periods while keeping non-standard exact clock ranges`() {
        val profile = TermTimingProfile(
            termStartDate = "2026-03-02",
            slotTimes = listOf(
                ClassSlotTime(1, 1, "08:00", "08:45"),
                ClassSlotTime(2, 2, "08:55", "09:40"),
                ClassSlotTime(3, 3, "10:00", "10:45"),
                ClassSlotTime(4, 4, "10:55", "11:40"),
                ClassSlotTime(9, 9, "19:00", "19:45"),
                ClassSlotTime(10, 10, "19:55", "20:40"),
            ),
        )
        val raw = """
            {
              "reply": "ok",
              "status": "draft",
              "courses": [
                { "title": "高等数学", "weeks": [1], "time": { "dayOfWeek": 1, "startTime": "08:00", "endTime": "09:40" } },
                { "title": "早读小节", "weeks": [1], "time": { "dayOfWeek": 2, "startTime": "08:00", "endTime": "08:45" } },
                { "title": "操作系统实验", "weeks": [15], "time": { "dayOfWeek": 3, "startTime": "08:30", "endTime": "11:30" } },
                { "title": "晚间实验", "weeks": [15], "time": { "dayOfWeek": 4, "startTime": "19:00", "endTime": "22:00" } }
              ]
            }
        """.trimIndent()
        val parsed = parseAiScheduleTurn("导入", raw)
        val normalized = normalizeAiCoursesWithTimingProfile(parsed.courses, profile)

        assertEquals(1, normalized[0].time.startNode)
        assertEquals(2, normalized[0].time.endNode)
        assertEquals(null, normalized[0].reminderStartTime)
        assertEquals(null, normalized[0].reminderEndTime)

        assertEquals(1, normalized[1].time.startNode)
        assertEquals(1, normalized[1].time.endNode)
        assertEquals(null, normalized[1].reminderStartTime)
        assertEquals(null, normalized[1].reminderEndTime)

        assertEquals(1, normalized[2].time.startNode)
        assertEquals(4, normalized[2].time.endNode)
        assertEquals("08:30", normalized[2].reminderStartTime)
        assertEquals("11:30", normalized[2].reminderEndTime)

        assertEquals(9, normalized[3].time.startNode)
        assertEquals(10, normalized[3].time.endNode)
        assertEquals("19:00", normalized[3].reminderStartTime)
        assertEquals("22:00", normalized[3].reminderEndTime)
    }

    @Test
    fun `preserves open-ended clarification question with zero or one option`() {
        val raw = """
            {
              "reply": "表格中只看到了班级「计科 12405、6」，缺少课程名称。",
              "status": "clarification",
              "courses": [],
              "question": {
                "text": "请问这门课的课程名称是什么？",
                "options": ["计科 12405、6"],
                "multiple": false
              }
            }
        """.trimIndent()
        val turn = parseAiScheduleTurn("解析", raw)
        assertEquals(false, turn.updatesDraft)
        assertEquals("请问这门课的课程名称是什么？", turn.question?.text)
        assertEquals(listOf("计科 12405、6"), turn.question?.options)
    }

    @Test
    fun `extracts tables and paragraphs from docx, pptx, and xlsx archives`() {
        val docx = buildZipBytes(
            "word/document.xml" to """
                <w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main">
                  <w:body>
                    <w:p><w:r><w:t>15-16周实验安排</w:t></w:r></w:p>
                    <w:tbl>
                      <w:tr>
                        <w:tc><w:p><w:r><w:t>时间</w:t></w:r></w:p></w:tc>
                        <w:tc><w:p><w:r><w:t>星期一</w:t></w:r></w:p></w:tc>
                      </w:tr>
                      <w:tr>
                        <w:tc><w:p><w:r><w:t>19:00-22:00</w:t></w:r></w:p></w:tc>
                        <w:tc><w:p><w:r><w:t>计科 12405、6</w:t></w:r></w:p></w:tc>
                      </w:tr>
                    </w:tbl>
                  </w:body>
                </w:document>
            """.trimIndent(),
        )
        val docxText = extractFixture(docx, AiDocumentKind.Docx)
        assertTrue(docxText.contains("15-16周实验安排"))
        assertTrue(docxText.contains("| 19:00-22:00 | 计科 12405、6 |"))

        val pptx = buildZipBytes(
            "ppt/slides/slide1.xml" to """
                <p:sld xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main" xmlns:p="http://schemas.openxmlformats.org/presentationml/2006/main">
                  <p:cSld><p:spTree><p:sp><p:txBody><a:p><a:r><a:t>计算机网络 1-16周 周二 3-4节</a:t></a:r></a:p></p:txBody></p:sp></p:spTree></p:cSld>
                </p:sld>
            """.trimIndent(),
        )
        val pptxText = extractFixture(pptx, AiDocumentKind.Pptx)
        assertTrue(pptxText.contains("Slide 1"))
        assertTrue(pptxText.contains("计算机网络 1-16周 周二 3-4节"))

        val xlsx = buildZipBytes(
            "xl/sharedStrings.xml" to """
                <sst><si><t>操作系统</t></si><si><t>周三 1-2节</t></si></sst>
            """.trimIndent(),
            "xl/worksheets/sheet1.xml" to """
                <worksheet><sheetData><row><c t="s"><v>0</v></c><c t="s"><v>1</v></c></row></sheetData></worksheet>
            """.trimIndent(),
        )
        val xlsxText = extractFixture(xlsx, AiDocumentKind.Xlsx)
        assertTrue(xlsxText.contains("| 操作系统 | 周三 1-2节 |"))
    }

    @Test fun `office documents keep empty weekday columns and numeric slide order`() {
        val sheet = buildZipBytes("xl/worksheets/sheet1.xml" to
            """<worksheet><row><c r="A2"><v>1</v></c><c r="C2" t="inlineStr"><is><t>英语</t></is></c></row></worksheet>""")
        assertTrue(extractFixture(sheet, AiDocumentKind.Xlsx).contains("| 1 |  | 英语 |"))
        val slides = buildZipBytes(
            "ppt/slides/slide10.xml" to "<p><t>Late</t></p>",
            "ppt/slides/slide2.xml" to "<tbl><tr><tc><p><t>First</t></p></tc><tc><p><t>Second</t></p></tc></tr></tbl>",
        )
        val result = extractFixture(slides, AiDocumentKind.Pptx)
        assertTrue(result.contains("| First | Second |"))
        assertTrue(result.indexOf("First") < result.indexOf("Late"))
    }

    @Test fun `office extraction bounds aggregate sheet data and page count before parsing`() {
        fun sheets(count: Int, text: String) = buildZipBytes(*Array(count) { "xl/worksheets/sheet${it+1}.xml" to text })
        val sheet = "<worksheet><row><c><v>Math</v></c></row></worksheet>"
        assertTrue(extractFixture(sheets(512, sheet), AiDocumentKind.Xlsx).contains("Sheet 512"))
        for (archive in listOf(sheets(513, sheet), sheets(5, sheet + " ".repeat(5 * 1024 * 1024)))) {
            val error = runCatching { extractFixture(archive, AiDocumentKind.Xlsx) }.exceptionOrNull()
            assertEquals(R.string.ai_error_document_complex, (error as AiImportException).messageRes)
        }
    }

    private fun extractFixture(bytes: ByteArray, kind: AiDocumentKind): String {
        val file = java.io.File.createTempFile("ai-office-test", ".zip")
        try {
            file.writeBytes(bytes)
            return java.util.zip.ZipFile(file).use { extractOfficeText(it, kind) }
        } finally {
            file.delete()
        }
    }

    private fun buildZipBytes(vararg entries: Pair<String, String>): ByteArray {
        val out = java.io.ByteArrayOutputStream()
        java.util.zip.ZipOutputStream(out).use { zip ->
            entries.forEach { (name, content) ->
                zip.putNextEntry(java.util.zip.ZipEntry(name))
                zip.write(content.toByteArray(Charsets.UTF_8))
                zip.closeEntry()
            }
        }
        return out.toByteArray()
    }

    private fun quoteJson(value: String): String =
        buildString {
            append('"')
            value.forEach { char ->
                when (char) {
                    '\\' -> append("\\\\")
                    '"' -> append("\\\"")
                    '\n' -> append("\\n")
                    '\r' -> append("\\r")
                    '\t' -> append("\\t")
                    else -> append(char)
                }
            }
            append('"')
        }
}
