package com.x500x.cursimple.app

import android.content.res.Configuration
import android.os.LocaleList
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.platform.app.InstrumentationRegistry
import com.x500x.cursimple.app.theme.ClassScheduleTheme
import com.x500x.cursimple.core.data.DeletedCourse
import com.x500x.cursimple.core.data.ManualCourseRepository
import com.x500x.cursimple.core.data.ScheduleRepository
import com.x500x.cursimple.core.data.ThemeAccent
import com.x500x.cursimple.core.data.ThemeMode
import com.x500x.cursimple.core.data.note.CourseNote
import com.x500x.cursimple.core.data.note.CourseNoteRepository
import com.x500x.cursimple.core.data.note.noteAnchor
import com.x500x.cursimple.core.data.note.resolveCourseNotes
import com.x500x.cursimple.core.data.note.upsertCourseNote
import com.x500x.cursimple.core.kernel.model.CourseItem
import com.x500x.cursimple.core.kernel.model.CourseTimeSlot
import com.x500x.cursimple.core.kernel.model.DailySchedule
import com.x500x.cursimple.core.kernel.model.TermSchedule
import com.x500x.cursimple.feature.schedule.CourseDetailDialog
import com.x500x.cursimple.feature.schedule.CourseLibraryRoute
import com.x500x.cursimple.feature.schedule.ScheduleImportOrigin
import com.x500x.cursimple.feature.schedule.ScheduleViewModel
import com.x500x.cursimple.feature.schedule.R as ScheduleR
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import java.io.File
import java.time.LocalDate
import java.util.Locale

class CourseSessionNoteUiTest {
    @get:Rule val compose = createComposeRule()
    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext
    private val container get() = (context.applicationContext as ClassScheduleApplication).appContainer
    private val zhContext by lazy {
        context.createConfigurationContext(
            Configuration(context.resources.configuration).apply {
                setLocales(LocaleList(Locale.SIMPLIFIED_CHINESE))
            },
        )
    }

    @Composable
    private fun ZhTheme(content: @Composable () -> Unit) {
        CompositionLocalProvider(
            LocalContext provides zhContext,
            LocalConfiguration provides zhContext.resources.configuration,
            LocalResources provides zhContext.resources,
        ) {
            ClassScheduleTheme(ThemeMode.Light, ThemeAccent.Green, content = content)
        }
    }

    private fun capture(name: String) {
        compose.waitForIdle()
        ScreenshotCapture.save(
            ScreenshotCapture.take(),
            File(context.filesDir, "session-note-qa/$name.png"),
        )
    }

    @Test fun detailNoteDefaultsToCurrentSessionOnly() {
        val course = CourseItem(
            id = "math-1",
            title = "数据结构",
            teacher = "张老师",
            location = "C204",
            weeks = (1..16).toList(),
            time = CourseTimeSlot(dayOfWeek = 2, startNode = 1, endNode = 2),
        )
        var notes by mutableStateOf(emptyList<CourseNote>())
        var targetDate by mutableStateOf(LocalDate.of(2026, 10, 13))

        compose.setContent {
            ZhTheme {
                val index = resolveCourseNotes(listOf(course), notes)
                CourseDetailDialog(
                    courses = listOf(course),
                    timingProfile = null,
                    visibleWeekNumber = 6,
                    currentWeekNumber = 6,
                    isManual = { false },
                    sourceName = "长江大学",
                    importOrigin = ScheduleImportOrigin.Plugin,
                    targetDate = targetDate,
                    termStartDate = LocalDate.of(2026, 9, 7),
                    noteTextOf = { index.textOf(it.id) },
                    sessionNoteTextOf = { index.sessionTextOf(it.id, targetDate.toString()) },
                    onSaveNote = { c, text ->
                        notes = upsertCourseNote(listOf(course), notes, c, text, 1L, sessionDate = null)
                    },
                    onSaveSessionNote = { c, date, text ->
                        notes = upsertCourseNote(listOf(course), notes, c, text, 2L, sessionDate = date.toString())
                    },
                    onDismiss = {},
                    onSetReminder = {},
                    onDelete = {},
                )
            }
        }

        compose.onNodeWithTag("course-note-scope-badge")
            .performScrollTo()
            .assertIsDisplayed()
            .assertTextContains("10 月 13 日 这节课")
        compose.onNodeWithText(zhContext.getString(ScheduleR.string.schedule_action_add)).performClick()
        compose.onNodeWithTag("course-note-scope-session").assertIsDisplayed().assertIsSelected()
        compose.onNodeWithTag("course-note-input").performTextInput("交实验报告一")
        capture("detail-note-editing")
        compose.onNodeWithText(zhContext.getString(ScheduleR.string.schedule_action_save))
            .performScrollTo()
            .performClick()

        compose.onNodeWithText("交实验报告一").assertIsDisplayed()
        capture("detail-note-saved-session")

        // Next week's session does NOT carry the Oct 13 note.
        compose.runOnIdle {
            val resolved = resolveCourseNotes(listOf(course), notes)
            assertEquals("交实验报告一", resolved.sessionTextOf(course.id, "2026-10-13"))
            assertEquals("", resolved.sessionTextOf(course.id, "2026-10-20"))
            assertEquals("", resolved.textOf(course.id))
            targetDate = LocalDate.of(2026, 10, 20)
        }
        compose.onNodeWithTag("course-note-scope-badge")
            .performScrollTo()
            .assertTextContains("10 月 20 日 这节课")
        compose.onNodeWithText("交实验报告一").assertDoesNotExist()
    }

    @Test fun libraryShowsAndFiltersIndividuallyAnnotatedCourses() {
        val math = CourseItem(
            id = "c-math",
            title = "数据结构",
            teacher = "张老师",
            location = "C204",
            weeks = (1..16).toList(),
            time = CourseTimeSlot(dayOfWeek = 2, startNode = 1, endNode = 2),
        )
        val physics = CourseItem(
            id = "c-physics",
            title = "大学物理",
            teacher = "刘老师",
            location = "D210",
            weeks = (1..16).toList(),
            time = CourseTimeSlot(dayOfWeek = 3, startNode = 3, endNode = 4),
        )
        val schedule = TermSchedule(
            termId = "term-note-qa",
            updatedAt = "2026-10-01T00:00:00",
            sourcePluginId = "qa-plugin",
            sourceName = "长江大学",
            dailySchedules = listOf(
                DailySchedule(2, listOf(math)),
                DailySchedule(3, listOf(physics)),
            ),
        )
        val notesFlow = MutableStateFlow(
            listOf(
                CourseNote(anchor = math.noteAnchor(), text = "交实验报告一", updatedAt = 10L, sessionDate = "2026-10-13"),
                CourseNote(anchor = math.noteAnchor(), text = "随堂小测", updatedAt = 20L, sessionDate = "2026-10-20"),
            ),
        )
        val scheduleRepo = object : ScheduleRepository {
            override val scheduleFlow: Flow<TermSchedule?> = MutableStateFlow(schedule)
            override val lastPluginIdFlow: Flow<String> = flowOf("")
            override val lastUsernameFlow: Flow<String> = flowOf("")
            override val lastTermIdFlow: Flow<String> = flowOf("term-note-qa")
            override suspend fun saveSchedule(schedule: TermSchedule) = Unit
            override suspend fun saveLastInput(pluginId: String, username: String, termId: String) = Unit
            override suspend fun clearSchedule() = Unit
        }
        val manualRepo = object : ManualCourseRepository {
            override val manualCoursesFlow: Flow<List<CourseItem>> = MutableStateFlow(emptyList())
            override val deletedCoursesFlow: Flow<List<DeletedCourse>> = MutableStateFlow(emptyList())
            override suspend fun addCourse(course: CourseItem) = Unit
            override suspend fun addCourses(courses: List<CourseItem>) = Unit
            override suspend fun updateCourse(course: CourseItem) = Unit
            override suspend fun removeCourse(courseId: String) = Unit
            override suspend fun removeFromLibrary(termId: String, selectedIds: Set<String>, syncedCourses: List<CourseItem>) = Unit
            override suspend fun restoreCourse(courseId: String) = Unit
            override suspend fun clearDeletedCourses() = Unit
            override suspend fun replaceAll(courses: List<CourseItem>) = Unit
        }
        val noteRepo = object : CourseNoteRepository {
            override val courseNotesFlow: Flow<List<CourseNote>> = notesFlow
            override suspend fun setNote(courses: List<CourseItem>, course: CourseItem, text: String, sessionDate: String?) {
                notesFlow.value = upsertCourseNote(courses, notesFlow.value, course, text, System.currentTimeMillis(), sessionDate = sessionDate)
            }
            override suspend fun reconcile(courses: List<CourseItem>) = Unit
        }
        val viewModel = ScheduleViewModel(
            appContext = zhContext,
            scheduleRepository = scheduleRepo,
            scheduleImports = container.scheduleImports,
            pluginManager = container.pluginManager,
            reminderCoordinator = container.reminderCoordinator,
            manualCourseRepository = manualRepo,
            courseNoteRepository = noteRepo,
        )

        compose.setContent {
            ZhTheme {
                CourseLibraryRoute(viewModel = viewModel)
            }
        }

        compose.waitUntil(5_000) {
            compose.onAllNodes(androidx.compose.ui.test.hasTestTag("course-library-noted-filter"))
                .fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithTag("course-library-noted-filter")
            .assertIsDisplayed()
            .assertTextContains("已标注 1")
        compose.onNodeWithTag("course-library-notes", useUnmergedTree = true).assertIsDisplayed()
        compose.onNodeWithText("交实验报告一").assertIsDisplayed()
        compose.onNodeWithText("随堂小测").assertIsDisplayed()
        compose.onNodeWithText("大学物理").assertIsDisplayed()
        capture("library-all-with-notes")

        // Tapping "已标注 1" filters strictly to annotated courses.
        compose.onNodeWithTag("course-library-noted-filter").performClick()
        compose.onNodeWithText("数据结构").assertIsDisplayed()
        compose.onNodeWithText("交实验报告一").assertIsDisplayed()
        compose.onNodeWithText("大学物理").assertDoesNotExist()
        capture("library-filtered-noted")
    }
}
