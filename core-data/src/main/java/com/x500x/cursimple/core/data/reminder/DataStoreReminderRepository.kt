package com.x500x.cursimple.core.data.reminder

import android.content.Context
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import androidx.datastore.preferences.core.edit
import com.x500x.cursimple.core.data.AppBackupStores
import com.x500x.cursimple.core.data.SnapshotDecoder
import com.x500x.cursimple.core.data.storeJson
import com.x500x.cursimple.core.data.PreferencesStoreSnapshot
import com.x500x.cursimple.core.data.exportSnapshot
import com.x500x.cursimple.core.data.restoreSnapshot
import com.x500x.cursimple.core.reminder.ReminderRepository
import com.x500x.cursimple.core.reminder.model.ReminderAlarmBackend
import com.x500x.cursimple.core.reminder.model.ReminderCustomOccupancy
import com.x500x.cursimple.core.reminder.model.ReminderRule
import com.x500x.cursimple.core.reminder.model.SystemAlarmRecord
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

private val Context.reminderStore by preferencesDataStore(name = "reminder_store")

class DataStoreReminderRepository(
    context: Context,
    private val json: Json = storeJson,
) : ReminderRepository {
    private val store = context.applicationContext.reminderStore
    private val rules = SnapshotDecoder(json, ListSerializer(ReminderRule.serializer()))
    private val occupancies = SnapshotDecoder(json, ListSerializer(ReminderCustomOccupancy.serializer()))
    private val alarms = SnapshotDecoder(json, ListSerializer(SystemAlarmRecord.serializer()))

    override val reminderRulesFlow = records(KEY_REMINDER_RULES, rules)
    override val customOccupanciesFlow = records(KEY_CUSTOM_OCCUPANCIES, occupancies)
    override val systemAlarmRecordsFlow = records(KEY_SYSTEM_ALARM_RECORDS, alarms)

    private fun <T> records(key: Preferences.Key<String>, decoder: SnapshotDecoder<List<T>>): Flow<List<T>> =
        store.data.map { it[key] }.distinctUntilChanged()
            .map { raw -> raw?.let(decoder::decode).orEmpty() }
            .flowOn(Dispatchers.Default)

    override suspend fun getReminderRules(): List<ReminderRule> = reminderRulesFlow.first()

    override suspend fun saveReminderRule(rule: ReminderRule) {
        store.edit { preferences ->
            val current = preferences.decodeReminderRules()
            val next = current
                .filterNot { it.ruleId == rule.ruleId }
                .plus(rule)
                .sortedBy { it.createdAt }
            preferences[KEY_REMINDER_RULES] = json.encodeToString(
                ListSerializer(ReminderRule.serializer()),
                next,
            )
        }
    }

    override suspend fun removeReminderRule(ruleId: String) {
        store.edit { preferences ->
            val next = preferences.decodeReminderRules().filterNot { it.ruleId == ruleId }
            preferences[KEY_REMINDER_RULES] = json.encodeToString(
                ListSerializer(ReminderRule.serializer()),
                next,
            )
        }
    }

    override suspend fun getCustomOccupancies(pluginId: String?): List<ReminderCustomOccupancy> {
        val occupancies = customOccupanciesFlow.first()
        return pluginId?.let { id -> occupancies.filter { it.pluginId == id } } ?: occupancies
    }

    override suspend fun saveCustomOccupancy(occupancy: ReminderCustomOccupancy) {
        store.edit { preferences ->
            val next = preferences.decodeCustomOccupancies()
                .filterNot { it.occupancyId == occupancy.occupancyId }
                .plus(occupancy)
                .sortedBy { it.createdAt }
            preferences[KEY_CUSTOM_OCCUPANCIES] = json.encodeToString(
                ListSerializer(ReminderCustomOccupancy.serializer()),
                next,
            )
        }
    }

    override suspend fun removeCustomOccupancy(occupancyId: String) {
        store.edit { preferences ->
            val next = preferences.decodeCustomOccupancies().filterNot { it.occupancyId == occupancyId }
            preferences[KEY_CUSTOM_OCCUPANCIES] = json.encodeToString(
                ListSerializer(ReminderCustomOccupancy.serializer()),
                next,
            )
        }
    }

    override suspend fun getSystemAlarmRecords(): List<SystemAlarmRecord> = systemAlarmRecordsFlow.first()

    override suspend fun saveSystemAlarmRecord(record: SystemAlarmRecord) {
        store.edit { preferences ->
            val next = preferences.decodeSystemAlarmRecords()
                .filterNot { it.alarmKey == record.alarmKey && it.backend == record.backend }
                .plus(record)
                .sortedBy { it.triggerAtMillis }
            preferences[KEY_SYSTEM_ALARM_RECORDS] = json.encodeToString(
                ListSerializer(SystemAlarmRecord.serializer()),
                next,
            )
        }
    }

    override suspend fun removeSystemAlarmRecord(alarmKey: String, backend: ReminderAlarmBackend?) {
        store.edit { preferences ->
            val next = preferences.decodeSystemAlarmRecords().filterNot {
                it.alarmKey == alarmKey && (backend == null || it.backend == backend)
            }
            preferences[KEY_SYSTEM_ALARM_RECORDS] = json.encodeToString(
                ListSerializer(SystemAlarmRecord.serializer()),
                next,
            )
        }
    }

    override suspend fun removeSystemAlarmRecordsForRule(ruleId: String) {
        store.edit { preferences ->
            val next = preferences.decodeSystemAlarmRecords().filterNot { it.ruleId == ruleId }
            preferences[KEY_SYSTEM_ALARM_RECORDS] = json.encodeToString(
                ListSerializer(SystemAlarmRecord.serializer()),
                next,
            )
        }
    }

    override suspend fun clearSystemAlarmRecords() {
        store.edit { preferences ->
            preferences[KEY_SYSTEM_ALARM_RECORDS] = json.encodeToString(
                ListSerializer(SystemAlarmRecord.serializer()),
                emptyList(),
            )
        }
    }

    override suspend fun clearSystemAlarmRecordsBefore(cutoffMillis: Long) {
        store.edit { preferences ->
            val next = preferences.decodeSystemAlarmRecords()
                .filterNot { it.triggerAtMillis < cutoffMillis }
            preferences[KEY_SYSTEM_ALARM_RECORDS] = json.encodeToString(
                ListSerializer(SystemAlarmRecord.serializer()),
                next,
            )
        }
    }

    suspend fun exportBackupSnapshot(): PreferencesStoreSnapshot =
        store.exportSnapshot(AppBackupStores.REMINDERS)

    suspend fun restoreBackupSnapshot(snapshot: PreferencesStoreSnapshot) {
        store.restoreSnapshot(snapshot)
    }

    private companion object {
        val KEY_REMINDER_RULES = stringPreferencesKey("reminder_rules")
        val KEY_CUSTOM_OCCUPANCIES = stringPreferencesKey("custom_occupancies")
        val KEY_SYSTEM_ALARM_RECORDS = stringPreferencesKey("system_alarm_records")
    }

    private fun Preferences.decodeReminderRules() = this[KEY_REMINDER_RULES]?.let(rules::decode).orEmpty()

    private fun Preferences.decodeCustomOccupancies() = this[KEY_CUSTOM_OCCUPANCIES]?.let(occupancies::decode).orEmpty()

    private fun Preferences.decodeSystemAlarmRecords() = this[KEY_SYSTEM_ALARM_RECORDS]?.let(alarms::decode).orEmpty()
}
