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
        val MANIFEST_URL = stringPreferencesKey("model_manifest_url")
        val CARE_NOTIFICATIONS = booleanPreferencesKey("care_notifications")
        val PROXY_URL = stringPreferencesKey("plantnet_proxy_url")
        val ONBOARDING_DONE = booleanPreferencesKey("onboarding_done")
    }

    val settings: Flow<AppSettings> = context.dataStore.data.map { prefs ->
        AppSettings(
            darkTheme = prefs[Keys.DARK],
            hasPlantNetKey = !prefs[Keys.PLANTNET_KEY].isNullOrBlank(),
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
            if (key.isBlank()) prefs.remove(Keys.PLANTNET_KEY)
            else prefs[Keys.PLANTNET_KEY] = SecureStore.encrypt(key.trim())
        }
    }

    suspend fun plantNetKey(): String? {
        val stored = context.dataStore.data.first()[Keys.PLANTNET_KEY] ?: return null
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

