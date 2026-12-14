package com.x500x.cursimple.app

import android.content.res.Configuration
import android.os.LocaleList
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.x500x.cursimple.app.theme.ClassScheduleTheme
import com.x500x.cursimple.core.data.ThemeAccent
import com.x500x.cursimple.core.data.ThemeMode
import com.x500x.cursimple.core.data.term.TermProfile
import com.x500x.cursimple.core.kernel.model.CourseItem
import com.x500x.cursimple.core.kernel.model.CourseTimeSlot
import com.x500x.cursimple.feature.schedule.CourseTermStat
import com.x500x.cursimple.feature.schedule.TermStats
import com.x500x.cursimple.feature.schedule.TermStatsContent
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.time.LocalDate
import java.util.Locale

@RunWith(AndroidJUnit4::class)
class PolishedUiSweepQaTest {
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
        val resultRegistryOwner = checkNotNull(androidx.activity.compose.LocalActivityResultRegistryOwner.current)
        CompositionLocalProvider(
            androidx.activity.compose.LocalActivityResultRegistryOwner provides resultRegistryOwner,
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
            File(context.filesDir, "ui-polish-qa/$name.png"),
        )
    }

    @Test fun capturePolishedScreensInLightAndDark() {
        val page = mutableStateOf(0)
        val dark = mutableStateOf(false)
        val sampleTerms = listOf(
            TermProfile(id = "t1", name = "2025-2026 第二学期", termStartDate = "2026-02-23"),
            TermProfile(id = "t2", name = "2025-2026 第一学期", termStartDate = "2025-09-01"),
            TermProfile(id = "t3", name = "2024-2025 第二学期", termStartDate = "2025-02-24", archived = true),
        )
        val sampleStats = TermStats(
            totalSessions = 128,
            doneSessions = 74,
            perWeek = listOf(8, 10, 10, 12, 10, 8, 9, 11, 10, 8, 8, 8, 6, 4, 4, 2),
            weekCourses = List(16) { listOf("高等数学", "数据结构与算法") },
            courses = listOf(
                CourseTermStat("高等数学", 32, 20),
                CourseTermStat("数据结构与算法", 28, 18),
                CourseTermStat("计算机网络", 24, 14),
                CourseTermStat("大学英语", 20, 12),
            ),
            perDay = listOf(24, 22, 28, 26, 20, 4, 4),
            dayCourses = List(7) { listOf("高等数学", "计算机网络") },
            earlyMorningSessions = 22,
            eveningSessions = 14,
            attended = 68,
            missed = 2,
            leave = 4,
        )
        val sampleCourses = listOf(
            CourseItem("c1", "高等数学", "李老师", "教一-201", time = CourseTimeSlot(1, 1, 2), weeks = (1..16).toList()),
            CourseItem("c2", "数据结构", "王老师", "信息楼-305", time = CourseTimeSlot(2, 3, 4), weeks = (1..16).toList()),
        )

        compose.setContent {
            ZhTheme(dark = dark.value, accent = if (dark.value) ThemeAccent.Purple else ThemeAccent.Green) {
                when (page.value) {
                    0 -> TermManagementScreen(
                        state = TermProfileUiState(terms = sampleTerms, activeTermId = "t1"),
                        onBack = {},
                        onCreate = { _, _ -> },
                        onRename = { _, _ -> },
                        onSetStartDate = { _, _ -> },
                        onActivate = {},
                        onDelete = {},
                        modifier = Modifier.fillMaxSize(),
                    )
                    1 -> ClearScheduleSheet(
                        manualCourses = listOf(sampleCourses[0]),
                        importedCourses = listOf(sampleCourses[1]),
                        onConfirm = {},
                        onDismiss = {},
                    )
                    2 -> WeekPickerSheet(
                        totalWeeks = 20,
                        derivedWeeks = 18,
                        selectedWeek = 6,
                        currentWeek = 4,
                        termStart = LocalDate.of(2026, 2, 23),
                        onSelectWeek = {},
                        onSetSelectedAsCurrent = {},
                        onDismiss = {},
                    )
                    3 -> androidx.compose.material3.Surface(
                        modifier = Modifier.fillMaxSize(),
                        color = androidx.compose.material3.MaterialTheme.colorScheme.background,
                    ) {
                        TermStatsContent(
                            stats = sampleStats,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                    else -> AllExtensionsScreen(
                        entries = listOf(
                            "ext1" to "校园通知与作业组件",
                            "ext2" to "教务成绩查询组件",
                            "ext3" to "图书馆借阅提醒组件",
                        ),
                        current = "ext1",
                        onOpen = {},
                        onBack = {},
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
        }

        capture("term-management-light")

        compose.runOnIdle { dark.value = true }
        capture("term-management-dark")

        compose.runOnIdle { dark.value = false; page.value = 1 }
        capture("clear-schedule-sheet-light")

        compose.runOnIdle { page.value = 2 }
        capture("week-picker-sheet-light")

        compose.runOnIdle { dark.value = true; page.value = 3 }
        capture("term-stats-dark")

        compose.runOnIdle { dark.value = false; page.value = 4 }
        capture("all-extensions-light")
    }
}
