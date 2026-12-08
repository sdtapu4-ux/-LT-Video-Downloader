package com.lt.videodownloader.domain.model

enum class ThemeMode(val label: String) {
    DARK("Dark Mode"),
    LIGHT("Light Mode"),
    SYSTEM("System Theme"),
}

enum class AnimationQuality(val label: String) {
    ULTRA("Ultra 3D"),
    BALANCED("Balanced"),
    MINIMAL("Minimal"),
}

enum class AppLanguage(val code: String, val displayName: String) {
    ENGLISH("en", "English"),
    BENGALI("bn", "বাংলা (Bengali)"),
    SPANISH("es", "Español"),
    SYSTEM("sys", "System Default"),
}

data class AppSettings(
    val themeMode: ThemeMode = ThemeMode.DARK,
    val language: AppLanguage = AppLanguage.ENGLISH,
    val downloadFolderUri: String = "",
    val wifiOnly: Boolean = false,
    val simultaneousDownloads: Int = 2,
    val notificationsEnabled: Boolean = true,
    val autoRetry: Boolean = true,
    val enable3DEffects: Boolean = true,
    val animationQuality: AnimationQuality = AnimationQuality.ULTRA,
    val enableLightingEffects: Boolean = true,
    val reducedMotion: Boolean = false,
    val batterySaverMode: Boolean = false,
    val lowEndDeviceMode: Boolean = false,
) {
    val effective3DEnabled: Boolean
        get() = enable3DEffects && !reducedMotion && !batterySaverMode && !lowEndDeviceMode

    val effectiveLightingEnabled: Boolean
        get() = enableLightingEffects && !batterySaverMode && !lowEndDeviceMode

    val effectiveAnimationsEnabled: Boolean
        get() = !reducedMotion && !batterySaverMode && !lowEndDeviceMode

    val effectiveSimultaneousDownloads: Int
        get() = if (batterySaverMode || lowEndDeviceMode) 1 else simultaneousDownloads.coerceIn(1, 4)
}
