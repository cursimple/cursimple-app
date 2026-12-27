package com.x500x.cursimple.app

import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.produceState
import androidx.compose.ui.platform.LocalContext
import com.x500x.cursimple.core.plugin.install.InstalledPluginRecord
import com.x500x.cursimple.core.plugin.storage.PluginFileStore
import com.x500x.cursimple.core.plugin.ui.PluginUiSchema
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Display declarations follow installed packages, independently of importing a timetable. */
@Composable
internal fun rememberPluginTimetableRowDefinitions(records: List<InstalledPluginRecord>): State<Map<String, PluginUiSchema>> {
    val context = LocalContext.current.applicationContext
    return produceState<Map<String, PluginUiSchema>>(emptyMap(), records) {
        value = if (records.isEmpty()) emptyMap() else withContext(Dispatchers.IO) {
            val files = PluginFileStore(context)
            records.filterNot { it.isExtension }.sortedByDescending { it.versionCode }.distinctBy { it.pluginId }
                .associate { record -> record.pluginId to runCatching {
                    files.loadUiSchema(record)
                }.getOrDefault(PluginUiSchema()) }
        }
    }
}
