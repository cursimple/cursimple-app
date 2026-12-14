package com.x500x.cursimple.app

import android.content.res.Configuration
import android.os.LocaleList
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.test.platform.app.InstrumentationRegistry
import com.x500x.cursimple.app.theme.ClassScheduleTheme
import com.x500x.cursimple.core.data.ThemeAccent
import com.x500x.cursimple.core.data.ThemeMode
import com.x500x.cursimple.core.kernel.model.CourseItem
import com.x500x.cursimple.core.kernel.model.CourseTimeSlot
import com.x500x.cursimple.feature.schedule.CourseDetailDialog
import com.x500x.cursimple.feature.schedule.ScheduleImportOrigin
import com.x500x.cursimple.feature.schedule.R as ScheduleR
import org.junit.Rule
import org.junit.Test
import java.io.File
import java.time.LocalDate
import java.util.Locale

class CourseDetailSourceUiTest {
    @get:Rule val compose = createComposeRule()
    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext
    private val zhContext by lazy {
        context.createConfigurationContext(
            Configuration(context.resources.configuration).apply {
                setLocales(LocaleList(Locale.SIMPLIFIED_CHINESE))
            },
        )
    }

    @Composable
    private fun ZhTheme(dark: Boolean = false, accent: ThemeAccent = ThemeAccent.Green, content: @Composable () -> Unit) {
        CompositionLocalProvider(
            LocalContext provides zhContext,
            LocalConfiguration provides zhContext.resources.configuration,
            LocalResources provides zhContext.resources,
        ) {
            ClassScheduleTheme(if (dark) ThemeMode.Dark else ThemeMode.Light, accent, content = content)
        }
    }

    private fun capture(name: String) {
        compose.waitForIdle()
        ScreenshotCapture.save(
            ScreenshotCapture.take(),
            File(context.filesDir, "course-detail-qa/$name.png"),
        )
    }

    @Test fun distinguishesPluginImportGenericImportAndManualEdited() {
        val pluginCourse = CourseItem(
            id = "plugin-1",
            title = "数据结构",
            teacher = "张老师",
            location = "C204",
            weeks = listOf(1, 3, 5, 7, 9),
            time = CourseTimeSlot(dayOfWeek = 2, startNode = 1, endNode = 2),
        )
        val editedPluginCourse = CourseItem(
            id = "plugin-edited",
            title = "操作系统",
            teacher = "陈老师",
            location = "东16-B-201",
            weeks = listOf(1, 2, 3, 4, 5),
            time = CourseTimeSlot(dayOfWeek = 2, startNode = 1, endNode = 2),
        )
        compose.setContent {
            ZhTheme {
                CourseDetailDialog(
                    courses = listOf(pluginCourse, editedPluginCourse),
                    timingProfile = null,
                    visibleWeekNumber = 5,
                    currentWeekNumber = 5,
                    isManual = { it.id == editedPluginCourse.id },
                    isPluginOverride = { it.id == editedPluginCourse.id },
                    sourceName = "长江大学",
                    importOrigin = ScheduleImportOrigin.Plugin,
                    targetDate = LocalDate.of(2026, 9, 29),
                    termStartDate = LocalDate.of(2026, 9, 1),
                    onDismiss = {},
                    onSetReminder = {},
                    onDelete = {},
                )
            }
        }
        compose.onNodeWithTag("course-detail-source-row")
            .assertIsDisplayed()
            .assertTextContains("插件导入（长江大学）", substring = true)
        capture("source-plugin-import")

        compose.onNodeWithContentDescription(zhContext.getString(ScheduleR.string.schedule_same_slot_next))
            .performClick()
        compose.onNodeWithTag("course-detail-source-row")
            .assertIsDisplayed()
            .assertTextContains("手动修改", substring = true)
        capture("source-manual-edited")
    }

    @Test fun genericImportShowsGenericOriginClearly() {
        val genericCourse = CourseItem(
            id = "generic-1",
            title = "大学物理",
            teacher = "刘老师",
            location = "综合楼 A108",
            weeks = listOf(1, 2, 3, 4, 5, 6),
            time = CourseTimeSlot(dayOfWeek = 3, startNode = 3, endNode = 4),
        )
        compose.setContent {
            ZhTheme {
                CourseDetailDialog(
                    courses = listOf(genericCourse),
                    timingProfile = null,
                    visibleWeekNumber = 4,
                    currentWeekNumber = 4,
                    isManual = { false },
                    sourceName = "清华大学",
                    importOrigin = ScheduleImportOrigin.Generic,
                    targetDate = LocalDate.of(2026, 9, 23),
                    termStartDate = LocalDate.of(2026, 9, 1),
                    onDismiss = {},
                    onSetReminder = {},
                    onDelete = {},
                )
            }
        }
        compose.onNodeWithTag("course-detail-source-row")
            .assertIsDisplayed()
            .assertTextContains("通用导入（清华大学）", substring = true)
        compose.onNode(
            hasAnyAncestor(hasTestTag("course-detail-facts")) and hasText("周三 第 3-4 节"),
        ).assertIsDisplayed()
        capture("source-generic-import")
    }

    @Test fun manualSourceStaysVisibleOnHolidayAndWithoutTermStart() {
        val manualCourse = CourseItem(
            id = "manual-holiday",
            title = "算法设计",
            teacher = "王老师",
            location = "综合楼 B301",
            weeks = listOf(1, 2, 3, 4),
            time = CourseTimeSlot(dayOfWeek = 4, startNode = 1, endNode = 2),
        )
        compose.setContent {
            ZhTheme(dark = true, accent = ThemeAccent.Purple) {
                CourseDetailDialog(
                    courses = listOf(manualCourse),
                    timingProfile = null,
                    visibleWeekNumber = null,
                    isManual = { true },
                    dayIsHoliday = true,
                    targetDate = LocalDate.of(2026, 10, 1),
                    onDismiss = {},
                    onSetReminder = {},
                    onDelete = {},
                )
            }
        }
        compose.onNodeWithTag("course-detail-source-row")
            .assertIsDisplayed()
            .assertTextContains(zhContext.getString(ScheduleR.string.schedule_source_manual), substring = true)
        compose.onNode(
            hasAnyAncestor(hasTestTag("course-detail-facts")) and hasText("周四 第 1-2 节"),
        ).assertIsDisplayed()
        capture("source-manual-added-dark")
    }
}
