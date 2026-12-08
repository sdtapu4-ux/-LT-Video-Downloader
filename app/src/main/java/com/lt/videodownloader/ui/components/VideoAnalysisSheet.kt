package com.lt.videodownloader.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.HighQuality
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.lt.videodownloader.core.FormatUtils
import com.lt.videodownloader.domain.model.SharedLinkState
import com.lt.videodownloader.domain.model.VideoInformation
import com.lt.videodownloader.domain.model.VideoQuality
import com.lt.videodownloader.ui.theme.LTTheme

@Composable
fun VideoAnalysisOverlay(
    state: SharedLinkState,
    enable3D: Boolean,
    onSelectQuality: (String) -> Unit,
    onDownloadClick: () -> Unit,
    onDismiss: () -> Unit,
) {
    val visible = state !is SharedLinkState.Idle
    val colors = LTTheme.colors

    AnimatedVisibility(
        visible = visible,
        enter = fadeIn() + slideInVertically { it / 4 },
        exit = fadeOut() + slideOutVertically { it / 4 },
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = colors.background.copy(alpha = 0.96f),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 16.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(
                                    Brush.linearGradient(listOf(colors.primary, colors.secondary))
                                ),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Shield,
                                contentDescription = null,
                                tint = androidx.compose.ui.graphics.Color.White,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            Text(
                                text = "Shared Link Analysis",
                                style = MaterialTheme.typography.titleLarge,
                                color = colors.textPrimary,
                            )
                            Text(
                                text = "Source verification & quality selector",
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.textSecondary,
                            )
                        }
                    }

                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("close_analysis_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = "Close link analysis",
                            tint = colors.textPrimary,
                        )
                    }
                }

                Spacer(modifier = Modifier.height(20.dp))

                when (state) {
                    is SharedLinkState.Analyzing -> AnalyzingContent(state.normalizedUrl, enable3D)
                    is SharedLinkState.Ready -> ReadyVideoContent(
                        videoInfo = state.videoInfo,
                        selectedQuality = state.selectedQuality,
                        enable3D = enable3D,
                        onSelectQuality = onSelectQuality,
                        onDownloadClick = onDownloadClick,
                    )
                    is SharedLinkState.Restricted -> RestrictedSourceContent(
                        videoInfo = state.videoInfo,
                        enable3D = enable3D,
                        onDismiss = onDismiss,
                    )
                    is SharedLinkState.Error -> ErrorLinkContent(
                        title = state.error.title,
                        message = state.error.message,
                        rawInput = state.rawInput,
                        enable3D = enable3D,
                        onDismiss = onDismiss,
                    )
                    SharedLinkState.Idle -> Unit
                }
            }
        }
    }
}

@Composable
private fun AnalyzingContent(url: String, enable3D: Boolean) {
    val colors = LTTheme.colors
    Glassmorphic3DCard(
        modifier = Modifier.fillMaxWidth(),
        enable3D = enable3D,
        isHighlighted = true,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            CircularProgressIndicator(
                color = colors.secondary,
                trackColor = colors.primary.copy(alpha = 0.25f),
                strokeWidth = 4.dp,
            )
            Spacer(modifier = Modifier.height(18.dp))
            Text(
                text = "Inspecting Authorized Source…",
                style = MaterialTheme.typography.titleLarge,
                color = colors.textPrimary,
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = url,
                style = MaterialTheme.typography.labelMedium,
                color = colors.textSecondary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun ReadyVideoContent(
    videoInfo: VideoInformation,
    selectedQuality: VideoQuality?,
    enable3D: Boolean,
    onSelectQuality: (String) -> Unit,
    onDownloadClick: () -> Unit,
) {
    val colors = LTTheme.colors

    // Video Info Card
    Glassmorphic3DCard(
        modifier = Modifier.fillMaxWidth(),
        enable3D = enable3D,
        isHighlighted = true,
    ) {
        if (!videoInfo.thumbnailUrl.isNullOrBlank()) {
            AsyncImage(
                model = videoInfo.thumbnailUrl,
                contentDescription = videoInfo.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(180.dp)
                    .clip(RoundedCornerShape(14.dp)),
            )
            Spacer(modifier = Modifier.height(14.dp))
        } else {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(130.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(
                        Brush.linearGradient(
                            listOf(colors.primary.copy(alpha = 0.28f), colors.secondary.copy(alpha = 0.22f))
                        )
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Filled.Movie,
                    contentDescription = null,
                    tint = colors.secondary,
                    modifier = Modifier.size(48.dp),
                )
            }
            Spacer(modifier = Modifier.height(14.dp))
        }

        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            GlassPillBadge(text = videoInfo.sourceName, accentColor = colors.secondary)
            GlassPillBadge(text = videoInfo.format, accentColor = colors.primary)
            GlassPillBadge(text = "Authorized", accentColor = colors.success)
        }

        Spacer(modifier = Modifier.height(10.dp))
        Text(
            text = videoInfo.title,
            style = MaterialTheme.typography.headlineMedium,
            color = colors.textPrimary,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = videoInfo.statusMessage,
            style = MaterialTheme.typography.bodyMedium,
            color = colors.textSecondary,
        )

        Spacer(modifier = Modifier.height(12.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            if (videoInfo.durationSeconds != null) {
                MetadataChip(
                    icon = Icons.Filled.Schedule,
                    text = FormatUtils.formatDuration(videoInfo.durationSeconds),
                )
            }
            MetadataChip(
                icon = Icons.Filled.HighQuality,
                text = "${videoInfo.qualities.size} option(s)",
            )
        }
    }

    Spacer(modifier = Modifier.height(20.dp))

    Text(
        text = "Select Video Quality",
        style = MaterialTheme.typography.titleLarge,
        color = colors.textPrimary,
    )
    Spacer(modifier = Modifier.height(10.dp))

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        videoInfo.qualities.forEach { quality ->
            val isSelected = selectedQuality?.id == quality.id
            QualitySelectionCard(
                quality = quality,
                isSelected = isSelected,
                enable3D = enable3D,
                onClick = { onSelectQuality(quality.id) },
            )
        }
    }

    Spacer(modifier = Modifier.height(22.dp))

    GlowingPrimaryButton(
        text = selectedQuality?.let { "Download ${it.label}" } ?: "Download Video",
        icon = Icons.Filled.Download,
        enabled = selectedQuality != null,
        onClick = onDownloadClick,
        modifier = Modifier.testTag("start_download_button"),
    )
    Spacer(modifier = Modifier.height(16.dp))
}

@Composable
private fun QualitySelectionCard(
    quality: VideoQuality,
    isSelected: Boolean,
    enable3D: Boolean,
    onClick: () -> Unit,
) {
    val colors = LTTheme.colors
    Glassmorphic3DCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("quality_card_${quality.id}"),
        enable3D = enable3D,
        isHighlighted = isSelected,
        contentPadding = 14.dp,
        onClick = onClick,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f),
            ) {
                Icon(
                    imageVector = if (isSelected) Icons.Filled.CheckCircle else Icons.Filled.RadioButtonUnchecked,
                    contentDescription = if (isSelected) "Selected quality" else "Select quality",
                    tint = if (isSelected) colors.secondary else colors.textSecondary,
                    modifier = Modifier.size(24.dp),
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column {
                    Text(
                        text = quality.label,
                        style = MaterialTheme.typography.titleMedium,
                        color = colors.textPrimary,
                    )
                    Text(
                        text = "${quality.resolution} • ${quality.format} • " +
                            if (quality.supportsRange) "Available (Resumable)" else "Available (Single Stream)",
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.textSecondary,
                    )
                }
            }

            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = FormatUtils.formatBytes(quality.fileSizeBytes),
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.secondary,
                )
                quality.estimatedTimeSeconds?.let { eta ->
                    Text(
                        text = FormatUtils.formatEta(eta),
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.textSecondary,
                    )
                }
            }
        }
    }
}

@Composable
private fun RestrictedSourceContent(
    videoInfo: VideoInformation,
    enable3D: Boolean,
    onDismiss: () -> Unit,
) {
    val colors = LTTheme.colors
    val context = androidx.compose.ui.platform.LocalContext.current
    val isYouTube = videoInfo.supportStatus == com.lt.videodownloader.domain.model.SourceSupportStatus.RESTRICTED_YOUTUBE
    Glassmorphic3DCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("restricted_source_card"),
        enable3D = enable3D,
        isHighlighted = true,
    ) {
        if (!videoInfo.thumbnailUrl.isNullOrBlank()) {
            AsyncImage(
                model = videoInfo.thumbnailUrl,
                contentDescription = videoInfo.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(160.dp)
                    .clip(RoundedCornerShape(14.dp)),
            )
            Spacer(modifier = Modifier.height(14.dp))
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            GlassPillBadge(text = videoInfo.sourceName, accentColor = colors.warning)
            GlassPillBadge(text = "Download Unavailable", accentColor = colors.error)
        }

        Spacer(modifier = Modifier.height(12.dp))
        Text(
            text = videoInfo.title,
            style = MaterialTheme.typography.headlineMedium,
            color = colors.textPrimary,
        )
        Spacer(modifier = Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.Top) {
            Icon(
                imageVector = Icons.Filled.Info,
                contentDescription = null,
                tint = colors.warning,
                modifier = Modifier.size(20.dp),
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = videoInfo.statusMessage,
                style = MaterialTheme.typography.bodyLarge,
                color = colors.textSecondary,
            )
        }
        Spacer(modifier = Modifier.height(18.dp))
        if (isYouTube) {
            GlowingPrimaryButton(
                text = "Open in Official YouTube App",
                onClick = {
                    val viewIntent = android.content.Intent(
                        android.content.Intent.ACTION_VIEW,
                        android.net.Uri.parse(videoInfo.normalizedUrl),
                    )
                    runCatching { context.startActivity(viewIntent) }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("open_official_youtube_button"),
            )
            Spacer(modifier = Modifier.height(10.dp))
        }
        GlassSecondaryButton(
            text = "Close",
            onClick = onDismiss,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun ErrorLinkContent(
    title: String,
    message: String,
    rawInput: String,
    enable3D: Boolean,
    onDismiss: () -> Unit,
) {
    val colors = LTTheme.colors
    Glassmorphic3DCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("error_link_card"),
        enable3D = enable3D,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                imageVector = Icons.Filled.ErrorOutline,
                contentDescription = null,
                tint = colors.error,
                modifier = Modifier.size(28.dp),
            )
            Spacer(modifier = Modifier.width(12.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                color = colors.error,
            )
        }
        Spacer(modifier = Modifier.height(10.dp))
        Text(
            text = message,
            style = MaterialTheme.typography.bodyLarge,
            color = colors.textPrimary,
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = rawInput,
            style = MaterialTheme.typography.labelMedium,
            color = colors.textSecondary,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(modifier = Modifier.height(18.dp))
        GlassSecondaryButton(
            text = "Dismiss",
            onClick = onDismiss,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun MetadataChip(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    text: String,
) {
    val colors = LTTheme.colors
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = colors.secondary,
            modifier = Modifier.size(16.dp),
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium,
            color = colors.textSecondary,
        )
    }
}
