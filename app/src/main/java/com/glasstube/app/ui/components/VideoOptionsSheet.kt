package com.glasstube.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.PersonOutline
import androidx.compose.material.icons.outlined.PlaylistAdd
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.ThumbUp
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.NotInterested
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Tag
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.glasstube.app.data.extractor.VideoItem
import com.glasstube.app.ui.theme.MonochromeColors
import com.glasstube.app.util.Formatters
import com.glasstube.app.util.VideoCode

private val SheetGradient = Brush.verticalGradient(
    colors = listOf(Color(0xFF121215), Color(0xFF09090B))
)
private val SheetBorderColor = Color(0xFF202024)
private val SheetCardBg = Color(0xFF0E0E11)

/**
 * Monochrome bottom sheet opened from any video card's three-dot menu.
 * Includes Interested / Not interested / Don't recommend channel to actively train recommendations,
 * plus Watch later, Save to playlist, Download, Share, and Go to channel.
 */
@Composable
fun VideoOptionsSheet(
    video: VideoItem,
    isInterested: Boolean,
    isInWatchLater: Boolean,
    isChannelMuted: Boolean,
    onInterested: () -> Unit,
    onNotInterested: () -> Unit,
    onMuteChannel: () -> Unit,
    onToggleWatchLater: () -> Unit,
    onSaveToPlaylist: () -> Unit,
    onDownload: () -> Unit,
    onCopyCode: ((String) -> Unit)? = null,
    onShare: () -> Unit,
    onOpenChannel: () -> Unit,
    onDismiss: () -> Unit
) {
    val videoCode = remember(video.url) { VideoCode.fromVideoUrl(video.url) }
    val dismissInteraction = remember { MutableInteractionSource() }
    val consumeInteraction = remember { MutableInteractionSource() }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xB8000000))
            .clickable(interactionSource = dismissInteraction, indication = null, onClick = onDismiss),
        contentAlignment = Alignment.BottomCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
                .background(SheetGradient)
                .border(
                    width = 1.dp,
                    color = SheetBorderColor,
                    shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
                )
                .clickable(interactionSource = consumeInteraction, indication = null, onClick = {})
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Drag handle pill
            Box(
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
                    .width(38.dp)
                    .height(4.dp)
                    .clip(RoundedCornerShape(50))
                    .background(Color(0xFF48484C))
            )

            // Compact video preview header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .width(96.dp)
                        .aspectRatio(16f / 9f)
                        .clip(RoundedCornerShape(10.dp))
                        .background(MonochromeColors.Graphite)
                ) {
                    HighResThumbnail(
                        videoUrl = video.url,
                        fallbackThumbnailUrl = video.thumbnailUrl,
                        contentDescription = video.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                    val badge = if (video.isLive) "LIVE" else Formatters.formatDuration(video.durationSeconds)
                    if (badge.isNotBlank()) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .padding(4.dp)
                                .clip(RoundedCornerShape(4.dp))
                                .background(if (video.isLive) MonochromeColors.LiveAccent else Color(0xCC000000))
                                .padding(horizontal = 4.dp, vertical = 1.dp)
                        ) {
                            Text(
                                text = badge,
                                style = MaterialTheme.typography.labelSmall.copy(color = Color.White, fontWeight = FontWeight.SemiBold)
                            )
                        }
                    }
                }
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(
                        text = video.title,
                        style = MaterialTheme.typography.titleSmall.copy(
                            color = Color.White,
                            fontWeight = FontWeight.SemiBold
                        ),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = listOfNotNull(
                            video.channelName.takeIf { it.isNotBlank() },
                            video.uploadedText.takeIf { it.isNotBlank() }
                        ).joinToString(" • "),
                        style = MaterialTheme.typography.labelSmall,
                        color = MonochromeColors.Silver,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(onClick = onDismiss, modifier = Modifier.size(34.dp)) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Close",
                        tint = MonochromeColors.Silver,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            // Group 1: Recommendation tuning controls
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(SheetCardBg)
                    .border(0.8.dp, SheetBorderColor, RoundedCornerShape(18.dp))
            ) {
                VideoOptionRow(
                    icon = if (isInterested) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                    title = if (isInterested) "Interested (Saved)" else "Interested",
                    subtitle = "Show more videos like this in Home",
                    highlighted = isInterested,
                    trailingCheck = isInterested,
                    onClick = {
                        onInterested()
                        onDismiss()
                    }
                )
                HorizontalDivider(thickness = 0.6.dp, color = SheetBorderColor, modifier = Modifier.padding(horizontal = 14.dp))
                VideoOptionRow(
                    icon = Icons.Rounded.NotInterested,
                    title = "Not interested",
                    subtitle = "Hide this video & tune recommendations",
                    onClick = {
                        onNotInterested()
                        onDismiss()
                    }
                )
                if (video.channelName.isNotBlank() || video.channelUrl.isNotBlank()) {
                    HorizontalDivider(thickness = 0.6.dp, color = SheetBorderColor, modifier = Modifier.padding(horizontal = 14.dp))
                    VideoOptionRow(
                        icon = Icons.Rounded.Block,
                        title = if (isChannelMuted) "Channel hidden" else "Don't recommend channel",
                        subtitle = if (video.channelName.isNotBlank()) "Hide uploads from ${video.channelName}" else "Stop recommending this creator",
                        trailingCheck = isChannelMuted,
                        onClick = {
                            onMuteChannel()
                            onDismiss()
                        }
                    )
                }
            }

            // Group 2: Library, Download, Share & Channel
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(SheetCardBg)
                    .border(0.8.dp, SheetBorderColor, RoundedCornerShape(18.dp))
            ) {
                VideoOptionRow(
                    icon = if (isInWatchLater) Icons.Rounded.Schedule else Icons.Outlined.Schedule,
                    title = if (isInWatchLater) "Remove from Watch later" else "Save to Watch later",
                    trailingCheck = isInWatchLater,
                    onClick = {
                        onToggleWatchLater()
                        onDismiss()
                    }
                )
                HorizontalDivider(thickness = 0.6.dp, color = SheetBorderColor, modifier = Modifier.padding(horizontal = 14.dp))
                VideoOptionRow(
                    icon = Icons.Outlined.PlaylistAdd,
                    title = "Save to playlist",
                    onClick = {
                        onDismiss()
                        onSaveToPlaylist()
                    }
                )
                if (!video.isLive) {
                    HorizontalDivider(thickness = 0.6.dp, color = SheetBorderColor, modifier = Modifier.padding(horizontal = 14.dp))
                    VideoOptionRow(
                        icon = Icons.Outlined.Download,
                        title = "Download",
                        subtitle = "Save offline & boost similar topics",
                        onClick = {
                            onDownload()
                            onDismiss()
                        }
                    )
                }
                if (!videoCode.isNullOrBlank() && onCopyCode != null) {
                    HorizontalDivider(thickness = 0.6.dp, color = SheetBorderColor, modifier = Modifier.padding(horizontal = 14.dp))
                    VideoOptionRow(
                        icon = Icons.Rounded.Tag,
                        title = "Copy video code",
                        subtitle = videoCode,
                        onClick = {
                            onCopyCode(videoCode)
                            onDismiss()
                        }
                    )
                }
                HorizontalDivider(thickness = 0.6.dp, color = SheetBorderColor, modifier = Modifier.padding(horizontal = 14.dp))
                VideoOptionRow(
                    icon = Icons.Outlined.Share,
                    title = "Share",
                    onClick = {
                        onShare()
                        onDismiss()
                    }
                )
                if (video.channelUrl.isNotBlank()) {
                    HorizontalDivider(thickness = 0.6.dp, color = SheetBorderColor, modifier = Modifier.padding(horizontal = 14.dp))
                    VideoOptionRow(
                        icon = Icons.Outlined.PersonOutline,
                        title = "Go to channel",
                        subtitle = video.channelName.takeIf { it.isNotBlank() },
                        onClick = {
                            onDismiss()
                            onOpenChannel()
                        }
                    )
                }
            }

            Spacer(modifier = Modifier.height(4.dp))
        }
    }
}

@Composable
private fun VideoOptionRow(
    icon: ImageVector,
    title: String,
    subtitle: String? = null,
    highlighted: Boolean = false,
    trailingCheck: Boolean = false,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(if (highlighted) Color(0xFF232327) else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(CircleShape)
                .background(if (highlighted) Color(0xFFF5F5F7) else Color(0xFF1A1A1E)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (highlighted) Color.Black else Color.White,
                modifier = Modifier.size(18.dp)
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge.copy(
                    color = Color.White,
                    fontWeight = if (highlighted) FontWeight.SemiBold else FontWeight.Medium
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = MonochromeColors.Silver,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        if (trailingCheck) {
            Icon(
                imageVector = Icons.Rounded.Check,
                contentDescription = null,
                tint = Color(0xFFF5F5F7),
                modifier = Modifier.size(18.dp)
            )
        }
    }
}
