package com.glasstube.app.shorts

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.view.LayoutInflater
import androidx.annotation.OptIn
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Forum
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.ThumbUp
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.hls.HlsMediaSource
import androidx.media3.exoplayer.source.MergingMediaSource
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import coil3.SingletonImageLoader
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import com.glasstube.app.R
import com.glasstube.app.data.extractor.AudioStreamOption
import com.glasstube.app.data.extractor.ChannelAvatarCache
import com.glasstube.app.data.extractor.VideoItem
import com.glasstube.app.data.extractor.VideoStreamOption
import com.glasstube.app.ui.theme.FrostedGlassCard
import com.glasstube.app.ui.theme.MonochromeColors
import com.glasstube.app.ui.theme.MonochromeGlassPill
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

@OptIn(UnstableApi::class)
@Composable
fun ShortsScreen(
    items: List<ShortItem>,
    isLoading: Boolean,
    errorMessage: String?,
    isTabActive: Boolean,
    preferredAudioCode: String = "default",
    likedVideoUrls: Set<String>,
    shortsRepository: ShortsRepository,
    onLoadMore: () -> Unit,
    onRefresh: () -> Unit,
    onRemoveUnplayableShort: (String) -> Unit,
    onToggleLike: (String) -> Unit,
    onOpenChannel: (String) -> Unit,
    onOpenComments: (String) -> Unit,
    onSaveToPlaylist: (VideoItem) -> Unit,
    onBack: () -> Unit = {},
    onOpenSearch: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val shortsPlayer = remember(context) {
        val fastLoadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(
                /* minBufferMs = */ 1500,
                /* maxBufferMs = */ 8000,
                /* bufferForPlaybackMs = */ 120,
                /* bufferForPlaybackAfterRebufferMs = */ 350
            )
            .setPrioritizeTimeOverSizeThresholds(true)
            .build()
        val renderersFactory = DefaultRenderersFactory(context.applicationContext)
            .setEnableDecoderFallback(true)
        val audioAttributes = AudioAttributes.Builder()
            .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
            .setUsage(C.USAGE_MEDIA)
            .build()
        ExoPlayer.Builder(context.applicationContext, renderersFactory)
            .setLoadControl(fastLoadControl)
            .setAudioAttributes(audioAttributes, true)
            .build()
            .apply {
                repeatMode = Player.REPEAT_MODE_ONE
                playWhenReady = true
            }
    }

    var activePlayableVideoId by remember { mutableStateOf<String?>(null) }
    var preparedVideoId by remember { mutableStateOf<String?>(null) }
    var renderedVideoId by remember { mutableStateOf<String?>(null) }
    var isUserPaused by remember { mutableStateOf(false) }
    var isResolvingCurrent by remember { mutableStateOf(false) }
    var isBufferingVideo by remember { mutableStateOf(false) }
    var playbackSpeed by remember { mutableFloatStateOf(1.0f) }
    var showOptionsDialog by remember { mutableStateOf(false) }
    var activeShortsSegment by remember { mutableIntStateOf(1) }
    var pendingSkipVideoId by remember { mutableStateOf<String?>(null) }
    var lastShortError by remember { mutableStateOf<String?>(null) }
    var consecutiveResolveFailures by remember { mutableIntStateOf(0) }
    var playJob by remember { mutableStateOf<Job?>(null) }
    var prefetchJob by remember { mutableStateOf<Job?>(null) }
    val resolvedCache = remember { mutableStateMapOf<String, ShortStreamSource>() }

    val latestIsTabActive by rememberUpdatedState(isTabActive)
    val latestIsUserPaused by rememberUpdatedState(isUserPaused)
    val latestActiveId by rememberUpdatedState(activePlayableVideoId)
    val latestPreparedId by rememberUpdatedState(preparedVideoId)
    val latestSpeed by rememberUpdatedState(playbackSpeed)
    val latestItems by rememberUpdatedState(items)
    var hasRenderedCurrentSource by remember { mutableStateOf(false) }
    val retriedVideoIds = remember { mutableSetOf<String>() }
    val lifecycleOwner = LocalLifecycleOwner.current
    val resolvedCacheOrder = remember { ArrayDeque<String>() }
    val putResolvedCache: (String, ShortStreamSource, String?) -> Unit = { id, src, keepId ->
        resolvedCache[id] = src
        resolvedCacheOrder.remove(id)
        resolvedCacheOrder.addLast(id)
        while (resolvedCacheOrder.size > 20) {
            val oldest = resolvedCacheOrder.firstOrNull { it != keepId } ?: break
            resolvedCacheOrder.remove(oldest)
            resolvedCache.remove(oldest)
        }
    }

    DisposableEffect(shortsPlayer) {
        onDispose {
            playJob?.cancel()
            prefetchJob?.cancel()
            shortsPlayer.stop()
            shortsPlayer.release()
        }
    }

    DisposableEffect(lifecycleOwner, shortsPlayer) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_PAUSE,
                Lifecycle.Event.ON_STOP -> {
                    playJob?.cancel()
                    prefetchJob?.cancel()
                    shortsPlayer.pause()
                }
                Lifecycle.Event.ON_RESUME -> {
                    if (latestIsTabActive &&
                        !latestIsUserPaused &&
                        latestActiveId != null &&
                        latestPreparedId == latestActiveId &&
                        shortsPlayer.playerError == null &&
                        shortsPlayer.playbackState != Player.STATE_IDLE
                    ) {
                        shortsPlayer.setPlaybackSpeed(latestSpeed)
                        shortsPlayer.play()
                    }
                }
                Lifecycle.Event.ON_DESTROY -> {
                    playJob?.cancel()
                    prefetchJob?.cancel()
                    shortsPlayer.stop()
                    shortsPlayer.clearMediaItems()
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    LaunchedEffect(items.isEmpty()) {
        if (items.isEmpty()) {
            playJob?.cancel()
            prefetchJob?.cancel()
            activePlayableVideoId = null
            preparedVideoId = null
            renderedVideoId = null
            hasRenderedCurrentSource = false
            isBufferingVideo = false
            shortsPlayer.stop()
            shortsPlayer.clearMediaItems()
        }
    }

    LaunchedEffect(isTabActive) {
        if (!isTabActive) {
            playJob?.cancel()
            prefetchJob?.cancel()
            // Release hardware video decoders while covered by expanded player or other overlays
            shortsPlayer.stop()
            shortsPlayer.clearMediaItems()
            preparedVideoId = null
            renderedVideoId = null
            hasRenderedCurrentSource = false
            isResolvingCurrent = false
            isBufferingVideo = false
        }
    }

    LaunchedEffect(playbackSpeed) {
        shortsPlayer.setPlaybackSpeed(playbackSpeed)
    }

    fun buildAndStartSource(
        videoId: String,
        source: ShortStreamSource,
        resumeMs: Long = 0L
    ) {
        // Dedicated 120 MB disk cache serves prefetched opening chunks + loop repeats from local disk
        val cacheFactory = ShortsMediaCache.createCacheDataSourceFactory(context, source.userAgent)

        val effectiveVideoUrl = source.selectedQuality?.url ?: source.videoUrl
        val effectiveAudioUrl = if (source.selectedQuality != null) {
            if (source.selectedQuality.isVideoOnly) source.selectedAudio?.url else null
        } else {
            source.audioUrl
        }

        val mediaSource = when {
            source.isHls -> {
                HlsMediaSource.Factory(cacheFactory)
                    .setAllowChunklessPreparation(true)
                    .createMediaSource(MediaItem.fromUri(effectiveVideoUrl))
            }
            !effectiveAudioUrl.isNullOrBlank() -> {
                val vSource = ProgressiveMediaSource.Factory(cacheFactory)
                    .createMediaSource(MediaItem.fromUri(effectiveVideoUrl))
                val aSource = ProgressiveMediaSource.Factory(cacheFactory)
                    .createMediaSource(MediaItem.fromUri(effectiveAudioUrl))
                MergingMediaSource(true, vSource, aSource)
            }
            else -> {
                ProgressiveMediaSource.Factory(cacheFactory)
                    .createMediaSource(MediaItem.fromUri(effectiveVideoUrl))
            }
        }

        if (activePlayableVideoId != videoId) return
        renderedVideoId = null
        hasRenderedCurrentSource = false
        preparedVideoId = videoId
        isBufferingVideo = true
        shortsPlayer.setMediaSource(mediaSource, resumeMs)
        shortsPlayer.setPlaybackSpeed(playbackSpeed)
        shortsPlayer.prepare()
        val isResumed = lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)
        if (latestIsTabActive && isResumed && !isUserPaused) {
            shortsPlayer.playWhenReady = true
            shortsPlayer.play()
        } else {
            shortsPlayer.playWhenReady = false
        }
    }

    fun prepareAndPlay(item: ShortItem, allowStartPlayback: Boolean) {
        playJob?.cancel()
        prefetchJob?.cancel()
        if (allowStartPlayback && preparedVideoId != item.videoId) {
            shortsPlayer.pause()
        }
        activePlayableVideoId = item.videoId
        playJob = scope.launch {
            if (allowStartPlayback) {
                isUserPaused = false
                isBufferingVideo = true
            }
            val cached = resolvedCache[item.videoId]
            val source = if (cached != null) {
                isResolvingCurrent = false
                consecutiveResolveFailures = 0
                lastShortError = null
                shortsRepository.applyPreferredAudio(cached, preferredAudioCode)
                    .also { putResolvedCache(item.videoId, it, item.videoId) }
            } else {
                isResolvingCurrent = true
                lastShortError = null
                val res = shortsRepository.resolveShortStream(item.videoId, preferredAudioCode)
                if (activePlayableVideoId == item.videoId) {
                    isResolvingCurrent = false
                }
                val resolved = res.getOrNull()
                if (resolved == null) {
                    if (allowStartPlayback && activePlayableVideoId == item.videoId) {
                        isBufferingVideo = false
                        val errText = res.exceptionOrNull()?.localizedMessage ?: "Unable to play this Short right now."
                        lastShortError = errText
                        consecutiveResolveFailures += 1
                        if (consecutiveResolveFailures < 2 && latestItems.size > 1) {
                            pendingSkipVideoId = item.videoId
                        }
                    }
                    return@launch
                }
                consecutiveResolveFailures = 0
                lastShortError = null
                putResolvedCache(item.videoId, resolved, item.videoId)
                resolved
            }

            if (activePlayableVideoId != item.videoId || !allowStartPlayback) return@launch
            buildAndStartSource(item.videoId, source)
        }
    }

    LaunchedEffect(preferredAudioCode) {
        val snapshotKeys = resolvedCache.keys.toList()
        var currentUpdated: ShortStreamSource? = null
        val curVid = activePlayableVideoId
        snapshotKeys.forEach { vid ->
            val old = resolvedCache[vid] ?: return@forEach
            val updated = shortsRepository.applyPreferredAudio(old, preferredAudioCode)
            if (updated != old) {
                putResolvedCache(vid, updated, curVid)
                if (vid == curVid) currentUpdated = updated
            }
        }
        val updatedSource = currentUpdated
        if (curVid != null && updatedSource != null && isTabActive) {
            val pos = if (preparedVideoId == curVid) shortsPlayer.currentPosition.coerceAtLeast(0L) else 0L
            buildAndStartSource(curVid, updatedSource, pos)
        }
    }

    DisposableEffect(shortsPlayer) {
        val listener = object : Player.Listener {
            override fun onRenderedFirstFrame() {
                val pId = latestPreparedId
                if (pId != null && pId == latestActiveId) {
                    hasRenderedCurrentSource = true
                    renderedVideoId = pId
                    isBufferingVideo = false
                }
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                isBufferingVideo = playbackState == Player.STATE_BUFFERING
            }

            override fun onPlayerError(error: PlaybackException) {
                val vid = latestPreparedId ?: latestActiveId ?: return
                resolvedCache.remove(vid)
                resolvedCacheOrder.remove(vid)
                shortsRepository.invalidateCachedStream(vid)
                preparedVideoId = null
                hasRenderedCurrentSource = false
                isBufferingVideo = false
                renderedVideoId = null
                val itemToRetry = latestItems.firstOrNull { it.videoId == vid }
                if (itemToRetry != null && retriedVideoIds.add(vid) && latestIsTabActive) {
                    prepareAndPlay(itemToRetry, allowStartPlayback = true)
                } else {
                    pendingSkipVideoId = vid
                }
            }
        }
        shortsPlayer.addListener(listener)
        onDispose {
            shortsPlayer.removeListener(listener)
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MonochromeColors.Obsidian)
    ) {
        when {
            isLoading && items.isEmpty() -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        CircularProgressIndicator(color = MonochromeColors.PureLight)
                        Spacer(modifier = Modifier.height(12.dp))
                        Text("Loading personalized Shorts...", style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }

            items.isEmpty() -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    FrostedGlassCard(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier.padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Text("Shorts unavailable", style = MaterialTheme.typography.titleMedium)
                            Text(
                                text = errorMessage ?: "No playable Shorts returned right now. Tap Retry to reload.",
                                style = MaterialTheme.typography.bodySmall
                            )
                            MonochromeGlassPill(
                                label = "Retry",
                                icon = Icons.Rounded.Refresh,
                                selected = true,
                                onClick = onRefresh
                            )
                        }
                    }
                }
            }

            else -> {
                val pagerState = rememberPagerState(pageCount = { items.size })
                val firstItemId = items.firstOrNull()?.videoId
                LaunchedEffect(firstItemId) {
                    if (firstItemId != null && pagerState.currentPage != 0 && activePlayableVideoId != firstItemId) {
                        runCatching { pagerState.scrollToPage(0) }
                    }
                }
                val currentIdx by remember { derivedStateOf { pagerState.currentPage } }
                val currentItem = items.getOrNull(currentIdx)
                val currentId = currentItem?.videoId
                val isScrolling = pagerState.isScrollInProgress

                // Start resolving URLs + prefetching thumbnails on currentPage only while tab is active
                LaunchedEffect(currentIdx, currentId, isTabActive) {
                    if (!isTabActive) return@LaunchedEffect
                    val current = items.getOrNull(currentIdx) ?: return@LaunchedEffect
                    activePlayableVideoId = current.videoId
                    if (preparedVideoId != current.videoId) {
                        renderedVideoId = null
                        hasRenderedCurrentSource = false
                    }
                    shortsRepository.markShortSeen(current.videoId)

                    // Pre-warm Coil thumbnail memory cache for the next 3 Shorts
                    val imgLoader = SingletonImageLoader.get(context)
                    (1..3).forEach { offset ->
                        val nextThumb = items.getOrNull(currentIdx + offset)?.thumbnailUrl.orEmpty()
                        if (nextThumb.isNotBlank()) {
                            imgLoader.enqueue(
                                ImageRequest.Builder(context)
                                    .data(nextThumb)
                                    .crossfade(false)
                                    .build()
                            )
                        }
                    }

                    // If finger is still dragging across 50%, only pre-resolve stream metadata without churning MediaCodec
                    if (isScrolling) {
                        prepareAndPlay(current, allowStartPlayback = false)
                    }

                    // Silently pre-resolve metadata URLs for next 2 Shorts (tiny JSON requests via single-flight dedup)
                    listOfNotNull(items.getOrNull(currentIdx + 1), items.getOrNull(currentIdx + 2)).forEach { upcoming ->
                        if (upcoming.videoId !in resolvedCache) {
                            scope.launch {
                                shortsRepository.resolveShortStream(upcoming.videoId, preferredAudioCode)
                                    .getOrNull()
                                    ?.let {
                                        putResolvedCache(upcoming.videoId, it, current.videoId)
                                    }
                            }
                        }
                    }

                    if (currentIdx >= items.size - 4) {
                        onLoadMore()
                    }
                }

                // Pause & hide video layer immediately on drag; start/resume playback instantaneously once drag ends
                LaunchedEffect(isScrolling, currentId, isTabActive) {
                    val current = items.getOrNull(currentIdx) ?: return@LaunchedEffect
                    if (isScrolling) {
                        renderedVideoId = null
                        prefetchJob?.cancel()
                        shortsPlayer.pause()
                        return@LaunchedEffect
                    }

                    if (!isTabActive) return@LaunchedEffect

                    if (preparedVideoId == current.videoId && shortsPlayer.playerError == null && shortsPlayer.playbackState != Player.STATE_IDLE) {
                        activePlayableVideoId = current.videoId
                        if (!isUserPaused && lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
                            shortsPlayer.setPlaybackSpeed(playbackSpeed)
                            shortsPlayer.play()
                            if (hasRenderedCurrentSource) {
                                renderedVideoId = current.videoId
                                isBufferingVideo = false
                            }
                        }
                    } else {
                        prepareAndPlay(current, allowStartPlayback = true)
                    }
                }

                // Once the active Short renders frame 1 (or is paused), prefetch opening bytes of next 2 Shorts into disk cache
                LaunchedEffect(currentIdx, currentId, renderedVideoId, isUserPaused, isTabActive, isScrolling) {
                    if (!isTabActive || isScrolling || currentId == null) return@LaunchedEffect
                    val canPrefetch = renderedVideoId == currentId || isUserPaused
                    if (!canPrefetch) return@LaunchedEffect

                    prefetchJob?.cancel()
                    prefetchJob = scope.launch {
                        val upcomingList = listOfNotNull(
                            items.getOrNull(currentIdx + 1),
                            items.getOrNull(currentIdx + 2)
                        )
                        upcomingList.forEach { upcoming ->
                            val src = resolvedCache[upcoming.videoId]
                                ?: shortsRepository.resolveShortStream(upcoming.videoId, preferredAudioCode)
                                    .getOrNull()
                                    ?.also { putResolvedCache(upcoming.videoId, it, currentId) }
                            if (src != null) {
                                ShortsMediaCache.prefetchStream(context, src)
                            }
                        }
                    }
                }

                // Smoothly skip past an unplayable Short only when visible and not dragging
                LaunchedEffect(pendingSkipVideoId, isTabActive, isScrolling) {
                    if (!isTabActive || isScrolling) return@LaunchedEffect
                    val failVid = pendingSkipVideoId ?: return@LaunchedEffect
                    pendingSkipVideoId = null
                    shortsRepository.markShortSeen(failVid)
                    val curIdx = pagerState.currentPage
                    if (items.getOrNull(curIdx)?.videoId == failVid) {
                        if (curIdx + 1 < items.size) {
                            pagerState.animateScrollToPage(curIdx + 1)
                        } else {
                            onRemoveUnplayableShort(failVid)
                        }
                    }
                }

                // Single persistent PlayerView layer anchored behind the lightweight Compose pager
                val showVideoSurface = isTabActive &&
                    !isScrolling &&
                    currentId != null &&
                    preparedVideoId == currentId &&
                    renderedVideoId == currentId

                AndroidView(
                    factory = { ctx ->
                        (LayoutInflater.from(ctx).inflate(R.layout.player_texture_view, null, false) as PlayerView).apply {
                            useController = false
                            resizeMode = AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                            setShowBuffering(PlayerView.SHOW_BUFFERING_NEVER)
                            setShutterBackgroundColor(android.graphics.Color.TRANSPARENT)
                            setBackgroundColor(android.graphics.Color.TRANSPARENT)
                        }
                    },
                    update = { view ->
                        if (view.player !== shortsPlayer) {
                            view.player = shortsPlayer
                        }
                        view.keepScreenOn = !isUserPaused && isTabActive
                    },
                    modifier = Modifier
                        .fillMaxSize()
                        .alpha(if (showVideoSurface) 1f else 0f)
                )

                // Lightweight VerticalPager holds only crisp Compose thumbnails & HUD overlays
                val flingBehavior = PagerDefaults.flingBehavior(
                    state = pagerState,
                    snapPositionalThreshold = 0.25f
                )
                VerticalPager(
                    state = pagerState,
                    key = { index -> items.getOrNull(index)?.videoId ?: index },
                    modifier = Modifier.fillMaxSize(),
                    beyondViewportPageCount = 2,
                    flingBehavior = flingBehavior
                ) { page ->
                    val shortItem = items.getOrNull(page) ?: return@VerticalPager
                    val isCurrentPage = page == currentIdx
                    val revealVideoThrough = showVideoSurface &&
                        isCurrentPage &&
                        shortItem.videoId == currentId
                    val isLiked = shortItem.watchUrl in likedVideoUrls || shortItem.shortsUrl in likedVideoUrls

                    val resolvedAvatar by produceState(
                        initialValue = shortItem.channelAvatarUrl.ifBlank { ChannelAvatarCache.get(shortItem.channelUrl) },
                        key1 = shortItem.channelUrl,
                        key2 = isCurrentPage
                    ) {
                        if (value.isBlank() && isCurrentPage && shortItem.channelUrl.isNotBlank()) {
                            value = ChannelAvatarCache.resolve(shortItem.channelUrl)
                        }
                    }

                    Box(modifier = Modifier.fillMaxSize()) {
                        // Opaque backdrop + crisp thumbnail vanishes cleanly once THIS page's video frame renders
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .alpha(if (revealVideoThrough) 0f else 1f)
                                .background(MonochromeColors.Obsidian)
                        ) {
                            AsyncImage(
                                model = remember(context, shortItem.thumbnailUrl) {
                                    ImageRequest.Builder(context)
                                        .data(shortItem.thumbnailUrl)
                                        .crossfade(false)
                                        .build()
                                },
                                contentDescription = shortItem.title,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        }

                        // Gesture tap target (single tap pause/play, double-tap like)
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .pointerInput(shortItem.videoId) {
                                    detectTapGestures(
                                        onTap = {
                                            if (!latestIsTabActive || latestPreparedId != shortItem.videoId) return@detectTapGestures
                                            if (!isUserPaused || shortsPlayer.playWhenReady) {
                                                shortsPlayer.pause()
                                                isUserPaused = true
                                            } else if (shortsPlayer.playerError == null && shortsPlayer.playbackState != Player.STATE_IDLE) {
                                                shortsPlayer.play()
                                                isUserPaused = false
                                            }
                                        },
                                        onDoubleTap = {
                                            onToggleLike(shortItem.watchUrl)
                                        }
                                    )
                                }
                        )

                        // Bottom gradient for legible overlay
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .fillMaxWidth()
                                .height(250.dp)
                                .background(
                                    Brush.verticalGradient(
                                        colors = listOf(Color.Transparent, Color(0xCC000000))
                                    )
                                )
                        )

                        // Concept Shorts Top Header: <  [Following | For you]  Search
                        Row(
                            modifier = Modifier
                                .align(Alignment.TopCenter)
                                .fillMaxWidth()
                                .statusBarsPadding()
                                .padding(horizontal = 10.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(onClick = onBack, modifier = Modifier.size(40.dp)) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                    contentDescription = "Back",
                                    tint = Color.White
                                )
                            }

                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(50))
                                    .background(Color(0x99242424))
                                    .padding(3.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                listOf("Following", "For you").forEachIndexed { idx, label ->
                                    val selected = activeShortsSegment == idx
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(50))
                                            .background(if (selected) MonochromeColors.LiveAccent else Color.Transparent)
                                            .clickable {
                                                activeShortsSegment = idx
                                                onRefresh()
                                            }
                                            .padding(horizontal = 16.dp, vertical = 7.dp)
                                    ) {
                                        Text(
                                            text = label,
                                            style = MaterialTheme.typography.labelMedium.copy(
                                                color = if (selected) Color.White else Color(0xFFD0D0D0),
                                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                            )
                                        )
                                    }
                                }
                            }

                            IconButton(onClick = onOpenSearch, modifier = Modifier.size(40.dp)) {
                                Icon(
                                    imageVector = Icons.Rounded.Search,
                                    contentDescription = "Search",
                                    tint = Color.White
                                )
                            }
                        }

                        if (isCurrentPage && !isScrolling && (isResolvingCurrent || (isBufferingVideo && !revealVideoThrough))) {
                            CircularProgressIndicator(
                                color = MonochromeColors.PureLight,
                                modifier = Modifier.align(Alignment.Center)
                            )
                        } else if (isCurrentPage && !isScrolling && !lastShortError.isNullOrBlank() && !revealVideoThrough) {
                            val errDetails = lastShortError.orEmpty()
                            Column(
                                modifier = Modifier
                                    .align(Alignment.Center)
                                    .padding(horizontal = 24.dp)
                                    .clip(RoundedCornerShape(22.dp))
                                    .background(Color(0xE80A0A0D))
                                    .border(1.dp, MonochromeColors.SpecularMid, RoundedCornerShape(22.dp))
                                    .padding(18.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Text(
                                    text = "Could not play Short",
                                    style = MaterialTheme.typography.titleMedium.copy(
                                        color = MonochromeColors.PureLight,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                )
                                Text(
                                    text = errDetails,
                                    style = MaterialTheme.typography.bodySmall.copy(color = MonochromeColors.Silver),
                                    maxLines = 5,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    MonochromeGlassPill(
                                        label = "Retry",
                                        icon = Icons.Rounded.Refresh,
                                        selected = true,
                                        onClick = {
                                            consecutiveResolveFailures = 0
                                            lastShortError = null
                                            shortsRepository.invalidateCachedStream(shortItem.videoId)
                                            resolvedCache.remove(shortItem.videoId)
                                            prepareAndPlay(shortItem, allowStartPlayback = true)
                                        }
                                    )
                                    MonochromeGlassPill(
                                        label = "Copy",
                                        onClick = {
                                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                            cm?.setPrimaryClip(ClipData.newPlainText("PixcleTube Short Error", errDetails))
                                        }
                                    )
                                    MonochromeGlassPill(
                                        label = "Back",
                                        onClick = onBack
                                    )
                                }
                            }
                        } else if (isCurrentPage && !isScrolling && isUserPaused) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.Center)
                                    .size(64.dp)
                                    .clip(CircleShape)
                                    .background(Color(0x99000000))
                                    .border(1.dp, MonochromeColors.SpecularBright, CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.PlayArrow,
                                    contentDescription = "Play",
                                    tint = MonochromeColors.PureLight,
                                    modifier = Modifier.size(34.dp)
                                )
                            }
                        }

                        // Right-side monochrome action column including Quality/Audio/Speed Options
                        Column(
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .navigationBarsPadding()
                                .padding(end = 14.dp, bottom = 104.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            ShortsActionButton(
                                icon = Icons.Rounded.ThumbUp,
                                label = if (isLiked) "Liked" else "Like",
                                selected = isLiked,
                                onClick = { onToggleLike(shortItem.watchUrl) }
                            )
                            ShortsActionButton(
                                icon = Icons.Rounded.Forum,
                                label = "Chat",
                                onClick = { onOpenComments(shortItem.watchUrl) }
                            )
                            ShortsActionButton(
                                icon = Icons.Rounded.PlaylistAdd,
                                label = "Save",
                                onClick = {
                                    onSaveToPlaylist(
                                        VideoItem(
                                            url = shortItem.watchUrl,
                                            title = shortItem.title,
                                            channelName = shortItem.channelName,
                                            channelUrl = shortItem.channelUrl,
                                            thumbnailUrl = shortItem.thumbnailUrl,
                                            channelAvatarUrl = resolvedAvatar,
                                            durationSeconds = 60L,
                                            viewCount = -1L,
                                            uploadedText = "Short",
                                            isLive = false
                                        )
                                    )
                                }
                            )
                            ShortsActionButton(
                                icon = Icons.Rounded.Tune,
                                label = "Options",
                                onClick = { showOptionsDialog = true }
                            )
                        }

                        // Bottom-left creator + title info
                        Column(
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .navigationBarsPadding()
                                .padding(start = 16.dp, end = 84.dp, bottom = 104.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.clickable {
                                    if (shortItem.channelUrl.isNotBlank()) {
                                        onOpenChannel(shortItem.channelUrl)
                                    }
                                }
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(36.dp)
                                        .clip(CircleShape)
                                        .background(MonochromeColors.Smoke)
                                        .border(1.dp, MonochromeColors.SpecularBright, CircleShape),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (resolvedAvatar.isNotBlank()) {
                                        AsyncImage(
                                            model = resolvedAvatar,
                                            contentDescription = shortItem.channelName,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                    } else {
                                        Text(
                                            text = shortItem.channelName.firstOrNull()?.uppercaseChar()?.toString() ?: "S",
                                            style = MaterialTheme.typography.titleSmall.copy(
                                                color = MonochromeColors.PureLight,
                                                fontWeight = FontWeight.Bold
                                            )
                                        )
                                    }
                                }
                                Text(
                                    text = shortItem.channelName,
                                    style = MaterialTheme.typography.titleMedium.copy(
                                        color = MonochromeColors.PureLight,
                                        fontWeight = FontWeight.SemiBold
                                    ),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            Text(
                                text = shortItem.title,
                                style = MaterialTheme.typography.bodyMedium.copy(color = MonochromeColors.PureLight),
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                // Always allow opening Options (shows loading indicator if stream is still resolving)
                val currentVid = items.getOrNull(pagerState.currentPage)?.videoId
                val activeSource = currentVid?.let { resolvedCache[it] }
                if (showOptionsDialog && currentVid != null) {
                    ShortsOptionsDialog(
                        source = activeSource,
                        playbackSpeed = playbackSpeed,
                        onSelectAutoQuality = {
                            val src = activeSource ?: return@ShortsOptionsDialog
                            val autoPick = shortsRepository.pickAutoQualityOption(src.videoStreams)
                            val updated = src.copy(
                                selectedQuality = autoPick ?: src.selectedQuality,
                                isAutoQuality = true
                            )
                            resolvedCache[currentVid] = updated
                            val pos = if (preparedVideoId == currentVid) shortsPlayer.currentPosition.coerceAtLeast(0L) else 0L
                            buildAndStartSource(currentVid, updated, pos)
                        },
                        onSelectQuality = { quality ->
                            val src = activeSource ?: return@ShortsOptionsDialog
                            val updated = src.copy(
                                selectedQuality = quality,
                                isAutoQuality = false
                            )
                            resolvedCache[currentVid] = updated
                            val pos = if (preparedVideoId == currentVid) shortsPlayer.currentPosition.coerceAtLeast(0L) else 0L
                            buildAndStartSource(currentVid, updated, pos)
                        },
                        onSelectAudio = { audio ->
                            val src = activeSource ?: return@ShortsOptionsDialog
                            // Ensure separate video+audio tracks are used if switching audio language
                            val currentQuality = src.selectedQuality
                            val upgradedVideo = if (currentQuality != null && !currentQuality.isVideoOnly) {
                                src.videoStreams.firstOrNull { it.isVideoOnly && it.height == currentQuality.height }
                                    ?: src.videoStreams.firstOrNull { it.isVideoOnly }
                                    ?: currentQuality
                            } else {
                                currentQuality
                            }
                            val updated = src.copy(
                                selectedQuality = upgradedVideo,
                                selectedAudio = audio
                            )
                            resolvedCache[currentVid] = updated
                            val pos = if (preparedVideoId == currentVid) shortsPlayer.currentPosition.coerceAtLeast(0L) else 0L
                            buildAndStartSource(currentVid, updated, pos)
                        },
                        onSelectSpeed = { speed ->
                            playbackSpeed = speed
                        },
                        onDismiss = { showOptionsDialog = false }
                    )
                }
            }
        }
    }
}

@Composable
private fun ShortsOptionsDialog(
    source: ShortStreamSource?,
    playbackSpeed: Float,
    onSelectAutoQuality: () -> Unit,
    onSelectQuality: (VideoStreamOption) -> Unit,
    onSelectAudio: (AudioStreamOption) -> Unit,
    onSelectSpeed: (Float) -> Unit,
    onDismiss: () -> Unit
) {
    Dialog(onDismissRequest = onDismiss) {
        FrostedGlassCard(
            shape = RoundedCornerShape(24.dp),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 520.dp)
                .background(Color(0xF00B0B0E), RoundedCornerShape(24.dp))
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Short Settings", style = MaterialTheme.typography.titleLarge)
                    IconButton(onClick = onDismiss, modifier = Modifier.size(30.dp)) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Close",
                            tint = MonochromeColors.Silver
                        )
                    }
                }

                HorizontalDivider(thickness = 0.8.dp, color = MonochromeColors.SpecularDim)
                Text("Playback Speed", style = MaterialTheme.typography.labelMedium, color = MonochromeColors.Silver)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 2.0f).forEach { speed ->
                        val label = if (speed == 1.0f) "1x" else "${speed}x"
                        MonochromeGlassPill(
                            label = label,
                            selected = kotlin.math.abs(playbackSpeed - speed) < 0.05f,
                            onClick = { onSelectSpeed(speed) }
                        )
                    }
                }

                HorizontalDivider(thickness = 0.8.dp, color = MonochromeColors.SpecularDim)
                Text("Video Quality", style = MaterialTheme.typography.labelMedium, color = MonochromeColors.Silver)
                if (source == null) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.padding(vertical = 6.dp)
                    ) {
                        CircularProgressIndicator(
                            color = MonochromeColors.PureLight,
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp
                        )
                        Text("Loading quality & audio tracks...", style = MaterialTheme.typography.bodySmall)
                    }
                } else if (source.videoStreams.isEmpty()) {
                    Text("Auto quality (HLS Adaptive)", style = MaterialTheme.typography.bodySmall)
                } else {
                    ShortOptionRow(
                        title = "Auto (Recommended)",
                        subtitle = "Adapts to connection • Now ${source.selectedQuality?.qualityLabel ?: "Best"}",
                        selected = source.isAutoQuality,
                        onClick = onSelectAutoQuality
                    )
                    source.videoStreams.forEach { q ->
                        val selected = !source.isAutoQuality && q.id == source.selectedQuality?.id
                        ShortOptionRow(
                            title = q.qualityLabel,
                            subtitle = "${q.formatName} • ${if (q.isVideoOnly) "HD" else "Muxed"}",
                            selected = selected,
                            onClick = { onSelectQuality(q) }
                        )
                    }
                }

                if (source != null) {
                    HorizontalDivider(thickness = 0.8.dp, color = MonochromeColors.SpecularDim)
                    Text("Audio Track", style = MaterialTheme.typography.labelMedium, color = MonochromeColors.Silver)
                    when {
                        source.audioStreams.isNotEmpty() -> {
                            source.audioStreams.forEach { a ->
                                val selected = a.id == source.selectedAudio?.id
                                ShortOptionRow(
                                    title = a.shortLabel,
                                    subtitle = a.displayLabel,
                                    selected = selected,
                                    onClick = { onSelectAudio(a) }
                                )
                            }
                        }
                        source.isHls -> {
                            ShortOptionRow(
                                title = "Default Audio",
                                subtitle = "Adaptive HLS Audio",
                                selected = true,
                                onClick = {}
                            )
                        }
                        else -> {
                            ShortOptionRow(
                                title = "Original Audio",
                                subtitle = "Embedded MP4 Track",
                                selected = true,
                                onClick = {}
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ShortOptionRow(
    title: String,
    subtitle: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(if (selected) MonochromeColors.GlassFillHigh else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 9.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall.copy(
                    color = MonochromeColors.PureLight,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                )
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = MonochromeColors.Silver
            )
        }
        if (selected) {
            Icon(
                imageVector = Icons.Rounded.Check,
                contentDescription = "Selected",
                tint = MonochromeColors.PureLight
            )
        }
    }
}

@Composable
private fun ShortsActionButton(
    icon: ImageVector,
    label: String,
    selected: Boolean = false,
    onClick: () -> Unit
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.clickable(onClick = onClick)
    ) {
        Box(
            modifier = Modifier
                .size(46.dp)
                .clip(CircleShape)
                .background(if (selected) MonochromeColors.PureLight else Color(0x88000000))
                .border(1.dp, MonochromeColors.SpecularBright, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = if (selected) MonochromeColors.Obsidian else MonochromeColors.PureLight,
                modifier = Modifier.size(22.dp)
            )
        }
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(color = MonochromeColors.PureLight)
        )
    }
}
