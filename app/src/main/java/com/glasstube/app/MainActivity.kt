package com.glasstube.app

import android.Manifest
import android.app.PictureInPictureParams
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.util.Rational
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.PeopleOutline
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.rounded.Subscriptions
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import coil3.compose.AsyncImage
import com.glasstube.app.GlassTubeApplication
import com.glasstube.app.data.account.AccountSession
import com.glasstube.app.data.extractor.VideoItem
import com.glasstube.app.shorts.ShortsScreen
import com.glasstube.app.player.PlaybackService
import com.glasstube.app.tv.PixcleTubeTvRoot
import com.glasstube.app.ui.AppTab
import com.glasstube.app.ui.MainViewModel
import com.glasstube.app.ui.components.VideoOptionsSheet
import com.glasstube.app.ui.screens.AccountSheet
import com.glasstube.app.ui.screens.ChannelSheet
import com.glasstube.app.ui.screens.CreatePlaylistDialog
import com.glasstube.app.ui.screens.ExpandedPlayerScreen
import com.glasstube.app.ui.screens.HomeScreen
import com.glasstube.app.ui.screens.LibraryScreen
import com.glasstube.app.ui.screens.MiniPlayerCapsule
import com.glasstube.app.ui.screens.PlaylistDetailSheet
import com.glasstube.app.ui.screens.SaveToPlaylistDialog
import com.glasstube.app.ui.screens.SearchScreen
import com.glasstube.app.ui.screens.SettingsScreen
import com.glasstube.app.ui.screens.SubscriptionsScreen
import com.glasstube.app.ui.screens.VideoCommentsPanel
import com.glasstube.app.ui.screens.YouTubeSignInSheet
import com.glasstube.app.ui.theme.AmbientMonochromeBackdrop
import com.glasstube.app.ui.theme.GlassTubeTheme
import com.glasstube.app.ui.theme.MonochromeColors
import com.glasstube.app.util.CrashGuard
import com.glasstube.app.util.VideoCode
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    private val viewModel: MainViewModel by viewModels()

    private val notificationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { /* Playback & downloads continue even if notification permission is declined */ }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        )
        super.onCreate(savedInstanceState)
        if (BuildConfig.IS_TV) {
            requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
            WindowCompat.getInsetsController(window, window.decorView).apply {
                systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                hide(WindowInsetsCompat.Type.systemBars())
            }
        }
        requestNotificationPermissionIfNeeded()
        runCatching { viewModel.playerManager.ensureConnected() }
        handleIncomingVideoIntent(intent)

        setContent {
            GlassTubeTheme {
                if (BuildConfig.IS_TV) {
                    PixcleTubeTvRoot(viewModel = viewModel)
                } else {
                    GlassTubeRoot(
                        viewModel = viewModel,
                        onEnterPip = ::triggerPipMode,
                        onFullscreenChanged = ::applyFullscreenState
                    )
                }
            }
        }
    }

    private fun applyFullscreenState(isFullscreen: Boolean) {
        val targetOrientation = if (isFullscreen) {
            ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        } else {
            ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        }
        if (requestedOrientation != targetOrientation) {
            requestedOrientation = targetOrientation
        }
        val controller = WindowCompat.getInsetsController(window, window.decorView)
        controller.systemBarsBehavior =
            WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        if (isFullscreen) {
            controller.hide(WindowInsetsCompat.Type.systemBars())
        } else {
            controller.show(WindowInsetsCompat.Type.systemBars())
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIncomingVideoIntent(intent)
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        if (BuildConfig.IS_TV) return
        val state = viewModel.playerManager.uiState.value
        val autoPip = viewModel.appSettings.value.autoPip
        if (autoPip && state.isExpanded && state.isPlaying && !state.isAudioOnly) {
            triggerPipMode()
        }
    }

    override fun onPictureInPictureModeChanged(
        isInPictureInPictureInMode: Boolean,
        newConfig: Configuration
    ) {
        super.onPictureInPictureModeChanged(isInPictureInPictureInMode, newConfig)
        viewModel.playerManager.setPipMode(isInPictureInPictureInMode)
    }

    private fun triggerPipMode() {
        if (BuildConfig.IS_TV) return
        if (!packageManager.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE)) return
        runCatching {
            val params = PictureInPictureParams.Builder()
                .setAspectRatio(Rational(16, 9))
                .build()
            enterPictureInPictureMode(params)
        }
    }

    override fun onDestroy() {
        if (isFinishing && !isChangingConfigurations) {
            viewModel.playerManager.stopAndClose()
            stopService(Intent(this, PlaybackService::class.java))
        }
        super.onDestroy()
    }

    private fun handleIncomingVideoIntent(intent: Intent?) {
        val uriString = intent?.dataString ?: return
        if (uriString.contains("youtube.com") || uriString.contains("youtu.be")) {
            viewModel.playVideo(uriString)
        }
    }

    private fun requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }
}

@Composable
private fun GlassTubeRoot(
    viewModel: MainViewModel,
    onEnterPip: () -> Unit,
    onFullscreenChanged: (Boolean) -> Unit
) {
    val selectedTab by viewModel.selectedTab.collectAsState()
    val appSettings by viewModel.appSettings.collectAsState()
    val cacheSizeBytes by viewModel.cacheSizeBytes.collectAsState()
    val homeState by viewModel.homeState.collectAsState()
    val shortsState by viewModel.shortsState.collectAsState()
    val shortCommentsUrl by viewModel.shortCommentsVideoUrl.collectAsState()
    val searchState by viewModel.searchState.collectAsState()
    val accountState by viewModel.accountState.collectAsState()
    val isSettingsOpen by viewModel.isSettingsOpen.collectAsState()
    val activePlaylist by viewModel.activePlaylist.collectAsState()
    val playlistPickerVideo by viewModel.playlistPickerVideo.collectAsState()
    val videoOptionsTarget by viewModel.videoOptionsTarget.collectAsState()
    val feedbackToast by viewModel.feedbackToast.collectAsState()
    val tasteSummary by viewModel.tasteSummary.collectAsState()
    val isCreatePlaylistOpen by viewModel.isCreatePlaylistOpen.collectAsState()
    val searchHistory by viewModel.searchHistory.collectAsState()
    val subscriptions by viewModel.subscriptions.collectAsState()
    val subsFeedState by viewModel.subscriptionsFeedState.collectAsState()
    val watchHistory by viewModel.watchHistory.collectAsState()
    val downloads by viewModel.downloads.collectAsState()
    val downloadExportStatus by viewModel.downloadExportStatus.collectAsState()
    val playlists by viewModel.playlists.collectAsState()
    val playlistItems by viewModel.playlistItems.collectAsState()
    val channelState by viewModel.channelState.collectAsState()
    val likedVideoUrls by viewModel.likedVideoUrls.collectAsState()
    val liveChatState by viewModel.liveChatState.collectAsState()
    val commentsState by viewModel.commentsState.collectAsState()
    val playerState by viewModel.playerManager.uiState.collectAsState()
    val mediaController by viewModel.playerManager.controllerFlow.collectAsState()

    val homeListState = rememberLazyListState()
    val coroutineScope = rememberCoroutineScope()
    val view = LocalView.current
    val density = LocalDensity.current
    val context = LocalContext.current
    val isImeVisible = WindowInsets.ime.getBottom(density) > 0
    var isHomeChromeVisible by remember { mutableStateOf(true) }
    var isSearchChromeVisible by remember { mutableStateOf(true) }

    // Smoothly auto-hide top bar and bottom dock after deliberate scroll down; return gently on scroll up
    LaunchedEffect(homeListState, selectedTab, homeState.videos.size, homeState.isLoading) {
        if (selectedTab != AppTab.HOME || homeState.isLoading || homeState.videos.isEmpty()) {
            isHomeChromeVisible = true
            return@LaunchedEffect
        }
        val hideThresholdPx = with(density) { 72.dp.roundToPx() }
        val showThresholdPx = with(density) { 32.dp.roundToPx() }
        var prevIndex = homeListState.firstVisibleItemIndex
        var prevOffset = homeListState.firstVisibleItemScrollOffset
        var accumDelta = 0
        snapshotFlow {
            homeListState.firstVisibleItemIndex to homeListState.firstVisibleItemScrollOffset
        }.collect { (index, offset) ->
            if (index == 0 && offset < hideThresholdPx) {
                isHomeChromeVisible = true
                accumDelta = 0
                prevIndex = index
                prevOffset = offset
                return@collect
            }
            val dy = when {
                index > prevIndex -> hideThresholdPx
                index < prevIndex -> -showThresholdPx
                else -> offset - prevOffset
            }
            prevIndex = index
            prevOffset = offset
            if ((dy > 0 && accumDelta < 0) || (dy < 0 && accumDelta > 0)) {
                accumDelta = 0
            }
            accumDelta += dy
            if (accumDelta > hideThresholdPx) {
                isHomeChromeVisible = false
                accumDelta = 0
            } else if (accumDelta < -showThresholdPx) {
                isHomeChromeVisible = true
                accumDelta = 0
            }
        }
    }

    LaunchedEffect(searchState.isOpen) {
        if (!searchState.isOpen) isSearchChromeVisible = true
    }

    val isHomeScrolledDown by remember {
        derivedStateOf {
            homeListState.firstVisibleItemIndex > 0 || homeListState.firstVisibleItemScrollOffset > 24
        }
    }

    val launchShareIntent: (String, String) -> Unit = { title, url ->
        val codeLine = VideoCode.fromVideoUrl(url)?.let { "\nCode: $it" }.orEmpty()
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, title)
            putExtra(Intent.EXTRA_TEXT, "$title$codeLine\n$url")
        }
        runCatching {
            context.startActivity(Intent.createChooser(shareIntent, "Share video"))
        }
    }
    val copyVideoCodeToClipboard: (String) -> Unit = { code ->
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        cm?.setPrimaryClip(ClipData.newPlainText("PixcleTube Video Code", code))
        viewModel.showToast("Copied $code")
    }
    var showStartupSplash by rememberSaveable { mutableStateOf(true) }
    var lastCrashReport by remember { mutableStateOf(CrashGuard.readLastCrash(context)) }

    LaunchedEffect(Unit) {
        if (showStartupSplash) {
            delay(1_150L)
            showStartupSplash = false
        }
    }

    val isPlayerOverlayVisible = playerState.isExpanded && playerState.hasActiveSession

    LaunchedEffect(
        playerState.isFullscreen,
        playerState.activeVideo,
        playerState.offlineDownload,
        playerState.isExpanded,
        accountState.isYouTubeSignInOpen,
        view
    ) {
        val allowFullscreen =
            playerState.isFullscreen &&
                (playerState.activeVideo != null || playerState.offlineDownload != null) &&
                playerState.isExpanded &&
                !accountState.isYouTubeSignInOpen
        if (playerState.isFullscreen && !allowFullscreen) {
            viewModel.playerManager.setFullscreen(false)
        }
        onFullscreenChanged(allowFullscreen)
    }

    BackHandler(
        enabled = channelState.isOpen ||
            isPlayerOverlayVisible ||
            searchState.isOpen ||
            accountState.isOpen ||
            accountState.isYouTubeSignInOpen ||
            shortCommentsUrl != null ||
            isSettingsOpen ||
            activePlaylist != null ||
            videoOptionsTarget != null ||
            (selectedTab == AppTab.HOME && isHomeScrolledDown)
    ) {
        when {
            videoOptionsTarget != null -> viewModel.closeVideoOptions()
            accountState.isYouTubeSignInOpen -> viewModel.closeYouTubeSignIn()
            shortCommentsUrl != null -> viewModel.closeShortComments()
            playerState.isFullscreen -> viewModel.playerManager.setFullscreen(false)
            isPlayerOverlayVisible -> viewModel.playerManager.setExpanded(false)
            isSettingsOpen -> viewModel.closeSettings()
            activePlaylist != null -> viewModel.closePlaylist()
            channelState.isOpen -> viewModel.closeChannel()
            accountState.isOpen -> viewModel.closeAccountSheet()
            searchState.isOpen -> viewModel.closeSearch()
            selectedTab == AppTab.HOME && isHomeScrolledDown -> {
                isHomeChromeVisible = true
                coroutineScope.launch { homeListState.animateScrollToItem(0) }
            }
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        // Active tab content (no unused full-screen Haze capture overhead)
        Box(modifier = Modifier.fillMaxSize()) {
            AmbientMonochromeBackdrop()

            val statusTopPad = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
            val navBottomPad = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
            val hasMiniPlayer = playerState.hasActiveSession && !playerState.isExpanded
            val bottomPad = navBottomPad + 84.dp + (if (hasMiniPlayer) 46.dp else 0.dp)
            val activeAvatar = if (accountState.youtubeAccount.isConnected && accountState.youtubeAccount.avatarUrl.isNotBlank()) {
                accountState.youtubeAccount.avatarUrl
            } else {
                accountState.session.avatarUrl
            }
            val activeInitial = (accountState.session.displayName.ifBlank { accountState.session.username })
                .firstOrNull()?.uppercaseChar()?.toString() ?: "P"

            when (selectedTab) {
                AppTab.HOME -> {
                    HomeScreen(
                        state = homeState,
                        shortsShelf = shortsState.items,
                        topContentPadding = statusTopPad,
                        bottomContentPadding = bottomPad,
                        onSelectFilter = viewModel::selectHomeFilter,
                        onOpenSearch = viewModel::openSearch,
                        onOpenSettings = viewModel::openSettings,
                        onOpenAccount = viewModel::openAccountSheet,
                        onOpenNotifications = { viewModel.selectTab(AppTab.SUBSCRIPTIONS) },
                        onOpenShortsTab = { viewModel.selectTab(AppTab.SHORTS) },
                        userAvatarUrl = activeAvatar,
                        userInitial = activeInitial,
                        onRefresh = viewModel::refreshHome,
                        onLoadMore = viewModel::loadMoreHome,
                        onVideoClick = viewModel::playVideo,
                        onShortClick = viewModel::openShortFromFeed,
                        onChannelClick = viewModel::openChannel,
                        listState = homeListState,
                        likedVideoUrls = likedVideoUrls,
                        onLikeVideo = viewModel::toggleLikeVideo,
                        onCommentVideo = { url ->
                            viewModel.playVideo(url)
                            viewModel.setCommentsExpanded(true)
                        },
                        onSaveToPlaylist = viewModel::openSaveToPlaylist,
                        onMoreVideoClick = viewModel::openVideoOptions,
                        onVideosVisible = viewModel::recordVisibleImpressions,
                        isChromeVisible = isHomeChromeVisible
                    )
                }

                AppTab.SHORTS -> {
                    val isShortsActive = selectedTab == AppTab.SHORTS &&
                        !isPlayerOverlayVisible &&
                        !channelState.isOpen &&
                        !accountState.isOpen &&
                        !accountState.isYouTubeSignInOpen &&
                        !searchState.isOpen &&
                        !isSettingsOpen &&
                        activePlaylist == null &&
                        shortCommentsUrl == null
                    ShortsScreen(
                        items = shortsState.items,
                        isLoading = shortsState.isLoading,
                        errorMessage = shortsState.errorMessage,
                        isTabActive = isShortsActive,
                        preferredAudioCode = appSettings.preferredShortsAudioCode,
                        likedVideoUrls = likedVideoUrls,
                        shortsRepository = viewModel.shortsRepository,
                        onLoadMore = { viewModel.loadShortsFeed(reset = false) },
                        onRefresh = { viewModel.loadShortsFeed(reset = true) },
                        onRemoveUnplayableShort = viewModel::removeUnplayableShort,
                        onToggleLike = viewModel::toggleLikeVideo,
                        onOpenChannel = viewModel::openChannel,
                        onOpenComments = viewModel::openShortComments,
                        onSaveToPlaylist = viewModel::openSaveToPlaylist,
                        onBack = { viewModel.selectTab(AppTab.HOME) },
                        onOpenSearch = viewModel::openSearch
                    )
                }

                AppTab.SUBSCRIPTIONS -> {
                    SubscriptionsScreen(
                        subscriptions = subscriptions,
                        feedState = subsFeedState,
                        topContentPadding = statusTopPad,
                        bottomContentPadding = bottomPad,
                        userAvatarUrl = activeAvatar,
                        onBack = { viewModel.selectTab(AppTab.HOME) },
                        onOpenAccount = viewModel::openAccountSheet,
                        onRefresh = { viewModel.refreshSubscriptionsFeed() },
                        onVideoClick = viewModel::playVideo,
                        onChannelClick = viewModel::openChannel,
                        onToggleSubscribe = viewModel::toggleSubscription,
                        onSaveToPlaylist = viewModel::openSaveToPlaylist,
                        onMoreVideoClick = viewModel::openVideoOptions
                    )
                }

                AppTab.LIBRARY -> {
                    LibraryScreen(
                        session = accountState.session,
                        isYouTubeConnected = accountState.youtubeAccount.isConnected,
                        tasteSummary = tasteSummary,
                        downloads = downloads,
                        history = watchHistory,
                        playlists = playlists,
                        playlistItems = playlistItems,
                        exportStatusMessage = downloadExportStatus,
                        topContentPadding = statusTopPad,
                        bottomContentPadding = bottomPad,
                        onOpenAccount = viewModel::openAccountSheet,
                        onOpenYourChannel = viewModel::openYourChannel,
                        onOpenSearch = viewModel::openSearch,
                        onOpenSettings = viewModel::openSettings,
                        onOpenPlaylist = viewModel::openPlaylist,
                        onOpenCreatePlaylist = viewModel::openCreatePlaylist,
                        onPlayOffline = viewModel::playOffline,
                        onExportDownload = viewModel::exportDownloadToDevice,
                        onDeleteDownload = viewModel::deleteDownload,
                        onPlayHistoryVideo = viewModel::playVideo,
                        onDeleteHistoryItem = viewModel::deleteHistoryItem,
                        onClearHistory = viewModel::clearHistory
                    )
                }
            }
        }

        val isFullModalOpen = isSettingsOpen || accountState.isOpen || activePlaylist != null
        val hideDockForScroll = (selectedTab == AppTab.HOME && !searchState.isOpen && !channelState.isOpen && !isHomeChromeVisible) ||
            (searchState.isOpen && !channelState.isOpen && !isSearchChromeVisible)
        val showBottomDock = !accountState.isYouTubeSignInOpen &&
            !isPlayerOverlayVisible &&
            !(searchState.isOpen && isImeVisible) &&
            !isFullModalOpen &&
            !hideDockForScroll
        val hasMiniPlayer = playerState.hasActiveSession && !playerState.isExpanded
        val miniPlayerExtraBottom = if (hasMiniPlayer) 46.dp else 0.dp
        val searchBottomPadding = (if (!isImeVisible && !isFullModalOpen) 84.dp else 0.dp) + miniPlayerExtraBottom

        // Search Page Overlay (feeds searchHazeState so the glass bottom bar & mini-player blur real search results)
        AnimatedVisibility(
            visible = searchState.isOpen,
            enter = fadeIn(tween(180)),
            exit = fadeOut(tween(160))
        ) {
            SearchScreen(
                state = searchState,
                searchHistory = searchHistory,
                currentRegionCode = appSettings.contentRegionCode,
                onQueryChange = viewModel::updateSearchQuery,
                onSubmit = viewModel::submitSearch,
                onClearQuery = viewModel::clearActiveSearchResults,
                onDeleteHistory = viewModel::deleteSearchHistory,
                onSelectTypeFilter = viewModel::setSearchTypeFilter,
                onSelectDurationFilter = viewModel::setSearchDurationFilter,
                onSelectSortFilter = viewModel::setSearchSortFilter,
                onSelectRegion = viewModel::setContentRegion,
                onResetFilters = viewModel::resetSearchFilters,
                onVideoClick = viewModel::playVideo,
                onShortClick = viewModel::openShortFromFeed,
                onChannelClick = viewModel::openChannel,
                onLoadMore = viewModel::loadMoreSearch,
                onClose = viewModel::closeSearch,
                extraBottomPadding = searchBottomPadding,
                onSaveToPlaylist = viewModel::openSaveToPlaylist,
                onMoreVideoClick = viewModel::openVideoOptions,
                onToast = viewModel::showToast,
                onChromeVisibilityChanged = { visible -> isSearchChromeVisible = visible }
            )
        }

        val activeProfileAvatar = if (accountState.youtubeAccount.isConnected && accountState.youtubeAccount.avatarUrl.isNotBlank()) {
            accountState.youtubeAccount.avatarUrl
        } else {
            accountState.session.avatarUrl
        }

        // Fixed Bottom Monochrome Dock (slow, smooth glide when auto-hiding on Home & Search)
        val reduceMotion = rememberReduceMotion()
        val dockGlideEasing = remember { CubicBezierEasing(0.22f, 1.0f, 0.36f, 1.0f) }
        AnimatedVisibility(
            visible = showBottomDock,
            enter = if (reduceMotion) fadeIn(snap()) else slideInVertically(tween(460, easing = dockGlideEasing)) { it } + fadeIn(tween(380)),
            exit = if (reduceMotion) fadeOut(snap()) else slideOutVertically(tween(460, easing = dockGlideEasing)) { it } + fadeOut(tween(360)),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
        ) {
            MonochromeBottomDock(
                selectedTab = selectedTab,
                isSearchOpen = searchState.isOpen,
                hasMiniPlayer = hasMiniPlayer,
                playerState = playerState,
                reduceMotion = reduceMotion,
                onSelectHome = {
                    if (selectedTab == AppTab.HOME && !searchState.isOpen && !channelState.isOpen) {
                        val atTop = homeListState.firstVisibleItemIndex == 0 &&
                            homeListState.firstVisibleItemScrollOffset < 24
                        if (!atTop) coroutineScope.launch { homeListState.animateScrollToItem(0) }
                        else viewModel.refreshHome()
                    } else {
                        viewModel.selectTab(AppTab.HOME)
                    }
                },
                onSelectShorts = { viewModel.selectTab(AppTab.SHORTS) },
                onSelectSubscriptions = { viewModel.selectTab(AppTab.SUBSCRIPTIONS) },
                onSelectProfile = { viewModel.selectTab(AppTab.LIBRARY) },
                onExpandPlayer = { viewModel.playerManager.setExpanded(true) },
                onTogglePlayPause = viewModel.playerManager::togglePlayPause,
                onClosePlayer = viewModel.playerManager::stopAndClose
            )
        }

        // Account & Connected YouTube Sheet
        AnimatedVisibility(
            visible = accountState.isOpen,
            enter = fadeIn(),
            exit = fadeOut()
        ) {
            AccountSheet(
                state = accountState,
                tasteSummary = tasteSummary,
                onOpenYouTubeSignIn = viewModel::openYouTubeSignIn,
                onOpenYouTubeChannelSwitcher = viewModel::openYouTubeChannelSwitcher,
                onSyncYouTube = viewModel::syncYouTubeNow,
                onDisconnectYouTube = viewModel::disconnectYouTubeAccount,
                onOpenYourChannel = viewModel::openYourChannel,
                onSwitchYouTubeChannel = viewModel::switchYouTubeChannel,
                onUpdateProfile = viewModel::updateLocalProfile,
                onCreateProfile = viewModel::createLocalProfile,
                onSwitchProfile = viewModel::switchLocalProfile,
                onDeleteProfile = viewModel::deleteLocalProfile,
                onResetTasteProfile = viewModel::resetTasteProfile,
                onOpenSettings = {
                    viewModel.closeAccountSheet()
                    viewModel.openSettings()
                },
                onClose = viewModel::closeAccountSheet,
                extraBottomPadding = miniPlayerExtraBottom
            )
        }

        // Playlist Detail Overlay
        AnimatedVisibility(
            visible = activePlaylist != null,
            enter = fadeIn(),
            exit = fadeOut()
        ) {
            val playlist = activePlaylist
            if (playlist != null) {
                val items = playlistItems.filter { it.playlistId == playlist.id }
                PlaylistDetailSheet(
                    playlist = playlist,
                    items = items,
                    onPlayVideo = { url ->
                        viewModel.closePlaylist()
                        viewModel.playVideo(url)
                    },
                    onRemoveItem = viewModel::removeVideoFromPlaylist,
                    onDeletePlaylist = viewModel::deletePlaylist,
                    onClose = viewModel::closePlaylist,
                    extraBottomPadding = miniPlayerExtraBottom
                )
            }
        }

        // App Settings Overlay (App Icon Picker, Playback Defaults, Glass Refraction)
        AnimatedVisibility(
            visible = isSettingsOpen,
            enter = fadeIn(),
            exit = fadeOut()
        ) {
            SettingsScreen(
                state = appSettings,
                cacheSizeBytes = cacheSizeBytes,
                onSelectAppIcon = viewModel::selectAppIcon,
                onUploadCustomIcon = viewModel::uploadCustomAppIcon,
                onClearCustomIcon = viewModel::clearCustomAppIcon,
                onPinCustomIconShortcut = { viewModel.pinCustomIconShortcut() },
                onSelectDefaultQuality = viewModel::setDefaultQuality,
                onSelectPreferredVideoAudio = viewModel::setPreferredVideoAudio,
                onSelectPreferredShortsAudio = viewModel::setPreferredShortsAudio,
                onSelectContentRegion = viewModel::setContentRegion,
                onSelectSkipSeconds = viewModel::setSkipSeconds,
                onToggleAutoPip = viewModel::setAutoPip,
                onToggleStartAudioOnly = viewModel::setStartAudioOnly,
                onToggleAmbientMode = viewModel::setAmbientModeEnabled,
                onClearCache = viewModel::clearAppCache,
                onClearHistory = viewModel::clearHistory,
                onClearSearchHistory = viewModel::clearSearchHistory,
                onClose = viewModel::closeSettings,
                extraBottomPadding = miniPlayerExtraBottom
            )
        }

        // Channel / Your Channel Overlay Sheet
        AnimatedVisibility(
            visible = channelState.isOpen,
            enter = fadeIn(),
            exit = fadeOut()
        ) {
            val channelUrl = channelState.details?.url.orEmpty()
            val isChannelSubscribed = subscriptions.any { it.channelUrl == channelUrl }
            ChannelSheet(
                state = channelState,
                isSubscribed = isChannelSubscribed,
                playlists = playlists,
                watchHistory = watchHistory,
                onOpenPlaylist = viewModel::openPlaylist,
                onLoadMoreVideos = viewModel::loadMoreChannelVideos,
                onToggleSubscribe = viewModel::toggleSubscription,
                onVideoClick = viewModel::playVideo,
                onShortClick = viewModel::openShortFromFeed,
                onSaveToPlaylist = viewModel::openSaveToPlaylist,
                onMoreVideoClick = viewModel::openVideoOptions,
                onClose = viewModel::closeChannel,
                extraBottomPadding = miniPlayerExtraBottom
            )
        }

        // Global Mini-Player fallback when a full modal (Settings / Accounts / Playlist) hides the main dock
        AnimatedVisibility(
            visible = hasMiniPlayer && isFullModalOpen && !accountState.isYouTubeSignInOpen,
            enter = slideInVertically { it } + fadeIn(),
            exit = slideOutVertically { it } + fadeOut(),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = 12.dp, vertical = 10.dp)
        ) {
            MiniPlayerCapsule(
                state = playerState,
                hazeState = null,
                onExpand = { viewModel.playerManager.setExpanded(true) },
                onTogglePlayPause = viewModel.playerManager::togglePlayPause,
                onClose = viewModel.playerManager::stopAndClose
            )
        }

        // Expanded Native Video/Audio Player Sheet
        AnimatedVisibility(
            visible = isPlayerOverlayVisible,
            enter = slideInVertically { it / 2 } + fadeIn(),
            exit = slideOutVertically { it / 2 } + fadeOut()
        ) {
            val activeUrl = playerState.activeVideo?.url.orEmpty()
            val currentChannelUrl = playerState.activeVideo?.channelUrl.orEmpty()
            val isVideoChannelSubscribed = subscriptions.any { it.channelUrl == currentChannelUrl }
            ExpandedPlayerScreen(
                state = playerState,
                player = mediaController,
                isSubscribed = isVideoChannelSubscribed,
                isLiked = activeUrl in likedVideoUrls,
                isYouTubeConnected = accountState.youtubeAccount.isConnected,
                ambientModeEnabled = appSettings.ambientModeEnabled,
                liveChatState = liveChatState,
                commentsState = commentsState,
                skipSeconds = appSettings.skipSeconds,
                onMinimize = { viewModel.playerManager.setExpanded(false) },
                onTogglePlayPause = viewModel.playerManager::togglePlayPause,
                onSeekTo = viewModel.playerManager::seekTo,
                onSkipBy = viewModel.playerManager::skipBy,
                onSelectQuality = viewModel.playerManager::selectQuality,
                onSelectAutoQuality = viewModel.playerManager::selectAutoQuality,
                onSelectAudioTrack = viewModel.playerManager::selectAudioTrack,
                onToggleAmbientMode = viewModel::setAmbientModeEnabled,
                onSetPlaybackSpeed = viewModel.playerManager::setPlaybackSpeed,
                onToggleAudioOnly = viewModel.playerManager::toggleAudioOnly,
                onToggleFullscreen = {
                    viewModel.playerManager.setFullscreen(!playerState.isFullscreen)
                },
                onEnterPip = onEnterPip,
                onDownload = viewModel::startDownload,
                onSaveToPlaylist = viewModel::openSaveDetailsToPlaylist,
                onToggleLike = viewModel::toggleLikeVideo,
                onToggleLiveChat = viewModel::setLiveChatExpanded,
                onSwitchLiveChatMode = viewModel::switchLiveChatMode,
                onSendLiveChatMessage = viewModel::sendLiveChatMessage,
                onToggleComments = viewModel::setCommentsExpanded,
                onPostComment = viewModel::postComment,
                onRequireSignIn = viewModel::openYouTubeSignIn,
                onToggleSubscribe = viewModel::toggleSubscription,
                onOpenChannel = { url ->
                    viewModel.playerManager.setExpanded(false)
                    viewModel.openChannel(url)
                },
                onPlayRelated = viewModel::playVideo,
                onRetry = viewModel::retryLastVideo,
                onSaveRelatedToPlaylist = viewModel::openSaveToPlaylist,
                onMoreRelatedClick = viewModel::openVideoOptions,
                onShareVideo = { details ->
                    launchShareIntent(details.title, details.url)
                    viewModel.recordVideoShared(
                        com.glasstube.app.data.extractor.VideoItem(
                            url = details.url,
                            title = details.title,
                            channelName = details.channelName,
                            channelUrl = details.channelUrl,
                            thumbnailUrl = details.thumbnailUrl,
                            channelAvatarUrl = details.channelAvatarUrl,
                            durationSeconds = details.durationSeconds,
                            viewCount = details.viewCount,
                            uploadedText = details.uploadDate,
                            isLive = details.isLive
                        )
                    )
                },
                onToast = viewModel::showToast
            )
        }

        // Shorts Comments Overlay Sheet
        AnimatedVisibility(
            visible = shortCommentsUrl != null,
            enter = slideInVertically { it / 2 } + fadeIn(),
            exit = slideOutVertically { it / 2 } + fadeOut()
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0xB8000000))
                    .clickable(onClick = viewModel::closeShortComments)
                    .padding(bottom = 24.dp),
                contentAlignment = Alignment.BottomCenter
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(enabled = false, onClick = {})
                ) {
                    VideoCommentsPanel(
                        state = commentsState,
                        isYouTubeConnected = accountState.youtubeAccount.isConnected,
                        onCollapse = viewModel::closeShortComments,
                        onPost = viewModel::postComment,
                        onRequireSignIn = viewModel::openYouTubeSignIn
                    )
                }
            }
        }

        // In-App Smooth YouTube Sign-In WebView Sheet (auto-closes on authentication)
        AnimatedVisibility(
            visible = accountState.isYouTubeSignInOpen,
            enter = slideInVertically { it / 2 } + fadeIn(),
            exit = slideOutVertically { it / 2 } + fadeOut()
        ) {
            YouTubeSignInSheet(
                isConnecting = accountState.isConnectingYouTube,
                errorMessage = accountState.youtubeError,
                mode = accountState.youtubeWebMode,
                onCookiesCaptured = viewModel::onYouTubeCookiesCaptured,
                onClose = viewModel::closeYouTubeSignIn
            )
        }

        // Global Three-Dots Video Options Sheet (Interested / Not interested / Mute channel / Save / Download / Share)
        AnimatedVisibility(
            visible = videoOptionsTarget != null,
            enter = fadeIn(tween(160)),
            exit = fadeOut(tween(140))
        ) {
            videoOptionsTarget?.let { targetVideo ->
                val inWatchLater = playlistItems.any {
                    it.playlistId == MainViewModel.WATCH_LATER_ID && it.videoUrl == targetVideo.url
                }
                VideoOptionsSheet(
                    video = targetVideo,
                    isInterested = viewModel.isVideoInterested(targetVideo.url),
                    isInWatchLater = inWatchLater,
                    isChannelMuted = viewModel.isChannelMuted(targetVideo.channelUrl, targetVideo.channelName),
                    onInterested = { viewModel.markVideoInterested(targetVideo) },
                    onNotInterested = { viewModel.markVideoNotInterested(targetVideo) },
                    onMuteChannel = { viewModel.muteVideoChannel(targetVideo) },
                    onToggleWatchLater = { viewModel.quickToggleWatchLater(targetVideo) },
                    onSaveToPlaylist = { viewModel.openSaveToPlaylist(targetVideo) },
                    onDownload = { viewModel.quickDownloadVideo(targetVideo) },
                    onCopyCode = copyVideoCodeToClipboard,
                    onShare = {
                        launchShareIntent(targetVideo.title, targetVideo.url)
                        viewModel.recordVideoShared(targetVideo)
                    },
                    onOpenChannel = {
                        if (playerState.isExpanded) viewModel.playerManager.setExpanded(false)
                        viewModel.openChannel(targetVideo.channelUrl)
                    },
                    onDismiss = viewModel::closeVideoOptions
                )
            }
        }

        // Sleek monochrome feedback toast above bottom dock / mini-player
        AnimatedVisibility(
            visible = !feedbackToast.isNullOrBlank(),
            enter = slideInVertically { it / 2 } + fadeIn(tween(180)),
            exit = slideOutVertically { it / 2 } + fadeOut(tween(150)),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(
                    start = 18.dp,
                    end = 18.dp,
                    bottom = if (showBottomDock) 92.dp + miniPlayerExtraBottom else 24.dp
                )
        ) {
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(Color(0xF01C1C1E))
                    .border(1.dp, Color(0xFF3A3A3E), RoundedCornerShape(50))
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(Color(0xFFF5F5F7))
                )
                Text(
                    text = feedbackToast.orEmpty(),
                    style = MaterialTheme.typography.labelLarge.copy(
                        color = Color.White,
                        fontWeight = FontWeight.Medium
                    ),
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        // Dialogs: Save Video to Playlist / Create Playlist
        playlistPickerVideo?.let { video ->
            SaveToPlaylistDialog(
                video = video,
                playlists = playlists,
                playlistItems = playlistItems,
                onToggleInPlaylist = viewModel::toggleVideoInPlaylist,
                onCreatePlaylist = { name, desc ->
                    viewModel.createPlaylist(name, desc, autoSaveVideo = video)
                },
                onDismiss = viewModel::closeSaveToPlaylist
            )
        }

        if (isCreatePlaylistOpen) {
            CreatePlaylistDialog(
                onCreate = { name, desc -> viewModel.createPlaylist(name, desc) },
                onDismiss = viewModel::closeCreatePlaylist
            )
        }

        AnimatedVisibility(
            visible = showStartupSplash,
            enter = fadeIn(tween(240)),
            exit = fadeOut(tween(420))
        ) {
            PixcleTubeStartupSplash(
                customIconPath = appSettings.customIconPath,
                onDismiss = { showStartupSplash = false }
            )
        }

        val crashText = lastCrashReport
        if (!crashText.isNullOrBlank()) {
            androidx.compose.material3.AlertDialog(
                onDismissRequest = {
                    CrashGuard.clearLastCrash(context)
                    lastCrashReport = null
                },
                containerColor = Color(0xFF141418),
                title = {
                    Text(
                        text = "Last Crash Log",
                        color = Color.White,
                        fontWeight = FontWeight.Bold
                    )
                },
                text = {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(220.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color(0xFF0A0A0D))
                            .verticalScroll(rememberScrollState())
                            .padding(10.dp)
                    ) {
                        androidx.compose.foundation.text.selection.SelectionContainer {
                            Text(
                                text = crashText,
                                color = Color(0xFFD0D0D6),
                                fontSize = 11.sp,
                                lineHeight = 14.sp
                            )
                        }
                    }
                },
                confirmButton = {
                    androidx.compose.material3.TextButton(
                        onClick = {
                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                            cm?.setPrimaryClip(ClipData.newPlainText("PixcleTube Crash Log", crashText))
                            viewModel.showToast("Crash log copied")
                        }
                    ) {
                        Text("Copy", color = Color.White)
                    }
                },
                dismissButton = {
                    androidx.compose.material3.TextButton(
                        onClick = {
                            CrashGuard.clearLastCrash(context)
                            lastCrashReport = null
                        }
                    ) {
                        Text("Dismiss", color = MonochromeColors.Silver)
                    }
                }
            )
        }
    }
}

@Composable
private fun PixcleTubeStartupSplash(
    customIconPath: String = "",
    onDismiss: () -> Unit
) {
    val logoScale = remember { Animatable(0.80f) }
    val contentAlpha = remember { Animatable(0f) }

    LaunchedEffect(Unit) {
        contentAlpha.animateTo(1f, tween(durationMillis = 480, easing = FastOutSlowInEasing))
        logoScale.animateTo(1f, tween(durationMillis = 620, easing = FastOutSlowInEasing))
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MonochromeColors.Obsidian)
            .clickable(onClick = onDismiss),
        contentAlignment = Alignment.Center
    ) {
        AmbientMonochromeBackdrop()

        Column(
            modifier = Modifier
                .padding(horizontal = 32.dp)
                .alpha(contentAlpha.value),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(116.dp)
                    .scale(logoScale.value),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.radialGradient(
                                colors = listOf(
                                    Color(0x66FFFFFF),
                                    Color(0x20FFFFFF),
                                    Color.Transparent
                                )
                            ),
                            CircleShape
                        )
                )
                Box(
                    modifier = Modifier
                        .size(86.dp)
                        .clip(RoundedCornerShape(24.dp))
                        .background(Color(0xFF0A0A0D))
                        .border(1.2.dp, MonochromeColors.SpecularBright, RoundedCornerShape(24.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    if (customIconPath.isNotBlank()) {
                        AsyncImage(
                            model = customIconPath,
                            contentDescription = "PixcleTube Logo",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Canvas(modifier = Modifier.size(56.dp)) {
                            val u = size.width / 12f
                            val fg = Color(0xFFF5F5F7)
                            val cut = Color(0xFF060608)
                            drawRect(fg, Offset(1.5f * u, 2.5f * u), Size(9f * u, 7f * u))
                            drawRect(cut, Offset(4.8f * u, 4.1f * u), Size(1.1f * u, 3.8f * u))
                            drawRect(cut, Offset(5.9f * u, 4.7f * u), Size(1.1f * u, 2.6f * u))
                            drawRect(cut, Offset(7.0f * u, 5.4f * u), Size(1.1f * u, 1.2f * u))
                        }
                    }
                }
            }

            Text(
                text = "PixcleTube",
                style = MaterialTheme.typography.headlineMedium.copy(
                    fontWeight = FontWeight.Bold,
                    color = MonochromeColors.PureLight
                )
            )

            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(MonochromeColors.GlassFillLow)
                    .border(1.dp, MonochromeColors.SpecularMid, RoundedCornerShape(50))
                    .padding(horizontal = 18.dp, vertical = 7.dp)
            ) {
                Text(
                    text = "Aditya / Om",
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontWeight = FontWeight.SemiBold,
                        color = MonochromeColors.PureLight
                    )
                )
            }
        }
    }
}

@Composable
private fun AccountCircleButton(
    session: AccountSession,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .size(44.dp)
            .clip(CircleShape)
            .background(MonochromeColors.Graphite)
            .border(0.8.dp, MonochromeColors.BorderHairline, CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        when {
            session.isSignedIn && session.avatarUrl.isNotBlank() -> {
                AsyncImage(
                    model = session.avatarUrl,
                    contentDescription = session.displayName.ifBlank { session.username },
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .border(1.dp, MonochromeColors.SpecularBright, CircleShape)
                )
            }

            session.isSignedIn -> {
                val initial = (session.displayName.ifBlank { session.username })
                    .firstOrNull()?.uppercaseChar()?.toString() ?: "P"
                Text(
                    text = initial,
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontWeight = FontWeight.Bold,
                        color = MonochromeColors.PureLight
                    )
                )
            }

            else -> {
                Icon(
                    imageVector = Icons.Rounded.Person,
                    contentDescription = "Account",
                    tint = MonochromeColors.PureLight,
                    modifier = Modifier.size(21.dp)
                )
            }
        }
    }
}

private enum class DockIconType {
    HOME,
    SHORTS,
    SUBS,
    PROFILE
}

private val DockWidthSpringEasing = CubicBezierEasing(0.30f, 1.25f, 0.50f, 1f)
private val DockGradient = Brush.verticalGradient(
    colors = listOf(Color(0xFF121215), Color(0xFF09090B))
)
private val DockTopBorderColor = Color(0xFF202024)
private val DockInactiveColor = Color(0xFF77777D)
private val DockActiveBackground = Color(0xFFF5F5F7)
private val DockActiveForeground = Color(0xFF000000)
private val DockShape = RoundedCornerShape(
    topStart = 28.dp,
    topEnd = 28.dp,
    bottomStart = 0.dp,
    bottomEnd = 0.dp
)

@Composable
private fun rememberReduceMotion(): Boolean {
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
 * Fixed bottom monochrome dock:
 * - Full width on phones, max 480.dp centred on wide screens, no side/bottom gap
 * - Top corners 28.dp, bottom corners square
 * - Vertical gradient #1C1C1E -> #111113, 1.dp #2C2C2E top border only, no shadow/blur
 * - 10.dp top, 12.dp sides, 10.dp bottom + system navigation bar inset inside gradient
 * - Tabs: Home, Shorts, Subs, Profile (24.dp outline icons, 1.8.dp stroke, 56.dp high, r=30.dp, gap 4.dp)
 * - Active: #F5F5F7 fill, #000000 icon + label (14.sp semibold, 8.dp gap), 2.1x inactive width
 * - Width animation: 450ms slight spring; color & label fade: 300ms; pressed scale: 0.93
 */
@Composable
private fun MonochromeBottomDock(
    selectedTab: AppTab,
    isSearchOpen: Boolean,
    hasMiniPlayer: Boolean,
    playerState: com.glasstube.app.player.PlayerUiState,
    reduceMotion: Boolean,
    onSelectHome: () -> Unit,
    onSelectShorts: () -> Unit,
    onSelectSubscriptions: () -> Unit,
    onSelectProfile: () -> Unit,
    onExpandPlayer: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onClosePlayer: () -> Unit,
    modifier: Modifier = Modifier
) {
    val miniTabShape = remember {
        RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp, bottomStart = 0.dp, bottomEnd = 0.dp)
    }
    var dragOffsetY by remember { mutableFloatStateOf(0f) }
    val progress = if (playerState.durationMs > 0L) {
        (playerState.positionMs.toFloat() / playerState.durationMs.toFloat()).coerceIn(0f, 1f)
    } else 0f

    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Optional compact monochrome background-video mini-tab perched above the dock (tap or swipe up)
        AnimatedVisibility(
            visible = hasMiniPlayer,
            enter = if (reduceMotion) fadeIn(snap()) else slideInVertically { it / 2 } + fadeIn(tween(200)),
            exit = if (reduceMotion) fadeOut(snap()) else slideOutVertically { it / 2 } + fadeOut(tween(150)),
            modifier = Modifier.widthIn(max = 480.dp)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(0.68f)
                    .height(42.dp)
                    .graphicsLayer { translationY = dragOffsetY.coerceIn(-48f, 0f) }
                    .clip(miniTabShape)
                    .background(Color(0xFF121215))
                    .drawWithContent {
                        drawContent()
                        val strokePx = 1.dp.toPx()
                        val half = strokePx / 2f
                        val r = 16.dp.toPx().coerceAtMost(minOf(size.width / 2f, size.height))
                        val borderPath = Path().apply {
                            moveTo(half, size.height)
                            lineTo(half, r)
                            quadraticTo(half, half, r, half)
                            lineTo(size.width - r, half)
                            quadraticTo(size.width - half, half, size.width - half, r)
                            lineTo(size.width - half, size.height)
                        }
                        drawPath(borderPath, color = DockTopBorderColor, style = Stroke(width = strokePx))
                    }
                    .pointerInput(Unit) {
                        var totalDrag = 0f
                        detectVerticalDragGestures(
                            onDragStart = {
                                totalDrag = 0f
                                dragOffsetY = 0f
                            },
                            onVerticalDrag = { change, dragAmount ->
                                totalDrag += dragAmount
                                if (dragAmount < 0f || dragOffsetY < 0f) {
                                    dragOffsetY = (dragOffsetY + dragAmount * 0.7f).coerceIn(-48f, 0f)
                                    change.consume()
                                }
                            },
                            onDragEnd = {
                                val shouldExpand = totalDrag < -36f
                                dragOffsetY = 0f
                                totalDrag = 0f
                                if (shouldExpand) onExpandPlayer()
                            },
                            onDragCancel = {
                                dragOffsetY = 0f
                                totalDrag = 0f
                            }
                        )
                    }
                    .semantics {
                        role = Role.Button
                        contentDescription = "Expand playing video: ${playerState.displayTitle}"
                    }
                    .clickable(enabled = hasMiniPlayer, onClick = onExpandPlayer)
            ) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = 4.dp)
                        .width(24.dp)
                        .height(2.5.dp)
                        .clip(RoundedCornerShape(50))
                        .background(DockInactiveColor)
                )

                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(start = 10.dp, end = 8.dp, top = 7.dp, bottom = 3.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .width(30.dp)
                            .aspectRatio(16f / 9f)
                            .clip(RoundedCornerShape(4.dp))
                            .background(Color(0xFF09090B)),
                        contentAlignment = Alignment.Center
                    ) {
                        val thumb = playerState.displayThumbnail.ifBlank { playerState.displayChannelAvatar }
                        if (thumb.isNotBlank()) {
                            AsyncImage(
                                model = thumb,
                                contentDescription = playerState.displayTitle,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.PlayArrow,
                                contentDescription = null,
                                tint = DockActiveBackground,
                                modifier = Modifier.size(12.dp)
                            )
                        }
                    }

                    Text(
                        text = if (playerState.isLoadingStream) "Loading..." else playerState.displayTitle,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.labelSmall.copy(
                            color = DockActiveBackground,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold
                        ),
                        modifier = Modifier.weight(1f)
                    )

                    if (playerState.isBuffering || playerState.isLoadingStream) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(14.dp),
                            strokeWidth = 1.6.dp,
                            color = DockActiveBackground
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .size(24.dp)
                                .clip(CircleShape)
                                .clickable(onClick = onTogglePlayPause),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = if (playerState.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                contentDescription = if (playerState.isPlaying) "Pause" else "Play",
                                tint = DockActiveBackground,
                                modifier = Modifier.size(17.dp)
                            )
                        }
                    }

                    Box(
                        modifier = Modifier
                            .size(22.dp)
                            .clip(CircleShape)
                            .clickable(onClick = onClosePlayer),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Close video",
                            tint = DockInactiveColor,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .height(2.dp)
                        .background(DockTopBorderColor)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxHeight()
                            .fillMaxWidth(progress)
                            .background(DockActiveBackground)
                    )
                }
            }
        }

        // Fixed monochrome dock container (max 480.dp centred on wide screens, no shadow/blur)
        Box(
            modifier = Modifier
                .widthIn(max = 480.dp)
                .fillMaxWidth()
                .clip(DockShape)
                .background(DockGradient)
                .drawWithContent {
                    drawContent()
                    val strokePx = 1.dp.toPx()
                    val half = strokePx / 2f
                    val r = 28.dp.toPx().coerceAtMost(minOf(size.width / 2f, size.height))
                    val topBorderPath = Path().apply {
                        moveTo(half, r)
                        quadraticTo(half, half, r, half)
                        lineTo(size.width - r, half)
                        quadraticTo(size.width - half, half, size.width - half, r)
                    }
                    drawPath(
                        path = topBorderPath,
                        color = DockTopBorderColor,
                        style = Stroke(width = strokePx)
                    )
                }
                .navigationBarsPadding()
                .padding(start = 12.dp, top = 10.dp, end = 12.dp, bottom = 10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                val tabs = listOf(
                    Triple("Home", DockIconType.HOME, selectedTab == AppTab.HOME && !isSearchOpen) to onSelectHome,
                    Triple("Shorts", DockIconType.SHORTS, selectedTab == AppTab.SHORTS && !isSearchOpen) to onSelectShorts,
                    Triple("Subs", DockIconType.SUBS, selectedTab == AppTab.SUBSCRIPTIONS && !isSearchOpen) to onSelectSubscriptions,
                    Triple("Profile", DockIconType.PROFILE, selectedTab == AppTab.LIBRARY && !isSearchOpen) to onSelectProfile
                )
                tabs.forEach { (meta, onClick) ->
                    val (label, iconType, isSelected) = meta
                    val animatedWeight by animateFloatAsState(
                        targetValue = if (isSelected) 2.1f else 1f,
                        animationSpec = if (reduceMotion) {
                            snap()
                        } else {
                            tween(durationMillis = 450, easing = DockWidthSpringEasing)
                        },
                        label = "dockWeight_$label"
                    )
                    MonochromeDockTab(
                        label = label,
                        iconType = iconType,
                        selected = isSelected,
                        reduceMotion = reduceMotion,
                        onClick = onClick,
                        modifier = Modifier.weight(animatedWeight.coerceAtLeast(0.1f))
                    )
                }
            }
        }
    }
}

@Composable
private fun MonochromeDockTab(
    label: String,
    iconType: DockIconType,
    selected: Boolean,
    reduceMotion: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()

    val bgColor by animateColorAsState(
        targetValue = if (selected) DockActiveBackground else Color.Transparent,
        animationSpec = if (reduceMotion) snap() else tween(durationMillis = 300),
        label = "dockBg_$label"
    )
    val contentColor by animateColorAsState(
        targetValue = if (selected) DockActiveForeground else DockInactiveColor,
        animationSpec = if (reduceMotion) snap() else tween(durationMillis = 300),
        label = "dockContent_$label"
    )
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.93f else 1f,
        animationSpec = if (reduceMotion) snap() else tween(durationMillis = 150),
        label = "dockScale_$label"
    )
    // Matches mono-dock.html: span { max-width: 0; opacity: 0; transition: .35s } -> .on span { max-width: 70px; opacity: 1; margin-left: 8px }
    val labelProgress by animateFloatAsState(
        targetValue = if (selected) 1f else 0f,
        animationSpec = if (reduceMotion) snap() else tween(durationMillis = 350, easing = FastOutSlowInEasing),
        label = "dockLabel_$label"
    )

    val tabShape = remember { RoundedCornerShape(30.dp) }
    Box(
        modifier = modifier
            .height(56.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(tabShape)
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
            ),
        contentAlignment = Alignment.Center
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            DockOutlineIcon(
                iconType = iconType,
                color = contentColor
            )
            Box(
                modifier = Modifier
                    .clipToBounds()
                    .layout { measurable, constraints ->
                        val maxPx = 78.dp.roundToPx()
                        val placeable = measurable.measure(
                            constraints.copy(minWidth = 0, maxWidth = maxPx)
                        )
                        val revealW = (placeable.width * labelProgress).roundToInt().coerceAtLeast(0)
                        layout(revealW, placeable.height) {
                            placeable.placeRelative(0, 0)
                        }
                    }
                    .graphicsLayer { alpha = labelProgress.coerceIn(0f, 1f) }
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = label,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Clip,
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = contentColor
                        )
                    )
                }
            }
        }
    }
}

@Composable
private fun DockOutlineIcon(
    iconType: DockIconType,
    color: Color
) {
    // Exact 24x24 SVG paths from mono-dock.html with uniform 1.8.dp round stroke
    Canvas(modifier = Modifier.size(24.dp)) {
        val sx = size.width / 24f
        val sy = size.height / 24f
        val strokePx = 1.8.dp.toPx()
        val s = Stroke(width = strokePx, cap = StrokeCap.Round, join = StrokeJoin.Round)

        when (iconType) {
            DockIconType.HOME -> {
                // <path d="m3 11 9-7 9 7v9h-6v-6H9v6H3z"/>
                val house = Path().apply {
                    moveTo(3f * sx, 11f * sy)
                    lineTo(12f * sx, 4f * sy)
                    lineTo(21f * sx, 11f * sy)
                    lineTo(21f * sx, 20f * sy)
                    lineTo(15f * sx, 20f * sy)
                    lineTo(15f * sx, 14f * sy)
                    lineTo(9f * sx, 14f * sy)
                    lineTo(9f * sx, 20f * sy)
                    lineTo(3f * sx, 20f * sy)
                    close()
                }
                drawPath(house, color = color, style = s)
            }

            DockIconType.SHORTS -> {
                // <rect x="6" y="3" width="12" height="18" rx="4"/><path d="m10 9 5 3-5 3z"/>
                drawRoundRect(
                    color = color,
                    topLeft = Offset(6f * sx, 3f * sy),
                    size = Size(12f * sx, 18f * sy),
                    cornerRadius = CornerRadius(4f * sx, 4f * sy),
                    style = s
                )
                val play = Path().apply {
                    moveTo(10f * sx, 9f * sy)
                    lineTo(15f * sx, 12f * sy)
                    lineTo(10f * sx, 15f * sy)
                    close()
                }
                drawPath(play, color = color, style = s)
            }

            DockIconType.SUBS -> {
                // <rect x="3" y="8" width="18" height="12" rx="3"/><path d="M6 4h12M11 11l4 3-4 3z"/>
                drawLine(color, Offset(6f * sx, 4f * sy), Offset(18f * sx, 4f * sy), strokeWidth = strokePx, cap = StrokeCap.Round)
                drawRoundRect(
                    color = color,
                    topLeft = Offset(3f * sx, 8f * sy),
                    size = Size(18f * sx, 12f * sy),
                    cornerRadius = CornerRadius(3f * sx, 3f * sy),
                    style = s
                )
                val play = Path().apply {
                    moveTo(11f * sx, 11f * sy)
                    lineTo(15f * sx, 14f * sy)
                    lineTo(11f * sx, 17f * sy)
                    close()
                }
                drawPath(play, color = color, style = s)
            }

            DockIconType.PROFILE -> {
                // <circle cx="12" cy="8" r="4"/><path d="M4 21c1-5 15-5 16 0"/>
                drawCircle(
                    color = color,
                    radius = 4f * sx,
                    center = Offset(12f * sx, 8f * sy),
                    style = s
                )
                val shoulders = Path().apply {
                    moveTo(4f * sx, 21f * sy)
                    cubicTo(5f * sx, 16f * sy, 19f * sx, 16f * sy, 20f * sx, 21f * sy)
                }
                drawPath(shoulders, color = color, style = s)
            }
        }
    }
}
