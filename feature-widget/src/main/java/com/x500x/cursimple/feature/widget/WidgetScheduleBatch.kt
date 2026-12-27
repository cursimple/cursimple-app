package com.x500x.cursimple.feature.widget

import android.content.Context
import com.x500x.cursimple.core.data.DataStoreManualCourseRepository
import com.x500x.cursimple.core.data.DataStoreScheduleRepository
import com.x500x.cursimple.core.data.DataStoreUserPreferencesRepository
import com.x500x.cursimple.core.data.UserPreferences
import com.x500x.cursimple.core.data.event.DataStoreScheduleEventRepository
import com.x500x.cursimple.core.data.term.DataStoreTermProfileRepository
import com.x500x.cursimple.core.data.widget.DataStoreWidgetPreferencesRepository
import com.x500x.cursimple.core.data.widget.WidgetThemePreferences
import com.x500x.cursimple.core.data.widget.resolveAccent
import com.x500x.cursimple.core.data.widget.resolveThemeMode
import com.x500x.cursimple.core.kernel.model.ScheduleEvent
import com.x500x.cursimple.core.kernel.model.TermTimingProfile
import com.x500x.cursimple.core.kernel.model.allCoursesWith
import java.time.LocalDate
import kotlinx.coroutines.flow.first

/** Owned by one sequential refresh pass. No reads until a provider has bound IDs. */
internal class WidgetScheduleBatch {
    private var snapshot: WidgetScheduleSnapshot? = null
    private var events: List<ScheduleEvent>? = null

    suspend fun read(context: Context): WidgetScheduleSnapshot {
        snapshot?.let { return it }
        val terms = DataStoreTermProfileRepository(context)
        val termId = terms.activeTermId()
        val prefs = DataStoreUserPreferencesRepository(context).preferencesFlow.first()
        val widgets = DataStoreWidgetPreferencesRepository(context)
        val timing = widgets.timingProfileFlow.first()
        val theme = widgets.themePreferencesFlow.first()
            .resolveAccent(prefs.themeAccent, prefs.themeCustomColorArgb)
            .resolveThemeMode(prefs.themeMode)
        val termStart = resolveWidgetTermStartDate(terms, timing, prefs.termStartDate, termId)
        val schedule = DataStoreScheduleRepository(context, terms).scheduleFor(termId)
        val manual = DataStoreManualCourseRepository(context, terms).coursesFor(termId)
        return WidgetScheduleSnapshot(
            termId, termStart, prefs, widgets, timing, theme, prefs.widgetClock(),
            WidgetCourseIndex(schedule.allCoursesWith(manual)),
        ).also { snapshot = it }
    }

    suspend fun events(context: Context): List<ScheduleEvent> {
        events?.let { return it }
        val data = read(context)
        if (!data.theme.showEvents) return emptyList()
        return DataStoreScheduleEventRepository(context, DataStoreTermProfileRepository(context))
            .eventsFor(data.termId).also { events = it }
    }
}

internal class WidgetScheduleSnapshot(
    val termId: String,
    val termStart: LocalDate?,
    val prefs: UserPreferences,
    val widgets: DataStoreWidgetPreferencesRepository,
    val timing: TermTimingProfile?,
    val theme: WidgetThemePreferences,
    val clock: WidgetClock,
    val courseIndex: WidgetCourseIndex,
)
