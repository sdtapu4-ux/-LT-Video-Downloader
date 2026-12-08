package com.lt.videodownloader.ui.downloads

import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRowDefaults
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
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
import com.lt.videodownloader.data.local.DownloadEntity
import com.lt.videodownloader.domain.model.AppSettings
import com.lt.videodownloader.domain.model.DownloadStatus
import com.lt.videodownloader.ui.components.GlassPillBadge
import com.lt.videodownloader.ui.components.GlassSecondaryButton
import com.lt.videodownloader.ui.components.Glassmorphic3DCard
import com.lt.videodownloader.ui.theme.LTTheme

@Composable
fun DownloadsScreen(
    uiState: DownloadsUiState,
    settings: AppSettings,
    onSelectTab: (DownloadManagerTab) -> Unit,
    onPause: (String) -> Unit,
    onResume: (String) -> Unit,
    onCancel: (String) -> Unit,
    onRetry: (String) -> Unit,
    onDelete: (DownloadEntity) -> Unit,
    onOpen: (DownloadEntity) -> Unit,
    onShare: (DownloadEntity) -> Unit,
    onPauseAll: () -> Unit,
    onResumeAll: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LTTheme.colors
    val currentItems = when (uiState.selectedTab) {
        DownloadManagerTab.DOWNLOADING -> uiState.downloading
        DownloadManagerTab.PAUSED -> uiState.paused
        DownloadManagerTab.COMPLETED -> uiState.completed
        DownloadManagerTab.FAILED -> uiState.failed
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .statusBarsPadding(),
    ) {
        // Header + Pause All / Resume All
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column {
                Text(
                    text = "Download Manager",
                    style = MaterialTheme.typography.headlineMedium,
                    color = colors.textPrimary,
                )
                Text(
                    text = "${uiState.downloading.size} active • ${uiState.paused.size} paused",
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textSecondary,
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (uiState.downloading.isNotEmpty()) {
                    GlassSecondaryButton(
                        text = "Pause All",
                        icon = Icons.Filled.Pause,
                        accentColor = colors.warning,
                        onClick = onPauseAll,
                        modifier = Modifier.testTag("pause_all_button"),
                    )
                }
                if (uiState.paused.isNotEmpty()) {
                    GlassSecondaryButton(
                        text = "Resume All",
                        icon = Icons.Filled.PlayArrow,
                        accentColor = colors.secondary,
                        onClick = onResumeAll,
                        modifier = Modifier.testTag("resume_all_button"),
                    )
                }
            }
        }

        val tabs = DownloadManagerTab.entries
        val selectedIndex = tabs.indexOf(uiState.selectedTab)
        ScrollableTabRow(
            selectedTabIndex = selectedIndex,
            containerColor = colors.surface.copy(alpha = 0.4f),
            contentColor = colors.secondary,
            edgePadding = 16.dp,
            indicator = { tabPositions ->
                TabRowDefaults.SecondaryIndicator(
                    modifier = Modifier.tabIndicatorOffset(tabPositions[selectedIndex]),
                    color = colors.secondary,
                )
            },
        ) {
            tabs.forEach { tab ->
                val count = when (tab) {
                    DownloadManagerTab.DOWNLOADING -> uiState.downloading.size
                    DownloadManagerTab.PAUSED -> uiState.paused.size
                    DownloadManagerTab.COMPLETED -> uiState.completed.size
                    DownloadManagerTab.FAILED -> uiState.failed.size
                }
                Tab(
                    selected = uiState.selectedTab == tab,
                    onClick = { onSelectTab(tab) },
                    modifier = Modifier.testTag("download_tab_${tab.name.lowercase()}"),
                    text = {
                        Text(
                            text = "${tab.label} ($count)",
                            style = MaterialTheme.typography.labelLarge,
                        )
                    },
                )
            }
        }

        if (currentItems.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 24.dp, vertical = 48.dp),
                contentAlignment = Alignment.Center,
            ) {
                Glassmorphic3DCard(
                    modifier = Modifier.fillMaxWidth(),
                    enable3D = settings.effective3DEnabled,
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Download,
                            contentDescription = null,
                            tint = colors.primary,
                            modifier = Modifier.size(44.dp),
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            text = "No ${uiState.selectedTab.label.lowercase()} tasks",
                            style = MaterialTheme.typography.titleLarge,
                            color = colors.textPrimary,
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "Shared authorized videos you download will appear here in real time.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.textSecondary,
                        )
                    }
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 14.dp, bottom = 110.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                items(currentItems, key = { it.id }) { entity ->
                    DownloadItemCard(
                        entity = entity,
                        enable3D = settings.effective3DEnabled,
                        onPause = { onPause(entity.id) },
                        onResume = { onResume(entity.id) },
                        onCancel = { onCancel(entity.id) },
                        onRetry = { onRetry(entity.id) },
                        onDelete = { onDelete(entity) },
                        onOpen = { onOpen(entity) },
                        onShare = { onShare(entity) },
                    )
                }
            }
        }
    }
}

@Composable
private fun DownloadItemCard(
    entity: DownloadEntity,
    enable3D: Boolean,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onCancel: () -> Unit,
    onRetry: () -> Unit,
    onDelete: () -> Unit,
    onOpen: () -> Unit,
    onShare: () -> Unit,
) {
    val colors = LTTheme.colors
    val statusColor = when (entity.status) {
        DownloadStatus.DOWNLOADING, DownloadStatus.QUEUED -> colors.secondary
        DownloadStatus.PAUSED -> colors.warning
        DownloadStatus.COMPLETED -> colors.success
        DownloadStatus.FAILED, DownloadStatus.CANCELLED -> colors.error
    }

    Glassmorphic3DCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("download_card_${entity.id}"),
        enable3D = enable3D,
        isHighlighted = entity.status == DownloadStatus.DOWNLOADING,
        contentPadding = 14.dp,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (!entity.thumbnailUrl.isNullOrBlank()) {
                AsyncImage(
                    model = entity.thumbnailUrl,
                    contentDescription = entity.fileName,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(64.dp)
                        .clip(RoundedCornerShape(12.dp)),
                )
            } else {
                Box(
                    modifier = Modifier
                        .size(64.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(
                            Brush.linearGradient(
                                listOf(colors.primary.copy(alpha = 0.25f), colors.secondary.copy(alpha = 0.2f))
                            )
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Filled.Movie,
                        contentDescription = null,
                        tint = colors.secondary,
                        modifier = Modifier.size(28.dp),
                    )
                }
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = entity.fileName,
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(modifier = Modifier.height(4.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    GlassPillBadge(text = entity.qualityLabel, accentColor = colors.primary)
                    GlassPillBadge(text = entity.status.name, accentColor = statusColor)
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        LinearProgressIndicator(
            progress = { entity.downloadProgress.coerceIn(0f, 1f) },
            modifier = Modifier
                .fillMaxWidth()
                .height(6.dp)
                .clip(RoundedCornerShape(50)),
            color = statusColor,
            trackColor = colors.primary.copy(alpha = 0.20f),
        )

        Spacer(modifier = Modifier.height(8.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val remainingBytes = (entity.fileSizeBytes - entity.downloadedBytes).coerceAtLeast(0L)
            val sizeSummary = if (entity.fileSizeBytes > 0L) {
                val base = "${FormatUtils.formatBytes(entity.downloadedBytes)} / ${FormatUtils.formatBytes(entity.fileSizeBytes)}"
                if (entity.status != DownloadStatus.COMPLETED && remainingBytes > 0L) {
                    "$base • ${FormatUtils.formatBytes(remainingBytes)} left"
                } else {
                    base
                }
            } else {
                FormatUtils.formatBytes(entity.downloadedBytes)
            }
            Text(
                text = sizeSummary,
                style = MaterialTheme.typography.labelMedium,
                color = colors.textSecondary,
            )

            val rightMeta = when (entity.status) {
                DownloadStatus.DOWNLOADING -> "${(entity.downloadProgress * 100).toInt()}% • ${FormatUtils.formatSpeed(entity.speedBytesPerSec)}"
                DownloadStatus.QUEUED -> "Queued"
                DownloadStatus.PAUSED -> "${(entity.downloadProgress * 100).toInt()}% • Paused"
                DownloadStatus.COMPLETED -> "100% • Ready"
                DownloadStatus.FAILED, DownloadStatus.CANCELLED -> "Failed"
            }
            Text(
                text = rightMeta,
                style = MaterialTheme.typography.labelMedium,
                color = statusColor,
            )
        }

        if (!entity.errorMessage.isNullOrBlank() && entity.status == DownloadStatus.FAILED) {
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = entity.errorMessage,
                style = MaterialTheme.typography.bodyMedium,
                color = colors.error,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }

        Spacer(modifier = Modifier.height(8.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            when (entity.status) {
                DownloadStatus.DOWNLOADING, DownloadStatus.QUEUED -> {
                    IconButton(
                        onClick = onPause,
                        modifier = Modifier.testTag("pause_btn_${entity.id}"),
                    ) {
                        Icon(Icons.Filled.Pause, contentDescription = "Pause", tint = colors.warning)
                    }
                    IconButton(
                        onClick = onCancel,
                        modifier = Modifier.testTag("cancel_btn_${entity.id}"),
                    ) {
                        Icon(Icons.Filled.Close, contentDescription = "Cancel", tint = colors.error)
                    }
                }
                DownloadStatus.PAUSED -> {
                    IconButton(
                        onClick = onResume,
                        modifier = Modifier.testTag("resume_btn_${entity.id}"),
                    ) {
                        Icon(Icons.Filled.PlayArrow, contentDescription = "Resume", tint = colors.secondary)
                    }
                    IconButton(
                        onClick = onCancel,
                        modifier = Modifier.testTag("cancel_btn_${entity.id}"),
                    ) {
                        Icon(Icons.Filled.Close, contentDescription = "Cancel", tint = colors.error)
                    }
                }
                DownloadStatus.FAILED, DownloadStatus.CANCELLED -> {
                    IconButton(
                        onClick = onRetry,
                        modifier = Modifier.testTag("retry_btn_${entity.id}"),
                    ) {
                        Icon(Icons.Filled.Refresh, contentDescription = "Retry", tint = colors.secondary)
                    }
                    IconButton(
                        onClick = onDelete,
                        modifier = Modifier.testTag("delete_btn_${entity.id}"),
                    ) {
                        Icon(Icons.Filled.Delete, contentDescription = "Delete", tint = colors.error)
                    }
                }
                DownloadStatus.COMPLETED -> {
                    IconButton(
                        onClick = onOpen,
                        modifier = Modifier.testTag("open_btn_${entity.id}"),
                    ) {
                        Icon(Icons.Filled.PlayArrow, contentDescription = "Open video", tint = colors.success)
                    }
                    IconButton(
                        onClick = onShare,
                        modifier = Modifier.testTag("share_btn_${entity.id}"),
                    ) {
                        Icon(Icons.Filled.Share, contentDescription = "Share video", tint = colors.secondary)
                    }
                    IconButton(
                        onClick = onDelete,
                        modifier = Modifier.testTag("delete_btn_${entity.id}"),
                    ) {
                        Icon(Icons.Filled.Delete, contentDescription = "Delete video", tint = colors.error)
                    }
                }
            }
        }
    }
}
