package com.x500x.cursimple.core.data

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.datastore.core.DataMigration
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException
import java.security.GeneralSecurityException
import java.security.KeyStore
import java.security.ProviderException
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** Versioned, device-local records. Authenticate the purpose as well as the contents. */
object DeviceCredentials {
    private const val ALIAS = "cursimple_device_credentials_v1"
    private const val VERSION: Byte = 1
    private const val IV_SIZE = 12
    private const val TAG_BITS = 128
    private val key: SecretKey by lazy {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        store.getKey(ALIAS, null) as? SecretKey ?: KeyGenerator.getInstance(
            KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore",
        ).apply {
            init(KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).setKeySize(256).build())
        }.generateKey()
    }

    fun seal(purpose: String, bytes: ByteArray): ByteArray {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key)
        cipher.updateAAD(purpose.encodeToByteArray())
        val iv = cipher.iv
        check(iv.size == IV_SIZE)
        return byteArrayOf(VERSION) + iv + cipher.doFinal(bytes)
    }

    fun open(purpose: String, bytes: ByteArray): ByteArray {
        require(bytes.size >= 1 + IV_SIZE + TAG_BITS / 8 && bytes[0] == VERSION)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(TAG_BITS, bytes, 1, IV_SIZE))
        cipher.updateAAD(purpose.encodeToByteArray())
        return cipher.doFinal(bytes, 1 + IV_SIZE, bytes.size - 1 - IV_SIZE)
    }
}

internal class CredentialPreference(val name: String, vararg val binding: String) {
    private val legacy = stringPreferencesKey(name)
    private val encrypted = stringPreferencesKey("${name}_encrypted_v1")
    val keys = setOf(legacy.name, encrypted.name)
    private val fields = binding.map(::stringPreferencesKey)
    private fun purpose(prefs: Preferences) = fields.joinToString("\u0000", prefix = "$name\u0000") { prefs[it].orEmpty() }

    fun hasLegacy(prefs: Preferences) = legacy in prefs

    fun migrate(prefs: MutablePreferences) {
        val value = prefs[legacy] ?: return
        if (encrypted in prefs) prefs.remove(legacy) else save(prefs, value)
    }

    fun save(prefs: MutablePreferences, value: String) {
        if (value.isEmpty()) return remove(prefs)
        val bytes = DeviceCredentials.seal(purpose(prefs), value.encodeToByteArray())
        prefs[encrypted] = Base64.encodeToString(bytes, Base64.NO_WRAP)
        prefs.remove(legacy)
    }

    fun remove(prefs: MutablePreferences) {
        prefs.remove(legacy)
        prefs.remove(encrypted)
        cached = null
    }

    // Widget and notification collectors share the same settings. Avoid repeat Keystore calls.
    private class Cached(val encoded: String, val purpose: String, val value: String)
    @Volatile private var cached: Cached? = null

    suspend fun read(prefs: Preferences): String {
        val encoded = prefs[encrypted] ?: return ""
        val purpose = purpose(prefs)
        cached?.takeIf { it.encoded == encoded && it.purpose == purpose }?.let { return it.value }
        return withContext(Dispatchers.IO) {
            val value = try {
                DeviceCredentials.open(purpose, Base64.decode(encoded, Base64.NO_WRAP)).decodeToString()
            } catch (_: GeneralSecurityException) {
                return@withContext ""
            } catch (_: ProviderException) {
                return@withContext ""
            } catch (_: IllegalArgumentException) {
                return@withContext ""
            } catch (_: IOException) {
                return@withContext ""
            }
            cached = Cached(encoded, purpose, value)
            value
        }
    }
}

internal val aiKeyPreference = CredentialPreference(AI_IMPORT_API_KEY_PREFERENCE_KEY, "ai_import_api_url")
internal val webDavPreference = CredentialPreference(WEBDAV_PASSWORD_PREFERENCE_KEY, "webdav_url", "webdav_username")
internal val deviceSecrets = listOf(aiKeyPreference, webDavPreference)

internal object CredentialMigration : DataMigration<Preferences> {
    override suspend fun shouldMigrate(currentData: Preferences) = deviceSecrets.any { it.hasLegacy(currentData) }

    override suspend fun migrate(currentData: Preferences): Preferences {
        // Keep the original record for a later launch if the device key is temporarily unavailable.
        return try {
            currentData.toMutablePreferences().also { prefs -> deviceSecrets.forEach { it.migrate(prefs) } }
        } catch (_: GeneralSecurityException) {
            currentData
        } catch (_: ProviderException) {
            currentData
        } catch (_: IOException) {
            currentData
        }
    }

    override suspend fun cleanUp() = Unit // Legacy fields are removed in the same transaction.
}
