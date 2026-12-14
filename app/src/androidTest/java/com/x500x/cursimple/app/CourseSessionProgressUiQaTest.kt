package com.x500x.cursimple.app

import android.content.res.Configuration
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.Density
import com.x500x.cursimple.app.theme.ClassScheduleTheme
import com.x500x.cursimple.core.data.ThemeMode
import com.x500x.cursimple.core.kernel.model.*
import com.x500x.cursimple.feature.schedule.CourseDetailDialog
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.time.LocalDate
import java.util.Locale
import kotlin.math.abs

/** In-memory details only; no saved courses or system state are modified. */
class CourseSessionProgressUiQaTest {
    @get:Rule val compose = createComposeRule()
    private val start = LocalDate.of(2026, 9, 7)
    private val monday = CourseItem(
        id = "monday",
        title = "算法与数据结构",
        teacher = "张老师",
        location = "信息楼 302",
        weeks = (1..18).toList(),
        time = CourseTimeSlot(1, 1, 2),
    )
    private val friday = monday.copy(id = "friday", time = CourseTimeSlot(5, 3, 4))

    private fun assertSamePillHeight(withCountdown: Boolean = false) {
        val status = compose.onNodeWithTag("course-status-chip").assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        val progress = compose.onNodeWithTag("course-session-progress").assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        assertTrue(
            "Header pills must match height: status=${status.height}px, progress=${progress.height}px",
            abs(status.height - progress.height) <= 1f,
        )
        if (withCountdown) {
            val badge = compose.onNodeWithTag("course-session-countdown").assertIsDisplayed().fetchSemanticsNode().boundsInRoot
            assertTrue(
                "Countdown pill must match height: status=${status.height}px, badge=${badge.height}px",
                abs(status.height - badge.height) <= 1f,
            )
        } else {
            compose.onNodeWithTag("course-session-countdown").assertDoesNotExist()
        }
    }

    @androidx.compose.runtime.Composable
    private fun InChinese(content: @androidx.compose.runtime.Composable () -> Unit) {
        val base = LocalContext.current
        val config = Configuration(LocalConfiguration.current).apply { setLocale(Locale.SIMPLIFIED_CHINESE) }
        val zhCtx = base.createConfigurationContext(config)
        CompositionLocalProvider(
            LocalContext provides zhCtx,
            LocalConfiguration provides config,
            LocalResources provides zhCtx.resources,
            content = content,
        )
    }

    @Test fun headingShowsTheSelectedSessionAcrossSameNamedWeekdayArrangements() {
        compose.setContent {
            InChinese {
                ClassScheduleTheme(ThemeMode.Light) {
                    CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, 1.3f)) {
                        CourseDetailDialog(listOf(friday), timingProfile = null, visibleWeekNumber = 1,
                            isManual = { true }, targetDate = start.plusDays(4), existingCourses = listOf(monday, friday),
                            termStartDate = start, onDismiss = {}, onSetReminder = {}, onDelete = {})
                    }
                }
            }
        }
        compose.onNodeWithTag("course-session-progress").assertIsDisplayed().assertTextContains("2/36", substring = true)
        assertSamePillHeight(withCountdown = false)
    }

    @Test fun movedCourseCountsAtTheNewPosition() {
        val moved = monday.copy(time = CourseTimeSlot(4, 5, 6))
        val move = TemporaryScheduleOverride("move", TemporaryScheduleOverrideType.MoveCourse, sourceDate = start.toString(),
            targetDate = start.plusDays(3).toString(), moveCourseId = monday.id, moveToStartNode = 5, moveToEndNode = 6)
        compose.setContent {
            ClassScheduleTheme(ThemeMode.Dark) {
                CourseDetailDialog(listOf(moved), timingProfile = null, visibleWeekNumber = 1,
                    isManual = { true }, targetDate = start.plusDays(3), existingCourses = listOf(monday), termStartDate = start,
                    temporaryScheduleOverrides = listOf(move), onDismiss = {}, onSetReminder = {}, onDelete = {})
            }
        }
        compose.onNodeWithTag("course-session-progress").assertIsDisplayed().assertTextContains("1/18", substring = true)
        assertSamePillHeight(withCountdown = false)
    }

    @Test fun secondToLastSessionRendersEnlargedWithMatchingPillHeight() {
        compose.setContent {
            InChinese {
                ClassScheduleTheme(ThemeMode.Light) {
                    CourseDetailDialog(listOf(monday), timingProfile = null, visibleWeekNumber = 18,
                        isManual = { true }, targetDate = start.plusWeeks(17),
                        existingCourses = listOf(monday, friday), termStartDate = start,
                        onDismiss = {}, onSetReminder = {}, onDelete = {})
                }
            }
        }
        compose.onNodeWithTag("course-session-progress").assertIsDisplayed().assertTextContains("35/36", substring = true)
        compose.onNodeWithTag("course-session-countdown").assertIsDisplayed().assertTextContains("倒数第二节", substring = true)
        assertSamePillHeight(withCountdown = true)
    }

    @Test fun finalWeekLightRendersEnlargedRedSessionCount() {
        compose.setContent {
            InChinese {
                ClassScheduleTheme(ThemeMode.Light) {
                    CourseDetailDialog(listOf(friday), timingProfile = null, visibleWeekNumber = 18,
                        isManual = { true }, targetDate = start.plusWeeks(17).plusDays(4),
                        existingCourses = listOf(monday, friday), termStartDate = start,
                        onDismiss = {}, onSetReminder = {}, onDelete = {})
                }
            }
        }
        compose.onNodeWithTag("course-session-progress").assertIsDisplayed().assertTextContains("36/36", substring = true)
        compose.onNodeWithTag("course-session-countdown").assertIsDisplayed().assertTextContains("最后一节", substring = true)
        assertSamePillHeight(withCountdown = true)
    }

    @Test fun finalWeekRendersEnlargedRedSessionCount() {
        compose.setContent {
            InChinese {
                ClassScheduleTheme(ThemeMode.Dark) {
                    CourseDetailDialog(listOf(friday), timingProfile = null, visibleWeekNumber = 18,
                        isManual = { true }, targetDate = start.plusWeeks(17).plusDays(4),
                        existingCourses = listOf(monday, friday), termStartDate = start,
                        onDismiss = {}, onSetReminder = {}, onDelete = {})
                }
            }
        }
        compose.onNodeWithTag("course-session-progress").assertIsDisplayed().assertTextContains("36/36", substring = true)
        compose.onNodeWithTag("course-session-countdown").assertIsDisplayed().assertTextContains("最后一节", substring = true)
        assertSamePillHeight(withCountdown = true)
    }
}
