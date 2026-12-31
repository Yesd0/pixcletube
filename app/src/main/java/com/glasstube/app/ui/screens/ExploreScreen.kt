package com.glasstube.app.ui.screens

import android.provider.Settings
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Whatshot
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import kotlinx.coroutines.launch
import com.glasstube.app.data.extractor.VideoItem
import com.glasstube.app.shorts.ShortItem
import com.glasstube.app.ui.HomeFilterOptions
import com.glasstube.app.ui.HomeUiState
import com.glasstube.app.ui.components.ChannelResultCard
import com.glasstube.app.ui.components.LoadingGlassSkeleton
import com.glasstube.app.ui.components.PixcleTubeBrandLogo
import com.glasstube.app.ui.components.ShortThumbnailCard
import com.glasstube.app.ui.components.VideoFeedCard
import com.glasstube.app.ui.theme.FrostedGlassCard
import com.glasstube.app.ui.theme.GlassActionBox
import com.glasstube.app.ui.theme.MonochromeColors
import com.glasstube.app.ui.theme.MonochromeGlassPill
import dev.chrisbanes.haze.HazeState

private val TopBarGradient = Brush.verticalGradient(
    colors = listOf(Color(0xFF121215), Color(0xFF09090B))
)
private val TopBarBottomFillColor = Color(0xFF09090B)
private val TopBarBottomBorderColor = Color(0xFF202024)
private val TopBarChipActiveBg = Color(0xFFF5F5F7)
private val TopBarChipActiveText = Color(0xFF000000)
private val TopBarChipInactiveBg = Color(0xFF1A1A1E)
private val TopBarChipInactiveText = Color(0xFFFFFFFF)
private val TopBarFlareRadius = 28.dp
private const val SmoothCornerK = 0.62f
private val TopBarChipSpringEasing = CubicBezierEasing(0.30f, 1.25f, 0.50f, 1f)

@Composable
private fun rememberTopBarReduceMotion(): Boolean {
    val context = LocalContext.current
    return remember(context) {
        runCatching {
            Settings.Global.getFloat(
                context.contentResolver,
                Settings.Global.ANIMATOR_DURATION_SCALE,
                1f
            ) == 0f
        }.getOrDefault(false)
    }
}

/**
 * Home Page with permanently pinned curved monochrome top bar matching the bottom dock:
 * - Never hides, scrolls away, or collapses; extends cleanly behind the status bar
 * - Gradient #1C1C1E -> #111113, bottom corner radius 28.dp, 1.dp #2C2C2E curved bottom border
 * - 12.dp padding below category chips
 * - Selected chip: #F5F5F7 / black text / 28.dp horizontal padding
 * - Inactive chips: #262628 / white text / 16.dp horizontal padding
 * - Animations match dock: 450ms cubic-bezier(0.3,1.25,0.5,1) width, 300ms color, 0.93 press scale
 * - Scrolls selected chip smoothly into view and respects reduce-motion
 * - Feed scrolls behind the curved bottom edge with exact measured top padding + dock bottom padding
 */
@Composable
fun HomeScreen(
    state: HomeUiState,
    shortsShelf: List<ShortItem> = emptyList(),
    topContentPadding: Dp,
    bottomContentPadding: Dp,
    onSelectFilter: (String) -> Unit,
    onOpenSearch: () -> Unit,
    onOpenSettings: () -> Unit = {},
    onOpenAccount: () -> Unit = {},
    onOpenNotifications: () -> Unit = {},
    onOpenShortsTab: () -> Unit = {},
    userAvatarUrl: String = "",
    userInitial: String = "P",
    onRefresh: () -> Unit,
    onLoadMore: () -> Unit,
    onVideoClick: (String) -> Unit,
    onShortClick: (ShortItem) -> Unit = {},
    onChannelClick: (String) -> Unit,
    modifier: Modifier = Modifier,
    listState: LazyListState = rememberLazyListState(),
    hazeState: HazeState? = null,
    likedVideoUrls: Set<String> = emptySet(),
    onLikeVideo: ((String) -> Unit)? = null,
    onCommentVideo: ((String) -> Unit)? = null,
    onSaveToPlaylist: ((VideoItem) -> Unit)? = null,
    onMoreVideoClick: ((VideoItem) -> Unit)? = null,
    onVideosVisible: ((List<VideoItem>) -> Unit)? = null,
    isChromeVisible: Boolean = true
) {
    val reduceMotion = rememberTopBarReduceMotion()
    val density = LocalDensity.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    var topBarHeightPx by remember { mutableIntStateOf(0) }
    val measuredTopBarHeight = if (topBarHeightPx > 0) {
        with(density) { topBarHeightPx.toDp() }
    } else {
        topContentPadding + 112.dp
    }

    // Pull-to-refresh state with rotation tied directly to finger drag distance
    val pullThresholdPx = with(density) { 84.dp.toPx() }
    val maxPullPx = with(density) { 148.dp.toPx() }
    val pullOffset = remember { Animatable(0f) }
    var armedHapticFired by remember { mutableStateOf(false) }
    val latestIsRefreshing by rememberUpdatedState(state.isRefreshing)

    LaunchedEffect(state.isRefreshing) {
        if (!state.isRefreshing && pullOffset.value > 0f) {
            pullOffset.animateTo(0f, spring(stiffness = 420f, dampingRatio = 0.85f))
            armedHapticFired = false
        }
    }

    val pullNestedScroll = remember(pullThresholdPx, maxPullPx, state.isRefreshing) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (source == NestedScrollSource.UserInput && available.y < 0f && pullOffset.value > 0f) {
                    val consumedY = maxOf(available.y, -pullOffset.value)
                    scope.launch { pullOffset.snapTo((pullOffset.value + consumedY).coerceAtLeast(0f)) }
                    return Offset(0f, consumedY)
                }
                return Offset.Zero
            }

            override fun onPostScroll(
                consumed: Offset,
                available: Offset,
                source: NestedScrollSource
            ): Offset {
                val atTop = listState.firstVisibleItemIndex == 0 && listState.firstVisibleItemScrollOffset == 0
                if (source == NestedScrollSource.UserInput && available.y > 0f && atTop && !state.isRefreshing) {
                    val next = (pullOffset.value + available.y * 0.52f).coerceIn(0f, maxPullPx)
                    if (next >= pullThresholdPx && !armedHapticFired) {
                        armedHapticFired = true
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    } else if (next < pullThresholdPx) {
                        armedHapticFired = false
                    }
                    scope.launch { pullOffset.snapTo(next) }
                    return Offset(0f, available.y)
                }
                return Offset.Zero
            }

            override suspend fun onPreFling(available: Velocity): Velocity {
                if (pullOffset.value >= pullThresholdPx && !state.isRefreshing) {
                    armedHapticFired = false
                    pullOffset.animateTo(pullThresholdPx * 0.78f, spring(stiffness = 420f, dampingRatio = 0.82f))
                    onRefresh()
                    scope.launch {
                        kotlinx.coroutines.delay(250L)
                        if (!latestIsRefreshing && pullOffset.value > 0f) {
                            pullOffset.animateTo(0f, spring(stiffness = 420f, dampingRatio = 0.85f))
                        }
                    }
                } else if (pullOffset.value > 0f) {
                    armedHapticFired = false
                    pullOffset.animateTo(0f, spring(stiffness = 420f, dampingRatio = 0.85f))
                }
                return Velocity.Zero
            }
        }
    }

    val shouldLoadMore by remember {
        derivedStateOf {
            val lastVisible = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
            val total = listState.layoutInfo.totalItemsCount
            total > 0 && lastVisible >= total - 5
        }
    }

    // Infinite Home scrolling: trigger on scroll/size advance (not isLoadingMore toggle) to avoid tight retry loops
    LaunchedEffect(shouldLoadMore, state.videos.size, state.isLoading) {
        if (shouldLoadMore && state.videos.isNotEmpty() && !state.isLoading && !state.isLoadingMore) {
            onLoadMore()
        }
    }

    // Track real visible feed impressions so the 3-unclicked-impression penalty stays accurate
    val visibleVideoUrls by remember(state.videos) {
        derivedStateOf {
            val videoByKey = state.videos.associateBy { "${state.activeFilterKey}_${it.url}" }
            listState.layoutInfo.visibleItemsInfo.mapNotNull { info ->
                videoByKey[info.key]
            }
        }
    }
    LaunchedEffect(visibleVideoUrls) {
        if (visibleVideoUrls.isNotEmpty() && onVideosVisible != null) {
            onVideosVisible(visibleVideoUrls)
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MonochromeColors.Obsidian)
            .nestedScroll(pullNestedScroll)
    ) {
        // Feed scrolls cleanly behind the curved top bar and above the bottom dock
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer { translationY = pullOffset.value * 0.45f },
            contentPadding = PaddingValues(top = measuredTopBarHeight, bottom = bottomContentPadding)
        ) {
            when {
                state.activeFilterKey == "for_you" && state.isColdStart -> {
                    item(key = "home_cold_start") {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 24.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            FrostedGlassCard(modifier = Modifier.fillMaxWidth()) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(24.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Search,
                                        contentDescription = null,
                                        tint = MonochromeColors.PureLight,
                                        modifier = Modifier.size(36.dp)
                                    )
                                    Spacer(modifier = Modifier.height(12.dp))
                                    Text(
                                        text = "Search to personalize your feed",
                                        style = MaterialTheme.typography.headlineSmall,
                                        textAlign = TextAlign.Center
                                    )
                                    Spacer(modifier = Modifier.height(8.dp))
                                    Text(
                                        text = "Watch or search videos to tailor Home, or tap Trending above.",
                                        style = MaterialTheme.typography.bodyMedium,
                                        textAlign = TextAlign.Center
                                    )
                                    Spacer(modifier = Modifier.height(16.dp))
                                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(50))
                                                .background(MonochromeColors.SoftIcePill)
                                                .clickable(onClick = onOpenSearch)
                                                .padding(horizontal = 20.dp, vertical = 10.dp)
                                        ) {
                                            Text(
                                                text = "Search",
                                                style = MaterialTheme.typography.labelLarge.copy(
                                                    color = MonochromeColors.Obsidian
                                                )
                                            )
                                        }
                                        MonochromeGlassPill(
                                            label = "Trending",
                                            icon = Icons.Rounded.Whatshot,
                                            selected = true,
                                            onClick = { onSelectFilter("trending") }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                state.isLoading && state.videos.isEmpty() -> {
                    items(4, key = { "home_skeleton_$it" }) {
                        LoadingGlassSkeleton()
                    }
                }

                state.errorMessage != null && state.videos.isEmpty() -> {
                    item(key = "home_error") {
                        Box(modifier = Modifier.padding(16.dp)) {
                            FrostedGlassCard(modifier = Modifier.fillMaxWidth()) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(24.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Text(
                                        text = "Could not load feed",
                                        style = MaterialTheme.typography.titleMedium
                                    )
                                    Spacer(modifier = Modifier.height(8.dp))
                                    Text(
                                        text = state.errorMessage,
                                        style = MaterialTheme.typography.bodyMedium,
                                        textAlign = TextAlign.Center
                                    )
                                    Spacer(modifier = Modifier.height(16.dp))
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(50))
                                            .background(MonochromeColors.SoftIcePill)
                                            .clickable(onClick = onRefresh)
                                            .padding(horizontal = 20.dp, vertical = 10.dp)
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Refresh,
                                                contentDescription = null,
                                                tint = MonochromeColors.Obsidian,
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Text(
                                                text = "Retry",
                                                style = MaterialTheme.typography.labelLarge.copy(
                                                    color = MonochromeColors.Obsidian
                                                )
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                state.videos.isEmpty() && state.channels.isEmpty() && !state.isLoading && !state.isColdStart -> {
                    item(key = "home_empty_refresh") {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 28.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            FrostedGlassCard(modifier = Modifier.fillMaxWidth()) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(24.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Text(
                                        text = "No fresh videos right now",
                                        style = MaterialTheme.typography.titleMedium
                                    )
                                    Spacer(modifier = Modifier.height(8.dp))
                                    Text(
                                        text = "Tap refresh to fetch a new batch of recommendations.",
                                        style = MaterialTheme.typography.bodyMedium,
                                        textAlign = TextAlign.Center
                                    )
                                    Spacer(modifier = Modifier.height(16.dp))
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(50))
                                            .background(MonochromeColors.SoftIcePill)
                                            .clickable(onClick = onRefresh)
                                            .padding(horizontal = 20.dp, vertical = 10.dp)
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Refresh,
                                                contentDescription = null,
                                                tint = MonochromeColors.Obsidian,
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Text(
                                                text = "Refresh",
                                                style = MaterialTheme.typography.labelLarge.copy(
                                                    color = MonochromeColors.Obsidian
                                                )
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                else -> {
                    if (state.channels.isNotEmpty()) {
                        items(state.channels, key = { "home_channel_${it.url}" }) { channel ->
                            ChannelResultCard(
                                channel = channel,
                                onClick = { onChannelClick(channel.url) }
                            )
                        }
                    }

                    val firstChunk = state.videos.take(2)
                    val restChunk = if (state.videos.size > 2) state.videos.drop(2) else emptyList()

                    items(firstChunk, key = { "${state.activeFilterKey}_${it.url}" }) { video ->
                        VideoFeedCard(
                            video = video,
                            isLiked = video.url in likedVideoUrls,
                            onClick = { onVideoClick(video.url) },
                            onChannelClick = { onChannelClick(video.channelUrl) },
                            onLikeClick = onLikeVideo?.let { cb -> { cb(video.url) } },
                            onCommentClick = onCommentVideo?.let { cb -> { cb(video.url) } },
                            onSaveToPlaylist = onSaveToPlaylist?.let { cb -> { cb(video) } },
                            onMoreClick = onMoreVideoClick?.let { cb -> { cb(video) } }
                        )
                    }

                    if (shortsShelf.isNotEmpty()) {
                        item(key = "home_shorts_shelf") {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 14.dp, bottom = 16.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 14.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "Shorts",
                                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)
                                    )
                                    Text(
                                        text = "See all",
                                        style = MaterialTheme.typography.labelMedium.copy(color = MonochromeColors.Silver),
                                        modifier = Modifier.clickable(onClick = onOpenShortsTab)
                                    )
                                }
                                LazyRow(
                                    contentPadding = PaddingValues(horizontal = 12.dp),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    items(shortsShelf.take(12), key = { "home_short_${it.videoId}" }) { shortItem ->
                                        ShortThumbnailCard(
                                            short = shortItem,
                                            onClick = { onShortClick(shortItem) }
                                        )
                                    }
                                }
                            }
                        }
                    }

                    items(restChunk, key = { "${state.activeFilterKey}_${it.url}" }) { video ->
                        VideoFeedCard(
                            video = video,
                            isLiked = video.url in likedVideoUrls,
                            onClick = { onVideoClick(video.url) },
                            onChannelClick = { onChannelClick(video.channelUrl) },
                            onLikeClick = onLikeVideo?.let { cb -> { cb(video.url) } },
                            onCommentClick = onCommentVideo?.let { cb -> { cb(video.url) } },
                            onSaveToPlaylist = onSaveToPlaylist?.let { cb -> { cb(video) } },
                            onMoreClick = onMoreVideoClick?.let { cb -> { cb(video) } }
                        )
                    }

                    if (state.isLoadingMore) {
                        item(key = "home_loading_more") {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 18.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                CircularProgressIndicator(color = MonochromeColors.PureLight)
                            }
                        }
                    }
                }
            }
        }

        // Rotating reload indicator revealed when pulling down at the top of Home
        val pullFraction = (pullOffset.value / pullThresholdPx).coerceIn(0f, 1.35f)
        if (pullOffset.value > 2f || state.isRefreshing) {
            val spinTransition = rememberInfiniteTransition(label = "pullSpin")
            val spinAngle by spinTransition.animateFloat(
                initialValue = 0f,
                targetValue = 360f,
                animationSpec = infiniteRepeatable(
                    animation = tween(durationMillis = 720, easing = LinearEasing),
                    repeatMode = RepeatMode.Restart
                ),
                label = "pullSpinAngle"
            )
            val isArmed = pullOffset.value >= pullThresholdPx
            val effectiveRotation = if (state.isRefreshing) spinAngle else pullFraction * 290f
            val indicatorY = measuredTopBarHeight + with(density) { (pullOffset.value * 0.55f).toDp() } - 22.dp
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .zIndex(8f)
                    .padding(top = indicatorY.coerceAtLeast(topContentPadding + 8.dp))
                    .size(42.dp)
                    .graphicsLayer {
                        val s = (0.72f + 0.28f * pullFraction.coerceAtMost(1f))
                        scaleX = if (state.isRefreshing) 1f else s
                        scaleY = if (state.isRefreshing) 1f else s
                        alpha = if (state.isRefreshing) 1f else pullFraction.coerceIn(0f, 1f)
                    }
                    .clip(CircleShape)
                    .background(if (isArmed || state.isRefreshing) Color(0xFFF5F5F7) else Color(0xFF141417))
                    .border(1.dp, Color(0xFF28282E), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Refresh,
                    contentDescription = "Pull to refresh",
                    tint = if (isArmed || state.isRefreshing) Color.Black else Color.White,
                    modifier = Modifier
                        .size(22.dp)
                        .graphicsLayer { rotationZ = effectiveRotation }
                )
            }
        }

        // Curved monochrome top bar glides smoothly away when scrolling down and gently back when scrolling up
        val chromeGlideEasing = remember { CubicBezierEasing(0.22f, 1.0f, 0.36f, 1.0f) }
        AnimatedVisibility(
            visible = isChromeVisible,
            enter = if (reduceMotion) fadeIn(snap()) else slideInVertically(tween(460, easing = chromeGlideEasing)) { -it } + fadeIn(tween(380)),
            exit = if (reduceMotion) fadeOut(snap()) else slideOutVertically(tween(460, easing = chromeGlideEasing)) { -it } + fadeOut(tween(360)),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
        ) {
            PinnedHomeTopBar(
                topInsetPadding = topContentPadding,
                activeFilterKey = state.activeFilterKey,
                reduceMotion = reduceMotion,
                hazeState = hazeState,
                onRefresh = onRefresh,
                onOpenSearch = onOpenSearch,
                onOpenSettings = onOpenSettings,
                onSelectFilter = onSelectFilter,
                onBodyHeightChanged = { hPx ->
                    if (hPx > 0 && hPx != topBarHeightPx) {
                        topBarHeightPx = hPx
                    }
                },
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@Composable
private fun PinnedHomeTopBar(
    topInsetPadding: Dp,
    activeFilterKey: String,
    reduceMotion: Boolean,
    hazeState: HazeState?,
    onRefresh: () -> Unit,
    onOpenSearch: () -> Unit,
    onOpenSettings: () -> Unit,
    onSelectFilter: (String) -> Unit,
    onBodyHeightChanged: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val chipsListState = rememberLazyListState()
    val selectedIndex = remember(activeFilterKey) {
        HomeFilterOptions.indexOfFirst { it.key == activeFilterKey }.coerceAtLeast(0)
    }

    LaunchedEffect(selectedIndex, reduceMotion) {
        val info = chipsListState.layoutInfo
        val item = info.visibleItemsInfo.firstOrNull { it.index == selectedIndex }
        val viewportWidth = info.viewportEndOffset - info.viewportStartOffset
        val needsScroll = item == null || item.offset < 0 || (item.offset + item.size) > viewportWidth
        if (needsScroll) {
            val targetIdx = if (selectedIndex > 0) selectedIndex - 1 else 0
            if (reduceMotion) {
                chipsListState.scrollToItem(targetIdx, 0)
            } else {
                chipsListState.animateScrollToItem(targetIdx, 0)
            }
        }
    }

    Column(modifier = modifier) {
        // Solid pinned bar body (measures exact top content padding for LazyColumn)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(TopBarGradient)
                .onSizeChanged { onBodyHeightChanged(it.height) }
                .padding(top = topInsetPadding, bottom = 12.dp)
        ) {
            // Header Row: Logo (left) | Search + Settings box (right)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                PixcleTubeBrandLogo(
                    iconSize = 24.dp,
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .clickable(onClick = onRefresh)
                        .padding(horizontal = 2.dp, vertical = 4.dp)
                )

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
                                tint = MonochromeColors.PureLight,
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
                                tint = MonochromeColors.PureLight,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }

            // Scrollable Category Chips Row (smooth width spring + color fade + auto-scroll selected into view)
            LazyRow(
                state = chipsListState,
                modifier = Modifier.fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                itemsIndexed(
                    items = HomeFilterOptions,
                    key = { _, option -> "top_chip_${option.key}" }
                ) { _, option ->
                    val isSelected = activeFilterKey == option.key
                    val label = if (option.key == "for_you") "All" else option.label
                    TopBarCategoryChip(
                        label = label,
                        selected = isSelected,
                        reduceMotion = reduceMotion,
                        onClick = { onSelectFilter(option.key) }
                    )
                }
            }
        }

        // Smooth outward-flared 28.dp concave ears framing the scrolling feed (non-clickable pass-through)
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(TopBarFlareRadius)
        ) {
            val w = size.width
            val r = size.height.coerceAtMost(w * 0.45f)
            val k = SmoothCornerK
            val strokePx = 1.dp.toPx()
            val half = strokePx / 2f

            // Left outward ear (#111113 matching gradient bottom edge seamlessly)
            val leftEar = Path().apply {
                moveTo(0f, 0f)
                lineTo(r, 0f)
                cubicTo(r * (1f - k), 0f, 0f, r * (1f - k), 0f, r)
                close()
            }
            drawPath(leftEar, color = TopBarBottomFillColor, style = Fill)

            // Right outward ear
            val rightEar = Path().apply {
                moveTo(w, 0f)
                lineTo(w - r, 0f)
                cubicTo(w - r * (1f - k), 0f, w, r * (1f - k), w, r)
                close()
            }
            drawPath(rightEar, color = TopBarBottomFillColor, style = Fill)

            // Continuous 1.dp #2C2C2E curved bottom border following the outward arch
            val borderPath = Path().apply {
                moveTo(half, r)
                cubicTo(half, r * (1f - k) + half, r * (1f - k) + half, half, r, half)
                lineTo(w - r, half)
                cubicTo(w - r * (1f - k) - half, half, w - half, r * (1f - k) + half, w - half, r)
            }
            drawPath(borderPath, color = TopBarBottomBorderColor, style = Stroke(width = strokePx))
        }
    }
}

@Composable
private fun TopBarCategoryChip(
    label: String,
    selected: Boolean,
    reduceMotion: Boolean,
    onClick: () -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()

    val horizontalPad by animateDpAsState(
        targetValue = if (selected) 28.dp else 16.dp,
        animationSpec = if (reduceMotion) {
            snap()
        } else {
            tween(durationMillis = 450, easing = TopBarChipSpringEasing)
        },
        label = "topChipPad_$label"
    )
    val bgColor by animateColorAsState(
        targetValue = if (selected) TopBarChipActiveBg else TopBarChipInactiveBg,
        animationSpec = if (reduceMotion) snap() else tween(durationMillis = 300),
        label = "topChipBg_$label"
    )
    val textColor by animateColorAsState(
        targetValue = if (selected) TopBarChipActiveText else TopBarChipInactiveText,
        animationSpec = if (reduceMotion) snap() else tween(durationMillis = 300),
        label = "topChipText_$label"
    )
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.93f else 1f,
        animationSpec = if (reduceMotion) snap() else tween(durationMillis = 150),
        label = "topChipScale_$label"
    )

    val chipShape = remember { RoundedCornerShape(50) }
    Box(
        modifier = Modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(chipShape)
            .background(bgColor)
            .semantics(mergeDescendants = true) {
                role = Role.Tab
                this.selected = selected
                contentDescription = label
            }
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick
            )
            .padding(horizontal = horizontalPad.coerceAtLeast(0.dp), vertical = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            maxLines = 1,
            softWrap = false,
            style = MaterialTheme.typography.labelLarge.copy(
                color = textColor,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
            )
        )
    }
}
