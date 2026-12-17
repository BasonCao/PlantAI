package com.basoncao.plantai.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.dataStore by preferencesDataStore(name = "plantai_settings")

data class AppSettings(
    /** null = follow system. */
    val darkTheme: Boolean? = null,
    val hasPlantNetKey: Boolean = false,
    /** Masked Pl@ntNet key label, null when no key is saved. */
    val plantNetKeyMask: String? = null,
    /** Last-known health of the saved Pl@ntNet key. */
    val plantNetKeyStatus: KeyStatus = KeyStatus(),
    /** Masked labels of saved Gemini keys, e.g. "••••a1b2". */
    val geminiKeyMasks: List<String> = emptyList(),
    /** Per-key health, aligned by index with [geminiKeyMasks]. */
    val geminiKeyStatuses: List<KeyStatus> = emptyList(),
    /** Masked Perenual key label, null when no key is saved. */
    val perenualKeyMask: String? = null,
    /** Last-known health of the saved Perenual key. */
    val perenualKeyStatus: KeyStatus = KeyStatus(),
    val modelManifestUrl: String = "",
    val careNotifications: Boolean = true,
    val plantNetProxyUrl: String = "",
    /** null while DataStore has not loaded yet (avoids flashing onboarding). */
    val onboardingDone: Boolean? = null
)

class SettingsStore(private val context: Context) {
    private object Keys {
        val DARK = booleanPreferencesKey("dark_theme")
        val PLANTNET_KEY = stringPreferencesKey("plantnet_key_enc")
        val GEMINI_KEYS = stringPreferencesKey("gemini_keys_enc")
        val GEMINI_LAST_GOOD = androidx.datastore.preferences.core.intPreferencesKey("gemini_last_good_key")
        val PERENUAL_KEY = stringPreferencesKey("perenual_key_enc")
        // Key health only (kind + timestamp, never the key value),
        // so plain preferences are fine; not part of the backup.
        val PLANTNET_KEY_STATUS =
            stringPreferencesKey("plantnet_key_status")
        val GEMINI_KEY_STATUSES =
            stringPreferencesKey("gemini_key_statuses")
        val PERENUAL_KEY_STATUS =
            stringPreferencesKey("perenual_key_status")
        val MANIFEST_URL = stringPreferencesKey("model_manifest_url")
        val CARE_NOTIFICATIONS = booleanPreferencesKey("care_notifications")
        val PROXY_URL = stringPreferencesKey("plantnet_proxy_url")
        val ONBOARDING_DONE = booleanPreferencesKey("onboarding_done")
    }

    val settings: Flow<AppSettings> = context.dataStore.data.map { prefs ->
        val geminiKeys = decodeGeminiKeys(prefs[Keys.GEMINI_KEYS])
        AppSettings(
            darkTheme = prefs[Keys.DARK],
            hasPlantNetKey = !prefs[Keys.PLANTNET_KEY].isNullOrBlank(),
            plantNetKeyMask = prefs[Keys.PLANTNET_KEY]
                ?.takeIf { it.isNotBlank() }
                ?.let { SecureStore.decrypt(it) }
                ?.let { com.basoncao.plantai.network.GeminiTranslation.maskKey(it) },
            plantNetKeyStatus =
                KeyStatusLogic.decode(prefs[Keys.PLANTNET_KEY_STATUS]),
            geminiKeyMasks = geminiKeys
                .map { com.basoncao.plantai.network.GeminiTranslation.maskKey(it) },
            geminiKeyStatuses = KeyStatusLogic.align(
                KeyStatusLogic.decodeList(prefs[Keys.GEMINI_KEY_STATUSES]),
                geminiKeys.size
            ),
            perenualKeyMask = prefs[Keys.PERENUAL_KEY]
                ?.takeIf { it.isNotBlank() }
                ?.let { SecureStore.decrypt(it) }
                ?.let { com.basoncao.plantai.network.GeminiTranslation.maskKey(it) },
            perenualKeyStatus =
                KeyStatusLogic.decode(prefs[Keys.PERENUAL_KEY_STATUS]),
            modelManifestUrl = prefs[Keys.MANIFEST_URL] ?: "",
            careNotifications = prefs[Keys.CARE_NOTIFICATIONS] ?: true,
            plantNetProxyUrl = prefs[Keys.PROXY_URL] ?: com.basoncao.plantai.BuildConfig.PLANTNET_PROXY_URL,
            onboardingDone = prefs[Keys.ONBOARDING_DONE] ?: false
        )
    }

    suspend fun setDarkTheme(value: Boolean?) {
        context.dataStore.edit { prefs ->
            if (value == null) prefs.remove(Keys.DARK) else prefs[Keys.DARK] = value
        }
    }

    /** Stores the key encrypted with Android Keystore; never in plain text. */
    suspend fun setPlantNetKey(key: String) {
        context.dataStore.edit { prefs ->
            if (key.isBlank()) {
                prefs.remove(Keys.PLANTNET_KEY)
                prefs.remove(Keys.PLANTNET_KEY_STATUS)
            } else {
                val existing = prefs[Keys.PLANTNET_KEY]
                    ?.let { SecureStore.decrypt(it) }
                // A different key starts as "Chưa dùng"; re-saving the
                // same key keeps its recorded health.
                if (existing != key.trim()) {
                    prefs.remove(Keys.PLANTNET_KEY_STATUS)
                }
                prefs[Keys.PLANTNET_KEY] = SecureStore.encrypt(key.trim())
            }
        }
    }

    /** Record the outcome of a real Pl@ntNet call with the saved key. */
    suspend fun recordPlantNetKeyStatus(kind: KeyStatusKind) {
        context.dataStore.edit { prefs ->
            if (!prefs[Keys.PLANTNET_KEY].isNullOrBlank()) {
                prefs[Keys.PLANTNET_KEY_STATUS] = KeyStatusLogic.encode(
                    KeyStatus(kind, System.currentTimeMillis())
                )
            }
        }
    }

    suspend fun plantNetKey(): String? {
        val stored = context.dataStore.data.first()[Keys.PLANTNET_KEY] ?: return null
        return SecureStore.decrypt(stored)
    }

    /**
     * Gemini keys are stored as one JSON array encrypted with Android
     * Keystore, exactly like the Pl@ntNet key. They never enter the
     * JSON backup, logs or saved state.
     */
    suspend fun addGeminiKey(key: String) {
        val trimmed = key.trim()
        if (trimmed.isBlank()) return
        context.dataStore.edit { prefs ->
            val keys = decodeGeminiKeys(prefs[Keys.GEMINI_KEYS])
            if (trimmed !in keys) {
                prefs[Keys.GEMINI_KEYS] =
                    SecureStore.encrypt(encodeGeminiKeys(keys + trimmed))
                val statuses = KeyStatusLogic.align(
                    KeyStatusLogic.decodeList(
                        prefs[Keys.GEMINI_KEY_STATUSES]
                    ),
                    keys.size
                )
                prefs[Keys.GEMINI_KEY_STATUSES] =
                    KeyStatusLogic.encodeList(statuses + KeyStatus())
            }
        }
    }

    suspend fun removeGeminiKey(index: Int) {
        context.dataStore.edit { prefs ->
            val allKeys = decodeGeminiKeys(prefs[Keys.GEMINI_KEYS])
            val keys = allKeys.filterIndexed { i, _ -> i != index }
            if (keys.isEmpty()) prefs.remove(Keys.GEMINI_KEYS)
            else prefs[Keys.GEMINI_KEYS] =
                SecureStore.encrypt(encodeGeminiKeys(keys))
            // The deleted key's status goes with it.
            val statuses = KeyStatusLogic.align(
                KeyStatusLogic.decodeList(prefs[Keys.GEMINI_KEY_STATUSES]),
                allKeys.size
            ).filterIndexed { i, _ -> i != index }
            if (statuses.isEmpty()) prefs.remove(Keys.GEMINI_KEY_STATUSES)
            else prefs[Keys.GEMINI_KEY_STATUSES] =
                KeyStatusLogic.encodeList(statuses)
            val lastGood = prefs[Keys.GEMINI_LAST_GOOD] ?: 0
            prefs[Keys.GEMINI_LAST_GOOD] =
                lastGood.coerceIn(0, maxOf(0, keys.lastIndex))
        }
    }

    suspend fun geminiKeys(): List<String> =
        decodeGeminiKeys(context.dataStore.data.first()[Keys.GEMINI_KEYS])

    /** Index of the key that translated successfully most recently. */
    suspend fun geminiLastGoodKeyIndex(): Int =
        context.dataStore.data.first()[Keys.GEMINI_LAST_GOOD] ?: 0

    suspend fun setGeminiLastGoodKeyIndex(index: Int) {
        context.dataStore.edit { it[Keys.GEMINI_LAST_GOOD] = index }
    }

    /** Record the outcome of a real Gemini call with key [index]. */
    suspend fun recordGeminiKeyStatus(index: Int, kind: KeyStatusKind) {
        context.dataStore.edit { prefs ->
            val keys = decodeGeminiKeys(prefs[Keys.GEMINI_KEYS])
            if (index !in keys.indices) return@edit
            val statuses = KeyStatusLogic.align(
                KeyStatusLogic.decodeList(prefs[Keys.GEMINI_KEY_STATUSES]),
                keys.size
            ).toMutableList()
            statuses[index] =
                KeyStatus(kind, System.currentTimeMillis())
            prefs[Keys.GEMINI_KEY_STATUSES] =
                KeyStatusLogic.encodeList(statuses)
        }
    }

    /**
     * Perenual key, encrypted with Android Keystore like the other
     * API keys. Never in the JSON backup, logs or saved state.
     */
    suspend fun setPerenualKey(key: String) {
        context.dataStore.edit { prefs ->
            if (key.isBlank()) {
                prefs.remove(Keys.PERENUAL_KEY)
                prefs.remove(Keys.PERENUAL_KEY_STATUS)
            } else {
                val existing = prefs[Keys.PERENUAL_KEY]
                    ?.let { SecureStore.decrypt(it) }
                if (existing != key.trim()) {
                    prefs.remove(Keys.PERENUAL_KEY_STATUS)
                }
                prefs[Keys.PERENUAL_KEY] =
                    SecureStore.encrypt(key.trim())
            }
        }
    }

    /** Record the outcome of a real Perenual call with the saved key. */
    suspend fun recordPerenualKeyStatus(kind: KeyStatusKind) {
        context.dataStore.edit { prefs ->
            if (!prefs[Keys.PERENUAL_KEY].isNullOrBlank()) {
                prefs[Keys.PERENUAL_KEY_STATUS] = KeyStatusLogic.encode(
                    KeyStatus(kind, System.currentTimeMillis())
                )
            }
        }
    }

    suspend fun perenualKey(): String? {
        val stored = context.dataStore.data.first()[Keys.PERENUAL_KEY]
            ?: return null
        return SecureStore.decrypt(stored)
    }

    suspend fun setModelManifestUrl(url: String) {
        context.dataStore.edit { it[Keys.MANIFEST_URL] = url.trim() }
    }

    suspend fun setPlantNetProxyUrl(url: String) {
        context.dataStore.edit { it[Keys.PROXY_URL] = url.trim() }
    }

    suspend fun plantNetProxyUrl(): String =
        context.dataStore.data.first()[Keys.PROXY_URL] ?: com.basoncao.plantai.BuildConfig.PLANTNET_PROXY_URL

    suspend fun setOnboardingDone(done: Boolean) {
        context.dataStore.edit { it[Keys.ONBOARDING_DONE] = done }
    }

    suspend fun setCareNotifications(enabled: Boolean) {
        context.dataStore.edit { it[Keys.CARE_NOTIFICATIONS] = enabled }
    }
}




private fun encodeGeminiKeys(keys: List<String>): String =
    kotlinx.serialization.json.buildJsonArray {
        keys.forEach { add(kotlinx.serialization.json.JsonPrimitive(it)) }
    }.toString()

private fun decodeGeminiKeys(stored: String?): List<String> {
    if (stored.isNullOrBlank()) return emptyList()
    val plain = SecureStore.decrypt(stored) ?: return emptyList()
    return runCatching {
        kotlinx.serialization.json.Json.parseToJsonElement(plain)
            .let { it as kotlinx.serialization.json.JsonArray }
            .mapNotNull {
                (it as? kotlinx.serialization.json.JsonPrimitive)?.content
            }
            .filter { it.isNotBlank() }
    }.getOrDefault(emptyList())
}
