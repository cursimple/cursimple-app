package com.x500x.cursimple.app

import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.lifecycle.ViewModelProvider
import androidx.test.espresso.Espresso
import androidx.test.platform.app.InstrumentationRegistry
import com.x500x.cursimple.app.theme.ClassScheduleTheme
import com.x500x.cursimple.core.data.AppLanguage
import com.x500x.cursimple.core.data.AppLocale
import com.x500x.cursimple.core.data.DeletedCourse
import com.x500x.cursimple.core.data.ManualCourseRepository
import com.x500x.cursimple.core.data.ScheduleRepository
import com.x500x.cursimple.core.data.ThemeAccent
import com.x500x.cursimple.core.data.ThemeMode
import com.x500x.cursimple.core.kernel.model.CourseItem
import com.x500x.cursimple.core.kernel.model.CourseTimeSlot
import com.x500x.cursimple.core.kernel.model.TermSchedule
import com.x500x.cursimple.feature.schedule.CourseLibraryRoute
import com.x500x.cursimple.feature.schedule.ScheduleViewModel
import com.x500x.cursimple.feature.schedule.ScheduleViewModelFactory
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import org.junit.Rule
import org.junit.Test
import java.io.File

@OptIn(ExperimentalTestApi::class)
class CourseLibraryFiltersUiTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()
    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext
    private val args get() = InstrumentationRegistry.getArguments()
    private val edited = MutableStateFlow(emptyList<CourseItem>())
    private val removed = MutableStateFlow(emptySet<String>())
    private val math = CourseItem("manual", "高等数学", time = CourseTimeSlot(1, 1, 2), location = "A101")
    private val ai = math.copy(id = "ai", aiRecognized = true, time = CourseTimeSlot(1, 3, 4), location = "B202")
    private val lab = "计算机组成原理与系统结构实验"
    private val courses = listOf(
        math,
        ai,
        ai.copy(id = "wed", time = CourseTimeSlot(3, 1, 2)),
        ai.copy(id = "lab", title = lab, time = CourseTimeSlot(2, 7, 8)),
        math.copy(id = "english", title = "大学英语", time = CourseTimeSlot(5, 5, 6), location = "C303"),
    )

    private fun showLibrary(language: AppLanguage = AppLanguage.English, dark: Boolean = false) {
        val container = (context.applicationContext as ClassScheduleApplication).appContainer
        val fixtureContext = AppLocale.wrap(context, language)
        val schedules = object : ScheduleRepository by container.scheduleRepository {
            override val scheduleFlow = flowOf<TermSchedule?>(null)
        }
        val manual = object : ManualCourseRepository by container.manualCourseRepository {
            override val manualCoursesFlow = flowOf(courses)
            override val deletedCoursesFlow = flowOf(emptyList<DeletedCourse>())
            override suspend fun saveEdits(courses: List<CourseItem>) {
                edited.value = courses
            }
            override suspend fun saveEditsFor(
                termId: String,
                courses: List<CourseItem>,
                allowedInsertIds: Set<String>,
            ): List<CourseItem> {
                edited.value = courses
                return courses
            }
            override suspend fun removeFromLibrary(termId: String, selectedIds: Set<String>, syncedCourses: List<CourseItem>) {
                removed.value = selectedIds
            }
        }
        compose.runOnUiThread {
            val factory = ScheduleViewModelFactory(
                appContext = fixtureContext,
                scheduleRepository = schedules,
                scheduleImports = container.scheduleImports,
                pluginManager = container.pluginManager,
                reminderCoordinator = container.reminderCoordinator,
                manualCourseRepository = manual,
            )
            val model = ViewModelProvider(compose.activity, factory)["course-filter-test", ScheduleViewModel::class.java]
            compose.activity.setContent {
                CompositionLocalProvider(
                    LocalContext provides fixtureContext,
                    LocalResources provides fixtureContext.resources,
                    LocalConfiguration provides fixtureContext.resources.configuration,
                ) {
                    ClassScheduleTheme(
                        themeMode = if (dark) ThemeMode.Dark else ThemeMode.Light,
                        themeAccent = if (dark) ThemeAccent.Blue else ThemeAccent.Green,
                    ) {
                        Surface(Modifier.fillMaxSize()) {
                            CourseLibraryRoute(viewModel = model, modifier = Modifier.safeDrawingPadding())
                        }
                    }
                }
            }
        }
        compose.waitUntilAtLeastOneExists(hasTestTag("course-library-card"), 5_000)
    }

    private fun filter(field: String) = compose.onNodeWithTag("course-filter-By$field")
    private fun option(label: String) = compose.onNode(hasTestTag("course-filter-choice") and hasText(label))
    private fun card(text: String) = compose.onNode(hasTestTag("course-library-card") and hasText(text))
    private fun apply() {
        compose.onNodeWithTag("course-filter-apply").performClick()
        compose.waitUntilDoesNotExist(hasTestTag("course-filter-apply"))
    }

    @Test
    fun editingBatchAndVariantCardsSavesOnlyTheirOwnSlots() {
        showLibrary()
        compose.onNode(hasTestTag("course-library-card") and hasText(math.title) and hasText("B202")).performClick()
        compose.onNodeWithTag("course-edit-whole").assertDoesNotExist()
        compose.onNodeWithTag("course-title-field").performTextReplacement("Calculus")
        compose.onNodeWithTag("add-course-save").performClick()
        compose.waitUntil(5_000) { edited.value.map { it.id } == listOf("ai", "wed") }
        compose.waitUntilDoesNotExist(hasTestTag("add-course-page"))
        card("A101").performClick()
        compose.onNodeWithTag("course-title-field").performTextReplacement("Geometry")
        compose.onNodeWithTag("add-course-save").performClick()
        compose.waitUntil(5_000) { edited.value.singleOrNull()?.id == "manual" }
    }

    @Test
    fun sourceAndWeekdayLimitBatchDeletionToVisibleArrangements() {
        showLibrary()
        card("A101").assertTextContains("Variant").assertTextContains("Added manually")
        compose.onNode(hasTestTag("course-library-card") and hasText(math.title) and hasText("B202")).assertTextContains("AI recognition")
        filter("Source").performClick()
        option("Added manually").assertTextContains("2")
        option("AI recognition").assertTextContains("3").performClick()
        apply()
        filter("Source").assertIsSelected().assertTextContains("AI recognition")
        card("A101").assertDoesNotExist()
        filter("Weekday").performClick()
        option("Fri").assertTextContains("0")
        option("Mon").assertTextContains("1").performClick()
        option("Tue").performClick()
        compose.onNodeWithTag("course-filter-apply").assertTextContains("Show results (2)")
        apply()
        filter("Weekday").assertTextContains("Mon").assertTextContains(" +1")
        compose.onNodeWithText("Events ", substring = true).performClick()
        filter("Source").assertDoesNotExist()
        compose.onNodeWithText("Courses ", substring = true).performClick()
        filter("Source").assertIsSelected()
        card(math.title).performTouchInput { longClick(Offset(center.x, 20f)) }
        compose.onNodeWithText("Select all").performClick()
        compose.onNodeWithText("2 selected").assertExists()
        compose.onNodeWithText("Delete selected").performClick()
        compose.onNodeWithTag("library-confirm-delete").performClick()
        compose.waitUntil(5_000) { removed.value == setOf("ai", "lab") }
    }

    @Test
    fun nameSearchCancelAndResetKeepMainSearchAndSortIndependent() {
        showLibrary()
        compose.onNodeWithTag("course-library-sort").performClick()
        compose.onNodeWithTag("course-sort-BySource").performClick()
        filter("Source").assertIsNotSelected()
        filter("Title").performClick()
        compose.onNodeWithTag("course-filter-search").performTextInput("系统")
        Espresso.closeSoftKeyboard()
        option(math.title).assertDoesNotExist()
        option(lab).performClick()
        apply()
        card(lab).assertExists()
        card(math.title).assertDoesNotExist()
        filter("Title").performClick()
        option(lab).assertIsOn()
        option("All").performClick()
        Espresso.pressBack()
        filter("Title").assertIsSelected()
        filter("Source").performClick()
        option("Added manually").performClick()
        compose.onNodeWithText("Cancel").performClick()
        filter("Source").assertIsNotSelected()
        compose.onNode(hasSetTextAction()).performTextInput("A101")
        Espresso.closeSoftKeyboard()
        compose.onNodeWithText("No matching course").assertExists()
        compose.onNodeWithTag("course-filter-reset").performClick()
        filter("Title").assertIsNotSelected()
        compose.onNode(hasSetTextAction()).assertTextContains("A101")
        card(math.title).assertExists()
        card(lab).assertDoesNotExist()
        compose.onNodeWithTag("course-library-sort").performClick()
        compose.onNodeWithTag("course-sort-BySource").assertIsSelected()
    }

    @Test
    fun sourceAndDayPanelsShowCountsAndAppliedFilters() {
        val dark = args.getString("qaDark") == "true"
        showLibrary(AppLanguage.Chinese, dark)
        capture("list")
        filter("Source").performClick()
        option("AI 识别").performClick()
        capture("source")
        apply()
        filter("Weekday").performClick()
        option("周一").performClick()
        capture("weekday")
        apply()
        card(math.title).assertIsDisplayed().assertTextContains("AI 识别")
        card("A101").assertDoesNotExist()
        capture("filtered")
        filter("Title").performClick()
        option(lab).assertTextContains("0")
        capture("names")
        option(math.title).performClick()
        apply()
        filter("Title").assertTextContains(math.title)
        compose.onNodeWithTag("course-filter-reset").performClick()
        filter("Source").assertIsNotSelected()
        card("A101").assertIsDisplayed()
    }

    private fun capture(name: String) {
        if (args.getString("libraryFiltersQa") != "true") return
        compose.waitForIdle()
        ScreenshotCapture.save(ScreenshotCapture.take(), File(context.filesDir, "library-filters/$name.png"))
    }
}
