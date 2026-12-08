package com.lt.videodownloader.ui.settings

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BatterySaver
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Policy
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.lt.videodownloader.BuildConfig
import com.lt.videodownloader.core.FormatUtils
import com.lt.videodownloader.core.StorageStats
import com.lt.videodownloader.domain.model.AnimationQuality
import com.lt.videodownloader.domain.model.AppLanguage
import com.lt.videodownloader.domain.model.AppSettings
import com.lt.videodownloader.domain.model.ThemeMode
import com.lt.videodownloader.ui.components.GlassSecondaryButton
import com.lt.videodownloader.ui.components.Glassmorphic3DCard
import com.lt.videodownloader.ui.theme.LTTheme

@Composable
fun SettingsScreen(
    settings: AppSettings,
    storageStats: StorageStats,
    viewModel: SettingsViewModel,
    onManageFiles: () -> Unit,
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LTTheme.colors
    val context = LocalContext.current
    var showPrivacyDialog by remember { mutableStateOf(false) }
    var showLicensesDialog by remember { mutableStateOf(false) }

    val folderPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree(),
    ) { uri: Uri? ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION or
                        android.content.Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
                )
            }
            viewModel.setDownloadFolderUri(uri.toString())
            onShowMessage("Download folder updated.")
        }
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .statusBarsPadding(),
        contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 14.dp, bottom = 110.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item {
            Column {
                Text(
                    text = "Settings",
                    style = MaterialTheme.typography.headlineMedium,
                    color = colors.textPrimary,
                )
                Text(
                    text = "Customize themes, 3D visuals, downloads & storage",
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textSecondary,
                )
            }
        }

        // General Section
        item {
            SettingsSectionTitle("General", Icons.Filled.Palette)
        }
        item {
            Glassmorphic3DCard(
                modifier = Modifier.fillMaxWidth(),
                enable3D = settings.effective3DEnabled,
            ) {
                Text(
                    text = "Theme Mode",
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.textPrimary,
                )
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    ThemeMode.entries.forEach { mode ->
                        val selected = settings.themeMode == mode
                        FilterChip(
                            selected = selected,
                            onClick = { viewModel.setThemeMode(mode) },
                            label = { Text(mode.label.substringBefore(" ")) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = colors.primary.copy(alpha = 0.25f),
                                selectedLabelColor = colors.secondary,
                            ),
                            modifier = Modifier.testTag("theme_${mode.name.lowercase()}"),
                        )
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Filled.Language,
                        contentDescription = null,
                        tint = colors.secondary,
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Language",
                        style = MaterialTheme.typography.titleMedium,
                        color = colors.textPrimary,
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    listOf(AppLanguage.ENGLISH, AppLanguage.BENGALI, AppLanguage.SPANISH).forEach { lang ->
                        FilterChip(
                            selected = settings.language == lang,
                            onClick = {
                                viewModel.setLanguage(lang)
                                onShowMessage("Language set to ${lang.displayName}")
                            },
                            label = { Text(lang.code.uppercase()) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = colors.primary.copy(alpha = 0.25f),
                                selectedLabelColor = colors.secondary,
                            ),
                        )
                    }
                }
            }
        }

        // Downloads Section
        item {
            SettingsSectionTitle("Downloads", Icons.Filled.Wifi)
        }
        item {
            Glassmorphic3DCard(
                modifier = Modifier.fillMaxWidth(),
                enable3D = settings.effective3DEnabled,
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Download Folder",
                            style = MaterialTheme.typography.titleMedium,
                            color = colors.textPrimary,
                        )
                        Text(
                            text = settings.downloadFolderUri.ifBlank { "Movies / LT Video Downloader (Default)" },
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.textSecondary,
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    GlassSecondaryButton(
                        text = "Choose",
                        icon = Icons.Filled.FolderOpen,
                        onClick = { folderPicker.launch(null) },
                    )
                }

                Spacer(modifier = Modifier.height(14.dp))
                SettingSwitchRow(
                    title = "Wi-Fi Only Downloads",
                    subtitle = "Pause cellular downloads to save mobile data",
                    checked = settings.wifiOnly,
                    onCheckedChange = viewModel::setWifiOnly,
                    testTag = "switch_wifi_only",
                )
                Spacer(modifier = Modifier.height(10.dp))
                SettingSwitchRow(
                    title = "Notifications",
                    subtitle = "Progress, completion & pause status alerts",
                    checked = settings.notificationsEnabled,
                    onCheckedChange = viewModel::setNotificationsEnabled,
                    testTag = "switch_notifications",
                )
                Spacer(modifier = Modifier.height(10.dp))
                SettingSwitchRow(
                    title = "Automatic Retry",
                    subtitle = "Automatically resume interrupted network transfers",
                    checked = settings.autoRetry,
                    onCheckedChange = viewModel::setAutoRetry,
                    testTag = "switch_auto_retry",
                )
                Spacer(modifier = Modifier.height(14.dp))
                Text(
                    text = "Simultaneous Downloads: ${settings.simultaneousDownloads}",
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.textPrimary,
                )
                Slider(
                    value = settings.simultaneousDownloads.toFloat(),
                    onValueChange = { viewModel.setSimultaneousDownloads(it.toInt()) },
                    valueRange = 1f..4f,
                    steps = 2,
                    colors = SliderDefaults.colors(
                        thumbColor = colors.secondary,
                        activeTrackColor = colors.secondary,
                    ),
                )
            }
        }

        // Appearance & Performance
        item {
            SettingsSectionTitle("Appearance & Performance", Icons.Filled.BatterySaver)
        }
        item {
            Glassmorphic3DCard(
                modifier = Modifier.fillMaxWidth(),
                enable3D = settings.effective3DEnabled,
            ) {
                SettingSwitchRow(
                    title = "3D Depth Effects",
                    subtitle = "Layered glass shadows and depth lighting",
                    checked = settings.enable3DEffects,
                    onCheckedChange = viewModel::setEnable3DEffects,
                    testTag = "switch_3d_effects",
                )
                Spacer(modifier = Modifier.height(10.dp))
                SettingSwitchRow(
                    title = "Lighting Effects",
                    subtitle = "Ambient violet & cyan radial illumination",
                    checked = settings.enableLightingEffects,
                    onCheckedChange = viewModel::setEnableLightingEffects,
                    testTag = "switch_lighting_effects",
                )
                Spacer(modifier = Modifier.height(10.dp))
                SettingSwitchRow(
                    title = "Reduced Motion",
                    subtitle = "Minimize floating particles and screen transitions",
                    checked = settings.reducedMotion,
                    onCheckedChange = viewModel::setReducedMotion,
                    testTag = "switch_reduced_motion",
                )
                Spacer(modifier = Modifier.height(10.dp))
                SettingSwitchRow(
                    title = "Battery Saver Mode",
                    subtitle = "Limits background concurrency and GPU effects",
                    checked = settings.batterySaverMode,
                    onCheckedChange = viewModel::setBatterySaverMode,
                    testTag = "switch_battery_saver",
                )
                Spacer(modifier = Modifier.height(10.dp))
                SettingSwitchRow(
                    title = "Low-end Device Mode",
                    subtitle = "Disables heavy animations, limits concurrency to 1 & saves RAM",
                    checked = settings.lowEndDeviceMode,
                    onCheckedChange = viewModel::setLowEndDeviceMode,
                    testTag = "switch_low_end_mode",
                )
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = "Animation Quality",
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.textPrimary,
                )
                Spacer(modifier = Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AnimationQuality.entries.forEach { aq ->
                        FilterChip(
                            selected = settings.animationQuality == aq,
                            onClick = { viewModel.setAnimationQuality(aq) },
                            label = { Text(aq.label) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = colors.primary.copy(alpha = 0.25f),
                                selectedLabelColor = colors.secondary,
                            ),
                        )
                    }
                }
            }
        }

        // Storage Section
        item {
            SettingsSectionTitle("Storage", Icons.Filled.Storage)
        }
        item {
            Glassmorphic3DCard(
                modifier = Modifier.fillMaxWidth(),
                enable3D = settings.effective3DEnabled,
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column {
                        Text("Used by App", style = MaterialTheme.typography.bodyMedium, color = colors.textSecondary)
                        Text(
                            FormatUtils.formatBytes(storageStats.usedByAppBytes),
                            style = MaterialTheme.typography.titleLarge,
                            color = colors.secondary,
                        )
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text("Available Space", style = MaterialTheme.typography.bodyMedium, color = colors.textSecondary)
                        Text(
                            FormatUtils.formatBytes(storageStats.availableBytes),
                            style = MaterialTheme.typography.titleLarge,
                            color = colors.success,
                        )
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    GlassSecondaryButton(
                        text = "Clear Cache (${FormatUtils.formatBytes(storageStats.cacheBytes)})",
                        icon = Icons.Filled.CleaningServices,
                        onClick = {
                            val freed = viewModel.clearCache()
                            onShowMessage("Cleared ${FormatUtils.formatBytes(freed)} cache.")
                        },
                        modifier = Modifier.weight(1f),
                    )
                    GlassSecondaryButton(
                        text = "Files",
                        icon = Icons.Filled.VideoLibrary,
                        accentColor = colors.secondary,
                        onClick = onManageFiles,
                    )
                }
            }
        }

        // About Section
        item {
            SettingsSectionTitle("About", Icons.Filled.Info)
        }
        item {
            Glassmorphic3DCard(
                modifier = Modifier.fillMaxWidth(),
                enable3D = settings.effective3DEnabled,
            ) {
                Text(
                    text = "LT Video Downloader",
                    style = MaterialTheme.typography.titleLarge,
                    color = colors.textPrimary,
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Developer: LT Tapu Sutradhar",
                    style = MaterialTheme.typography.bodyLarge,
                    color = colors.secondary,
                )
                Text(
                    text = "Version ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})",
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textSecondary,
                )
                Spacer(modifier = Modifier.height(14.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    GlassSecondaryButton(
                        text = "Privacy Policy",
                        icon = Icons.Filled.Policy,
                        onClick = { showPrivacyDialog = true },
                        modifier = Modifier.weight(1f),
                    )
                    GlassSecondaryButton(
                        text = "Licenses",
                        icon = Icons.Filled.Notifications,
                        onClick = { showLicensesDialog = true },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }

    if (showPrivacyDialog) {
        AlertDialog(
            onDismissRequest = { showPrivacyDialog = false },
            title = { Text("Privacy Policy") },
            text = {
                Text(
                    "LT Video Downloader operates entirely on your device. Shared links are validated locally, " +
                        "downloaded videos remain private in your device storage unless you explicitly share them, " +
                        "and no analytics, credentials, or background uploads are collected."
                )
            },
            confirmButton = {
                TextButton(onClick = { showPrivacyDialog = false }) { Text("OK") }
            },
        )
    }

    if (showLicensesDialog) {
        AlertDialog(
            onDismissRequest = { showLicensesDialog = false },
            title = { Text("Open-Source Licenses") },
            text = {
                Text(
                    "Built with Jetpack Compose, Material 3, AndroidX Room, WorkManager, DataStore, " +
                        "AndroidX Media3 ExoPlayer, OkHttp, Coil, and Kotlinx Serialization under Apache 2.0 / MIT licenses."
                )
            },
            confirmButton = {
                TextButton(onClick = { showLicensesDialog = false }) { Text("Close") }
            },
        )
    }
}

@Composable
private fun SettingsSectionTitle(title: String, icon: ImageVector) {
    val colors = LTTheme.colors
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = colors.secondary,
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            color = colors.textPrimary,
        )
    }
}

@Composable
private fun SettingSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String,
) {
    val colors = LTTheme.colors
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = colors.textPrimary,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = colors.textSecondary,
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.testTag(testTag),
            colors = SwitchDefaults.colors(
                checkedThumbColor = colors.secondary,
                checkedTrackColor = colors.primary.copy(alpha = 0.55f),
            ),
        )
    }
}
