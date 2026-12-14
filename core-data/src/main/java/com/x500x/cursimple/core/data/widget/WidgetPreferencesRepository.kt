package com.x500x.cursimple.core.data.widget

import com.x500x.cursimple.core.data.ThemeAccent
import com.x500x.cursimple.core.kernel.model.ClassSlotTime
import com.x500x.cursimple.core.kernel.model.TermTimingProfile
import com.x500x.cursimple.core.kernel.model.TimingProfileLibrary
import kotlinx.coroutines.flow.Flow

enum class WidgetBackgroundMode { Theme, Image }

enum class WidgetThemeMode {
    System,
    Light,
    Dark;

    companion object {
        fun followingApp(mode: com.x500x.cursimple.core.data.ThemeMode): WidgetThemeMode = when (mode) {
            com.x500x.cursimple.core.data.ThemeMode.System -> System
            com.x500x.cursimple.core.data.ThemeMode.Light -> Light
            com.x500x.cursimple.core.data.ThemeMode.Dark -> Dark
        }
    }
}

data class WidgetThemePreferences(
    val themeAccent: ThemeAccent = ThemeAccent.Green,
    /** Custom widget accent, inherited from the app when following its theme. */
    val customColorArgb: Int = com.x500x.cursimple.core.data.theme.AccentColors.DEFAULT_CUSTOM_ARGB,
    val backgroundMode: WidgetBackgroundMode = WidgetBackgroundMode.Theme,
    val backgroundImageUri: String? = null,
    val openAppOnDoubleClickEnabled: Boolean = true,
    val followsAppThemeAccent: Boolean = true,
    val backgroundImageTransparencyPercent: Int = DEFAULT_BACKGROUND_IMAGE_TRANSPARENCY_PERCENT,
    /** Events join courses on the day list and mark days on the calendar. */
    val showEvents: Boolean = true,
    val backgroundOpacityPercent: Int = 100,
    val frostedGlassEnabled: Boolean = false,
    val widgetThemeMode: WidgetThemeMode = WidgetThemeMode.System,
    val openTodayWidgetInDayView: Boolean = false,
) {
    companion object {
        const val DEFAULT_BACKGROUND_IMAGE_TRANSPARENCY_PERCENT = 0

        fun coerceBackgroundImageTransparencyPercent(value: Int): Int = value.coerceIn(0, 100)
        fun coerceBackgroundOpacityPercent(value: Int): Int = value.coerceIn(0, 100)
    }
}

/** Resolve independent widget accents or inherit [appThemeAccent] and [appCustomColorArgb]. */
fun WidgetThemePreferences.resolveAccent(
    appThemeAccent: ThemeAccent,
    appCustomColorArgb: Int = customColorArgb,
): WidgetThemePreferences =
    if (followsAppThemeAccent) copy(themeAccent = appThemeAccent, customColorArgb = appCustomColorArgb) else this

fun WidgetThemePreferences.resolveThemeMode(
    appThemeMode: com.x500x.cursimple.core.data.ThemeMode,
): WidgetThemePreferences = if (widgetThemeMode == WidgetThemeMode.System) {
    copy(widgetThemeMode = WidgetThemeMode.followingApp(appThemeMode))
} else this

interface WidgetPreferencesRepository {
    val widgetDayOffsetFlow: Flow<Int>

    val timingProfileFlow: Flow<TermTimingProfile?>

    val timingProfileLibraryFlow: Flow<TimingProfileLibrary>

    val timingProfileManuallyEditedFlow: Flow<Boolean>

    val themePreferencesFlow: Flow<WidgetThemePreferences>

    suspend fun setWidgetDayOffset(offset: Int, anchorDateIso: String? = null)

    suspend fun shiftWidgetDayOffset(delta: Int, anchorDateIso: String? = null)

    suspend fun widgetDayOffset(appWidgetId: Int): Int

    /**
     * Day offsets are anchored to [todayIso] and expire after midnight; [appWidgetId] zero
     * shares the offset across instances.
     */
    suspend fun effectiveWidgetDayOffset(appWidgetId: Int, todayIso: String): Int

    suspend fun setWidgetDayOffset(appWidgetId: Int, offset: Int, anchorDateIso: String? = null)

    suspend fun shiftWidgetDayOffset(appWidgetId: Int, delta: Int, anchorDateIso: String? = null): Int

    suspend fun clearWidgetDayOffset(appWidgetId: Int)

    suspend fun saveTimingProfile(profile: TermTimingProfile?)

    suspend fun saveManualTimingProfile(profile: TermTimingProfile)

    suspend fun clearManualTimingProfileFlag()

    suspend fun createTimingProfile(name: String, slotTimes: List<ClassSlotTime>): String

    suspend fun duplicateTimingProfile(id: String, name: String): String?

    suspend fun renameTimingProfile(id: String, name: String)

    /** Keep at least one timing profile. */
    suspend fun deleteTimingProfile(id: String)

    suspend fun activateTimingProfile(id: String)

    suspend fun setWidgetThemeAccent(accent: ThemeAccent)

    suspend fun setWidgetThemeCustomColor(argb: Int)

    /** Clear the independent widget accent to follow the app theme. */
    suspend fun followAppThemeAccent()

    suspend fun setWidgetBackgroundImageUri(uri: String)

    suspend fun setWidgetBackgroundImageTransparencyPercent(percent: Int)

    suspend fun clearWidgetBackgroundImage()

    suspend fun setWidgetOpenAppOnDoubleClickEnabled(enabled: Boolean)

    suspend fun setOpenTodayWidgetInDayView(enabled: Boolean)

    suspend fun setWidgetShowEvents(enabled: Boolean)

    suspend fun setWidgetBackgroundOpacityPercent(percent: Int)

    suspend fun setWidgetFrostedGlassEnabled(enabled: Boolean)

    suspend fun setWidgetThemeMode(mode: WidgetThemeMode)

    suspend fun resetWidgetThemePreferences()
}
