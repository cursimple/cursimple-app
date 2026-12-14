package com.x500x.cursimple.app.ai

import com.x500x.cursimple.core.kernel.model.ClassSlotTime
import com.x500x.cursimple.core.kernel.model.CourseItem
import com.x500x.cursimple.core.kernel.model.CourseTimeSlot
import com.x500x.cursimple.core.kernel.model.TermTimingProfile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AiImportComparisonTest {
    private val math = CourseItem(
        "manual-math", "高等数学（Ａ）",
        time = CourseTimeSlot(1, 1, 2), weeks = listOf(1, 2),
    )

    @Test fun `same class is checked by week irrespective of id and punctuation`() {
        val candidate = math.copy(
            id = "image-math", title = "高等数学 A", weeks = (1..4).toList(),
            weekLocations = mapOf(1 to "A201", 3 to "B305"),
        )
        val lab = candidate.copy(id = "image-lab", title = "物理实验", time = CourseTimeSlot(4, 1, 2))
        val rows = compareAiImport(listOf(candidate, lab), listOf(math), null, 4)

        assertEquals(listOf(AiImportMatch.Missing, AiImportMatch.Missing, AiImportMatch.AlreadyPresent), rows.map { it.match })
        assertEquals(listOf(3, 4), rows.first().course.weeks)
        assertEquals(mapOf(3 to "B305"), rows.first().course.weekLocations)
        assertEquals(lab, rows[1].course)
        assertEquals(listOf(1, 2), rows.last().course.weeks)
    }

    @Test fun `same names on another day or at distinct exact clock times are separate`() {
        val morning = math.copy(reminderStartTime = "08:00", reminderEndTime = "08:20")
        val later = morning.copy(id = "later", reminderStartTime = "08:30", reminderEndTime = "08:50")
        val tomorrow = morning.copy(id = "tomorrow", time = CourseTimeSlot(2, 1, 2))
        val differentWeek = morning.copy(id = "week-three", weeks = listOf(3))
        val rows = compareAiImport(listOf(later, tomorrow, differentWeek), listOf(morning), null, 4)
        assertEquals(List(3) { AiImportMatch.Missing }, rows.map { it.match })
    }

    @Test fun `same clock match and uncertain variants remain separate review groups`() {
        val timing = TermTimingProfile("2026-09-07", listOf(ClassSlotTime(1, 2, "08:00", "09:35")))
        val candidate = math.copy(id = "candidate", reminderStartTime = "08:00", reminderEndTime = "09:35")
        val typo = candidate.copy(id = "typo", title = "高等数穴 A")
        val differentRoom = candidate.copy(id = "different-room", location = "B305")
        val results = compareAiImport(listOf(candidate, typo, differentRoom), listOf(math.copy(location = "A101")), timing, 4)
        assertEquals(
            mapOf("candidate" to AiImportMatch.AlreadyPresent, "typo" to AiImportMatch.PossibleDuplicate,
                "different-room" to AiImportMatch.PossibleDuplicate),
            results.associate { it.course.id to it.match },
        )
    }

    @Test fun `short course name on the same slot needs review instead of silently matching`() {
        val proposed = math.copy(id = "short-title", title = "高数")
        val results = compareAiImport(listOf(proposed), listOf(math.copy(title = "高等数学")), null, 4)
        assertEquals(AiImportMatch.PossibleDuplicate, results.single().match)
    }

    @Test fun `weekly titles and all week courses participate in comparison`() {
        val stored = math.copy(weeks = emptyList(), weekTitles = mapOf(2 to "线性代数"))
        val candidate = math.copy(id = "image", weeks = emptyList())
        val results = compareAiImport(listOf(candidate), listOf(stored), null, 4)
        assertEquals(listOf(2), results.first().course.weeks)
        assertEquals(listOf(1, 3, 4), results.last().course.weeks)
    }

    @Test fun `one draft does not preselect the same occurrence twice or count a removed course as saved`() {
        val candidate = math.copy(id = "first")
        val repeated = candidate.copy(id = "second", title = "高等数学 A")
        val results = compareAiImport(listOf(candidate, repeated), listOf(math.copy(hidden = true)), null, 4)
        assertEquals(listOf(AiImportMatch.Missing, AiImportMatch.PossibleDuplicate), results.map { it.match })
    }

    @Test fun `an attached timetable can be compared without offering a save`() {
        val intent = aiChatIntent("帮我核对这张课表，只检查漏了哪些，不导入", emptyList(), newAttachment = true)
        assertTrue(intent.comparisonOnly)
        assertTrue(intent.canDraft)
        assertEquals(aiImportTools, intent.tools)
        assertFalse(aiChatIntent("对照这张图，看看有没有漏课，帮我补上", emptyList(), newAttachment = true).comparisonOnly)
        assertFalse(aiChatIntent("不要核对这张课表", emptyList(), newAttachment = true).canDraft)
    }
}
