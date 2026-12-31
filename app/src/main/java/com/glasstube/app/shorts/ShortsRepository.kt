package com.glasstube.app.shorts

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import com.glasstube.app.data.extractor.AudioStreamOption
import com.glasstube.app.data.extractor.AudioTrackPreferences
import com.glasstube.app.data.extractor.ChannelAvatarCache
import com.glasstube.app.data.extractor.CodecSupportHelper
import com.glasstube.app.data.extractor.HttpClientProvider
import com.glasstube.app.data.extractor.OkHttpDownloader
import com.glasstube.app.data.extractor.VideoStreamOption
import com.glasstube.app.data.extractor.YoutubeRepository
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import org.schabi.newpipe.extractor.Page
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.channel.ChannelInfo
import org.schabi.newpipe.extractor.channel.tabs.ChannelTabInfo
import org.schabi.newpipe.extractor.channel.tabs.ChannelTabs
import org.schabi.newpipe.extractor.search.SearchInfo
import org.schabi.newpipe.extractor.stream.StreamInfo
import org.schabi.newpipe.extractor.stream.StreamInfoItem
import org.schabi.newpipe.extractor.stream.StreamType
import java.util.Collections
import java.util.LinkedHashMap
import java.util.concurrent.ConcurrentHashMap

data class ShortItem(
    val videoId: String,
    val watchUrl: String,
    val shortsUrl: String,
    val title: String,
    val channelName: String,
    val channelUrl: String,
    val channelAvatarUrl: String,
    val thumbnailUrl: String,
    val viewCountText: String = "",
    val likeCount: Long = 0L
)

data class ShortStreamSource(
    val videoUrl: String,
    val audioUrl: String? = null,
    val isHls: Boolean = false,
    val userAgent: String = OkHttpDownloader.DEFAULT_USER_AGENT,
    val videoStreams: List<VideoStreamOption> = emptyList(),
    val audioStreams: List<AudioStreamOption> = emptyList(),
    val selectedQuality: VideoStreamOption? = null,
    val selectedAudio: AudioStreamOption? = null,
    val isAutoQuality: Boolean = true
)

data class ShortsFeedBatch(
    val items: List<ShortItem>,
    val searchQueryIndex: Int,
    val searchPage: Page?
)

/**
 * Isolated Shorts data & playback stream engine.
 * Supports personalized home/subscription/history recommendations, deduplicated seen-history
 * filtering, Auto network-aware quality selection, and multi-track audio parsing.
 */
class ShortsRepository(
    context: Context,
    private val youtubeRepository: YoutubeRepository,
    private val authHeadersProvider: (() -> Map<String, String>)? = null
) {
    private val appContext = context.applicationContext
    private val seenPrefs = appContext.getSharedPreferences(PREFS_SEEN_SHORTS, Context.MODE_PRIVATE)
    private val client = HttpClientProvider.sharedClient
    private val streamCache: MutableMap<String, ShortStreamSource> = Collections.synchronizedMap(
        object : LinkedHashMap<String, ShortStreamSource>(32, 0.75f, true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, ShortStreamSource>?): Boolean {
                return size > 40
            }
        }
    )
    private val streamCacheTimestamps = ConcurrentHashMap<String, Long>()
    private val inFlightResolutions = ConcurrentHashMap<String, CompletableDeferred<Result<ShortStreamSource>>>()
    private val resolverScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    @Volatile
    private var regionCode: String = "US"

    fun setContentRegion(code: String) {
        regionCode = code.trim().uppercase().ifBlank { "US" }
    }
    private val seenIdsLock = Any()
    private val seenShortIds = LinkedHashSet<String>().apply {
        seenPrefs.getString(KEY_SEEN_IDS, "").orEmpty()
            .split(',')
            .filter { it.length == 11 }
            .forEach { add(it) }
    }

    fun markShortSeen(videoId: String) {
        if (videoId.length != 11) return
        val snapshot = synchronized(seenIdsLock) {
            seenShortIds.remove(videoId)
            seenShortIds.add(videoId)
            while (seenShortIds.size > MAX_PERSISTED_SEEN) {
                val oldest = seenShortIds.firstOrNull() ?: break
                seenShortIds.remove(oldest)
            }
            seenShortIds.joinToString(",")
        }
        resolverScope.launch {
            runCatching {
                seenPrefs.edit()
                    .putString(KEY_SEEN_IDS, snapshot)
                    .apply()
            }
        }
    }

    private fun seenSnapshot(): Set<String> = synchronized(seenIdsLock) { seenShortIds.toSet() }

    suspend fun fetchShortsFeed(
        queryIndex: Int = 0,
        page: Page? = null,
        personalizedIds: List<String> = emptyList(),
        preferredChannels: List<String> = emptyList(),
        preferredTopics: List<String> = emptyList(),
        excludeIds: Set<String> = emptySet()
    ): ShortsFeedBatch = withContext(Dispatchers.IO) {
        youtubeRepository.ensureInitialized()
        val service = ServiceList.YouTube
        val seenIds = seenSnapshot()
        val blockedIds = excludeIds + seenIds
        val collected = mutableListOf<ShortItem>()

        val personalizedQueries = preferredTopics
            .asSequence()
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .distinct()
            .map { if (it.contains("#shorts", ignoreCase = true)) it else "$it #shorts" }
            .toList()
        val activeQueryPool = if (personalizedQueries.isNotEmpty()) {
            personalizedQueries + SHORTS_TOPICS.take(2)
        } else {
            SHORTS_TOPICS
        }

        // Run personalized IDs, channel Shorts tabs, and search queries concurrently for fast initial load
        val (personalizedItems, channelItems, searchBatch) = coroutineScope {
            val personalizedDeferred = async(Dispatchers.IO) {
                val candidatePersonalized = personalizedIds
                    .asSequence()
                    .filter { it.length == 11 && it !in blockedIds }
                    .distinct()
                    .take(8)
                    .toList()
                if (page != null || candidatePersonalized.isEmpty()) {
                    emptyList()
                } else {
                    withTimeoutOrNull(4_000L) {
                        coroutineScope {
                            val gate = Semaphore(4)
                            candidatePersonalized.map { vid ->
                                async(Dispatchers.IO) {
                                    gate.withPermit { resolvePersonalizedShortCard(vid) }
                                }
                            }.awaitAll().filterNotNull()
                        }
                    }.orEmpty()
                }
            }

            val channelDeferred = async(Dispatchers.IO) {
                val channelPool = if (preferredChannels.isNotEmpty()) {
                    preferredChannels.distinct()
                } else {
                    SHORTS_SEED_CHANNELS
                }
                val channelSliceCount = 2
                if (page != null || channelPool.isEmpty()) {
                    emptyList()
                } else {
                    val pickedChannels = (0 until minOf(channelSliceCount, channelPool.size)).map { offset ->
                        channelPool[(queryIndex * channelSliceCount + offset) % channelPool.size]
                    }
                    withTimeoutOrNull(4_500L) {
                        coroutineScope {
                            val gate = Semaphore(2)
                            pickedChannels.map { channelUrl ->
                                async(Dispatchers.IO) {
                                    gate.withPermit { fetchChannelShortsTab(channelUrl) }
                                }
                            }.awaitAll().flatten()
                        }
                    }.orEmpty()
                }
            }

            val searchDeferred = async(Dispatchers.IO) {
                var wIdx = queryIndex
                var nPage: Page? = page
                var attempts = 0
                val searchCollected = mutableListOf<ShortItem>()

                while (attempts < 2) {
                    val safeIdx = wIdx % activeQueryPool.size
                    val topic = activeQueryPool[safeIdx]
                    val handler = service.searchQHFactory.fromQuery(topic, emptyList(), "")

                    val searchItems = try {
                        if (nPage == null) {
                            val info = SearchInfo.getInfo(service, handler)
                            nPage = info.nextPage
                            info.relatedItems.orEmpty()
                        } else {
                            val more = SearchInfo.getMoreItems(service, handler, nPage)
                            nPage = more.nextPage
                            more.items.orEmpty()
                        }
                    } catch (ce: kotlinx.coroutines.CancellationException) {
                        throw ce
                    } catch (_: Exception) {
                        emptyList()
                    }

                    val streamResults = searchItems.filterIsInstance<StreamInfoItem>()
                        .filterNot {
                            it.streamType == StreamType.LIVE_STREAM ||
                                it.streamType == StreamType.AUDIO_LIVE_STREAM
                        }
                    val strictShorts = streamResults.filter { item ->
                        val rawUrl = item.url.orEmpty()
                        item.isShortFormContent || rawUrl.contains("/shorts/") || item.duration in 1L..95L
                    }
                    val chosenResults = if (strictShorts.isNotEmpty()) {
                        strictShorts
                    } else {
                        streamResults.filter { it.duration in 1L..180L }.take(12)
                    }

                    chosenResults.forEach { item ->
                        mapStreamItemToShort(item, fallbackAvatar = "")?.let { searchCollected += it }
                    }

                    val unseenCount = searchCollected.count { it.videoId !in blockedIds }
                    if (unseenCount >= 5) break
                    wIdx += 1
                    nPage = null
                    attempts++
                }
                Triple(searchCollected, wIdx, nPage)
            }

            Triple(personalizedDeferred.await(), channelDeferred.await(), searchDeferred.await())
        }

        collected += personalizedItems
        collected += channelItems
        collected += searchBatch.first
        val workingIdx = searchBatch.second
        val nextPage = searchBatch.third

        if (collected.isEmpty()) {
            runCatching { fetchHtmlShortsSeed() }
                .getOrDefault(emptyList())
                .let { collected += it }
        }

        val deduped = collected.distinctBy { it.videoId }
        // Exclude already loaded & previously seen Shorts first
        val unseenFresh = deduped.filter { it.videoId !in blockedIds }
        val pool = if (unseenFresh.size >= 4) {
            unseenFresh
        } else {
            // If almost everything was seen previously, still exclude currently queued items
            (unseenFresh + deduped.filter { it.videoId !in excludeIds && it.videoId in seenIds }).distinctBy { it.videoId }
        }

        val finalList = diversifyByChannel(pool)
        if (finalList.isEmpty()) {
            error("Unable to load fresh YouTube Shorts right now. Tap Retry.")
        }

        val nextQueryIdx = if (nextPage == null) (workingIdx + 1) else workingIdx
        ShortsFeedBatch(
            items = finalList,
            searchQueryIndex = nextQueryIdx,
            searchPage = nextPage
        )
    }

    /**
     * Interleaves Shorts so consecutive items do not come from the same creator.
     */
    private fun diversifyByChannel(items: List<ShortItem>): List<ShortItem> {
        if (items.size <= 2) return items
        val remaining = items.shuffled().toMutableList()
        val ordered = mutableListOf<ShortItem>()
        var lastChannel = ""
        while (remaining.isNotEmpty()) {
            val pickIdx = remaining.indexOfFirst {
                val key = it.channelUrl.ifBlank { it.channelName }
                key.isNotBlank() && !key.equals(lastChannel, ignoreCase = true)
            }.takeIf { it >= 0 } ?: 0
            val picked = remaining.removeAt(pickIdx)
            ordered += picked
            lastChannel = picked.channelUrl.ifBlank { picked.channelName }
        }
        return ordered
    }

    private fun resolvePersonalizedShortCard(videoId: String): ShortItem? {
        return try {
            val vr = runCatching {
                executeInnertubePlayerWithMeta(
                    req = buildVrRequest(videoId),
                    ua = VR_UA,
                    videoId = videoId
                )
            }.getOrNull()?.takeIf { it.second != null }

            val picked = vr ?: runCatching {
                executeInnertubePlayerWithMeta(
                    req = buildIosRequest(videoId),
                    ua = IOS_UA,
                    videoId = videoId
                )
            }.getOrNull()?.takeIf { it.second != null } ?: return null

            val (item, source) = picked
            if (source != null) {
                streamCache[videoId] = source
                streamCacheTimestamps[videoId] = System.currentTimeMillis()
            }
            item
        } catch (ce: kotlinx.coroutines.CancellationException) {
            throw ce
        } catch (_: Exception) {
            null
        }
    }

    private fun fetchChannelShortsTab(channelUrl: String): List<ShortItem> {
        return runCatching {
            val service = ServiceList.YouTube
            val channelInfo = ChannelInfo.getInfo(service, channelUrl)
            val channelAvatar = channelInfo.avatars.maxByOrNull { it.height }?.url.orEmpty()
            ChannelAvatarCache.put(channelInfo.url.ifBlank { channelUrl }, channelAvatar)
            val shortsTab = channelInfo.tabs.orEmpty().firstOrNull { tab ->
                tab.contentFilters.contains(ChannelTabs.SHORTS)
            } ?: return@runCatching emptyList()

            val tabInfo = ChannelTabInfo.getInfo(service, shortsTab)
            tabInfo.relatedItems.orEmpty()
                .filterIsInstance<StreamInfoItem>()
                .take(14)
                .mapNotNull { item ->
                    mapStreamItemToShort(
                        item = item,
                        fallbackAvatar = channelAvatar,
                        fallbackChannelName = channelInfo.name.orEmpty(),
                        fallbackChannelUrl = channelInfo.url.ifBlank { channelUrl }
                    )
                }
        }.getOrDefault(emptyList())
    }

    private fun mapStreamItemToShort(
        item: StreamInfoItem,
        fallbackAvatar: String,
        fallbackChannelName: String = "",
        fallbackChannelUrl: String = ""
    ): ShortItem? {
        val rawUrl = item.url.orEmpty()
        val id = extractVideoId(rawUrl) ?: return null
        val channelUrl = item.uploaderUrl.orEmpty().ifBlank { fallbackChannelUrl }
        val rawAvatar = item.uploaderAvatars.maxByOrNull { it.height }?.url.orEmpty()
        val avatar = rawAvatar.ifBlank { fallbackAvatar }.ifBlank { ChannelAvatarCache.get(channelUrl) }
        if (avatar.isNotBlank() && channelUrl.isNotBlank()) {
            ChannelAvatarCache.put(channelUrl, avatar)
        }
        val thumb = item.thumbnails.maxByOrNull { it.width.coerceAtLeast(0).toLong() * it.height.coerceAtLeast(0).toLong() }?.url
            ?: "https://i.ytimg.com/vi/$id/maxresdefault.jpg"
        return ShortItem(
            videoId = id,
            watchUrl = "https://www.youtube.com/watch?v=$id",
            shortsUrl = "https://www.youtube.com/shorts/$id",
            title = item.name.orEmpty().ifBlank { "YouTube Short" },
            channelName = item.uploaderName.orEmpty().ifBlank { fallbackChannelName }.ifBlank { "Creator" },
            channelUrl = channelUrl,
            channelAvatarUrl = avatar,
            thumbnailUrl = thumb
        )
    }

    suspend fun resolveShortStream(
        videoId: String,
        preferredAudioCode: String = "default"
    ): Result<ShortStreamSource> {
        val now = System.currentTimeMillis()
        val cachedAt = streamCacheTimestamps[videoId] ?: 0L
        if (now - cachedAt < STREAM_CACHE_TTL_MS) {
            streamCache[videoId]?.let { cached ->
                return Result.success(applyPreferredAudio(cached, preferredAudioCode))
            }
        } else {
            streamCache.remove(videoId)
            streamCacheTimestamps.remove(videoId)
        }

        val deferred = inFlightResolutions.computeIfAbsent(videoId) {
            val d = CompletableDeferred<Result<ShortStreamSource>>()
            resolverScope.launch {
                try {
                    val resolvedResult = runCatching {
                        val errors = mutableListOf<String>()

                        // Fast path 1: ANDROID_VR Innertube JSON (~150-350ms)
                        val vr = executeInnertubePlayerWithError(buildVrRequest(videoId), VR_UA)
                        vr.first?.let { return@runCatching it }
                        errors += "VR: ${vr.second ?: "no streams"}"

                        // Fast path 2: IOS Innertube JSON (~150-350ms fallback)
                        val ios = executeInnertubePlayerWithError(buildIosRequest(videoId), IOS_UA)
                        ios.first?.let { return@runCatching it }
                        errors += "IOS: ${ios.second ?: "no streams"}"

                        // Fast path 3: ANDROID Innertube JSON fallback
                        val android = executeInnertubePlayerWithError(buildAndroidRequest(videoId), ANDROID_UA)
                        android.first?.let { return@runCatching it }
                        errors += "ANDROID: ${android.second ?: "no streams"}"

                        // Fast path 4: Anonymous NewPipe HTML/JS extraction
                        val npAnon = runCatching { resolveViaNewPipeWatch(videoId, emptyMap()) }
                        npAnon.getOrNull()?.let { return@runCatching it }
                        errors += "NP: ${summarizeShortError(npAnon.exceptionOrNull())}"

                        // Authenticated fallback using saved YouTube WebView cookies + SAPISIDHASH
                        val authHeaders = runCatching { authHeadersProvider?.invoke().orEmpty() }.getOrDefault(emptyMap())
                        if (authHeaders.isNotEmpty()) {
                            val (liveApiKey, liveWebVersion) = youtubeRepository.getWebClientConfig()
                            for (clientName in listOf("WEB", "MWEB", "TVHTML5")) {
                                val (req, ua) = buildBrowserAuthRequest(videoId, clientName, liveApiKey, liveWebVersion, authHeaders)
                                val authRes = executeInnertubePlayerWithError(req, ua)
                                authRes.first?.let { return@runCatching it }
                                errors += "${clientName}_AUTH: ${authRes.second ?: "no streams"}"
                            }
                            val npAuth = runCatching { resolveViaNewPipeWatch(videoId, authHeaders) }
                            npAuth.getOrNull()?.let { return@runCatching it }
                            errors += "NP_AUTH: ${summarizeShortError(npAuth.exceptionOrNull())}"
                        } else {
                            errors += "AUTH: no saved login cookies"
                        }

                        error("Short unavailable (${errors.joinToString(" | ")})")
                    }
                    resolvedResult.onSuccess {
                        streamCache[videoId] = it
                        streamCacheTimestamps[videoId] = System.currentTimeMillis()
                    }
                    d.complete(resolvedResult)
                } catch (t: Throwable) {
                    if (!d.isCompleted) {
                        d.complete(Result.failure(t))
                    }
                } finally {
                    if (!d.isCompleted) {
                        d.complete(Result.failure(IllegalStateException("Short stream resolution aborted")))
                    }
                    inFlightResolutions.remove(videoId, d)
                }
            }
            d
        }

        return deferred.await().map { applyPreferredAudio(it, preferredAudioCode) }
    }

    fun applyPreferredAudio(
        source: ShortStreamSource,
        preferredAudioCode: String
    ): ShortStreamSource {
        if (source.audioStreams.isEmpty()) return source
        val pickedAudio = AudioTrackPreferences.pickPreferredTrack(
            source.audioStreams,
            preferredAudioCode
        ) ?: return source
        val currentQuality = source.selectedQuality
        val upgradedVideo = if (
            currentQuality != null &&
            !currentQuality.isVideoOnly &&
            pickedAudio.id != source.selectedAudio?.id
        ) {
            source.videoStreams.firstOrNull { it.isVideoOnly && it.height == currentQuality.height }
                ?: source.videoStreams.firstOrNull { it.isVideoOnly }
                ?: currentQuality
        } else {
            currentQuality
        }
        return source.copy(
            selectedQuality = upgradedVideo,
            selectedAudio = pickedAudio,
            audioUrl = if (upgradedVideo?.isVideoOnly != false) pickedAudio.url else source.audioUrl
        )
    }

    fun invalidateCachedStream(videoId: String) {
        streamCache.remove(videoId)
        streamCacheTimestamps.remove(videoId)
    }

    fun clearStreamCache() {
        streamCache.clear()
        streamCacheTimestamps.clear()
    }

    fun pickAutoQualityOption(options: List<VideoStreamOption>): VideoStreamOption? {
        if (options.isEmpty()) return null
        val maxH = estimateAutoMaxHeight()
        val sdrPool = options.filterNot { it.isHdr }.ifEmpty { options }
        val hwPool = sdrPool.filter { CodecSupportHelper.codecPriority(it.codec) >= 3 }.ifEmpty { sdrPool }
        return hwPool.filter { it.height in 1..maxH }.maxByOrNull { it.height }
            ?: hwPool.minByOrNull { it.height }
            ?: sdrPool.firstOrNull()
    }

    private fun estimateAutoMaxHeight(): Int {
        val cm = appContext.getSystemService(ConnectivityManager::class.java)
        val caps = cm?.activeNetwork?.let { cm.getNetworkCapabilities(it) }
        val downKbps = caps?.linkDownstreamBandwidthKbps ?: 0
        val isWifiOrEth = caps?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true ||
            caps?.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) == true
        val isUnmetered = caps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED) == true

        return if (isWifiOrEth || isUnmetered) {
            when {
                downKbps >= 20_000 -> 1080
                downKbps >= 6_000 -> 720
                downKbps > 0 -> 480
                else -> 1080
            }
        } else {
            when {
                downKbps >= 14_000 -> 720
                downKbps >= 3_500 -> 480
                downKbps > 0 -> 360
                else -> 480
            }
        }
    }

    private fun summarizeShortError(t: Throwable?): String {
        if (t == null) return "no streams"
        val cls = t.javaClass.simpleName
        val msg = t.message.orEmpty().trim()
        return when {
            cls.contains("SignInConfirmNotBot", ignoreCase = true) ||
                msg.contains("not a bot", ignoreCase = true) ||
                msg.contains("a bot", ignoreCase = true) -> "LOGIN_REQUIRED (bot check)"
            msg.isNotBlank() -> "$cls: ${msg.replace('\n', ' ').take(56)}"
            else -> cls
        }
    }

    private fun resolveViaNewPipeWatch(videoId: String, authHeaders: Map<String, String>): ShortStreamSource {
        youtubeRepository.ensureInitialized()
        val watchUrl = "https://www.youtube.com/watch?v=$videoId"
        val info = if (authHeaders.isNotEmpty()) {
            youtubeRepository.downloader.withYoutubeAuthHeaders(authHeaders) {
                StreamInfo.getInfo(ServiceList.YouTube, watchUrl)
            }
        } else {
            StreamInfo.getInfo(ServiceList.YouTube, watchUrl)
        }

        val audioOptions = info.audioStreams.orEmpty()
            .filter { it.isUrl && it.content.isNotBlank() }
            .map { stream ->
                val formatName = stream.format?.name ?: "M4A"
                val mimeType = stream.format?.mimeType ?: "audio/mp4"
                AudioStreamOption(
                    id = "${stream.itag}_${stream.audioTrackId.orEmpty()}_${stream.averageBitrate}",
                    bitrateKbps = stream.averageBitrate.coerceAtLeast(0),
                    formatName = formatName,
                    mimeType = mimeType,
                    url = stream.content,
                    trackId = stream.audioTrackId,
                    trackName = stream.audioTrackName,
                    localeCode = stream.audioLocale?.toLanguageTag(),
                    trackType = stream.audioTrackType?.name
                )
            }
            .sortedWith(
                compareBy<AudioStreamOption> {
                    when (it.trackType) {
                        "ORIGINAL" -> 0
                        null -> 1
                        "DUBBED" -> 2
                        else -> 3
                    }
                }
                    .thenByDescending { it.formatName.contains("M4A", ignoreCase = true) }
                    .thenByDescending { it.bitrateKbps }
            )
            .distinctBy { it.trackKey }

        val videoOptionsRaw = (info.videoOnlyStreams.orEmpty() + info.videoStreams.orEmpty())
            .filter { it.isUrl && it.content.isNotBlank() }
            .mapNotNull { stream ->
                val res = stream.resolution.orEmpty()
                val height = Regex("(\\d+)").find(res)?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 0
                val codec = stream.codec.orEmpty()
                val isHdr = CodecSupportHelper.isHdrStream(stream.itag, codec, res)
                if (isHdr && (!CodecSupportHelper.canPlayHdr() || !CodecSupportHelper.hdrCodecSupported(codec))) {
                    return@mapNotNull null
                }
                if (!isHdr && codec.contains("av01", ignoreCase = true) && !CodecSupportHelper.hasHardwareAv1) {
                    return@mapNotNull null
                }
                val rawFormat = stream.format?.name ?: "MP4"
                val readableCodec = CodecSupportHelper.readableCodec(codec, rawFormat)
                val label = res.ifBlank { if (height > 0) "${height}p" else "Auto" }
                VideoStreamOption(
                    id = "${stream.itag}_${stream.isVideoOnly}_$label",
                    qualityLabel = label,
                    height = height,
                    fps = stream.fps,
                    formatName = readableCodec,
                    codec = codec,
                    mimeType = stream.format?.mimeType ?: "video/mp4",
                    url = stream.content,
                    isVideoOnly = stream.isVideoOnly,
                    bitrate = stream.bitrate,
                    isHdr = isHdr
                )
            }
        val videoOptions = (if (audioOptions.isEmpty() && videoOptionsRaw.any { !it.isVideoOnly }) {
            videoOptionsRaw.filter { !it.isVideoOnly }
        } else {
            videoOptionsRaw
        })
            .sortedWith(
                compareByDescending<VideoStreamOption> { CodecSupportHelper.codecPriority(it.codec) >= 3 }
                    .thenByDescending { it.height in 1..1080 }
                    .thenByDescending { it.height }
                    .thenByDescending { if (audioOptions.size > 1) it.isVideoOnly else !it.isVideoOnly }
                    .thenByDescending { CodecSupportHelper.codecPriority(it.codec) }
                    .thenByDescending { it.bitrate }
            )
            .distinctBy { it.qualityLabel }

        val pickedVideo = pickAutoQualityOption(videoOptions)
        val pickedAudio = audioOptions.firstOrNull()

        if (pickedVideo != null) {
            return ShortStreamSource(
                videoUrl = pickedVideo.url,
                audioUrl = if (pickedVideo.isVideoOnly) pickedAudio?.url else null,
                isHls = false,
                userAgent = OkHttpDownloader.DEFAULT_USER_AGENT,
                videoStreams = videoOptions,
                audioStreams = audioOptions,
                selectedQuality = pickedVideo,
                selectedAudio = pickedAudio,
                isAutoQuality = true
            )
        }

        val hls = info.hlsUrl
        if (!hls.isNullOrBlank()) {
            return ShortStreamSource(
                videoUrl = hls,
                audioUrl = null,
                isHls = true,
                userAgent = OkHttpDownloader.DEFAULT_USER_AGENT,
                videoStreams = videoOptions,
                audioStreams = audioOptions,
                selectedAudio = pickedAudio,
                isAutoQuality = true
            )
        }

        error("No playable Short stream found")
    }

    private fun resolveViaInnertubeIos(videoId: String): ShortStreamSource? {
        return executeInnertubePlayer(buildIosRequest(videoId), IOS_UA)
    }

    private fun resolveViaInnertubeVr(videoId: String): ShortStreamSource? {
        return executeInnertubePlayer(buildVrRequest(videoId), VR_UA)
    }

    private fun buildIosRequest(videoId: String): Request {
        val body = JSONObject().apply {
            put("videoId", videoId)
            put("contentCheckOk", true)
            put("racyCheckOk", true)
            put(
                "context",
                JSONObject().put(
                    "client",
                    JSONObject()
                        .put("clientName", "IOS")
                        .put("clientVersion", "20.10.4")
                        .put("deviceMake", "Apple")
                        .put("deviceModel", "iPhone16,2")
                        .put("osName", "iPhone")
                        .put("osVersion", "18.3.2.22D82")
                        .put("hl", "en")
                        .put("gl", regionCode)
                )
            )
        }
        return Request.Builder()
            .url("https://www.youtube.com/youtubei/v1/player?prettyPrint=false")
            .post(body.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
            .header("User-Agent", IOS_UA)
            .header("Content-Type", "application/json")
            .header("X-YouTube-Client-Name", "5")
            .header("X-YouTube-Client-Version", "20.10.4")
            .build()
    }

    private fun buildVrRequest(videoId: String): Request {
        val body = JSONObject().apply {
            put("videoId", videoId)
            put("contentCheckOk", true)
            put("racyCheckOk", true)
            put(
                "context",
                JSONObject().put(
                    "client",
                    JSONObject()
                        .put("clientName", "ANDROID_VR")
                        .put("clientVersion", "1.61.48")
                        .put("androidSdkVersion", 32)
                        .put("hl", "en")
                        .put("gl", regionCode)
                )
            )
        }
        return Request.Builder()
            .url("https://www.youtube.com/youtubei/v1/player?prettyPrint=false")
            .post(body.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
            .header("User-Agent", VR_UA)
            .header("Content-Type", "application/json")
            .header("X-YouTube-Client-Name", "28")
            .header("X-YouTube-Client-Version", "1.61.48")
            .build()
    }

    private fun buildAndroidRequest(videoId: String): Request {
        val body = JSONObject().apply {
            put("videoId", videoId)
            put("contentCheckOk", true)
            put("racyCheckOk", true)
            put(
                "context",
                JSONObject().put(
                    "client",
                    JSONObject()
                        .put("clientName", "ANDROID")
                        .put("clientVersion", "20.10.38")
                        .put("androidSdkVersion", 34)
                        .put("hl", "en")
                        .put("gl", regionCode)
                )
            )
        }
        return Request.Builder()
            .url("https://www.youtube.com/youtubei/v1/player?prettyPrint=false")
            .post(body.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
            .header("User-Agent", ANDROID_UA)
            .header("Content-Type", "application/json")
            .header("X-YouTube-Client-Name", "3")
            .header("X-YouTube-Client-Version", "20.10.38")
            .build()
    }

    private fun buildBrowserAuthRequest(
        videoId: String,
        clientName: String,
        liveApiKey: String?,
        liveWebVersion: String,
        authHeaders: Map<String, String>
    ): Pair<Request, String> {
        val origin: String
        val clientVer: String
        val clientId: String
        val ua: String
        when (clientName) {
            "MWEB" -> {
                origin = "https://m.youtube.com"
                clientVer = "2.20250320.01.00"
                clientId = "2"
                ua = "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/134.0.0.0 Mobile Safari/537.36"
            }
            "TVHTML5" -> {
                origin = "https://www.youtube.com"
                clientVer = "7.20250319.10.00"
                clientId = "7"
                ua = "Mozilla/5.0 (ChromiumStylePlatform) Cobalt/Version"
            }
            else -> {
                origin = "https://www.youtube.com"
                clientVer = liveWebVersion
                clientId = "1"
                ua = OkHttpDownloader.DEFAULT_USER_AGENT
            }
        }
        val body = JSONObject().apply {
            put("videoId", videoId)
            put("contentCheckOk", true)
            put("racyCheckOk", true)
            put(
                "context",
                JSONObject().put(
                    "client",
                    JSONObject()
                        .put("clientName", clientName)
                        .put("clientVersion", clientVer)
                        .put("hl", "en")
                        .put("gl", regionCode)
                )
            )
        }
        val url = if (!liveApiKey.isNullOrBlank()) {
            "$origin/youtubei/v1/player?key=$liveApiKey&prettyPrint=false"
        } else {
            "$origin/youtubei/v1/player?prettyPrint=false"
        }
        val builder = Request.Builder()
            .url(url)
            .post(body.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
            .header("User-Agent", ua)
            .header("Content-Type", "application/json")
            .header("Origin", "https://www.youtube.com")
            .header("Referer", "$origin/watch?v=$videoId")
            .header("X-Origin", "https://www.youtube.com")
            .header("X-YouTube-Client-Name", clientId)
            .header("X-YouTube-Client-Version", clientVer)
        authHeaders.forEach { (k, v) ->
            if (v.isNotBlank()) builder.header(k, v)
        }
        return builder.build() to ua
    }

    private fun executeInnertubePlayerWithError(req: Request, ua: String): Pair<ShortStreamSource?, String?> {
        val json = try {
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return null to "HTTP ${resp.code}"
                val text = resp.body.string()
                if (text.isBlank()) return null to "empty body"
                JSONObject(text)
            }
        } catch (t: Throwable) {
            return null to summarizeShortError(t)
        }
        val ps = json.optJSONObject("playabilityStatus")
        val status = ps?.optString("status").orEmpty()
        if (status.isNotBlank() && !status.equals("OK", ignoreCase = true)) {
            val reason = ps?.optString("reason").orEmpty().trim().take(56)
            return null to (if (reason.isNotBlank()) "$status: $reason" else status)
        }
        val source = parseInnertubeStreamingData(json, ua)
        return if (source != null) {
            source to null
        } else {
            val sd = json.optJSONObject("streamingData")
            var ciphers = 0
            sd?.optJSONArray("formats")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    if (o.optString("url").isBlank() && (o.has("signatureCipher") || o.has("cipher"))) ciphers++
                }
            }
            sd?.optJSONArray("adaptiveFormats")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    if (o.optString("url").isBlank() && (o.has("signatureCipher") || o.has("cipher"))) ciphers++
                }
            }
            null to (if (ciphers > 0) "cipher-only ($ciphers)" else "no direct urls")
        }
    }

    private fun executeInnertubePlayer(req: Request, ua: String): ShortStreamSource? {
        return executeInnertubePlayerWithError(req, ua).first
    }

    private fun executeInnertubePlayerWithMeta(
        req: Request,
        ua: String,
        videoId: String
    ): Pair<ShortItem, ShortStreamSource?>? {
        val json = client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return null
            val text = resp.body?.string().orEmpty()
            if (text.isBlank()) null else JSONObject(text)
        } ?: return null

        val details = json.optJSONObject("videoDetails") ?: return null
        val vid = details.optString("videoId").ifBlank { videoId }
        val title = details.optString("title").ifBlank { "YouTube Short" }
        val author = details.optString("author").ifBlank { "Creator" }
        val channelId = details.optString("channelId")
        val channelUrl = if (channelId.isNotBlank()) "https://www.youtube.com/channel/$channelId" else ""
        val thumbArr = details.optJSONObject("thumbnail")?.optJSONArray("thumbnails")
        val thumb = (0 until (thumbArr?.length() ?: 0))
            .mapNotNull { thumbArr?.optJSONObject(it) }
            .maxByOrNull { it.optLong("width", 0L) * it.optLong("height", 0L) }
            ?.optString("url")
            ?: "https://i.ytimg.com/vi/$vid/maxresdefault.jpg"
        val avatar = if (channelUrl.isNotBlank()) ChannelAvatarCache.get(channelUrl) else ""

        val item = ShortItem(
            videoId = vid,
            watchUrl = "https://www.youtube.com/watch?v=$vid",
            shortsUrl = "https://www.youtube.com/shorts/$vid",
            title = title,
            channelName = author,
            channelUrl = channelUrl,
            channelAvatarUrl = avatar,
            thumbnailUrl = thumb
        )
        val source = parseInnertubeStreamingData(json, ua)
        return item to source
    }

    private fun parseInnertubeStreamingData(json: JSONObject, ua: String): ShortStreamSource? {
        val streamingData = json.optJSONObject("streamingData") ?: return null
        val videoRaw = mutableListOf<VideoStreamOption>()
        val audioRaw = mutableListOf<AudioStreamOption>()

        fun parseFormatObj(f: JSONObject, isVideoOnly: Boolean) {
            val url = f.optString("url")
            if (url.isBlank()) return
            val itag = f.optInt("itag", 0)
            val mime = f.optString("mimeType")
            val codecs = Regex("""codecs="([^"]+)"""").find(mime)?.groupValues?.getOrNull(1).orEmpty()
            val cleanMime = mime.substringBefore(';').trim()
            val bitrate = f.optInt("bitrate", 0)

            if (cleanMime.startsWith("video/")) {
                val h = f.optInt("height", 0)
                val fps = f.optInt("fps", 30)
                val label = f.optString("qualityLabel").ifBlank {
                    if (h > 0) "${h}p" else "Auto"
                }
                val transfer = f.optJSONObject("colorInfo")?.optString("transferCharacteristics").orEmpty()
                val isHdr = CodecSupportHelper.isHdrStream(itag, codecs, label, transfer)
                if (isHdr && (!CodecSupportHelper.canPlayHdr() || !CodecSupportHelper.hdrCodecSupported(codecs))) {
                    return
                }
                if (!isHdr && (codecs.contains("av01", ignoreCase = true) || mime.contains("av01", ignoreCase = true)) && !CodecSupportHelper.hasHardwareAv1) {
                    return
                }
                val rawFormat = if (cleanMime.contains("webm")) "WebM" else "MP4"
                val readableCodec = CodecSupportHelper.readableCodec(codecs, rawFormat)
                videoRaw += VideoStreamOption(
                    id = "${itag}_${isVideoOnly}_$label",
                    qualityLabel = label,
                    height = h,
                    fps = fps,
                    formatName = readableCodec,
                    codec = codecs,
                    mimeType = cleanMime.ifBlank { "video/mp4" },
                    url = url,
                    isVideoOnly = isVideoOnly,
                    bitrate = bitrate,
                    isHdr = isHdr
                )
            } else if (cleanMime.startsWith("audio/")) {
                val trackObj = f.optJSONObject("audioTrack")
                val trackName = trackObj?.optString("displayName")?.takeIf { it.isNotBlank() }
                val trackId = trackObj?.optString("id")?.takeIf { it.isNotBlank() }
                val isDefault = trackObj?.optBoolean("audioIsDefault") == true
                val locale = trackId?.substringBefore('.')?.takeIf { it.length in 2..8 }
                val trackType = when {
                    isDefault || trackName?.contains("original", ignoreCase = true) == true -> "ORIGINAL"
                    trackName != null -> "DUBBED"
                    else -> null
                }
                val formatName = if (cleanMime.contains("webm")) "Opus" else "M4A"
                audioRaw += AudioStreamOption(
                    id = "${itag}_${trackId.orEmpty()}_$bitrate",
                    bitrateKbps = (bitrate / 1000).coerceAtLeast(0),
                    formatName = formatName,
                    mimeType = cleanMime.ifBlank { "audio/mp4" },
                    url = url,
                    trackId = trackId,
                    trackName = trackName,
                    localeCode = locale,
                    trackType = trackType
                )
            }
        }

        val formats = streamingData.optJSONArray("formats")
        if (formats != null) {
            for (i in 0 until formats.length()) {
                formats.optJSONObject(i)?.let { parseFormatObj(it, isVideoOnly = false) }
            }
        }
        val adaptive = streamingData.optJSONArray("adaptiveFormats")
        if (adaptive != null) {
            for (i in 0 until adaptive.length()) {
                adaptive.optJSONObject(i)?.let { parseFormatObj(it, isVideoOnly = true) }
            }
        }

        val audioOptions = audioRaw
            .sortedWith(
                compareBy<AudioStreamOption> {
                    when (it.trackType) {
                        "ORIGINAL" -> 0
                        null -> 1
                        "DUBBED" -> 2
                        else -> 3
                    }
                }
                    .thenByDescending { it.formatName.contains("M4A", ignoreCase = true) }
                    .thenByDescending { it.bitrateKbps }
            )
            .distinctBy { it.trackKey }

        val videoOptions = (if (audioOptions.isEmpty() && videoRaw.any { !it.isVideoOnly }) {
            videoRaw.filter { !it.isVideoOnly }
        } else {
            videoRaw
        })
            .sortedWith(
                compareByDescending<VideoStreamOption> { CodecSupportHelper.codecPriority(it.codec) >= 3 }
                    .thenByDescending { it.height in 1..1080 }
                    .thenByDescending { it.height }
                    .thenByDescending { if (audioOptions.size > 1) it.isVideoOnly else !it.isVideoOnly }
                    .thenByDescending { CodecSupportHelper.codecPriority(it.codec) }
                    .thenByDescending { it.bitrate }
            )
            .distinctBy { it.qualityLabel }

        val pickedVideo = pickAutoQualityOption(videoOptions)
        val pickedAudio = audioOptions.firstOrNull()
        if (pickedVideo != null) {
            return ShortStreamSource(
                videoUrl = pickedVideo.url,
                audioUrl = if (pickedVideo.isVideoOnly) pickedAudio?.url else null,
                isHls = false,
                userAgent = ua,
                videoStreams = videoOptions,
                audioStreams = audioOptions,
                selectedQuality = pickedVideo,
                selectedAudio = pickedAudio,
                isAutoQuality = true
            )
        }

        val hls = streamingData.optString("hlsManifestUrl")
        if (hls.isNotBlank()) {
            return ShortStreamSource(
                videoUrl = hls,
                audioUrl = null,
                isHls = true,
                userAgent = ua,
                videoStreams = videoOptions,
                audioStreams = audioOptions,
                selectedAudio = pickedAudio,
                isAutoQuality = true
            )
        }
        return null
    }

    private fun fetchHtmlShortsSeed(): List<ShortItem> {
        val req = Request.Builder()
            .url("https://www.youtube.com/shorts")
            .header("User-Agent", OkHttpDownloader.DEFAULT_USER_AGENT)
            .header("Accept-Language", "en-US,en;q=0.9")
            .build()
        val (finalUrl, html) = client.newCall(req).execute().use { resp ->
            val u = resp.request.url.toString()
            val body = resp.body?.string().orEmpty()
            u to body
        }
        val out = mutableListOf<ShortItem>()
        extractVideoId(finalUrl)?.let { vid ->
            out += ShortItem(
                videoId = vid,
                watchUrl = "https://www.youtube.com/watch?v=$vid",
                shortsUrl = "https://www.youtube.com/shorts/$vid",
                title = "YouTube Short",
                channelName = "YouTube Shorts",
                channelUrl = "",
                channelAvatarUrl = "",
                thumbnailUrl = "https://i.ytimg.com/vi/$vid/hqdefault.jpg"
            )
        }
        Regex(""""videoId":"([A-Za-z0-9_-]{11})"""").findAll(html).take(15).forEach { m ->
            val vid = m.groupValues[1]
            out += ShortItem(
                videoId = vid,
                watchUrl = "https://www.youtube.com/watch?v=$vid",
                shortsUrl = "https://www.youtube.com/shorts/$vid",
                title = "YouTube Short",
                channelName = "YouTube Shorts",
                channelUrl = "",
                channelAvatarUrl = "",
                thumbnailUrl = "https://i.ytimg.com/vi/$vid/hqdefault.jpg"
            )
        }
        return out.distinctBy { it.videoId }
    }

    companion object {
        private const val PREFS_SEEN_SHORTS = "shorts_history_prefs"
        private const val KEY_SEEN_IDS = "seen_ids_csv"
        private const val MAX_PERSISTED_SEEN = 350
        private const val STREAM_CACHE_TTL_MS = 15L * 60L * 1000L

        private const val IOS_UA =
            "com.google.ios.youtube/20.10.4 (iPhone16,2; U; CPU iOS 18_3_2 like Mac OS X;)"
        private const val VR_UA =
            "com.google.android.apps.youtube.vr.oculus/1.61.48 (Linux; U; Android 12L; eureka-user Build/SQ3A.220605.009.A1) gzip"
        private const val ANDROID_UA =
            "com.google.android.youtube/20.10.38 (Linux; U; Android 14; en_US) gzip"

        private val SHORTS_SEED_CHANNELS = listOf(
            "https://www.youtube.com/@YouTube",
            "https://www.youtube.com/@ZachKing",
            "https://www.youtube.com/@MarkRober",
            "https://www.youtube.com/@DanielLaBelle",
            "https://www.youtube.com/@MKBHD",
            "https://www.youtube.com/@kurzgesagt",
            "https://www.youtube.com/@MrBeast",
            "https://www.youtube.com/@Veritasium"
        )

        private val SHORTS_TOPICS = listOf(
            "#shorts",
            "#shorts trending",
            "#shorts science tech",
            "#shorts music",
            "#shorts gaming",
            "#shorts amazing"
        )

        fun extractVideoId(url: String): String? {
            if (url.isBlank()) return null
            val uri = runCatching { Uri.parse(url) }.getOrNull() ?: return null
            uri.getQueryParameter("v")?.takeIf { it.isNotBlank() }?.let { return it }
            val segments = uri.pathSegments
            val idx = segments.indexOf("shorts")
            if (idx >= 0 && idx + 1 < segments.size) {
                return segments[idx + 1].takeIf { it.isNotBlank() }
            }
            return null
        }
    }
}
