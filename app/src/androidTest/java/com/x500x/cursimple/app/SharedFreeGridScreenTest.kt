package com.x500x.cursimple.app

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.espresso.Espresso
import com.x500x.cursimple.app.theme.ClassScheduleTheme
import com.x500x.cursimple.core.data.ThemeMode
import com.x500x.cursimple.core.kernel.model.CourseItem
import com.x500x.cursimple.core.kernel.model.CourseTimeSlot
import com.x500x.cursimple.feature.schedule.SharedFreeTimeDialog
import com.x500x.cursimple.feature.schedule.SharedTimetable
import kotlinx.coroutines.CompletableDeferred
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalTestApi::class)
class SharedFreeGridScreenTest {
    @get:Rule val compose = createComposeRule()

    private fun show(decode: suspend (String) -> Result<SharedTimetable>) {
        compose.setContent {
            ClassScheduleTheme(themeMode = ThemeMode.Light) {
                SharedFreeTimeDialog(emptyList(), null, emptyList(), decode, onDismiss = {})
            }
        }
    }

    private fun tap(tag: String) = compose.onNodeWithTag("shared-free-$tag").assertIsDisplayed().performClick()

    private fun submit(value: String) {
        compose.onNodeWithTag("shared-free-code").performTextReplacement(value)
        Espresso.closeSoftKeyboard()
        tap("decode")
    }

    @Test fun failedReplacementKeepsTheExistingComparisonUntilRemoved() {
        val decoded = CompletableDeferred<Result<SharedTimetable>>()
        show { if (it == "new") Result.failure(IllegalArgumentException()) else decoded.await() }
        tap("add")
        submit("waiting")
        compose.onNodeWithTag("shared-free-decode").assertIsNotEnabled()
        compose.onNodeWithTag("shared-free-code").assertIsNotEnabled()
        decoded.complete(Result.success(SharedTimetable(listOf(CourseItem("x", "Physics", time = CourseTimeSlot(1, 1, 2))), null)))
        compose.waitUntilAtLeastOneExists(hasTestTag("shared-free-change"), 5_000)
        tap("change")
        submit("new")
        compose.onNodeWithTag("shared-free-error").assertIsDisplayed()
        Espresso.pressBack()
        compose.waitUntilDoesNotExist(hasTestTag("shared-free-code"), 5_000)
        compose.onNodeWithText("Physics").assertIsDisplayed()
        tap("change")
        tap("remove")
        compose.onNodeWithTag("shared-free-add").assertIsDisplayed()
        compose.onNodeWithText("Physics").assertDoesNotExist()
    }

    @Test fun fullWeekShowsNoFreeTimeAndEmptyWeekCanBeReached() {
        val today = com.x500x.cursimple.core.kernel.time.BeijingTime.today()
        val monday = today.minusDays(today.dayOfWeek.value - 1L)
        val full = (1..7).map { CourseItem("$it", "Class", time = CourseTimeSlot(it, 1, 12), weeks = listOf(1)) }
        show { Result.success(SharedTimetable(full, monday)) }
        tap("add")
        submit("full")
        compose.onNodeWithTag("shared-free-none").assertIsDisplayed()
        tap("day-1")
        compose.onAllNodesWithTag("shared-free-run").assertCountEquals(0)
        tap("detail-close")
        tap("next")
        compose.onNodeWithTag("shared-free-summary").assertIsDisplayed()
        tap("day-1")
        compose.onAllNodesWithTag("shared-free-run").assertCountEquals(1)
        tap("detail-close")
        tap("week")
        compose.onNodeWithTag("shared-free-none").assertIsDisplayed()
    }
}
