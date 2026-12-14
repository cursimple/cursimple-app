package com.x500x.cursimple.core.data.note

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
import com.x500x.cursimple.core.data.exportSnapshot
import com.x500x.cursimple.core.data.restoreSnapshot
import com.x500x.cursimple.core.data.term.TermProfileRepository
import com.x500x.cursimple.core.kernel.model.CourseItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json

private val Context.courseNotesDataStore: DataStore<Preferences> by preferencesDataStore(name = "course_notes_store")

class DataStoreCourseNoteRepository(
    context: Context,
    private val termProfileRepository: TermProfileRepository? = null,
    private val json: Json = storeJson,
    private val now: () -> Long = System::currentTimeMillis,
) : CourseNoteRepository {

    private val store = context.applicationContext.courseNotesDataStore
    private val serializer = ListSerializer(CourseNote.serializer())
    private val notes = SnapshotDecoder(json, serializer)

    override val courseNotesFlow: Flow<List<CourseNote>> = (if (termProfileRepository != null) {
        combine(store.data, termProfileRepository.activeTermIdFlow) { prefs, termId ->
            decode(prefs, termId)
        }
    } else {
        store.data.map { decode(it, "") }
    }).flowOn(Dispatchers.Default)

    override suspend fun setNote(courses: List<CourseItem>, course: CourseItem, text: String, sessionDate: String?) {
        setNoteFor(termProfileRepository?.activeTermId().orEmpty(), courses, course, text, sessionDate)
    }

    suspend fun notesFor(termId: String): List<CourseNote> = decode(store.data.first(), termId)

    suspend fun setNoteFor(
        termId: String,
        courses: List<CourseItem>,
        course: CourseItem,
        text: String,
        sessionDate: String? = null,
    ) {
        val timestamp = now()
        store.edit { prefs ->
            val current = decode(prefs, termId)
            val updated = upsertCourseNote(
                courses = courses,
                notes = current,
                course = course,
                text = text,
                updatedAt = timestamp,
                sessionDate = sessionDate,
            )
            if (updated == current) return@edit
            prefs[notesKey(termId)] = json.encodeToString(serializer, updated)
        }
    }

    suspend fun removeOrphanFor(termId: String, courses: List<CourseItem>, anchorId: String, updatedAt: Long): Boolean {
        var removed = false
        store.edit { prefs ->
            val current = decode(prefs, termId)
            val orphan = resolveCourseNotes(courses, current).orphans.singleOrNull {
                it.anchor.courseId == anchorId && it.updatedAt == updatedAt
            } ?: return@edit
            prefs[notesKey(termId)] = json.encodeToString(serializer, current.filterNot { it === orphan })
            removed = true
        }
        return removed
    }

    override suspend fun reconcile(courses: List<CourseItem>) {
        if (courses.isEmpty()) return
        val termId = termProfileRepository?.activeTermId().orEmpty()
        store.edit { prefs ->
            val current = decode(prefs, termId)
            if (current.isEmpty()) return@edit
            val updated = reconcileCourseNotes(courses, current)
            if (updated == current) return@edit
            prefs[notesKey(termId)] = json.encodeToString(serializer, updated)
        }
    }

    suspend fun exportBackupSnapshot(): PreferencesStoreSnapshot =
        store.exportSnapshot(AppBackupStores.COURSE_NOTES)

    suspend fun restoreBackupSnapshot(snapshot: PreferencesStoreSnapshot) {
        store.restoreSnapshot(snapshot)
    }

    private fun decode(prefs: Preferences, termId: String): List<CourseNote> =
        notes.decodeOrNull(prefs[notesKey(termId)]).orEmpty()

    private fun notesKey(termId: String) =
        stringPreferencesKey(if (termId.isBlank()) "course_notes_json" else "course_notes_json__$termId")
}
