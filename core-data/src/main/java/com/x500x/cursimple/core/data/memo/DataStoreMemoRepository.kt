package com.x500x.cursimple.core.data.memo

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.x500x.cursimple.core.data.AppBackupStores
import com.x500x.cursimple.core.data.SnapshotDecoder
import com.x500x.cursimple.core.data.compactStoreJson
import com.x500x.cursimple.core.data.PreferencesStoreSnapshot
import com.x500x.cursimple.core.data.exportSnapshot
import com.x500x.cursimple.core.data.restoreSnapshot
import com.x500x.cursimple.core.kernel.model.MemoNote
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json

private val Context.memoDataStore: DataStore<Preferences> by preferencesDataStore(
    name = AppBackupStores.MEMOS,
)

class DataStoreMemoRepository(
    context: Context,
    private val json: Json = compactStoreJson,
) : MemoRepository {

    private val store = context.applicationContext.memoDataStore
    private val serializer = ListSerializer(MemoNote.serializer())
    private val notes = SnapshotDecoder(json, serializer)

    override val notesFlow: Flow<List<MemoNote>> = store.data.map(::decode).flowOn(Dispatchers.Default)

    override suspend fun upsert(note: MemoNote) {
        store.edit { prefs ->
            val current = decode(prefs)
            val next = if (current.any { it.id == note.id }) {
                current.map { if (it.id == note.id) note else it }
            } else {
                current + note
            }
            prefs[KEY_NOTES] = json.encodeToString(serializer, next)
        }
    }

    override suspend fun remove(noteId: String) {
        editNote(noteId) { null }
    }

    /** Transform only the current record. Null deletes it. */
    suspend fun editNote(noteId: String, change: (MemoNote) -> MemoNote?): MemoNote? {
        var result: MemoNote? = null
        store.edit { prefs ->
            val current = decode(prefs)
            val original = current.firstOrNull { it.id == noteId } ?: return@edit
            val updated = change(original)
            if (updated != original) {
                prefs[KEY_NOTES] = json.encodeToString(serializer, current.mapNotNull { if (it.id == noteId) updated else it })
            }
            result = updated ?: original
        }
        return result
    }

    /** Read and complete in one transaction, preserving current metadata and other notes. */
    suspend fun completeTodo(noteId: String, lineIndex: Int?, expectedRevision: String): Boolean {
        var changed = false
        store.edit { prefs ->
            val current = decode(prefs)
            val note = current.firstOrNull { it.id == noteId } ?: return@edit
            val completed = completedMemoTodo(note, lineIndex, expectedRevision, System.currentTimeMillis())
                ?: return@edit
            prefs[KEY_NOTES] = json.encodeToString(serializer, current.map { if (it.id == noteId) completed else it })
            changed = true
        }
        return changed
    }

    suspend fun saveTodoEdit(original: MemoNote, lineIndex: Int?, draft: MemoTodoEditDraft): MemoTodoEditResult {
        var result = MemoTodoEditResult.Missing
        store.edit { prefs ->
            val current = decode(prefs)
            val latest = current.firstOrNull { it.id == original.id } ?: return@edit
            val edited = editedMemoTodo(latest, original, lineIndex, draft, System.currentTimeMillis())
            if (edited == null) { result = MemoTodoEditResult.Conflict; return@edit }
            prefs[KEY_NOTES] = json.encodeToString(serializer, current.map { if (it.id == original.id) edited else it })
            result = MemoTodoEditResult.Saved
        }
        return result
    }

    override suspend fun importNotes(notes: List<MemoNote>): Int {
        var added = 0
        store.edit { prefs ->
            val current = decode(prefs)
            val ids = current.mapTo(mutableSetOf()) { it.id }
            val incoming = notes.filter { ids.add(it.id) }
            added = incoming.size
            if (incoming.isNotEmpty()) prefs[KEY_NOTES] = json.encodeToString(serializer, current + incoming)
        }
        return added
    }

    suspend fun exportBackupSnapshot(): PreferencesStoreSnapshot =
        store.exportSnapshot(AppBackupStores.MEMOS)

    suspend fun restoreBackupSnapshot(snapshot: PreferencesStoreSnapshot) {
        store.restoreSnapshot(snapshot)
    }

    private fun decode(prefs: Preferences): List<MemoNote> =
        notes.decodeOrNull(prefs[KEY_NOTES]).orEmpty()

    private companion object {
        val KEY_NOTES = stringPreferencesKey("memo_notes_json")
    }
}
