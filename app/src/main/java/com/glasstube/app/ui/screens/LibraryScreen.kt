package com.glasstube.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PlaylistPlay
import androidx.compose.material.icons.rounded.SaveAlt
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SwitchAccount
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.glasstube.app.data.account.AccountSession
import com.glasstube.app.data.extractor.TasteSummary
import com.glasstube.app.data.local.DownloadEntity
import com.glasstube.app.data.local.DownloadStatus
import com.glasstube.app.data.local.PlaylistEntity
import com.glasstube.app.data.local.PlaylistItemEntity
import com.glasstube.app.data.local.WatchHistoryEntity
import com.glasstube.app.ui.components.HighResThumbnail
import com.glasstube.app.ui.theme.GlassActionBox
import com.glasstube.app.ui.theme.MonochromeColors
import com.glasstube.app.util.Formatters
import dev.chrisbanes.haze.HazeState
import kotlinx.coroutines.launch

private val ProfileCardGradient = Brush.verticalGradient(
    colors = listOf(Color(0xFF121215), Color(0xFF09090B))
)
private val ProfileBorderColor = Color(0xFF202024)
private val ProfilePrimaryPill = Color(0xFFF5F5F7)
private val ProfileSecondaryPill = Color(0xFF1A1A1E)

/**
 * Clean, smooth monochrome Profile / "You" screen matching the Home top bar & bottom dock language.
 */
@Composable
fun LibraryScreen(
    session: AccountSession,
    isYouTubeConnected: Boolean = false,
    tasteSummary: TasteSummary = TasteSummary(),
    downloads: List<DownloadEntity>,
    history: List<WatchHistoryEntity>,
    playlists: List<PlaylistEntity>,
    playlistItems: List<PlaylistItemEntity>,
    exportStatusMessage: String? = null,
    topContentPadding: Dp,
    bottomContentPadding: Dp,
    onOpenAccount: () -> Unit,
    onOpenYourChannel: () -> Unit = {},
    onOpenSearch: () -> Unit = {},
    onOpenSettings: () -> Unit,
    onOpenPlaylist: (PlaylistEntity) -> Unit,
    onOpenCreatePlaylist: () -> Unit,
    onPlayOffline: (DownloadEntity) -> Unit,
    onExportDownload: (DownloadEntity) -> Unit = {},
    onDeleteDownload: (DownloadEntity) -> Unit,
    onPlayHistoryVideo: (String) -> Unit,
    onDeleteHistoryItem: (String) -> Unit,
    onClearHistory: () -> Unit,
    modifier: Modifier = Modifier,
    hazeState: HazeState? = null
) {
    var expandFullHistory by rememberSaveable { mutableStateOf(false) }
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()

    val scrollToSection: (String) -> Unit = { target ->
        scope.launch {
            val histRows = if (history.isEmpty() || !expandFullHistory) 1 else history.size
            val idx = when (target) {
                "history" -> 3
                "playlists" -> 3 + histRows + 1
                "downloads" -> 3 + histRows + 1 + 1 + playlists.size
                else -> 0
            }
            listState.animateScrollToItem(idx.coerceAtLeast(0))
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MonochromeColors.Obsidian)
    ) {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(top = topContentPadding, bottom = bottomContentPadding)
        ) {
            // 0: Minimal Top Bar
            item(key = "profile_top_bar") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier
                            .height(40.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(Color(0xFF121215))
                            .border(0.8.dp, ProfileBorderColor, RoundedCornerShape(14.dp))
                            .clickable(onClick = onOpenAccount)
                            .padding(start = 6.dp, end = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(26.dp)
                                .clip(CircleShape)
                                .background(Color(0xFF202024)),
                            contentAlignment = Alignment.Center
                        ) {
                            if (session.avatarUrl.isNotBlank()) {
                                AsyncImage(
                                    model = session.avatarUrl,
                                    contentDescription = session.displayName,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            } else {
                                Text(
                                    text = session.displayName.ifBlank { session.username }
                                        .firstOrNull()?.uppercaseChar()?.toString() ?: "P",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        color = Color.White,
                                        fontWeight = FontWeight.Bold
                                    )
                                )
                            }
                        }
                        Text(
                            text = "Accounts",
                            style = MaterialTheme.typography.labelLarge.copy(
                                color = Color.White,
                                fontWeight = FontWeight.SemiBold
                            )
                        )
                        Icon(
                            imageVector = Icons.Rounded.KeyboardArrowDown,
                            contentDescription = "Switch account",
                            tint = MonochromeColors.Silver,
                            modifier = Modifier.size(18.dp)
                        )
                    }

                    GlassActionBox(
                        hazeState = hazeState,
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Row(
                            modifier = Modifier.height(40.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(onClick = onOpenSearch, modifier = Modifier.size(42.dp)) {
                                Icon(
                                    imageVector = Icons.Rounded.Search,
                                    contentDescription = "Search",
                                    tint = Color.White,
                                    modifier = Modifier.size(21.dp)
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .width(0.8.dp)
                                    .height(18.dp)
                                    .background(Color(0x28FFFFFF))
                            )
                            IconButton(onClick = onOpenSettings, modifier = Modifier.size(42.dp)) {
                                Icon(
                                    imageVector = Icons.Outlined.Settings,
                                    contentDescription = "Settings",
                                    tint = Color.White,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }
                }
            }

            // 1: Elevated Monochrome Hero Profile Card
            item(key = "profile_hero") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 6.dp)
                        .clip(RoundedCornerShape(24.dp))
                        .background(ProfileCardGradient)
                        .border(1.dp, ProfileBorderColor, RoundedCornerShape(24.dp))
                        .padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(onClick = onOpenAccount),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Box(modifier = Modifier.size(68.dp)) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .clip(CircleShape)
                                    .background(Color(0xFF1A1A1E))
                                    .border(1.2.dp, Color(0xFF3E3E42), CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                when {
                                    session.avatarUrl.isNotBlank() -> {
                                        AsyncImage(
                                            model = session.avatarUrl,
                                            contentDescription = session.displayName,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                    }
                                    session.displayName.isNotBlank() || session.username.isNotBlank() -> {
                                        Text(
                                            text = session.displayName.ifBlank { session.username }
                                                .firstOrNull()?.uppercaseChar()?.toString() ?: "P",
                                            style = MaterialTheme.typography.headlineMedium.copy(
                                                color = Color.White,
                                                fontWeight = FontWeight.Bold
                                            )
                                        )
                                    }
                                    else -> {
                                        Icon(
                                            imageVector = Icons.Rounded.Person,
                                            contentDescription = null,
                                            tint = Color.White,
                                            modifier = Modifier.size(30.dp)
                                        )
                                    }
                                }
                            }
                            if (isYouTubeConnected) {
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.BottomEnd)
                                        .size(16.dp)
                                        .clip(CircleShape)
                                        .background(Color(0xFF121215))
                                        .padding(2.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .clip(CircleShape)
                                            .background(MonochromeColors.OnlineGreen)
                                    )
                                }
                            }
                        }

                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text(
                                text = session.displayName.ifBlank { "PixcleTube" },
                                style = MaterialTheme.typography.headlineSmall.copy(
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = "@${session.username.ifBlank { "local" }}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MonochromeColors.Silver,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(50))
                                        .background(Color(0xFF1A1A1E))
                                        .padding(horizontal = 8.dp, vertical = 2.dp)
                                ) {
                                    Text(
                                        text = if (isYouTubeConnected) "Synced" else "Local",
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            color = if (isYouTubeConnected) ProfilePrimaryPill else MonochromeColors.Silver,
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    )
                                }
                            }
                        }

                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                            contentDescription = "Manage account",
                            tint = MonochromeColors.Silver,
                            modifier = Modifier.size(22.dp)
                        )
                    }

                    // Compact scannable stats strip
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(Color(0xFF141416))
                            .border(0.7.dp, ProfileBorderColor, RoundedCornerShape(16.dp))
                            .padding(vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        ProfileStatCell(
                            count = history.size,
                            label = "History",
                            onClick = { scrollToSection("history") },
                            modifier = Modifier.weight(1f)
                        )
                        Box(modifier = Modifier.width(0.8.dp).height(26.dp).background(ProfileBorderColor))
                        ProfileStatCell(
                            count = playlists.size,
                            label = "Playlists",
                            onClick = { scrollToSection("playlists") },
                            modifier = Modifier.weight(1f)
                        )
                        Box(modifier = Modifier.width(0.8.dp).height(26.dp).background(ProfileBorderColor))
                        ProfileStatCell(
                            count = downloads.size,
                            label = "Offline",
                            onClick = { scrollToSection("downloads") },
                            modifier = Modifier.weight(1f)
                        )
                    }

                    // Primary + secondary pills
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(42.dp)
                                .clip(RoundedCornerShape(50))
                                .background(ProfilePrimaryPill)
                                .clickable(onClick = onOpenYourChannel),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "View channel",
                                style = MaterialTheme.typography.labelLarge.copy(
                                    color = Color.Black,
                                    fontWeight = FontWeight.SemiBold
                                )
                            )
                        }
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(42.dp)
                                .clip(RoundedCornerShape(50))
                                .background(ProfileSecondaryPill)
                                .clickable(onClick = onOpenAccount),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "Manage account",
                                style = MaterialTheme.typography.labelLarge.copy(
                                    color = Color.White,
                                    fontWeight = FontWeight.SemiBold
                                )
                            )
                        }
                    }
                }
            }

            // 2: Quick Action Pills Row
            item(key = "profile_quick_actions") {
                LazyRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp, bottom = 6.dp),
                    contentPadding = PaddingValues(horizontal = 14.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    item(key = "qa_playlist") {
                        ProfileActionChip(
                            icon = Icons.Rounded.Add,
                            label = "New playlist",
                            onClick = onOpenCreatePlaylist
                        )
                    }
                    item(key = "qa_downloads") {
                        ProfileActionChip(
                            icon = Icons.Outlined.Download,
                            label = "Downloads",
                            onClick = { scrollToSection("downloads") }
                        )
                    }
                    item(key = "qa_switch") {
                        ProfileActionChip(
                            icon = Icons.Rounded.SwitchAccount,
                            label = "Switch account",
                            onClick = onOpenAccount
                        )
                    }
                    if (tasteSummary.totalSignals > 0) {
                        item(key = "qa_taste") {
                            val topLabel = tasteSummary.topCategories.firstOrNull()
                                ?: "${tasteSummary.totalSignals} signals"
                            ProfileActionChip(
                                icon = Icons.Outlined.AutoAwesome,
                                label = "Taste: $topLabel",
                                onClick = onOpenAccount
                            )
                        }
                    }
                    item(key = "qa_settings") {
                        ProfileActionChip(
                            icon = Icons.Outlined.Settings,
                            label = "Settings",
                            onClick = onOpenSettings
                        )
                    }
                }
            }

            // 3: History Header
            item(key = "history_header") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(enabled = history.isNotEmpty()) { expandFullHistory = !expandFullHistory }
                        .padding(start = 16.dp, end = 14.dp, top = 16.dp, bottom = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "History",
                            style = MaterialTheme.typography.titleLarge.copy(
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )
                        )
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                            contentDescription = null,
                            tint = MonochromeColors.Silver,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    if (history.isNotEmpty()) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (expandFullHistory) {
                                Text(
                                    text = "Clear all",
                                    style = MaterialTheme.typography.labelMedium.copy(color = MonochromeColors.Silver),
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(50))
                                        .background(ProfileSecondaryPill)
                                        .clickable(onClick = onClearHistory)
                                        .padding(horizontal = 10.dp, vertical = 5.dp)
                                )
                            }
                            Text(
                                text = if (expandFullHistory) "Show less" else "See all",
                                style = MaterialTheme.typography.labelMedium.copy(color = Color.White),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(50))
                                    .background(ProfileSecondaryPill)
                                    .clickable { expandFullHistory = !expandFullHistory }
                                    .padding(horizontal = 10.dp, vertical = 5.dp)
                            )
                        }
                    }
                }
            }

            if (history.isEmpty()) {
                item(key = "empty_history") {
                    Box(modifier = Modifier.padding(horizontal = 14.dp, vertical = 4.dp)) {
                        EmptyLibraryCard(
                            icon = Icons.Rounded.History,
                            title = "No watch history yet",
                            body = "Videos you watch will show up here for quick resume."
                        )
                    }
                }
            } else if (!expandFullHistory) {
                item(key = "history_carousel") {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 14.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(history.take(20), key = { "hist_card_${it.videoUrl}" }) { entry ->
                            HistoryCarouselCard(
                                entry = entry,
                                onPlay = { onPlayHistoryVideo(entry.videoUrl) },
                                onDelete = { onDeleteHistoryItem(entry.videoUrl) }
                            )
                        }
                    }
                }
            } else {
                items(history, key = { "hist_row_${it.videoUrl}" }) { entry ->
                    HistoryItemRow(
                        entry = entry,
                        onPlay = { onPlayHistoryVideo(entry.videoUrl) },
                        onDelete = { onDeleteHistoryItem(entry.videoUrl) }
                    )
                }
            }

            // Playlists / Library Header
            item(key = "library_header") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 14.dp, top = 22.dp, bottom = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Playlists",
                        style = MaterialTheme.typography.titleLarge.copy(
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                    )
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(ProfileSecondaryPill)
                            .clickable(onClick = onOpenCreatePlaylist)
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = "New playlist",
                            tint = Color.White,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "New",
                            style = MaterialTheme.typography.labelMedium.copy(
                                color = Color.White,
                                fontWeight = FontWeight.SemiBold
                            )
                        )
                    }
                }
            }

            items(playlists, key = { "lib_pl_${it.id}" }) { playlist ->
                val items = playlistItems.filter { it.playlistId == playlist.id }
                StackedPlaylistRow(
                    playlist = playlist,
                    items = items,
                    isWatchLater = playlist.id == "watch_later",
                    onClick = { onOpenPlaylist(playlist) }
                )
            }

            // Offline Downloads Header
            item(key = "downloads_header") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 16.dp, top = 22.dp, bottom = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Downloads (${downloads.size})",
                        style = MaterialTheme.typography.titleLarge.copy(
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                    )
                }
            }

            if (!exportStatusMessage.isNullOrBlank()) {
                item(key = "export_status_banner") {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 6.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(Color(0xFF121215))
                            .border(0.8.dp, ProfileBorderColor, RoundedCornerShape(14.dp))
                            .padding(horizontal = 14.dp, vertical = 10.dp)
                    ) {
                        Text(
                            text = exportStatusMessage,
                            style = MaterialTheme.typography.bodySmall.copy(color = Color.White)
                        )
                    }
                }
            }

            if (downloads.isEmpty()) {
                item(key = "empty_downloads") {
                    Box(modifier = Modifier.padding(horizontal = 14.dp, vertical = 4.dp)) {
                        EmptyLibraryCard(
                            icon = Icons.Rounded.Download,
                            title = "No offline downloads",
                            body = "Tap Download on any video to save it for offline watching."
                        )
                    }
                }
            } else {
                items(downloads, key = { it.videoUrl }) { download ->
                    DownloadItemRow(
                        download = download,
                        onPlay = { onPlayOffline(download) },
                        onExportToDevice = { onExportDownload(download) },
                        onDelete = { onDeleteDownload(download) }
                    )
                }
            }
        }
    }
}

@Composable
private fun ProfileStatCell(
    count: Int,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = count.toString(),
            style = MaterialTheme.typography.titleMedium.copy(
                color = Color.White,
                fontWeight = FontWeight.Bold
            )
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MonochromeColors.Silver
        )
    }
}

@Composable
private fun ProfileActionChip(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(Color(0xFF121215))
            .border(0.8.dp, ProfileBorderColor, RoundedCornerShape(50))
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = Color.White,
            modifier = Modifier.size(16.dp)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium.copy(
                color = Color.White,
                fontWeight = FontWeight.Medium
            ),
            maxLines = 1,
            softWrap = false
        )
    }
}

@Composable
private fun HistoryCarouselCard(
    entry: WatchHistoryEntity,
    onPlay: () -> Unit,
    onDelete: () -> Unit
) {
    val progress = if (entry.durationSeconds > 0L) {
        (entry.positionMs.toFloat() / (entry.durationSeconds * 1000f)).coerceIn(0f, 1f)
    } else 0f

    Column(
        modifier = Modifier
            .width(164.dp)
            .clickable(onClick = onPlay)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .clip(RoundedCornerShape(12.dp))
                .background(MonochromeColors.Graphite)
        ) {
            HighResThumbnail(
                videoUrl = entry.videoUrl,
                fallbackThumbnailUrl = entry.thumbnailUrl,
                contentDescription = entry.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            val dur = Formatters.formatDuration(entry.durationSeconds)
            if (dur.isNotBlank()) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(6.dp)
                        .clip(RoundedCornerShape(5.dp))
                        .background(Color(0xCC000000))
                        .padding(horizontal = 5.dp, vertical = 1.dp)
                ) {
                    Text(
                        text = dur,
                        style = MaterialTheme.typography.labelSmall.copy(
                            color = Color.White,
                            fontWeight = FontWeight.SemiBold
                        )
                    )
                }
            }
            if (progress > 0.02f) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .fillMaxWidth()
                        .height(3.dp)
                        .background(Color(0x66000000))
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxHeight()
                            .fillMaxWidth(progress)
                            .background(ProfilePrimaryPill)
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(7.dp))
        Row(verticalAlignment = Alignment.Top) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = entry.title,
                    style = MaterialTheme.typography.labelLarge.copy(
                        color = Color.White,
                        fontWeight = FontWeight.Medium
                    ),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = entry.channelName,
                    style = MaterialTheme.typography.labelSmall,
                    color = MonochromeColors.Silver,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            IconButton(
                onClick = onDelete,
                modifier = Modifier.size(24.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = "Remove from history",
                    tint = MonochromeColors.Silver,
                    modifier = Modifier.size(15.dp)
                )
            }
        }
    }
}

@Composable
private fun StackedPlaylistRow(
    playlist: PlaylistEntity,
    items: List<PlaylistItemEntity>,
    isWatchLater: Boolean,
    onClick: () -> Unit
) {
    val coverUrl = items.firstOrNull()?.thumbnailUrl.orEmpty()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .width(136.dp)
                .height(82.dp)
        ) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .width(114.dp)
                    .height(14.dp)
                    .clip(RoundedCornerShape(topStart = 10.dp, topEnd = 10.dp))
                    .background(Color(0xFF3A3A3E))
            )
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .height(74.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color(0xFF121215))
                    .border(0.6.dp, ProfileBorderColor, RoundedCornerShape(12.dp)),
                contentAlignment = Alignment.Center
            ) {
                if (coverUrl.isNotBlank()) {
                    AsyncImage(
                        model = coverUrl,
                        contentDescription = playlist.name,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Icon(
                        imageVector = if (isWatchLater) Icons.Outlined.Schedule else Icons.Rounded.PlaylistPlay,
                        contentDescription = null,
                        tint = MonochromeColors.Silver,
                        modifier = Modifier.size(30.dp)
                    )
                }

                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(6.dp)
                        .size(26.dp)
                        .clip(CircleShape)
                        .background(Color(0xCC1C1C1E))
                        .border(0.8.dp, Color(0x44FFFFFF), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (isWatchLater) Icons.Outlined.Schedule else Icons.Rounded.PlaylistPlay,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(15.dp)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.width(14.dp))

        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(
                text = playlist.name,
                style = MaterialTheme.typography.titleMedium.copy(
                    color = Color.White,
                    fontWeight = FontWeight.SemiBold
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = if (items.isEmpty()) "Empty playlist" else "${items.size} video${if (items.size == 1) "" else "s"}",
                style = MaterialTheme.typography.bodySmall,
                color = MonochromeColors.Silver
            )
        }

        Icon(
            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
            contentDescription = "Open playlist",
            tint = MonochromeColors.Silver,
            modifier = Modifier.size(20.dp)
        )
    }
}

@Composable
private fun DownloadItemRow(
    download: DownloadEntity,
    onPlay: () -> Unit,
    onExportToDevice: () -> Unit,
    onDelete: () -> Unit
) {
    val isReady = download.status == DownloadStatus.COMPLETED
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 5.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(Color(0xFF0E0E11))
            .border(0.8.dp, ProfileBorderColor, RoundedCornerShape(16.dp))
            .clickable(enabled = isReady, onClick = onPlay)
            .padding(10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .width(120.dp)
                .aspectRatio(16f / 9f)
                .clip(RoundedCornerShape(10.dp))
                .background(MonochromeColors.Graphite),
            contentAlignment = Alignment.Center
        ) {
            HighResThumbnail(
                videoUrl = download.videoUrl,
                fallbackThumbnailUrl = download.thumbnailUrl,
                contentDescription = download.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(5.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(Color(0xCC000000))
                    .padding(3.dp)
            ) {
                Icon(
                    imageVector = if (download.isAudioOnly) Icons.Rounded.Headphones else Icons.Rounded.PlayArrow,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(13.dp)
                )
            }
        }

        Spacer(modifier = Modifier.width(12.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = download.title,
                style = MaterialTheme.typography.titleSmall.copy(color = Color.White),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(3.dp))
            val statusLabel = when (download.status) {
                DownloadStatus.QUEUED -> "Queued • ${download.qualityLabel}"
                DownloadStatus.DOWNLOADING -> "${download.progressPercent}% • ${Formatters.formatBytes(download.downloadedBytes)}"
                DownloadStatus.COMPLETED -> "${download.qualityLabel} • ${Formatters.formatBytes(download.totalBytes)}"
                DownloadStatus.FAILED -> download.errorMessage ?: "Download failed"
            }
            Text(
                text = statusLabel,
                style = MaterialTheme.typography.labelSmall,
                color = MonochromeColors.Silver,
                maxLines = 1
            )
            if (download.status == DownloadStatus.DOWNLOADING || download.status == DownloadStatus.QUEUED) {
                Spacer(modifier = Modifier.height(6.dp))
                LinearProgressIndicator(
                    progress = { download.progressPercent / 100f },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(3.dp)
                        .clip(RoundedCornerShape(50)),
                    color = ProfilePrimaryPill,
                    trackColor = Color(0xFF202024)
                )
            }
        }

        if (isReady) {
            IconButton(onClick = onExportToDevice, modifier = Modifier.size(34.dp)) {
                Icon(
                    imageVector = Icons.Rounded.SaveAlt,
                    contentDescription = "Save to device",
                    tint = Color.White,
                    modifier = Modifier.size(19.dp)
                )
            }
        }
        IconButton(onClick = onDelete, modifier = Modifier.size(34.dp)) {
            Icon(
                imageVector = Icons.Rounded.DeleteOutline,
                contentDescription = "Remove download",
                tint = MonochromeColors.Silver,
                modifier = Modifier.size(19.dp)
            )
        }
    }
}

@Composable
private fun HistoryItemRow(
    entry: WatchHistoryEntity,
    onPlay: () -> Unit,
    onDelete: () -> Unit
) {
    val progress = if (entry.durationSeconds > 0L) {
        (entry.positionMs.toFloat() / (entry.durationSeconds * 1000f)).coerceIn(0f, 1f)
    } else 0f

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onPlay)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .width(136.dp)
                .aspectRatio(16f / 9f)
                .clip(RoundedCornerShape(10.dp))
                .background(MonochromeColors.Graphite)
        ) {
            HighResThumbnail(
                videoUrl = entry.videoUrl,
                fallbackThumbnailUrl = entry.thumbnailUrl,
                contentDescription = entry.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            if (progress > 0.02f) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .fillMaxWidth()
                        .height(3.dp)
                        .background(Color(0x66000000))
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxHeight()
                            .fillMaxWidth(progress)
                            .background(ProfilePrimaryPill)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.width(12.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = entry.title,
                style = MaterialTheme.typography.titleSmall.copy(color = Color.White),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(3.dp))
            Text(
                text = entry.channelName,
                style = MaterialTheme.typography.labelSmall,
                color = MonochromeColors.Silver,
                maxLines = 1
            )
        }

        IconButton(onClick = onDelete, modifier = Modifier.size(34.dp)) {
            Icon(
                imageVector = Icons.Rounded.DeleteOutline,
                contentDescription = "Remove from history",
                tint = MonochromeColors.Silver,
                modifier = Modifier.size(19.dp)
            )
        }
    }
}

@Composable
private fun EmptyLibraryCard(
    icon: ImageVector,
    title: String,
    body: String
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(Color(0xFF0E0E11))
            .border(0.8.dp, ProfileBorderColor, RoundedCornerShape(18.dp))
            .padding(22.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MonochromeColors.Silver,
            modifier = Modifier.size(30.dp)
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium.copy(color = Color.White)
        )
        Spacer(modifier = Modifier.height(3.dp))
        Text(
            text = body,
            style = MaterialTheme.typography.bodySmall,
            color = MonochromeColors.Silver
        )
    }
}
