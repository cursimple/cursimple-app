package com.x500x.cursimple.core.data.widget

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.x500x.cursimple.core.data.AppBackupStores
import com.x500x.cursimple.core.data.SnapshotDecoder
import com.x500x.cursimple.core.data.storeJson
import com.x500x.cursimple.core.data.PreferencesStoreSnapshot
import com.x500x.cursimple.core.data.exportSnapshot
import com.x500x.cursimple.core.data.restoreSnapshot
import com.x500x.cursimple.core.data.BackgroundImageOwner
import com.x500x.cursimple.core.data.ThemeAccent
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.MutablePreferences
import com.x500x.cursimple.core.kernel.model.ClassSlotTime
import com.x500x.cursimple.core.kernel.model.DEFAULT_TIMING_PROFILE_ID
import com.x500x.cursimple.core.kernel.model.DEFAULT_TIMING_PROFILE_NAME_KEY
import com.x500x.cursimple.core.kernel.model.TermTimingProfile
import com.x500x.cursimple.core.kernel.model.TimingProfileEntry
import com.x500x.cursimple.core.kernel.model.TimingProfileLibrary
import com.x500x.cursimple.core.kernel.model.activating
import com.x500x.cursimple.core.kernel.model.active
import com.x500x.cursimple.core.kernel.model.duplicating
import com.x500x.cursimple.core.kernel.model.legacyTimingProfileLibrary
import com.x500x.cursimple.core.kernel.model.removing
import com.x500x.cursimple.core.kernel.model.renaming
import com.x500x.cursimple.core.kernel.model.resolveWith
import com.x500x.cursimple.core.kernel.model.updatingActive
import com.x500x.cursimple.core.kernel.model.upserting
import com.x500x.cursimple.core.kernel.model.withImportedProfile
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

private val Context.widgetPreferencesStore by preferencesDataStore(name = "widget_preferences")

class DataStoreWidgetPreferencesRepository(
    context: Context,
    private val json: Json = storeJson,
) : WidgetPreferencesRepository {
    private val appContext = context.applicationContext
    private val store = appContext.widgetPreferencesStore
    private val libraries = SnapshotDecoder(json, TimingProfileLibrary.serializer())
    private val legacyProfiles = SnapshotDecoder(json, TermTimingProfile.serializer())

    override val widgetDayOffsetFlow: Flow<Int> = store.data.map { preferences ->
        (preferences[KEY_WIDGET_DAY_OFFSET] ?: 0).coerceIn(MIN_OFFSET, MAX_OFFSET)
    }

    override val timingProfileFlow: Flow<TermTimingProfile?> = store.data.map { preferences ->
        preferences.timingProfileLibrary().active?.resolveWith(preferences.termStartDate())
    }.distinctUntilChanged()

    override val timingProfileLibraryFlow: Flow<TimingProfileLibrary> = store.data.map { preferences ->
        preferences.timingProfileLibrary()
    }.distinctUntilChanged()

    override val timingProfileManuallyEditedFlow: Flow<Boolean> = timingProfileLibraryFlow
        .map { it.active?.manuallyEdited ?: false }.distinctUntilChanged()

    override val themePreferencesFlow: Flow<WidgetThemePreferences> = store.data.map { preferences ->
        WidgetThemePreferences(
            themeAccent = preferences[KEY_WIDGET_THEME_ACCENT]
                ?.let { runCatching { ThemeAccent.valueOf(it) }.getOrNull() }
                ?: ThemeAccent.Green,
            followsAppThemeAccent = preferences[KEY_WIDGET_THEME_ACCENT] == null,
            customColorArgb = preferences[KEY_WIDGET_THEME_CUSTOM_COLOR]
                ?.let(com.x500x.cursimple.core.data.theme.AccentColors::opaque)
                ?: com.x500x.cursimple.core.data.theme.AccentColors.DEFAULT_CUSTOM_ARGB,
            backgroundMode = preferences[KEY_WIDGET_BACKGROUND_MODE]
                ?.let { runCatching { WidgetBackgroundMode.valueOf(it) }.getOrNull() }
                ?: WidgetBackgroundMode.Theme,
            backgroundImageUri = preferences[KEY_WIDGET_BACKGROUND_IMAGE_URI]?.takeIf(String::isNotBlank),
            openAppOnDoubleClickEnabled = preferences[KEY_WIDGET_OPEN_APP_ON_DOUBLE_CLICK] ?: true,
            openTodayWidgetInDayView = preferences[KEY_OPEN_TODAY_WIDGET_IN_DAY_VIEW] ?: false,
            backgroundImageTransparencyPercent = WidgetThemePreferences
                .coerceBackgroundImageTransparencyPercent(
                    preferences[KEY_WIDGET_BACKGROUND_IMAGE_TRANSPARENCY_PERCENT]
                        ?: WidgetThemePreferences.DEFAULT_BACKGROUND_IMAGE_TRANSPARENCY_PERCENT,
                ),
            showEvents = preferences[KEY_WIDGET_SHOW_EVENTS] ?: true,
            backgroundOpacityPercent = WidgetThemePreferences
                .coerceBackgroundOpacityPercent(
                    preferences[KEY_WIDGET_BACKGROUND_OPACITY_PERCENT] ?: 100,
                ),
            frostedGlassEnabled = preferences[KEY_WIDGET_FROSTED_GLASS_ENABLED] ?: false,
            widgetThemeMode = preferences[KEY_WIDGET_THEME_MODE]
                ?.let { runCatching { WidgetThemeMode.valueOf(it) }.getOrNull() }
                ?: WidgetThemeMode.System,
        )
    }

    override suspend fun setWidgetDayOffset(offset: Int, anchorDateIso: String?) {
        store.edit { preferences ->
            val next = offset.coerceIn(MIN_OFFSET, MAX_OFFSET)
            preferences[KEY_WIDGET_DAY_OFFSET] = next
            preferences.writeOffsetAnchor(KEY_WIDGET_DAY_OFFSET_ANCHOR, next, anchorDateIso)
        }
    }

    override suspend fun shiftWidgetDayOffset(delta: Int, anchorDateIso: String?) {
        store.edit { preferences ->
            val current = (preferences[KEY_WIDGET_DAY_OFFSET] ?: 0).coerceIn(MIN_OFFSET, MAX_OFFSET)
            val next = (current + delta).coerceIn(MIN_OFFSET, MAX_OFFSET)
            preferences[KEY_WIDGET_DAY_OFFSET] = next
            preferences.writeOffsetAnchor(KEY_WIDGET_DAY_OFFSET_ANCHOR, next, anchorDateIso)
        }
    }

    override suspend fun widgetDayOffset(appWidgetId: Int): Int {
        val preferences = store.data.first()
        return (preferences[widgetDayOffsetKey(appWidgetId)] ?: preferences[KEY_WIDGET_DAY_OFFSET] ?: 0)
            .coerceIn(MIN_OFFSET, MAX_OFFSET)
    }

    override suspend fun effectiveWidgetDayOffset(appWidgetId: Int, todayIso: String): Int {
        val preferences = store.data.first()
        val shared = appWidgetId == SHARED_WIDGET_ID
        val perWidgetOffset = if (shared) null else preferences[widgetDayOffsetKey(appWidgetId)]
        val offsetKey = if (perWidgetOffset != null) widgetDayOffsetKey(appWidgetId) else KEY_WIDGET_DAY_OFFSET
        val anchorKey = if (perWidgetOffset != null) {
            widgetDayOffsetAnchorKey(appWidgetId)
        } else {
            KEY_WIDGET_DAY_OFFSET_ANCHOR
        }
        val stored = (perWidgetOffset ?: preferences[KEY_WIDGET_DAY_OFFSET] ?: 0)
            .coerceIn(MIN_OFFSET, MAX_OFFSET)
        if (stored == 0) return 0
        // Invalidate day offsets after midnight or without a matching anchor; return to today.
        if (preferences[anchorKey] != todayIso) {
            store.edit {
                it[offsetKey] = 0
                it.remove(anchorKey)
            }
            return 0
        }
        return stored
    }

    override suspend fun setWidgetDayOffset(appWidgetId: Int, offset: Int, anchorDateIso: String?) {
        store.edit { preferences ->
            val next = offset.coerceIn(MIN_OFFSET, MAX_OFFSET)
            preferences[widgetDayOffsetKey(appWidgetId)] = next
            preferences.writeOffsetAnchor(widgetDayOffsetAnchorKey(appWidgetId), next, anchorDateIso)
        }
    }

    override suspend fun shiftWidgetDayOffset(appWidgetId: Int, delta: Int, anchorDateIso: String?): Int {
        var next = 0
        store.edit { preferences ->
            val current = (preferences[widgetDayOffsetKey(appWidgetId)] ?: preferences[KEY_WIDGET_DAY_OFFSET] ?: 0)
                .coerceIn(MIN_OFFSET, MAX_OFFSET)
            next = (current + delta).coerceIn(MIN_OFFSET, MAX_OFFSET)
            preferences[widgetDayOffsetKey(appWidgetId)] = next
            preferences.writeOffsetAnchor(widgetDayOffsetAnchorKey(appWidgetId), next, anchorDateIso)
        }
        return next
    }

    private fun MutablePreferences.writeOffsetAnchor(
        key: Preferences.Key<String>,
        offset: Int,
        anchorDateIso: String?,
    ) {
        when {
            offset == 0 || anchorDateIso == null -> remove(key)
            else -> set(key, anchorDateIso)
        }
    }

    override suspend fun clearWidgetDayOffset(appWidgetId: Int) {
        store.edit { preferences ->
            preferences.remove(widgetDayOffsetKey(appWidgetId))
            preferences.remove(widgetDayOffsetAnchorKey(appWidgetId))
        }
    }

    override suspend fun saveTimingProfile(profile: TermTimingProfile?) {
        store.edit { preferences ->
            if (profile == null) {
                preferences.writeTimingProfileLibrary(TimingProfileLibrary())
                preferences.remove(KEY_TERM_START_DATE)
            } else {
                preferences.writeActiveSlotTimes(profile, manuallyEdited = null)
            }
        }
    }

    override suspend fun saveManualTimingProfile(profile: TermTimingProfile) {
        store.edit { preferences ->
            preferences.writeActiveSlotTimes(profile, manuallyEdited = true)
        }
    }

    suspend fun selectImportedTimingProfile(name: String, profile: TermTimingProfile) {
        val id = newTimingProfileId()
        store.edit { preferences ->
            val entry = TimingProfileEntry(
                id = id,
                name = name.trim(),
                slotTimes = profile.slotTimes,
                timezone = profile.timezone,
            )
            preferences.writeTimingProfileLibrary(preferences.timingProfileLibrary().withImportedProfile(entry))
        }
    }

    override suspend fun clearManualTimingProfileFlag() {
        store.edit { preferences ->
            val library = preferences.timingProfileLibrary()
            preferences.writeTimingProfileLibrary(library.updatingActive { it.copy(manuallyEdited = false) })
        }
    }

    override suspend fun createTimingProfile(name: String, slotTimes: List<ClassSlotTime>): String {
        val id = newTimingProfileId()
        store.edit { preferences ->
            val library = preferences.timingProfileLibrary()
            val entry = TimingProfileEntry(
                id = id,
                name = name.trim(),
                slotTimes = slotTimes,
                timezone = library.active?.timezone.orEmpty(),
                manuallyEdited = true,
            )
            preferences.writeTimingProfileLibrary(library.upserting(entry).activating(id))
        }
        return id
    }

    suspend fun saveTimingProfileEntry(
        id: String?,
        name: String?,
        slotTimes: List<ClassSlotTime>?,
    ): TimingProfileEntry? {
        var result: TimingProfileEntry? = null
        store.edit { prefs ->
            val library = prefs.timingProfileLibrary()
            val original = if (id == null) TimingProfileEntry(id = newTimingProfileId(), timezone = library.active?.timezone.orEmpty())
                else library.profiles.firstOrNull { it.id == id } ?: return@edit
            val updated = original.copy(
                name = name ?: original.name,
                nameKey = original.nameKey.takeIf { name == null },
                slotTimes = slotTimes ?: original.slotTimes,
                manuallyEdited = slotTimes != null || original.manuallyEdited,
            )
            if (id == null || updated != original) prefs.writeTimingProfileLibrary(library.upserting(updated))
            result = updated
        }
        return result
    }

    override suspend fun duplicateTimingProfile(id: String, name: String): String? {
        val newId = newTimingProfileId()
        var created = false
        store.edit { preferences ->
            val library = preferences.timingProfileLibrary()
            val next = library.duplicating(id, newId, name)
            created = next != library
            if (created) preferences.writeTimingProfileLibrary(next)
        }
        return newId.takeIf { created }
    }

    override suspend fun renameTimingProfile(id: String, name: String) {
        store.edit { preferences ->
            preferences.writeTimingProfileLibrary(preferences.timingProfileLibrary().renaming(id, name))
        }
    }

    override suspend fun deleteTimingProfile(id: String) {
        store.edit { preferences ->
            preferences.writeTimingProfileLibrary(preferences.timingProfileLibrary().removing(id))
        }
    }

    override suspend fun activateTimingProfile(id: String) {
        store.edit { preferences ->
            preferences.writeTimingProfileLibrary(preferences.timingProfileLibrary().activating(id))
        }
    }

    /** Read legacy timing data without rewriting; subsequent writes use the library key. */
    private fun Preferences.timingProfileLibrary(): TimingProfileLibrary {
        libraries.decodeOrNull(this[KEY_TIMING_PROFILE_LIBRARY_JSON])?.let { return it }
        return legacyTimingProfileLibrary(legacyTimingProfile(), this[KEY_TIMING_PROFILE_MANUAL] ?: false)
    }

    private fun Preferences.legacyTimingProfile(): TermTimingProfile? =
        legacyProfiles.decodeOrNull(this[KEY_TIMING_PROFILE_JSON])

    private fun Preferences.termStartDate(): String =
        this[KEY_TERM_START_DATE] ?: legacyTimingProfile()?.termStartDate.orEmpty()

    private fun MutablePreferences.writeTimingProfileLibrary(library: TimingProfileLibrary) {
        this[KEY_TIMING_PROFILE_LIBRARY_JSON] = json.encodeToString(library)
        remove(KEY_TIMING_PROFILE_JSON)
        remove(KEY_TIMING_PROFILE_MANUAL)
    }

    private fun MutablePreferences.writeActiveSlotTimes(profile: TermTimingProfile, manuallyEdited: Boolean?) {
        val library = timingProfileLibrary()
        val current = library.active ?: TimingProfileEntry(
            id = DEFAULT_TIMING_PROFILE_ID,
            nameKey = DEFAULT_TIMING_PROFILE_NAME_KEY,
        )
        val updated = current.copy(
            slotTimes = profile.slotTimes,
            timezone = profile.timezone,
            manuallyEdited = manuallyEdited ?: current.manuallyEdited,
        )
        writeTimingProfileLibrary(library.upserting(updated))
        this[KEY_TERM_START_DATE] = profile.termStartDate
    }

    override suspend fun setWidgetThemeAccent(accent: ThemeAccent) {
        var previousImageUri: String? = null
        store.edit { preferences ->
            previousImageUri = preferences[KEY_WIDGET_BACKGROUND_IMAGE_URI]
            preferences[KEY_WIDGET_THEME_ACCENT] = accent.name
            preferences[KEY_WIDGET_BACKGROUND_MODE] = WidgetBackgroundMode.Theme.name
            preferences.remove(KEY_WIDGET_BACKGROUND_IMAGE_URI)
        }
        BackgroundImageOwner.Widget.deleteReplacedImage(appContext, previousImageUri)
    }

    override suspend fun setWidgetThemeCustomColor(argb: Int) {
        var previousImageUri: String? = null
        store.edit { preferences ->
            previousImageUri = preferences[KEY_WIDGET_BACKGROUND_IMAGE_URI]
            preferences[KEY_WIDGET_THEME_CUSTOM_COLOR] = com.x500x.cursimple.core.data.theme.AccentColors.opaque(argb)
            preferences[KEY_WIDGET_THEME_ACCENT] = ThemeAccent.Custom.name
            preferences[KEY_WIDGET_BACKGROUND_MODE] = WidgetBackgroundMode.Theme.name
            preferences.remove(KEY_WIDGET_BACKGROUND_IMAGE_URI)
        }
        BackgroundImageOwner.Widget.deleteReplacedImage(appContext, previousImageUri)
    }

    override suspend fun followAppThemeAccent() {
        var previousImageUri: String? = null
        store.edit { preferences ->
            previousImageUri = preferences[KEY_WIDGET_BACKGROUND_IMAGE_URI]
            preferences.remove(KEY_WIDGET_THEME_ACCENT)
            preferences[KEY_WIDGET_BACKGROUND_MODE] = WidgetBackgroundMode.Theme.name
            preferences.remove(KEY_WIDGET_BACKGROUND_IMAGE_URI)
        }
        BackgroundImageOwner.Widget.deleteReplacedImage(appContext, previousImageUri)
    }

    override suspend fun setWidgetBackgroundImageTransparencyPercent(percent: Int) {
        val coerced = WidgetThemePreferences.coerceBackgroundImageTransparencyPercent(percent)
        store.edit { preferences ->
            preferences[KEY_WIDGET_BACKGROUND_IMAGE_TRANSPARENCY_PERCENT] = coerced
        }
    }

    override suspend fun setWidgetBackgroundImageUri(uri: String) {
        var previousImageUri: String? = null
        store.edit { preferences ->
            previousImageUri = preferences[KEY_WIDGET_BACKGROUND_IMAGE_URI]
            preferences[KEY_WIDGET_BACKGROUND_MODE] = WidgetBackgroundMode.Image.name
            preferences[KEY_WIDGET_BACKGROUND_IMAGE_URI] = uri
        }
        if (previousImageUri != uri) {
            BackgroundImageOwner.Widget.deleteReplacedImage(appContext, previousImageUri)
        }
    }

    override suspend fun clearWidgetBackgroundImage() {
        var previousImageUri: String? = null
        store.edit { preferences ->
            previousImageUri = preferences[KEY_WIDGET_BACKGROUND_IMAGE_URI]
            preferences[KEY_WIDGET_BACKGROUND_MODE] = WidgetBackgroundMode.Theme.name
            preferences.remove(KEY_WIDGET_BACKGROUND_IMAGE_URI)
        }
        BackgroundImageOwner.Widget.deleteReplacedImage(appContext, previousImageUri)
    }

    override suspend fun setWidgetOpenAppOnDoubleClickEnabled(enabled: Boolean) {
        store.edit { preferences ->
            preferences[KEY_WIDGET_OPEN_APP_ON_DOUBLE_CLICK] = enabled
        }
    }

    override suspend fun setOpenTodayWidgetInDayView(enabled: Boolean) {
        store.edit { preferences -> preferences[KEY_OPEN_TODAY_WIDGET_IN_DAY_VIEW] = enabled }
    }

    override suspend fun setWidgetShowEvents(enabled: Boolean) {
        store.edit { preferences ->
            preferences[KEY_WIDGET_SHOW_EVENTS] = enabled
        }
    }

    override suspend fun setWidgetBackgroundOpacityPercent(percent: Int) {
        val coerced = WidgetThemePreferences.coerceBackgroundOpacityPercent(percent)
        store.edit { preferences ->
            preferences[KEY_WIDGET_BACKGROUND_OPACITY_PERCENT] = coerced
        }
    }

    override suspend fun setWidgetFrostedGlassEnabled(enabled: Boolean) {
        store.edit { preferences ->
            preferences[KEY_WIDGET_FROSTED_GLASS_ENABLED] = enabled
        }
    }

    override suspend fun setWidgetThemeMode(mode: WidgetThemeMode) {
        store.edit { preferences ->
            preferences[KEY_WIDGET_THEME_MODE] = mode.name
        }
    }

    override suspend fun resetWidgetThemePreferences() {
        var previousImageUri: String? = null
        store.edit { preferences ->
            previousImageUri = preferences[KEY_WIDGET_BACKGROUND_IMAGE_URI]
            preferences.removeWidgetThemePreferences()
        }
        BackgroundImageOwner.Widget.deleteReplacedImage(appContext, previousImageUri)
    }

    suspend fun exportBackupSnapshot(): PreferencesStoreSnapshot =
        store.exportSnapshot(AppBackupStores.WIDGET_PREFERENCES)

    suspend fun restoreBackupSnapshot(snapshot: PreferencesStoreSnapshot) {
        val previousImageUri = store.data.first()[KEY_WIDGET_BACKGROUND_IMAGE_URI]
        store.restoreSnapshot(snapshot)
        val restoredImageUri = store.data.first()[KEY_WIDGET_BACKGROUND_IMAGE_URI]
        if (previousImageUri != restoredImageUri) {
            BackgroundImageOwner.Widget.deleteReplacedImage(appContext, previousImageUri)
        }
    }

    internal companion object {
        val KEY_WIDGET_DAY_OFFSET = intPreferencesKey("widget_day_offset")
        val KEY_WIDGET_DAY_OFFSET_ANCHOR = stringPreferencesKey("widget_day_offset_anchor")
        val KEY_TIMING_PROFILE_JSON = stringPreferencesKey("widget_timing_profile_json")
        val KEY_TIMING_PROFILE_MANUAL = booleanPreferencesKey("widget_timing_profile_manual")
        val KEY_TIMING_PROFILE_LIBRARY_JSON = stringPreferencesKey("widget_timing_profile_library_json")
        val KEY_TERM_START_DATE = stringPreferencesKey("widget_timing_term_start_date")
        val KEY_WIDGET_THEME_ACCENT = stringPreferencesKey("widget_theme_accent")
        val KEY_WIDGET_THEME_CUSTOM_COLOR = intPreferencesKey("widget_theme_custom_color")
        val KEY_WIDGET_BACKGROUND_MODE = stringPreferencesKey("widget_background_mode")
        val KEY_WIDGET_BACKGROUND_IMAGE_URI = stringPreferencesKey("widget_background_image_uri")
        val KEY_WIDGET_OPEN_APP_ON_DOUBLE_CLICK = booleanPreferencesKey("widget_open_app_on_double_click")
        val KEY_WIDGET_SHOW_EVENTS = booleanPreferencesKey("widget_show_events")
        val KEY_WIDGET_BACKGROUND_IMAGE_TRANSPARENCY_PERCENT =
            intPreferencesKey("widget_background_image_transparency_percent")
        val KEY_WIDGET_BACKGROUND_OPACITY_PERCENT = intPreferencesKey("widget_background_opacity_percent")
        val KEY_WIDGET_FROSTED_GLASS_ENABLED = booleanPreferencesKey("widget_frosted_glass_enabled")
        val KEY_WIDGET_THEME_MODE = stringPreferencesKey("widget_theme_mode")
        val KEY_OPEN_TODAY_WIDGET_IN_DAY_VIEW = booleanPreferencesKey("open_today_widget_in_day_view")
        const val MIN_OFFSET = -3650
        const val MAX_OFFSET = 3650

        /** Shared-offset instance ID, matching INVALID_APPWIDGET_ID. */
        const val SHARED_WIDGET_ID = 0

        internal fun MutablePreferences.removeWidgetThemePreferences() {
            remove(KEY_WIDGET_THEME_ACCENT)
            remove(KEY_WIDGET_BACKGROUND_MODE)
            remove(KEY_WIDGET_BACKGROUND_IMAGE_URI)
            remove(KEY_WIDGET_OPEN_APP_ON_DOUBLE_CLICK)
            remove(KEY_WIDGET_SHOW_EVENTS)
            remove(KEY_WIDGET_BACKGROUND_OPACITY_PERCENT)
            remove(KEY_WIDGET_FROSTED_GLASS_ENABLED)
            remove(KEY_WIDGET_THEME_MODE)
        }

        fun widgetDayOffsetKey(appWidgetId: Int) = intPreferencesKey("widget_day_offset__$appWidgetId")

        fun widgetDayOffsetAnchorKey(appWidgetId: Int) =
            stringPreferencesKey("widget_day_offset_anchor__$appWidgetId")

        fun newTimingProfileId(): String = "timing-" + java.util.UUID.randomUUID().toString()
    }
}
