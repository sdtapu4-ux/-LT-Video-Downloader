package com.lt.videodownloader.ui.home

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Http
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.lt.videodownloader.R
import com.lt.videodownloader.core.FormatUtils
import com.lt.videodownloader.data.local.DownloadEntity
import com.lt.videodownloader.data.local.VideoEntity
import com.lt.videodownloader.domain.model.AppSettings
import com.lt.videodownloader.ui.components.GlassPillBadge
import com.lt.videodownloader.ui.components.GlassSecondaryButton
import com.lt.videodownloader.ui.components.Glassmorphic3DCard
import com.lt.videodownloader.ui.theme.LTTheme

@Composable
fun HomeScreen(
    uiState: HomeUiState,
    settings: AppSettings,
    onManualLinkSubmit: (String) -> Unit,
    onOpenDownloadsTab: () -> Unit,
    onOpenCompletedTab: () -> Unit,
    onPlayVideo: (VideoEntity) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LTTheme.colors
    var showManualEntry by rememberSaveable { mutableStateOf(false) }
    var manualUrl by rememberSaveable { mutableStateOf("") }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .statusBarsPadding(),
        contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 14.dp, bottom = 110.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        // Branded Header
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .border(
                                1.5.dp,
                                Brush.linearGradient(listOf(colors.primary, colors.secondary)),
                                CircleShape,
                            ),
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.launcher_emblem_1796705625025),
                            contentDescription = "LT Logo",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column {
                        Text(
                            text = stringResource(R.string.app_name),
                            style = MaterialTheme.typography.titleLarge,
                            color = colors.textPrimary,
                        )
                        Text(
                            text = "Share-First Authorized Media Engine",
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.textSecondary,
                        )
                    }
                }

                GlassPillBadge(
                    text = if (settings.batterySaverMode) "Eco" else "3D Ready",
                    accentColor = if (settings.batterySaverMode) colors.success else colors.secondary,
                )
            }
        }

        // Primary Hero Card: Share a Video to Download
        item {
            Glassmorphic3DCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("share_hero_card"),
                enable3D = settings.effective3DEnabled,
                isHighlighted = true,
                contentPadding = 0.dp,
            ) {
                Box(modifier = Modifier.fillMaxWidth()) {
                    Image(
                        painter = painterResource(id = R.drawable.hero_3d_backdrop_1796705622649),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .matchParentSize()
                            .alpha(if (colors.isDark) 0.30f else 0.16f),
                    )

                    Column(modifier = Modifier.padding(20.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(46.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(
                                        Brush.linearGradient(listOf(colors.primary, colors.secondary))
                                    ),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Share,
                                    contentDescription = "Share to Download",
                                    tint = Color.White,
                                    modifier = Modifier.size(24.dp),
                                )
                            }
                            GlassPillBadge(text = "PRIMARY WORKFLOW", accentColor = colors.secondary)
                        }

                        Spacer(modifier = Modifier.height(16.dp))

                        Text(
                            text = stringResource(R.string.share_prompt_title),
                            style = MaterialTheme.typography.headlineLarge,
                            color = colors.textPrimary,
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = stringResource(R.string.share_prompt_subtitle),
                            style = MaterialTheme.typography.bodyLarge,
                            color = colors.textSecondary,
                        )

                        Spacer(modifier = Modifier.height(18.dp))

                        // 3-step visual flow strip
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(colors.background.copy(alpha = if (colors.isDark) 0.60f else 0.72f))
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            WorkflowStepChip("1. Share", Icons.Filled.Share)
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                                contentDescription = null,
                                tint = colors.textSecondary,
                                modifier = Modifier.size(14.dp),
                            )
                            WorkflowStepChip("2. Quality", Icons.Filled.VerifiedUser)
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                                contentDescription = null,
                                tint = colors.textSecondary,
                                modifier = Modifier.size(14.dp),
                            )
                            WorkflowStepChip("3. Save", Icons.Filled.Download)
                        }

                        Spacer(modifier = Modifier.height(12.dp))

                        // Small secondary manual URL fallback toggle
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End,
                        ) {
                            TextButton(
                                onClick = { showManualEntry = !showManualEntry },
                                modifier = Modifier.testTag("toggle_manual_url_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Link,
                                    contentDescription = null,
                                    tint = colors.secondary,
                                    modifier = Modifier.size(16.dp),
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = if (showManualEntry) "Hide direct link input" else "Have a direct link?",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = colors.secondary,
                                )
                            }
                        }

                        AnimatedVisibility(visible = showManualEntry) {
                            Column(modifier = Modifier.padding(top = 6.dp)) {
                                OutlinedTextField(
                                    value = manualUrl,
                                    onValueChange = { manualUrl = it },
                                    singleLine = true,
                                    placeholder = { Text("https://example.com/authorized-video.mp4") },
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedBorderColor = colors.secondary,
                                        unfocusedBorderColor = colors.borderGlowPurple,
                                        focusedTextColor = colors.textPrimary,
                                        unfocusedTextColor = colors.textPrimary,
                                    ),
                                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                                    keyboardActions = KeyboardActions(
                                        onGo = {
                                            if (manualUrl.isNotBlank()) {
                                                onManualLinkSubmit(manualUrl)
                                            }
                                        }
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("manual_url_input"),
                                )
                                Spacer(modifier = Modifier.height(10.dp))
                                GlassSecondaryButton(
                                    text = "Analyze Link",
                                    icon = Icons.AutoMirrored.Filled.ArrowForward,
                                    accentColor = colors.secondary,
                                    onClick = {
                                        if (manualUrl.isNotBlank()) {
                                            onManualLinkSubmit(manualUrl)
                                        }
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("manual_url_submit_button"),
                                )
                            }
                        }
                    }
                }
            }
        }

        // Real Database Statistics Row
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                StatGlassCard(
                    label = "Active",
                    value = uiState.activeCount.toString(),
                    accent = colors.secondary,
                    enable3D = settings.effective3DEnabled,
                    modifier = Modifier.weight(1f),
                    onClick = onOpenDownloadsTab,
                )
                StatGlassCard(
                    label = "Saved",
                    value = uiState.completedCount.toString(),
                    accent = colors.success,
                    enable3D = settings.effective3DEnabled,
                    modifier = Modifier.weight(1f),
                    onClick = onOpenCompletedTab,
                )
                StatGlassCard(
                    label = "Storage",
                    value = FormatUtils.formatBytes(uiState.totalDownloadedBytes),
                    accent = colors.primary,
                    enable3D = settings.effective3DEnabled,
                    modifier = Modifier.weight(1f),
                    onClick = onOpenCompletedTab,
                )
            }
        }

        // Active Downloads Section (if any)
        if (uiState.activeDownloads.isNotEmpty()) {
            item {
                SectionHeaderRow(
                    title = "Active Downloads",
                    actionText = "Manage",
                    onAction = onOpenDownloadsTab,
                )
            }
            items(uiState.activeDownloads, key = { it.id }) { download ->
                ActiveDownloadCompactCard(
                    entity = download,
                    enable3D = settings.effective3DEnabled,
                    onClick = onOpenDownloadsTab,
                )
            }
        }

        // Recent Downloads Section
        item {
            SectionHeaderRow(
                title = "Recent Downloads",
                actionText = if (uiState.recentVideos.isNotEmpty()) "View All" else null,
                onAction = onOpenCompletedTab,
            )
        }

        if (uiState.recentVideos.isEmpty()) {
            item {
                Glassmorphic3DCard(
                    modifier = Modifier.fillMaxWidth(),
                    enable3D = settings.effective3DEnabled,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Filled.CloudDone,
                            contentDescription = null,
                            tint = colors.primary,
                            modifier = Modifier.size(30.dp),
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            Text(
                                text = "No completed videos yet",
                                style = MaterialTheme.typography.titleMedium,
                                color = colors.textPrimary,
                            )
                            Text(
                                text = "Share a supported video link from any app to start downloading.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.textSecondary,
                            )
                        }
                    }
                }
            }
        } else {
            items(uiState.recentVideos, key = { it.id }) { video ->
                RecentVideoCard(
                    video = video,
                    enable3D = settings.effective3DEnabled,
                    onClick = { onPlayVideo(video) },
                )
            }
        }

        // Supported Sources Information
        item {
            Text(
                text = "Supported Authorized Sources",
                style = MaterialTheme.typography.titleLarge,
                color = colors.textPrimary,
            )
        }
        item {
            Glassmorphic3DCard(
                modifier = Modifier.fillMaxWidth(),
                enable3D = settings.effective3DEnabled,
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    SourceInfoRow(
                        icon = Icons.Filled.Http,
                        title = "Direct MP4 & WEBM Links",
                        subtitle = "Publicly hosted media files and direct download endpoints.",
                        tint = colors.secondary,
                    )
                    SourceInfoRow(
                        icon = Icons.Filled.Public,
                        title = "Authorized Websites & APIs",
                        subtitle = "Open HTML5 video pages and official APIs permitting downloads.",
                        tint = colors.primary,
                    )
                    SourceInfoRow(
                        icon = Icons.Filled.CheckCircle,
                        title = "Platform Policy Compliant",
                        subtitle = "Respects DRM, private logins, and YouTube download restrictions.",
                        tint = colors.success,
                    )
                }
            }
        }
    }
}

@Composable
private fun WorkflowStepChip(label: String, icon: ImageVector) {
    val colors = LTTheme.colors
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = colors.secondary,
            modifier = Modifier.size(15.dp),
        )
        Spacer(modifier = Modifier.width(5.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = colors.textPrimary,
        )
    }
}

@Composable
private fun StatGlassCard(
    label: String,
    value: String,
    accent: Color,
    enable3D: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val colors = LTTheme.colors
    Glassmorphic3DCard(
        modifier = modifier,
        enable3D = enable3D,
        contentPadding = 12.dp,
        onClick = onClick,
    ) {
        Text(
            text = value,
            style = MaterialTheme.typography.titleLarge,
            color = accent,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = colors.textSecondary,
        )
    }
}

@Composable
private fun SectionHeaderRow(
    title: String,
    actionText: String?,
    onAction: () -> Unit,
) {
    val colors = LTTheme.colors
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            color = colors.textPrimary,
        )
        if (actionText != null) {
            TextButton(onClick = onAction) {
                Text(
                    text = actionText,
                    style = MaterialTheme.typography.labelLarge,
                    color = colors.secondary,
                )
            }
        }
    }
}

@Composable
private fun ActiveDownloadCompactCard(
    entity: DownloadEntity,
    enable3D: Boolean,
    onClick: () -> Unit,
) {
    val colors = LTTheme.colors
    Glassmorphic3DCard(
        modifier = Modifier.fillMaxWidth(),
        enable3D = enable3D,
        contentPadding = 14.dp,
        onClick = onClick,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = entity.title,
                style = MaterialTheme.typography.titleMedium,
                color = colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = "${(entity.downloadProgress * 100).toInt()}%",
                style = MaterialTheme.typography.labelMedium,
                color = colors.secondary,
            )
        }
        Spacer(modifier = Modifier.height(8.dp))
        LinearProgressIndicator(
            progress = { entity.downloadProgress.coerceIn(0f, 1f) },
            modifier = Modifier
                .fillMaxWidth()
                .height(6.dp)
                .clip(RoundedCornerShape(50)),
            color = colors.secondary,
            trackColor = colors.primary.copy(alpha = 0.22f),
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = "${entity.qualityLabel} • ${FormatUtils.formatSpeed(entity.speedBytesPerSec)}",
            style = MaterialTheme.typography.labelSmall,
            color = colors.textSecondary,
        )
    }
}

@Composable
private fun RecentVideoCard(
    video: VideoEntity,
    enable3D: Boolean,
    onClick: () -> Unit,
) {
    val colors = LTTheme.colors
    Glassmorphic3DCard(
        modifier = Modifier.fillMaxWidth(),
        enable3D = enable3D,
        contentPadding = 14.dp,
        onClick = onClick,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(colors.primary.copy(alpha = 0.22f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Filled.PlayArrow,
                    contentDescription = "Play ${video.title}",
                    tint = colors.secondary,
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = video.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "${video.resolution} • ${FormatUtils.formatBytes(video.fileSizeBytes)} • ${FormatUtils.formatDate(video.completedAt)}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            IconButton(onClick = onClick) {
                Icon(
                    imageVector = Icons.Filled.PlayArrow,
                    contentDescription = "Play video",
                    tint = colors.secondary,
                )
            }
        }
    }
}

@Composable
private fun SourceInfoRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    tint: Color,
) {
    val colors = LTTheme.colors
    Row(verticalAlignment = Alignment.Top) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(22.dp),
        )
        Spacer(modifier = Modifier.width(12.dp))
        Column {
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
    }
}
