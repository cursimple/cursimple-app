package com.x500x.cursimple.core.data.term

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.x500x.cursimple.core.data.AppBackupStores
import com.x500x.cursimple.core.data.SnapshotDecoder
import com.x500x.cursimple.core.data.storeJson
import com.x500x.cursimple.core.data.PreferencesStoreSnapshot
import com.x500x.cursimple.core.data.R
import com.x500x.cursimple.core.data.exportSnapshot
import com.x500x.cursimple.core.data.restoreSnapshot
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.util.UUID

private val Context.termProfileStore: DataStore<Preferences> by preferencesDataStore(name = "term_profiles")

class TermProfileDataCorruptedException : IllegalStateException("学期数据已损坏，无法读取")

class DataStoreTermProfileRepository(
    context: Context,
    private val json: Json = storeJson,
) : TermProfileRepository {

    private val appContext = context.applicationContext
    private val store = appContext.termProfileStore
    private val listSerializer = ListSerializer(TermProfile.serializer())
    private val terms = SnapshotDecoder(json, listSerializer)
    private val reviews = SnapshotDecoder(json, MapSerializer(String.serializer(), String.serializer()))

    override val termsFlow: Flow<List<TermProfile>> = store.data.map { it[KEY_TERMS_JSON] }
        .distinctUntilChanged()
        .map { terms.decodeOrNull(it).orEmpty() }
        .distinctUntilChanged()

    override val activeTermIdFlow: Flow<String> = store.data.map { prefs ->
        prefs[KEY_ACTIVE_TERM_ID].orEmpty()
    }.distinctUntilChanged()

    val pendingStartReviews: Flow<Map<String, String>> = store.data.map(::readReviews).distinctUntilChanged()

    suspend fun requestStartReviews(ids: Collection<String>) {
        if (ids.isEmpty()) return
        store.edit { prefs ->
            val validIds = readTerms(prefs).mapTo(hashSetOf()) { it.id }
            val reviews = readReviews(prefs).filterKeys { it in validIds }.toMutableMap()
            ids.filter { it in validIds }.forEach { reviews[it] = UUID.randomUUID().toString() }
            prefs[KEY_START_REVIEWS] = json.encodeToString(reviews)
        }
    }

    suspend fun dismissStartReview(id: String, token: String) {
        store.edit { prefs ->
            val reviews = readReviews(prefs)
            if (reviews[id] == token) prefs[KEY_START_REVIEWS] = json.encodeToString(reviews - id)
        }
    }

    suspend fun clearStartReview(id: String) {
        store.edit { prefs ->
            val reviews = readReviews(prefs)
            if (id in reviews) prefs[KEY_START_REVIEWS] = json.encodeToString(reviews - id)
        }
    }

    suspend fun replaceStartReviews(ids: Collection<String>) {
        store.edit { prefs ->
            val validIds = readTerms(prefs).mapTo(hashSetOf()) { it.id }
            val rebuilt = ids.filter { it in validIds }.associateWith { UUID.randomUUID().toString() }
            prefs[KEY_START_REVIEWS] = json.encodeToString(rebuilt)
        }
    }

    private fun readReviews(prefs: Preferences): Map<String, String> =
        prefs[KEY_START_REVIEWS]?.let(reviews::decode).orEmpty()

    override suspend fun activeTermId(): String = activeTermIdFlow.first()

    override suspend fun createTerm(name: String, termStartDateIso: String?): TermProfile {
        var created: TermProfile? = null
        store.edit { prefs ->
            val list = readTerms(prefs).toMutableList()
            val term = TermProfile(
                id = UUID.randomUUID().toString(),
                name = name.ifBlank { appContext.getString(R.string.data_term_default_name) },
                termStartDate = termStartDateIso,
            )
            list += term
            prefs[KEY_TERMS_JSON] = json.encodeToString(listSerializer, list)
            if (prefs[KEY_ACTIVE_TERM_ID].isNullOrBlank()) {
                prefs[KEY_ACTIVE_TERM_ID] = term.id
            }
            created = term
        }
        return created!!
    }

    override suspend fun renameTerm(id: String, name: String) {
        store.edit { prefs ->
            val list = readTerms(prefs).map {
                if (it.id == id) it.copy(name = name.ifBlank { it.name }) else it
            }
            prefs[KEY_TERMS_JSON] = json.encodeToString(listSerializer, list)
        }
    }

    override suspend fun setTermExtraWeekCount(id: String, extraWeekCount: Int) {
        val coerced = extraWeekCount.coerceAtLeast(0)
        store.edit { prefs ->
            val list = readTerms(prefs).map {
                if (it.id == id) it.copy(extraWeekCount = coerced) else it
            }
            prefs[KEY_TERMS_JSON] = json.encodeToString(listSerializer, list)
        }
    }

    override suspend fun setTermArchived(id: String, archived: Boolean) {
        store.edit { prefs ->
            val list = readTerms(prefs).map { if (it.id == id) it.copy(archived = archived) else it }
            prefs[KEY_TERMS_JSON] = json.encodeToString(listSerializer, list)
        }
    }

    override suspend fun adjustActiveTermExtraWeekCount(delta: Int): Int {
        var result = 0
        store.edit { prefs ->
            val activeId = prefs[KEY_ACTIVE_TERM_ID].orEmpty()
            val list = readTerms(prefs)
            val target = list.firstOrNull { it.id == activeId } ?: return@edit
            val next = (target.extraWeekCount + delta).coerceAtLeast(0)
            result = next
            prefs[KEY_TERMS_JSON] = json.encodeToString(
                listSerializer,
                list.map { if (it.id == activeId) it.copy(extraWeekCount = next) else it },
            )
        }
        return result
    }

    override suspend fun setTermTimingProfile(id: String, timingProfileId: String?) {
        store.edit { prefs ->
            val list = readTerms(prefs).map {
                if (it.id == id) it.copy(timingProfileId = timingProfileId) else it
            }
            prefs[KEY_TERMS_JSON] = json.encodeToString(listSerializer, list)
        }
    }

    override suspend fun setTermStartDate(id: String, dateIso: String?) {
        store.edit { prefs ->
            val list = readTerms(prefs).map {
                if (it.id == id) it.copy(termStartDate = dateIso) else it
            }
            prefs[KEY_TERMS_JSON] = json.encodeToString(listSerializer, list)
        }
    }

    override suspend fun deleteTerm(id: String) {
        store.edit { prefs ->
            val list = readTerms(prefs).filterNot { it.id == id }
            prefs[KEY_TERMS_JSON] = json.encodeToString(listSerializer, list)
            val reviews = readReviews(prefs)
            if (id in reviews) prefs[KEY_START_REVIEWS] = json.encodeToString(reviews - id)
            if (prefs[KEY_ACTIVE_TERM_ID] == id) {
                prefs[KEY_ACTIVE_TERM_ID] = list.firstOrNull()?.id.orEmpty()
            }
        }
    }

    override suspend fun setActiveTerm(id: String) {
        store.edit { prefs ->
            val exists = readTerms(prefs).any { it.id == id }
            if (exists) {
                prefs[KEY_ACTIVE_TERM_ID] = id
            }
        }
    }

    override suspend fun ensureBootstrapped(defaultName: String, legacyTermStartDateIso: String?): String {
        var resolved: String = ""
        // Corrupt term data must not create replacement IDs that orphan schedules and notes.
        try {
            store.edit { prefs ->
                val list = readTerms(prefs).toMutableList()
                if (list.isEmpty()) {
                    val term = TermProfile(
                        id = UUID.randomUUID().toString(),
                        name = defaultName.ifBlank {
                            appContext.getString(R.string.data_term_bootstrap_default_name)
                        },
                        termStartDate = legacyTermStartDateIso,
                    )
                    list += term
                    prefs[KEY_TERMS_JSON] = json.encodeToString(listSerializer, list)
                    prefs[KEY_ACTIVE_TERM_ID] = term.id
                    resolved = term.id
                } else {
                    val active = prefs[KEY_ACTIVE_TERM_ID]
                    resolved = if (!active.isNullOrBlank() && list.any { it.id == active }) {
                        active
                    } else {
                        val first = list.first().id
                        prefs[KEY_ACTIVE_TERM_ID] = first
                        first
                    }
                }
            }
        } catch (error: TermProfileDataCorruptedException) {
            return ""
        }
        return resolved
    }

    suspend fun exportBackupSnapshot(): PreferencesStoreSnapshot =
        store.exportSnapshot(AppBackupStores.TERM_PROFILES, setOf(KEY_START_REVIEWS.name))

    suspend fun restoreBackupSnapshot(snapshot: PreferencesStoreSnapshot) {
        store.restoreSnapshot(snapshot, setOf(KEY_START_REVIEWS.name))
    }

    /**
     * Missing keys return empty; corrupt stored content throws
     * [TermProfileDataCorruptedException] to prevent destructive read-modify-write.
     */
    private fun readTerms(prefs: Preferences): List<TermProfile> {
        val raw = prefs[KEY_TERMS_JSON] ?: return emptyList()
        return runCatching { json.decodeFromString(listSerializer, raw) }
            .getOrElse { throw TermProfileDataCorruptedException() }
    }

    private companion object {
        val KEY_TERMS_JSON = stringPreferencesKey("term_profiles_json")
        val KEY_ACTIVE_TERM_ID = stringPreferencesKey("active_term_id")
        val KEY_START_REVIEWS = stringPreferencesKey("pending_term_start_reviews")
    }
}
