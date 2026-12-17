package com.example.settings

import android.content.Context
import android.os.Build
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.domain.model.AppSettings
import com.example.domain.model.AppearanceMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.aureviaSettingsStore: DataStore<Preferences> by preferencesDataStore(name = "aurevia_settings")

interface SettingsRepository {
    val settings: Flow<AppSettings>
    suspend fun updateDeviceName(name: String)
    suspend fun updateDownloadDestination(treeUri: String?, folderLabel: String)
    suspend fun updateAppearanceMode(mode: AppearanceMode)
    suspend fun updateAutoAcceptTrusted(enabled: Boolean)
    suspend fun updateTransferNotifications(enabled: Boolean)
    suspend fun updateMaxConcurrency(limit: Int)
    suspend fun addTrustedDevice(deviceId: String)
    suspend fun removeTrustedDevice(deviceId: String)
}

class DataStoreSettingsRepository(
    private val context: Context
) : SettingsRepository {

    private object Keys {
        val DEVICE_NAME = stringPreferencesKey("device_name")
        val DOWNLOAD_TREE_URI = stringPreferencesKey("download_tree_uri")
        val DOWNLOAD_FOLDER_LABEL = stringPreferencesKey("download_folder_label")
        val APPEARANCE_MODE = stringPreferencesKey("appearance_mode")
        val AUTO_ACCEPT_TRUSTED = booleanPreferencesKey("auto_accept_trusted")
        val TRANSFER_NOTIFICATIONS = booleanPreferencesKey("transfer_notifications")
        val MAX_CONCURRENT = intPreferencesKey("max_concurrent_transfers")
        val TRUSTED_DEVICES = stringSetPreferencesKey("trusted_device_ids")
    }

    private val defaultDeviceName: String =
        "${Build.MANUFACTURER.replaceFirstChar { it.uppercase() }} ${Build.MODEL}".take(28)

    override val settings: Flow<AppSettings> = context.aureviaSettingsStore.data.map { prefs ->
        val mode = prefs[Keys.APPEARANCE_MODE]?.let { raw ->
            runCatching { AppearanceMode.valueOf(raw) }.getOrNull()
        } ?: AppearanceMode.DARK

        AppSettings(
            deviceName = prefs[Keys.DEVICE_NAME]?.takeIf { it.isNotBlank() } ?: defaultDeviceName,
            downloadTreeUri = prefs[Keys.DOWNLOAD_TREE_URI]?.takeIf { it.isNotBlank() },
            downloadFolderLabel = prefs[Keys.DOWNLOAD_FOLDER_LABEL]?.takeIf { it.isNotBlank() }
                ?: "App Private Vault (Internal)",
            appearanceMode = mode,
            autoAcceptTrustedDevices = prefs[Keys.AUTO_ACCEPT_TRUSTED] ?: false,
            transferNotificationsEnabled = prefs[Keys.TRANSFER_NOTIFICATIONS] ?: true,
            maxConcurrentTransfers = (prefs[Keys.MAX_CONCURRENT] ?: 2).coerceIn(1, 4),
            trustedDeviceIds = prefs[Keys.TRUSTED_DEVICES] ?: emptySet()
        )
    }

    override suspend fun updateDeviceName(name: String) {
        val cleaned = name.trim().take(32)
        if (cleaned.isEmpty()) return
        context.aureviaSettingsStore.edit { it[Keys.DEVICE_NAME] = cleaned }
    }

    override suspend fun updateDownloadDestination(treeUri: String?, folderLabel: String) {
        context.aureviaSettingsStore.edit { prefs ->
            if (treeUri.isNullOrBlank()) {
                prefs.remove(Keys.DOWNLOAD_TREE_URI)
                prefs[Keys.DOWNLOAD_FOLDER_LABEL] = "App Private Vault (Internal)"
            } else {
                prefs[Keys.DOWNLOAD_TREE_URI] = treeUri
                prefs[Keys.DOWNLOAD_FOLDER_LABEL] = folderLabel
            }
        }
    }

    override suspend fun updateAppearanceMode(mode: AppearanceMode) {
        context.aureviaSettingsStore.edit { it[Keys.APPEARANCE_MODE] = mode.name }
    }

    override suspend fun updateAutoAcceptTrusted(enabled: Boolean) {
        context.aureviaSettingsStore.edit { it[Keys.AUTO_ACCEPT_TRUSTED] = enabled }
    }

    override suspend fun updateTransferNotifications(enabled: Boolean) {
        context.aureviaSettingsStore.edit { it[Keys.TRANSFER_NOTIFICATIONS] = enabled }
    }

    override suspend fun updateMaxConcurrency(limit: Int) {
        context.aureviaSettingsStore.edit { it[Keys.MAX_CONCURRENT] = limit.coerceIn(1, 4) }
    }

    override suspend fun addTrustedDevice(deviceId: String) {
        if (deviceId.isBlank()) return
        context.aureviaSettingsStore.edit { prefs ->
            val current = prefs[Keys.TRUSTED_DEVICES] ?: emptySet()
            prefs[Keys.TRUSTED_DEVICES] = current + deviceId
        }
    }

    override suspend fun removeTrustedDevice(deviceId: String) {
        context.aureviaSettingsStore.edit { prefs ->
            val current = prefs[Keys.TRUSTED_DEVICES] ?: emptySet()
            prefs[Keys.TRUSTED_DEVICES] = current - deviceId
        }
    }
}
