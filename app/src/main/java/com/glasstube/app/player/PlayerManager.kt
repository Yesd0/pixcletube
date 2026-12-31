package com.glasstube.app.player

import android.content.ComponentName
import android.content.Context
import android.net.Uri
import android.os.Bundle
import androidx.core.content.ContextCompat
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.glasstube.app.data.extractor.AudioStreamOption
import com.glasstube.app.data.extractor.AudioTrackPreferences
import com.glasstube.app.data.extractor.CodecSupportHelper
import com.glasstube.app.data.extractor.RecommendationEngine
import com.glasstube.app.data.extractor.VideoDetails
import com.glasstube.app.data.extractor.VideoStreamOption
import com.glasstube.app.data.extractor.YoutubeRepository
import com.glasstube.app.data.local.DownloadEntity
import com.glasstube.app.data.local.WatchHistoryDao
import com.glasstube.app.data.local.WatchHistoryEntity
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File

data class PlayerUiState(
    val activeVideo: VideoDetails? = null,
    val offlineDownload: DownloadEntity? = null,
    val selectedQuality: VideoStreamOption? = null,
    val isAutoQuality: Boolean = true,
    val selectedAudio: AudioStreamOption? = null,
    val playbackSpeed: Float = 1.0f,
    val isAudioOnly: Boolean = false,
    val isOffline: Boolean = false,
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val isEnded: Boolean = false,
    val isLoadingStream: Boolean = false,
    val positionMs: Long = 0L,
    val bufferedPositionMs: Long = 0L,
    val durationMs: Long = 0L,
    val isExpanded: Boolean = false,
    val isFullscreen: Boolean = false,
    val isInPipMode: Boolean = false,
    val guardianStatus: String? = null,
    val errorMessage: String? = null
) {
    val hasActiveSession: Boolean
        get() = activeVideo != null || offlineDownload != null || isLoadingStream || !errorMessage.isNullOrBlank()

    val displayTitle: String
        get() = activeVideo?.title ?: offlineDownload?.title.orEmpty()

    val displayChannel: String
        get() = activeVideo?.channelName ?: offlineDownload?.channelName.orEmpty()

    val displayThumbnail: String
        get() = activeVideo?.thumbnailUrl ?: offlineDownload?.thumbnailUrl.orEmpty()

    val displayChannelAvatar: String
        get() = activeVideo?.channelAvatarUrl ?: offlineDownload?.channelAvatarUrl.orEmpty()
}

/**
 * Coordinates MediaController lifecycle, quality switching, audio-only mode,
 * resume-position tracking in Room, and offline file playback.
 */
class PlayerManager(
    context: Context,
    private val repository: YoutubeRepository,
    private val watchHistoryDao: WatchHistoryDao,
    private val recommendationEngine: RecommendationEngine,
    private val playbackGuardian: PlaybackGuardian
) {
    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val _uiState = MutableStateFlow(PlayerUiState())
    val uiState: StateFlow<PlayerUiState> = _uiState.asStateFlow()

    private val _controllerFlow = MutableStateFlow<MediaController?>(null)
    val controllerFlow: StateFlow<MediaController?> = _controllerFlow.asStateFlow()

    private var controllerFuture: ListenableFuture<MediaController>? = null
    private var pendingMediaItem: Pair<MediaItem, Long>? = null
    private var streamLoadJob: Job? = null
    private var heatmapLoadJob: Job? = null
    private var hdrLoadJob: Job? = null
    private var progressTickerJob: Job? = null
    private var stallWatchdogJob: Job? = null
    private var networkObserverJob: Job? = null
    private var guardianClearJob: Job? = null
    private var lastPersistedAtMs: Long = 0L
    private var liveBackupStage: Int = 0
    private val bufferStallTimestamps = ArrayDeque<Long>()
    private var initialLoadCompleted = false
    private var activeExtractorClient: String = PlaybackGuardian.CLIENT_NEWPIPE
    private var recoveryAttempts: Int = 0
    private val triedClients = HashSet<String>()
    private var currentPreferredAudioCode: String = "default"
    private var wasInterruptedByNetwork: Boolean = false
    private var activeIsHls: Boolean = false
    private var justRecoveredMessage: String? = null
    private var lastRecordedSignalKey: String? = null
    private var startFailureCount: Int = 0
    @Volatile
    var lastAttemptedVideoUrl: String? = null
        private set

    private val playerListener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            _uiState.update { it.copy(isPlaying = isPlaying, isEnded = if (isPlaying) false else it.isEnded) }
            if (isPlaying) {
                startProgressTicker()
            } else {
                progressTickerJob?.cancel()
                persistCurrentPosition(recordSignal = true)
            }
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            val state = _uiState.value
            if (state.activeVideo == null && state.offlineDownload == null) return
            val controller = _controllerFlow.value
            val safeDuration = runCatching {
                controller?.duration?.takeIf { it > 0 }
            }.getOrNull() ?: state.durationMs

            if (playbackState == Player.STATE_ENDED) {
                stallWatchdogJob?.cancel()
                progressTickerJob?.cancel()
                recoveryAttempts = 0
                val endPos = if (safeDuration > 0L) safeDuration else state.positionMs
                _uiState.update {
                    it.copy(
                        isPlaying = false,
                        isBuffering = false,
                        isEnded = true,
                        positionMs = endPos,
                        durationMs = safeDuration,
                        guardianStatus = null,
                        errorMessage = null
                    )
                }
                persistCurrentPosition(recordSignal = true, forceCompleted = true)
                return
            }

            if (playbackState == Player.STATE_READY) {
                initialLoadCompleted = true
                stallWatchdogJob?.cancel()
                recoveryAttempts = 0
                val codecFam = playbackGuardian.codecFamily(state.selectedQuality, activeIsHls)
                playbackGuardian.recordSuccess(activeExtractorClient, codecFam)
                val recovered = justRecoveredMessage
                if (recovered != null) {
                    justRecoveredMessage = null
                    showTransientGuardianStatus(recovered)
                } else if (state.guardianStatus != null && !wasInterruptedByNetwork) {
                    _uiState.update { it.copy(guardianStatus = null) }
                }
            }
            val buffering = playbackState == Player.STATE_BUFFERING
            _uiState.update {
                it.copy(
                    isBuffering = buffering,
                    isEnded = false,
                    durationMs = safeDuration
                )
            }
            if (buffering && !state.isOffline && state.activeVideo != null) {
                startStallWatchdog()
                if (initialLoadCompleted) {
                    maybeAdaptiveStepDown()
                }
            } else {
                stallWatchdogJob?.cancel()
            }
        }

        override fun onPlayerError(error: PlaybackException) {
            stallWatchdogJob?.cancel()
            progressTickerJob?.cancel()
            val state = _uiState.value
            val details = state.activeVideo
            val controller = _controllerFlow.value
            val safePos = runCatching { controller?.currentPosition ?: state.positionMs }.getOrDefault(state.positionMs)
            val safeDur = runCatching { controller?.duration?.takeIf { it > 0L } ?: state.durationMs }.getOrDefault(state.durationMs)
            // Treat trailing EOF CDN failures (e.g. 403/416 on final range byte) as a clean video completion.
            if (details != null && !details.isLive && safeDur > 5_000L && safePos >= safeDur - 1_500L) {
                _uiState.update {
                    it.copy(
                        isPlaying = false,
                        isBuffering = false,
                        isEnded = true,
                        positionMs = safeDur,
                        guardianStatus = null,
                        errorMessage = null
                    )
                }
                persistCurrentPosition(recordSignal = true, forceCompleted = true)
                return
            }
            if (!state.isOffline && details != null) {
                val codecFam = playbackGuardian.codecFamily(state.selectedQuality, activeIsHls)
                if (details.isLive && error.errorCode == PlaybackException.ERROR_CODE_BEHIND_LIVE_WINDOW) {
                    val liveItem = buildRemoteMediaItem(
                        details = details,
                        quality = state.selectedQuality,
                        audio = state.selectedAudio,
                        audioOnly = state.isAudioOnly
                    )
                    enqueueInController(liveItem, C.TIME_UNSET)
                    return
                }
                val isHttpOrExpired = error.errorCode == PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS ||
                    error.errorCode == PlaybackException.ERROR_CODE_IO_FILE_NOT_FOUND ||
                    error.errorCode == PlaybackException.ERROR_CODE_IO_INVALID_HTTP_CONTENT_TYPE ||
                    error.errorCode == PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED ||
                    error.errorCode == PlaybackException.ERROR_CODE_BEHIND_LIVE_WINDOW
                val isDecoderError = error.errorCode == PlaybackException.ERROR_CODE_DECODER_INIT_FAILED ||
                    error.errorCode == PlaybackException.ERROR_CODE_DECODER_QUERY_FAILED ||
                    error.errorCode == PlaybackException.ERROR_CODE_DECODING_FAILED ||
                    error.errorCode == PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED
                playbackGuardian.recordFailure(activeExtractorClient, codecFam, severe = isHttpOrExpired)

                if (!playbackGuardian.isNetworkAvailable) {
                    wasInterruptedByNetwork = true
                    _uiState.update {
                        it.copy(
                            isBuffering = false,
                            guardianStatus = "Connection lost • Waiting to reconnect...",
                            errorMessage = null
                        )
                    }
                    return
                }

                if (details.isLive && tryLiveStreamBackup(details, state)) {
                    return
                }
                if (triggerSmartRecovery(
                        details = details,
                        state = state,
                        isHttpOrExpiredError = isHttpOrExpired,
                        isDecoderError = isDecoderError,
                        fallbackError = error.localizedMessage ?: "Playback failed"
                    )
                ) {
                    return
                }
            }
            _uiState.update {
                it.copy(
                    isBuffering = false,
                    guardianStatus = null,
                    errorMessage = error.localizedMessage ?: "Playback failed"
                )
            }
        }
    }

    init {
        connectController()
        observeNetworkChanges()
    }

    private fun observeNetworkChanges() {
        networkObserverJob?.cancel()
        networkObserverJob = scope.launch {
            playbackGuardian.networkState
                .map { it.isAvailable }
                .distinctUntilChanged()
                .collect { available ->
                    val state = _uiState.value
                    if (state.isOffline || !state.hasActiveSession) return@collect
                    val controller = _controllerFlow.value
                    if (!available) {
                        if (state.isPlaying || state.isBuffering || state.isLoadingStream) {
                            wasInterruptedByNetwork = true
                            controller?.pause()
                            _uiState.update {
                                it.copy(guardianStatus = "Connection lost • Waiting to reconnect...")
                            }
                        }
                    } else if (wasInterruptedByNetwork) {
                        val resumePos = controller?.currentPosition?.takeIf { it > 0L } ?: state.positionMs
                        val details = state.activeVideo
                        if (details != null && controller != null && controller.isConnected) {
                            wasInterruptedByNetwork = false
                            justRecoveredMessage = "Reconnected • Resuming"
                            _uiState.update {
                                it.copy(
                                    guardianStatus = "Reconnected • Resuming...",
                                    errorMessage = null
                                )
                            }
                            if (controller.playbackState == Player.STATE_IDLE) {
                                val item = buildRemoteMediaItem(
                                    details = details,
                                    quality = state.selectedQuality,
                                    audio = state.selectedAudio,
                                    audioOnly = state.isAudioOnly
                                )
                                enqueueInController(item, if (details.isLive) C.TIME_UNSET else resumePos)
                            } else {
                                runCatching {
                                    controller.prepare()
                                    controller.play()
                                }.onFailure { ensureConnected() }
                            }
                        } else if (details == null && !lastAttemptedVideoUrl.isNullOrBlank()) {
                            wasInterruptedByNetwork = false
                            val retryUrl = lastAttemptedVideoUrl!!
                            playVideo(
                                videoUrl = retryUrl,
                                audioOnly = state.isAudioOnly,
                                preferredAudioCode = currentPreferredAudioCode
                            )
                        } else if (controller == null || !controller.isConnected) {
                            ensureConnected()
                        }
                    }
                }
        }
    }

    private fun startStallWatchdog() {
        stallWatchdogJob?.cancel()
        val controller = _controllerFlow.value ?: return
        val startPos = controller.currentPosition
        stallWatchdogJob = scope.launch {
            delay(PlaybackGuardian.STALL_WATCHDOG_MS)
            val currentController = _controllerFlow.value ?: return@launch
            val state = _uiState.value
            val details = state.activeVideo ?: return@launch
            if (state.isOffline || state.isAudioOnly || !playbackGuardian.isNetworkAvailable) return@launch
            if (currentController.playbackState == Player.STATE_BUFFERING &&
                kotlin.math.abs(currentController.currentPosition - startPos) <= 250L
            ) {
                val codecFam = playbackGuardian.codecFamily(state.selectedQuality, activeIsHls)
                playbackGuardian.recordFailure(activeExtractorClient, codecFam, severe = false)
                triggerSmartRecovery(
                    details = details,
                    state = state,
                    isHttpOrExpiredError = false,
                    isDecoderError = false,
                    fallbackError = null
                )
            }
        }
    }

    private fun showTransientGuardianStatus(message: String) {
        guardianClearJob?.cancel()
        _uiState.update { it.copy(guardianStatus = message) }
        guardianClearJob = scope.launch {
            delay(2_200L)
            _uiState.update { current ->
                if (current.guardianStatus == message) current.copy(guardianStatus = null) else current
            }
        }
    }

    private fun triggerSmartRecovery(
        details: VideoDetails,
        state: PlayerUiState,
        isHttpOrExpiredError: Boolean,
        isDecoderError: Boolean,
        fallbackError: String?
    ): Boolean {
        val action = playbackGuardian.planRecovery(
            details = details,
            currentQuality = state.selectedQuality,
            triedClients = triedClients,
            attempts = recoveryAttempts,
            isHttpOrExpiredError = isHttpOrExpiredError,
            isDecoderError = isDecoderError
        )
        if (action == RecoveryAction.GIVE_UP) {
            if (fallbackError != null) {
                _uiState.update {
                    it.copy(
                        isBuffering = false,
                        guardianStatus = null,
                        errorMessage = fallbackError
                    )
                }
            }
            return false
        }

        recoveryAttempts++
        val resumePos = _controllerFlow.value?.currentPosition?.takeIf { it > 0L } ?: state.positionMs
        val audio = state.selectedAudio ?: details.audioStreams.firstOrNull()

        return when (action) {
            RecoveryAction.STEP_DOWN_QUALITY -> {
                val currentHeight = state.selectedQuality?.height ?: Int.MAX_VALUE
                val lower = details.videoStreams
                    .filter { it.height in 240 until currentHeight }
                    .maxByOrNull { it.height }
                    ?: return false
                initialLoadCompleted = false
                justRecoveredMessage = "Optimized to ${lower.qualityLabel}"
                val item = buildRemoteMediaItem(details, lower, audio, false)
                _uiState.update {
                    it.copy(
                        selectedQuality = lower,
                        isAutoQuality = true,
                        guardianStatus = "Smart AI • Lowering to ${lower.qualityLabel}...",
                        errorMessage = null
                    )
                }
                enqueueInController(item, resumePos)
                true
            }

            RecoveryAction.SWITCH_TO_H264 -> {
                val currentHeight = state.selectedQuality?.height ?: 720
                val h264 = details.videoStreams
                    .filter { it.codec.contains("avc", ignoreCase = true) && it.height in 240..maxOf(720, currentHeight) }
                    .maxByOrNull { it.height }
                    ?: return false
                initialLoadCompleted = false
                justRecoveredMessage = "Switched to H.264 (${h264.qualityLabel})"
                val item = buildRemoteMediaItem(details, h264, audio, false)
                _uiState.update {
                    it.copy(
                        selectedQuality = h264,
                        guardianStatus = "Smart AI • Switching to H.264...",
                        errorMessage = null
                    )
                }
                enqueueInController(item, resumePos)
                true
            }

            RecoveryAction.REEXTRACT_ANDROID_VR, RecoveryAction.REEXTRACT_IOS -> {
                val targetClient = if (action == RecoveryAction.REEXTRACT_ANDROID_VR) {
                    PlaybackGuardian.CLIENT_ANDROID_VR
                } else {
                    PlaybackGuardian.CLIENT_IOS
                }
                triedClients.add(targetClient)
                _uiState.update {
                    it.copy(
                        guardianStatus = "Smart AI • Reconnecting via $targetClient...",
                        errorMessage = null
                    )
                }
                streamLoadJob?.cancel()
                streamLoadJob = scope.launch {
                    try {
                        val fresh = repository.fetchVideoDetails(details.url, forceBackupClient = targetClient)
                        ensureActive()
                        if (_uiState.value.activeVideo?.url != details.url) return@launch
                        val merged = fresh.copy(
                            channelAvatarUrl = fresh.channelAvatarUrl.ifBlank { details.channelAvatarUrl },
                            relatedVideos = details.relatedVideos.ifEmpty { fresh.relatedVideos },
                            description = fresh.description.ifBlank { details.description },
                            subscriberCount = maxOf(fresh.subscriberCount, details.subscriberCount),
                            likeCount = maxOf(fresh.likeCount, details.likeCount),
                            uploadDate = fresh.uploadDate.ifBlank { details.uploadDate }
                        )
                        activeExtractorClient = merged.extractedClient
                        triedClients.add(merged.extractedClient)
                        val nextQuality = pickDefaultQuality(merged.videoStreams, "Auto", activeExtractorClient)
                        val nextAudio = AudioTrackPreferences.pickPreferredTrack(
                            merged.audioStreams,
                            currentPreferredAudioCode
                        )
                        initialLoadCompleted = false
                        justRecoveredMessage = "Stream restored via $targetClient"
                        val item = buildRemoteMediaItem(
                            details = merged,
                            quality = nextQuality,
                            audio = nextAudio,
                            audioOnly = state.isAudioOnly
                        )
                        _uiState.update {
                            it.copy(
                                activeVideo = merged,
                                selectedQuality = nextQuality,
                                selectedAudio = nextAudio,
                                errorMessage = null
                            )
                        }
                        enqueueInController(item, if (merged.isLive) C.TIME_UNSET else resumePos)
                    } catch (ce: CancellationException) {
                        throw ce
                    } catch (err: Exception) {
                        val curState = _uiState.value
                        val curDetails = curState.activeVideo ?: details
                        val continued = triggerSmartRecovery(
                            details = curDetails,
                            state = curState,
                            isHttpOrExpiredError = true,
                            isDecoderError = false,
                            fallbackError = err.localizedMessage ?: fallbackError ?: "Unable to recover playback"
                        )
                        if (!continued && fallbackError != null) {
                            _uiState.update {
                                it.copy(
                                    isBuffering = false,
                                    guardianStatus = null,
                                    errorMessage = err.localizedMessage ?: fallbackError
                                )
                            }
                        }
                    }
                }
                true
            }

            RecoveryAction.FALLBACK_PROGRESSIVE_OR_HLS -> {
                val useHls = !details.hlsUrl.isNullOrBlank() && !activeIsHls
                val progStream = details.videoStreams.firstOrNull { !it.isVideoOnly && it.url != state.selectedQuality?.url }
                if (!useHls && progStream == null) return false
                initialLoadCompleted = false
                justRecoveredMessage = "Backup stream active"
                val item = buildRemoteMediaItem(
                    details = details,
                    quality = if (useHls) state.selectedQuality else progStream,
                    audio = audio,
                    audioOnly = state.isAudioOnly,
                    forceHlsOverride = useHls
                )
                _uiState.update {
                    it.copy(
                        selectedQuality = if (useHls) it.selectedQuality else progStream,
                        guardianStatus = "Smart AI • Switching to backup stream...",
                        errorMessage = null
                    )
                }
                enqueueInController(item, resumePos)
                true
            }

            RecoveryAction.GIVE_UP -> false
        }
    }

    private var isConnectingController: Boolean = false
    private val controllerListener = object : MediaController.Listener {
        override fun onDisconnected(controller: MediaController) {
            if (_controllerFlow.value === controller) {
                runCatching { controller.removeListener(playerListener) }
                _controllerFlow.value = null
            }
            val currentFuture = controllerFuture
            val isSameFuture = currentFuture == null || (currentFuture.isDone && runCatching { currentFuture.get() }.getOrNull() === controller)
            if (isSameFuture) {
                controllerFuture = null
                isConnectingController = false
            }
            progressTickerJob?.cancel()
            stallWatchdogJob?.cancel()
            _uiState.update { it.copy(isPlaying = false, isBuffering = false) }
        }
    }

    fun ensureConnected() {
        val current = _controllerFlow.value
        if (current != null && current.isConnected) return
        if (current != null && !current.isConnected) {
            runCatching { current.removeListener(playerListener) }
            _controllerFlow.value = null
        }
        if (isConnectingController && controllerFuture?.isDone == false) return
        connectController()
    }

    private fun connectController() {
        val oldFuture = controllerFuture
        if (oldFuture != null && !oldFuture.isDone) {
            isConnectingController = true
            return
        }
        if (oldFuture != null) {
            runCatching { MediaController.releaseFuture(oldFuture) }
            controllerFuture = null
        }
        isConnectingController = true
        val started = runCatching {
            val token = SessionToken(appContext, ComponentName(appContext, PlaybackService::class.java))
            val future = MediaController.Builder(appContext, token)
                .setListener(controllerListener)
                .buildAsync()
            controllerFuture = future
            future.addListener({
                if (controllerFuture !== future) {
                    runCatching { MediaController.releaseFuture(future) }
                    return@addListener
                }
                isConnectingController = false
                val controller = runCatching { future.get() }.getOrNull()
                if (controller == null || !controller.isConnected) {
                    runCatching { MediaController.releaseFuture(future) }
                    controllerFuture = null
                    if (pendingMediaItem != null) {
                        pendingMediaItem = null
                        _uiState.update {
                            it.copy(
                                isBuffering = false,
                                isLoadingStream = false,
                                errorMessage = "Unable to connect to media player"
                            )
                        }
                    }
                    return@addListener
                }
                _controllerFlow.value?.takeIf { it !== controller }?.let { prev ->
                    runCatching { prev.removeListener(playerListener) }
                }
                runCatching { controller.addListener(playerListener) }
                _controllerFlow.value = controller
                pendingMediaItem?.let { (item, startPos) ->
                    pendingMediaItem = null
                    startMediaItem(controller, item, startPos)
                }
            }, ContextCompat.getMainExecutor(appContext))
        }.isSuccess
        if (!started) {
            isConnectingController = false
            controllerFuture = null
            if (pendingMediaItem != null) {
                pendingMediaItem = null
                _uiState.update {
                    it.copy(
                        isBuffering = false,
                        isLoadingStream = false,
                        errorMessage = "Unable to start playback service"
                    )
                }
            }
        }
    }

    fun playVideo(
        videoUrl: String,
        audioOnly: Boolean = _uiState.value.isAudioOnly,
        preferredQualityLabel: String = "Auto",
        preferredAudioCode: String = "default"
    ) {
        // Persist watch signal for the video being replaced before starting the next one
        persistCurrentPosition(recordSignal = true)
        lastRecordedSignalKey = null
        streamLoadJob?.cancel()
        heatmapLoadJob?.cancel()
        hdrLoadJob?.cancel()
        stallWatchdogJob?.cancel()
        guardianClearJob?.cancel()
        liveBackupStage = 0
        recoveryAttempts = 0
        triedClients.clear()
        wasInterruptedByNetwork = false
        justRecoveredMessage = null
        currentPreferredAudioCode = preferredAudioCode
        lastAttemptedVideoUrl = videoUrl
        startFailureCount = 0
        bufferStallTimestamps.clear()
        initialLoadCompleted = false
        val useAuto = preferredQualityLabel.equals("Auto", ignoreCase = true)
        _uiState.update {
            it.copy(
                isLoadingStream = true,
                isExpanded = true,
                isOffline = false,
                isEnded = false,
                offlineDownload = null,
                guardianStatus = null,
                errorMessage = null
            )
        }

        streamLoadJob = scope.launch {
            try {
                val rawDetails = repository.fetchVideoDetails(videoUrl)
                ensureActive()
                activeExtractorClient = rawDetails.extractedClient
                triedClients.add(activeExtractorClient)
                val details = rawDetails.copy(
                    relatedVideos = runCatching {
                        recommendationEngine.rankUpNextVideos(rawDetails, rawDetails.relatedVideos)
                    }.getOrDefault(rawDetails.relatedVideos)
                )
                val history = runCatching { watchHistoryDao.getByUrl(details.url) }.getOrNull()
                ensureActive()
                val resumeMs = if (details.isLive) {
                    C.TIME_UNSET
                } else {
                    history?.positionMs?.takeIf {
                        it > 3_000L && (details.durationSeconds <= 0L || it < details.durationSeconds * 1000L - 8_000L)
                    } ?: 0L
                }

                val defaultQuality = pickDefaultQuality(details.videoStreams, preferredQualityLabel, activeExtractorClient)
                val defaultAudio = AudioTrackPreferences.pickPreferredTrack(
                    details.audioStreams,
                    preferredAudioCode
                )

                runCatching {
                    watchHistoryDao.upsert(
                        WatchHistoryEntity(
                            videoUrl = details.url,
                            title = details.title,
                            channelName = details.channelName,
                            channelUrl = details.channelUrl,
                            channelAvatarUrl = details.channelAvatarUrl,
                            thumbnailUrl = details.thumbnailUrl,
                            durationSeconds = details.durationSeconds,
                            positionMs = if (resumeMs == C.TIME_UNSET) 0L else resumeMs,
                            watchedAt = System.currentTimeMillis()
                        )
                    )
                }

                val mediaItem = buildRemoteMediaItem(
                    details = details,
                    quality = defaultQuality,
                    audio = defaultAudio,
                    audioOnly = audioOnly
                )
                ensureActive()

                _uiState.update {
                    it.copy(
                        activeVideo = details,
                        selectedQuality = defaultQuality,
                        isAutoQuality = useAuto,
                        selectedAudio = defaultAudio,
                        isAudioOnly = audioOnly,
                        isOffline = false,
                        isLoadingStream = false,
                        durationMs = details.durationSeconds * 1000L,
                        positionMs = if (resumeMs == C.TIME_UNSET) 0L else resumeMs,
                        errorMessage = null
                    )
                }
                enqueueInController(mediaItem, resumeMs)

                // Fetch YouTube "Most Replayed" heatmap asynchronously so playback starts with 0ms delay
                if (!details.isLive) {
                    val activeUrl = details.url
                    heatmapLoadJob?.cancel()
                    heatmapLoadJob = scope.launch {
                        val markers = repository.fetchHeatmapMarkers(activeUrl)
                        if (markers.isNotEmpty()) {
                            _uiState.update { st ->
                                val v = st.activeVideo
                                if (v != null && v.url == activeUrl) {
                                    st.copy(activeVideo = v.copy(heatmapMarkers = markers))
                                } else st
                            }
                        }
                    }

                    // On Android 12+ HDR phones, asynchronously enrich original 10-bit HDR streams if omitted by NewPipe
                    if (CodecSupportHelper.canPlayHdr() && details.videoStreams.none { it.isHdr }) {
                        hdrLoadJob?.cancel()
                        hdrLoadJob = scope.launch {
                            val hdrStreams = repository.fetchHdrStreamsIfAvailable(activeUrl)
                            if (hdrStreams.isNotEmpty()) {
                                _uiState.update { st ->
                                    val v = st.activeVideo
                                    if (v != null && v.url == activeUrl) {
                                        val merged = (v.videoStreams + hdrStreams)
                                            .sortedWith(
                                                compareByDescending<VideoStreamOption> { it.height }
                                                    .thenByDescending { it.fps }
                                                    .thenByDescending { it.isHdr }
                                                    .thenByDescending { CodecSupportHelper.codecPriority(it.codec) }
                                                    .thenByDescending { it.bitrate }
                                            )
                                            .distinctBy { it.qualityLabel }
                                        st.copy(activeVideo = v.copy(videoStreams = merged))
                                    } else st
                                }
                            }
                        }
                    }
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (throwable: Exception) {
                _uiState.update {
                    it.copy(
                        isLoadingStream = false,
                        isBuffering = false,
                        errorMessage = throwable.localizedMessage ?: "Unable to extract YouTube stream"
                    )
                }
            }
        }
    }

    fun playOffline(download: DownloadEntity) {
        streamLoadJob?.cancel()
        heatmapLoadJob?.cancel()
        hdrLoadJob?.cancel()
        stallWatchdogJob?.cancel()
        guardianClearJob?.cancel()
        progressTickerJob?.cancel()
        wasInterruptedByNetwork = false
        liveBackupStage = 0
        recoveryAttempts = 0
        justRecoveredMessage = null
        triedClients.clear()
        lastRecordedSignalKey = null
        bufferStallTimestamps.clear()
        startFailureCount = 0
        val videoUri = download.localVideoPath?.takeIf { File(it).exists() }?.let { Uri.fromFile(File(it)).toString() }
        val audioUri = download.localAudioPath?.takeIf { File(it).exists() }?.let { Uri.fromFile(File(it)).toString() }

        if (videoUri == null && audioUri == null) {
            _uiState.update { it.copy(errorMessage = "Downloaded media file no longer exists on storage") }
            return
        }

        val extras = Bundle().apply {
            putBoolean(StreamMediaSourceFactory.EXTRA_IS_LOCAL, true)
            putBoolean(StreamMediaSourceFactory.EXTRA_AUDIO_ONLY, download.isAudioOnly || videoUri == null)
            putString(StreamMediaSourceFactory.EXTRA_VIDEO_URL, videoUri)
            putString(StreamMediaSourceFactory.EXTRA_AUDIO_URL, audioUri)
        }

        val notificationArt = download.channelAvatarUrl.ifBlank { DEFAULT_CHANNEL_ART_URI }
        val metadata = MediaMetadata.Builder()
            .setTitle(download.title)
            .setDisplayTitle(download.title)
            .setArtist(download.channelName)
            .setSubtitle(download.channelName)
            .setArtworkUri(Uri.parse(notificationArt))
            .build()

        val primaryUri = videoUri ?: audioUri.orEmpty()
        val mediaItem = MediaItem.Builder()
            .setMediaId(download.videoUrl)
            .setUri(primaryUri)
            .setMediaMetadata(metadata)
            .setRequestMetadata(MediaItem.RequestMetadata.Builder().setExtras(extras).build())
            .build()

        _uiState.update {
            it.copy(
                activeVideo = null,
                offlineDownload = download,
                selectedQuality = null,
                selectedAudio = null,
                isAudioOnly = download.isAudioOnly || videoUri == null,
                isOffline = true,
                isEnded = false,
                isLoadingStream = false,
                isExpanded = true,
                durationMs = download.durationSeconds * 1000L,
                positionMs = 0L,
                errorMessage = null
            )
        }
        enqueueInController(mediaItem, 0L)
    }

    fun selectQuality(option: VideoStreamOption) {
        val details = _uiState.value.activeVideo ?: return
        val currentPos = _controllerFlow.value?.currentPosition ?: _uiState.value.positionMs
        val audio = _uiState.value.selectedAudio ?: details.audioStreams.firstOrNull()
        bufferStallTimestamps.clear()
        initialLoadCompleted = false
        val mediaItem = buildRemoteMediaItem(
            details = details,
            quality = option,
            audio = audio,
            audioOnly = false
        )
        _uiState.update {
            it.copy(
                selectedQuality = option,
                isAutoQuality = false,
                isAudioOnly = false,
                errorMessage = null
            )
        }
        enqueueInController(mediaItem, currentPos)
    }

    fun selectAutoQuality() {
        val details = _uiState.value.activeVideo ?: return
        val autoOption = pickDefaultQuality(details.videoStreams, "Auto", activeExtractorClient)
        val currentPos = _controllerFlow.value?.currentPosition ?: _uiState.value.positionMs
        val audio = _uiState.value.selectedAudio ?: details.audioStreams.firstOrNull()
        bufferStallTimestamps.clear()
        initialLoadCompleted = false
        val mediaItem = buildRemoteMediaItem(
            details = details,
            quality = autoOption,
            audio = audio,
            audioOnly = false
        )
        _uiState.update {
            it.copy(
                selectedQuality = autoOption,
                isAutoQuality = true,
                isAudioOnly = false,
                errorMessage = null
            )
        }
        enqueueInController(mediaItem, currentPos)
    }

    fun selectAudioTrack(option: AudioStreamOption) {
        val details = _uiState.value.activeVideo ?: return
        val currentPos = _controllerFlow.value?.currentPosition ?: _uiState.value.positionMs
        val currentQuality = _uiState.value.selectedQuality
        val isAudioOnly = _uiState.value.isAudioOnly
        val mediaItem = buildRemoteMediaItem(
            details = details,
            quality = currentQuality,
            audio = option,
            audioOnly = isAudioOnly
        )
        _uiState.update {
            it.copy(selectedAudio = option, errorMessage = null)
        }
        enqueueInController(mediaItem, currentPos)
    }

    fun applyPreferredAudioLanguage(preferredAudioCode: String) {
        val state = _uiState.value
        val details = state.activeVideo ?: return
        if (state.isOffline || details.audioStreams.isEmpty()) return
        val picked = AudioTrackPreferences.pickPreferredTrack(details.audioStreams, preferredAudioCode) ?: return
        if (picked.id != state.selectedAudio?.id) {
            selectAudioTrack(picked)
        }
    }

    fun setPlaybackSpeed(speed: Float) {
        val clamped = (kotlin.math.round(speed * 10f) / 10f).coerceIn(0.1f, 10.0f)
        _controllerFlow.value?.takeIf { it.isConnected }?.let { controller ->
            runCatching { controller.setPlaybackSpeed(clamped) }
        }
        _uiState.update { it.copy(playbackSpeed = clamped) }
    }

    fun toggleAudioOnly() {
        val state = _uiState.value
        val nextAudioOnly = !state.isAudioOnly
        if (state.isOffline) {
            val download = state.offlineDownload ?: return
            val hasAudioTrack = !download.localAudioPath.isNullOrBlank()
            val hasVideoTrack = !download.localVideoPath.isNullOrBlank()
            if (nextAudioOnly && !hasAudioTrack) {
                // Progressive offline MP4 still plays smoothly in background without rendering frames.
                _uiState.update { it.copy(isAudioOnly = true) }
                return
            }
            if (!nextAudioOnly && !hasVideoTrack) return
            _uiState.update { it.copy(isAudioOnly = nextAudioOnly) }
            return
        }

        val details = state.activeVideo ?: return
        if (nextAudioOnly && details.audioStreams.isEmpty()) return
        val currentPos = _controllerFlow.value?.currentPosition ?: state.positionMs
        val mediaItem = buildRemoteMediaItem(
            details = details,
            quality = state.selectedQuality,
            audio = state.selectedAudio ?: details.audioStreams.firstOrNull(),
            audioOnly = nextAudioOnly
        )
        _uiState.update { it.copy(isAudioOnly = nextAudioOnly) }
        enqueueInController(mediaItem, currentPos)
    }

    fun togglePlayPause() {
        val controller = _controllerFlow.value
        if (controller == null || !controller.isConnected) {
            ensureConnected()
            return
        }
        runCatching {
            when {
                controller.playbackState == Player.STATE_ENDED || _uiState.value.isEnded -> {
                    _uiState.update { it.copy(isEnded = false, positionMs = 0L, errorMessage = null) }
                    controller.seekTo(0L)
                    controller.play()
                }
                controller.isPlaying -> controller.pause()
                else -> controller.play()
            }
        }.onFailure { ensureConnected() }
    }

    fun pauseIfPlaying() {
        val controller = _controllerFlow.value ?: return
        if (!controller.isConnected) return
        runCatching { if (controller.isPlaying) controller.pause() }
    }

    fun seekTo(positionMs: Long) {
        val clamped = positionMs.coerceAtLeast(0L)
        bufferStallTimestamps.clear()
        val controller = _controllerFlow.value
        if (controller != null && controller.isConnected) {
            runCatching { controller.seekTo(clamped) }.onFailure { ensureConnected() }
        } else {
            ensureConnected()
        }
        _uiState.update { it.copy(positionMs = clamped, isEnded = false) }
    }

    fun skipBy(deltaMs: Long) {
        val controller = _controllerFlow.value
        if (controller == null || !controller.isConnected) {
            ensureConnected()
            return
        }
        val duration = runCatching { controller.duration }.getOrDefault(0L).takeIf { it > 0 } ?: Long.MAX_VALUE
        val current = runCatching { controller.currentPosition }.getOrDefault(_uiState.value.positionMs)
        val target = (current + deltaMs).coerceIn(0L, duration)
        seekTo(target)
    }

    fun setExpanded(expanded: Boolean) {
        if (!expanded) {
            val st = _uiState.value
            if (st.activeVideo == null && st.offlineDownload == null && !st.isLoadingStream) {
                stopAndClose()
                return
            }
        }
        _uiState.update { it.copy(isExpanded = expanded, isFullscreen = if (!expanded) false else it.isFullscreen) }
    }

    fun setFullscreen(fullscreen: Boolean) {
        _uiState.update { it.copy(isFullscreen = fullscreen) }
    }

    fun setPipMode(inPip: Boolean) {
        _uiState.update { it.copy(isInPipMode = inPip) }
    }

    fun stopAndClose() {
        streamLoadJob?.cancel()
        heatmapLoadJob?.cancel()
        hdrLoadJob?.cancel()
        progressTickerJob?.cancel()
        stallWatchdogJob?.cancel()
        guardianClearJob?.cancel()
        pendingMediaItem = null
        wasInterruptedByNetwork = false
        persistCurrentPosition(recordSignal = true)
        lastRecordedSignalKey = null
        _controllerFlow.value?.takeIf { it.isConnected }?.let { controller ->
            runCatching {
                controller.stop()
                controller.clearMediaItems()
            }
        }
        _uiState.value = PlayerUiState()
    }

    private fun tryLiveStreamBackup(details: VideoDetails, state: PlayerUiState): Boolean {
        if (liveBackupStage == 0) {
            liveBackupStage = 1
            val dashUrl = details.dashMpdUrl?.takeIf { it.isNotBlank() }
            if (dashUrl != null) {
                val item = buildRemoteMediaItem(
                    details = details,
                    quality = state.selectedQuality,
                    audio = state.selectedAudio,
                    audioOnly = state.isAudioOnly,
                    forceHlsOverride = false,
                    forceDashOverride = true
                )
                _uiState.update { it.copy(errorMessage = null) }
                enqueueInController(item, 0L)
                return true
            }
        }
        if (liveBackupStage <= 1) {
            liveBackupStage = 2
            val fallbackQuality = state.selectedQuality ?: details.videoStreams.firstOrNull()
            val fallbackAudio = state.selectedAudio ?: details.audioStreams.firstOrNull()
            if (fallbackQuality != null || fallbackAudio != null) {
                val item = buildRemoteMediaItem(
                    details = details,
                    quality = fallbackQuality,
                    audio = fallbackAudio,
                    audioOnly = state.isAudioOnly,
                    forceHlsOverride = false,
                    forceDashOverride = false
                )
                _uiState.update { it.copy(errorMessage = null) }
                enqueueInController(item, 0L)
                return true
            }
        }
        return false
    }

    private fun buildRemoteMediaItem(
        details: VideoDetails,
        quality: VideoStreamOption?,
        audio: AudioStreamOption?,
        audioOnly: Boolean,
        forceHlsOverride: Boolean? = null,
        forceDashOverride: Boolean = false
    ): MediaItem {
        val isDash = (forceDashOverride && !details.dashMpdUrl.isNullOrBlank()) ||
            (forceHlsOverride != true && !audioOnly && quality == null && details.hlsUrl.isNullOrBlank() && !details.dashMpdUrl.isNullOrBlank())
        val isHls = !isDash && !details.hlsUrl.isNullOrBlank() && (
            forceHlsOverride == true ||
                (forceHlsOverride == null && !audioOnly && ((details.isLive && quality == null) || (details.isLive && details.videoStreams.isEmpty()) || quality == null))
            )
        activeIsHls = isHls
        val videoUrl = when {
            isDash -> details.dashMpdUrl
            isHls -> details.hlsUrl
            else -> quality?.url
        }
        val audioUrl = if (!isDash && !isHls && (audioOnly || quality?.isVideoOnly == true || quality == null)) audio?.url else null
        val primaryUrl = when {
            audioOnly && !audioUrl.isNullOrBlank() -> audioUrl
            !videoUrl.isNullOrBlank() -> videoUrl
            !audioUrl.isNullOrBlank() -> audioUrl
            else -> details.hlsUrl ?: details.dashMpdUrl.orEmpty()
        }

        val extras = Bundle().apply {
            putBoolean(StreamMediaSourceFactory.EXTRA_IS_LOCAL, false)
            putBoolean(StreamMediaSourceFactory.EXTRA_IS_HLS, isHls)
            putBoolean(StreamMediaSourceFactory.EXTRA_IS_DASH, isDash)
            putBoolean(StreamMediaSourceFactory.EXTRA_AUDIO_ONLY, audioOnly && !audioUrl.isNullOrBlank())
            putString(StreamMediaSourceFactory.EXTRA_VIDEO_URL, videoUrl)
            putString(StreamMediaSourceFactory.EXTRA_AUDIO_URL, audioUrl)
        }

        val notificationArt = details.channelAvatarUrl.ifBlank { DEFAULT_CHANNEL_ART_URI }
        val metadata = MediaMetadata.Builder()
            .setTitle(details.title)
            .setDisplayTitle(details.title)
            .setArtist(details.channelName)
            .setSubtitle(details.channelName)
            .setArtworkUri(Uri.parse(notificationArt))
            .build()

        return MediaItem.Builder()
            .setMediaId(details.url)
            .setUri(primaryUrl)
            .setMediaMetadata(metadata)
            .setRequestMetadata(MediaItem.RequestMetadata.Builder().setExtras(extras).build())
            .build()
    }

    private fun estimateAutoMaxHeight(): Int = playbackGuardian.estimateAutoMaxHeight()

    private fun maybeAdaptiveStepDown() {
        val state = _uiState.value
        val details = state.activeVideo ?: return
        if (!state.isAutoQuality || state.isOffline || state.isAudioOnly || details.isLive) return
        val current = state.selectedQuality ?: return
        if (current.height <= 360) return

        val now = System.currentTimeMillis()
        bufferStallTimestamps.addLast(now)
        while (bufferStallTimestamps.isNotEmpty() && now - bufferStallTimestamps.first() > 12_000L) {
            bufferStallTimestamps.removeFirst()
        }
        if (bufferStallTimestamps.size < 2) return

        val nextLower = details.videoStreams
            .filter { it.height in 240 until current.height }
            .maxByOrNull { it.height }
            ?: return

        bufferStallTimestamps.clear()
        initialLoadCompleted = false
        val pos = _controllerFlow.value?.currentPosition ?: state.positionMs
        val audio = state.selectedAudio ?: details.audioStreams.firstOrNull()
        val mediaItem = buildRemoteMediaItem(
            details = details,
            quality = nextLower,
            audio = audio,
            audioOnly = false
        )
        _uiState.update { it.copy(selectedQuality = nextLower, isAutoQuality = true) }
        enqueueInController(mediaItem, pos)
    }

    private fun pickDefaultQuality(
        options: List<VideoStreamOption>,
        preferredLabel: String = "Auto",
        client: String = PlaybackGuardian.CLIENT_NEWPIPE
    ): VideoStreamOption? {
        if (options.isEmpty()) return null
        val sdrPool = options.filterNot { it.isHdr }.ifEmpty { options }
        val targetHeight = when {
            preferredLabel.startsWith("2160") -> 2160
            preferredLabel.startsWith("1080") -> 1080
            preferredLabel.startsWith("720") -> 720
            preferredLabel.startsWith("480") -> 480
            preferredLabel.equals("Auto", ignoreCase = true) -> estimateAutoMaxHeight()
            else -> null
        }
        if (targetHeight != null) {
            if (preferredLabel.equals("Auto", ignoreCase = true)) {
                return playbackGuardian.chooseHealthiestQuality(client, sdrPool, targetHeight)
            }
            return sdrPool.filter { it.height in 1..targetHeight }.maxByOrNull { it.height }
                ?: sdrPool.minByOrNull { it.height }
                ?: sdrPool.first()
        }
        return sdrPool.firstOrNull { it.height in 720..1080 } ?: sdrPool.first()
    }

    private fun enqueueInController(item: MediaItem, startPositionMs: Long) {
        val controller = _controllerFlow.value
        if (controller == null || !controller.isConnected) {
            pendingMediaItem = item to startPositionMs
            _uiState.update { it.copy(isBuffering = true) }
            ensureConnected()
            return
        }
        startMediaItem(controller, item, startPositionMs)
    }

    private fun startMediaItem(controller: MediaController, item: MediaItem, startPositionMs: Long) {
        runCatching {
            if (startPositionMs == C.TIME_UNSET) {
                controller.setMediaItem(item)
            } else {
                controller.setMediaItem(item, startPositionMs)
            }
            controller.setPlaybackSpeed(_uiState.value.playbackSpeed)
            controller.prepare()
            controller.play()
        }.onSuccess {
            startFailureCount = 0
        }.onFailure { err ->
            startFailureCount++
            if (startFailureCount >= 2) {
                pendingMediaItem = null
                _uiState.update {
                    it.copy(
                        isBuffering = false,
                        isLoadingStream = false,
                        errorMessage = err.localizedMessage ?: "Unable to connect to media player"
                    )
                }
                return@onFailure
            }
            pendingMediaItem = item to startPositionMs
            _controllerFlow.value = null
            controllerFuture = null
            isConnectingController = false
            ensureConnected()
        }
    }

    private fun startProgressTicker() {
        progressTickerJob?.cancel()
        progressTickerJob = scope.launch {
            while (isActive) {
                val controller = _controllerFlow.value
                if (controller != null && controller.isConnected) {
                    val snapshot = runCatching {
                        val pos = controller.currentPosition.coerceAtLeast(0L)
                        val buffered = controller.bufferedPosition.coerceAtLeast(pos)
                        val dur = controller.duration.takeIf { it > 0 } ?: _uiState.value.durationMs
                        Triple(pos, buffered, dur)
                    }.getOrNull()
                    if (snapshot != null) {
                        val (pos, buffered, dur) = snapshot
                        _uiState.update { it.copy(positionMs = pos, bufferedPositionMs = buffered, durationMs = dur) }
                        val now = System.currentTimeMillis()
                        if (now - lastPersistedAtMs >= 5_000L) {
                            lastPersistedAtMs = now
                            persistCurrentPosition(recordSignal = false)
                        }
                    }
                }
                delay(500L)
            }
        }
    }

    private fun persistCurrentPosition(recordSignal: Boolean = false, forceCompleted: Boolean = false) {
        val video = _uiState.value.activeVideo ?: return
        val controller = _controllerFlow.value
        val rawPos = runCatching {
            if (controller != null && controller.isConnected) controller.currentPosition else _uiState.value.positionMs
        }.getOrDefault(_uiState.value.positionMs)
        val pos = if (forceCompleted && video.durationSeconds > 0L) video.durationSeconds * 1000L else rawPos.coerceAtLeast(0L)
        val signalKey = if (recordSignal) {
            val ratio = if (video.durationSeconds > 5L) {
                (pos / 1000.0 / video.durationSeconds.toDouble()).coerceIn(0.0, 1.0)
            } else 0.35
            val tier = when {
                forceCompleted || ratio > 0.70 -> "COMPLETE"
                ratio >= 0.20 -> "PARTIAL"
                else -> "SKIP"
            }
            "${video.url}|$tier"
        } else null
        val shouldEmitSignal = signalKey != null && signalKey != lastRecordedSignalKey
        if (shouldEmitSignal) {
            lastRecordedSignalKey = signalKey
        }
        scope.launch(Dispatchers.IO) {
            if (shouldEmitSignal) {
                runCatching {
                    recommendationEngine.recordWatchSignal(
                        videoUrl = video.url,
                        title = video.title,
                        channelUrl = video.channelUrl,
                        channelName = video.channelName,
                        positionMs = pos,
                        durationSeconds = video.durationSeconds
                    )
                }
            }
            runCatching {
                watchHistoryDao.updatePosition(video.url, pos)
            }
        }
    }

    fun release() {
        progressTickerJob?.cancel()
        streamLoadJob?.cancel()
        heatmapLoadJob?.cancel()
        hdrLoadJob?.cancel()
        stallWatchdogJob?.cancel()
        networkObserverJob?.cancel()
        guardianClearJob?.cancel()
        playbackGuardian.release()
        _controllerFlow.value?.removeListener(playerListener)
        controllerFuture?.let { MediaController.releaseFuture(it) }
        controllerFuture = null
    }

    companion object {
        const val DEFAULT_CHANNEL_ART_URI = "glasstube://channel-emblem"
    }
}
