package com.x500x.cursimple.app

import androidx.test.platform.app.InstrumentationRegistry
import com.x500x.cursimple.app.ai.AiChatChannel
import com.x500x.cursimple.app.ai.AiChatChannelPreferences
import com.x500x.cursimple.app.ai.AiChatChannelStore
import com.x500x.cursimple.app.ai.AiChatChannels
import com.x500x.cursimple.app.ai.AiImportConfig
import com.x500x.cursimple.core.data.DataStoreUserPreferencesRepository
import com.x500x.cursimple.core.data.USER_PREFERENCES_CREDENTIAL_KEYS
import java.io.File
import java.util.UUID
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CredentialStorageTest {
    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext

    @Test fun legacyChannelsMigrateAndCorruptDataNeverSelectsAnotherProvider() = runBlocking {
        val file = File(context.cacheDir, UUID.randomUUID().toString())
        val token = UUID.randomUUID().toString()
        val config = AiImportConfig("https://test.invalid/v1", token, "model")
        val draft = AiChatChannelPreferences(listOf(AiChatChannel("one", "Private", config)), "one")
        try {
            file.writeText(Json.encodeToString(draft))
            val store = AiChatChannelStore(file)
            assertEquals(draft, store.read())
            assertFalse(file.readText().contains(token))
            assertFalse(draft.toString().contains(token))
            assertEquals(draft, AiChatChannelStore(file).read())
            val encrypted = file.readBytes()
            file.writeBytes(encrypted.copyOf(encrypted.size - 1))
            val channels = AiChatChannels(store)
            channels.load()
            assertTrue(channels.loadFailed)
            channels.save(AiChatChannelPreferences())
            assertEquals(encrypted.size - 1L, file.length())
            file.writeBytes(encrypted)
            channels.retry()
            assertFalse(channels.loadFailed)
            assertEquals(draft, channels.preferences)
        } finally {
            file.delete()
        }
    }

    @Test fun preferenceCredentialsSurviveReopenButNotExportOrProviderReplacement() = runBlocking {
        val repository = DataStoreUserPreferencesRepository(context)
        val before = repository.preferencesFlow.first()
        val ai = UUID.randomUUID().toString()
        val dav = UUID.randomUUID().toString()
        try {
            repository.setAiImportSettings("https://model.invalid", ai, "model", 90)
            repository.setWebDavSettings("https://files.invalid/", "student", dav)
            val snapshot = repository.exportBackupSnapshot()
            assertTrue(snapshot.entries.none { it.name in USER_PREFERENCES_CREDENTIAL_KEYS })
            val file = File(context.filesDir, "datastore/user_preferences.preferences_pb")
            val raw = file.readBytes().decodeToString()
            assertFalse(raw.contains(ai) || raw.contains(dav))
            repository.restoreBackupSnapshot(snapshot.copy(entries = snapshot.entries.map {
                if (it.name == "ai_import_api_url" || it.name == "webdav_url") it.copy(stringValue = "https://other.invalid") else it
            }))
            val reopened = DataStoreUserPreferencesRepository(context).preferencesFlow.first()
            assertEquals("https://model.invalid", reopened.aiImportApiUrl)
            assertEquals("https://files.invalid/", reopened.webDavUrl)
            assertTrue(reopened.aiImportApiKey == ai && reopened.webDavPassword == dav)
            assertFalse(reopened.toString().contains(ai) || reopened.toString().contains(dav))
            repository.setAiImportSettings("", "", "", 90)
            repository.setWebDavSettings("", "", "")
            val cleared = repository.preferencesFlow.first()
            assertTrue(cleared.aiImportApiKey.isEmpty() && cleared.webDavPassword.isEmpty())
        } finally {
            repository.setAiImportSettings(before.aiImportApiUrl, before.aiImportApiKey, before.aiImportModel, before.aiImportTimeoutSeconds)
            repository.setWebDavSettings(before.webDavUrl, before.webDavUsername, before.webDavPassword)
        }
    }
}
