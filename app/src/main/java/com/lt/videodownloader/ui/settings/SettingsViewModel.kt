package com.lt.videodownloader.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.lt.videodownloader.core.AppContainer
import com.lt.videodownloader.core.StorageHelper
import com.lt.videodownloader.core.StorageStats
import com.lt.videodownloader.data.repository.SettingsRepository
import com.lt.videodownloader.domain.model.AnimationQuality
import com.lt.videodownloader.domain.model.AppLanguage
import com.lt.videodownloader.domain.model.AppSettings
import com.lt.videodownloader.domain.model.ThemeMode
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class SettingsViewModel(
    private val settingsRepository: SettingsRepository,
    private val storageHelper: StorageHelper,
) : ViewModel() {

    val settings: StateFlow<AppSettings> = settingsRepository.settings.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = AppSettings(),
    )

    private val _storageStats = MutableStateFlow(storageHelper.getStorageStats())
    val storageStats: StateFlow<StorageStats> = _storageStats.asStateFlow()

    fun refreshStorageStats() {
        _storageStats.value = storageHelper.getStorageStats()
    }

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch { settingsRepository.updateSettings { it.copy(themeMode = mode) } }
    }

    fun setLanguage(language: AppLanguage) {
        viewModelScope.launch { settingsRepository.updateSettings { it.copy(language = language) } }
    }

    fun setDownloadFolderUri(uri: String) {
        viewModelScope.launch { settingsRepository.updateSettings { it.copy(downloadFolderUri = uri) } }
    }

    fun setWifiOnly(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.updateSettings { it.copy(wifiOnly = enabled) } }
    }

    fun setSimultaneousDownloads(count: Int) {
        viewModelScope.launch { settingsRepository.updateSettings { it.copy(simultaneousDownloads = count.coerceIn(1, 4)) } }
    }

    fun setNotificationsEnabled(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.updateSettings { it.copy(notificationsEnabled = enabled) } }
    }

    fun setAutoRetry(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.updateSettings { it.copy(autoRetry = enabled) } }
    }

    fun setEnable3DEffects(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.updateSettings { it.copy(enable3DEffects = enabled) } }
    }

    fun setAnimationQuality(quality: AnimationQuality) {
        viewModelScope.launch { settingsRepository.updateSettings { it.copy(animationQuality = quality) } }
    }

    fun setEnableLightingEffects(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.updateSettings { it.copy(enableLightingEffects = enabled) } }
    }

    fun setReducedMotion(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.updateSettings { it.copy(reducedMotion = enabled) } }
    }

    fun setBatterySaverMode(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.updateSettings { it.copy(batterySaverMode = enabled) } }
    }

    fun setLowEndDeviceMode(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.updateSettings { it.copy(lowEndDeviceMode = enabled) } }
    }

    fun clearCache(): Long {
        val cleared = storageHelper.clearCache()
        refreshStorageStats()
        return cleared
    }

    class Factory(private val container: AppContainer) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return SettingsViewModel(
                settingsRepository = container.settingsRepository,
                storageHelper = container.storageHelper,
            ) as T
        }
    }
}
