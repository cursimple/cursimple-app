package com.x500x.cursimple.app

import android.app.NotificationManager
import android.content.Intent
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.core.app.ActivityScenario
import com.x500x.cursimple.BuildConfig
import com.x500x.cursimple.R
import com.x500x.cursimple.core.data.AppLanguage
import com.x500x.cursimple.core.data.AppLocale
import com.x500x.cursimple.core.data.DataStoreUserPreferencesRepository
import com.x500x.cursimple.core.data.ThemeMode
import com.x500x.cursimple.core.data.memo.DataStoreMemoRepository
import com.x500x.cursimple.core.kernel.model.MemoNote
import com.x500x.cursimple.core.kernel.model.MemoReminder
import com.x500x.cursimple.core.kernel.model.MemoReminderRepeat
import com.x500x.cursimple.core.kernel.time.resolveAppTimeZone
import com.x500x.cursimple.core.reminder.permission.MEMO_REMINDER_CHANNEL_ID
import com.x500x.cursimple.core.reminder.permission.canPostMemoReminders
import com.x500x.cursimple.core.reminder.permission.canScheduleExactAlarms
import com.x500x.cursimple.feature.widget.WidgetDeepLinks
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.rules.RuleChain
import java.io.File
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.util.UUID
import com.x500x.cursimple.feature.schedule.R as ScheduleR

/** Run on a test device with `-e memoReminderQa true` and notifications permitted. */
class MemoReminderUiQaTest {
    private val compose = createAndroidComposeRule<MainActivity>()
    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext
    private val notes get() = DataStoreMemoRepository(context)
    private val preferences get() = DataStoreUserPreferencesRepository(context)
    private val notifications get() = context.getSystemService(NotificationManager::class.java)
    private val note = MemoNote("qa-memo-reminder-${UUID.randomUUID()}", title =
        when (InstrumentationRegistry.getArguments().getString("releaseShotLanguage")) {
            AppLanguage.Chinese.tag -> "准备期末复习"
            AppLanguage.TraditionalChinese.tag -> "準備期末複習"
            AppLanguage.English.tag -> "Prepare for finals"
            else -> "QA 备忘录提醒"
        })
    private val enabled get() = InstrumentationRegistry.getArguments().getString("memoReminderQa") == "true"
    private val zone get() = runBlocking { resolveAppTimeZone(preferences.preferencesFlow.first().appTimeZoneId) }
    private var originalTheme: ThemeMode? = null
    private var originalLanguage: AppLanguage? = null

    private val setup = object : ExternalResource() {
        override fun before() {
            if (!enabled) return
            runBlocking {
                preferences.apply {
                    setDisclaimerAccepted(true)
                    setFirstRunGuideCompleted(true)
                    setLastSeenVersionCode(BuildConfig.VERSION_CODE)
                    markIslandStartupPromptShown()
                    markNotificationPermissionStartupAsked()
                    AppLanguage.entries.firstOrNull {
                        it != AppLanguage.System &&
                            it.tag == InstrumentationRegistry.getArguments().getString("releaseShotLanguage")
                    }?.let { language ->
                        originalLanguage = preferencesFlow.first().appLanguage
                        setAppLanguage(language)
                        AppLocale.cache(context, language)
                    }
                    InstrumentationRegistry.getArguments().getString("memoReminderTheme")?.let { theme ->
                        originalTheme = preferencesFlow.first().themeMode
                        setThemeMode(if (theme == "dark") ThemeMode.Dark else ThemeMode.Light)
                    }
                }
                notes.upsert(note)
            }
            com.x500x.cursimple.app.reminder.ForceStopMonitor.markPrompted(context)
        }
    }

    @get:Rule val rules: RuleChain = RuleChain.outerRule(setup).around(compose)

    @After fun cleanUp() {
        if (!enabled) return
        runBlocking {
            notes.remove(note.id)
            originalTheme?.let { preferences.setThemeMode(it) }
            originalLanguage?.let {
                preferences.setAppLanguage(it)
                AppLocale.cache(context, it)
            }
        }
        notifications.cancel("memo:${note.id}", 0)
    }

    @Test fun selectionsAcrossMonthsAndWeeklyReminderSurviveSavingAndReopening() {
        assumeTrue(enabled)
        val activity = compose.activity
        val today = LocalDate.now(zone)
        val firstDate = today.plusMonths(1).withDayOfMonth(2)
        val secondDate = firstDate.plusMonths(1).withDayOfMonth(4)
        compose.onNodeWithContentDescription(activity.getString(R.string.main_open_drawer)).performClick()
        compose.onNodeWithText(activity.getString(R.string.screen_memos)).performClick()
        compose.onNodeWithText(activity.getString(ScheduleR.string.memo_stat_todo)).performClick()
        compose.onNodeWithText(note.title).performScrollTo().performClick()
        compose.onNodeWithContentDescription(activity.getString(ScheduleR.string.schedule_action_edit)).performClick()
        compose.onNodeWithTag("memo-add-reminder").performScrollTo().performClick()
        compose.onNodeWithTag("memo-reminder-date").assertIsDisplayed()
        capture("rule-editor.png")
        compose.onNodeWithTag("memo-reminder-date").performClick()
        compose.onNodeWithTag("calendar-day-$today").assertIsSelected().performClick()
        compose.onNodeWithTag("calendar-next-month").performClick()
        compose.onNodeWithTag("calendar-day-$firstDate").performClick().assertIsSelected()
        compose.onNodeWithTag("calendar-next-month").performClick()
        compose.onNodeWithTag("calendar-day-$secondDate").performClick().assertIsSelected()
        compose.onNodeWithTag("calendar-prev-month").performClick()
        compose.onNodeWithTag("calendar-day-$firstDate").assertIsSelected()
        if (InstrumentationRegistry.getArguments().getString("releaseShotLanguage") != null) {
            val thirdDate = firstDate.plusDays(6)
            compose.onNodeWithTag("calendar-day-$thirdDate").performClick().assertIsSelected()
            capture("release-multi-date.png")
            compose.onNodeWithTag("calendar-day-$thirdDate").performClick()
        }
        capture("multi-date.png")
        compose.onNodeWithTag("memo-reminder-dates-apply").performClick()
        compose.onNodeWithTag("memo-reminder-time").performClick()
        compose.onNodeWithTag("time-input-hour").performTextReplacement("18")
        compose.onNodeWithTag("time-input-minute").performTextReplacement("35")
        compose.onNodeWithTag("time-input-save").performClick()
        compose.onNodeWithTag("memo-reminder-apply").performClick()

        compose.onNodeWithTag("memo-add-reminder").performScrollTo().performClick()
        compose.onNodeWithTag("memo-repeat-weekly").performClick()
        compose.onNodeWithTag("memo-reminder-apply").performClick()
        val save = activity.getString(ScheduleR.string.schedule_action_save)
        compose.onNodeWithText(save).performClick()
        val confirmation = hasText(activity.getString(ScheduleR.string.memo_editor_save_confirm_title))
        compose.onNode(hasText(save) and hasAnyAncestor(isDialog() and hasAnyDescendant(confirmation))).performClick()
        compose.waitUntil(5_000) { savedNote().reminders.size == 3 }
        assertEquals(listOf(firstDate, secondDate).map { it.atTime(LocalTime.of(18, 35)) }, savedNote().reminders
            .filter { it.repeat == MemoReminderRepeat.Once }.map { it.startDateTime })
        assertEquals(MemoReminderRepeat.Weekly, savedNote().reminders.single { it.repeat != MemoReminderRepeat.Once }.repeat)
        compose.onNodeWithContentDescription(activity.getString(ScheduleR.string.schedule_action_edit)).performClick()
        compose.onNodeWithTag("memo-remove-reminder-2").performScrollTo().assertIsDisplayed()
        capture("saved-rules.png")
    }

    @Test fun exactAlarmPostsOneNotificationAndOpeningItShowsTheMemo() {
        assumeTrue(enabled)
        assertTrue(canPostMemoReminders(context))
        assertTrue(canScheduleExactAlarms(context))
        val first = LocalDateTime.now(zone).plusSeconds(8).withNano(0)
        val second = first.plusMinutes(1)
        runBlocking {
            notes.upsert(note.copy(reminders = listOf(
                MemoReminder(first.toString()),
                MemoReminder(first.toString(), MemoReminderRepeat.Daily),
                MemoReminder(second.toString()),
            )))
        }
        compose.waitUntil(25_000) { notifications.activeNotifications.any { it.tag == "memo:${note.id}" } }
        val posted = notifications.activeNotifications.single { it.tag == "memo:${note.id}" }.notification
        assertEquals(MEMO_REMINDER_CHANNEL_ID, posted.channelId)
        assertEquals(note.title, posted.extras.getCharSequence(android.app.Notification.EXTRA_TITLE))
        posted.contentIntent.send()
        compose.onNodeWithText(compose.activity.getString(ScheduleR.string.memo_editor_view)).assertIsDisplayed()
        compose.onNode(hasText(note.title, substring = false) and hasAnyAncestor(isDialog())).assertIsDisplayed()

        val schedulerState = context.getSharedPreferences("memo_reminder_alarms", 0)
        val expectedNext = second.atZone(zone).toInstant().toEpochMilli()
        compose.waitUntil(5_000) { schedulerState.getLong("next", 0) == expectedNext }
        val activeNote = savedNote()
        runBlocking { notes.upsert(activeNote.copy(completed = true)) }
        compose.waitUntil(5_000) { schedulerState.getLong("next", 0) != expectedNext }
        runBlocking { notes.upsert(activeNote) }
        compose.waitUntil(5_000) { schedulerState.getLong("next", 0) == expectedNext }
        runBlocking { notes.remove(note.id) }
        compose.waitUntil(5_000) { schedulerState.getLong("next", 0) != expectedNext }
    }

    @Test fun widgetQuickEditSavesMonthlyReminder() {
        assumeTrue(enabled)
        val confirmation = hasText(compose.activity.getString(R.string.memo_quick_confirm_title))
        val save = hasText(compose.activity.getString(R.string.memo_quick_save))
        val intent = Intent(context, MemoTodoQuickEditActivity::class.java)
            .putExtra(WidgetDeepLinks.EXTRA_OPEN_MEMO, note.id)
        ActivityScenario.launch<MemoTodoQuickEditActivity>(intent).use {
            compose.onNodeWithTag("memo-quick-edit").performClick()
            compose.onNodeWithTag("memo-quick-more").performClick()
            compose.onNodeWithTag("memo-add-reminder").performScrollTo().performClick()
            compose.onNodeWithTag("memo-repeat-monthly").performClick().assertIsSelected()
            capture("quick-monthly.png")
            compose.onNodeWithTag("memo-reminder-apply").performClick()
            compose.onNodeWithTag("memo-quick-save").performClick()
            compose.onNode(save and hasAnyAncestor(isDialog() and hasAnyDescendant(confirmation))).performClick()
            compose.waitUntil(5_000) { savedNote().reminders.singleOrNull()?.repeat == MemoReminderRepeat.Monthly }
        }
    }

    private fun savedNote() = runBlocking { notes.notesFlow.first().single { it.id == note.id } }

    private fun capture(name: String) {
        compose.waitForIdle()
        Thread.sleep(200)
        ScreenshotCapture.save(ScreenshotCapture.take(), File(context.filesDir, "memo-reminder-qa/$name"))
    }
}
