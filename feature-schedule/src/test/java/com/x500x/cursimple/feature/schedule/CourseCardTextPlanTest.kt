package com.x500x.cursimple.feature.schedule

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Prioritize title, location and annotation using supplied measured line bottoms. */
class CourseCardTextPlanTest {

    private fun bottoms(lines: Int, lineHeight: Float) = List(lines) { (it + 1) * lineHeight }

    private fun plan(
        height: Float,
        titleLines: Int = 1,
        locationLines: Int = 1,
        badgeHeight: Float = 0f,
    ) = courseCardTextPlan(
        availableHeight = height,
        titleLineBottoms = bottoms(titleLines, 40f),
        locationLineBottoms = bottoms(locationLines, 30f),
        badgeHeight = badgeHeight,
    )

    @Test
    fun `空间够时课名与地点都完整显示`() {
        val result = plan(height = 200f, titleLines = 2, locationLines = 2)

        assertTrue(result.titleComplete)
        assertEquals(2, result.titleLines)
        assertTrue(result.showLocation)
        assertTrue(result.locationComplete)
    }

    @Test
    fun `放得下几行课名就显示几行，一行都不浪费`() {
        // Measured heights admit five title lines rather than estimating four from font size.
        val result = plan(height = 202f, titleLines = 6)

        assertEquals(5, result.titleLines)
        assertFalse(result.titleComplete)
    }

    @Test
    fun `课名没显示完就不再排地点`() {
        val result = plan(height = 100f, titleLines = 4)

        assertFalse(result.titleComplete)
        assertFalse(result.showLocation)
    }

    @Test
    fun `地点放不全时显示放得下的那几行`() {
        // Remaining height admits two of three location lines.
        val result = plan(height = 140f, titleLines = 2, locationLines = 3)

        assertTrue(result.showLocation)
        assertEquals(2, result.locationLines)
        assertFalse(result.locationComplete)
    }

    @Test
    fun `剩余高度不够一行地点时不显示地点`() {
        val result = plan(height = 100f, titleLines = 2, locationLines = 1)

        assertFalse(result.showLocation)
    }

    @Test
    fun `正好放得下时不因像素误差丢掉一行`() {
        val result = plan(height = 119.7f, titleLines = 3)

        assertEquals(3, result.titleLines)
        assertTrue(result.titleComplete)
    }

    @Test
    fun `地点完整后有空间才显示教师，徽章排在教师之后`() {
        val result = courseCardTextPlan(
            availableHeight = 180f,
            titleLineBottoms = bottoms(1, 40f),
            locationLineBottoms = bottoms(1, 30f),
            teacherLineBottoms = bottoms(1, 24f),
            badgeHeight = 30f,
            locationGap = 8f,
        )

        assertTrue(result.showLocation)
        assertTrue(result.showTeacher)
        assertTrue(result.teacherComplete)
        assertTrue(result.showBadges)
    }

    @Test
    fun `教师放不下时不抢占课名和地点`() {
        val result = courseCardTextPlan(
            availableHeight = 78f,
            titleLineBottoms = bottoms(1, 40f),
            locationLineBottoms = bottoms(1, 30f),
            teacherLineBottoms = bottoms(1, 24f),
            badgeHeight = 0f,
            locationGap = 8f,
        )

        assertTrue(result.titleComplete)
        assertTrue(result.locationComplete)
        assertFalse(result.showTeacher)
    }

    @Test
    fun `附注排在地点之后，前面没显示完就不显示`() {
        val cramped = plan(height = 140f, titleLines = 2, locationLines = 3, badgeHeight = 30f)
        assertFalse(cramped.showBadges)

        val roomy = plan(height = 200f, titleLines = 2, locationLines = 1, badgeHeight = 30f)
        assertTrue(roomy.showBadges)
    }

    @Test
    fun `不显示地点时附注直接排在课名下面`() {
        val result = courseCardTextPlan(
            availableHeight = 80f,
            titleLineBottoms = bottoms(1, 40f),
            locationLineBottoms = emptyList(),
            badgeHeight = 30f,
        )

        assertFalse(result.showLocation)
        assertTrue(result.locationComplete)
        assertTrue(result.showBadges)
    }

    @Test
    fun `再挤也要给课名留一行`() {
        val result = plan(height = 4f, titleLines = 5)

        assertEquals(1, result.titleLines)
    }

    @Test
    fun `格子里的地点在楼名和房间号之间补上连字符`() {
        assertEquals("@东-16-B-103", cardLocationText("@东16-B-103"))
        assertEquals("@实验东-5教-101", cardLocationText("@实验东5教101"))
        // Preserve existing room separators.
        assertEquals("@东-16-B-103", cardLocationText("@东-16-B-103"))
        assertEquals("@LA BB203", cardLocationText("@LA BB203"))
    }

    private fun wrap(text: String, maxWidth: Int) =
        wrapByCharacter(text, maxWidth) { it.codePointCount(0, it.length) * 10 }

    @Test
    fun `地点按字符塞满一行再换行，不按词整块挪`() {
        // Character wrapping does not move a whole room token onto the next line.
        assertEquals("@东-16-\nB-103", wrap("@东-16-B-103", maxWidth = 60))
    }

    @Test
    fun `地点只超出一点时略缩字号，超出太多就不缩`() {
        assertEquals(null, nearFitLocationScale(textWidth = 80, maxWidth = 80))
        assertEquals(0.95f, nearFitLocationScale(textWidth = 80, maxWidth = 77)!!, 0.001f)
        assertEquals(null, nearFitLocationScale(textWidth = 100, maxWidth = 80))
    }

    @Test
    fun `窄列里房间号不被拦腰切断，优先在连字符处换行`() {
        assertEquals("@东-13\n-C-\n315", wrap("@东-13-C-315", maxWidth = 50))
        // A token that cannot fit on any line still splits by character without losing text.
        val tight = wrap("@东-13-C-315", maxWidth = 20)
        assertEquals("@东-13-C-315", tight.replace("\n", ""))
        assertTrue(tight.lines().all { it.length <= 2 })
    }

    @Test
    fun `一行放得下时原样返回`() {
        assertEquals("@东-16", wrap("@东-16", maxWidth = 60))
    }

    @Test
    fun `连一个字都放不下时每行至少一个字`() {
        assertEquals("东\n1", wrap("东1", maxWidth = 5))
    }

    @Test
    fun `高度不受限时全部显示`() {
        val result = plan(height = Float.MAX_VALUE, titleLines = 4, locationLines = 2, badgeHeight = 30f)

        assertTrue(result.titleComplete)
        assertTrue(result.locationComplete)
        assertTrue(result.showBadges)
    }

    @Test
    fun `地点间距不会挤掉标题自身能放下的行数`() {
        // 3 title lines take exactly 120px; a 12px locationGap must not cut the title down to 2 lines.
        val result = courseCardTextPlan(
            availableHeight = 120f,
            titleLineBottoms = bottoms(4, 40f),
            locationLineBottoms = bottoms(1, 30f),
            badgeHeight = 0f,
            locationGap = 12f,
        )

        assertEquals(3, result.titleLines)
        assertFalse(result.titleComplete)
        assertFalse(result.showLocation)
    }

    @Test
    fun `标题放完后再扣除地点间距计算地点行数`() {
        // 2 title lines take 80px, leaving 40px; after a 12px gap, 28px is not enough for a 30px location line.
        val tight = courseCardTextPlan(
            availableHeight = 120f,
            titleLineBottoms = bottoms(2, 40f),
            locationLineBottoms = bottoms(1, 30f),
            badgeHeight = 0f,
            locationGap = 12f,
        )
        assertTrue(tight.titleComplete)
        assertFalse(tight.showLocation)

        // With 122px, 42 - 12 = 30px fits one location line cleanly.
        val fits = courseCardTextPlan(
            availableHeight = 122f,
            titleLineBottoms = bottoms(2, 40f),
            locationLineBottoms = bottoms(1, 30f),
            badgeHeight = 0f,
            locationGap = 12f,
        )
        assertTrue(fits.titleComplete)
        assertTrue(fits.showLocation)
        assertEquals(1, fits.locationLines)
    }

    @Test
    fun `多行标题未排完时跳过后续测量，单行标题溢出仍保持完整标记`() {
        org.junit.Assert.assertFalse(titleFitsAllLines(bottoms(3, 40f), availableHeight = 90f))
        assertTrue(titleFitsAllLines(bottoms(1, 40f), availableHeight = 20f))
    }
}
