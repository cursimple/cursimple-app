package com.x500x.cursimple.core.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.x500x.cursimple.core.kernel.model.HolidayCalendarEntry
import com.x500x.cursimple.core.kernel.model.HolidayCalendarSettings
import com.x500x.cursimple.core.kernel.model.SyncedHolidayYear
import com.x500x.cursimple.core.kernel.model.TemporaryScheduleOverride
import com.x500x.cursimple.core.kernel.model.localDate
import com.x500x.cursimple.core.kernel.model.withEntry
import com.x500x.cursimple.core.kernel.time.ScheduleRowFitMode
import com.x500x.cursimple.core.kernel.time.WeekStartDay
import com.x500x.cursimple.core.reminder.model.DEFAULT_APP_ALARM_REPEAT_COUNT
import com.x500x.cursimple.core.reminder.model.DEFAULT_APP_ALARM_REPEAT_INTERVAL_SECONDS
import com.x500x.cursimple.core.reminder.model.DEFAULT_APP_ALARM_RING_DURATION_SECONDS
import com.x500x.cursimple.core.reminder.model.AlarmAlertMode
import com.x500x.cursimple.core.reminder.model.ReminderAlarmBackend
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.encodeToString
import com.x500x.cursimple.core.data.navigation.AppLayoutSelection
import com.x500x.cursimple.core.data.navigation.BottomBarSize
import com.x500x.cursimple.core.data.navigation.DrawerLayout
import com.x500x.cursimple.core.data.navigation.decodeAppLayout
import com.x500x.cursimple.core.data.navigation.decodeDrawerLayout
import com.x500x.cursimple.core.data.navigation.encodeAppLayout
import com.x500x.cursimple.core.data.navigation.encodeDrawerLayout
import kotlinx.serialization.json.Json
import java.time.LocalDate
import java.time.LocalDateTime

private val Context.userPreferencesDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "user_preferences",
    produceMigrations = { listOf(CredentialMigration) },
)
private val defaultScheduleBanner = ScheduleBannerPreferences()
private val cachedHolidaySettings = HolidaySettingsSlot<HolidayCalendarSettings>()
private val customCourseColorsDecoder = SnapshotDecoder(Json, MapSerializer(String.serializer(), Long.serializer()))

private fun isValidPluginUpdateInterval(hours: Int): Boolean =
    hours == 1 || hours == 6 || hours == 12 || hours == 24

class DataStoreUserPreferencesRepository(
    context: Context,
    private val json: Json = storeJson,
) : UserPreferencesRepository {
    private val appContext = context.applicationContext
    private val store = appContext.userPreferencesDataStore
    private val overridesDecoder = SnapshotDecoder(json, ListSerializer(TemporaryScheduleOverride.serializer()))
    private val holidayEntriesDecoder = SnapshotDecoder(json, ListSerializer(HolidayCalendarEntry.serializer()))
    private val syncedHolidayYearsDecoder = SnapshotDecoder(json, ListSerializer(SyncedHolidayYear.serializer()))
    private val decodeLock = Any()
    private var decodedSnapshot: Pair<Preferences, UserPreferences>? = null

    override val preferencesFlow: Flow<UserPreferences> = store.data.map { prefs ->
        // Never hold the snapshot lock while waiting for Android Keystore.
        synchronized(decodeLock) { decodedSnapshot?.takeIf { it.first === prefs }?.second }?.let { return@map it }
        val aiKey = aiKeyPreference.read(prefs)
        val password = webDavPreference.read(prefs)
        synchronized(decodeLock) {
            decodedSnapshot?.takeIf { it.first === prefs }?.second
                ?: decodePreferences(prefs, aiKey, password).also { decodedSnapshot = prefs to it }
        }
    }

    private fun decodePreferences(prefs: Preferences, aiKey: String, password: String): UserPreferences =
        UserPreferences(
            pluginTimetableRowVisibility = decodePluginTimetableRows(prefs[KEY_PLUGIN_TIMETABLE_ROWS].orEmpty()),
            themeMode = prefs[KEY_THEME_MODE]
                ?.let { runCatching { ThemeMode.valueOf(it) }.getOrNull() }
                ?: ThemeMode.Light,
            themeAccent = prefs[KEY_THEME_ACCENT]
                ?.let { runCatching { ThemeAccent.valueOf(it) }.getOrNull() }
                ?: ThemeAccent.Green,
            themeCustomColorArgb = prefs[KEY_THEME_CUSTOM_COLOR]
                ?.let(com.x500x.cursimple.core.data.theme.AccentColors::opaque)
                ?: com.x500x.cursimple.core.data.theme.AccentColors.DEFAULT_CUSTOM_ARGB,
            appLanguage = prefs[KEY_APP_LANGUAGE]
                ?.let { runCatching { AppLanguage.valueOf(it) }.getOrNull() }
                ?: AppLanguage.System,
            termStartDate = prefs[KEY_TERM_START_EPOCH_DAY]?.let(LocalDate::ofEpochDay),
            termStartUserDecided = prefs[KEY_TERM_START_USER_DECIDED] ?: false,
            advancedToolsEnabled = prefs[KEY_ADVANCED_TOOLS] ?: false,
            scheduleTextStyle = prefs.toScheduleTextStyle(),
            scheduleCardStyle = prefs.toScheduleCardStyle(),
            scheduleBackground = prefs.toScheduleBackground(),
            scheduleDisplay = prefs.toScheduleDisplay(),
            scheduleEventReminder = prefs.toEventReminderPreferences(),
            scheduleBanner = prefs.toScheduleBannerPreferences(),
            dismissedScheduleBanners = prefs.toDismissedScheduleBanners(),
            scheduleCustomColorsAdaptToTheme = prefs[KEY_SCHEDULE_CUSTOM_COLORS_ADAPT_TO_THEME] ?: true,
            enabledPluginIds = prefs[KEY_ENABLED_PLUGIN_IDS].orEmpty().toSet(),
            temporaryScheduleOverrides = decodeTemporaryScheduleOverrides(
                prefs[KEY_TEMPORARY_SCHEDULE_OVERRIDES_JSON],
            ),
            holidayCalendar = cachedHolidaySettings.get(
                json = json,
                builtInEnabled = prefs[KEY_HOLIDAY_CALENDAR_BUILT_IN_ENABLED] ?: true,
                entriesRaw = prefs[KEY_HOLIDAY_CALENDAR_ENTRIES_JSON],
                syncedRaw = prefs[KEY_HOLIDAY_CALENDAR_SYNCED_JSON],
            ) {
                HolidayCalendarSettings(
                    builtInEnabled = prefs[KEY_HOLIDAY_CALENDAR_BUILT_IN_ENABLED] ?: true,
                    entries = decodeHolidayCalendarEntries(prefs[KEY_HOLIDAY_CALENDAR_ENTRIES_JSON]),
                    syncedYears = decodeSyncedHolidayYears(prefs[KEY_HOLIDAY_CALENDAR_SYNCED_JSON]),
                )
            },
            skipRemindersOnHoliday = prefs[KEY_SKIP_REMINDERS_ON_HOLIDAY] ?: true,
            alarmKeepAliveEnabled = prefs[KEY_ALARM_KEEP_ALIVE] ?: true,
            notificationPermissionStartupAsked = prefs[KEY_NOTIFICATION_PERMISSION_ASKED] ?: false,
            islandStartupPromptShown = prefs[KEY_ISLAND_PROMPT_SHOWN] ?: false,
            vendorPermissionAcks = prefs[KEY_VENDOR_PERMISSION_ACKS].orEmpty(),
            widgetPinUnsupportedOnDevice = prefs[KEY_WIDGET_PIN_UNSUPPORTED] ?: false,
            reminderMutedDates = prefs[KEY_REMINDER_MUTED_DATES].orEmpty().toSet(),
            debugForcedDateTime = prefs[KEY_DEBUG_FORCED_DATETIME]?.let { raw ->
                runCatching { LocalDateTime.parse(raw) }.getOrNull()
            },
            disclaimerAccepted = prefs[KEY_DISCLAIMER_ACCEPTED] ?: false,
            firstRunPermissionsReviewed = prefs[KEY_FIRST_RUN_PERMISSIONS_REVIEWED] ?: false,
            firstRunGuideCompleted = prefs[KEY_FIRST_RUN_GUIDE_COMPLETED] ?: false,
            // Legacy system-clock backend selections map to managed alarms because foreground-only creation cannot sustain automatic scheduling.
            alarmBackend = prefs[KEY_ALARM_BACKEND]
                ?.let { runCatching { ReminderAlarmBackend.valueOf(it) }.getOrNull() }
                ?.takeIf { it == ReminderAlarmBackend.AppAlarmClock }
                ?: ReminderAlarmBackend.AppAlarmClock,
            alarmRingtoneUri = prefs[KEY_ALARM_RINGTONE_URI]?.takeIf { it.isNotBlank() },
            alarmAlertMode = prefs[KEY_ALARM_ALERT_MODE]
                ?.let { runCatching { AlarmAlertMode.valueOf(it) }.getOrNull() }
                ?: AlarmAlertMode.RingAndVibrate,
            alarmRingDurationSeconds = (prefs[KEY_ALARM_RING_DURATION_SECONDS] ?: DEFAULT_APP_ALARM_RING_DURATION_SECONDS)
                .coerceIn(MIN_RING_DURATION_SECONDS, MAX_RING_DURATION_SECONDS),
            alarmRepeatIntervalSeconds = (prefs[KEY_ALARM_REPEAT_INTERVAL_SECONDS] ?: DEFAULT_APP_ALARM_REPEAT_INTERVAL_SECONDS)
                .coerceIn(MIN_REPEAT_INTERVAL_SECONDS, MAX_REPEAT_INTERVAL_SECONDS),
            alarmRepeatCount = (prefs[KEY_ALARM_REPEAT_COUNT] ?: DEFAULT_APP_ALARM_REPEAT_COUNT)
                .coerceIn(MIN_REPEAT_COUNT, MAX_REPEAT_COUNT),
            autoSilence = prefs.toAutoSilencePreferences(),
            classNotice = prefs.toClassNoticePreferences(),
            alarmPreNotice = AlarmPreNoticePreferences(
                enabled = prefs[KEY_ALARM_PRE_NOTICE_ENABLED] ?: false,
                advanceMinutes = AlarmPreNoticePreferences.coerceAdvanceMinutes(
                    prefs[KEY_ALARM_PRE_NOTICE_MINUTES] ?: AlarmPreNoticePreferences.DEFAULT_ADVANCE_MINUTES,
                ),
            ),
            autoSilenceSession = prefs.toAutoSilenceSession(),
            autoUpdateEnabled = prefs[KEY_AUTO_UPDATE_ENABLED] ?: true,
            updatePopupEnabled = prefs[KEY_UPDATE_POPUP_ENABLED] ?: false,
            pluginAutoUpdateCheckEnabled = prefs[KEY_PLUGIN_AUTO_UPDATE_CHECK] ?: true,
            pluginUpdateBadgeEnabled = prefs[KEY_PLUGIN_UPDATE_BADGE] ?: true,
            pluginUpdateCheckIntervalHours = prefs[KEY_PLUGIN_UPDATE_INTERVAL]?.takeIf(::isValidPluginUpdateInterval) ?: 6,
            betaUpdatesEnabled = prefs[KEY_BETA_UPDATES_ENABLED] ?: false,
            lastSeenVersionCode = prefs[KEY_LAST_SEEN_VERSION_CODE] ?: 0,
            announcementAutoPlayEnabled = prefs[KEY_ANNOUNCEMENT_AUTO_PLAY_ENABLED] ?: false,
            appTimeZoneId = prefs[KEY_APP_TIME_ZONE_ID]?.takeIf { it.isNotBlank() },
            ignoredUpdateVersionCode = prefs[KEY_IGNORED_UPDATE_VERSION_CODE],
            updateNoticeVersionCode = prefs[KEY_UPDATE_NOTICE_VERSION_CODE] ?: 0,
            updateNoticeVersionName = prefs[KEY_UPDATE_NOTICE_VERSION_NAME].orEmpty(),
            mutedUpdateVersionCode = prefs[KEY_MUTED_UPDATE_VERSION_CODE],
            pluginRegistryRepo = prefs[KEY_PLUGIN_REGISTRY_REPO]
                ?.takeIf(String::isNotBlank)
                ?: DEFAULT_PLUGIN_REGISTRY_REPO,
            pluginSources = restoredPluginSources(prefs[KEY_PLUGIN_SOURCES], prefs[KEY_PLUGIN_REGISTRY_REPO]),
            componentSources = prefs[KEY_COMPONENT_SOURCES]?.let(::decodeMarketSources)
                ?: listOf(DEFAULT_COMPONENT_REGISTRY_REPO),
            drawerLayout = decodeDrawerLayout(prefs[KEY_DRAWER_LAYOUT]),
            appLayout = decodeAppLayout(prefs[KEY_APP_LAYOUT]),
            bottomBarSize = BottomBarSize.fromId(prefs[KEY_BOTTOM_BAR_SIZE]),
            pluginMarketCacheJson = prefs[KEY_PLUGIN_MARKET_CACHE_JSON].orEmpty(),
            pluginMarketCachedAtMillis = prefs[KEY_PLUGIN_MARKET_CACHED_AT_MILLIS] ?: 0L,
            pluginMarketCachedRegistry = prefs[KEY_PLUGIN_MARKET_CACHED_REGISTRY].orEmpty(),
            componentMarketIndexUrl = prefs[KEY_COMPONENT_MARKET_INDEX_URL]
                ?.takeIf(String::isNotBlank)
                ?: DEFAULT_COMPONENT_MARKET_INDEX_URL,
            privateFilesProviderEnabled = prefs[KEY_PRIVATE_FILES_PROVIDER_ENABLED] ?: false,
            webDavUrl = prefs[KEY_WEBDAV_URL]
                ?.takeIf(String::isNotBlank)
                ?: DEFAULT_WEBDAV_URL,
            webDavUsername = prefs[KEY_WEBDAV_USERNAME].orEmpty(),
            webDavPassword = password,
            aiImportApiUrl = prefs[KEY_AI_IMPORT_API_URL].orEmpty(),
            aiImportApiKey = aiKey,
            aiImportModel = prefs[KEY_AI_IMPORT_MODEL].orEmpty(),
            aiImportTimeoutSeconds = coerceAiImportTimeoutSeconds(
                prefs[KEY_AI_IMPORT_TIMEOUT_SECONDS] ?: DEFAULT_AI_IMPORT_TIMEOUT_SECONDS,
            ),
            loaded = true,
        )

    override suspend fun setThemeMode(mode: ThemeMode) {
        store.edit { prefs -> prefs[KEY_THEME_MODE] = mode.name }
    }

    override suspend fun setVendorPermissionAck(key: String, acked: Boolean) {
        store.edit { prefs ->
            val current = prefs[KEY_VENDOR_PERMISSION_ACKS].orEmpty()
            prefs[KEY_VENDOR_PERMISSION_ACKS] = if (acked) current + key else current - key
        }
    }

    override suspend fun setWidgetPinUnsupportedOnDevice(unsupported: Boolean) {
        store.edit { prefs -> prefs[KEY_WIDGET_PIN_UNSUPPORTED] = unsupported }
    }

    override suspend fun setThemeAccent(accent: ThemeAccent) {
        store.edit { prefs -> prefs[KEY_THEME_ACCENT] = accent.name }
    }

    override suspend fun setThemeCustomColor(argb: Int) {
        store.edit { prefs ->
            prefs[KEY_THEME_CUSTOM_COLOR] = com.x500x.cursimple.core.data.theme.AccentColors.opaque(argb)
            prefs[KEY_THEME_ACCENT] = ThemeAccent.Custom.name
        }
    }

    override suspend fun setAppLanguage(language: AppLanguage) {
        store.edit { prefs -> prefs[KEY_APP_LANGUAGE] = language.name }
    }

    override suspend fun setTermStartDate(date: LocalDate?) {
        store.edit { prefs ->
            if (date == null) {
                prefs.remove(KEY_TERM_START_EPOCH_DAY)
            } else {
                prefs[KEY_TERM_START_EPOCH_DAY] = date.toEpochDay()
            }
        }
    }

    override suspend fun setTermStartUserDecided(decided: Boolean) {
        store.edit { prefs ->
            if (decided) prefs[KEY_TERM_START_USER_DECIDED] = true else prefs.remove(KEY_TERM_START_USER_DECIDED)
        }
    }

    override suspend fun setAdvancedToolsEnabled(enabled: Boolean) {
        // Disable the private-file provider in the same transaction as advanced tools.
        store.edit { prefs ->
            prefs[KEY_ADVANCED_TOOLS] = enabled
            if (!enabled) {
                prefs[KEY_PRIVATE_FILES_PROVIDER_ENABLED] = false
            }
        }
        if (!enabled) {
            mirrorPrivateFilesProviderEnabled(false)
            notifyPrivateFilesProviderRootsChanged()
        }
    }

    override suspend fun setScheduleCourseTextSizeSp(sizeSp: Int) {
        store.edit { prefs -> prefs[KEY_SCHEDULE_COURSE_TEXT_SIZE_SP] = ScheduleTextStylePreferences.coerceTextSizeSp(sizeSp) }
    }

    override suspend fun setScheduleCourseTextColorArgb(argb: Long) {
        store.edit { prefs -> prefs[KEY_SCHEDULE_COURSE_TEXT_COLOR_ARGB] = ScheduleTextStylePreferences.coerceArgb(argb) }
    }

    override suspend fun setScheduleExamTextSizeSp(sizeSp: Int) {
        store.edit { prefs -> prefs[KEY_SCHEDULE_EXAM_TEXT_SIZE_SP] = ScheduleTextStylePreferences.coerceTextSizeSp(sizeSp) }
    }

    override suspend fun setScheduleExamTextColorArgb(argb: Long) {
        store.edit { prefs -> prefs[KEY_SCHEDULE_EXAM_TEXT_COLOR_ARGB] = ScheduleTextStylePreferences.coerceArgb(argb) }
    }

    override suspend fun setScheduleHeaderTextSizeSp(sizeSp: Int) {
        store.edit { prefs -> prefs[KEY_SCHEDULE_HEADER_TEXT_SIZE_SP] = ScheduleTextStylePreferences.coerceTextSizeSp(sizeSp) }
    }

    override suspend fun setScheduleHeaderTextColorArgb(argb: Long) {
        store.edit { prefs -> prefs[KEY_SCHEDULE_HEADER_TEXT_COLOR_ARGB] = ScheduleTextStylePreferences.coerceArgb(argb) }
    }

    override suspend fun setScheduleTodayHeaderBackgroundColorArgb(argb: Long) {
        store.edit { prefs ->
            prefs[KEY_SCHEDULE_TODAY_HEADER_BACKGROUND_COLOR_ARGB] =
                ScheduleTextStylePreferences.coerceArgb(argb)
        }
    }

    override suspend fun setScheduleTextHorizontalCenter(enabled: Boolean) {
        store.edit { prefs -> prefs[KEY_SCHEDULE_TEXT_HORIZONTAL_CENTER] = enabled }
    }

    override suspend fun setScheduleAutoShrinkLongTitles(enabled: Boolean) {
        store.edit { prefs -> prefs[KEY_SCHEDULE_AUTO_SHRINK_LONG_TITLES] = enabled }
    }

    override suspend fun setScheduleTruncationEllipsis(enabled: Boolean) {
        store.edit { prefs -> prefs[KEY_SCHEDULE_TRUNCATION_ELLIPSIS] = enabled }
    }

    override suspend fun setClassNoticeEnabled(enabled: Boolean) {
        store.edit { prefs -> prefs[KEY_CLASS_NOTICE_ENABLED] = enabled }
    }

    override suspend fun setScheduleEventReminderEnabled(enabled: Boolean) {
        store.edit { prefs -> prefs[KEY_EVENT_REMINDER_ENABLED] = enabled }
    }

    override suspend fun setScheduleEventReminderAdvanceMinutes(minutes: Int) {
        store.edit { prefs ->
            prefs[KEY_EVENT_REMINDER_ADVANCE_MINUTES] = EventReminderPreferences.coerceAdvanceMinutes(minutes)
        }
    }

    override suspend fun setScheduleBannerEnabled(enabled: Boolean) {
        store.edit { prefs -> prefs[KEY_SCHEDULE_BANNER_ENABLED] = enabled }
    }

    override suspend fun setScheduleBannerUpcomingClassEnabled(enabled: Boolean) {
        store.edit { prefs -> prefs[KEY_SCHEDULE_BANNER_UPCOMING_CLASS_ENABLED] = enabled }
    }

    override suspend fun setScheduleBannerUpcomingClassMinutes(minutes: Int) {
        store.edit { prefs ->
            prefs[KEY_SCHEDULE_BANNER_UPCOMING_CLASS_MINUTES] =
                ScheduleBannerPreferences.coerceUpcomingMinutes(minutes)
        }
    }

    override suspend fun setScheduleBannerFestivalsEnabled(enabled: Boolean) {
        store.edit { prefs -> prefs[KEY_SCHEDULE_BANNER_FESTIVALS_ENABLED] = enabled }
    }

    override suspend fun setScheduleBannerSolarTermsEnabled(enabled: Boolean) {
        store.edit { prefs -> prefs[KEY_SCHEDULE_BANNER_SOLAR_TERMS_ENABLED] = enabled }
    }

    override suspend fun setScheduleBannerDailyTipsEnabled(enabled: Boolean) {
        store.edit { prefs -> prefs[KEY_SCHEDULE_BANNER_DAILY_TIPS_ENABLED] = enabled }
    }

    override suspend fun dismissScheduleBanner(date: LocalDate, bannerId: String) {
        if (bannerId.isBlank()) return
        val dateText = date.toString()
        store.edit { prefs ->
            val current = prefs.toDismissedScheduleBanners()
            val updatedIds = if (current.date == dateText) current.ids + bannerId else setOf(bannerId)
            prefs[KEY_SCHEDULE_BANNER_DISMISSED_DATE] = dateText
            prefs[KEY_SCHEDULE_BANNER_DISMISSED_IDS] = updatedIds
        }
    }

    override suspend fun setClassNoticeAdvanceMinutes(minutes: Int) {
        store.edit { prefs ->
            prefs[KEY_CLASS_NOTICE_ADVANCE_MINUTES] =
                ClassNoticePreferences.coerceAdvanceMinutes(minutes)
        }
    }

    override suspend fun setClassNoticeHeadsUpEnabled(enabled: Boolean) {
        store.edit { prefs -> prefs[KEY_CLASS_NOTICE_HEADS_UP] = enabled }
    }

    override suspend fun setClassNoticeVibrationEnabled(enabled: Boolean) {
        store.edit { prefs -> prefs[KEY_CLASS_NOTICE_VIBRATION] = enabled }
    }

    override suspend fun setClassNoticeLockScreenEnabled(enabled: Boolean) {
        store.edit { prefs -> prefs[KEY_CLASS_NOTICE_LOCK_SCREEN] = enabled }
    }

    override suspend fun setClassNoticeFocusNotificationEnabled(enabled: Boolean) {
        store.edit { prefs -> prefs[KEY_CLASS_NOTICE_FOCUS] = enabled }
    }

    override suspend fun setClassNoticeSkin(skin: ClassNoticeSkin) {
        store.edit { prefs -> prefs[KEY_CLASS_NOTICE_SKIN] = skin.name }
    }

    override suspend fun setClassNoticeBannerDurationSeconds(seconds: Int) {
        store.edit { prefs ->
            prefs[KEY_CLASS_NOTICE_BANNER_DURATION] = ClassNoticePreferences.coerceBannerDurationSeconds(seconds)
        }
    }

    override suspend fun setClassNoticeAnimation(animation: ClassNoticeAnimation) {
        store.edit { prefs -> prefs[KEY_CLASS_NOTICE_ANIMATION] = animation.name }
    }

    override suspend fun setClassNoticeBlurEnabled(enabled: Boolean) {
        store.edit { prefs -> prefs[KEY_CLASS_NOTICE_BLUR] = enabled }
    }

    override suspend fun setAlarmPreNoticeEnabled(enabled: Boolean) {
        store.edit { prefs -> prefs[KEY_ALARM_PRE_NOTICE_ENABLED] = enabled }
    }

    override suspend fun setAlarmPreNoticeAdvanceMinutes(minutes: Int) {
        store.edit { prefs ->
            prefs[KEY_ALARM_PRE_NOTICE_MINUTES] = AlarmPreNoticePreferences.coerceAdvanceMinutes(minutes)
        }
    }

    override suspend fun setClassNoticeBlurStrength(strength: Int) {
        store.edit { prefs ->
            prefs[KEY_CLASS_NOTICE_BLUR_STRENGTH] =
                ClassNoticePreferences.coerceBlurStrength(strength)
        }
    }

    override suspend fun setScheduleTextVerticalCenter(enabled: Boolean) {
        store.edit { prefs -> prefs[KEY_SCHEDULE_TEXT_VERTICAL_CENTER] = enabled }
    }

    override suspend fun setScheduleCourseCornerRadiusDp(radiusDp: Int) {
        store.edit { prefs -> prefs[KEY_SCHEDULE_COURSE_CORNER_RADIUS_DP] = ScheduleCardStylePreferences.coerceCornerRadiusDp(radiusDp) }
    }

    override suspend fun setScheduleCourseCardHeightDp(heightDp: Int) {
        store.edit { prefs -> prefs[KEY_SCHEDULE_COURSE_CARD_HEIGHT_DP] = ScheduleCardStylePreferences.coerceCardHeightDp(heightDp) }
    }

    override suspend fun setScheduleOpacityPercent(percent: Int) {
        store.edit { prefs -> prefs[KEY_SCHEDULE_OPACITY_PERCENT] = ScheduleCardStylePreferences.coerceOpacityPercent(percent) }
    }

    override suspend fun setScheduleInactiveCourseOpacityPercent(percent: Int) {
        store.edit { prefs -> prefs[KEY_SCHEDULE_INACTIVE_COURSE_OPACITY_PERCENT] = ScheduleCardStylePreferences.coerceOpacityPercent(percent) }
    }

    override suspend fun setScheduleGridBorderColorArgb(argb: Long) {
        store.edit { prefs -> prefs[KEY_SCHEDULE_GRID_BORDER_COLOR_ARGB] = ScheduleCardStylePreferences.coerceArgb(argb) }
    }

    override suspend fun setScheduleGridBorderOpacityPercent(percent: Int) {
        store.edit { prefs -> prefs[KEY_SCHEDULE_GRID_BORDER_OPACITY_PERCENT] = ScheduleCardStylePreferences.coerceOpacityPercent(percent) }
    }

    override suspend fun setScheduleGridBorderWidthDp(widthDp: Float) {
        store.edit { prefs -> prefs[KEY_SCHEDULE_GRID_BORDER_WIDTH_DP] = ScheduleCardStylePreferences.coerceBorderWidthDp(widthDp) }
    }

    override suspend fun setScheduleGridBorderDashed(enabled: Boolean) {
        store.edit { prefs -> prefs[KEY_SCHEDULE_GRID_BORDER_DASHED] = enabled }
    }

    override suspend fun setCoursePaletteStyle(style: CoursePaletteStyle) {
        store.edit { prefs -> prefs[KEY_SCHEDULE_COURSE_PALETTE_STYLE] = style.name }
    }

    override suspend fun setCustomCourseColor(courseKey: String, colorArgb: Long?) {
        store.edit { prefs ->
            prefs.updateCustomCourseColor(courseKey, colorArgb)
        }
    }

    override suspend fun clearCustomCourseColors() {
        store.edit { prefs -> prefs.remove(KEY_SCHEDULE_CUSTOM_COURSE_COLORS) }
    }

    override suspend fun setScheduleBackgroundColorArgb(argb: Long) {
        var previousImageUri: String? = null
        store.edit { prefs ->
            previousImageUri = prefs[KEY_SCHEDULE_BACKGROUND_IMAGE_URI]
            prefs[KEY_SCHEDULE_BACKGROUND_TYPE] = ScheduleBackgroundType.Color.name
            prefs[KEY_SCHEDULE_BACKGROUND_COLOR_ARGB] = ScheduleBackgroundPreferences.coerceArgb(argb)
            prefs.remove(KEY_SCHEDULE_BACKGROUND_IMAGE_URI)
        }
        BackgroundImageOwner.Schedule.deleteReplacedImage(appContext, previousImageUri)
    }

    override suspend fun setScheduleBackgroundImageTransparencyPercent(percent: Int) {
        val coerced = ScheduleBackgroundPreferences.coerceImageTransparencyPercent(percent)
        store.edit { prefs -> prefs[KEY_SCHEDULE_BACKGROUND_IMAGE_TRANSPARENCY_PERCENT] = coerced }
    }

    override suspend fun setScheduleBackgroundImageUri(uri: String) {
        var previousImageUri: String? = null
        store.edit { prefs ->
            previousImageUri = prefs[KEY_SCHEDULE_BACKGROUND_IMAGE_URI]
            prefs[KEY_SCHEDULE_BACKGROUND_TYPE] = ScheduleBackgroundType.Image.name
            prefs[KEY_SCHEDULE_BACKGROUND_IMAGE_URI] = uri
        }
        if (previousImageUri != uri) {
            BackgroundImageOwner.Schedule.deleteReplacedImage(appContext, previousImageUri)
        }
    }

    override suspend fun clearScheduleBackgroundImage() {
        var previousImageUri: String? = null
        store.edit { prefs ->
            previousImageUri = prefs[KEY_SCHEDULE_BACKGROUND_IMAGE_URI]
            prefs[KEY_SCHEDULE_BACKGROUND_TYPE] = ScheduleBackgroundType.Color.name
            prefs.remove(KEY_SCHEDULE_BACKGROUND_IMAGE_URI)
        }
        BackgroundImageOwner.Schedule.deleteReplacedImage(appContext, previousImageUri)
    }

    override suspend fun setScheduleBackgroundUseHeaderColor() {
        var previousImageUri: String? = null
        store.edit { prefs ->
            previousImageUri = prefs[KEY_SCHEDULE_BACKGROUND_IMAGE_URI]
            prefs[KEY_SCHEDULE_BACKGROUND_TYPE] = ScheduleBackgroundType.Header.name
            prefs.remove(KEY_SCHEDULE_BACKGROUND_IMAGE_URI)
            prefs.remove(KEY_SCHEDULE_BACKGROUND_COLOR_ARGB)
            prefs.remove(KEY_SCHEDULE_BACKGROUND_IMAGE_TRANSPARENCY_PERCENT)
        }
        BackgroundImageOwner.Schedule.deleteReplacedImage(appContext, previousImageUri)
    }

    override suspend fun setScheduleCustomColorsAdaptToTheme(enabled: Boolean) {
        store.edit { prefs -> prefs[KEY_SCHEDULE_CUSTOM_COLORS_ADAPT_TO_THEME] = enabled }
    }

    override suspend fun setScheduleNodeColumnTimeEnabled(enabled: Boolean) {
        store.edit { prefs -> prefs[KEY_SCHEDULE_DISPLAY_NODE_COLUMN_TIME_ENABLED] = enabled }
    }

    override suspend fun setTodayOverviewEnabled(enabled: Boolean) {
        store.edit { prefs -> prefs[KEY_TODAY_OVERVIEW_ENABLED] = enabled }
    }

    override suspend fun setCourseEndWarningMode(mode: com.x500x.cursimple.core.kernel.model.CourseEndWarningMode) {
        store.edit { prefs -> prefs[KEY_SCHEDULE_DISPLAY_COURSE_END_WARNING_MODE] = mode.name }
    }

    override suspend fun setScheduleSaturdayVisible(visible: Boolean) {
        store.edit { prefs -> prefs[KEY_SCHEDULE_DISPLAY_SATURDAY_VISIBLE] = visible }
    }

    override suspend fun setCourseDragEnabled(enabled: Boolean) {
        store.edit { prefs -> prefs[KEY_SCHEDULE_DISPLAY_COURSE_DRAG_ENABLED] = enabled }
    }

    override suspend fun setCourseSessionCountIncludeHolidays(include: Boolean) {
        store.edit { prefs -> prefs[KEY_COURSE_SESSION_COUNT_INCLUDE_HOLIDAYS] = include }
    }

    override suspend fun setPluginTimetableRowVisible(pluginId: String, rowId: String, visible: Boolean) {
        require(pluginId.isNotBlank() && rowId.matches(pluginTimetableRowIdPattern))
        store.edit { prefs ->
            val current = decodePluginTimetableRows(prefs[KEY_PLUGIN_TIMETABLE_ROWS].orEmpty())
            val rows = current[pluginId].orEmpty() + (rowId to visible)
            prefs[KEY_PLUGIN_TIMETABLE_ROWS] = json.encodeToString(current + (pluginId to rows))
        }
    }

    override suspend fun setSchedulePinchZoomEnabled(enabled: Boolean) {
        store.edit { prefs -> prefs[KEY_SCHEDULE_DISPLAY_PINCH_ZOOM_ENABLED] = enabled }
    }

    override suspend fun setScheduleWeekStartDay(day: WeekStartDay) {
        store.edit { prefs -> prefs[KEY_SCHEDULE_DISPLAY_WEEK_START_DAY] = day.name }
    }

    override suspend fun setScheduleWeekendVisible(visible: Boolean) {
        store.edit { prefs -> prefs[KEY_SCHEDULE_DISPLAY_WEEKEND_VISIBLE] = visible }
    }

    override suspend fun setScheduleRowFitMode(mode: ScheduleRowFitMode) {
        store.edit { prefs -> prefs[KEY_SCHEDULE_DISPLAY_ROW_FIT_MODE] = mode.name }
    }

    override suspend fun setScheduleAutoScrollWhenCrowded(enabled: Boolean) {
        store.edit { prefs -> prefs[KEY_SCHEDULE_DISPLAY_AUTO_SCROLL_WHEN_CROWDED] = enabled }
    }

    override suspend fun setScheduleLocationVisible(visible: Boolean) {
        store.edit { prefs -> prefs[KEY_SCHEDULE_DISPLAY_LOCATION_VISIBLE] = visible }
    }

    override suspend fun setScheduleLocationAtPrefix(enabled: Boolean) {
        store.edit { prefs -> prefs[KEY_SCHEDULE_DISPLAY_LOCATION_AT_PREFIX] = enabled }
    }

    override suspend fun setScheduleTeacherVisible(visible: Boolean) {
        store.edit { prefs -> prefs[KEY_SCHEDULE_DISPLAY_TEACHER_VISIBLE] = visible }
    }

    override suspend fun setTotalScheduleDisplayEnabled(enabled: Boolean) {
        store.edit { prefs -> prefs[KEY_SCHEDULE_DISPLAY_TOTAL_SCHEDULE_DISPLAY_ENABLED] = enabled }
    }

    override suspend fun setPluginEnabled(pluginKey: String, enabled: Boolean) {
        val normalizedKey = pluginKey.trim()
        if (normalizedKey.isBlank()) return
        val legacyPluginId = normalizedKey.substringBefore(':').takeIf { normalizedKey.contains(':') }
        store.edit { prefs ->
            val current = prefs[KEY_ENABLED_PLUGIN_IDS].orEmpty().toMutableSet()
            if (legacyPluginId != null) {
                current -= legacyPluginId
            }
            if (enabled) current += normalizedKey else current -= normalizedKey
            prefs[KEY_ENABLED_PLUGIN_IDS] = current
        }
    }

    override suspend fun setDebugForcedDateTime(dateTime: LocalDateTime?) {
        store.edit { prefs ->
            // Clear the legacy date-only key when saving the clock override.
            prefs.remove(KEY_DEBUG_FORCED_DATE_EPOCH_DAY)
            if (dateTime == null) {
                prefs.remove(KEY_DEBUG_FORCED_DATETIME)
            } else {
                prefs[KEY_DEBUG_FORCED_DATETIME] = dateTime.toString()
            }
        }
    }

    override suspend fun setDisclaimerAccepted(accepted: Boolean) {
        store.edit { prefs -> prefs[KEY_DISCLAIMER_ACCEPTED] = accepted }
    }

    override suspend fun markFirstRunPermissionsReviewed() {
        store.edit { prefs -> prefs[KEY_FIRST_RUN_PERMISSIONS_REVIEWED] = true }
    }

    override suspend fun setFirstRunGuideCompleted(completed: Boolean) {
        store.edit { prefs -> prefs[KEY_FIRST_RUN_GUIDE_COMPLETED] = completed }
    }

    override suspend fun setAlarmBackend(backend: ReminderAlarmBackend) {
        store.edit { prefs -> prefs[KEY_ALARM_BACKEND] = backend.name }
    }

    override suspend fun setAlarmRingtoneUri(uri: String?) {
        var previousUri: String? = null
        store.edit { prefs ->
            previousUri = prefs[KEY_ALARM_RINGTONE_URI]
            val normalized = uri?.takeIf { it.isNotBlank() }
            if (normalized == null) {
                prefs.remove(KEY_ALARM_RINGTONE_URI)
            } else {
                prefs[KEY_ALARM_RINGTONE_URI] = normalized
            }
        }
        if (previousUri != uri) {
            releasePersistedReadPermission(previousUri)
        }
    }

    override suspend fun setAlarmAlertMode(mode: AlarmAlertMode) {
        store.edit { prefs -> prefs[KEY_ALARM_ALERT_MODE] = mode.name }
    }

    override suspend fun setAlarmRingDurationSeconds(seconds: Int) {
        store.edit { prefs ->
            prefs[KEY_ALARM_RING_DURATION_SECONDS] = seconds.coerceIn(
                MIN_RING_DURATION_SECONDS,
                MAX_RING_DURATION_SECONDS,
            )
        }
    }

    override suspend fun setAlarmRepeatIntervalSeconds(seconds: Int) {
        store.edit { prefs ->
            prefs[KEY_ALARM_REPEAT_INTERVAL_SECONDS] = seconds.coerceIn(
                MIN_REPEAT_INTERVAL_SECONDS,
                MAX_REPEAT_INTERVAL_SECONDS,
            )
        }
    }

    override suspend fun setAlarmRepeatCount(count: Int) {
        store.edit { prefs ->
            prefs[KEY_ALARM_REPEAT_COUNT] = count.coerceIn(MIN_REPEAT_COUNT, MAX_REPEAT_COUNT)
        }
    }

    override suspend fun markAlarmPollAt(millis: Long) {
        store.edit { prefs -> prefs[KEY_LAST_ALARM_POLL_AT_MILLIS] = millis.coerceAtLeast(0L) }
    }

    override suspend fun tryClaimAlarmPoll(nowMillis: Long, minIntervalMillis: Long): Boolean {
        var claimed = false
        store.edit { prefs ->
            val previous = prefs[KEY_LAST_ALARM_POLL_AT_MILLIS] ?: 0L
            val elapsed = nowMillis - previous
            if (previous == 0L || elapsed < 0L || elapsed >= minIntervalMillis) {
                prefs[KEY_LAST_ALARM_POLL_AT_MILLIS] = nowMillis.coerceAtLeast(0L)
                claimed = true
            }
        }
        return claimed
    }

    override suspend fun setAutoSilenceEnabled(enabled: Boolean) {
        store.edit { prefs -> prefs[KEY_AUTO_SILENCE_ENABLED] = enabled }
    }

    override suspend fun setAutoSilenceMode(mode: AutoSilenceMode) {
        store.edit { prefs -> prefs[KEY_AUTO_SILENCE_MODE] = mode.name }
    }

    override suspend fun saveAutoSilenceSession(session: AutoSilenceSession) {
        store.edit { prefs ->
            prefs[KEY_AUTO_SILENCE_SESSION_ACTIVE] = session.active
            prefs[KEY_AUTO_SILENCE_SESSION_MODE] = session.mode.name
            prefs[KEY_AUTO_SILENCE_SESSION_PREVIOUS_RINGER_MODE] = session.previousRingerMode
            prefs[KEY_AUTO_SILENCE_SESSION_PREVIOUS_INTERRUPTION_FILTER] = session.previousInterruptionFilter
            prefs[KEY_AUTO_SILENCE_SESSION_APPLIED_RINGER_MODE] = session.appliedRingerMode
            prefs[KEY_AUTO_SILENCE_SESSION_APPLIED_INTERRUPTION_FILTER] = session.appliedInterruptionFilter
            prefs[KEY_AUTO_SILENCE_SESSION_STARTED_AT_MILLIS] = session.startedAtMillis
            prefs[KEY_AUTO_SILENCE_SESSION_PLANNED_END_AT_MILLIS] = session.plannedEndAtMillis
            prefs[KEY_AUTO_SILENCE_SESSION_SUPPRESSED_UNTIL_MILLIS] = session.suppressedUntilMillis
        }
    }

    override suspend fun clearAutoSilenceSession(suppressedUntilMillis: Long) {
        store.edit { prefs ->
            prefs.remove(KEY_AUTO_SILENCE_SESSION_ACTIVE)
            prefs.remove(KEY_AUTO_SILENCE_SESSION_MODE)
            prefs.remove(KEY_AUTO_SILENCE_SESSION_PREVIOUS_RINGER_MODE)
            prefs.remove(KEY_AUTO_SILENCE_SESSION_PREVIOUS_INTERRUPTION_FILTER)
            prefs.remove(KEY_AUTO_SILENCE_SESSION_APPLIED_RINGER_MODE)
            prefs.remove(KEY_AUTO_SILENCE_SESSION_APPLIED_INTERRUPTION_FILTER)
            prefs.remove(KEY_AUTO_SILENCE_SESSION_STARTED_AT_MILLIS)
            prefs.remove(KEY_AUTO_SILENCE_SESSION_PLANNED_END_AT_MILLIS)
            if (suppressedUntilMillis > 0L) {
                prefs[KEY_AUTO_SILENCE_SESSION_SUPPRESSED_UNTIL_MILLIS] = suppressedUntilMillis
            } else {
                prefs.remove(KEY_AUTO_SILENCE_SESSION_SUPPRESSED_UNTIL_MILLIS)
            }
        }
    }

    override suspend fun setBetaUpdatesEnabled(enabled: Boolean) {
        store.edit { prefs ->
            if ((prefs[KEY_BETA_UPDATES_ENABLED] ?: false) != enabled) {
                prefs.writeUpdateNotice(versionCode = null)
            }
            prefs[KEY_BETA_UPDATES_ENABLED] = enabled
        }
    }

    override suspend fun setLastSeenVersionCode(versionCode: Int) {
        store.edit { prefs -> prefs[KEY_LAST_SEEN_VERSION_CODE] = versionCode }
    }

    override suspend fun setAnnouncementAutoPlayEnabled(enabled: Boolean) {
        store.edit { prefs -> prefs[KEY_ANNOUNCEMENT_AUTO_PLAY_ENABLED] = enabled }
    }

    override suspend fun setAppTimeZoneId(zoneId: String?) {
        store.edit { prefs ->
            val trimmed = zoneId?.trim().orEmpty()
            if (trimmed.isEmpty()) prefs.remove(KEY_APP_TIME_ZONE_ID) else prefs[KEY_APP_TIME_ZONE_ID] = trimmed
        }
    }

    override suspend fun setAutoUpdateEnabled(enabled: Boolean) {
        store.edit { prefs -> prefs[KEY_AUTO_UPDATE_ENABLED] = enabled }
    }

    override suspend fun setUpdatePopupEnabled(enabled: Boolean) {
        store.edit { prefs -> prefs[KEY_UPDATE_POPUP_ENABLED] = enabled }
    }
    override suspend fun setPluginUpdateOptions(autoCheck: Boolean, badge: Boolean, intervalHours: Int) {
        require(isValidPluginUpdateInterval(intervalHours))
        store.edit { prefs ->
            prefs[KEY_PLUGIN_AUTO_UPDATE_CHECK] = autoCheck
            prefs[KEY_PLUGIN_UPDATE_BADGE] = badge
            prefs[KEY_PLUGIN_UPDATE_INTERVAL] = intervalHours
        }
    }

    override suspend fun setIgnoredUpdateVersionCode(versionCode: Int?) {
        store.edit { prefs ->
            if (versionCode == null) {
                prefs.remove(KEY_IGNORED_UPDATE_VERSION_CODE)
            } else {
                prefs[KEY_IGNORED_UPDATE_VERSION_CODE] = versionCode
            }
        }
    }

    override suspend fun setUpdateNotice(versionCode: Int, versionName: String, expectedBetaChannel: Boolean?) {
        store.edit { it.writeUpdateNotice(versionCode, versionName, expectedBetaChannel) }
    }

    override suspend fun clearUpdateNotice(expectedBetaChannel: Boolean?) {
        store.edit { it.writeUpdateNotice(versionCode = null, expectedBetaChannel = expectedBetaChannel) }
    }

    override suspend fun setMutedUpdateVersionCode(versionCode: Int?) {
        store.edit { prefs ->
            if (versionCode == null) {
                prefs.remove(KEY_MUTED_UPDATE_VERSION_CODE)
            } else {
                prefs[KEY_MUTED_UPDATE_VERSION_CODE] = versionCode
            }
        }
    }

    override suspend fun setPluginRegistryRepo(repo: String) {
        store.edit { prefs -> prefs[KEY_PLUGIN_REGISTRY_REPO] = repo.trim() }
    }

    override suspend fun setPluginSources(sources: List<String>) {
        store.edit { prefs -> prefs[KEY_PLUGIN_SOURCES] = encodeMarketSources(sources) }
    }

    override suspend fun setDrawerLayout(layout: DrawerLayout) {
        store.edit { prefs -> prefs[KEY_DRAWER_LAYOUT] = encodeDrawerLayout(layout) }
    }

    override suspend fun setBottomBarSize(size: BottomBarSize) {
        store.edit { prefs -> prefs[KEY_BOTTOM_BAR_SIZE] = size.id }
    }

    override suspend fun setAppLayout(selection: AppLayoutSelection?) {
        store.edit { prefs ->
            val encoded = encodeAppLayout(selection)
            if (encoded == null) prefs.remove(KEY_APP_LAYOUT) else prefs[KEY_APP_LAYOUT] = encoded
        }
    }

    override suspend fun clearComponentLayout(ownerId: String) {
        store.edit { prefs ->
            // A delayed release or uninstall must not clear a newer host or component choice.
            if (decodeAppLayout(prefs[KEY_APP_LAYOUT])?.componentOwnerId == ownerId) prefs.remove(KEY_APP_LAYOUT)
        }
    }

    override suspend fun setComponentSources(sources: List<String>) {
        store.edit { prefs -> prefs[KEY_COMPONENT_SOURCES] = encodeMarketSources(sources) }
    }

    override suspend fun setPluginMarketCache(json: String, atMillis: Long, registry: String) {
        updatePluginMarketCache(atMillis = atMillis, registry = registry) { json }
    }

    override suspend fun updatePluginMarketCache(
        atMillis: Long?,
        registry: String?,
        transform: (String) -> String,
    ) {
        store.edit { prefs ->
            val updated = transform(prefs[KEY_PLUGIN_MARKET_CACHE_JSON].orEmpty())
            if (updated.isBlank()) {
                prefs.remove(KEY_PLUGIN_MARKET_CACHE_JSON)
            } else {
                prefs[KEY_PLUGIN_MARKET_CACHE_JSON] = updated
            }
            if (atMillis != null) {
                prefs[KEY_PLUGIN_MARKET_CACHED_AT_MILLIS] = atMillis.coerceAtLeast(0L)
            }
            if (registry != null) {
                val trimmedRegistry = registry.trim()
                if (trimmedRegistry.isEmpty()) {
                    prefs.remove(KEY_PLUGIN_MARKET_CACHED_REGISTRY)
                } else {
                    prefs[KEY_PLUGIN_MARKET_CACHED_REGISTRY] = trimmedRegistry
                }
            }
        }
    }

    override suspend fun setComponentMarketIndexUrl(url: String) {
        store.edit { prefs -> prefs[KEY_COMPONENT_MARKET_INDEX_URL] = url.trim() }
    }

    override suspend fun setPrivateFilesProviderEnabled(enabled: Boolean) {
        store.edit { prefs -> prefs[KEY_PRIVATE_FILES_PROVIDER_ENABLED] = enabled }
        mirrorPrivateFilesProviderEnabled(enabled)
        notifyPrivateFilesProviderRootsChanged()
    }

    override suspend fun setWebDavSettings(url: String, username: String, password: String) {
        store.edit { prefs ->
            val normalizedUrl = url.trim()
            if (normalizedUrl.isBlank()) {
                prefs.remove(KEY_WEBDAV_URL)
            } else {
                prefs[KEY_WEBDAV_URL] = normalizedUrl
            }
            prefs[KEY_WEBDAV_USERNAME] = username.trim()
            webDavPreference.save(prefs, password)
        }
    }

    override suspend fun setAiImportSettings(apiUrl: String, apiKey: String, model: String, timeoutSeconds: Int) {
        store.edit { prefs ->
            val normalizedApiUrl = apiUrl.trim()
            if (normalizedApiUrl.isBlank()) {
                prefs.remove(KEY_AI_IMPORT_API_URL)
            } else {
                prefs[KEY_AI_IMPORT_API_URL] = normalizedApiUrl
            }
            aiKeyPreference.save(prefs, apiKey.trim())
            val normalizedModel = model.trim()
            if (normalizedModel.isBlank()) {
                prefs.remove(KEY_AI_IMPORT_MODEL)
            } else {
                prefs[KEY_AI_IMPORT_MODEL] = normalizedModel
            }
            prefs[KEY_AI_IMPORT_TIMEOUT_SECONDS] = coerceAiImportTimeoutSeconds(timeoutSeconds)
        }
    }

    override suspend fun setTimelineIndicatorEnabled(enabled: Boolean) {
        store.edit { prefs -> prefs[KEY_SCHEDULE_DISPLAY_TIMELINE_INDICATOR_ENABLED] = enabled }
    }

    override suspend fun setGridDashedLinesEnabled(enabled: Boolean) {
        store.edit { prefs -> prefs[KEY_SCHEDULE_DISPLAY_GRID_DASHED_LINES_ENABLED] = enabled }
    }

    override suspend fun setDayViewEventsEnabled(enabled: Boolean) {
        store.edit { prefs -> prefs[KEY_SCHEDULE_DISPLAY_DAY_EVENTS] = enabled }
    }

    override suspend fun setInactiveCourseDisplayMode(mode: InactiveCourseDisplayMode) {
        store.edit { prefs -> prefs[KEY_SCHEDULE_DISPLAY_INACTIVE_COURSE_MODE] = mode.name }
    }

    override suspend fun setPeriodBreakDividersEnabled(enabled: Boolean) {
        store.edit { prefs -> prefs[KEY_SCHEDULE_DISPLAY_PERIOD_BREAK_DIVIDERS_ENABLED] = enabled }
    }

    override suspend fun setTimeColumnWidthDp(widthDp: Int) {
        store.edit { prefs ->
            if (widthDp <= 0) {
                prefs.remove(KEY_SCHEDULE_DISPLAY_TIME_COLUMN_WIDTH_DP)
            } else {
                prefs[KEY_SCHEDULE_DISPLAY_TIME_COLUMN_WIDTH_DP] = widthDp.coerceIn(MIN_TIME_COLUMN_WIDTH_DP, MAX_TIME_COLUMN_WIDTH_DP)
            }
        }
    }

    override suspend fun setEveningBriefingEnabled(enabled: Boolean) {
        store.edit { prefs -> prefs[KEY_CLASS_NOTICE_EVENING_BRIEFING_ENABLED] = enabled }
    }

    override suspend fun setTransitReminderEnabled(enabled: Boolean) {
        store.edit { prefs -> prefs[KEY_CLASS_NOTICE_TRANSIT_REMINDER_ENABLED] = enabled }
    }

    override suspend fun setExamAlertEnabled(enabled: Boolean) {
        store.edit { prefs -> prefs[KEY_CLASS_NOTICE_EXAM_ALERT_ENABLED] = enabled }
    }

    override suspend fun resetScheduleAppearanceAndDisplay() {
        var previousImageUri: String? = null
        store.edit { prefs ->
            previousImageUri = prefs[KEY_SCHEDULE_BACKGROUND_IMAGE_URI]
            prefs.removeScheduleAppearanceAndDisplay()
        }
        BackgroundImageOwner.Schedule.deleteReplacedImage(appContext, previousImageUri)
    }

    override suspend fun resetAllSettings() {
        var previousImageUri: String? = null
        var previousAlarmRingtoneUri: String? = null
        store.edit { prefs ->
            previousImageUri = prefs[KEY_SCHEDULE_BACKGROUND_IMAGE_URI]
            previousAlarmRingtoneUri = prefs[KEY_ALARM_RINGTONE_URI]
            prefs.removeAllSettings()
        }
        BackgroundImageOwner.Schedule.deleteReplacedImage(appContext, previousImageUri)
        releasePersistedReadPermission(previousAlarmRingtoneUri)
        mirrorPrivateFilesProviderEnabled(false)
        notifyPrivateFilesProviderRootsChanged()
    }

    suspend fun exportBackupSnapshot(): PreferencesStoreSnapshot =
        store.exportSnapshot(
            storeName = AppBackupStores.USER_PREFERENCES,
            excludedKeyNames = USER_PREFERENCES_CREDENTIAL_KEYS,
        )

    suspend fun restoreBackupSnapshot(snapshot: PreferencesStoreSnapshot) {
        val before = store.data.first()
        val previousImageUri = before[KEY_SCHEDULE_BACKGROUND_IMAGE_URI]
        val previousAlarmRingtoneUri = before[KEY_ALARM_RINGTONE_URI]
        store.restoreSnapshot(snapshot, preservedKeyNames = USER_PREFERENCES_CREDENTIAL_KEYS)
        val restored = store.data.first()
        val privateFilesProviderEnabled = restored[KEY_PRIVATE_FILES_PROVIDER_ENABLED] ?: false
        mirrorPrivateFilesProviderEnabled(privateFilesProviderEnabled)
        notifyPrivateFilesProviderRootsChanged()
        if (previousImageUri != restored[KEY_SCHEDULE_BACKGROUND_IMAGE_URI]) {
            BackgroundImageOwner.Schedule.deleteReplacedImage(appContext, previousImageUri)
        }
        if (shouldReleasePersistedUriPermission(previousAlarmRingtoneUri, restored[KEY_ALARM_RINGTONE_URI])) {
            releasePersistedReadPermission(previousAlarmRingtoneUri)
        }
    }

    override suspend fun seedEnabledPlugins(pluginKeys: Set<String>) {
        store.edit { prefs ->
            if (prefs[KEY_PLUGINS_SEEDED] == true) return@edit
            val current = prefs[KEY_ENABLED_PLUGIN_IDS].orEmpty().toMutableSet()
            current += pluginKeys.map { it.trim() }.filter { it.isNotBlank() }
            prefs[KEY_ENABLED_PLUGIN_IDS] = current
            prefs[KEY_PLUGINS_SEEDED] = true
        }
    }

    override suspend fun upsertTemporaryScheduleOverride(override: TemporaryScheduleOverride) {
        editTemporaryScheduleOverrides { current -> current.filterNot { it.id == override.id } + override }
    }

    override suspend fun removeTemporaryScheduleOverride(id: String) {
        editTemporaryScheduleOverrides { current -> current.filterNot { it.id == id } }
    }

    suspend fun editTemporaryScheduleOverrides(
        edit: (List<TemporaryScheduleOverride>) -> List<TemporaryScheduleOverride>,
    ) {
        store.edit { prefs ->
            val current = decodeTemporaryScheduleOverrides(prefs[KEY_TEMPORARY_SCHEDULE_OVERRIDES_JSON])
            val next = edit(current)
            if (next == current) return@edit
            if (next.isEmpty()) {
                prefs.remove(KEY_TEMPORARY_SCHEDULE_OVERRIDES_JSON)
            } else {
                prefs[KEY_TEMPORARY_SCHEDULE_OVERRIDES_JSON] = json.encodeToString(next)
            }
        }
    }

    override suspend fun clearTemporaryScheduleOverrides() {
        store.edit { prefs ->
            prefs.remove(KEY_TEMPORARY_SCHEDULE_OVERRIDES_JSON)
        }
    }

    override suspend fun setHolidayCalendarBuiltInEnabled(enabled: Boolean) {
        store.edit { prefs -> prefs[KEY_HOLIDAY_CALENDAR_BUILT_IN_ENABLED] = enabled }
    }

    override suspend fun upsertHolidayCalendarEntry(entry: HolidayCalendarEntry) {
        store.edit { prefs ->
            val current = HolidayCalendarSettings(
                entries = decodeHolidayCalendarEntries(prefs[KEY_HOLIDAY_CALENDAR_ENTRIES_JSON]),
            )
            val next = current.withEntry(entry).entries
            if (next.isEmpty()) {
                prefs.remove(KEY_HOLIDAY_CALENDAR_ENTRIES_JSON)
            } else {
                prefs[KEY_HOLIDAY_CALENDAR_ENTRIES_JSON] = json.encodeToString(next)
            }
        }
    }

    override suspend fun removeHolidayCalendarEntry(date: String) {
        val target = runCatching { LocalDate.parse(date) }.getOrNull()
        store.edit { prefs ->
            val next = decodeHolidayCalendarEntries(prefs[KEY_HOLIDAY_CALENDAR_ENTRIES_JSON])
                .filterNot { it.date == date || (target != null && it.localDate() == target) }
            if (next.isEmpty()) {
                prefs.remove(KEY_HOLIDAY_CALENDAR_ENTRIES_JSON)
            } else {
                prefs[KEY_HOLIDAY_CALENDAR_ENTRIES_JSON] = json.encodeToString(next)
            }
        }
    }

    override suspend fun clearHolidayCalendarEntries() {
        store.edit { prefs -> prefs.remove(KEY_HOLIDAY_CALENDAR_ENTRIES_JSON) }
    }

    override suspend fun putSyncedHolidayYears(years: List<SyncedHolidayYear>) {
        if (years.isEmpty()) return
        store.edit { prefs ->
            val merged = decodeSyncedHolidayYears(prefs[KEY_HOLIDAY_CALENDAR_SYNCED_JSON])
                .filterNot { cached -> years.any { it.year == cached.year } }
                .plus(years)
                .sortedBy { it.year }
            prefs[KEY_HOLIDAY_CALENDAR_SYNCED_JSON] = json.encodeToString(merged)
        }
    }

    override suspend fun setSkipRemindersOnHoliday(enabled: Boolean) {
        store.edit { prefs -> prefs[KEY_SKIP_REMINDERS_ON_HOLIDAY] = enabled }
    }

    override suspend fun setAlarmKeepAliveEnabled(enabled: Boolean) {
        store.edit { prefs -> prefs[KEY_ALARM_KEEP_ALIVE] = enabled }
    }

    override suspend fun markNotificationPermissionStartupAsked() {
        store.edit { prefs -> prefs[KEY_NOTIFICATION_PERMISSION_ASKED] = true }
    }

    override suspend fun markIslandStartupPromptShown() {
        store.edit { prefs -> prefs[KEY_ISLAND_PROMPT_SHOWN] = true }
    }

    override suspend fun setReminderMuted(date: String, muted: Boolean) {
        store.edit { prefs ->
            val current = prefs[KEY_REMINDER_MUTED_DATES].orEmpty().toMutableSet()
            if (muted) current += date else current -= date
            if (current.isEmpty()) {
                prefs.remove(KEY_REMINDER_MUTED_DATES)
            } else {
                prefs[KEY_REMINDER_MUTED_DATES] = current
            }
        }
    }

    override suspend fun clearSyncedHolidayYears() {
        store.edit { prefs -> prefs.remove(KEY_HOLIDAY_CALENDAR_SYNCED_JSON) }
    }

    private fun decodeSyncedHolidayYears(raw: String?): List<SyncedHolidayYear> =
        syncedHolidayYearsDecoder.decodeOrNull(raw).orEmpty()

    private fun decodeHolidayCalendarEntries(raw: String?): List<HolidayCalendarEntry> =
        holidayEntriesDecoder.decodeOrNull(raw).orEmpty()

    private fun decodeTemporaryScheduleOverrides(raw: String?): List<TemporaryScheduleOverride> =
        overridesDecoder.decodeOrNull(raw).orEmpty()

    private fun Preferences.toScheduleTextStyle(): ScheduleTextStylePreferences {
        return ScheduleTextStylePreferences(
            courseTextSizeSp = ScheduleTextStylePreferences.coerceTextSizeSp(
                this[KEY_SCHEDULE_COURSE_TEXT_SIZE_SP] ?: ScheduleTextStylePreferences.DEFAULT_COURSE_TEXT_SIZE_SP,
            ),
            courseTextColorArgb = ScheduleTextStylePreferences.coerceArgb(
                this[KEY_SCHEDULE_COURSE_TEXT_COLOR_ARGB] ?: ScheduleTextStylePreferences.DEFAULT_TEXT_COLOR_ARGB,
            ),
            examTextSizeSp = ScheduleTextStylePreferences.coerceTextSizeSp(
                this[KEY_SCHEDULE_EXAM_TEXT_SIZE_SP] ?: ScheduleTextStylePreferences.DEFAULT_EXAM_TEXT_SIZE_SP,
            ),
            examTextColorArgb = ScheduleTextStylePreferences.coerceArgb(
                this[KEY_SCHEDULE_EXAM_TEXT_COLOR_ARGB] ?: ScheduleTextStylePreferences.DEFAULT_TEXT_COLOR_ARGB,
            ),
            headerTextSizeSp = ScheduleTextStylePreferences.coerceTextSizeSp(
                this[KEY_SCHEDULE_HEADER_TEXT_SIZE_SP] ?: ScheduleTextStylePreferences.DEFAULT_HEADER_TEXT_SIZE_SP,
            ),
            headerTextColorArgb = ScheduleTextStylePreferences.coerceArgb(
                this[KEY_SCHEDULE_HEADER_TEXT_COLOR_ARGB] ?: ScheduleTextStylePreferences.DEFAULT_HEADER_TEXT_COLOR_ARGB,
            ),
            headerTextColorCustomized = this.contains(KEY_SCHEDULE_HEADER_TEXT_COLOR_ARGB),
            todayHeaderBackgroundColorArgb = ScheduleTextStylePreferences.coerceArgb(
                this[KEY_SCHEDULE_TODAY_HEADER_BACKGROUND_COLOR_ARGB]
                    ?: ScheduleTextStylePreferences.DEFAULT_TODAY_HEADER_BACKGROUND_COLOR_ARGB,
            ),
            todayHeaderBackgroundColorCustomized =
                this.contains(KEY_SCHEDULE_TODAY_HEADER_BACKGROUND_COLOR_ARGB),
            horizontalCenter = this[KEY_SCHEDULE_TEXT_HORIZONTAL_CENTER] ?: false,
            verticalCenter = this[KEY_SCHEDULE_TEXT_VERTICAL_CENTER] ?: false,
            autoShrinkLongTitles = this[KEY_SCHEDULE_AUTO_SHRINK_LONG_TITLES] ?: false,
            truncationEllipsis = this[KEY_SCHEDULE_TRUNCATION_ELLIPSIS] ?: false,
        )
    }

    private fun Preferences.toScheduleCardStyle(): ScheduleCardStylePreferences {
        return ScheduleCardStylePreferences(
            courseCornerRadiusDp = ScheduleCardStylePreferences.coerceCornerRadiusDp(
                this[KEY_SCHEDULE_COURSE_CORNER_RADIUS_DP] ?: ScheduleCardStylePreferences.DEFAULT_COURSE_CORNER_RADIUS_DP,
            ),
            courseCardHeightDp = ScheduleCardStylePreferences.coerceCardHeightDp(
                this[KEY_SCHEDULE_COURSE_CARD_HEIGHT_DP] ?: ScheduleCardStylePreferences.DEFAULT_COURSE_CARD_HEIGHT_DP,
            ),
            scheduleOpacityPercent = ScheduleCardStylePreferences.coerceOpacityPercent(
                this[KEY_SCHEDULE_OPACITY_PERCENT] ?: ScheduleCardStylePreferences.DEFAULT_SCHEDULE_OPACITY_PERCENT,
            ),
            inactiveCourseOpacityPercent = ScheduleCardStylePreferences.coerceOpacityPercent(
                this[KEY_SCHEDULE_INACTIVE_COURSE_OPACITY_PERCENT]
                    ?: ScheduleCardStylePreferences.DEFAULT_INACTIVE_COURSE_OPACITY_PERCENT,
            ),
            gridBorderColorArgb = ScheduleCardStylePreferences.coerceArgb(
                this[KEY_SCHEDULE_GRID_BORDER_COLOR_ARGB] ?: ScheduleCardStylePreferences.DEFAULT_GRID_BORDER_COLOR_ARGB,
            ),
            gridBorderOpacityPercent = ScheduleCardStylePreferences.coerceOpacityPercent(
                this[KEY_SCHEDULE_GRID_BORDER_OPACITY_PERCENT]
                    ?: ScheduleCardStylePreferences.DEFAULT_GRID_BORDER_OPACITY_PERCENT,
            ),
            gridBorderWidthDp = ScheduleCardStylePreferences.coerceBorderWidthDp(
                this[KEY_SCHEDULE_GRID_BORDER_WIDTH_DP] ?: ScheduleCardStylePreferences.DEFAULT_GRID_BORDER_WIDTH_DP,
            ),
            gridBorderDashed = this[KEY_SCHEDULE_GRID_BORDER_DASHED] ?: true,
            coursePaletteStyle = this[KEY_SCHEDULE_COURSE_PALETTE_STYLE]?.let {
                runCatching { CoursePaletteStyle.valueOf(it) }.getOrNull()
            } ?: CoursePaletteStyle.Default,
            customCourseColors = decodeCustomCourseColors(this[KEY_SCHEDULE_CUSTOM_COURSE_COLORS]),
        )
    }

    private fun Preferences.toScheduleBackground(): ScheduleBackgroundPreferences {
        return ScheduleBackgroundPreferences(
            type = this[KEY_SCHEDULE_BACKGROUND_TYPE]
                ?.let { runCatching { ScheduleBackgroundType.valueOf(it) }.getOrNull() }
                ?: ScheduleBackgroundPreferences.DEFAULT_BACKGROUND_TYPE,
            colorArgb = ScheduleBackgroundPreferences.coerceArgb(
                this[KEY_SCHEDULE_BACKGROUND_COLOR_ARGB]
                    ?: ScheduleBackgroundPreferences.DEFAULT_BACKGROUND_COLOR_ARGB,
            ),
            imageUri = this[KEY_SCHEDULE_BACKGROUND_IMAGE_URI]?.takeIf(String::isNotBlank),
            imageTransparencyPercent = ScheduleBackgroundPreferences.coerceImageTransparencyPercent(
                this[KEY_SCHEDULE_BACKGROUND_IMAGE_TRANSPARENCY_PERCENT]
                    ?: ScheduleBackgroundPreferences.DEFAULT_IMAGE_TRANSPARENCY_PERCENT,
            ),
        )
    }

    private fun Preferences.toScheduleDisplay(): ScheduleDisplayPreferences {
        return ScheduleDisplayPreferences(
            todayOverviewEnabled = this[KEY_TODAY_OVERVIEW_ENABLED] ?: true,
            nodeColumnTimeEnabled = this[KEY_SCHEDULE_DISPLAY_NODE_COLUMN_TIME_ENABLED] ?: true,
            saturdayVisible = this[KEY_SCHEDULE_DISPLAY_SATURDAY_VISIBLE] ?: true,
            weekendVisible = this[KEY_SCHEDULE_DISPLAY_WEEKEND_VISIBLE] ?: true,
            rowFitMode = this[KEY_SCHEDULE_DISPLAY_ROW_FIT_MODE]
                ?.let { name -> runCatching { ScheduleRowFitMode.valueOf(name) }.getOrNull() }
                ?: ScheduleRowFitMode.Fit,
            autoScrollWhenCrowded = this[KEY_SCHEDULE_DISPLAY_AUTO_SCROLL_WHEN_CROWDED] ?: false,
            weekStartDay = this[KEY_SCHEDULE_DISPLAY_WEEK_START_DAY]
                ?.let { raw -> runCatching { WeekStartDay.valueOf(raw) }.getOrNull() }
                ?: WeekStartDay.Monday,
            courseDragEnabled = this[KEY_SCHEDULE_DISPLAY_COURSE_DRAG_ENABLED] ?: false,
            courseSessionCountIncludeHolidays = this[KEY_COURSE_SESSION_COUNT_INCLUDE_HOLIDAYS] ?: true,
            pinchZoomEnabled = this[KEY_SCHEDULE_DISPLAY_PINCH_ZOOM_ENABLED] ?: false,
            locationVisible = this[KEY_SCHEDULE_DISPLAY_LOCATION_VISIBLE] ?: true,
            locationAtPrefix = this[KEY_SCHEDULE_DISPLAY_LOCATION_AT_PREFIX] ?: true,
            teacherVisible = this[KEY_SCHEDULE_DISPLAY_TEACHER_VISIBLE] ?: true,
            totalScheduleDisplayEnabled = this[KEY_SCHEDULE_DISPLAY_TOTAL_SCHEDULE_DISPLAY_ENABLED] ?: true,
            timelineIndicatorEnabled = this[KEY_SCHEDULE_DISPLAY_TIMELINE_INDICATOR_ENABLED] ?: false,
            gridDashedLinesEnabled = this[KEY_SCHEDULE_DISPLAY_GRID_DASHED_LINES_ENABLED] ?: false,
            timeColumnWidthDp = (this[KEY_SCHEDULE_DISPLAY_TIME_COLUMN_WIDTH_DP] ?: 0)
                .let { if (it <= 0) 0 else it.coerceIn(MIN_TIME_COLUMN_WIDTH_DP, MAX_TIME_COLUMN_WIDTH_DP) },
            dayViewEventsEnabled = this[KEY_SCHEDULE_DISPLAY_DAY_EVENTS] ?: true,
            inactiveCourseDisplayMode = this[KEY_SCHEDULE_DISPLAY_INACTIVE_COURSE_MODE]
                ?.let { raw -> runCatching { InactiveCourseDisplayMode.valueOf(raw) }.getOrNull() }
                ?: InactiveCourseDisplayMode.Dimmed,
            periodBreakDividersEnabled = this[KEY_SCHEDULE_DISPLAY_PERIOD_BREAK_DIVIDERS_ENABLED] ?: false,
            courseEndWarningMode = this[KEY_SCHEDULE_DISPLAY_COURSE_END_WARNING_MODE]
                ?.let { runCatching { com.x500x.cursimple.core.kernel.model.CourseEndWarningMode.valueOf(it) }.getOrNull() }
                ?: if (this[KEY_SCHEDULE_DISPLAY_COURSE_END_WARNING_ENABLED] == true) {
                    com.x500x.cursimple.core.kernel.model.CourseEndWarningMode.FinalWeek
                } else {
                    com.x500x.cursimple.core.kernel.model.CourseEndWarningMode.Off
                },
        )
    }

    private fun Preferences.toClassNoticePreferences(): ClassNoticePreferences =
        ClassNoticePreferences(
            enabled = this[KEY_CLASS_NOTICE_ENABLED] ?: true,
            advanceMinutes = ClassNoticePreferences.coerceAdvanceMinutes(
                this[KEY_CLASS_NOTICE_ADVANCE_MINUTES] ?: ClassNoticePreferences.DEFAULT_ADVANCE_MINUTES,
            ),
            headsUpEnabled = this[KEY_CLASS_NOTICE_HEADS_UP] ?: true,
            vibrationEnabled = this[KEY_CLASS_NOTICE_VIBRATION] ?: false,
            lockScreenEnabled = this[KEY_CLASS_NOTICE_LOCK_SCREEN] ?: true,
            focusNotificationEnabled = this[KEY_CLASS_NOTICE_FOCUS] ?: true,
            skin = this[KEY_CLASS_NOTICE_SKIN]
                ?.let { runCatching { ClassNoticeSkin.valueOf(it) }.getOrNull() }
                ?: ClassNoticeSkin.System,
            animation = this[KEY_CLASS_NOTICE_ANIMATION]
                ?.let { runCatching { ClassNoticeAnimation.valueOf(it) }.getOrNull() }
                ?: ClassNoticeAnimation.Slide,
            blurEnabled = this[KEY_CLASS_NOTICE_BLUR] ?: true,
            blurStrength = ClassNoticePreferences.coerceBlurStrength(
                this[KEY_CLASS_NOTICE_BLUR_STRENGTH] ?: ClassNoticePreferences.DEFAULT_BLUR_STRENGTH,
            ),
            bannerDurationSeconds = ClassNoticePreferences.coerceBannerDurationSeconds(
                this[KEY_CLASS_NOTICE_BANNER_DURATION] ?: ClassNoticePreferences.DEFAULT_BANNER_DURATION_SECONDS,
            ),
            eveningBriefingEnabled = this[KEY_CLASS_NOTICE_EVENING_BRIEFING_ENABLED] ?: false,
            eveningBriefingHour = this[KEY_CLASS_NOTICE_EVENING_BRIEFING_HOUR] ?: 21,
            eveningBriefingMinute = this[KEY_CLASS_NOTICE_EVENING_BRIEFING_MINUTE] ?: 30,
            transitReminderEnabled = this[KEY_CLASS_NOTICE_TRANSIT_REMINDER_ENABLED] ?: false,
            examAlertEnabled = this[KEY_CLASS_NOTICE_EXAM_ALERT_ENABLED] ?: false,
            examAlertAdvanceMinutes = this[KEY_CLASS_NOTICE_EXAM_ALERT_ADVANCE_MINUTES] ?: 45,
        )

    private fun Preferences.toEventReminderPreferences(): EventReminderPreferences =
        EventReminderPreferences(
            enabled = this[KEY_EVENT_REMINDER_ENABLED] ?: true,
            advanceMinutes = EventReminderPreferences.coerceAdvanceMinutes(
                this[KEY_EVENT_REMINDER_ADVANCE_MINUTES] ?: EventReminderPreferences.DEFAULT_EVENT_REMINDER_ADVANCE_MINUTES,
            ),
        )

    private fun Preferences.toScheduleBannerPreferences(): ScheduleBannerPreferences =
        defaultScheduleBanner.copy(
            enabled = this[KEY_SCHEDULE_BANNER_ENABLED] ?: defaultScheduleBanner.enabled,
            upcomingClassEnabled = this[KEY_SCHEDULE_BANNER_UPCOMING_CLASS_ENABLED] ?: defaultScheduleBanner.upcomingClassEnabled,
            upcomingClassMinutes = ScheduleBannerPreferences.coerceUpcomingMinutes(
                this[KEY_SCHEDULE_BANNER_UPCOMING_CLASS_MINUTES] ?: defaultScheduleBanner.upcomingClassMinutes,
            ),
            festivalsEnabled = this[KEY_SCHEDULE_BANNER_FESTIVALS_ENABLED] ?: defaultScheduleBanner.festivalsEnabled,
            solarTermsEnabled = this[KEY_SCHEDULE_BANNER_SOLAR_TERMS_ENABLED] ?: defaultScheduleBanner.solarTermsEnabled,
            dailyTipsEnabled = this[KEY_SCHEDULE_BANNER_DAILY_TIPS_ENABLED] ?: defaultScheduleBanner.dailyTipsEnabled,
        )

    private fun Preferences.toDismissedScheduleBanners(): DismissedScheduleBanners =
        DismissedScheduleBanners(
            date = this[KEY_SCHEDULE_BANNER_DISMISSED_DATE].orEmpty(),
            ids = this[KEY_SCHEDULE_BANNER_DISMISSED_IDS].orEmpty(),
        )

    private fun Preferences.toAutoSilencePreferences(): AutoSilencePreferences = AutoSilencePreferences(
        enabled = this[KEY_AUTO_SILENCE_ENABLED] ?: false,
        mode = this[KEY_AUTO_SILENCE_MODE]
            ?.let { runCatching { AutoSilenceMode.valueOf(it) }.getOrNull() }
            ?: AutoSilenceMode.Vibrate,
    )

    private fun Preferences.toAutoSilenceSession(): AutoSilenceSession = AutoSilenceSession(
        active = this[KEY_AUTO_SILENCE_SESSION_ACTIVE] ?: false,
        mode = this[KEY_AUTO_SILENCE_SESSION_MODE]
            ?.let { runCatching { AutoSilenceMode.valueOf(it) }.getOrNull() }
            ?: AutoSilenceMode.Vibrate,
        previousRingerMode = this[KEY_AUTO_SILENCE_SESSION_PREVIOUS_RINGER_MODE]
            ?: RingerModeValues.UNKNOWN,
        previousInterruptionFilter = this[KEY_AUTO_SILENCE_SESSION_PREVIOUS_INTERRUPTION_FILTER]
            ?: InterruptionFilterValues.UNKNOWN,
        appliedRingerMode = this[KEY_AUTO_SILENCE_SESSION_APPLIED_RINGER_MODE]
            ?: RingerModeValues.UNKNOWN,
        appliedInterruptionFilter = this[KEY_AUTO_SILENCE_SESSION_APPLIED_INTERRUPTION_FILTER]
            ?: InterruptionFilterValues.UNKNOWN,
        startedAtMillis = this[KEY_AUTO_SILENCE_SESSION_STARTED_AT_MILLIS] ?: 0L,
        plannedEndAtMillis = this[KEY_AUTO_SILENCE_SESSION_PLANNED_END_AT_MILLIS] ?: 0L,
        suppressedUntilMillis = this[KEY_AUTO_SILENCE_SESSION_SUPPRESSED_UNTIL_MILLIS] ?: 0L,
    )

    private fun releasePersistedReadPermission(uriString: String?) {
        if (uriString.isNullOrBlank()) return
        runCatching {
            appContext.contentResolver.releasePersistableUriPermission(
                Uri.parse(uriString),
                Intent.FLAG_GRANT_READ_URI_PERMISSION,
            )
        }
    }

    private fun notifyPrivateFilesProviderRootsChanged() {
        val authority = "${appContext.packageName}.privatefiles.documents"
        appContext.contentResolver.notifyChange(
            DocumentsContract.buildRootsUri(authority),
            null,
        )
    }

    private fun mirrorPrivateFilesProviderEnabled(enabled: Boolean) {
        appContext.getSharedPreferences(PRIVATE_FILES_PROVIDER_PREFS, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_PRIVATE_FILES_PROVIDER_ENABLED.name, enabled)
            .apply()
    }

    internal companion object {
        val KEY_THEME_MODE = stringPreferencesKey("theme_mode")
        val KEY_THEME_ACCENT = stringPreferencesKey("theme_accent")
        val KEY_THEME_CUSTOM_COLOR = intPreferencesKey("theme_custom_color")
        val KEY_APP_LANGUAGE = stringPreferencesKey("app_language")
        val KEY_TERM_START_EPOCH_DAY = longPreferencesKey("term_start_epoch_day")
        val KEY_TERM_START_USER_DECIDED = booleanPreferencesKey("term_start_user_decided")
        val KEY_ADVANCED_TOOLS = booleanPreferencesKey("advanced_tools")
        val KEY_SCHEDULE_COURSE_TEXT_SIZE_SP = intPreferencesKey("schedule_course_text_size_sp")
        val KEY_SCHEDULE_COURSE_TEXT_COLOR_ARGB = longPreferencesKey("schedule_course_text_color_argb")
        val KEY_SCHEDULE_EXAM_TEXT_SIZE_SP = intPreferencesKey("schedule_exam_text_size_sp")
        val KEY_SCHEDULE_EXAM_TEXT_COLOR_ARGB = longPreferencesKey("schedule_exam_text_color_argb")
        val KEY_SCHEDULE_HEADER_TEXT_SIZE_SP = intPreferencesKey("schedule_header_text_size_sp")
        val KEY_SCHEDULE_HEADER_TEXT_COLOR_ARGB = longPreferencesKey("schedule_header_text_color_argb")
        val KEY_SCHEDULE_TODAY_HEADER_BACKGROUND_COLOR_ARGB =
            longPreferencesKey("schedule_today_header_background_color_argb")
        val KEY_SCHEDULE_TEXT_HORIZONTAL_CENTER = booleanPreferencesKey("schedule_text_horizontal_center")
        val KEY_SCHEDULE_TEXT_VERTICAL_CENTER = booleanPreferencesKey("schedule_text_vertical_center")
        val KEY_SCHEDULE_AUTO_SHRINK_LONG_TITLES =
            booleanPreferencesKey("schedule_auto_shrink_long_titles")
        val KEY_SCHEDULE_TRUNCATION_ELLIPSIS =
            booleanPreferencesKey("schedule_truncation_ellipsis")
        val KEY_CLASS_NOTICE_ENABLED = booleanPreferencesKey("class_notice_enabled")
        val KEY_CLASS_NOTICE_ADVANCE_MINUTES = intPreferencesKey("class_notice_advance_minutes")
        val KEY_CLASS_NOTICE_HEADS_UP = booleanPreferencesKey("class_notice_heads_up")
        val KEY_CLASS_NOTICE_VIBRATION = booleanPreferencesKey("class_notice_vibration")
        val KEY_CLASS_NOTICE_LOCK_SCREEN = booleanPreferencesKey("class_notice_lock_screen")
        val KEY_CLASS_NOTICE_FOCUS = booleanPreferencesKey("class_notice_focus_v2")
        val KEY_CLASS_NOTICE_SKIN = stringPreferencesKey("class_notice_skin")
        val KEY_CLASS_NOTICE_ANIMATION = stringPreferencesKey("class_notice_animation")
        val KEY_CLASS_NOTICE_BLUR = booleanPreferencesKey("class_notice_blur")
        val KEY_CLASS_NOTICE_BLUR_STRENGTH = intPreferencesKey("class_notice_blur_strength")
        val KEY_CLASS_NOTICE_BANNER_DURATION = intPreferencesKey("class_notice_banner_duration_seconds")
        val KEY_ALARM_PRE_NOTICE_ENABLED = booleanPreferencesKey("alarm_pre_notice_enabled")
        val KEY_ALARM_PRE_NOTICE_MINUTES = intPreferencesKey("alarm_pre_notice_minutes")
        val KEY_SCHEDULE_TEXT_FULL_CENTER = booleanPreferencesKey("schedule_text_full_center")
        val KEY_SCHEDULE_COURSE_CORNER_RADIUS_DP = intPreferencesKey("schedule_course_corner_radius_dp")
        val KEY_SCHEDULE_COURSE_CARD_HEIGHT_DP = intPreferencesKey("schedule_course_card_height_dp")
        val KEY_SCHEDULE_OPACITY_PERCENT = intPreferencesKey("schedule_opacity_percent")
        val KEY_SCHEDULE_INACTIVE_COURSE_OPACITY_PERCENT = intPreferencesKey("schedule_inactive_course_opacity_percent")
        val KEY_SCHEDULE_GRID_BORDER_COLOR_ARGB = longPreferencesKey("schedule_grid_border_color_argb")
        val KEY_SCHEDULE_GRID_BORDER_OPACITY_PERCENT = intPreferencesKey("schedule_grid_border_opacity_percent")
        val KEY_SCHEDULE_GRID_BORDER_WIDTH_DP = floatPreferencesKey("schedule_grid_border_width_dp")
        val KEY_SCHEDULE_GRID_BORDER_DASHED = booleanPreferencesKey("schedule_grid_border_dashed")
        val KEY_SCHEDULE_COURSE_PALETTE_STYLE = stringPreferencesKey("schedule_course_palette_style")
        val KEY_SCHEDULE_CUSTOM_COURSE_COLORS = stringPreferencesKey("schedule_custom_course_colors")
        val KEY_SCHEDULE_BACKGROUND_TYPE = stringPreferencesKey("schedule_background_type")
        val KEY_SCHEDULE_BACKGROUND_COLOR_ARGB = longPreferencesKey("schedule_background_color_argb")
        val KEY_SCHEDULE_BACKGROUND_IMAGE_URI = stringPreferencesKey("schedule_background_image_uri")
        val KEY_SCHEDULE_BACKGROUND_IMAGE_TRANSPARENCY_PERCENT =
            intPreferencesKey("schedule_background_image_transparency_percent")
        val KEY_SCHEDULE_CUSTOM_COLORS_ADAPT_TO_THEME =
            booleanPreferencesKey("schedule_custom_colors_adapt_to_theme")
        val KEY_SCHEDULE_DISPLAY_NODE_COLUMN_TIME_ENABLED = booleanPreferencesKey("schedule_display_node_column_time_enabled")
        val KEY_TODAY_OVERVIEW_ENABLED = booleanPreferencesKey("schedule_today_overview_enabled")
        val KEY_SCHEDULE_DISPLAY_SATURDAY_VISIBLE = booleanPreferencesKey("schedule_display_saturday_visible")
        val KEY_SCHEDULE_DISPLAY_WEEKEND_VISIBLE = booleanPreferencesKey("schedule_display_weekend_visible")
        val KEY_SCHEDULE_DISPLAY_ROW_FIT_MODE = stringPreferencesKey("schedule_display_row_fit_mode")
        val KEY_SCHEDULE_DISPLAY_AUTO_SCROLL_WHEN_CROWDED =
            booleanPreferencesKey("schedule_display_auto_scroll_when_crowded")
        val KEY_SCHEDULE_DISPLAY_WEEK_START_DAY = stringPreferencesKey("schedule_display_week_start_day")
        val KEY_SCHEDULE_DISPLAY_COURSE_DRAG_ENABLED =
            booleanPreferencesKey("schedule_display_course_drag_enabled")
        val KEY_COURSE_SESSION_COUNT_INCLUDE_HOLIDAYS =
            booleanPreferencesKey("schedule_course_session_count_include_holidays")
        val KEY_PLUGIN_TIMETABLE_ROWS = stringPreferencesKey("plugin_timetable_row_visibility")
        val KEY_SCHEDULE_DISPLAY_PINCH_ZOOM_ENABLED =
            booleanPreferencesKey("schedule_display_pinch_zoom_enabled")
        val KEY_SCHEDULE_DISPLAY_LOCATION_VISIBLE = booleanPreferencesKey("schedule_display_location_visible")
        val KEY_SCHEDULE_DISPLAY_DAY_EVENTS = booleanPreferencesKey("schedule_display_day_events")
        val KEY_SCHEDULE_DISPLAY_LOCATION_AT_PREFIX = booleanPreferencesKey("schedule_display_location_at_prefix")
        val KEY_SCHEDULE_DISPLAY_LOCATION_PREFIX_AT_ENABLED =
            booleanPreferencesKey("schedule_display_location_prefix_at_enabled")
        val KEY_SCHEDULE_DISPLAY_TEACHER_VISIBLE = booleanPreferencesKey("schedule_display_teacher_visible")
        val KEY_SCHEDULE_DISPLAY_TOTAL_SCHEDULE_DISPLAY_ENABLED =
            booleanPreferencesKey("schedule_display_total_schedule_display_enabled")
        val KEY_ENABLED_PLUGIN_IDS = stringSetPreferencesKey("enabled_plugin_ids")
        val KEY_PLUGINS_SEEDED = booleanPreferencesKey("plugins_seeded")
        val KEY_TEMPORARY_SCHEDULE_OVERRIDES_JSON = stringPreferencesKey("temporary_schedule_overrides_json")
        val KEY_HOLIDAY_CALENDAR_BUILT_IN_ENABLED = booleanPreferencesKey("holiday_calendar_built_in_enabled")
        val KEY_HOLIDAY_CALENDAR_ENTRIES_JSON = stringPreferencesKey("holiday_calendar_entries_json")
        val KEY_HOLIDAY_CALENDAR_SYNCED_JSON = stringPreferencesKey("holiday_calendar_synced_json")
        val KEY_SKIP_REMINDERS_ON_HOLIDAY = booleanPreferencesKey("skip_reminders_on_holiday")
        val KEY_ALARM_KEEP_ALIVE = booleanPreferencesKey("silent_guard_enabled")
        val KEY_NOTIFICATION_PERMISSION_ASKED = booleanPreferencesKey("notification_permission_startup_asked")
        val KEY_ISLAND_PROMPT_SHOWN = booleanPreferencesKey("island_startup_prompt_shown")
        val KEY_VENDOR_PERMISSION_ACKS = stringSetPreferencesKey("vendor_permission_acks")
        val KEY_WIDGET_PIN_UNSUPPORTED = booleanPreferencesKey("widget_pin_unsupported_on_device")
        val KEY_REMINDER_MUTED_DATES = stringSetPreferencesKey("reminder_muted_dates")
        val KEY_DEBUG_FORCED_DATE_EPOCH_DAY = longPreferencesKey("debug_forced_date_epoch_day")
        val KEY_DEBUG_FORCED_DATETIME = stringPreferencesKey("debug_forced_datetime")
        val KEY_DISCLAIMER_ACCEPTED = booleanPreferencesKey("disclaimer_accepted")
        val KEY_FIRST_RUN_PERMISSIONS_REVIEWED = booleanPreferencesKey("first_run_permissions_reviewed")
        val KEY_FIRST_RUN_GUIDE_COMPLETED = booleanPreferencesKey("first_run_guide_completed")
        val KEY_ALARM_BACKEND = stringPreferencesKey("alarm_backend")
        val KEY_ALARM_RINGTONE_URI = stringPreferencesKey("alarm_ringtone_uri")
        val KEY_ALARM_ALERT_MODE = stringPreferencesKey("alarm_alert_mode")
        val KEY_ALARM_RING_DURATION_SECONDS = intPreferencesKey("alarm_ring_duration_seconds")
        val KEY_ALARM_REPEAT_INTERVAL_SECONDS = intPreferencesKey("alarm_repeat_interval_seconds")
        val KEY_ALARM_REPEAT_COUNT = intPreferencesKey("alarm_repeat_count")
        val KEY_LAST_ALARM_POLL_AT_MILLIS = longPreferencesKey("last_alarm_poll_at_millis")
        val KEY_AUTO_SILENCE_ENABLED = booleanPreferencesKey("auto_silence_enabled")
        val KEY_AUTO_SILENCE_MODE = stringPreferencesKey("auto_silence_mode")
        val KEY_AUTO_SILENCE_SESSION_ACTIVE = booleanPreferencesKey("auto_silence_session_active")
        val KEY_AUTO_SILENCE_SESSION_MODE = stringPreferencesKey("auto_silence_session_mode")
        val KEY_AUTO_SILENCE_SESSION_PREVIOUS_RINGER_MODE =
            intPreferencesKey("auto_silence_session_previous_ringer_mode")
        val KEY_AUTO_SILENCE_SESSION_PREVIOUS_INTERRUPTION_FILTER =
            intPreferencesKey("auto_silence_session_previous_interruption_filter")
        val KEY_AUTO_SILENCE_SESSION_APPLIED_RINGER_MODE =
            intPreferencesKey("auto_silence_session_applied_ringer_mode")
        val KEY_AUTO_SILENCE_SESSION_APPLIED_INTERRUPTION_FILTER =
            intPreferencesKey("auto_silence_session_applied_interruption_filter")
        val KEY_AUTO_SILENCE_SESSION_STARTED_AT_MILLIS =
            longPreferencesKey("auto_silence_session_started_at_millis")
        val KEY_AUTO_SILENCE_SESSION_PLANNED_END_AT_MILLIS =
            longPreferencesKey("auto_silence_session_planned_end_at_millis")
        val KEY_AUTO_SILENCE_SESSION_SUPPRESSED_UNTIL_MILLIS =
            longPreferencesKey("auto_silence_session_suppressed_until_millis")
        val KEY_AUTO_UPDATE_ENABLED = booleanPreferencesKey("auto_update_enabled")
        val KEY_UPDATE_POPUP_ENABLED = booleanPreferencesKey("update_popup_enabled")
        val KEY_PLUGIN_AUTO_UPDATE_CHECK = booleanPreferencesKey("plugin_auto_update_check")
        val KEY_PLUGIN_UPDATE_BADGE = booleanPreferencesKey("plugin_update_badge")
        val KEY_PLUGIN_UPDATE_INTERVAL = intPreferencesKey("plugin_update_interval_hours")
        val KEY_BETA_UPDATES_ENABLED = booleanPreferencesKey("beta_updates_enabled")
        val KEY_LAST_SEEN_VERSION_CODE = intPreferencesKey("last_seen_version_code")
        val KEY_ANNOUNCEMENT_AUTO_PLAY_ENABLED = booleanPreferencesKey("announcement_auto_play_enabled")
        val KEY_APP_TIME_ZONE_ID = stringPreferencesKey("app_time_zone_id")
        val KEY_IGNORED_UPDATE_VERSION_CODE = intPreferencesKey("ignored_update_version_code")
        val KEY_UPDATE_NOTICE_VERSION_CODE = intPreferencesKey("update_notice_version_code")
        val KEY_UPDATE_NOTICE_VERSION_NAME = stringPreferencesKey("update_notice_version_name")
        val KEY_MUTED_UPDATE_VERSION_CODE = intPreferencesKey("muted_update_version_code")

        /** Check the channel in the same transaction that saves or clears the badge. */
        internal fun MutablePreferences.writeUpdateNotice(
            versionCode: Int?,
            versionName: String = "",
            expectedBetaChannel: Boolean? = null,
        ) {
            if (expectedBetaChannel != null && expectedBetaChannel != (this[KEY_BETA_UPDATES_ENABLED] ?: false)) return
            if (versionCode == null) {
                remove(KEY_UPDATE_NOTICE_VERSION_CODE)
                remove(KEY_UPDATE_NOTICE_VERSION_NAME)
            } else {
                this[KEY_UPDATE_NOTICE_VERSION_CODE] = versionCode
                this[KEY_UPDATE_NOTICE_VERSION_NAME] = versionName
            }
        }

        val KEY_PLUGIN_REGISTRY_REPO = stringPreferencesKey("plugin_registry_repo")
        val KEY_PLUGIN_SOURCES = stringPreferencesKey("plugin_sources")
        val KEY_COMPONENT_SOURCES = stringPreferencesKey("component_sources")
        val KEY_DRAWER_LAYOUT = stringPreferencesKey("drawer_layout")
        val KEY_APP_LAYOUT = stringPreferencesKey("app_layout")
        val KEY_BOTTOM_BAR_SIZE = stringPreferencesKey("bottom_bar_size")
        val LEGACY_KEY_PLUGIN_MARKET_INDEX_URL = stringPreferencesKey("plugin_market_index_url")
        val KEY_PLUGIN_MARKET_CACHE_JSON = stringPreferencesKey("plugin_market_cache_json")
        val KEY_PLUGIN_MARKET_CACHED_AT_MILLIS = longPreferencesKey("plugin_market_cached_at_millis")
        val KEY_PLUGIN_MARKET_CACHED_REGISTRY = stringPreferencesKey("plugin_market_cached_registry")
        val KEY_COMPONENT_MARKET_INDEX_URL = stringPreferencesKey("component_market_index_url")
        val KEY_PRIVATE_FILES_PROVIDER_ENABLED = booleanPreferencesKey("private_files_provider_enabled")
        val KEY_WEBDAV_URL = stringPreferencesKey("webdav_url")
        val KEY_WEBDAV_USERNAME = stringPreferencesKey("webdav_username")
        val KEY_AI_IMPORT_API_URL = stringPreferencesKey("ai_import_api_url")
        val KEY_AI_IMPORT_MODEL = stringPreferencesKey("ai_import_model")
        val KEY_AI_IMPORT_TIMEOUT_SECONDS = intPreferencesKey("ai_import_timeout_seconds")
        val KEY_SCHEDULE_DISPLAY_TIMELINE_INDICATOR_ENABLED = booleanPreferencesKey("schedule_display_timeline_indicator_enabled")
        val KEY_SCHEDULE_DISPLAY_GRID_DASHED_LINES_ENABLED = booleanPreferencesKey("schedule_display_grid_dashed_lines_enabled")
        val KEY_SCHEDULE_DISPLAY_TIME_COLUMN_WIDTH_DP = intPreferencesKey("schedule_display_time_column_width_dp")
        val KEY_SCHEDULE_DISPLAY_INACTIVE_COURSE_MODE = stringPreferencesKey("schedule_display_inactive_course_mode")
        val KEY_SCHEDULE_DISPLAY_PERIOD_BREAK_DIVIDERS_ENABLED = booleanPreferencesKey("schedule_display_period_break_dividers_enabled")
        val KEY_SCHEDULE_DISPLAY_COURSE_END_WARNING_ENABLED = booleanPreferencesKey("schedule_display_course_end_warning_enabled")
        val KEY_EVENT_REMINDER_ENABLED = booleanPreferencesKey("event_reminder_enabled")
        val KEY_EVENT_REMINDER_ADVANCE_MINUTES = intPreferencesKey("event_reminder_advance_minutes")
        val KEY_SCHEDULE_BANNER_ENABLED = booleanPreferencesKey("schedule_banner_enabled")
        val KEY_SCHEDULE_BANNER_UPCOMING_CLASS_ENABLED = booleanPreferencesKey("schedule_banner_upcoming_class_enabled")
        val KEY_SCHEDULE_BANNER_UPCOMING_CLASS_MINUTES = intPreferencesKey("schedule_banner_upcoming_class_minutes")
        val KEY_SCHEDULE_BANNER_FESTIVALS_ENABLED = booleanPreferencesKey("schedule_banner_festivals_enabled")
        val KEY_SCHEDULE_BANNER_SOLAR_TERMS_ENABLED = booleanPreferencesKey("schedule_banner_solar_terms_enabled")
        val KEY_SCHEDULE_BANNER_DAILY_TIPS_ENABLED = booleanPreferencesKey("schedule_banner_daily_tips_enabled")
        val KEY_SCHEDULE_BANNER_DISMISSED_DATE = stringPreferencesKey("schedule_banner_dismissed_date")
        val KEY_SCHEDULE_BANNER_DISMISSED_IDS = stringSetPreferencesKey("schedule_banner_dismissed_ids")
        val KEY_SCHEDULE_DISPLAY_COURSE_END_WARNING_MODE = stringPreferencesKey("schedule_display_course_end_warning_mode")
        val KEY_CLASS_NOTICE_EVENING_BRIEFING_ENABLED = booleanPreferencesKey("class_notice_evening_briefing_enabled")
        val KEY_CLASS_NOTICE_EVENING_BRIEFING_HOUR = intPreferencesKey("class_notice_evening_briefing_hour")
        val KEY_CLASS_NOTICE_EVENING_BRIEFING_MINUTE = intPreferencesKey("class_notice_evening_briefing_minute")
        val KEY_CLASS_NOTICE_TRANSIT_REMINDER_ENABLED = booleanPreferencesKey("class_notice_transit_reminder_enabled")
        val KEY_CLASS_NOTICE_EXAM_ALERT_ENABLED = booleanPreferencesKey("class_notice_exam_alert_enabled")
        val KEY_CLASS_NOTICE_EXAM_ALERT_ADVANCE_MINUTES = intPreferencesKey("class_notice_exam_alert_advance_minutes")

        const val MIN_RING_DURATION_SECONDS = 5
        const val MAX_RING_DURATION_SECONDS = 600
        const val MIN_REPEAT_INTERVAL_SECONDS = 5
        const val MAX_REPEAT_INTERVAL_SECONDS = 3600
        const val MIN_REPEAT_COUNT = 1
        const val MAX_REPEAT_COUNT = 10
        const val PRIVATE_FILES_PROVIDER_PREFS = "private_files_provider"

        internal fun MutablePreferences.removeAllSettings() {
            remove(KEY_THEME_MODE)
            remove(KEY_THEME_ACCENT)
            remove(KEY_THEME_CUSTOM_COLOR)
            remove(KEY_APP_LANGUAGE)
            remove(KEY_ADVANCED_TOOLS)
            remove(KEY_DEBUG_FORCED_DATE_EPOCH_DAY)
            remove(KEY_DEBUG_FORCED_DATETIME)
            remove(KEY_ALARM_BACKEND)
            remove(KEY_ALARM_RINGTONE_URI)
            remove(KEY_ALARM_ALERT_MODE)
            remove(KEY_ALARM_RING_DURATION_SECONDS)
            remove(KEY_ALARM_REPEAT_INTERVAL_SECONDS)
            remove(KEY_ALARM_REPEAT_COUNT)
            remove(KEY_LAST_ALARM_POLL_AT_MILLIS)
            remove(KEY_AUTO_SILENCE_ENABLED)
            remove(KEY_AUTO_SILENCE_MODE)
            remove(KEY_CLASS_NOTICE_EVENING_BRIEFING_ENABLED)
            remove(KEY_CLASS_NOTICE_EVENING_BRIEFING_HOUR)
            remove(KEY_CLASS_NOTICE_EVENING_BRIEFING_MINUTE)
            remove(KEY_CLASS_NOTICE_TRANSIT_REMINDER_ENABLED)
            remove(KEY_CLASS_NOTICE_EXAM_ALERT_ENABLED)
            remove(KEY_CLASS_NOTICE_EXAM_ALERT_ADVANCE_MINUTES)
            remove(KEY_AUTO_UPDATE_ENABLED)
            remove(KEY_UPDATE_POPUP_ENABLED)
            remove(KEY_IGNORED_UPDATE_VERSION_CODE)
            remove(KEY_UPDATE_NOTICE_VERSION_CODE)
            remove(KEY_UPDATE_NOTICE_VERSION_NAME)
            remove(KEY_MUTED_UPDATE_VERSION_CODE)
            remove(KEY_PLUGIN_REGISTRY_REPO)
            remove(KEY_PLUGIN_SOURCES)
            remove(KEY_COMPONENT_SOURCES)
            remove(KEY_DRAWER_LAYOUT)
            remove(KEY_APP_LAYOUT)
            remove(KEY_BOTTOM_BAR_SIZE)
            remove(LEGACY_KEY_PLUGIN_MARKET_INDEX_URL)
            remove(KEY_PLUGIN_MARKET_CACHE_JSON)
            remove(KEY_PLUGIN_MARKET_CACHED_AT_MILLIS)
            remove(KEY_PLUGIN_MARKET_CACHED_REGISTRY)
            remove(KEY_COMPONENT_MARKET_INDEX_URL)
            remove(KEY_PRIVATE_FILES_PROVIDER_ENABLED)
            remove(KEY_WEBDAV_URL)
            remove(KEY_WEBDAV_USERNAME)
            webDavPreference.remove(this)
            remove(KEY_AI_IMPORT_API_URL)
            aiKeyPreference.remove(this)
            remove(KEY_AI_IMPORT_MODEL)
            remove(KEY_AI_IMPORT_TIMEOUT_SECONDS)
            remove(KEY_HOLIDAY_CALENDAR_BUILT_IN_ENABLED)
            remove(KEY_SCHEDULE_BANNER_ENABLED)
            remove(KEY_SCHEDULE_BANNER_UPCOMING_CLASS_ENABLED)
            remove(KEY_SCHEDULE_BANNER_UPCOMING_CLASS_MINUTES)
            remove(KEY_SCHEDULE_BANNER_FESTIVALS_ENABLED)
            remove(KEY_SCHEDULE_BANNER_SOLAR_TERMS_ENABLED)
            remove(KEY_SCHEDULE_BANNER_DAILY_TIPS_ENABLED)
            remove(KEY_SCHEDULE_BANNER_DISMISSED_DATE)
            remove(KEY_SCHEDULE_BANNER_DISMISSED_IDS)
            removeScheduleAppearanceAndDisplay()
        }

        internal fun MutablePreferences.removeScheduleAppearanceAndDisplay() {
            remove(KEY_SCHEDULE_COURSE_TEXT_SIZE_SP)
            remove(KEY_SCHEDULE_COURSE_TEXT_COLOR_ARGB)
            remove(KEY_SCHEDULE_EXAM_TEXT_SIZE_SP)
            remove(KEY_SCHEDULE_EXAM_TEXT_COLOR_ARGB)
            remove(KEY_SCHEDULE_HEADER_TEXT_SIZE_SP)
            remove(KEY_SCHEDULE_HEADER_TEXT_COLOR_ARGB)
            remove(KEY_SCHEDULE_TODAY_HEADER_BACKGROUND_COLOR_ARGB)
            remove(KEY_SCHEDULE_TEXT_HORIZONTAL_CENTER)
            remove(KEY_SCHEDULE_TEXT_VERTICAL_CENTER)
            remove(KEY_SCHEDULE_AUTO_SHRINK_LONG_TITLES)
            remove(KEY_SCHEDULE_TRUNCATION_ELLIPSIS)
            remove(KEY_SCHEDULE_TEXT_FULL_CENTER)
            remove(KEY_SCHEDULE_COURSE_CORNER_RADIUS_DP)
            remove(KEY_SCHEDULE_COURSE_CARD_HEIGHT_DP)
            remove(KEY_SCHEDULE_OPACITY_PERCENT)
            remove(KEY_SCHEDULE_INACTIVE_COURSE_OPACITY_PERCENT)
            remove(KEY_SCHEDULE_GRID_BORDER_COLOR_ARGB)
            remove(KEY_SCHEDULE_GRID_BORDER_OPACITY_PERCENT)
            remove(KEY_SCHEDULE_GRID_BORDER_WIDTH_DP)
            remove(KEY_SCHEDULE_GRID_BORDER_DASHED)
            remove(KEY_SCHEDULE_COURSE_PALETTE_STYLE)
            remove(KEY_SCHEDULE_CUSTOM_COURSE_COLORS)
            remove(KEY_SCHEDULE_BACKGROUND_TYPE)
            remove(KEY_SCHEDULE_BACKGROUND_COLOR_ARGB)
            remove(KEY_SCHEDULE_BACKGROUND_IMAGE_URI)
            remove(KEY_SCHEDULE_BACKGROUND_IMAGE_TRANSPARENCY_PERCENT)
            remove(KEY_SCHEDULE_CUSTOM_COLORS_ADAPT_TO_THEME)
            remove(KEY_SCHEDULE_DISPLAY_NODE_COLUMN_TIME_ENABLED)
            remove(KEY_TODAY_OVERVIEW_ENABLED)
            remove(KEY_SCHEDULE_DISPLAY_SATURDAY_VISIBLE)
            remove(KEY_SCHEDULE_DISPLAY_WEEKEND_VISIBLE)
            remove(KEY_SCHEDULE_DISPLAY_ROW_FIT_MODE)
            remove(KEY_SCHEDULE_DISPLAY_WEEK_START_DAY)
            remove(KEY_SCHEDULE_DISPLAY_COURSE_DRAG_ENABLED)
            remove(KEY_COURSE_SESSION_COUNT_INCLUDE_HOLIDAYS)
            remove(KEY_PLUGIN_TIMETABLE_ROWS)
            remove(KEY_SCHEDULE_DISPLAY_PINCH_ZOOM_ENABLED)
            remove(KEY_SCHEDULE_DISPLAY_LOCATION_VISIBLE)
            remove(KEY_SCHEDULE_DISPLAY_LOCATION_AT_PREFIX)
            remove(KEY_SCHEDULE_DISPLAY_LOCATION_PREFIX_AT_ENABLED)
            remove(KEY_SCHEDULE_DISPLAY_TEACHER_VISIBLE)
            remove(KEY_SCHEDULE_DISPLAY_TOTAL_SCHEDULE_DISPLAY_ENABLED)
            remove(KEY_SCHEDULE_DISPLAY_TIMELINE_INDICATOR_ENABLED)
            remove(KEY_SCHEDULE_DISPLAY_GRID_DASHED_LINES_ENABLED)
            remove(KEY_SCHEDULE_DISPLAY_TIME_COLUMN_WIDTH_DP)
            remove(KEY_SCHEDULE_DISPLAY_INACTIVE_COURSE_MODE)
            remove(KEY_SCHEDULE_DISPLAY_PERIOD_BREAK_DIVIDERS_ENABLED)
        }

        internal fun MutablePreferences.updateCustomCourseColor(courseKey: String, colorArgb: Long?) {
            val current = decodeCustomCourseColors(this[KEY_SCHEDULE_CUSTOM_COURSE_COLORS]).toMutableMap()
            if (colorArgb != null) {
                current[courseKey] = colorArgb
            } else {
                current.remove(courseKey)
            }
            this[KEY_SCHEDULE_CUSTOM_COURSE_COLORS] = encodeCustomCourseColors(current)
        }

        internal fun encodeCustomCourseColors(map: Map<String, Long>): String =
            Json.encodeToString(map)

        internal fun decodeCustomCourseColors(str: String?): Map<String, Long> {
            if (str.isNullOrBlank()) return emptyMap()
            if (str.trimStart().startsWith('{')) {
                customCourseColorsDecoder.decodeOrNull(str)?.let { return it }
            }
            // Keep reading legacy id=argb entries; the next edit writes the whole map as JSON.
            return str.split(";").mapNotNull { entry ->
                val parts = entry.split("=")
                if (parts.size == 2) {
                    val key = parts[0]
                    val value = parts[1].toLongOrNull()
                    if (value != null) key to value else null
                } else null
            }.toMap()
        }
    }
}
