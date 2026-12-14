package com.x500x.cursimple.core.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.x500x.cursimple.core.data.AppBackupStores
import com.x500x.cursimple.core.data.PreferencesStoreSnapshot
import com.x500x.cursimple.core.data.exportSnapshot
import com.x500x.cursimple.core.data.restoreSnapshot
import com.x500x.cursimple.core.data.term.TermProfileRepository
import com.x500x.cursimple.core.kernel.model.TermSchedule
import com.x500x.cursimple.core.kernel.model.TermTimingProfile
import com.x500x.cursimple.core.plugin.ui.PluginUiSchema
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

private val Context.scheduleDataStore: DataStore<Preferences> by preferencesDataStore(name = "schedule_store")

class DataStoreScheduleRepository(
    context: Context,
    private val termProfileRepository: TermProfileRepository? = null,
    private val json: Json = compactStoreJson,
) : ScheduleRepository {

    private val store = context.applicationContext.scheduleDataStore
    private val activeSchedule = SnapshotDecoder(json, TermSchedule.serializer())

    private val activeScheduleJson = if (termProfileRepository != null) {
        combine(store.data, termProfileRepository.activeTermIdFlow) { preferences, termId ->
            termId to scheduleJson(preferences, termId)
        }
    } else {
        store.data.map { "" to scheduleJson(it, "") }
    }

    override val scheduleFlow: Flow<TermSchedule?> = activeScheduleJson
        .distinctUntilChanged()
        .map { (_, raw) -> activeSchedule.decodeOrNull(raw) }
        .flowOn(Dispatchers.Default)

    override val lastPluginIdFlow: Flow<String> = store.data
        .map { it[KEY_PLUGIN_ID] ?: DEFAULT_PLUGIN_ID }
        .distinctUntilChanged()

    /** Read-only catalog follows registered terms, excluding orphaned storage after deletion. */
    val savedSchedulesFlow: Flow<Map<String, TermSchedule?>> = (if (termProfileRepository != null) {
        combine(store.data, termProfileRepository.termsFlow) { prefs, terms ->
            terms.associate { term -> term.id to scheduleJson(prefs, term.id) }
        }
    } else store.data.map { mapOf("" to scheduleJson(it, "")) })
        .distinctUntilChanged()
        .map { schedules -> schedules.mapValues { decodeSchedule(it.value) } }
        .flowOn(Dispatchers.Default)

    override val lastUsernameFlow: Flow<String> = store.data
        .map { it[KEY_USERNAME].orEmpty() }
        .distinctUntilChanged()

    override val lastTermIdFlow: Flow<String> = store.data
        .map { it[KEY_TERM_ID] ?: DEFAULT_TERM_ID }
        .distinctUntilChanged()

    override suspend fun saveSchedule(schedule: TermSchedule) {
        val termId = termProfileRepository?.activeTermId().orEmpty()
        store.edit { preferences ->
            preferences[scheduleKey(termId)] = json.encodeToString(schedule)
        }
    }

    /** Read one specific term's timetable (merging terms). */
    suspend fun scheduleFor(termId: String): TermSchedule? =
        decodeSchedule(store.data.first(), termId)

    /** Write one specific term's timetable (merging terms); a blank id has no bucket. */
    suspend fun saveScheduleFor(termId: String, schedule: TermSchedule) {
        if (termId.isBlank()) return
        store.edit { preferences ->
            preferences[scheduleKey(termId)] = json.encodeToString(schedule)
        }
    }

    /** Bind the explicitly reviewed term only; concurrent imports cannot be overwritten. */    suspend fun setLegacyTimetableDisplayPlugin(termId: String, expected: TermSchedule, pluginId: String,
        schema: PluginUiSchema, profile: TermTimingProfile?, enabled: Boolean): Boolean {
        if (termProfileRepository != null && termProfileRepository.activeTermId() != termId) return false
        var saved = false
        store.edit { preferences ->
            val next = legacyTimetableDisplayBinding(decodeSchedule(preferences, termId), expected, pluginId, schema, profile, enabled)
                ?: return@edit
            preferences[scheduleKey(termId)] = json.encodeToString(next)
            saved = true
        }
        return saved
    }

    override suspend fun saveLastInput(pluginId: String, username: String, termId: String) {
        store.edit { preferences ->
            preferences[KEY_PLUGIN_ID] = pluginId
            preferences[KEY_USERNAME] = username
            preferences[KEY_TERM_ID] = termId
        }
    }

    override suspend fun clearSchedule() {
        val termId = termProfileRepository?.activeTermId().orEmpty()
        store.edit { preferences ->
            preferences.remove(scheduleKey(termId))
        }
    }

    private fun scheduleJson(preferences: Preferences, termId: String): String? =
        preferences[scheduleKey(termId)] ?: preferences[KEY_LEGACY_SCHEDULE_JSON]

    private fun decodeSchedule(preferences: Preferences, termId: String): TermSchedule? =
        decodeSchedule(scheduleJson(preferences, termId))

    private fun decodeSchedule(raw: String?): TermSchedule? =
        raw?.let { runCatching { json.decodeFromString<TermSchedule>(it) }.getOrNull() }

    suspend fun migrateLegacyScheduleIfNeeded(targetTermId: String) {
        if (targetTermId.isBlank()) return
        store.edit { preferences ->
            val legacy = preferences[KEY_LEGACY_SCHEDULE_JSON] ?: return@edit
            val perTerm = preferences[scheduleKey(targetTermId)]
            if (perTerm.isNullOrBlank()) {
                preferences[scheduleKey(targetTermId)] = legacy
            }
            preferences.remove(KEY_LEGACY_SCHEDULE_JSON)
        }
    }

    suspend fun exportBackupSnapshot(): PreferencesStoreSnapshot =
        store.exportSnapshot(AppBackupStores.SCHEDULE)

    suspend fun restoreBackupSnapshot(snapshot: PreferencesStoreSnapshot) {
        store.restoreSnapshot(snapshot)
    }

    private fun scheduleKey(termId: String) =
        stringPreferencesKey(if (termId.isBlank()) "schedule_json" else "schedule_json__$termId")

    private companion object {
        val KEY_LEGACY_SCHEDULE_JSON = stringPreferencesKey("schedule_json")
        val KEY_PLUGIN_ID = stringPreferencesKey("plugin_id")
        val KEY_USERNAME = stringPreferencesKey("username")
        val KEY_TERM_ID = stringPreferencesKey("term_id")
        const val DEFAULT_PLUGIN_ID = "yangtzeu-eams-v2"
        const val DEFAULT_TERM_ID = ""
    }
}
