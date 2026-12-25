package com.hrk.myfinance.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.settingsDataStore: DataStore<Preferences> by preferencesDataStore(name = "myfinance_settings")

data class AppSettings(
    val lanUrl: String = DEFAULT_LAN_URL,
    val tailscaleUrl: String = DEFAULT_TAILSCALE_URL,
    val activeServerMode: String = SERVER_MODE_LAN,
    val activeDb: String = DEFAULT_DB,
    val deviceKey: String = "",
    val deviceName: String = "",
    val themeMode: String = "system",
) {
    val activeBaseUrl: String
        get() {
            val chosen = if (activeServerMode == SERVER_MODE_TAILSCALE) tailscaleUrl else lanUrl
            return normalizeBaseUrl(chosen.ifBlank { lanUrl })
        }

    companion object {
        const val DEFAULT_LAN_URL = "http://192.168.1.10:8000"
        const val DEFAULT_TAILSCALE_URL = "http://100.93.19.92:8000"
        const val SERVER_MODE_LAN = "lan"
        const val SERVER_MODE_TAILSCALE = "tailscale"
        const val DEFAULT_DB = "custom_quicken_fy26_27"
        const val SECONDARY_DB = "custom_quicken"

        fun normalizeBaseUrl(raw: String): String {
            val trimmed = raw.trim().trimEnd('/')
            if (trimmed.isEmpty()) return DEFAULT_LAN_URL
            return if (trimmed.startsWith("http://") || trimmed.startsWith("https://")) {
                trimmed
            } else {
                "http://$trimmed"
            }
        }
    }
}

class SettingsDataStore(private val context: Context) {
    private object Keys {
        val LAN_URL = stringPreferencesKey("lan_url")
        val TAILSCALE_URL = stringPreferencesKey("tailscale_url")
        val ACTIVE_SERVER_MODE = stringPreferencesKey("active_server_mode")
        val ACTIVE_DB = stringPreferencesKey("active_db")
        val DEVICE_KEY = stringPreferencesKey("device_key")
        val DEVICE_NAME = stringPreferencesKey("device_name")
        val THEME_MODE = stringPreferencesKey("theme_mode")
    }

    val settingsFlow: Flow<AppSettings> = context.settingsDataStore.data.map { prefs ->
        AppSettings(
            lanUrl = prefs[Keys.LAN_URL] ?: AppSettings.DEFAULT_LAN_URL,
            tailscaleUrl = prefs[Keys.TAILSCALE_URL] ?: AppSettings.DEFAULT_TAILSCALE_URL,
            activeServerMode = prefs[Keys.ACTIVE_SERVER_MODE] ?: AppSettings.SERVER_MODE_LAN,
            activeDb = prefs[Keys.ACTIVE_DB] ?: AppSettings.DEFAULT_DB,
            deviceKey = prefs[Keys.DEVICE_KEY] ?: "",
            deviceName = prefs[Keys.DEVICE_NAME] ?: "",
            themeMode = prefs[Keys.THEME_MODE] ?: "system",
        )
    }

    suspend fun current(): AppSettings = settingsFlow.first()

    suspend fun updateServerUrls(lanUrl: String, tailscaleUrl: String, activeMode: String) {
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.LAN_URL] = AppSettings.normalizeBaseUrl(lanUrl)
            prefs[Keys.TAILSCALE_URL] = AppSettings.normalizeBaseUrl(tailscaleUrl)
            prefs[Keys.ACTIVE_SERVER_MODE] = activeMode
        }
    }

    suspend fun setActiveServerMode(mode: String) {
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.ACTIVE_SERVER_MODE] = mode
        }
    }

    suspend fun setActiveDb(dbName: String) {
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.ACTIVE_DB] = dbName
        }
    }

    suspend fun setDeviceAuth(deviceKey: String, deviceName: String) {
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.DEVICE_KEY] = deviceKey.trim()
            prefs[Keys.DEVICE_NAME] = deviceName.trim()
        }
    }

    suspend fun clearDeviceAuth() {
        context.settingsDataStore.edit { prefs ->
            prefs.remove(Keys.DEVICE_KEY)
            prefs.remove(Keys.DEVICE_NAME)
        }
    }

    suspend fun setThemeMode(mode: String) {
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.THEME_MODE] = mode
        }
    }

    suspend fun setPortfolioSyncMeta(dbName: String, timestampMs: Long, xirr: Double?) {
        context.settingsDataStore.edit { prefs ->
            prefs[androidx.datastore.preferences.core.longPreferencesKey("portfolio_sync_at_$dbName")] = timestampMs
            if (xirr != null) {
                prefs[stringPreferencesKey("portfolio_xirr_$dbName")] = xirr.toString()
            } else {
                prefs.remove(stringPreferencesKey("portfolio_xirr_$dbName"))
            }
        }
    }

    fun observePortfolioSyncAt(dbName: String): Flow<Long?> =
        context.settingsDataStore.data.map { prefs ->
            prefs[androidx.datastore.preferences.core.longPreferencesKey("portfolio_sync_at_$dbName")]
        }

    fun observePortfolioXirr(dbName: String): Flow<Double?> =
        context.settingsDataStore.data.map { prefs ->
            prefs[stringPreferencesKey("portfolio_xirr_$dbName")]?.toDoubleOrNull()
        }
}
