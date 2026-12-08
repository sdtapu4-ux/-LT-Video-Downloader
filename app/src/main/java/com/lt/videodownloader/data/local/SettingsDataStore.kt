package com.lt.videodownloader.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.lt.videodownloader.domain.model.AnimationQuality
import com.lt.videodownloader.domain.model.AppLanguage
import com.lt.videodownloader.domain.model.AppSettings
import com.lt.videodownloader.domain.model.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.ltSettingsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "lt_video_downloader_settings"
)

class SettingsDataStore(private val context: Context) {
    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val LANGUAGE = stringPreferencesKey("language")
        val DOWNLOAD_FOLDER_URI = stringPreferencesKey("download_folder_uri")
        val WIFI_ONLY = booleanPreferencesKey("wifi_only")
        val SIMULTANEOUS_DOWNLOADS = intPreferencesKey("simultaneous_downloads")
        val NOTIFICATIONS_ENABLED = booleanPreferencesKey("notifications_enabled")
        val AUTO_RETRY = booleanPreferencesKey("auto_retry")
        val ENABLE_3D_EFFECTS = booleanPreferencesKey("enable_3d_effects")
        val ANIMATION_QUALITY = stringPreferencesKey("animation_quality")
        val ENABLE_LIGHTING_EFFECTS = booleanPreferencesKey("enable_lighting_effects")
        val REDUCED_MOTION = booleanPreferencesKey("reduced_motion")
        val BATTERY_SAVER_MODE = booleanPreferencesKey("battery_saver_mode")
        val LOW_END_DEVICE_MODE = booleanPreferencesKey("low_end_device_mode")
        val PENDING_SHARED_INPUT = stringPreferencesKey("pending_shared_input")
    }

    val settingsFlow: Flow<AppSettings> = context.ltSettingsDataStore.data.map { prefs ->
        AppSettings(
            themeMode = prefs[Keys.THEME_MODE]?.let {
                runCatching { ThemeMode.valueOf(it) }.getOrNull()
            } ?: ThemeMode.DARK,
            language = prefs[Keys.LANGUAGE]?.let {
                runCatching { AppLanguage.valueOf(it) }.getOrNull()
            } ?: AppLanguage.ENGLISH,
            downloadFolderUri = prefs[Keys.DOWNLOAD_FOLDER_URI] ?: "",
            wifiOnly = prefs[Keys.WIFI_ONLY] ?: false,
            simultaneousDownloads = prefs[Keys.SIMULTANEOUS_DOWNLOADS] ?: 2,
            notificationsEnabled = prefs[Keys.NOTIFICATIONS_ENABLED] ?: true,
            autoRetry = prefs[Keys.AUTO_RETRY] ?: true,
            enable3DEffects = prefs[Keys.ENABLE_3D_EFFECTS] ?: true,
            animationQuality = prefs[Keys.ANIMATION_QUALITY]?.let {
                runCatching { AnimationQuality.valueOf(it) }.getOrNull()
            } ?: AnimationQuality.ULTRA,
            enableLightingEffects = prefs[Keys.ENABLE_LIGHTING_EFFECTS] ?: true,
            reducedMotion = prefs[Keys.REDUCED_MOTION] ?: false,
            batterySaverMode = prefs[Keys.BATTERY_SAVER_MODE] ?: false,
            lowEndDeviceMode = prefs[Keys.LOW_END_DEVICE_MODE] ?: false,
        )
    }

    val pendingSharedInputFlow: Flow<String?> = context.ltSettingsDataStore.data.map { prefs ->
        prefs[Keys.PENDING_SHARED_INPUT]?.takeIf { it.isNotBlank() }
    }

    suspend fun setPendingSharedInput(rawInput: String?) {
        context.ltSettingsDataStore.edit { prefs ->
            if (rawInput.isNullOrBlank()) {
                prefs.remove(Keys.PENDING_SHARED_INPUT)
            } else {
                prefs[Keys.PENDING_SHARED_INPUT] = rawInput.take(600)
            }
        }
    }

    suspend fun updateSettings(transform: (AppSettings) -> AppSettings) {
        context.ltSettingsDataStore.edit { prefs ->
            val current = AppSettings(
                themeMode = prefs[Keys.THEME_MODE]?.let { runCatching { ThemeMode.valueOf(it) }.getOrNull() } ?: ThemeMode.DARK,
                language = prefs[Keys.LANGUAGE]?.let { runCatching { AppLanguage.valueOf(it) }.getOrNull() } ?: AppLanguage.ENGLISH,
                downloadFolderUri = prefs[Keys.DOWNLOAD_FOLDER_URI] ?: "",
                wifiOnly = prefs[Keys.WIFI_ONLY] ?: false,
                simultaneousDownloads = prefs[Keys.SIMULTANEOUS_DOWNLOADS] ?: 2,
                notificationsEnabled = prefs[Keys.NOTIFICATIONS_ENABLED] ?: true,
                autoRetry = prefs[Keys.AUTO_RETRY] ?: true,
                enable3DEffects = prefs[Keys.ENABLE_3D_EFFECTS] ?: true,
                animationQuality = prefs[Keys.ANIMATION_QUALITY]?.let { runCatching { AnimationQuality.valueOf(it) }.getOrNull() } ?: AnimationQuality.ULTRA,
                enableLightingEffects = prefs[Keys.ENABLE_LIGHTING_EFFECTS] ?: true,
                reducedMotion = prefs[Keys.REDUCED_MOTION] ?: false,
                batterySaverMode = prefs[Keys.BATTERY_SAVER_MODE] ?: false,
                lowEndDeviceMode = prefs[Keys.LOW_END_DEVICE_MODE] ?: false,
            )
            val updated = transform(current)
            prefs[Keys.THEME_MODE] = updated.themeMode.name
            prefs[Keys.LANGUAGE] = updated.language.name
            prefs[Keys.DOWNLOAD_FOLDER_URI] = updated.downloadFolderUri
            prefs[Keys.WIFI_ONLY] = updated.wifiOnly
            prefs[Keys.SIMULTANEOUS_DOWNLOADS] = updated.simultaneousDownloads
            prefs[Keys.NOTIFICATIONS_ENABLED] = updated.notificationsEnabled
            prefs[Keys.AUTO_RETRY] = updated.autoRetry
            prefs[Keys.ENABLE_3D_EFFECTS] = updated.enable3DEffects
            prefs[Keys.ANIMATION_QUALITY] = updated.animationQuality.name
            prefs[Keys.ENABLE_LIGHTING_EFFECTS] = updated.enableLightingEffects
            prefs[Keys.REDUCED_MOTION] = updated.reducedMotion
            prefs[Keys.BATTERY_SAVER_MODE] = updated.batterySaverMode
            prefs[Keys.LOW_END_DEVICE_MODE] = updated.lowEndDeviceMode
        }
    }
}
