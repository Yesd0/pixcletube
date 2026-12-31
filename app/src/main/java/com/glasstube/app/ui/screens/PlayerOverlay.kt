package com.glasstube.app.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.LayoutInflater
import android.view.PixelCopy
import android.view.SurfaceView
import android.view.TextureView
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AspectRatio
import androidx.compose.material.icons.rounded.BlurOn
import androidx.compose.material.icons.rounded.Cast
import androidx.compose.material.icons.rounded.ChatBubbleOutline
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.FastForward
import androidx.compose.material.icons.rounded.FastRewind
import androidx.compose.material.icons.rounded.Forum
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.FullscreenExit
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Login
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PictureInPictureAlt
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Tag
import androidx.compose.material.icons.rounded.ThumbUp
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material.icons.rounded.ZoomIn
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.zIndex
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import coil3.SingletonImageLoader
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.allowHardware
import coil3.toBitmap
import com.glasstube.app.R
import com.glasstube.app.data.account.LiveChatMessage
import com.glasstube.app.data.account.LiveChatMessageKind
import com.glasstube.app.data.account.LiveChatMode
import com.glasstube.app.data.extractor.AudioStreamOption
import com.glasstube.app.data.extractor.CodecSupportHelper
import com.glasstube.app.data.extractor.VideoChapter
import com.glasstube.app.data.extractor.VideoCommentItem
import com.glasstube.app.data.extractor.VideoDetails
import com.glasstube.app.data.extractor.VideoItem
import com.glasstube.app.data.extractor.VideoStreamOption
import com.glasstube.app.player.AmbientLightEngine
import com.glasstube.app.player.PlayerUiState
import com.glasstube.app.ui.CommentsUiState
import com.glasstube.app.ui.LiveChatUiState
import com.glasstube.app.ui.components.SubscribeRedButton
import com.glasstube.app.ui.components.VerifiedBadge
import com.glasstube.app.ui.components.VideoFeedCard
import com.glasstube.app.ui.theme.AmbientMonochromeBackdrop
import com.glasstube.app.ui.theme.FrostedGlassCard
import com.glasstube.app.ui.theme.MonochromeColors
import com.glasstube.app.ui.theme.MonochromeGlassPill
import com.glasstube.app.util.Formatters
import com.glasstube.app.util.TextCleaner
import com.glasstube.app.util.VideoCode
import dev.chrisbanes.haze.HazeState
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import java.util.Locale
import kotlin.coroutines.resume
import kotlin.math.abs
import kotlin.math.roundToInt

private enum class PlayerMenuCategory(val label: String) {
    SPEED("Speed"),
    QUALITY("Quality"),
    AUDIO("Audio"),
    TOOLS("Tools")
}

@Composable
fun MiniPlayerCapsule(
    state: PlayerUiState,
    hazeState: HazeState? = null,
    onExpand: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    dockedMode: Boolean = false
) {
    val progress = if (state.durationMs > 0L) {
        (state.positionMs.toFloat() / state.durationMs.toFloat()).coerceIn(0f, 1f)
    } else 0f

    val containerMod = if (dockedMode) {
        modifier
            .fillMaxWidth()
            .background(Color.Transparent)
            .clickable(onClick = onExpand)
    } else {
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(MonochromeColors.Graphite)
            .border(0.8.dp, MonochromeColors.BorderHairline, RoundedCornerShape(18.dp))
            .clickable(onClick = onExpand)
    }

    Column(modifier = containerMod) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Concept Mini-Player left rounded 16:9 thumbnail
            Box(
                modifier = Modifier
                    .width(74.dp)
                    .aspectRatio(16f / 9f)
                    .clip(RoundedCornerShape(10.dp))
                    .background(MonochromeColors.Obsidian),
                contentAlignment = Alignment.Center
            ) {
                if (state.displayThumbnail.isNotBlank()) {
                    AsyncImage(
                        model = state.displayThumbnail,
                        contentDescription = state.displayTitle,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else if (state.displayChannelAvatar.isNotBlank()) {
                    AsyncImage(
                        model = state.displayChannelAvatar,
                        contentDescription = state.displayChannel,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Icon(
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = null,
                        tint = MonochromeColors.PureLight
                    )
                }
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (state.isLoadingStream) "Loading stream..." else state.displayTitle,
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontWeight = FontWeight.SemiBold,
                        color = MonochromeColors.PureLight
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(2.dp))
                val subtitle = when {
                    !state.guardianStatus.isNullOrBlank() -> state.guardianStatus
                    else -> buildString {
                        append(state.displayChannel)
                        if (state.isAudioOnly) append(" • Audio")
                        if (state.isOffline) append(" • Offline")
                    }
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    if (state.isPlaying && !state.isBuffering && !state.isLoadingStream) {
                        MiniPlayingBars()
                    }
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (!state.guardianStatus.isNullOrBlank()) {
                            MonochromeColors.PureLight
                        } else {
                            MonochromeColors.Silver
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (state.guardianStatus.isNullOrBlank() && state.displayChannel.isNotBlank()) {
                        VerifiedBadge(size = 11.dp)
                    }
                }
            }

            if (state.isBuffering || state.isLoadingStream) {
                CircularProgressIndicator(
                    modifier = Modifier
                        .padding(horizontal = 8.dp)
                        .size(20.dp),
                    strokeWidth = 2.dp,
                    color = MonochromeColors.LiveAccent
                )
            } else {
                IconButton(onClick = onTogglePlayPause, modifier = Modifier.size(38.dp)) {
                    Icon(
                        imageVector = when {
                            state.isEnded -> Icons.Rounded.Replay
                            state.isPlaying -> Icons.Rounded.Pause
                            else -> Icons.Rounded.PlayArrow
                        },
                        contentDescription = when {
                            state.isEnded -> "Replay"
                            state.isPlaying -> "Pause"
                            else -> "Play"
                        },
                        tint = MonochromeColors.PureLight,
                        modifier = Modifier.size(24.dp)
                    )
                }
            }

            IconButton(onClick = onClose, modifier = Modifier.size(36.dp)) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = "Close player",
                    tint = MonochromeColors.PureLight,
                    modifier = Modifier.size(20.dp)
                )
            }
        }

        // Thin full-width YouTube-red progress bar
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(2.dp)
                .background(Color(0xFF333333))
        ) {
            Box(
                modifier = Modifier
                    .fillMaxHeight()
                    .fillMaxWidth(progress)
                    .background(MonochromeColors.LiveAccent)
            )
        }
    }
}

@OptIn(UnstableApi::class)
@Composable
fun ExpandedPlayerScreen(
    state: PlayerUiState,
    player: Player?,
    isSubscribed: Boolean,
    isLiked: Boolean = false,
    isYouTubeConnected: Boolean = false,
    ambientModeEnabled: Boolean = true,
    liveChatState: LiveChatUiState = LiveChatUiState(),
    commentsState: CommentsUiState = CommentsUiState(),
    skipSeconds: Int = 10,
    onMinimize: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onSkipBy: (Long) -> Unit,
    onSelectQuality: (VideoStreamOption) -> Unit,
    onSelectAutoQuality: () -> Unit = {},
    onSelectAudioTrack: (AudioStreamOption) -> Unit,
    onToggleAmbientMode: (Boolean) -> Unit = {},
    onSetPlaybackSpeed: (Float) -> Unit,
    onToggleAudioOnly: () -> Unit,
    onToggleFullscreen: () -> Unit,
    onEnterPip: () -> Unit,
    onDownload: (VideoDetails, VideoStreamOption?, AudioStreamOption?, Boolean) -> Unit,
    onSaveToPlaylist: ((VideoDetails) -> Unit)? = null,
    onToggleLike: (String) -> Unit = {},
    onToggleLiveChat: (Boolean) -> Unit = {},
    onSwitchLiveChatMode: (LiveChatMode) -> Unit = {},
    onSendLiveChatMessage: (String) -> Unit = {},
    onToggleComments: (Boolean) -> Unit = {},
    onPostComment: (String) -> Unit = {},
    onRequireSignIn: () -> Unit = {},
    onToggleSubscribe: (String, String, String, Long) -> Unit,
    onOpenChannel: (String) -> Unit,
    onPlayRelated: (String) -> Unit,
    modifier: Modifier = Modifier,
    onRetry: () -> Unit = {},
    onSaveRelatedToPlaylist: ((VideoItem) -> Unit)? = null,
    onMoreRelatedClick: ((VideoItem) -> Unit)? = null,
    onShareVideo: ((VideoDetails) -> Unit)? = null,
    onToast: ((String) -> Unit)? = null
) {
    var showControls by remember { mutableStateOf(true) }
    var showUnifiedMenu by remember { mutableStateOf(false) }
    var showDownloadDialog by remember { mutableStateOf(false) }
    var showCastDialog by remember { mutableStateOf(false) }
    var showChaptersSheet by remember { mutableStateOf(false) }
    var expandDescription by remember { mutableStateOf(false) }
    var isScrubbing by remember { mutableStateOf(false) }
    var scrubPositionFraction by remember { mutableFloatStateOf(0f) }

    // Touch gesture HUD states (Hold 2x, Double-Tap skip/play, 2-finger screen fit & 10x zoom)
    var doubleTapFeedback by remember { mutableStateOf<Pair<String, Boolean>?>(null) }
    var isHold2xActive by remember { mutableStateOf(false) }
    var isFillScreenMode by remember { mutableStateOf(false) }
    var zoomScale by remember { mutableFloatStateOf(1.0f) }
    var zoomOffset by remember { mutableStateOf(Offset.Zero) }
    var zoomHudLabel by remember { mutableStateOf<String?>(null) }
    var stageSize by remember { mutableStateOf(IntSize.Zero) }
    var playerViewRef by remember { mutableStateOf<PlayerView?>(null) }
    var showLandscapeUpNext by remember { mutableStateOf(false) }

    val useHdrSurface = remember(state.selectedQuality?.isHdr) {
        state.selectedQuality?.isHdr == true && CodecSupportHelper.canPlayHdr()
    }
    val ambientContext = LocalContext.current
    val ambientEngine = remember { AmbientLightEngine() }
    var ambientTransitionMs by remember { mutableIntStateOf(680) }
    var thumbnailAmbientFrame by remember {
        mutableStateOf<com.glasstube.app.player.AmbientLightFrame?>(null)
    }

    // Landscape-only Smart Ambilight colors (HSV clustering, black-bar filter, adaptive scene-cut smoothing)
    var rawLeftGlow by remember { mutableStateOf(Color(0xFF14141A)) }
    var rawRightGlow by remember { mutableStateOf(Color(0xFF14141A)) }
    var rawTopGlow by remember { mutableStateOf(Color(0xFF0E0E13)) }
    var rawBottomGlow by remember { mutableStateOf(Color(0xFF0E0E13)) }

    val leftGlowColor by animateColorAsState(targetValue = rawLeftGlow, animationSpec = tween(ambientTransitionMs), label = "ambientLeft")
    val rightGlowColor by animateColorAsState(targetValue = rawRightGlow, animationSpec = tween(ambientTransitionMs), label = "ambientRight")
    val topGlowColor by animateColorAsState(targetValue = rawTopGlow, animationSpec = tween(ambientTransitionMs), label = "ambientTop")
    val bottomGlowColor by animateColorAsState(targetValue = rawBottomGlow, animationSpec = tween(ambientTransitionMs), label = "ambientBottom")

    // Prepare fallback thumbnail palette once per video for SurfaceView/HDR frames when PixelCopy is blocked
    LaunchedEffect(state.displayThumbnail, ambientModeEnabled) {
        thumbnailAmbientFrame = null
        ambientEngine.reset()
        val thumb = state.displayThumbnail
        if (!ambientModeEnabled || thumb.isBlank()) return@LaunchedEffect
        runCatching {
            val req = ImageRequest.Builder(ambientContext)
                .data(thumb)
                .size(48, 32)
                .allowHardware(false)
                .build()
            val result = SingletonImageLoader.get(ambientContext).execute(req)
            val bmp = result.image?.toBitmap()
            if (bmp != null) {
                thumbnailAmbientFrame = AmbientLightEngine().processBitmap(bmp, isHdr = useHdrSurface)
            }
        }
    }

    LaunchedEffect(state.isFullscreen, state.isPlaying, state.isAudioOnly, state.isInPipMode, ambientModeEnabled, showLandscapeUpNext, playerViewRef, useHdrSurface) {
        if (!state.isFullscreen || state.isAudioOnly || state.isInPipMode || !ambientModeEnabled || showLandscapeUpNext) {
            return@LaunchedEffect
        }
        val mainHandler = Handler(Looper.getMainLooper())
        while (true) {
            var updated = false
            val surface = playerViewRef?.videoSurfaceView
            when (surface) {
                is TextureView -> if (surface.isAvailable && surface.width > 0 && surface.height > 0) {
                    runCatching {
                        val bmp = surface.getBitmap(12, 8)
                        if (bmp != null) {
                            try {
                                val frame = ambientEngine.processBitmap(bmp, isHdr = false)
                                ambientTransitionMs = frame.transitionDurationMs
                                rawLeftGlow = frame.left
                                rawRightGlow = frame.right
                                rawTopGlow = frame.top
                                rawBottomGlow = frame.bottom
                                updated = true
                            } finally {
                                bmp.recycle()
                            }
                        }
                    }
                }
                is SurfaceView -> if (surface.holder.surface.isValid && surface.width > 0 && surface.height > 0) {
                    val bmp = runCatching { captureSurfaceSample(surface, mainHandler) }.getOrNull()
                    if (bmp != null) {
                        try {
                            if (ambientEngine.hasUsableSignal(bmp)) {
                                val frame = ambientEngine.processBitmap(bmp, isHdr = true)
                                ambientTransitionMs = frame.transitionDurationMs
                                rawLeftGlow = frame.left
                                rawRightGlow = frame.right
                                rawTopGlow = frame.top
                                rawBottomGlow = frame.bottom
                                updated = true
                            }
                        } finally {
                            bmp.recycle()
                        }
                    }
                }
            }
            if (!updated) {
                thumbnailAmbientFrame?.let { fb ->
                    ambientTransitionMs = 820
                    rawLeftGlow = fb.left
                    rawRightGlow = fb.right
                    rawTopGlow = fb.top
                    rawBottomGlow = fb.bottom
                }
            }
            delay(if (state.isPlaying) 650L else 1_200L)
        }
    }

    val latestPlaybackSpeed by rememberUpdatedState(state.playbackSpeed)
    val latestIsFullscreen by rememberUpdatedState(state.isFullscreen)
    val latestHold2xActive by rememberUpdatedState(isHold2xActive)
    val latestShowLandscapeUpNext by rememberUpdatedState(showLandscapeUpNext)
    val latestHasRelated by rememberUpdatedState(!state.activeVideo?.relatedVideos.isNullOrEmpty())

    LaunchedEffect(state.isFullscreen, state.activeVideo?.url, state.offlineDownload?.videoUrl) {
        if (!state.isFullscreen) showLandscapeUpNext = false
    }

    LaunchedEffect(state.activeVideo?.url, state.offlineDownload?.videoUrl) {
        isFillScreenMode = false
        zoomScale = 1.0f
        zoomOffset = Offset.Zero
        zoomHudLabel = null
        showLandscapeUpNext = false
    }

    LaunchedEffect(state.isEnded) {
        if (state.isEnded) {
            showControls = true
        }
    }

    LaunchedEffect(showControls, state.isPlaying, isScrubbing, showUnifiedMenu, showLandscapeUpNext) {
        if (showControls && state.isPlaying && !isScrubbing && !showUnifiedMenu && !showLandscapeUpNext) {
            delay(3_500L)
            showControls = false
        }
    }

    LaunchedEffect(doubleTapFeedback) {
        if (doubleTapFeedback != null) {
            delay(650L)
            doubleTapFeedback = null
        }
    }

    LaunchedEffect(zoomHudLabel) {
        if (zoomHudLabel != null) {
            delay(1_100L)
            zoomHudLabel = null
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        AmbientMonochromeBackdrop()

        Column(
            modifier = Modifier
                .fillMaxSize()
                .then(
                    if (state.isFullscreen || state.isInPipMode) {
                        Modifier
                    } else {
                        Modifier
                            .statusBarsPadding()
                            .navigationBarsPadding()
                    }
                )
        ) {
            val stageModifier = if (state.isFullscreen || state.isInPipMode) {
                Modifier.fillMaxSize()
            } else {
                Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 9f)
            }

            Box(
                modifier = stageModifier
                    .clipToBounds()
                    .background(MonochromeColors.Obsidian)
                    .onSizeChanged { stageSize = it }
                    .pointerInput(state.isInPipMode) {
                        if (state.isInPipMode) return@pointerInput
                        // Reliable Hold-2x on Main pass so HUD buttons, scrubber, and Up-Next tray keep touch priority.
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = true, pass = PointerEventPass.Main)
                            if (latestShowLandscapeUpNext) return@awaitEachGesture
                            val startPos = down.position
                            var holdActivated = false
                            val savedSpeed = latestPlaybackSpeed
                            try {
                                val touchSlopSq = (viewConfiguration.touchSlop * 2f).let { it * it }
                                val deadline = System.currentTimeMillis() + viewConfiguration.longPressTimeoutMillis
                                var cancelled = false

                                while (System.currentTimeMillis() < deadline && !cancelled) {
                                    val remaining = (deadline - System.currentTimeMillis()).coerceAtLeast(1L)
                                    val event = withTimeoutOrNull(remaining) {
                                        awaitPointerEvent(PointerEventPass.Main)
                                    } ?: break

                                    val pressedCount = event.changes.count { it.pressed }
                                    if (pressedCount != 1 || event.changes.any { it.isConsumed }) {
                                        cancelled = true
                                        break
                                    }
                                    val pointer = event.changes.first()
                                    val dx = pointer.position.x - startPos.x
                                    val dy = pointer.position.y - startPos.y
                                    if (dx * dx + dy * dy > touchSlopSq) {
                                        cancelled = true
                                        break
                                    }
                                }

                                if (!cancelled && !latestShowLandscapeUpNext) {
                                    holdActivated = true
                                    isHold2xActive = true
                                    onSetPlaybackSpeed(2.0f)

                                    while (true) {
                                        val event = awaitPointerEvent(PointerEventPass.Main)
                                        if (event.changes.none { it.pressed }) {
                                            break
                                        }
                                        event.changes.forEach { it.consume() }
                                    }
                                }
                            } finally {
                                if (holdActivated) {
                                    isHold2xActive = false
                                    onSetPlaybackSpeed(savedSpeed)
                                }
                            }
                        }
                    }
                    .pointerInput(state.isInPipMode, skipSeconds) {
                        if (state.isInPipMode) return@pointerInput
                        detectTapGestures(
                            onTap = {
                                if (latestShowLandscapeUpNext) {
                                    showLandscapeUpNext = false
                                } else {
                                    showControls = !showControls
                                }
                            },
                            onDoubleTap = { offset ->
                                val width = size.width.toFloat().coerceAtLeast(1f)
                                val frac = offset.x / width
                                when {
                                    frac < 0.38f -> {
                                        onSkipBy(-skipSeconds * 1000L)
                                        doubleTapFeedback = "-${skipSeconds}s" to false
                                    }
                                    frac > 0.62f -> {
                                        onSkipBy(skipSeconds * 1000L)
                                        doubleTapFeedback = "+${skipSeconds}s" to true
                                    }
                                    else -> onTogglePlayPause()
                                }
                            }
                        )
                    }
                    .pointerInput(state.isInPipMode) {
                        if (state.isInPipMode) return@pointerInput
                        awaitEachGesture {
                            awaitFirstDown(requireUnconsumed = false)
                            var isPinchGesture = false
                            var pinchFactor = 1f
                            var enteredFillDuringPinch = false
                            var totalDx = 0f
                            var totalDy = 0f

                            do {
                                val event = awaitPointerEvent()
                                val pressedCount = event.changes.count { it.pressed }
                                if (pressedCount >= 2) {
                                    isPinchGesture = true
                                    val zoomChange = event.calculateZoom()
                                    val panChange = event.calculatePan()
                                    pinchFactor *= zoomChange

                                    if (!isFillScreenMode && zoomScale <= 1.02f) {
                                        if (pinchFactor > 1.12f) {
                                            isFillScreenMode = true
                                            zoomHudLabel = "Full Screen"
                                            pinchFactor = 1f
                                            enteredFillDuringPinch = true
                                        }
                                    } else {
                                        val shouldEnterOrAdjustFreeZoom = zoomScale > 1.02f ||
                                            (zoomChange > 1.005f && (!enteredFillDuringPinch || pinchFactor > 1.25f))

                                        if (shouldEnterOrAdjustFreeZoom) {
                                            val nextScale = (zoomScale * zoomChange).coerceIn(1.0f, 10.0f)
                                            val maxX = ((stageSize.width * (nextScale - 1f)) / 2f).coerceAtLeast(0f)
                                            val maxY = ((stageSize.height * (nextScale - 1f)) / 2f).coerceAtLeast(0f)
                                            zoomScale = nextScale
                                            zoomOffset = if (nextScale <= 1.02f) {
                                                Offset.Zero
                                            } else {
                                                Offset(
                                                    x = (zoomOffset.x + panChange.x).coerceIn(-maxX, maxX),
                                                    y = (zoomOffset.y + panChange.y).coerceIn(-maxY, maxY)
                                                )
                                            }
                                            zoomHudLabel = if (nextScale <= 1.02f) {
                                                "Full Screen"
                                            } else {
                                                String.format(Locale.US, "Zoom %.1fx", nextScale)
                                            }
                                            pinchFactor = 1f
                                        } else if (zoomChange < 1f && zoomScale <= 1.02f && pinchFactor < 0.86f) {
                                            isFillScreenMode = false
                                            zoomScale = 1.0f
                                            zoomOffset = Offset.Zero
                                            zoomHudLabel = "Original Ratio"
                                            pinchFactor = 1f
                                        }
                                    }

                                    event.changes.forEach { it.consume() }
                                } else if (pressedCount == 1 && !isPinchGesture && !latestHold2xActive) {
                                    val pan = event.calculatePan()
                                    if (zoomScale > 1.05f) {
                                        val maxX = ((stageSize.width * (zoomScale - 1f)) / 2f).coerceAtLeast(0f)
                                        val maxY = ((stageSize.height * (zoomScale - 1f)) / 2f).coerceAtLeast(0f)
                                        zoomOffset = Offset(
                                            x = (zoomOffset.x + pan.x).coerceIn(-maxX, maxX),
                                            y = (zoomOffset.y + pan.y).coerceIn(-maxY, maxY)
                                        )
                                        if (abs(pan.x) > 1f || abs(pan.y) > 1f) {
                                            event.changes.forEach { it.consume() }
                                        }
                                    } else {
                                        totalDx += pan.x
                                        totalDy += pan.y
                                        if (abs(totalDy) > 24f && abs(totalDy) > abs(totalDx) * 1.4f) {
                                            event.changes.forEach { it.consume() }
                                        }
                                    }
                                }
                            } while (event.changes.any { !it.changedToUpIgnoreConsumed() && it.pressed })

                            if (!isPinchGesture && !latestHold2xActive && zoomScale <= 1.05f) {
                                if (abs(totalDy) > abs(totalDx) * 1.4f) {
                                    if (totalDy > 115f) {
                                        if (latestIsFullscreen && latestShowLandscapeUpNext) {
                                            showLandscapeUpNext = false
                                        } else if (latestIsFullscreen) {
                                            onToggleFullscreen()
                                        } else {
                                            onMinimize()
                                        }
                                    } else if (totalDy < -115f) {
                                        if (latestIsFullscreen && latestHasRelated) {
                                            showLandscapeUpNext = true
                                            showControls = false
                                        } else if (!latestIsFullscreen) {
                                            onToggleFullscreen()
                                        }
                                    }
                                }
                            }
                        }
                    }
            ) {
                if (state.isAudioOnly) {
                    AudioOnlyStage(
                        thumbnailUrl = state.displayThumbnail,
                        title = state.displayTitle,
                        channelName = state.displayChannel
                    )
                } else {
                    if (state.isFullscreen && !state.isInPipMode && ambientModeEnabled) {
                        Canvas(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(MonochromeColors.Obsidian)
                        ) {
                            // Left edge ambient glow
                            drawRect(
                                brush = Brush.radialGradient(
                                    colors = listOf(leftGlowColor.copy(alpha = 0.72f), Color.Transparent),
                                    center = Offset(0f, size.height * 0.5f),
                                    radius = size.width * 0.62f
                                ),
                                size = size
                            )
                            // Right edge ambient glow
                            drawRect(
                                brush = Brush.radialGradient(
                                    colors = listOf(rightGlowColor.copy(alpha = 0.72f), Color.Transparent),
                                    center = Offset(size.width, size.height * 0.5f),
                                    radius = size.width * 0.62f
                                ),
                                size = size
                            )
                            // Top & Bottom subtle halo
                            drawRect(
                                brush = Brush.verticalGradient(
                                    colors = listOf(
                                        topGlowColor.copy(alpha = 0.36f),
                                        Color.Transparent,
                                        bottomGlowColor.copy(alpha = 0.36f)
                                    )
                                ),
                                size = size
                            )
                        }
                    }

                    val layoutRes = if (useHdrSurface) {
                        R.layout.player_surface_view
                    } else {
                        R.layout.player_texture_view
                    }
                    key(useHdrSurface) {
                        AndroidView(
                            factory = { ctx ->
                                (LayoutInflater.from(ctx).inflate(layoutRes, null, false) as PlayerView).apply {
                                    useController = false
                                    resizeMode = if (isFillScreenMode) {
                                        AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                                    } else {
                                        AspectRatioFrameLayout.RESIZE_MODE_FIT
                                    }
                                    setShowBuffering(PlayerView.SHOW_BUFFERING_NEVER)
                                    setShutterBackgroundColor(android.graphics.Color.TRANSPARENT)
                                    setBackgroundColor(android.graphics.Color.TRANSPARENT)
                                }.also { playerViewRef = it }
                            },
                            update = { view ->
                                if (playerViewRef !== view) playerViewRef = view
                                if (view.player !== player) {
                                    view.player = player
                                }
                                view.setBackgroundColor(android.graphics.Color.TRANSPARENT)
                                view.setShutterBackgroundColor(android.graphics.Color.TRANSPARENT)
                                val targetResize = if (isFillScreenMode) {
                                    AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                                } else {
                                    AspectRatioFrameLayout.RESIZE_MODE_FIT
                                }
                                if (view.resizeMode != targetResize) {
                                    view.resizeMode = targetResize
                                }
                                view.keepScreenOn = state.isPlaying
                            },
                            onRelease = { oldView ->
                                oldView.player = null
                                if (playerViewRef === oldView) {
                                    playerViewRef = null
                                }
                            },
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer {
                                    scaleX = zoomScale
                                    scaleY = zoomScale
                                    translationX = zoomOffset.x
                                    translationY = zoomOffset.y
                                }
                        )
                    }
                }

                if ((state.isBuffering || state.isLoadingStream) && !state.isInPipMode) {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(color = MonochromeColors.PureLight)
                    }
                }

                val stageError = state.errorMessage
                val isInitialLoadFailure = stageError != null &&
                    state.activeVideo == null &&
                    state.offlineDownload == null
                if (stageError != null && !isInitialLoadFailure && !state.isLoadingStream && !state.isInPipMode) {
                    Column(
                        modifier = Modifier
                            .align(Alignment.Center)
                            .padding(horizontal = 24.dp)
                            .clip(RoundedCornerShape(20.dp))
                            .background(Color(0xDA08080B))
                            .border(1.dp, MonochromeColors.SpecularMid, RoundedCornerShape(20.dp))
                            .padding(16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = stageError,
                            style = MaterialTheme.typography.bodyMedium.copy(color = MonochromeColors.PureLight),
                            maxLines = 4,
                            overflow = TextOverflow.Ellipsis
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            MonochromeGlassPill(
                                label = "Retry",
                                icon = Icons.Rounded.Refresh,
                                selected = true,
                                onClick = onRetry
                            )
                            MonochromeGlassPill(
                                label = "Copy error",
                                icon = Icons.Rounded.ContentCopy,
                                onClick = {
                                    val cm = ambientContext.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                    cm?.setPrimaryClip(ClipData.newPlainText("PixcleTube Playback Error", stageError))
                                    onToast?.invoke("Error copied")
                                }
                            )
                        }
                    }
                }

                // Gesture overlays: Hold 2x, Double-Tap Seek, Zoom Status
                if (isHold2xActive) {
                    GesturePillOverlay(
                        icon = Icons.Rounded.FastForward,
                        text = "2.0x Speed",
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .padding(top = 14.dp)
                    )
                }

                zoomHudLabel?.let { label ->
                    GesturePillOverlay(
                        icon = if (zoomScale > 1.02f) Icons.Rounded.ZoomIn else Icons.Rounded.AspectRatio,
                        text = label,
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .padding(top = 14.dp)
                    )
                }

                doubleTapFeedback?.let { (label, forward) ->
                    GesturePillOverlay(
                        icon = if (forward) Icons.Rounded.FastForward else Icons.Rounded.FastRewind,
                        text = label,
                        modifier = Modifier
                            .align(if (forward) Alignment.CenterEnd else Alignment.CenterStart)
                            .padding(horizontal = 24.dp)
                    )
                }

                // Minimal HUD: Minimize + ONE unified control button + Landscape Up Next hint
                androidx.compose.animation.AnimatedVisibility(
                    visible = showControls && !state.isInPipMode && !showLandscapeUpNext,
                    enter = fadeIn(),
                    exit = fadeOut(),
                    modifier = Modifier.fillMaxSize()
                ) {
                    PlayerHudOverlay(
                        state = state,
                        isScrubbing = isScrubbing,
                        scrubFraction = scrubPositionFraction,
                        hasRelatedVideos = !state.activeVideo?.relatedVideos.isNullOrEmpty(),
                        onScrubStart = { fraction ->
                            isScrubbing = true
                            scrubPositionFraction = fraction
                        },
                        onScrubEnd = {
                            isScrubbing = false
                            val targetMs = (scrubPositionFraction * state.durationMs).toLong()
                            onSeekTo(targetMs)
                        },
                        onMinimize = onMinimize,
                        onOpenUnifiedMenu = { showUnifiedMenu = true },
                        onTogglePlayPause = onTogglePlayPause,
                        onSkipBack = { onSkipBy(-skipSeconds * 1000L) },
                        onSkipForward = { onSkipBy(skipSeconds * 1000L) },
                        onToggleFullscreen = onToggleFullscreen,
                        onOpenLandscapeUpNext = {
                            showLandscapeUpNext = true
                            showControls = false
                        },
                        onOpenChapters = {
                            showChaptersSheet = true
                        }
                    )
                }

                // YouTube-style Landscape Swipe-Up Recommended Videos Tray
                val landscapeRelated = state.activeVideo?.relatedVideos.orEmpty()
                androidx.compose.animation.AnimatedVisibility(
                    visible = state.isFullscreen && !state.isInPipMode && showLandscapeUpNext && landscapeRelated.isNotEmpty(),
                    enter = slideInVertically { it } + fadeIn(tween(180)),
                    exit = slideOutVertically { it } + fadeOut(tween(160)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.BottomCenter)
                ) {
                    LandscapeUpNextTray(
                        videos = landscapeRelated,
                        onPlayVideo = { url ->
                            showLandscapeUpNext = false
                            onPlayRelated(url)
                        },
                        onDismiss = { showLandscapeUpNext = false }
                    )
                }
            }

            if (!state.isFullscreen && !state.isInPipMode) {
                when {
                    state.isLoadingStream && state.activeVideo == null -> {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                CircularProgressIndicator(color = MonochromeColors.PureLight)
                                Spacer(modifier = Modifier.height(12.dp))
                                Text(
                                    text = "Fetching direct streams...",
                                    style = MaterialTheme.typography.bodyMedium
                                )
                            }
                        }
                    }

                    state.errorMessage != null && state.activeVideo == null && state.offlineDownload == null -> {
                        val errDetails = state.errorMessage
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(20.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            FrostedGlassCard(modifier = Modifier.fillMaxWidth()) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .verticalScroll(rememberScrollState())
                                        .padding(20.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Text(
                                        text = "Could not load video",
                                        style = MaterialTheme.typography.titleMedium.copy(
                                            fontWeight = FontWeight.SemiBold,
                                            color = MonochromeColors.PureLight
                                        )
                                    )
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(Color(0xFF0A0A0D))
                                            .border(0.8.dp, MonochromeColors.SpecularDim, RoundedCornerShape(12.dp))
                                            .padding(12.dp)
                                    ) {
                                        androidx.compose.foundation.text.selection.SelectionContainer {
                                            Text(
                                                text = errDetails,
                                                style = MaterialTheme.typography.bodySmall.copy(
                                                    color = MonochromeColors.Silver,
                                                    lineHeight = 18.sp
                                                )
                                            )
                                        }
                                    }
                                    Row(
                                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        MonochromeGlassPill(
                                            label = "Retry",
                                            icon = Icons.Rounded.Refresh,
                                            selected = true,
                                            onClick = onRetry
                                        )
                                        MonochromeGlassPill(
                                            label = "Copy error",
                                            icon = Icons.Rounded.ContentCopy,
                                            onClick = {
                                                val cm = ambientContext.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                                cm?.setPrimaryClip(ClipData.newPlainText("PixcleTube Playback Error", errDetails))
                                                onToast?.invoke("Error copied")
                                            }
                                        )
                                        MonochromeGlassPill(
                                            label = "Close",
                                            icon = Icons.Rounded.Close,
                                            onClick = onMinimize
                                        )
                                    }
                                    if (!isYouTubeConnected || errDetails.contains("LOGIN_REQUIRED", ignoreCase = true) || errDetails.contains("cookies", ignoreCase = true)) {
                                        MonochromeGlassPill(
                                            label = if (isYouTubeConnected) "Refresh YouTube Sign-in" else "Sign in to YouTube",
                                            icon = Icons.Rounded.Login,
                                            onClick = onRequireSignIn
                                        )
                                    }
                                }
                            }
                        }
                    }

                    else -> {
                        VideoDetailsBody(
                            state = state,
                            isSubscribed = isSubscribed,
                            isLiked = isLiked,
                            isYouTubeConnected = isYouTubeConnected,
                            liveChatState = liveChatState,
                            commentsState = commentsState,
                            expandDescription = expandDescription,
                            onToggleDescription = { expandDescription = !expandDescription },
                            onOpenUnifiedMenu = { showUnifiedMenu = true },
                            onOpenDownload = { showDownloadDialog = true },
                            onSaveCurrentToPlaylist = state.activeVideo?.let { details ->
                                onSaveToPlaylist?.let { cb -> { cb(details) } }
                            },
                            onToggleLike = onToggleLike,
                            onToggleLiveChat = onToggleLiveChat,
                            onSwitchLiveChatMode = onSwitchLiveChatMode,
                            onSendLiveChatMessage = onSendLiveChatMessage,
                            onToggleComments = onToggleComments,
                            onPostComment = onPostComment,
                            onRequireSignIn = onRequireSignIn,
                            onToggleSubscribe = onToggleSubscribe,
                            onOpenChannel = onOpenChannel,
                            onPlayRelated = onPlayRelated,
                            onSaveRelatedToPlaylist = onSaveRelatedToPlaylist,
                            onMoreRelatedClick = onMoreRelatedClick,
                            onShareCurrentVideo = state.activeVideo?.let { details ->
                                onShareVideo?.let { cb -> { cb(details) } }
                            },
                            onOpenChapters = { showChaptersSheet = true },
                            onSeekTo = onSeekTo,
                            onToast = onToast
                        )
                    }
                }
            }
        }
    }

    if (showUnifiedMenu) {
        UnifiedPlayerMenuDialog(
            state = state,
            isFillScreenMode = isFillScreenMode,
            zoomScale = zoomScale,
            ambientModeEnabled = ambientModeEnabled,
            onToggleScreenMode = {
                isFillScreenMode = !isFillScreenMode
                zoomScale = 1.0f
                zoomOffset = Offset.Zero
                zoomHudLabel = if (isFillScreenMode) "Full Screen" else "Original Ratio"
            },
            onResetZoom = {
                zoomScale = 1.0f
                zoomOffset = Offset.Zero
                zoomHudLabel = if (isFillScreenMode) "Full Screen" else "Original Ratio"
            },
            onSetPlaybackSpeed = onSetPlaybackSpeed,
            onToggleAudioOnly = onToggleAudioOnly,
            onToggleAmbientMode = { onToggleAmbientMode(!ambientModeEnabled) },
            onOpenCast = {
                showUnifiedMenu = false
                showCastDialog = true
            },
            onEnterPip = {
                showUnifiedMenu = false
                onEnterPip()
            },
            onToggleFullscreen = {
                showUnifiedMenu = false
                onToggleFullscreen()
            },
            onSaveToPlaylist = state.activeVideo?.let { details ->
                onSaveToPlaylist?.let { cb ->
                    {
                        showUnifiedMenu = false
                        cb(details)
                    }
                }
            },
            onSelectQuality = { option ->
                onSelectQuality(option)
            },
            onSelectAutoQuality = onSelectAutoQuality,
            onSelectAudioTrack = { track ->
                onSelectAudioTrack(track)
            },
            onDismiss = { showUnifiedMenu = false }
        )
    }

    if (showCastDialog) {
        CastDeviceDialog(
            state = state,
            onDismiss = { showCastDialog = false }
        )
    }

    if (showDownloadDialog && state.activeVideo != null) {
        DownloadOptionsDialog(
            state = state,
            onDownloadVideo = { quality, audio ->
                val active = state.activeVideo ?: return@DownloadOptionsDialog
                showDownloadDialog = false
                onDownload(active, quality, audio, false)
            },
            onDownloadAudio = { audio ->
                val active = state.activeVideo ?: return@DownloadOptionsDialog
                showDownloadDialog = false
                onDownload(active, null, audio, true)
            },
            onDismiss = { showDownloadDialog = false }
        )
    }

    val chaptersForSheet = state.activeVideo?.chapters.orEmpty()
    if (showChaptersSheet && chaptersForSheet.isNotEmpty()) {
        VideoChaptersSheet(
            chapters = chaptersForSheet,
            positionMs = state.positionMs,
            onSeekToChapter = { startMs ->
                onSeekTo(startMs)
            },
            onDismiss = { showChaptersSheet = false }
        )
    }
}

@Composable
private fun GesturePillOverlay(
    icon: ImageVector,
    text: String,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(50))
            .background(Color(0x99000000))
            .border(1.dp, MonochromeColors.SpecularBright, RoundedCornerShape(50))
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MonochromeColors.PureLight,
            modifier = Modifier.size(16.dp)
        )
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium.copy(color = MonochromeColors.PureLight)
        )
    }
}

@Composable
private fun AudioOnlyStage(
    thumbnailUrl: String,
    title: String,
    channelName: String
) {
    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center
    ) {
        if (thumbnailUrl.isNotBlank()) {
            AsyncImage(
                model = thumbnailUrl,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .blur(26.dp)
            )
        }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0x70000000))
        )
        Row(
            modifier = Modifier
                .padding(horizontal = 24.dp)
                .clip(RoundedCornerShape(24.dp))
                .background(MonochromeColors.GlassFillMid)
                .border(1.dp, MonochromeColors.SpecularBright, RoundedCornerShape(24.dp))
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(54.dp)
                    .clip(CircleShape)
                    .background(MonochromeColors.Smoke)
                    .border(1.dp, MonochromeColors.SpecularBright, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                if (thumbnailUrl.isNotBlank()) {
                    AsyncImage(
                        model = thumbnailUrl,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Icon(
                        imageVector = Icons.Rounded.GraphicEq,
                        contentDescription = null,
                        tint = MonochromeColors.PureLight
                    )
                }
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column {
                Text(
                    text = "AUDIO ONLY MODE",
                    style = MaterialTheme.typography.labelSmall.copy(color = MonochromeColors.PureLight)
                )
                Text(
                    text = title.ifBlank { channelName },
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun PlayerHudOverlay(
    state: PlayerUiState,
    isScrubbing: Boolean,
    scrubFraction: Float,
    hasRelatedVideos: Boolean = false,
    onScrubStart: (Float) -> Unit,
    onScrubEnd: () -> Unit,
    onMinimize: () -> Unit,
    onOpenUnifiedMenu: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onSkipBack: () -> Unit = {},
    onSkipForward: () -> Unit = {},
    onToggleFullscreen: () -> Unit,
    onOpenLandscapeUpNext: () -> Unit = {},
    onOpenChapters: () -> Unit = {}
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(Color(0x99000000), Color(0x18000000), Color(0xBF000000))
                )
            )
            .padding(horizontal = 10.dp, vertical = 6.dp)
    ) {
        // Concept Top HUD: minimize chevron (left) + Settings gear (right)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.TopCenter),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onMinimize) {
                Icon(
                    imageVector = Icons.Rounded.KeyboardArrowDown,
                    contentDescription = "Minimize player",
                    tint = MonochromeColors.PureLight,
                    modifier = Modifier.size(28.dp)
                )
            }

            IconButton(onClick = onOpenUnifiedMenu) {
                Icon(
                    imageVector = Icons.Rounded.Settings,
                    contentDescription = "Player settings",
                    tint = MonochromeColors.PureLight,
                    modifier = Modifier.size(22.dp)
                )
            }
        }

        // Concept Center Controls: |<   ▶/❚❚   >|
        Row(
            modifier = Modifier.align(Alignment.Center),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(28.dp)
        ) {
            IconButton(onClick = onSkipBack, modifier = Modifier.size(44.dp)) {
                Icon(
                    imageVector = Icons.Rounded.SkipPrevious,
                    contentDescription = "Skip back",
                    tint = MonochromeColors.PureLight,
                    modifier = Modifier.size(30.dp)
                )
            }

            IconButton(
                onClick = onTogglePlayPause,
                modifier = Modifier
                    .size(56.dp)
                    .clip(CircleShape)
                    .background(Color(0x55000000))
            ) {
                Icon(
                    imageVector = when {
                        state.isEnded -> Icons.Rounded.Replay
                        state.isPlaying -> Icons.Rounded.Pause
                        else -> Icons.Rounded.PlayArrow
                    },
                    contentDescription = when {
                        state.isEnded -> "Replay"
                        state.isPlaying -> "Play"
                        else -> "Play"
                    },
                    tint = MonochromeColors.PureLight,
                    modifier = Modifier.size(38.dp)
                )
            }

            IconButton(onClick = onSkipForward, modifier = Modifier.size(44.dp)) {
                Icon(
                    imageVector = Icons.Rounded.SkipNext,
                    contentDescription = "Skip forward",
                    tint = MonochromeColors.PureLight,
                    modifier = Modifier.size(30.dp)
                )
            }
        }

        val currentFraction = if (isScrubbing) {
            scrubFraction
        } else if (state.durationMs > 0L) {
            (state.positionMs.toFloat() / state.durationMs.toFloat()).coerceIn(0f, 1f)
        } else 0f

        val bufferedFraction = if (state.durationMs > 0L) {
            (state.bufferedPositionMs.toFloat() / state.durationMs.toFloat()).coerceIn(0f, 1f)
        } else 0f

        val displayedPosMs = if (isScrubbing) {
            (scrubFraction * state.durationMs).toLong()
        } else {
            state.positionMs
        }

        val chapters = state.activeVideo?.chapters.orEmpty()
        val heatmapMarkers = state.activeVideo?.heatmapMarkers.orEmpty()
        val activeChapter = remember(chapters, displayedPosMs) {
            if (chapters.isEmpty()) null
            else chapters.lastOrNull { displayedPosMs >= it.startMs } ?: chapters.first()
        }
        val isLive = state.activeVideo?.isLive == true

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.BottomCenter)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .weight(1f)
                        .padding(start = 6.dp, end = 6.dp)
                ) {
                    if (isLive) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(MonochromeColors.LiveAccent)
                            )
                            Text(
                                text = "LIVE",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    color = MonochromeColors.PureLight,
                                    fontWeight = FontWeight.Bold
                                )
                            )
                        }
                    } else {
                        Text(
                            text = "${Formatters.formatMillis(displayedPosMs)} / ${Formatters.formatMillis(state.durationMs)}",
                            style = MaterialTheme.typography.labelSmall.copy(
                                color = MonochromeColors.PureLight,
                                fontWeight = FontWeight.Medium
                            ),
                            maxLines = 1,
                            softWrap = false
                        )
                    }

                    // Hide inline chapter pill while scrubbing so it never overlaps the floating preview tooltip
                    if (!isLive && activeChapter != null && !isScrubbing) {
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(Color(0x99121215))
                                .border(0.6.dp, Color(0x44FFFFFF), RoundedCornerShape(50))
                                .clickable(onClick = onOpenChapters)
                                .padding(horizontal = 8.dp, vertical = 3.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = activeChapter.title,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    color = Color(0xFFF5F5F7),
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 11.sp
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.widthIn(max = 160.dp)
                            )
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                contentDescription = "View chapters",
                                tint = Color(0xFFD0D0D4),
                                modifier = Modifier.size(13.dp)
                            )
                        }
                    }
                }
                if (state.isFullscreen && hasRelatedVideos) {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(Color(0xA6141417))
                            .clickable(onClick = onOpenLandscapeUpNext)
                            .padding(horizontal = 12.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.KeyboardArrowUp,
                            contentDescription = "More videos",
                            tint = MonochromeColors.PureLight,
                            modifier = Modifier.size(15.dp)
                        )
                        Text(
                            text = "More videos",
                            style = MaterialTheme.typography.labelSmall.copy(
                                color = MonochromeColors.PureLight,
                                fontWeight = FontWeight.SemiBold
                            )
                        )
                    }
                }
                IconButton(onClick = onToggleFullscreen, modifier = Modifier.size(36.dp)) {
                    Icon(
                        imageVector = if (state.isFullscreen) Icons.Rounded.FullscreenExit else Icons.Rounded.Fullscreen,
                        contentDescription = "Fullscreen",
                        tint = MonochromeColors.PureLight
                    )
                }
            }

            SegmentedVideoTimeline(
                fraction = currentFraction,
                bufferedFraction = bufferedFraction,
                durationMs = state.durationMs,
                chapters = if (isLive) emptyList() else chapters,
                heatmapMarkers = if (isLive) emptyList() else heatmapMarkers,
                isLive = isLive,
                isScrubbing = isScrubbing,
                onScrubChange = onScrubStart,
                onScrubEnd = onScrubEnd,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 6.dp)
            )
        }
    }
}

@Composable
private fun SegmentedVideoTimeline(
    fraction: Float,
    bufferedFraction: Float,
    durationMs: Long,
    chapters: List<VideoChapter>,
    heatmapMarkers: List<Float>,
    isLive: Boolean,
    isScrubbing: Boolean,
    onScrubChange: (Float) -> Unit,
    onScrubEnd: () -> Unit,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    var trackWidthPx by remember { mutableIntStateOf(0) }
    var tooltipWidthPx by remember { mutableIntStateOf(0) }
    var lastHapticChapterIdx by remember { mutableIntStateOf(-1) }

    val activeColor = if (isLive) MonochromeColors.LiveAccent else Color(0xFFFFFFFF)
    val bufferedColor = Color(0x5AFFFFFF)
    val inactiveColor = Color(0x38FFFFFF)

    val thumbRadiusDp by animateDpAsState(
        targetValue = if (isScrubbing) 8.5.dp else 5.5.dp,
        animationSpec = tween(140),
        label = "timelineThumbR"
    )
    val activeBarHeightDp by animateDpAsState(
        targetValue = if (isScrubbing) 6.dp else 4.dp,
        animationSpec = tween(140),
        label = "timelineBarH"
    )
    val inactiveBarHeightDp by animateDpAsState(
        targetValue = if (isScrubbing) 4.5.dp else 3.dp,
        animationSpec = tween(140),
        label = "timelineInactiveH"
    )
    val heatmapHeightDp by animateDpAsState(
        targetValue = if (isScrubbing) 30.dp else 20.dp,
        animationSpec = tween(180),
        label = "heatmapH"
    )

    val segments = remember(chapters, durationMs) {
        if (chapters.size >= 2 && durationMs > 0L) {
            chapters.map { ch ->
                val s = (ch.startMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
                val e = (ch.endMs.toFloat() / durationMs.toFloat()).coerceIn(s, 1f)
                Triple(ch, s, e)
            }
        } else {
            emptyList()
        }
    }

    val clamped = fraction.coerceIn(0f, 1f)
    val previewMs = (clamped * durationMs).toLong()
    val previewChapterTitle = remember(chapters, previewMs) {
        if (chapters.isEmpty()) null
        else (chapters.lastOrNull { previewMs >= it.startMs } ?: chapters.first()).title
    }

    fun updateFractionFromX(xPx: Float) {
        val w = trackWidthPx.toFloat()
        if (w <= 0f) return
        val next = (xPx / w).coerceIn(0f, 1f)
        if (segments.isNotEmpty() && durationMs > 0L) {
            val ms = (next * durationMs).toLong()
            val idx = segments.indexOfLast { ms >= it.first.startMs }.coerceAtLeast(0)
            if (idx != lastHapticChapterIdx) {
                lastHapticChapterIdx = idx
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            }
        }
        onScrubChange(next)
    }

    Box(
        modifier = modifier
            .height(34.dp)
            .onSizeChanged { trackWidthPx = it.width }
            .pointerInput(durationMs, segments.size) {
                detectTapGestures { offset ->
                    lastHapticChapterIdx = -1
                    updateFractionFromX(offset.x)
                    onScrubEnd()
                }
            }
            .pointerInput(durationMs, segments.size) {
                detectHorizontalDragGestures(
                    onDragStart = { offset ->
                        lastHapticChapterIdx = -1
                        updateFractionFromX(offset.x)
                    },
                    onHorizontalDrag = { change, _ ->
                        change.consume()
                        updateFractionFromX(change.position.x)
                    },
                    onDragEnd = {
                        lastHapticChapterIdx = -1
                        onScrubEnd()
                    },
                    onDragCancel = {
                        lastHapticChapterIdx = -1
                        onScrubEnd()
                    }
                )
            },
        contentAlignment = Alignment.Center
    ) {
        // Floating preview pill safely ABOVE the timestamp row & heatmap (zero overlap!)
        if (isScrubbing && !isLive && durationMs > 0L && trackWidthPx > 0) {
            val thumbXPx = clamped * trackWidthPx
            val effectiveHalfPx = if (tooltipWidthPx > 0) tooltipWidthPx / 2f else with(density) { 80.dp.toPx() }
            val offsetX = (thumbXPx - effectiveHalfPx)
                .coerceIn(0f, (trackWidthPx - effectiveHalfPx * 2f).coerceAtLeast(0f))
            val extraForHeatmap = if (heatmapMarkers.size >= 8) 26 else 0
            val offsetYPx = with(density) { (-(56 + extraForHeatmap)).dp.roundToPx() }
            Row(
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .zIndex(10f)
                    .offset { IntOffset(offsetX.roundToInt(), offsetYPx) }
                    .onSizeChanged { tooltipWidthPx = it.width }
                    .clip(RoundedCornerShape(50))
                    .background(Color(0xF5111114))
                    .border(0.9.dp, Color(0xFF343438), RoundedCornerShape(50))
                    .padding(horizontal = 12.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = Formatters.formatMillis(previewMs),
                    style = MaterialTheme.typography.labelSmall.copy(
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        fontSize = 11.5.sp
                    ),
                    maxLines = 1,
                    softWrap = false
                )
                if (!previewChapterTitle.isNullOrBlank()) {
                    Text(
                        text = "• $previewChapterTitle",
                        style = MaterialTheme.typography.labelSmall.copy(
                            color = Color(0xFFD0D0D6),
                            fontSize = 11.sp
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.widthIn(max = 180.dp)
                    )
                }
            }
        }

        // Smooth "Most Replayed" cubic Bezier heatmap graph shown ONLY while scrubbing the timeline
        val heatmapReveal by animateFloatAsState(
            targetValue = if (isScrubbing && heatmapMarkers.size >= 8 && !isLive) 1f else 0f,
            animationSpec = tween(durationMillis = 220),
            label = "heatmapReveal"
        )
        if (heatmapMarkers.size >= 8 && !isLive && heatmapReveal > 0.01f) {
            Canvas(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .height(heatmapHeightDp)
                    .offset(y = (-heatmapHeightDp) + 6.dp)
                    .graphicsLayer {
                        alpha = heatmapReveal
                        scaleY = heatmapReveal
                        transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0.5f, 1f)
                    }
            ) {
                val w = size.width
                val h = size.height
                if (w <= 0f || h <= 0f) return@Canvas
                val pts = heatmapMarkers
                val n = pts.size
                val wavePath = Path().apply {
                    moveTo(0f, h)
                    val firstY = h * (1f - pts[0].coerceIn(0f, 1f) * 0.92f)
                    lineTo(0f, firstY)
                    for (i in 0 until n - 1) {
                        val x1 = i * w / (n - 1f)
                        val y1 = h * (1f - pts[i].coerceIn(0f, 1f) * 0.92f)
                        val x2 = (i + 1) * w / (n - 1f)
                        val y2 = h * (1f - pts[i + 1].coerceIn(0f, 1f) * 0.92f)
                        val cx = (x1 + x2) / 2f
                        cubicTo(cx, y1, cx, y2, x2, y2)
                    }
                    lineTo(w, h)
                    close()
                }
                drawPath(
                    path = wavePath,
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            Color(0x52FFFFFF),
                            Color(0x1EFFFFFF)
                        )
                    ),
                    style = Fill
                )
                // Crisp subtle crest stroke along the top of the curve
                val crestPath = Path().apply {
                    val firstY = h * (1f - pts[0].coerceIn(0f, 1f) * 0.92f)
                    moveTo(0f, firstY)
                    for (i in 0 until n - 1) {
                        val x1 = i * w / (n - 1f)
                        val y1 = h * (1f - pts[i].coerceIn(0f, 1f) * 0.92f)
                        val x2 = (i + 1) * w / (n - 1f)
                        val y2 = h * (1f - pts[i + 1].coerceIn(0f, 1f) * 0.92f)
                        val cx = (x1 + x2) / 2f
                        cubicTo(cx, y1, cx, y2, x2, y2)
                    }
                }
                drawPath(
                    path = crestPath,
                    color = Color(0x88FFFFFF),
                    style = Stroke(width = 1.dp.toPx(), cap = StrokeCap.Round)
                )
            }
        }

        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(24.dp)
        ) {
            val w = size.width
            val cy = size.height / 2f
            val gapPx = 2.5.dp.toPx()
            val activeHPx = activeBarHeightDp.toPx()
            val inactiveHPx = inactiveBarHeightDp.toPx()
            val thumbRPx = thumbRadiusDp.toPx()
            val bufClamped = bufferedFraction.coerceIn(clamped, 1f)

            if (segments.isEmpty()) {
                val r = activeHPx / 2f
                drawRoundRect(
                    color = inactiveColor,
                    topLeft = Offset(0f, cy - r),
                    size = Size(w, activeHPx),
                    cornerRadius = CornerRadius(r, r)
                )
                if (bufClamped > 0f) {
                    drawRoundRect(
                        color = bufferedColor,
                        topLeft = Offset(0f, cy - r),
                        size = Size(w * bufClamped, activeHPx),
                        cornerRadius = CornerRadius(r, r)
                    )
                }
                if (clamped > 0f) {
                    drawRoundRect(
                        color = activeColor,
                        topLeft = Offset(0f, cy - r),
                        size = Size(w * clamped, activeHPx),
                        cornerRadius = CornerRadius(r, r)
                    )
                }
            } else {
                segments.forEachIndexed { idx, (_, segStart, segEnd) ->
                    val rawLeft = segStart * w
                    val rawRight = segEnd * w
                    val left = rawLeft + if (idx == 0) 0f else gapPx / 2f
                    val right = rawRight - if (idx == segments.lastIndex) 0f else gapPx / 2f
                    val segW = (right - left).coerceAtLeast(2f)
                    val isActiveSeg = clamped >= segStart && (clamped < segEnd || idx == segments.lastIndex)
                    val hPx = if (isActiveSeg) activeHPx else inactiveHPx
                    val r = hPx / 2f

                    drawRoundRect(
                        color = inactiveColor,
                        topLeft = Offset(left, cy - r),
                        size = Size(segW, hPx),
                        cornerRadius = CornerRadius(r, r)
                    )

                    if (bufClamped > segStart) {
                        val bufRight = (bufClamped * w).coerceIn(left, right)
                        if (bufRight > left) {
                            drawRoundRect(
                                color = bufferedColor,
                                topLeft = Offset(left, cy - r),
                                size = Size(bufRight - left, hPx),
                                cornerRadius = CornerRadius(r, r)
                            )
                        }
                    }

                    if (clamped > segStart) {
                        val playRight = (clamped * w).coerceIn(left, right)
                        if (playRight > left) {
                            drawRoundRect(
                                color = activeColor,
                                topLeft = Offset(left, cy - r),
                                size = Size(playRight - left, hPx),
                                cornerRadius = CornerRadius(r, r)
                            )
                        }
                    }
                }
            }

            // Scrubber thumb with crisp subtle halo while dragging
            val thumbX = (clamped * w).coerceIn(thumbRPx, (w - thumbRPx).coerceAtLeast(thumbRPx))
            if (isScrubbing) {
                drawCircle(
                    color = activeColor.copy(alpha = 0.25f),
                    radius = thumbRPx + 5.dp.toPx(),
                    center = Offset(thumbX, cy)
                )
            }
            drawCircle(
                color = activeColor,
                radius = thumbRPx,
                center = Offset(thumbX, cy)
            )
        }
    }
}

@Composable
private fun VideoChaptersSheet(
    chapters: List<VideoChapter>,
    positionMs: Long,
    onSeekToChapter: (Long) -> Unit,
    onDismiss: () -> Unit
) {
    val activeIdx = remember(chapters, positionMs) {
        chapters.indexOfLast { positionMs >= it.startMs }.coerceAtLeast(0)
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xB8000000))
            .clickable(onClick = onDismiss),
        contentAlignment = Alignment.BottomCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 460.dp)
                .clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
                .background(
                    Brush.verticalGradient(listOf(Color(0xFF121215), Color(0xFF09090B)))
                )
                .border(
                    1.dp,
                    Color(0xFF202024),
                    RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
                )
                .clickable(enabled = false, onClick = {})
                .navigationBarsPadding()
                .padding(top = 12.dp, bottom = 14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
                    .width(38.dp)
                    .height(4.dp)
                    .clip(RoundedCornerShape(50))
                    .background(Color(0xFF48484C))
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Chapters (${chapters.size})",
                    style = MaterialTheme.typography.titleMedium.copy(
                        color = Color.White,
                        fontWeight = FontWeight.Bold
                    )
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    IconButton(
                        enabled = activeIdx > 0,
                        onClick = {
                            chapters.getOrNull(activeIdx - 1)?.let { onSeekToChapter(it.startMs) }
                        },
                        modifier = Modifier.size(34.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.SkipPrevious,
                            contentDescription = "Previous chapter",
                            tint = if (activeIdx > 0) Color.White else MonochromeColors.Ash,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    IconButton(
                        enabled = activeIdx < chapters.lastIndex,
                        onClick = {
                            chapters.getOrNull(activeIdx + 1)?.let { onSeekToChapter(it.startMs) }
                        },
                        modifier = Modifier.size(34.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.SkipNext,
                            contentDescription = "Next chapter",
                            tint = if (activeIdx < chapters.lastIndex) Color.White else MonochromeColors.Ash,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    IconButton(onClick = onDismiss, modifier = Modifier.size(34.dp)) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Close chapters",
                            tint = MonochromeColors.Silver,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }

            HorizontalDivider(thickness = 0.6.dp, color = Color(0xFF202024))

            LazyColumn(
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                itemsIndexed(chapters, key = { idx, ch -> "ch_${idx}_${ch.startMs}" }) { idx, ch ->
                    val isCurrent = idx == activeIdx
                    val segLenMs = (ch.endMs - ch.startMs).coerceAtLeast(0L)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(if (isCurrent) Color(0xFF262629) else Color.Transparent)
                            .clickable {
                                onSeekToChapter(ch.startMs)
                                onDismiss()
                            }
                            .padding(horizontal = 12.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (isCurrent) Color(0xFFF5F5F7) else Color(0xFF1A1A1E))
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                        ) {
                            Text(
                                text = Formatters.formatMillis(ch.startMs),
                                style = MaterialTheme.typography.labelSmall.copy(
                                    color = if (isCurrent) Color.Black else Color(0xFFE0E0E4),
                                    fontWeight = FontWeight.SemiBold
                                )
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = ch.title,
                                style = MaterialTheme.typography.bodyMedium.copy(
                                    color = Color.White,
                                    fontWeight = if (isCurrent) FontWeight.SemiBold else FontWeight.Medium
                                ),
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (segLenMs > 0L) {
                                Text(
                                    text = Formatters.formatMillis(segLenMs),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MonochromeColors.Silver
                                )
                            }
                        }
                        if (isCurrent) {
                            Icon(
                                imageVector = Icons.Rounded.Check,
                                contentDescription = "Current chapter",
                                tint = Color(0xFFF5F5F7),
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LandscapeUpNextTray(
    videos: List<VideoItem>,
    onPlayVideo: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var dragSum by remember { mutableFloatStateOf(0f) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(
                Brush.verticalGradient(
                    colors = listOf(Color.Transparent, Color(0xCC060609), Color(0xF0060609))
                )
            )
            .pointerInput(Unit) {
                detectVerticalDragGestures(
                    onDragEnd = {
                        if (dragSum > 70f) onDismiss()
                        dragSum = 0f
                    },
                    onDragCancel = { dragSum = 0f },
                    onVerticalDrag = { _, dragAmount ->
                        dragSum = (dragSum + dragAmount).coerceAtLeast(0f)
                    }
                )
            }
            .padding(top = 18.dp, bottom = 14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Drag handle pill + header
        Box(
            modifier = Modifier
                .align(Alignment.CenterHorizontally)
                .width(42.dp)
                .height(4.dp)
                .clip(RoundedCornerShape(50))
                .background(Color(0x88FFFFFF))
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "More videos",
                style = MaterialTheme.typography.titleMedium.copy(
                    color = MonochromeColors.PureLight,
                    fontWeight = FontWeight.Bold
                )
            )
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(Color(0x44FFFFFF))
                    .clickable(onClick = onDismiss)
                    .padding(horizontal = 10.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.KeyboardArrowDown,
                    contentDescription = "Hide",
                    tint = MonochromeColors.PureLight,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = "Hide",
                    style = MaterialTheme.typography.labelSmall.copy(color = MonochromeColors.PureLight)
                )
            }
        }

        LazyRow(
            contentPadding = PaddingValues(horizontal = 20.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            items(videos.take(20), key = { "land_rec_${it.url}" }) { video ->
                Column(
                    modifier = Modifier
                        .width(196.dp)
                        .clickable { onPlayVideo(video.url) }
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(16f / 9f)
                            .clip(RoundedCornerShape(10.dp))
                            .background(MonochromeColors.Graphite)
                    ) {
                        AsyncImage(
                            model = video.thumbnailUrl,
                            contentDescription = video.title,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                        val badge = if (video.isLive) "LIVE" else Formatters.formatDuration(video.durationSeconds)
                        if (badge.isNotBlank()) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.BottomEnd)
                                    .padding(6.dp)
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(if (video.isLive) MonochromeColors.LiveAccent else Color(0xCC000000))
                                    .padding(horizontal = 5.dp, vertical = 1.dp)
                            ) {
                                Text(
                                    text = badge,
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        color = Color.White,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                )
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = video.title,
                        style = MaterialTheme.typography.labelMedium.copy(
                            color = MonochromeColors.PureLight,
                            fontWeight = FontWeight.SemiBold
                        ),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = video.channelName,
                        style = MaterialTheme.typography.labelSmall,
                        color = MonochromeColors.Silver,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun VideoDetailsBody(
    state: PlayerUiState,
    isSubscribed: Boolean,
    isLiked: Boolean,
    isYouTubeConnected: Boolean,
    liveChatState: LiveChatUiState,
    commentsState: CommentsUiState,
    expandDescription: Boolean,
    onToggleDescription: () -> Unit,
    onOpenUnifiedMenu: () -> Unit,
    onOpenDownload: () -> Unit,
    onSaveCurrentToPlaylist: (() -> Unit)?,
    onToggleLike: (String) -> Unit,
    onToggleLiveChat: (Boolean) -> Unit,
    onSwitchLiveChatMode: (LiveChatMode) -> Unit,
    onSendLiveChatMessage: (String) -> Unit,
    onToggleComments: (Boolean) -> Unit,
    onPostComment: (String) -> Unit,
    onRequireSignIn: () -> Unit,
    onToggleSubscribe: (String, String, String, Long) -> Unit,
    onOpenChannel: (String) -> Unit,
    onPlayRelated: (String) -> Unit,
    onSaveRelatedToPlaylist: ((VideoItem) -> Unit)? = null,
    onMoreRelatedClick: ((VideoItem) -> Unit)? = null,
    onShareCurrentVideo: (() -> Unit)? = null,
    onOpenChapters: () -> Unit = {},
    onSeekTo: (Long) -> Unit = {},
    onToast: ((String) -> Unit)? = null
) {
    val context = LocalContext.current
    val activeVideo = state.activeVideo
    val offline = state.offlineDownload
    val activeVideoCode = remember(activeVideo?.url, offline?.videoUrl) {
        val url = activeVideo?.url ?: offline?.videoUrl.orEmpty()
        VideoCode.fromVideoUrl(url)
    }
    val cleanedDescription = remember(activeVideo?.description) {
        TextCleaner.cleanDescription(activeVideo?.description.orEmpty())
    }

    LazyColumn(
        contentPadding = PaddingValues(vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (!state.guardianStatus.isNullOrBlank()) {
            item(key = "guardian_status_banner") {
                Row(
                    modifier = Modifier
                        .padding(horizontal = 16.dp)
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(MonochromeColors.GlassFillLow)
                        .border(0.8.dp, MonochromeColors.SpecularBright, RoundedCornerShape(14.dp))
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CircularProgressIndicator(
                        color = MonochromeColors.PureLight,
                        modifier = Modifier.size(13.dp),
                        strokeWidth = 1.6.dp
                    )
                    Text(
                        text = state.guardianStatus,
                        style = MaterialTheme.typography.labelSmall.copy(
                            color = MonochromeColors.PureLight,
                            fontWeight = FontWeight.Medium
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        item(key = "title_block") {
            Column(modifier = Modifier.padding(horizontal = 16.dp)) {
                Text(
                    text = state.displayTitle,
                    style = MaterialTheme.typography.headlineSmall
                )
                Spacer(modifier = Modifier.height(6.dp))
                val meta = if (activeVideo != null) {
                    buildList {
                        if (activeVideo.viewCount > 0L) {
                            add(Formatters.formatCompactCount(activeVideo.viewCount, "views"))
                        }
                        if (activeVideo.uploadDate.isNotBlank()) add(activeVideo.uploadDate)
                        if (activeVideo.likeCount > 0L) {
                            add(Formatters.formatCompactCount(activeVideo.likeCount, "likes"))
                        }
                    }.joinToString(" • ")
                } else if (offline != null) {
                    "Playing Offline • ${offline.qualityLabel} • ${Formatters.formatBytes(offline.totalBytes)}"
                } else ""

                if (meta.isNotBlank()) {
                    Text(text = meta, style = MaterialTheme.typography.bodyMedium)
                }
                if (!activeVideoCode.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(Color(0xFF141418))
                            .border(0.8.dp, Color(0xFF2A2A30), RoundedCornerShape(50))
                            .clickable {
                                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                cm?.setPrimaryClip(ClipData.newPlainText("PixcleTube Video Code", activeVideoCode))
                                onToast?.invoke("Copied $activeVideoCode")
                            }
                            .padding(horizontal = 10.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Tag,
                            contentDescription = null,
                            tint = MonochromeColors.Silver,
                            modifier = Modifier.size(13.dp)
                        )
                        Text(
                            text = activeVideoCode.removePrefix("#"),
                            style = MaterialTheme.typography.labelSmall.copy(
                                color = MonochromeColors.PureLight,
                                fontWeight = FontWeight.SemiBold,
                                letterSpacing = 0.6.sp
                            )
                        )
                        Icon(
                            imageVector = Icons.Rounded.ContentCopy,
                            contentDescription = "Copy video code",
                            tint = MonochromeColors.Silver,
                            modifier = Modifier.size(12.dp)
                        )
                    }
                }
            }
        }

        if (activeVideo != null) {
            // Concept Channel + Rounded #242424 Action Panel + Bell + Wide Red Subscribe Button
            item(key = "channel_row") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onOpenChannel(activeVideo.channelUrl) }
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(MonochromeColors.Graphite),
                        contentAlignment = Alignment.Center
                    ) {
                        if (activeVideo.channelAvatarUrl.isNotBlank()) {
                            AsyncImage(
                                model = activeVideo.channelAvatarUrl,
                                contentDescription = activeVideo.channelName,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.Person,
                                contentDescription = null,
                                tint = MonochromeColors.Silver
                            )
                        }
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Text(
                                text = activeVideo.channelName,
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            VerifiedBadge(size = 13.dp)
                        }
                        if (activeVideo.subscriberCount >= 0L) {
                            Text(
                                text = Formatters.formatCompactCount(activeVideo.subscriberCount, "subscribers"),
                                style = MaterialTheme.typography.labelSmall,
                                color = MonochromeColors.Silver
                            )
                        }
                    }
                    IconButton(onClick = onToggleDescription, modifier = Modifier.size(34.dp)) {
                        Icon(
                            imageVector = if (expandDescription) Icons.Rounded.KeyboardArrowUp else Icons.Rounded.KeyboardArrowDown,
                            contentDescription = "Description",
                            tint = MonochromeColors.Silver
                        )
                    }
                }
            }

            // Rounded #242424 Action Panel + Bell + Wide Red Subscribe Pill
            item(key = "unified_control_button") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                        .background(MonochromeColors.Graphite, RoundedCornerShape(20.dp))
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    val displayedLikes = if (isLiked) activeVideo.likeCount.coerceAtLeast(0L) + 1L else activeVideo.likeCount
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        ConceptPlayerAction(
                            icon = Icons.Rounded.ThumbUp,
                            label = if (displayedLikes > 0L) Formatters.formatCompactCount(displayedLikes, "").trim() else "Like",
                            highlighted = isLiked,
                            onClick = { onToggleLike(activeVideo.url) }
                        )
                        if (activeVideo.isLive || liveChatState.isAvailable) {
                            ConceptPlayerAction(
                                icon = Icons.Rounded.ChatBubbleOutline,
                                label = if (liveChatState.messages.isNotEmpty()) "${liveChatState.messages.size}" else "Chat",
                                highlighted = liveChatState.isExpanded,
                                onClick = { onToggleLiveChat(!liveChatState.isExpanded) }
                            )
                        } else {
                            ConceptPlayerAction(
                                icon = Icons.Rounded.Forum,
                                label = if (commentsState.comments.isNotEmpty()) "${commentsState.comments.size}" else "Comments",
                                highlighted = commentsState.isExpanded,
                                onClick = { onToggleComments(!commentsState.isExpanded) }
                            )
                        }
                        if (!state.isOffline && !activeVideo.isLive) {
                            ConceptPlayerAction(
                                icon = Icons.Rounded.Download,
                                label = "Download",
                                onClick = onOpenDownload
                            )
                        }
                        if (onSaveCurrentToPlaylist != null) {
                            ConceptPlayerAction(
                                icon = Icons.Rounded.PlaylistAdd,
                                label = "Save",
                                onClick = onSaveCurrentToPlaylist
                            )
                        }
                        if (onShareCurrentVideo != null) {
                            ConceptPlayerAction(
                                icon = Icons.Outlined.Share,
                                label = "Share",
                                onClick = onShareCurrentVideo
                            )
                        }
                        ConceptPlayerAction(
                            icon = Icons.Rounded.Tune,
                            label = state.selectedQuality?.qualityLabel ?: "Auto",
                            onClick = onOpenUnifiedMenu
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(MonochromeColors.Smoke)
                                .clickable {
                                    onToggleSubscribe(
                                        activeVideo.channelUrl,
                                        activeVideo.channelName,
                                        activeVideo.channelAvatarUrl,
                                        activeVideo.subscriberCount
                                    )
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Notifications,
                                contentDescription = "Alerts",
                                tint = MonochromeColors.PureLight,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        SubscribeRedButton(
                            isSubscribed = isSubscribed,
                            onClick = {
                                onToggleSubscribe(
                                    activeVideo.channelUrl,
                                    activeVideo.channelName,
                                    activeVideo.channelAvatarUrl,
                                    activeVideo.subscriberCount
                                )
                            },
                            height = 42.dp,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            if (liveChatState.isExpanded) {
                item(key = "live_chat_card") {
                    LiveChatPanel(
                        state = liveChatState,
                        isYouTubeConnected = isYouTubeConnected,
                        onCollapse = { onToggleLiveChat(false) },
                        onSwitchMode = onSwitchLiveChatMode,
                        onSend = onSendLiveChatMessage,
                        onRequireSignIn = onRequireSignIn
                    )
                }
            }

            if (commentsState.isExpanded && !activeVideo.isLive) {
                item(key = "comments_card") {
                    VideoCommentsPanel(
                        state = commentsState,
                        isYouTubeConnected = isYouTubeConnected,
                        onCollapse = { onToggleComments(false) },
                        onPost = onPostComment,
                        onRequireSignIn = onRequireSignIn
                    )
                }
            }

            if (cleanedDescription.isNotBlank()) {
                item(key = "description") {
                    Box(modifier = Modifier.padding(horizontal = 16.dp)) {
                        FrostedGlassCard(
                            shape = RoundedCornerShape(18.dp),
                            onClick = onToggleDescription
                        ) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                Text(
                                    text = if (expandDescription) "Description (tap to collapse)" else "Description",
                                    style = MaterialTheme.typography.labelMedium
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = cleanedDescription,
                                    style = MaterialTheme.typography.bodyMedium,
                                    maxLines = if (expandDescription) Int.MAX_VALUE else 3,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }

            if (activeVideo.chapters.isNotEmpty() && !activeVideo.isLive) {
                item(key = "chapters_preview_row") {
                    val currentChapterIdx = activeVideo.chapters
                        .indexOfLast { state.positionMs >= it.startMs }
                        .coerceAtLeast(0)
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(onClick = onOpenChapters),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Chapters (${activeVideo.chapters.size})",
                                style = MaterialTheme.typography.titleSmall.copy(
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold
                                )
                            )
                            Text(
                                text = "View all",
                                style = MaterialTheme.typography.labelMedium.copy(color = MonochromeColors.Silver)
                            )
                        }
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            itemsIndexed(
                                activeVideo.chapters,
                                key = { idx, ch -> "player_chip_${idx}_${ch.startMs}" }
                            ) { idx, ch ->
                                val isCur = idx == currentChapterIdx
                                Row(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(if (isCur) Color(0xFFF5F5F7) else Color(0xFF212124))
                                        .clickable { onSeekTo(ch.startMs) }
                                        .padding(horizontal = 11.dp, vertical = 7.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = Formatters.formatMillis(ch.startMs),
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            color = if (isCur) Color.Black else MonochromeColors.Silver,
                                            fontWeight = FontWeight.Bold
                                        )
                                    )
                                    Text(
                                        text = ch.title,
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            color = if (isCur) Color.Black else Color.White,
                                            fontWeight = FontWeight.Medium
                                        ),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.widthIn(max = 140.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (activeVideo.relatedVideos.isNotEmpty()) {
                item(key = "related_header") {
                    Text(
                        text = "Up Next",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 4.dp)
                    )
                }

                items(activeVideo.relatedVideos, key = { it.url }) { related ->
                    VideoFeedCard(
                        video = related,
                        showQuickActions = false,
                        onClick = { onPlayRelated(related.url) },
                        onChannelClick = { onOpenChannel(related.channelUrl) },
                        onSaveToPlaylist = onSaveRelatedToPlaylist?.let { cb -> { cb(related) } },
                        onMoreClick = onMoreRelatedClick?.let { cb -> { cb(related) } }
                    )
                }
            }
        }
    }
}

@Composable
private fun ConceptPlayerAction(
    icon: ImageVector,
    label: String,
    highlighted: Boolean = false,
    onClick: () -> Unit
) {
    val tint = if (highlighted) MonochromeColors.LiveAccent else MonochromeColors.PureLight
    Column(
        modifier = Modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = tint,
            modifier = Modifier.size(21.dp)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(
                color = if (highlighted) MonochromeColors.LiveAccent else MonochromeColors.Silver,
                fontWeight = if (highlighted) FontWeight.Bold else FontWeight.Medium
            ),
            maxLines = 1
        )
    }
}

@Composable
private fun UnifiedPlayerMenuDialog(
    state: PlayerUiState,
    isFillScreenMode: Boolean,
    zoomScale: Float,
    ambientModeEnabled: Boolean,
    onToggleScreenMode: () -> Unit,
    onResetZoom: () -> Unit,
    onSetPlaybackSpeed: (Float) -> Unit,
    onToggleAudioOnly: () -> Unit,
    onToggleAmbientMode: () -> Unit,
    onOpenCast: () -> Unit,
    onEnterPip: () -> Unit,
    onToggleFullscreen: () -> Unit,
    onSaveToPlaylist: (() -> Unit)?,
    onSelectQuality: (VideoStreamOption) -> Unit,
    onSelectAutoQuality: () -> Unit,
    onSelectAudioTrack: (AudioStreamOption) -> Unit,
    onDismiss: () -> Unit
) {
    val activeVideo = state.activeVideo
    var speedDraft by remember(state.playbackSpeed) { mutableFloatStateOf(state.playbackSpeed) }
    var selectedCategory by remember { mutableStateOf(PlayerMenuCategory.SPEED) }

    Dialog(onDismissRequest = onDismiss) {
        FrostedGlassCard(
            shape = RoundedCornerShape(26.dp),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 560.dp)
                .background(Color(0xF00B0B0E), RoundedCornerShape(26.dp))
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Player Controls",
                        style = MaterialTheme.typography.headlineSmall
                    )
                    IconButton(onClick = onDismiss, modifier = Modifier.size(32.dp)) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Close",
                            tint = MonochromeColors.Silver
                        )
                    }
                }

                // Category Selector Pills: Speed | Quality | Audio | Tools
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    PlayerMenuCategory.entries.forEach { category ->
                        val icon = when (category) {
                            PlayerMenuCategory.SPEED -> Icons.Rounded.Speed
                            PlayerMenuCategory.QUALITY -> Icons.Rounded.Videocam
                            PlayerMenuCategory.AUDIO -> Icons.Rounded.Headphones
                            PlayerMenuCategory.TOOLS -> Icons.Rounded.Tune
                        }
                        MonochromeGlassPill(
                            label = category.label,
                            icon = icon,
                            selected = selectedCategory == category,
                            onClick = { selectedCategory = category }
                        )
                    }
                }

                HorizontalDivider(thickness = 0.8.dp, color = MonochromeColors.SpecularDim)

                when (selectedCategory) {
                    PlayerMenuCategory.SPEED -> {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(18.dp))
                                .background(MonochromeColors.GlassFillLow)
                                .border(1.dp, MonochromeColors.SpecularMid, RoundedCornerShape(18.dp))
                                .padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Playback Speed",
                                    style = MaterialTheme.typography.titleMedium
                                )
                                Text(
                                    text = formatSpeedLabel(speedDraft),
                                    style = MaterialTheme.typography.titleMedium.copy(
                                        fontWeight = FontWeight.Bold,
                                        color = MonochromeColors.PureLight
                                    )
                                )
                            }

                            Slider(
                                value = speedDraft,
                                onValueChange = { raw ->
                                    val snapped = ((raw * 10f).roundToInt() / 10f).coerceIn(0.1f, 10.0f)
                                    speedDraft = snapped
                                    onSetPlaybackSpeed(snapped)
                                },
                                valueRange = 0.1f..10.0f,
                                colors = SliderDefaults.colors(
                                    thumbColor = MonochromeColors.PureLight,
                                    activeTrackColor = MonochromeColors.PureLight,
                                    inactiveTrackColor = MonochromeColors.GlassFillMid
                                )
                            )

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("0.1x", style = MaterialTheme.typography.labelSmall)
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    MonochromeGlassPill(
                                        label = "-0.1",
                                        icon = Icons.Rounded.Remove,
                                        onClick = {
                                            val next = (speedDraft - 0.1f).coerceIn(0.1f, 10.0f)
                                            speedDraft = next
                                            onSetPlaybackSpeed(next)
                                        }
                                    )
                                    MonochromeGlassPill(
                                        label = "1x",
                                        selected = abs(speedDraft - 1.0f) < 0.05f,
                                        onClick = {
                                            speedDraft = 1.0f
                                            onSetPlaybackSpeed(1.0f)
                                        }
                                    )
                                    MonochromeGlassPill(
                                        label = "+0.1",
                                        icon = Icons.Rounded.Add,
                                        onClick = {
                                            val next = (speedDraft + 0.1f).coerceIn(0.1f, 10.0f)
                                            speedDraft = next
                                            onSetPlaybackSpeed(next)
                                        }
                                    )
                                }
                                Text("10x", style = MaterialTheme.typography.labelSmall)
                            }
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            listOf(0.5f, 1.0f, 1.5f, 2.0f, 3.0f, 5.0f, 10.0f).forEach { preset ->
                                MonochromeGlassPill(
                                    label = formatSpeedLabel(preset),
                                    selected = abs(speedDraft - preset) < 0.05f,
                                    onClick = {
                                        speedDraft = preset
                                        onSetPlaybackSpeed(preset)
                                    }
                                )
                            }
                        }
                    }

                    PlayerMenuCategory.QUALITY -> {
                        Text(
                            text = "Video Resolution",
                            style = MaterialTheme.typography.titleMedium
                        )
                        if (activeVideo == null || state.isOffline || activeVideo.videoStreams.isEmpty()) {
                            Text(
                                text = "Quality switching is only available while streaming online.",
                                style = MaterialTheme.typography.bodyMedium
                            )
                        } else {
                            QualityOptionRow(
                                title = "Auto (Recommended)",
                                subtitle = "Adapts to network speed • Now ${state.selectedQuality?.qualityLabel ?: "Best"}",
                                isSelected = !state.isAudioOnly && state.isAutoQuality,
                                onClick = onSelectAutoQuality
                            )
                            activeVideo.videoStreams.forEach { option ->
                                val sub = buildString {
                                    append(option.formatName)
                                    if (option.isHdr) {
                                        append(" • HDR10/HLG Original")
                                    } else {
                                        append(" • ")
                                        append(if (option.isVideoOnly) "Adaptive HD" else "Progressive")
                                    }
                                }
                                QualityOptionRow(
                                    title = option.qualityLabel,
                                    subtitle = sub,
                                    isSelected = !state.isAudioOnly && !state.isAutoQuality && option.id == state.selectedQuality?.id,
                                    onClick = { onSelectQuality(option) }
                                )
                            }
                        }
                    }

                    PlayerMenuCategory.AUDIO -> {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Audio Mode & Tracks",
                                style = MaterialTheme.typography.titleMedium
                            )
                            MonochromeGlassPill(
                                label = if (state.isAudioOnly) "Audio Only On" else "Audio Only",
                                icon = Icons.Rounded.Headphones,
                                selected = state.isAudioOnly,
                                onClick = onToggleAudioOnly
                            )
                        }
                        if (activeVideo == null || state.isOffline || activeVideo.audioStreams.isEmpty()) {
                            Text(
                                text = "Audio track selection is unavailable for offline files.",
                                style = MaterialTheme.typography.bodyMedium
                            )
                        } else {
                            activeVideo.audioStreams.forEach { track ->
                                QualityOptionRow(
                                    title = track.shortLabel,
                                    subtitle = track.displayLabel,
                                    isSelected = track.id == state.selectedAudio?.id,
                                    onClick = { onSelectAudioTrack(track) }
                                )
                            }
                        }
                    }

                    PlayerMenuCategory.TOOLS -> {
                        Text(
                            text = "Screen, Ambient & Cast",
                            style = MaterialTheme.typography.titleMedium
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            MonochromeGlassPill(
                                label = if (ambientModeEnabled) "Ambient On" else "Ambient Off",
                                icon = Icons.Rounded.BlurOn,
                                selected = ambientModeEnabled,
                                onClick = onToggleAmbientMode
                            )
                            MonochromeGlassPill(
                                label = "Cast Video",
                                icon = Icons.Rounded.Cast,
                                onClick = onOpenCast
                            )
                            MonochromeGlassPill(
                                label = if (isFillScreenMode) "Original Ratio" else "Fill Screen",
                                icon = Icons.Rounded.AspectRatio,
                                selected = isFillScreenMode,
                                onClick = onToggleScreenMode
                            )
                            if (zoomScale > 1.05f) {
                                MonochromeGlassPill(
                                    label = String.format(Locale.US, "Reset %.1fx", zoomScale),
                                    icon = Icons.Rounded.ZoomIn,
                                    onClick = onResetZoom
                                )
                            }
                            MonochromeGlassPill(
                                label = if (state.isFullscreen) "Exit Fullscreen" else "Fullscreen",
                                icon = if (state.isFullscreen) Icons.Rounded.FullscreenExit else Icons.Rounded.Fullscreen,
                                onClick = onToggleFullscreen
                            )
                            if (!state.isAudioOnly) {
                                MonochromeGlassPill(
                                    label = "PiP",
                                    icon = Icons.Rounded.PictureInPictureAlt,
                                    onClick = onEnterPip
                                )
                            }
                        }
                        if (onSaveToPlaylist != null) {
                            Row(modifier = Modifier.fillMaxWidth()) {
                                MonochromeGlassPill(
                                    label = "Save to Playlist",
                                    icon = Icons.Rounded.PlaylistAdd,
                                    onClick = onSaveToPlaylist
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CastDeviceDialog(
    state: PlayerUiState,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val activeVideo = state.activeVideo
    val videoStreamUrl = state.selectedQuality?.url ?: activeVideo?.hlsUrl

    Dialog(onDismissRequest = onDismiss) {
        FrostedGlassCard(
            shape = RoundedCornerShape(24.dp),
            modifier = Modifier
                .fillMaxWidth()
                .background(Color(0xF00B0B0E), RoundedCornerShape(24.dp))
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Cast,
                            contentDescription = null,
                            tint = MonochromeColors.PureLight
                        )
                        Text("Cast to Device", style = MaterialTheme.typography.headlineSmall)
                    }
                    IconButton(onClick = onDismiss, modifier = Modifier.size(30.dp)) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Close",
                            tint = MonochromeColors.Silver
                        )
                    }
                }

                Text(
                    text = state.displayTitle.ifBlank { "Active Video" },
                    style = MaterialTheme.typography.bodySmall,
                    color = MonochromeColors.Silver,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )

                HorizontalDivider(thickness = 0.8.dp, color = MonochromeColors.SpecularDim)

                QualityOptionRow(
                    title = "Wireless Cast / Smart TV Screen",
                    subtitle = "Open system Cast settings to mirror or connect to a TV",
                    isSelected = false,
                    onClick = {
                        onDismiss()
                        runCatching {
                            context.startActivity(
                                Intent(Settings.ACTION_CAST_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            )
                        }.onFailure {
                            runCatching {
                                context.startActivity(
                                    Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                )
                            }
                        }
                    }
                )

                if (!videoStreamUrl.isNullOrBlank()) {
                    QualityOptionRow(
                        title = "Cast Stream to Receiver App",
                        subtitle = "Send direct media stream to VLC, Web Video Caster, DLNA or TV player",
                        isSelected = false,
                        onClick = {
                            onDismiss()
                            val intent = Intent(Intent.ACTION_VIEW).apply {
                                setDataAndType(Uri.parse(videoStreamUrl), "video/*")
                                putExtra("title", state.displayTitle)
                                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            }
                            runCatching {
                                context.startActivity(
                                    Intent.createChooser(intent, "Cast Stream").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                )
                            }
                        }
                    )
                }

                if (activeVideo != null && activeVideo.url.isNotBlank()) {
                    QualityOptionRow(
                        title = "Send Link to TV / Nearby Device",
                        subtitle = "Share YouTube video URL to Smart TV YouTube or Nearby Share",
                        isSelected = false,
                        onClick = {
                            onDismiss()
                            val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(Intent.EXTRA_SUBJECT, activeVideo.title)
                                putExtra(Intent.EXTRA_TEXT, activeVideo.url)
                            }
                            runCatching {
                                context.startActivity(
                                    Intent.createChooser(sendIntent, "Cast or Share Video").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                )
                            }
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun DownloadOptionsDialog(
    state: PlayerUiState,
    onDownloadVideo: (VideoStreamOption, AudioStreamOption?) -> Unit,
    onDownloadAudio: (AudioStreamOption?) -> Unit,
    onDismiss: () -> Unit
) {
    val activeVideo = state.activeVideo ?: return
    val selectedAudio = state.selectedAudio ?: activeVideo.audioStreams.firstOrNull()

    Dialog(onDismissRequest = onDismiss) {
        FrostedGlassCard(
            shape = RoundedCornerShape(26.dp),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 520.dp)
                .background(Color(0xF00B0B0E), RoundedCornerShape(26.dp))
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Download,
                            contentDescription = null,
                            tint = MonochromeColors.PureLight
                        )
                        Text(
                            text = "Download Video",
                            style = MaterialTheme.typography.headlineSmall
                        )
                    }
                    IconButton(onClick = onDismiss, modifier = Modifier.size(32.dp)) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Close",
                            tint = MonochromeColors.Silver
                        )
                    }
                }
                Text(
                    text = activeVideo.title,
                    style = MaterialTheme.typography.bodySmall,
                    color = MonochromeColors.Silver,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                HorizontalDivider(thickness = 0.8.dp, color = MonochromeColors.SpecularDim)

                if (selectedAudio != null) {
                    QualityOptionRow(
                        title = "Audio Only (${selectedAudio.shortLabel})",
                        subtitle = selectedAudio.displayLabel,
                        isSelected = false,
                        onClick = { onDownloadAudio(selectedAudio) }
                    )
                }
                activeVideo.videoStreams.take(7).forEach { option ->
                    QualityOptionRow(
                        title = "Video ${option.qualityLabel}",
                        subtitle = "${option.formatName} • ${if (option.isVideoOnly) "Video + Audio" else "Single file"}",
                        isSelected = false,
                        onClick = { onDownloadVideo(option, selectedAudio) }
                    )
                }
            }
        }
    }
}

@Composable
private fun MiniPlayingBars() {
    val transition = rememberInfiniteTransition(label = "miniEq")
    val bar1 by transition.animateFloat(
        initialValue = 0.35f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(tween(420), RepeatMode.Reverse),
        label = "eq1"
    )
    val bar2 by transition.animateFloat(
        initialValue = 1.0f,
        targetValue = 0.30f,
        animationSpec = infiniteRepeatable(tween(520), RepeatMode.Reverse),
        label = "eq2"
    )
    val bar3 by transition.animateFloat(
        initialValue = 0.45f,
        targetValue = 0.92f,
        animationSpec = infiniteRepeatable(tween(380), RepeatMode.Reverse),
        label = "eq3"
    )
    Row(
        modifier = Modifier.height(10.dp),
        horizontalArrangement = Arrangement.spacedBy(1.5.dp),
        verticalAlignment = Alignment.Bottom
    ) {
        listOf(bar1, bar2, bar3).forEach { frac ->
            Box(
                modifier = Modifier
                    .width(2.dp)
                    .fillMaxHeight(frac)
                    .clip(RoundedCornerShape(1.dp))
                    .background(MonochromeColors.PureLight)
            )
        }
    }
}

@Composable
private fun LiveChatPanel(
    state: LiveChatUiState,
    isYouTubeConnected: Boolean,
    onCollapse: () -> Unit,
    onSwitchMode: (LiveChatMode) -> Unit,
    onSend: (String) -> Unit,
    onRequireSignIn: () -> Unit
) {
    var draft by remember { mutableStateOf("") }
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    var lastSeenCount by remember(state.videoUrl, state.selectedMode) { mutableIntStateOf(0) }
    var unreadCount by remember(state.videoUrl, state.selectedMode) { mutableIntStateOf(0) }

    val isAtBottom by remember {
        derivedStateOf {
            val total = listState.layoutInfo.totalItemsCount
            if (total == 0) true
            else {
                val lastVisible = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
                lastVisible >= total - 2
            }
        }
    }

    LaunchedEffect(isAtBottom) {
        if (isAtBottom && unreadCount > 0) {
            unreadCount = 0
        }
    }

    LaunchedEffect(state.messages.size) {
        val size = state.messages.size
        if (size == 0) {
            lastSeenCount = 0
            unreadCount = 0
            return@LaunchedEffect
        }
        val delta = (size - lastSeenCount).coerceAtLeast(0)
        if (lastSeenCount == 0 || isAtBottom) {
            listState.scrollToItem(size - 1)
            unreadCount = 0
        } else if (delta > 0) {
            unreadCount += delta
        }
        lastSeenCount = size
    }

    val pulseTransition = rememberInfiniteTransition(label = "liveDot")
    val liveDotAlpha by pulseTransition.animateFloat(
        initialValue = 0.35f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(tween(750), RepeatMode.Reverse),
        label = "liveDotAlpha"
    )

    Box(modifier = Modifier.padding(horizontal = 16.dp)) {
        FrostedGlassCard(shape = RoundedCornerShape(22.dp)) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (!state.isReplay) {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(MonochromeColors.LiveAccent.copy(alpha = liveDotAlpha))
                            )
                        }
                        Text(
                            text = if (state.isReplay) "Chat Replay" else "Live Chat",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                        )
                        if (state.messages.isNotEmpty()) {
                            Text(
                                text = "${state.messages.size}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MonochromeColors.Silver,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(50))
                                    .background(MonochromeColors.GlassFillLow)
                                    .padding(horizontal = 7.dp, vertical = 2.dp)
                            )
                        }
                    }
                    IconButton(onClick = onCollapse, modifier = Modifier.size(30.dp)) {
                        Icon(
                            imageVector = Icons.Rounded.KeyboardArrowUp,
                            contentDescription = "Collapse chat",
                            tint = MonochromeColors.Silver
                        )
                    }
                }

                if (!state.isReplay) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        LiveChatMode.entries.forEach { mode ->
                            MonochromeGlassPill(
                                label = mode.label,
                                selected = state.selectedMode == mode,
                                onClick = { onSwitchMode(mode) }
                            )
                        }
                    }
                }

                HorizontalDivider(thickness = 0.6.dp, color = MonochromeColors.SpecularDim)

                when {
                    state.isLoading && state.messages.isEmpty() -> {
                        Row(
                            modifier = Modifier.padding(vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            CircularProgressIndicator(
                                color = MonochromeColors.PureLight,
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp
                            )
                            Text("Connecting to live chat...", style = MaterialTheme.typography.bodySmall)
                        }
                    }

                    state.messages.isEmpty() -> {
                        Text(
                            text = state.statusMessage ?: "Waiting for live chat messages...",
                            style = MaterialTheme.typography.bodySmall,
                            color = MonochromeColors.Silver,
                            modifier = Modifier.padding(vertical = 10.dp)
                        )
                    }

                    else -> {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 120.dp, max = 300.dp)
                        ) {
                            LazyColumn(
                                state = listState,
                                modifier = Modifier.fillMaxWidth(),
                                verticalArrangement = Arrangement.spacedBy(7.dp),
                                contentPadding = PaddingValues(bottom = 8.dp)
                            ) {
                                items(state.messages, key = { it.id }) { msg ->
                                    LiveChatMessageRow(msg)
                                }
                            }

                            androidx.compose.animation.AnimatedVisibility(
                                visible = unreadCount > 0 && !isAtBottom,
                                enter = fadeIn(),
                                exit = fadeOut(),
                                modifier = Modifier
                                    .align(Alignment.BottomCenter)
                                    .padding(bottom = 6.dp)
                            ) {
                                Row(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(50))
                                        .background(MonochromeColors.PureLight)
                                        .clickable {
                                            scope.launch {
                                                if (state.messages.isNotEmpty()) {
                                                    listState.animateScrollToItem(state.messages.lastIndex)
                                                }
                                                unreadCount = 0
                                            }
                                        }
                                        .padding(horizontal = 12.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.KeyboardArrowDown,
                                        contentDescription = null,
                                        tint = Color.Black,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        text = if (unreadCount == 1) "1 new message" else "$unreadCount new messages",
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            color = Color.Black,
                                            fontWeight = FontWeight.Bold
                                        )
                                    )
                                }
                            }
                        }
                    }
                }

                if (!state.statusMessage.isNullOrBlank() && state.messages.isNotEmpty()) {
                    Text(
                        text = state.statusMessage,
                        style = MaterialTheme.typography.labelSmall,
                        color = MonochromeColors.Silver
                    )
                }

                // Live Chat Message Composer (Re-enabled per user request)
                if (!state.isReplay) {
                    if (isYouTubeConnected) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(24.dp))
                                .background(MonochromeColors.Obsidian)
                                .border(1.dp, MonochromeColors.BorderHairline, RoundedCornerShape(24.dp))
                                .padding(start = 14.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                                if (draft.isEmpty()) {
                                    Text(
                                        text = "Chat live on YouTube...",
                                        style = MaterialTheme.typography.bodyMedium.copy(color = MonochromeColors.Ash)
                                    )
                                }
                                BasicTextField(
                                    value = draft,
                                    onValueChange = { draft = it },
                                    singleLine = true,
                                    textStyle = MaterialTheme.typography.bodyMedium.copy(color = MonochromeColors.PureLight),
                                    cursorBrush = SolidColor(MonochromeColors.LiveAccent),
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                            IconButton(
                                onClick = {
                                    val msg = draft.trim()
                                    if (msg.isNotEmpty() && !state.isSending) {
                                        draft = ""
                                        onSend(msg)
                                    }
                                },
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .background(MonochromeColors.LiveAccent)
                            ) {
                                if (state.isSending) {
                                    CircularProgressIndicator(
                                        color = Color.White,
                                        strokeWidth = 2.dp,
                                        modifier = Modifier.size(16.dp)
                                    )
                                } else {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.Send,
                                        contentDescription = "Send message",
                                        tint = Color.White,
                                        modifier = Modifier.size(17.dp)
                                    )
                                }
                            }
                        }
                    } else {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(50))
                                .background(MonochromeColors.LiveAccent)
                                .clickable(onClick = onRequireSignIn)
                                .padding(vertical = 10.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "Sign in with YouTube to chat live",
                                style = MaterialTheme.typography.labelLarge.copy(color = Color.White)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LiveChatMessageRow(msg: LiveChatMessage) {
    if (msg.messageKind == LiveChatMessageKind.SYSTEM) {
        Text(
            text = msg.messageText,
            style = MaterialTheme.typography.labelSmall,
            color = MonochromeColors.Ash,
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(MonochromeColors.GlassFillLow.copy(alpha = 0.45f))
                .padding(horizontal = 10.dp, vertical = 6.dp)
        )
        return
    }

    val isHighlighted = msg.messageKind != LiveChatMessageKind.CHAT
    val rowBg = when (msg.messageKind) {
        LiveChatMessageKind.SUPER_CHAT, LiveChatMessageKind.SUPER_STICKER -> Color(0x28FFFFFF)
        LiveChatMessageKind.MEMBERSHIP, LiveChatMessageKind.GIFT -> Color(0x18FFFFFF)
        else -> Color.Transparent
    }
    val rowBorder = when (msg.messageKind) {
        LiveChatMessageKind.SUPER_CHAT, LiveChatMessageKind.SUPER_STICKER -> MonochromeColors.SpecularBright
        LiveChatMessageKind.MEMBERSHIP, LiveChatMessageKind.GIFT -> MonochromeColors.SpecularMid
        else -> Color.Transparent
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(
                if (isHighlighted) {
                    Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .background(rowBg)
                        .border(0.9.dp, rowBorder, RoundedCornerShape(12.dp))
                        .padding(horizontal = 10.dp, vertical = 8.dp)
                } else {
                    Modifier.padding(horizontal = 2.dp, vertical = 2.dp)
                }
            ),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(
            modifier = Modifier
                .size(24.dp)
                .clip(CircleShape)
                .background(MonochromeColors.Smoke),
            contentAlignment = Alignment.Center
        ) {
            if (msg.authorAvatarUrl.isNotBlank()) {
                AsyncImage(
                    model = msg.authorAvatarUrl,
                    contentDescription = msg.authorName,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Icon(
                    imageVector = Icons.Rounded.Person,
                    contentDescription = null,
                    tint = MonochromeColors.Silver,
                    modifier = Modifier.size(14.dp)
                )
            }
        }
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Text(
                    text = msg.authorName,
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontWeight = if (msg.isAuthorOwner || msg.isAuthorModerator || isHighlighted) {
                            FontWeight.Bold
                        } else {
                            FontWeight.SemiBold
                        },
                        color = if (msg.isAuthorOwner || isHighlighted) MonochromeColors.PureLight else MonochromeColors.Silver
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (msg.isAuthorOwner) {
                    ChatBadgePill("OWNER", inverted = true)
                } else if (msg.isAuthorModerator) {
                    ChatBadgePill("MOD")
                } else if (msg.isAuthorMember) {
                    ChatBadgePill("MEMBER")
                }
                if (msg.isAuthorVerified) {
                    Icon(
                        imageVector = Icons.Rounded.Verified,
                        contentDescription = "Verified",
                        tint = MonochromeColors.PureLight,
                        modifier = Modifier.size(12.dp)
                    )
                }
                if (msg.amountText.isNotBlank()) {
                    ChatBadgePill(msg.amountText, inverted = msg.messageKind == LiveChatMessageKind.SUPER_CHAT)
                }
                if (msg.timestampText.isNotBlank()) {
                    Text(
                        text = msg.timestampText,
                        style = MaterialTheme.typography.labelSmall,
                        color = MonochromeColors.Ash
                    )
                }
            }
            Text(
                text = msg.messageText,
                style = MaterialTheme.typography.bodySmall.copy(
                    color = MonochromeColors.PureLight,
                    fontWeight = if (isHighlighted) FontWeight.Medium else FontWeight.Normal
                )
            )
        }
    }
}

@Composable
private fun ChatBadgePill(label: String, inverted: Boolean = false) {
    Text(
        text = label,
        style = MaterialTheme.typography.labelSmall.copy(
            color = if (inverted) Color.Black else MonochromeColors.PureLight,
            fontWeight = FontWeight.Bold
        ),
        modifier = Modifier
            .clip(RoundedCornerShape(4.dp))
            .background(if (inverted) MonochromeColors.PureLight else Color(0x33FFFFFF))
            .padding(horizontal = 4.dp, vertical = 1.dp)
    )
}

@Composable
internal fun VideoCommentsPanel(
    state: CommentsUiState,
    isYouTubeConnected: Boolean,
    onCollapse: () -> Unit,
    onPost: (String) -> Unit,
    onRequireSignIn: () -> Unit
) {
    var draft by remember { mutableStateOf("") }

    Box(modifier = Modifier.padding(horizontal = 16.dp)) {
        FrostedGlassCard(shape = RoundedCornerShape(20.dp)) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Forum,
                            contentDescription = null,
                            tint = MonochromeColors.PureLight,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "Comments",
                            style = MaterialTheme.typography.titleMedium
                        )
                    }
                    IconButton(onClick = onCollapse, modifier = Modifier.size(30.dp)) {
                        Icon(
                            imageVector = Icons.Rounded.KeyboardArrowUp,
                            contentDescription = "Collapse comments",
                            tint = MonochromeColors.Silver
                        )
                    }
                }

                if (isYouTubeConnected) {
                    ComposerInputRow(
                        value = draft,
                        placeholder = "Add a comment...",
                        isBusy = state.isPosting,
                        onValueChange = { draft = it },
                        onSend = {
                            val text = draft.trim()
                            if (text.isNotEmpty()) {
                                draft = ""
                                onPost(text)
                            }
                        }
                    )
                } else {
                    MonochromeGlassPill(
                        label = "Sign in with YouTube to comment",
                        icon = Icons.Rounded.Login,
                        onClick = onRequireSignIn
                    )
                }

                if (!state.statusMessage.isNullOrBlank()) {
                    Text(
                        text = state.statusMessage,
                        style = MaterialTheme.typography.labelSmall,
                        color = MonochromeColors.Silver
                    )
                }

                if (state.isLoading && state.comments.isEmpty()) {
                    Row(
                        modifier = Modifier.padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        CircularProgressIndicator(
                            color = MonochromeColors.PureLight,
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp
                        )
                        Text("Loading comments...", style = MaterialTheme.typography.bodySmall)
                    }
                } else if (state.comments.isNotEmpty()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 320.dp)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        state.comments.forEach { comment ->
                            VideoCommentRow(comment)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun VideoCommentRow(comment: VideoCommentItem) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Box(
            modifier = Modifier
                .size(28.dp)
                .clip(CircleShape)
                .background(MonochromeColors.Smoke),
            contentAlignment = Alignment.Center
        ) {
            if (comment.authorAvatarUrl.isNotBlank()) {
                AsyncImage(
                    model = comment.authorAvatarUrl,
                    contentDescription = comment.authorName,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Icon(
                    imageVector = Icons.Rounded.Person,
                    contentDescription = null,
                    tint = MonochromeColors.Silver,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
        Column(modifier = Modifier.weight(1f)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = comment.authorName,
                    style = MaterialTheme.typography.labelMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (comment.publishedText.isNotBlank()) {
                    Text(
                        text = comment.publishedText,
                        style = MaterialTheme.typography.labelSmall,
                        color = MonochromeColors.Silver
                    )
                }
            }
            Text(
                text = comment.text,
                style = MaterialTheme.typography.bodySmall.copy(color = MonochromeColors.PureLight)
            )
        }
    }
}

@Composable
private fun ComposerInputRow(
    value: String,
    placeholder: String,
    isBusy: Boolean,
    onValueChange: (String) -> Unit,
    onSend: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(MonochromeColors.Obsidian)
            .border(1.dp, MonochromeColors.SpecularMid, RoundedCornerShape(14.dp))
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(modifier = Modifier.weight(1f)) {
            if (value.isEmpty()) {
                Text(
                    text = placeholder,
                    style = MaterialTheme.typography.bodySmall.copy(color = MonochromeColors.Ash)
                )
            }
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                textStyle = MaterialTheme.typography.bodySmall.copy(color = MonochromeColors.PureLight),
                cursorBrush = SolidColor(MonochromeColors.PureLight),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        }
        if (isBusy) {
            CircularProgressIndicator(
                color = MonochromeColors.PureLight,
                modifier = Modifier.size(18.dp),
                strokeWidth = 2.dp
            )
        } else {
            IconButton(
                onClick = onSend,
                enabled = value.isNotBlank(),
                modifier = Modifier.size(30.dp)
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.Send,
                    contentDescription = "Send",
                    tint = if (value.isNotBlank()) MonochromeColors.PureLight else MonochromeColors.Ash,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

private suspend fun captureSurfaceSample(
    surfaceView: SurfaceView,
    handler: Handler
): Bitmap? = suspendCancellableCoroutine { cont ->
    val bmp = Bitmap.createBitmap(12, 8, Bitmap.Config.ARGB_8888)
    val requested = runCatching {
        PixelCopy.request(
            surfaceView,
            bmp,
            { result ->
                if (!cont.isActive) {
                    bmp.recycle()
                    return@request
                }
                if (result == PixelCopy.SUCCESS) {
                    cont.resume(bmp)
                } else {
                    bmp.recycle()
                    cont.resume(null)
                }
            },
            handler
        )
    }.isSuccess
    if (!requested) {
        bmp.recycle()
        if (cont.isActive) cont.resume(null)
    }
    cont.invokeOnCancellation {
        // Bitmap lifecycle is owned by the PixelCopy callback above.
    }
}

private fun formatSpeedLabel(speed: Float): String {
    val rounded = (speed * 10f).roundToInt() / 10f
    return if (abs(rounded - rounded.toInt()) < 0.01f) {
        "${rounded.toInt()}x"
    } else {
        String.format(Locale.US, "%.1fx", rounded)
    }
}

@Composable
private fun QualityOptionRow(
    title: String,
    subtitle: String,
    isSelected: Boolean,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(if (isSelected) MonochromeColors.GlassFillHigh else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium.copy(
                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium
                )
            )
            Text(text = subtitle, style = MaterialTheme.typography.labelSmall)
        }
        if (isSelected) {
            Icon(
                imageVector = Icons.Rounded.Check,
                contentDescription = "Selected",
                tint = MonochromeColors.PureLight
            )
        }
    }
}
