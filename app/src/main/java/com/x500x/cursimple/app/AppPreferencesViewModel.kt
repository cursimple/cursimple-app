package com.x500x.cursimple.app

import com.x500x.cursimple.app.update.AppUpdateInfo
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.x500x.cursimple.core.data.AppLanguage
import com.x500x.cursimple.core.data.ClassNoticeAnimation
import com.x500x.cursimple.core.data.ClassNoticeSkin
import com.x500x.cursimple.core.data.CoursePaletteStyle
import com.x500x.cursimple.core.data.ThemeAccent
import com.x500x.cursimple.core.data.ThemeMode
import com.x500x.cursimple.core.data.UserPreferences
import com.x500x.cursimple.core.data.UserPreferencesRepository
import com.x500x.cursimple.core.data.navigation.AppLayoutSelection
import com.x500x.cursimple.core.kernel.model.CancelCoursePlan
import com.x500x.cursimple.core.kernel.model.CourseMovePlan
import com.x500x.cursimple.core.kernel.model.TemporaryScheduleOverride
import com.x500x.cursimple.core.kernel.time.ScheduleRowFitMode
import com.x500x.cursimple.core.kernel.time.BeijingTime
import com.x500x.cursimple.core.kernel.time.WeekStartDay
import com.x500x.cursimple.core.reminder.model.AlarmAlertMode
import com.x500x.cursimple.core.reminder.model.ReminderAlarmBackend
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalDateTime
import com.x500x.cursimple.core.kernel.model.HolidayCalendarEntry

class AppPreferencesViewModel(
    private val repository: UserPreferencesRepository,
    private val refreshScheduleOutputs: suspend () -> Unit = {},
) : ViewModel() {

    val state: StateFlow<UserPreferences> = repository.preferencesFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, UserPreferences())

    private val pendingUpdateOffer = MutableStateFlow<Pair<Boolean, AppUpdateInfo>?>(null)
    val automaticUpdateOffer = pendingUpdateOffer.asStateFlow()

    fun setAutomaticUpdateOffer(includesBeta: Boolean, info: AppUpdateInfo?) {
        pendingUpdateOffer.value = info?.let { includesBeta to it }
    }

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch { repository.setThemeMode(mode) }
    }

    fun setVendorPermissionAck(key: String, acked: Boolean) {
        viewModelScope.launch { repository.setVendorPermissionAck(key, acked) }
    }

    fun setWidgetPinUnsupportedOnDevice(unsupported: Boolean) {
        viewModelScope.launch { repository.setWidgetPinUnsupportedOnDevice(unsupported) }
    }

    fun setThemeAccent(accent: ThemeAccent) {
        viewModelScope.launch { repository.setThemeAccent(accent) }
    }

    fun setThemeCustomColor(argb: Int) {
        viewModelScope.launch { repository.setThemeCustomColor(argb) }
    }

    fun setAppLanguage(language: AppLanguage) {
        viewModelScope.launch {
            repository.setAppLanguage(language)
            refreshScheduleOutputs()
        }
    }

    fun setTermStartDate(date: LocalDate?) {
        viewModelScope.launch { repository.setTermStartDate(date) }
    }

    fun markFirstRunPermissionsReviewed() {
        viewModelScope.launch { repository.markFirstRunPermissionsReviewed() }
    }

    fun setFirstRunGuideCompleted(completed: Boolean) {
        viewModelScope.launch { repository.setFirstRunGuideCompleted(completed) }
    }

    fun markTermStartUserDecided() {
        viewModelScope.launch { repository.setTermStartUserDecided(true) }
    }

    fun setAdvancedToolsEnabled(enabled: Boolean) {
        viewModelScope.launch { repository.setAdvancedToolsEnabled(enabled) }
    }

    fun setScheduleCourseTextSizeSp(sizeSp: Int) {
        viewModelScope.launch { repository.setScheduleCourseTextSizeSp(sizeSp) }
    }

    fun setScheduleCourseTextColorArgb(argb: Long) {
        viewModelScope.launch { repository.setScheduleCourseTextColorArgb(argb) }
    }

    fun setScheduleExamTextSizeSp(sizeSp: Int) {
        viewModelScope.launch { repository.setScheduleExamTextSizeSp(sizeSp) }
    }

    fun setScheduleExamTextColorArgb(argb: Long) {
        viewModelScope.launch { repository.setScheduleExamTextColorArgb(argb) }
    }

    fun setScheduleHeaderTextSizeSp(sizeSp: Int) {
        viewModelScope.launch { repository.setScheduleHeaderTextSizeSp(sizeSp) }
    }

    fun setScheduleHeaderTextColorArgb(argb: Long) {
        viewModelScope.launch { repository.setScheduleHeaderTextColorArgb(argb) }
    }

    fun setScheduleTodayHeaderBackgroundColorArgb(argb: Long) {
        viewModelScope.launch { repository.setScheduleTodayHeaderBackgroundColorArgb(argb) }
    }

    fun setScheduleTextHorizontalCenter(enabled: Boolean) {
        viewModelScope.launch { repository.setScheduleTextHorizontalCenter(enabled) }
    }

    fun setScheduleAutoShrinkLongTitles(enabled: Boolean) {
        viewModelScope.launch { repository.setScheduleAutoShrinkLongTitles(enabled) }
    }

    fun setScheduleTruncationEllipsis(enabled: Boolean) {
        viewModelScope.launch { repository.setScheduleTruncationEllipsis(enabled) }
    }

    fun setClassNoticeEnabled(enabled: Boolean) {
        viewModelScope.launch {
            repository.setClassNoticeEnabled(enabled)
            refreshScheduleOutputs()
        }
    }

    fun setScheduleEventReminderEnabled(enabled: Boolean) {
        viewModelScope.launch {
            repository.setScheduleEventReminderEnabled(enabled)
            refreshScheduleOutputs()
        }
    }

    fun setScheduleEventReminderAdvanceMinutes(minutes: Int) {
        viewModelScope.launch {
            repository.setScheduleEventReminderAdvanceMinutes(minutes)
            refreshScheduleOutputs()
        }
    }

    fun setScheduleBannerEnabled(enabled: Boolean) {
        viewModelScope.launch { repository.setScheduleBannerEnabled(enabled) }
    }

    fun setScheduleBannerUpcomingClassEnabled(enabled: Boolean) {
        viewModelScope.launch { repository.setScheduleBannerUpcomingClassEnabled(enabled) }
    }

    fun setScheduleBannerUpcomingClassMinutes(minutes: Int) {
        viewModelScope.launch { repository.setScheduleBannerUpcomingClassMinutes(minutes) }
    }

    fun setScheduleBannerFestivalsEnabled(enabled: Boolean) {
        viewModelScope.launch { repository.setScheduleBannerFestivalsEnabled(enabled) }
    }

    fun setScheduleBannerSolarTermsEnabled(enabled: Boolean) {
        viewModelScope.launch { repository.setScheduleBannerSolarTermsEnabled(enabled) }
    }

    fun setScheduleBannerDailyTipsEnabled(enabled: Boolean) {
        viewModelScope.launch { repository.setScheduleBannerDailyTipsEnabled(enabled) }
    }

    fun dismissScheduleBanner(date: LocalDate, bannerId: String) {
        viewModelScope.launch { repository.dismissScheduleBanner(date, bannerId) }
    }

    fun setClassNoticeAdvanceMinutes(minutes: Int) {
        viewModelScope.launch {
            repository.setClassNoticeAdvanceMinutes(minutes)
            refreshScheduleOutputs()
        }
    }

    fun setClassNoticeHeadsUpEnabled(enabled: Boolean) {
        viewModelScope.launch { repository.setClassNoticeHeadsUpEnabled(enabled) }
    }

    fun setClassNoticeVibrationEnabled(enabled: Boolean) {
        viewModelScope.launch { repository.setClassNoticeVibrationEnabled(enabled) }
    }

    fun setClassNoticeLockScreenEnabled(enabled: Boolean) {
        viewModelScope.launch { repository.setClassNoticeLockScreenEnabled(enabled) }
    }

    fun setClassNoticeFocusNotificationEnabled(enabled: Boolean) {
        viewModelScope.launch { repository.setClassNoticeFocusNotificationEnabled(enabled) }
    }

    fun setClassNoticeSkin(skin: ClassNoticeSkin) {
        viewModelScope.launch { repository.setClassNoticeSkin(skin) }
    }

    fun setClassNoticeAnimation(animation: ClassNoticeAnimation) {
        viewModelScope.launch { repository.setClassNoticeAnimation(animation) }
    }

    fun setClassNoticeBlurEnabled(enabled: Boolean) {
        viewModelScope.launch { repository.setClassNoticeBlurEnabled(enabled) }
    }

    fun setClassNoticeBlurStrength(strength: Int) {
        viewModelScope.launch { repository.setClassNoticeBlurStrength(strength) }
    }

    fun setClassNoticeBannerDurationSeconds(seconds: Int) {
        viewModelScope.launch { repository.setClassNoticeBannerDurationSeconds(seconds) }
    }

    fun setEveningBriefingEnabled(enabled: Boolean) {
        viewModelScope.launch { repository.setEveningBriefingEnabled(enabled) }
    }

    fun setTransitReminderEnabled(enabled: Boolean) {
        viewModelScope.launch { repository.setTransitReminderEnabled(enabled) }
    }

    fun setExamAlertEnabled(enabled: Boolean) {
        viewModelScope.launch { repository.setExamAlertEnabled(enabled) }
    }

    fun setScheduleTextVerticalCenter(enabled: Boolean) {
        viewModelScope.launch { repository.setScheduleTextVerticalCenter(enabled) }
    }

    fun setScheduleCourseCornerRadiusDp(radiusDp: Int) {
        viewModelScope.launch { repository.setScheduleCourseCornerRadiusDp(radiusDp) }
    }

    fun setScheduleCourseCardHeightDp(heightDp: Int) {
        viewModelScope.launch { repository.setScheduleCourseCardHeightDp(heightDp) }
    }

    fun setScheduleOpacityPercent(percent: Int) {
        viewModelScope.launch { repository.setScheduleOpacityPercent(percent) }
    }

    fun setScheduleInactiveCourseOpacityPercent(percent: Int) {
        viewModelScope.launch { repository.setScheduleInactiveCourseOpacityPercent(percent) }
    }

    fun setScheduleGridBorderColorArgb(argb: Long) {
        viewModelScope.launch { repository.setScheduleGridBorderColorArgb(argb) }
    }

    fun setScheduleGridBorderOpacityPercent(percent: Int) {
        viewModelScope.launch { repository.setScheduleGridBorderOpacityPercent(percent) }
    }

    fun setScheduleGridBorderWidthDp(widthDp: Float) {
        viewModelScope.launch { repository.setScheduleGridBorderWidthDp(widthDp) }
    }

    fun setScheduleGridBorderDashed(enabled: Boolean) {
        viewModelScope.launch { repository.setScheduleGridBorderDashed(enabled) }
    }

    fun setCoursePaletteStyle(style: CoursePaletteStyle) {
        viewModelScope.launch { repository.setCoursePaletteStyle(style) }
    }

    fun setCustomCourseColor(courseKey: String, colorArgb: Long?) {
        viewModelScope.launch { repository.setCustomCourseColor(courseKey, colorArgb) }
    }

    fun clearCustomCourseColors() {
        viewModelScope.launch { repository.clearCustomCourseColors() }
    }

    fun setScheduleBackgroundColorArgb(argb: Long) {
        viewModelScope.launch { repository.setScheduleBackgroundColorArgb(argb) }
    }

    fun setScheduleBackgroundImageTransparencyPercent(percent: Int) {
        viewModelScope.launch { repository.setScheduleBackgroundImageTransparencyPercent(percent) }
    }

    fun setScheduleBackgroundImageUri(uri: String) {
        viewModelScope.launch { repository.setScheduleBackgroundImageUri(uri) }
    }

    fun clearScheduleBackgroundImage() {
        viewModelScope.launch { repository.clearScheduleBackgroundImage() }
    }

    fun setScheduleBackgroundUseHeaderColor() {
        viewModelScope.launch { repository.setScheduleBackgroundUseHeaderColor() }
    }

    fun setScheduleCustomColorsAdaptToTheme(enabled: Boolean) {
        viewModelScope.launch { repository.setScheduleCustomColorsAdaptToTheme(enabled) }
    }

    fun setScheduleNodeColumnTimeEnabled(enabled: Boolean) {
        viewModelScope.launch { repository.setScheduleNodeColumnTimeEnabled(enabled) }
    }

    fun setTodayOverviewEnabled(enabled: Boolean) {
        viewModelScope.launch { repository.setTodayOverviewEnabled(enabled) }
    }

    fun setCourseEndWarningMode(mode: com.x500x.cursimple.core.kernel.model.CourseEndWarningMode) {
        viewModelScope.launch { repository.setCourseEndWarningMode(mode) }
    }

    fun setScheduleSaturdayVisible(visible: Boolean) {
        viewModelScope.launch { repository.setScheduleSaturdayVisible(visible) }
    }

    fun setScheduleRowFitMode(mode: ScheduleRowFitMode) {
        viewModelScope.launch { repository.setScheduleRowFitMode(mode) }
    }

    fun setScheduleAutoScrollWhenCrowded(enabled: Boolean) {
        viewModelScope.launch { repository.setScheduleAutoScrollWhenCrowded(enabled) }
    }

    fun setScheduleWeekendVisible(visible: Boolean) {
        viewModelScope.launch { repository.setScheduleWeekendVisible(visible) }
    }

    fun setCourseDragEnabled(enabled: Boolean) {
        viewModelScope.launch { repository.setCourseDragEnabled(enabled) }
    }

    fun setCourseSessionCountIncludeHolidays(include: Boolean) {
        viewModelScope.launch { repository.setCourseSessionCountIncludeHolidays(include) }
    }

    fun setSchedulePinchZoomEnabled(enabled: Boolean) {
        viewModelScope.launch { repository.setSchedulePinchZoomEnabled(enabled) }
    }

    fun setScheduleWeekStartDay(day: WeekStartDay) {
        viewModelScope.launch {
            repository.setScheduleWeekStartDay(day)
            refreshScheduleOutputs()
        }
    }

    fun setScheduleLocationVisible(visible: Boolean) {
        viewModelScope.launch { repository.setScheduleLocationVisible(visible) }
    }

    fun setScheduleLocationAtPrefix(enabled: Boolean) {
        viewModelScope.launch { repository.setScheduleLocationAtPrefix(enabled) }
    }

    fun setScheduleTeacherVisible(visible: Boolean) {
        viewModelScope.launch { repository.setScheduleTeacherVisible(visible) }
    }

    fun setTotalScheduleDisplayEnabled(enabled: Boolean) {
        viewModelScope.launch { repository.setTotalScheduleDisplayEnabled(enabled) }
    }

    fun setTimelineIndicatorEnabled(enabled: Boolean) {
        viewModelScope.launch { repository.setTimelineIndicatorEnabled(enabled) }
    }

    fun setGridDashedLinesEnabled(enabled: Boolean) {
        viewModelScope.launch { repository.setGridDashedLinesEnabled(enabled) }
    }

    fun setInactiveCourseDisplayMode(mode: com.x500x.cursimple.core.data.InactiveCourseDisplayMode) {
        viewModelScope.launch { repository.setInactiveCourseDisplayMode(mode) }
    }

    fun setDayViewEventsEnabled(enabled: Boolean) {
        viewModelScope.launch { repository.setDayViewEventsEnabled(enabled) }
    }

    fun setPeriodBreakDividersEnabled(enabled: Boolean) {
        viewModelScope.launch { repository.setPeriodBreakDividersEnabled(enabled) }
    }

    fun setTimeColumnWidthDp(widthDp: Int) {
        viewModelScope.launch { repository.setTimeColumnWidthDp(widthDp) }
    }

    fun setAlarmBackend(backend: ReminderAlarmBackend) {
        viewModelScope.launch {
            repository.setAlarmBackend(backend)
            refreshScheduleOutputs()
        }
    }

    fun setAlarmRingtoneUri(uri: String?) {
        viewModelScope.launch {
            repository.setAlarmRingtoneUri(uri)
            refreshScheduleOutputs()
        }
    }

    fun setAlarmAlertMode(mode: AlarmAlertMode) {
        viewModelScope.launch {
            repository.setAlarmAlertMode(mode)
            refreshScheduleOutputs()
        }
    }

    fun setAlarmRingDurationSeconds(seconds: Int) {
        viewModelScope.launch { repository.setAlarmRingDurationSeconds(seconds) }
    }

    fun setAlarmRepeatIntervalSeconds(seconds: Int) {
        viewModelScope.launch { repository.setAlarmRepeatIntervalSeconds(seconds) }
    }

    fun setAlarmRepeatCount(count: Int) {
        viewModelScope.launch { repository.setAlarmRepeatCount(count) }
    }

    fun upsertTemporaryScheduleOverride(override: TemporaryScheduleOverride) {
        viewModelScope.launch {
            repository.upsertTemporaryScheduleOverride(override)
            refreshScheduleOutputs()
        }
    }

    fun applyCourseMove(plan: CourseMovePlan) {
        applyTemporaryOverrideChanges(plan.removeIds, listOfNotNull(plan.upsert))
    }

    fun applyCancelCoursePlan(plan: CancelCoursePlan) {
        applyTemporaryOverrideChanges(plan.removeIds, plan.upserts)
    }

    private fun applyTemporaryOverrideChanges(
        removeIds: List<String>,
        upserts: List<TemporaryScheduleOverride>,
    ) {
        viewModelScope.launch {
            removeIds.forEach { repository.removeTemporaryScheduleOverride(it) }
            upserts.forEach { repository.upsertTemporaryScheduleOverride(it) }
            refreshScheduleOutputs()
        }
    }

    fun removeTemporaryScheduleOverride(id: String) {
        viewModelScope.launch {
            repository.removeTemporaryScheduleOverride(id)
            refreshScheduleOutputs()
        }
    }

    fun clearTemporaryScheduleOverrides() {
        viewModelScope.launch {
            repository.clearTemporaryScheduleOverrides()
            refreshScheduleOutputs()
        }
    }

    fun setHolidayCalendarBuiltInEnabled(enabled: Boolean) {
        viewModelScope.launch {
            repository.setHolidayCalendarBuiltInEnabled(enabled)
            refreshScheduleOutputs()
        }
    }

    fun setAlarmKeepAliveEnabled(enabled: Boolean) {
        viewModelScope.launch {
            repository.setAlarmKeepAliveEnabled(enabled)
        }
    }

    fun setSkipRemindersOnHoliday(enabled: Boolean) {
        viewModelScope.launch {
            repository.setSkipRemindersOnHoliday(enabled)
            refreshScheduleOutputs()
        }
    }

    fun upsertHolidayCalendarEntry(entry: HolidayCalendarEntry) {
        viewModelScope.launch {
            repository.upsertHolidayCalendarEntry(entry)
            refreshScheduleOutputs()
        }
    }

    fun removeHolidayCalendarEntry(date: String) {
        viewModelScope.launch {
            repository.removeHolidayCalendarEntry(date)
            refreshScheduleOutputs()
        }
    }

    fun clearHolidayCalendarEntries() {
        viewModelScope.launch {
            repository.clearHolidayCalendarEntries()
            refreshScheduleOutputs()
        }
    }

    fun setPluginEnabled(pluginKey: String, enabled: Boolean) {
        viewModelScope.launch { repository.setPluginEnabled(pluginKey, enabled) }
    }

    fun seedEnabledPlugins(pluginKeys: Set<String>) {
        viewModelScope.launch { repository.seedEnabledPlugins(pluginKeys) }
    }

    fun setDisclaimerAccepted(accepted: Boolean) {
        viewModelScope.launch { repository.setDisclaimerAccepted(accepted) }
    }

    fun markNotificationPermissionStartupAsked() {
        viewModelScope.launch { repository.markNotificationPermissionStartupAsked() }
    }

    fun markIslandStartupPromptShown() {
        viewModelScope.launch { repository.markIslandStartupPromptShown() }
    }

    fun setDebugForcedDateTime(dateTime: LocalDateTime?) {
        // Apply the process-local clock immediately, before DataStore emits the saved value.
        BeijingTime.setForcedNow(dateTime)
        viewModelScope.launch {
            repository.setDebugForcedDateTime(dateTime)
            refreshScheduleOutputs()
        }
    }

    fun setLastSeenVersionCode(versionCode: Int) {
        viewModelScope.launch { repository.setLastSeenVersionCode(versionCode) }
    }

    fun setAnnouncementAutoPlayEnabled(enabled: Boolean) {
        viewModelScope.launch { repository.setAnnouncementAutoPlayEnabled(enabled) }
    }

    fun setBetaUpdatesEnabled(enabled: Boolean) {
        viewModelScope.launch { repository.setBetaUpdatesEnabled(enabled) }
    }

    fun setAppTimeZoneId(zoneId: String?) {
        viewModelScope.launch { repository.setAppTimeZoneId(zoneId) }
    }

    fun setAutoUpdateEnabled(enabled: Boolean) {
        viewModelScope.launch { repository.setAutoUpdateEnabled(enabled) }
    }

    fun setUpdatePopupEnabled(enabled: Boolean) {
        viewModelScope.launch { repository.setUpdatePopupEnabled(enabled) }
    }

    fun setIgnoredUpdateVersionCode(versionCode: Int?) {
        viewModelScope.launch { repository.setIgnoredUpdateVersionCode(versionCode) }
    }

    fun setMutedUpdateVersionCode(versionCode: Int?) {
        viewModelScope.launch { repository.setMutedUpdateVersionCode(versionCode) }
    }

    fun setUpdateNotice(versionCode: Int, versionName: String, checkedBetaChannel: Boolean) {
        viewModelScope.launch { repository.setUpdateNotice(versionCode, versionName, checkedBetaChannel) }
    }

    fun clearUpdateNotice(checkedBetaChannel: Boolean) {
        viewModelScope.launch { repository.clearUpdateNotice(checkedBetaChannel) }
    }

    fun setPluginRegistryRepo(repo: String) {
        viewModelScope.launch { repository.setPluginRegistryRepo(repo) }
    }

    fun setPluginSources(sources: List<String>) {
        viewModelScope.launch { repository.setPluginSources(sources) }
    }

    fun setDrawerLayout(layout: com.x500x.cursimple.core.data.navigation.DrawerLayout) {
        viewModelScope.launch { repository.setDrawerLayout(layout) }
    }

    fun setBottomBarSize(size: com.x500x.cursimple.core.data.navigation.BottomBarSize) {
        viewModelScope.launch { repository.setBottomBarSize(size) }
    }

    fun setAppLayout(selection: AppLayoutSelection?) {
        viewModelScope.launch { repository.setAppLayout(selection) }
    }

    fun setComponentSources(sources: List<String>) {
        viewModelScope.launch { repository.setComponentSources(sources) }
    }

    fun setComponentMarketIndexUrl(url: String) {
        viewModelScope.launch { repository.setComponentMarketIndexUrl(url) }
    }

    fun setPrivateFilesProviderEnabled(enabled: Boolean) {
        viewModelScope.launch { repository.setPrivateFilesProviderEnabled(enabled) }
    }

    suspend fun setWebDavSettings(url: String, username: String, password: String) =
        repository.setWebDavSettings(url, username, password)

    suspend fun setAiImportSettings(apiUrl: String, apiKey: String, model: String, timeoutSeconds: Int) =
        repository.setAiImportSettings(apiUrl, apiKey, model, timeoutSeconds)

    fun resetScheduleAppearanceAndDisplay() {
        viewModelScope.launch { repository.resetScheduleAppearanceAndDisplay() }
    }

    fun resetAllSettings() {
        BeijingTime.setForcedNow(null)
        viewModelScope.launch {
            repository.resetAllSettings()
            refreshScheduleOutputs()
        }
    }
}

class AppPreferencesViewModelFactory(
    private val repository: UserPreferencesRepository,
    private val refreshScheduleOutputs: suspend () -> Unit = {},
) : ViewModelProvider.Factory {
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(AppPreferencesViewModel::class.java)) {
            @Suppress("UNCHECKED_CAST")
            return AppPreferencesViewModel(repository, refreshScheduleOutputs) as T
        }
        throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
    }
}
