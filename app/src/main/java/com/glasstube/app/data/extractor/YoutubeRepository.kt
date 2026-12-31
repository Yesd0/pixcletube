package com.glasstube.app.data.extractor

import com.glasstube.app.data.local.SearchHistoryEntity
import com.glasstube.app.data.local.SubscriptionEntity
import com.glasstube.app.data.local.WatchHistoryEntity
import com.glasstube.app.shorts.ShortItem
import com.glasstube.app.shorts.ShortsRepository
import com.glasstube.app.util.TextCleaner
import com.glasstube.app.util.VideoCode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import org.schabi.newpipe.extractor.Image
import org.schabi.newpipe.extractor.InfoItem
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.Page
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.channel.ChannelInfo
import org.schabi.newpipe.extractor.channel.ChannelInfoItem
import org.schabi.newpipe.extractor.channel.tabs.ChannelTabInfo
import org.schabi.newpipe.extractor.channel.tabs.ChannelTabs
import org.schabi.newpipe.extractor.comments.CommentsInfo
import org.schabi.newpipe.extractor.comments.CommentsInfoItem
import org.schabi.newpipe.extractor.kiosk.KioskInfo
import org.schabi.newpipe.extractor.linkhandler.ListLinkHandler
import org.schabi.newpipe.extractor.localization.ContentCountry
import org.schabi.newpipe.extractor.localization.Localization
import org.schabi.newpipe.extractor.search.SearchInfo
import org.schabi.newpipe.extractor.stream.AudioStream
import org.schabi.newpipe.extractor.stream.StreamInfo
import org.schabi.newpipe.extractor.stream.StreamInfoItem
import org.schabi.newpipe.extractor.stream.StreamType
import org.schabi.newpipe.extractor.stream.VideoStream
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Fetches YouTube feeds, search suggestions, personalized recommendations,
 * video streams, and channel data via NewPipeExtractor.
 */
class YoutubeRepository(
    val downloader: OkHttpDownloader = OkHttpDownloader(),
    private val authHeadersProvider: (() -> Map<String, String>)? = null,
    private val webConfigProvider: (() -> Pair<String?, String>)? = null
) {
    private val initialized = AtomicBoolean(false)
    @Volatile
    private var currentRegionCode: String = "US"

    fun ensureInitialized() {
        if (initialized.compareAndSet(false, true)) {
            NewPipe.init(downloader, Localization("en", currentRegionCode), ContentCountry(currentRegionCode))
        }
    }

    fun setContentRegion(regionCode: String) {
        val clean = regionCode.trim().uppercase().ifBlank { "US" }
        currentRegionCode = clean
        ensureInitialized()
        NewPipe.setPreferredContentCountry(ContentCountry(clean))
        NewPipe.setPreferredLocalization(Localization("en", clean))
    }

    suspend fun fetchSearchSuggestions(query: String): List<String> = withContext(Dispatchers.IO) {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return@withContext emptyList()
        ensureInitialized()
        runCatching {
            ServiceList.YouTube.suggestionExtractor.suggestionList(trimmed)
                .filter { it.isNotBlank() }
                .distinct()
                .take(10)
        }.getOrDefault(emptyList())
    }

    suspend fun fetchRecommendedHomeFeed(
        watchHistory: List<WatchHistoryEntity>,
        searchHistory: List<SearchHistoryEntity>,
        subscriptions: List<SubscriptionEntity>
    ): List<VideoItem> = coroutineScope {
        if (watchHistory.isEmpty() && searchHistory.isEmpty() && subscriptions.isEmpty()) {
            return@coroutineScope emptyList()
        }
        ensureInitialized()

        val watchedUrls = watchHistory.map { it.videoUrl }.toSet()
        val gate = Semaphore(permits = 4)
        val buckets = mutableListOf<kotlinx.coroutines.Deferred<List<VideoItem>>>()

        // 1. Related recommendations from randomized recent watch history
        watchHistory.take(8).shuffled().take(2).forEach { entry ->
            buckets += async(Dispatchers.IO) {
                gate.withPermit {
                    runCatching {
                        val info = StreamInfo.getInfo(ServiceList.YouTube, entry.videoUrl)
                        mapInfoItems(info.relatedItems.orEmpty()).videos.shuffled().take(6)
                    }.getOrDefault(emptyList())
                }
            }
        }

        // 2. Results matching randomized recent searches
        searchHistory.take(8).shuffled().take(2).forEach { queryEntry ->
            buckets += async(Dispatchers.IO) {
                gate.withPermit {
                    runCatching {
                        search(queryEntry.query, null).videos.shuffled().take(6)
                    }.getOrDefault(emptyList())
                }
            }
        }

        // 3. Uploads from a random subset of subscribed channels
        subscriptions.shuffled().take(2).forEach { sub ->
            buckets += async(Dispatchers.IO) {
                gate.withPermit {
                    runCatching {
                        fetchChannelDetails(sub.channelUrl).videos.shuffled().take(4)
                    }.getOrDefault(emptyList())
                }
            }
        }

        // 4. Random discovery topics + trending so Home always stays fresh and varied
        val discoveryTopics = listOf(
            "science documentary space physics",
            "live music session acoustic",
            "cinematic film photography essay",
            "technology engineering teardown",
            "nature wildlife 4k earth",
            "world travel architecture",
            "indie game development showcase",
            "motorsport automotive documentary"
        ).shuffled().take(2)

        discoveryTopics.forEach { topic ->
            buckets += async(Dispatchers.IO) {
                gate.withPermit {
                    runCatching {
                        search(topic, null).videos.shuffled().take(6)
                    }.getOrDefault(emptyList())
                }
            }
        }

        buckets += async(Dispatchers.IO) {
            gate.withPermit {
                runCatching {
                    fetchTrending(null).videos.shuffled().take(10)
                }.getOrDefault(emptyList())
            }
        }

        val resolvedBuckets = buckets.awaitAll()
            .filter { it.isNotEmpty() }
            .shuffled()
        if (resolvedBuckets.isEmpty()) return@coroutineScope emptyList()

        // Interleave across shuffled buckets first, then spread strictly so the same channel never repeats back-to-back.
        val interleaved = mutableListOf<VideoItem>()
        val maxLen = resolvedBuckets.maxOf { it.size }
        for (i in 0 until maxLen) {
            for (bucket in resolvedBuckets) {
                if (i < bucket.size) {
                    interleaved += bucket[i]
                }
            }
        }

        val unique = interleaved.distinctBy { it.url }
        val fresh = unique.filterNot { it.url in watchedUrls }
        diversifyByChannel(if (fresh.isNotEmpty()) fresh else unique)
    }

    private fun diversifyByChannel(items: List<VideoItem>): List<VideoItem> {
        if (items.size <= 1) return items
        val remaining = items.toMutableList()
        val result = mutableListOf<VideoItem>()
        val channelCounts = HashMap<String, Int>()
        val recentChannels = ArrayDeque<String>(3)

        while (remaining.isNotEmpty() && result.size < 40) {
            val pickedIndex = remaining.indexOfFirst { item ->
                val key = channelIdentity(item)
                val count = channelCounts[key] ?: 0
                count < 2 && key !in recentChannels
            }.let { strictIdx ->
                if (strictIdx >= 0) strictIdx
                else remaining.indexOfFirst { item ->
                    val key = channelIdentity(item)
                    (channelCounts[key] ?: 0) < 2 && key != recentChannels.lastOrNull()
                }
            }

            if (pickedIndex < 0) break

            val chosen = remaining.removeAt(pickedIndex)
            val key = channelIdentity(chosen)
            result += chosen
            channelCounts[key] = (channelCounts[key] ?: 0) + 1
            if (recentChannels.size >= 3) {
                recentChannels.removeFirst()
            }
            recentChannels.addLast(key)
        }
        return result
    }

    private fun channelIdentity(item: VideoItem): String {
        val raw = item.channelUrl.ifBlank { item.channelName }.trim().lowercase()
        return raw.ifBlank { item.url }
    }

    suspend fun fetchTrending(page: Page? = null): FeedPage = withContext(Dispatchers.IO) {
        ensureInitialized()
        val service = ServiceList.YouTube
        try {
            val kioskList = service.kioskList
            val defaultExtractor = kioskList.defaultKioskExtractor
            if (page == null) {
                defaultExtractor.fetchPage()
                val info = KioskInfo.getInfo(defaultExtractor)
                val mapped = mapInfoItems(info.relatedItems)
                if (mapped.videos.isNotEmpty()) {
                    return@withContext mapped.copy(nextPage = info.nextPage)
                }
            } else {
                val more = KioskInfo.getMoreItems(service, defaultExtractor.url, page)
                val mapped = mapInfoItems(more.items)
                if (mapped.videos.isNotEmpty()) {
                    return@withContext mapped.copy(nextPage = more.nextPage)
                }
            }
        } catch (_: Exception) {
            // Fall through to curated trending search when YouTube alters kiosk endpoints.
        }

        val fallbackQuery = "trending music tech film highlight"
        val queryHandler = service.searchQHFactory.fromQuery(fallbackQuery, emptyList(), "")
        if (page == null) {
            val info = SearchInfo.getInfo(service, queryHandler)
            mapInfoItems(info.relatedItems).copy(nextPage = info.nextPage)
        } else {
            val more = SearchInfo.getMoreItems(service, queryHandler, page)
            mapInfoItems(more.items).copy(nextPage = more.nextPage)
        }
    }

    suspend fun fetchLiveStreamsFeed(
        page: Page? = null,
        subscriptions: List<SubscriptionEntity> = emptyList()
    ): FeedPage = withContext(Dispatchers.IO) {
        ensureInitialized()
        val service = ServiceList.YouTube
        val subscribedLive = mutableListOf<VideoItem>()

        if (page == null && subscriptions.isNotEmpty()) {
            coroutineScope {
                val gate = Semaphore(permits = 2)
                subscriptions.take(4).map { sub ->
                    async(Dispatchers.IO) {
                        gate.withPermit {
                            runCatching {
                                fetchChannelDetails(sub.channelUrl).liveStreams
                            }.getOrDefault(emptyList())
                        }
                    }
                }.awaitAll().flatten()
            }.let { subscribedLive += it }
        }

        val queryHandler = service.searchQHFactory.fromQuery("live stream", emptyList(), "")
        val searchPage = if (page == null) {
            val info = SearchInfo.getInfo(service, queryHandler)
            mapInfoItems(info.relatedItems).copy(nextPage = info.nextPage)
        } else {
            val more = SearchInfo.getMoreItems(service, queryHandler, page)
            mapInfoItems(more.items).copy(nextPage = more.nextPage)
        }

        val liveOnly = searchPage.videos.filter { it.isLive }.toMutableList()
        if (page == null && liveOnly.size < 4) {
            val extraQueries = listOf("lofi live", "news live tv 24/7")
            extraQueries.forEach { q ->
                runCatching {
                    val h = service.searchQHFactory.fromQuery(q, emptyList(), "")
                    mapInfoItems(SearchInfo.getInfo(service, h).relatedItems).videos.filter { it.isLive }
                }.getOrDefault(emptyList()).let { liveOnly += it }
            }
        }

        val combined = (subscribedLive + liveOnly).ifEmpty { searchPage.videos }
            .distinctBy { it.url }

        FeedPage(
            videos = combined,
            channels = emptyList(),
            nextPage = searchPage.nextPage
        )
    }

    suspend fun search(
        query: String,
        page: Page? = null,
        typeFilter: SearchTypeFilter = SearchTypeFilter.ALL
    ): FeedPage = withContext(Dispatchers.IO) {
        ensureInitialized()
        val service = ServiceList.YouTube
        val trimmed = query.trim()
        val effectiveQuery = when (typeFilter) {
            SearchTypeFilter.LIVE -> if (trimmed.contains("live", ignoreCase = true)) trimmed else "$trimmed live"
            SearchTypeFilter.SHORTS -> if (trimmed.contains("short", ignoreCase = true)) trimmed else "$trimmed #shorts"
            else -> trimmed
        }
        val contentFilters = listOfNotNull(typeFilter.contentFilter)
        val queryHandler = service.searchQHFactory.fromQuery(effectiveQuery, contentFilters, "")
        if (page == null) {
            val info = SearchInfo.getInfo(service, queryHandler)
            mapInfoItems(info.relatedItems).copy(nextPage = info.nextPage)
        } else {
            val more = SearchInfo.getMoreItems(service, queryHandler, page)
            mapInfoItems(more.items).copy(nextPage = more.nextPage)
        }
    }

    fun getAuthHeaders(): Map<String, String> =
        runCatching { authHeadersProvider?.invoke().orEmpty() }.getOrDefault(emptyMap())

    fun getWebClientConfig(): Pair<String?, String> =
        runCatching { webConfigProvider?.invoke() ?: (null to "2.20250320.01.00") }
            .getOrDefault(null to "2.20250320.01.00")

    /**
     * Lightweight YouTube oEmbed metadata lookup for `#code` search when stream extraction is blocked.
     */
    suspend fun fetchVideoMetadataFallback(videoUrl: String): VideoItem? = withContext(Dispatchers.IO) {
        val normalizedUrl = normalizePlayableVideoUrl(videoUrl)
        val videoId = VideoCode.extractAnyVideoId(normalizedUrl)
            ?: VideoCode.extractAnyVideoId(videoUrl)
            ?: return@withContext null
        runCatching {
            val oembedUrl = "https://www.youtube.com/oembed?url=https://www.youtube.com/watch?v=$videoId&format=json"
            val req = Request.Builder()
                .url(oembedUrl)
                .header("User-Agent", OkHttpDownloader.DEFAULT_USER_AGENT)
                .build()
            HttpClientProvider.sharedClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use null
                val body = resp.body.string()
                if (body.isBlank()) return@use null
                val json = JSONObject(body)
                val title = json.optString("title").trim()
                if (title.isBlank()) return@use null
                val author = json.optString("author_name").trim()
                val authorUrl = json.optString("author_url").trim()
                val thumb = json.optString("thumbnail_url").trim()
                    .ifBlank { "https://i.ytimg.com/vi/$videoId/hqdefault.jpg" }
                VideoItem(
                    url = "https://www.youtube.com/watch?v=$videoId",
                    title = title,
                    channelName = author,
                    channelUrl = authorUrl,
                    thumbnailUrl = thumb,
                    channelAvatarUrl = if (authorUrl.isNotBlank()) ChannelAvatarCache.get(authorUrl) else "",
                    durationSeconds = 0L,
                    viewCount = -1L,
                    uploadedText = "",
                    isLive = false
                )
            }
        }.getOrNull()
    }

    private data class InnertubeAttemptResult(
        val details: VideoDetails? = null,
        val error: String? = null
    )

    private fun summarizeExtractionError(t: Throwable): String {
        val cls = t.javaClass.simpleName
        val msg = t.message.orEmpty().trim()
        return when {
            cls.contains("SignInConfirmNotBot", ignoreCase = true) ||
                msg.contains("not a bot", ignoreCase = true) ||
                msg.contains("a bot", ignoreCase = true) -> "LOGIN_REQUIRED (bot check)"
            cls.contains("AgeRestricted", ignoreCase = true) -> "AGE_RESTRICTED"
            cls.contains("PrivateContent", ignoreCase = true) -> "PRIVATE"
            cls.contains("GeographicRestriction", ignoreCase = true) -> "GEO_BLOCKED"
            msg.isNotBlank() -> "$cls: ${msg.replace('\n', ' ').take(64)}"
            else -> cls
        }
    }

    suspend fun fetchVideoDetails(
        videoUrl: String,
        forceBackupClient: String? = null
    ): VideoDetails = withContext(Dispatchers.IO) {
        ensureInitialized()
        val normalizedUrl = normalizePlayableVideoUrl(videoUrl)
        val videoId = VideoCode.extractAnyVideoId(normalizedUrl)
            ?: VideoCode.extractAnyVideoId(videoUrl)

        if (forceBackupClient != null) {
            if (videoId.isNullOrBlank()) error("Invalid YouTube video ID for backup client")
            val isAuthClient = forceBackupClient.endsWith("_AUTH", ignoreCase = true)
            val baseClient = forceBackupClient.removeSuffix("_AUTH")
            val authHeaders = if (isAuthClient) getAuthHeaders() else emptyMap()
            val backup = fetchVideoDetailsViaInnertube(videoId, normalizedUrl, baseClient, authHeaders)
            return@withContext backup.details
                ?: error("$forceBackupClient failed: ${backup.error ?: "no playable streams"}")
        }

        val clientErrors = mutableListOf<String>()

        fun extractViaNewPipe(useAuth: Boolean): Pair<VideoDetails?, String?> {
            return try {
                val info = if (useAuth) {
                    val authHeaders = getAuthHeaders()
                    if (authHeaders.isEmpty()) return null to "not signed in"
                    downloader.withYoutubeAuthHeaders(authHeaders) {
                        StreamInfo.getInfo(ServiceList.YouTube, normalizedUrl)
                    }
                } else {
                    if (normalizedUrl != videoUrl) {
                        runCatching {
                            StreamInfo.getInfo(ServiceList.YouTube, videoUrl)
                        }.recoverCatching {
                            StreamInfo.getInfo(ServiceList.YouTube, normalizedUrl)
                        }.getOrThrow()
                    } else {
                        StreamInfo.getInfo(ServiceList.YouTube, videoUrl)
                    }
                }

                val isLive = info.streamType == StreamType.LIVE_STREAM ||
                    info.streamType == StreamType.AUDIO_LIVE_STREAM

                val audioOptions = buildAudioOptions(info.audioStreams.orEmpty())
                val combinedVideoOptions = buildVideoOptions(
                    progressive = info.videoStreams.orEmpty(),
                    adaptive = info.videoOnlyStreams.orEmpty(),
                    preferVideoOnly = audioOptions.size > 1,
                    hasAudio = audioOptions.isNotEmpty()
                )
                val related = mapInfoItems(info.relatedItems.orEmpty()).videos

                val resolvedChannelAvatar = bestImageUrl(info.uploaderAvatars)
                ChannelAvatarCache.put(info.uploaderUrl.orEmpty(), resolvedChannelAvatar)
                val descriptionText = TextCleaner.cleanDescription(info.description?.content.orEmpty())
                val chapters = extractChapters(
                    rawSegments = info.streamSegments.orEmpty().mapNotNull { seg ->
                        val startMs = seg.startTimeSeconds.toLong().coerceAtLeast(0L) * 1000L
                        val title = seg.title.orEmpty().trim()
                        if (title.isBlank()) null else VideoChapter(title = title, startMs = startMs)
                    },
                    description = descriptionText,
                    durationSeconds = info.duration
                )

                val mapped = VideoDetails(
                    url = info.url.ifBlank { normalizedUrl },
                    title = info.name.orEmpty(),
                    channelName = info.uploaderName.orEmpty(),
                    channelUrl = info.uploaderUrl.orEmpty(),
                    channelAvatarUrl = resolvedChannelAvatar,
                    subscriberCount = info.uploaderSubscriberCount,
                    viewCount = info.viewCount,
                    likeCount = info.likeCount,
                    uploadDate = info.textualUploadDate.orEmpty(),
                    description = descriptionText,
                    thumbnailUrl = bestImageUrl(info.thumbnails),
                    durationSeconds = info.duration,
                    isLive = isLive,
                    hlsUrl = info.hlsUrl?.takeIf { it.isNotBlank() },
                    dashMpdUrl = info.dashMpdUrl?.takeIf { it.isNotBlank() },
                    videoStreams = combinedVideoOptions,
                    audioStreams = audioOptions,
                    relatedVideos = related,
                    chapters = chapters,
                    extractedClient = if (useAuth) "NEWPIPE_AUTH" else "NEWPIPE"
                )
                mapped to null
            } catch (t: Throwable) {
                null to summarizeExtractionError(t)
            }
        }

        fun hasPlayableStreams(d: VideoDetails?): Boolean = d != null && (
            d.videoStreams.any { it.url.isNotBlank() } ||
                d.audioStreams.any { it.url.isNotBlank() } ||
                !d.hlsUrl.isNullOrBlank() ||
                !d.dashMpdUrl.isNullOrBlank()
            )

        fun mergeMeta(streamDetails: VideoDetails, metaDetails: VideoDetails?): VideoDetails {
            if (metaDetails == null) return streamDetails
            return streamDetails.copy(
                channelAvatarUrl = streamDetails.channelAvatarUrl.ifBlank { metaDetails.channelAvatarUrl },
                relatedVideos = metaDetails.relatedVideos.ifEmpty { streamDetails.relatedVideos },
                description = streamDetails.description.ifBlank { metaDetails.description },
                chapters = metaDetails.chapters.ifEmpty { streamDetails.chapters },
                subscriberCount = maxOf(streamDetails.subscriberCount, metaDetails.subscriberCount),
                likeCount = maxOf(streamDetails.likeCount, metaDetails.likeCount)
            )
        }

        val (newPipeDetails, newPipeErr) = extractViaNewPipe(useAuth = false)
        if (hasPlayableStreams(newPipeDetails)) return@withContext newPipeDetails!!
        clientErrors += "NP: ${newPipeErr ?: "no playable streams"}"

        // Multi-client self-healing fallback: ANDROID_VR → IOS → ANDROID → signed-in WEB/MWEB/TVHTML5 → NEWPIPE_AUTH
        if (!videoId.isNullOrBlank()) {
            for (client in listOf("ANDROID_VR", "IOS", "ANDROID")) {
                val res = fetchVideoDetailsViaInnertube(videoId, normalizedUrl, client, emptyMap())
                if (res.details != null && hasPlayableStreams(res.details)) {
                    return@withContext mergeMeta(res.details, newPipeDetails)
                }
                val shortName = if (client == "ANDROID_VR") "VR" else client
                clientErrors += "$shortName: ${res.error ?: "no streams"}"
            }

            val authHeaders = getAuthHeaders()
            if (authHeaders.isNotEmpty()) {
                for (client in listOf("WEB", "MWEB", "TVHTML5")) {
                    val res = fetchVideoDetailsViaInnertube(videoId, normalizedUrl, client, authHeaders)
                    if (res.details != null && hasPlayableStreams(res.details)) {
                        return@withContext mergeMeta(res.details, newPipeDetails)
                    }
                    clientErrors += "${client}_AUTH: ${res.error ?: "no streams"}"
                }

                val (authNpDetails, authNpErr) = extractViaNewPipe(useAuth = true)
                if (hasPlayableStreams(authNpDetails)) return@withContext authNpDetails!!
                clientErrors += "NP_AUTH: ${authNpErr ?: "no streams"}"
            } else {
                clientErrors += "AUTH: no saved login cookies"
            }
        } else {
            clientErrors += "invalid videoId"
        }

        error("Unable to load stream (${clientErrors.joinToString(" | ")})")
    }

    private fun fetchVideoDetailsViaInnertube(
        videoId: String,
        watchUrl: String,
        clientName: String,
        authHeaders: Map<String, String> = emptyMap()
    ): InnertubeAttemptResult {
        val upper = clientName.uppercase()
        val hasAuth = authHeaders.isNotEmpty()
        val (liveApiKey, liveWebVersion) = if (upper == "WEB" || upper == "MWEB" || upper == "TVHTML5") {
            getWebClientConfig()
        } else {
            null to "2.20250320.01.00"
        }

        val origin: String
        val ua: String
        val clientHeaderName: String
        val clientVersion: String
        val clientObj = JSONObject()
            .put("hl", "en")
            .put("gl", currentRegionCode)

        when (upper) {
            "IOS" -> {
                origin = "https://www.youtube.com"
                clientVersion = "20.10.4"
                ua = "com.google.ios.youtube/20.10.4 (iPhone16,2; U; CPU iOS 18_3_2 like Mac OS X;)"
                clientHeaderName = "5"
                clientObj.put("clientName", "IOS")
                    .put("clientVersion", clientVersion)
                    .put("deviceMake", "Apple")
                    .put("deviceModel", "iPhone16,2")
                    .put("osName", "iPhone")
                    .put("osVersion", "18.3.2.22D82")
            }
            "ANDROID" -> {
                origin = "https://www.youtube.com"
                clientVersion = "20.10.38"
                ua = "com.google.android.youtube/20.10.38 (Linux; U; Android 14; en_US) gzip"
                clientHeaderName = "3"
                clientObj.put("clientName", "ANDROID")
                    .put("clientVersion", clientVersion)
                    .put("androidSdkVersion", 34)
            }
            "MWEB" -> {
                origin = "https://m.youtube.com"
                clientVersion = "2.20250320.01.00"
                ua = "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/134.0.0.0 Mobile Safari/537.36"
                clientHeaderName = "2"
                clientObj.put("clientName", "MWEB")
                    .put("clientVersion", clientVersion)
            }
            "TVHTML5" -> {
                origin = "https://www.youtube.com"
                clientVersion = "7.20250319.10.00"
                ua = "Mozilla/5.0 (ChromiumStylePlatform) Cobalt/Version"
                clientHeaderName = "7"
                clientObj.put("clientName", "TVHTML5")
                    .put("clientVersion", clientVersion)
            }
            "WEB" -> {
                origin = "https://www.youtube.com"
                clientVersion = liveWebVersion
                ua = OkHttpDownloader.DEFAULT_USER_AGENT
                clientHeaderName = "1"
                clientObj.put("clientName", "WEB")
                    .put("clientVersion", clientVersion)
            }
            else -> {
                origin = "https://www.youtube.com"
                clientVersion = "1.61.48"
                ua = "com.google.android.apps.youtube.vr.oculus/1.61.48 (Linux; U; Android 12L; eureka-user Build/SQ3A.220605.009.A1) gzip"
                clientHeaderName = "28"
                clientObj.put("clientName", "ANDROID_VR")
                    .put("clientVersion", clientVersion)
                    .put("androidSdkVersion", 32)
            }
        }

        val body = JSONObject()
            .put("videoId", videoId)
            .put("contentCheckOk", true)
            .put("racyCheckOk", true)
            .put("context", JSONObject().put("client", clientObj))

        val endpointUrl = if (!liveApiKey.isNullOrBlank()) {
            "$origin/youtubei/v1/player?key=$liveApiKey&prettyPrint=false"
        } else {
            "$origin/youtubei/v1/player?prettyPrint=false"
        }

        val reqBuilder = Request.Builder()
            .url(endpointUrl)
            .post(body.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
            .header("User-Agent", ua)
            .header("Content-Type", "application/json")
            .header("X-YouTube-Client-Name", clientHeaderName)
            .header("X-YouTube-Client-Version", clientVersion)

        if (upper == "WEB" || upper == "MWEB" || upper == "TVHTML5") {
            val authOrigin = "https://www.youtube.com"
            reqBuilder.header("Origin", authOrigin)
                .header("Referer", "$origin/watch?v=$videoId")
                .header("X-Origin", authOrigin)
            if (hasAuth) {
                authHeaders.forEach { (k, v) ->
                    if (v.isNotBlank()) reqBuilder.header(k, v)
                }
            }
        }

        val json = try {
            HttpClientProvider.sharedClient.newCall(reqBuilder.build()).execute().use { resp ->
                if (!resp.isSuccessful) {
                    return InnertubeAttemptResult(error = "HTTP ${resp.code}")
                }
                val text = resp.body.string()
                if (text.isBlank()) {
                    return InnertubeAttemptResult(error = "empty body")
                }
                JSONObject(text)
            }
        } catch (t: Throwable) {
            return InnertubeAttemptResult(error = summarizeExtractionError(t))
        }

        val playabilityObj = json.optJSONObject("playabilityStatus")
        val playabilityStatus = playabilityObj?.optString("status").orEmpty()
        if (playabilityStatus.isNotBlank() && !playabilityStatus.equals("OK", ignoreCase = true)) {
            val reason = playabilityObj?.optString("reason").orEmpty().trim().take(60)
            val errLabel = if (reason.isNotBlank()) "$playabilityStatus: $reason" else playabilityStatus
            return InnertubeAttemptResult(error = errLabel)
        }

        val streamingData = json.optJSONObject("streamingData")
            ?: return InnertubeAttemptResult(error = "no streamingData")
        val videoRaw = mutableListOf<VideoStreamOption>()
        val audioRaw = mutableListOf<AudioStreamOption>()
        var cipherCount = 0

        fun parseFmt(f: JSONObject, isVideoOnly: Boolean) {
            val url = f.optString("url")
            if (url.isBlank()) {
                if (f.has("signatureCipher") || f.has("cipher")) cipherCount++
                return
            }
            val itag = f.optInt("itag", 0)
            val mime = f.optString("mimeType")
            val codecs = Regex("""codecs="([^"]+)"""").find(mime)?.groupValues?.getOrNull(1).orEmpty()
            val cleanMime = mime.substringBefore(';').trim()
            val bitrate = f.optInt("bitrate", 0)
            if (cleanMime.startsWith("video/")) {
                val h = f.optInt("height", 0)
                val fps = f.optInt("fps", 30)
                val rawLabel = f.optString("qualityLabel").ifBlank { if (h > 0) "${h}p" else "Auto" }
                val transfer = f.optJSONObject("colorInfo")?.optString("transferCharacteristics").orEmpty()
                val isHdr = CodecSupportHelper.isHdrStream(itag, codecs, rawLabel, transfer)
                if (isHdr) {
                    if (!CodecSupportHelper.canPlayHdr() || !CodecSupportHelper.hdrCodecSupported(codecs)) {
                        return
                    }
                } else if (codecs.contains("av01", ignoreCase = true) || mime.contains("av01", ignoreCase = true)) {
                    if (!CodecSupportHelper.hasHardwareAv1) {
                        return
                    }
                }
                val label = if (isHdr && !rawLabel.contains("HDR", ignoreCase = true)) {
                    "$rawLabel HDR"
                } else {
                    rawLabel
                }
                val rawFormat = if (cleanMime.contains("webm")) "WebM" else "MP4"
                videoRaw += VideoStreamOption(
                    id = "${itag}_${isVideoOnly}_$label",
                    qualityLabel = label,
                    height = h,
                    fps = fps,
                    formatName = CodecSupportHelper.readableCodec(codecs, rawFormat),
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

        streamingData.optJSONArray("formats")?.let { arr ->
            for (i in 0 until arr.length()) arr.optJSONObject(i)?.let { parseFmt(it, false) }
        }
        streamingData.optJSONArray("adaptiveFormats")?.let { arr ->
            for (i in 0 until arr.length()) arr.optJSONObject(i)?.let { parseFmt(it, true) }
        }

        val hlsUrl = streamingData.optString("hlsManifestUrl").takeIf { it.isNotBlank() }
        val dashUrl = streamingData.optString("dashManifestUrl").takeIf { it.isNotBlank() }
        if (videoRaw.isEmpty() && audioRaw.isEmpty() && hlsUrl == null && dashUrl == null) {
            return InnertubeAttemptResult(
                error = if (cipherCount > 0) "cipher-only ($cipherCount)" else "no direct urls"
            )
        }

        val sortedAudio = audioRaw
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

        val preferVideoOnly = sortedAudio.size > 1
        val playableVideoPool = if (sortedAudio.isEmpty() && videoRaw.any { !it.isVideoOnly }) {
            videoRaw.filter { !it.isVideoOnly }
        } else {
            videoRaw
        }
        val sortedVideo = playableVideoPool
            .sortedWith(
                compareByDescending<VideoStreamOption> { it.height }
                    .thenByDescending { it.fps }
                    .thenByDescending { it.isHdr }
                    .thenByDescending { CodecSupportHelper.codecPriority(it.codec) }
                    .thenBy { if (preferVideoOnly) !it.isVideoOnly else it.isVideoOnly }
                    .thenByDescending { it.bitrate }
            )
            .distinctBy { it.qualityLabel }

        val details = json.optJSONObject("videoDetails")
        val channelId = details?.optString("channelId").orEmpty()
        val channelUrl = if (channelId.isNotBlank()) "https://www.youtube.com/channel/$channelId" else ""
        val thumbArr = details?.optJSONObject("thumbnail")?.optJSONArray("thumbnails")
        val thumb = (0 until (thumbArr?.length() ?: 0))
            .mapNotNull { thumbArr?.optJSONObject(it)?.optString("url") }
            .lastOrNull()
            ?: "https://i.ytimg.com/vi/$videoId/hqdefault.jpg"
        val avatar = if (channelUrl.isNotBlank()) ChannelAvatarCache.get(channelUrl) else ""

        val labelClient = if (hasAuth && (upper == "WEB" || upper == "MWEB" || upper == "TVHTML5")) {
            "${upper}_AUTH"
        } else {
            upper
        }
        val cleanShortDesc = TextCleaner.cleanDescription(details?.optString("shortDescription").orEmpty())
        return InnertubeAttemptResult(
            details = VideoDetails(
                url = watchUrl,
                title = details?.optString("title").orEmpty(),
                channelName = details?.optString("author").orEmpty(),
                channelUrl = channelUrl,
                channelAvatarUrl = avatar,
                subscriberCount = -1L,
                viewCount = details?.optString("viewCount")?.toLongOrNull() ?: -1L,
                likeCount = -1L,
                uploadDate = "",
                description = cleanShortDesc,
                thumbnailUrl = thumb,
                durationSeconds = details?.optString("lengthSeconds")?.toLongOrNull() ?: 0L,
                isLive = details?.optBoolean("isLiveContent") == true &&
                    (details.optString("lengthSeconds").toLongOrNull() ?: 0L) == 0L,
                hlsUrl = hlsUrl,
                dashMpdUrl = dashUrl,
                videoStreams = sortedVideo,
                audioStreams = sortedAudio,
                relatedVideos = emptyList(),
                chapters = extractChapters(
                    rawSegments = emptyList(),
                    description = cleanShortDesc,
                    durationSeconds = details?.optString("lengthSeconds")?.toLongOrNull() ?: 0L
                ),
                extractedClient = labelClient
            )
        )
    }

    private fun extractChapters(
        rawSegments: List<VideoChapter>,
        description: String,
        durationSeconds: Long
    ): List<VideoChapter> {
        val durationMs = (durationSeconds.coerceAtLeast(0L)) * 1000L
        val baseList = if (rawSegments.size >= 2) {
            rawSegments
        } else {
            parseChaptersFromDescription(description)
        }
        if (baseList.size < 2) return emptyList()

        val sorted = baseList
            .distinctBy { it.startMs }
            .filter { durationMs <= 0L || it.startMs < durationMs }
            .sortedBy { it.startMs }
        if (sorted.size < 2) return emptyList()

        val withLeadingZero = if (sorted.first().startMs > 5_000L) {
            listOf(VideoChapter(title = "Intro", startMs = 0L)) + sorted
        } else {
            sorted
        }

        return withLeadingZero.mapIndexed { idx, ch ->
            val end = withLeadingZero.getOrNull(idx + 1)?.startMs
                ?: durationMs.takeIf { it > ch.startMs }
                ?: (ch.startMs + 60_000L)
            ch.copy(endMs = end.coerceAtLeast(ch.startMs + 1_000L))
        }
    }

    private fun parseChaptersFromDescription(description: String): List<VideoChapter> {
        if (description.isBlank()) return emptyList()
        val timeLineRegex = Regex("""^\s*[-•*▸\[]?\s*(\d{1,2}:\d{2}(?::\d{2})?)\s*[\]|–—\-:\s]+\s*(.{1,90}?)\s*$""")
        val trailingTimeRegex = Regex("""^\s*[-•*]?\s*(.{2,70}?)\s+[-–—|(\[]?\s*(\d{1,2}:\d{2}(?::\d{2})?)\s*[)\]]?\s*$""")
        val parsed = mutableListOf<VideoChapter>()

        description.lineSequence().take(120).forEach { rawLine ->
            val line = rawLine.trim()
            if (line.isBlank()) return@forEach
            val m1 = timeLineRegex.matchEntire(line)
            if (m1 != null) {
                val ms = parseTimestampMs(m1.groupValues[1]) ?: return@forEach
                val label = m1.groupValues[2].trim().trim('-', '–', '—', ':', '|', ' ')
                if (label.isNotBlank() && !label.startsWith("http", ignoreCase = true)) {
                    parsed += VideoChapter(title = label, startMs = ms)
                }
                return@forEach
            }
            val m2 = trailingTimeRegex.matchEntire(line)
            if (m2 != null) {
                val ms = parseTimestampMs(m2.groupValues[2]) ?: return@forEach
                val label = m2.groupValues[1].trim().trim('-', '–', '—', ':', '|', ' ')
                if (label.isNotBlank() && !label.startsWith("http", ignoreCase = true) && label.length <= 60) {
                    parsed += VideoChapter(title = label, startMs = ms)
                }
            }
        }
        return if (parsed.size >= 2 && parsed.minOf { it.startMs } <= 30_000L) parsed else emptyList()
    }

    private fun parseTimestampMs(ts: String): Long? {
        val parts = ts.split(':').mapNotNull { it.toLongOrNull() }
        return when (parts.size) {
            2 -> if (parts[1] < 60L) (parts[0] * 60L + parts[1]) * 1000L else null
            3 -> if (parts[1] < 60L && parts[2] < 60L) (parts[0] * 3600L + parts[1] * 60L + parts[2]) * 1000L else null
            else -> null
        }
    }

    /**
     * Fetches YouTube's "Most Replayed" heatmap markers from watch-page ytInitialData (no API key).
     * Returns normalized [0f..1f] intensity points, or emptyList if the video has no heatmap.
     */
    suspend fun fetchHeatmapMarkers(videoUrl: String): List<Float> = withContext(Dispatchers.IO) {
        val videoId = ShortsRepository.extractVideoId(videoUrl) ?: return@withContext emptyList()
        runCatching {
            val req = Request.Builder()
                .url("https://www.youtube.com/watch?v=$videoId")
                .header("User-Agent", OkHttpDownloader.DEFAULT_USER_AGENT)
                .header("Accept-Language", "en-US,en;q=0.9")
                .build()
            val html = HttpClientProvider.sharedClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@withContext emptyList()
                resp.body?.string().orEmpty()
            }
            if (html.isBlank()) return@withContext emptyList()

            val rawScores = ArrayList<Float>(120)
            // Format A: newer macroMarkersListEntity MARKER_TYPE_HEATMAP markers
            val entityRegex = Regex(""""intensityScoreNormalized"\s*:\s*([0-9]*\.?[0-9]+)""")
            val legacyRegex = Regex(""""heatMarkerIntensityScoreNormalized"\s*:\s*([0-9]*\.?[0-9]+)""")

            val heatmapSectionIdx = html.indexOf("MARKER_TYPE_HEATMAP").takeIf { it >= 0 }
                ?: html.indexOf("\"heatMarkers\"").takeIf { it >= 0 }
            if (heatmapSectionIdx != null) {
                val endIdx = (heatmapSectionIdx + 60_000).coerceAtMost(html.length)
                val slice = html.substring(heatmapSectionIdx, endIdx)
                entityRegex.findAll(slice).take(220).forEach { m ->
                    m.groupValues[1].toFloatOrNull()?.let { rawScores += it.coerceAtLeast(0f) }
                }
            }
            if (rawScores.size < 8) {
                rawScores.clear()
                legacyRegex.findAll(html).take(220).forEach { m ->
                    m.groupValues[1].toFloatOrNull()?.let { rawScores += it.coerceAtLeast(0f) }
                }
            }
            if (rawScores.size < 8) return@withContext emptyList()

            val maxVal = rawScores.maxOrNull()?.takeIf { it > 0.001f } ?: return@withContext emptyList()
            val normalized = rawScores.map { (it / maxVal).coerceIn(0f, 1f) }

            // Downsample gracefully to ~100 points for crisp Bezier drawing
            val targetPoints = 100
            if (normalized.size <= targetPoints) {
                normalized
            } else {
                List(targetPoints) { i ->
                    val start = i * normalized.size / targetPoints
                    val end = ((i + 1) * normalized.size / targetPoints).coerceAtLeast(start + 1)
                    normalized.subList(start, end.coerceAtMost(normalized.size)).average().toFloat()
                }
            }
        }.getOrDefault(emptyList())
    }

    suspend fun fetchChannelDetails(channelUrl: String): ChannelDetails = withContext(Dispatchers.IO) {
        ensureInitialized()
        val service = ServiceList.YouTube
        val channelInfo = ChannelInfo.getInfo(service, channelUrl)
        val tabs: List<ListLinkHandler> = channelInfo.tabs ?: emptyList()
        val videosTab = tabs.firstOrNull { tab ->
            tab.contentFilters.contains(ChannelTabs.VIDEOS)
        } ?: tabs.firstOrNull()

        val liveTab = tabs.firstOrNull { tab ->
            tab.contentFilters.contains(ChannelTabs.LIVESTREAMS)
        }

        val shortsTab = tabs.firstOrNull { tab ->
            tab.contentFilters.contains(ChannelTabs.SHORTS)
        }

        val channelAvatar = bestImageUrl(channelInfo.avatars)
        val resolvedChannelUrl = channelInfo.url.ifBlank { channelUrl }
        val resolvedChannelName = channelInfo.name.orEmpty()
        ChannelAvatarCache.put(resolvedChannelUrl, channelAvatar)

        var videosNextPage: Page? = null
        val videos = if (videosTab != null) {
            runCatching {
                val tabInfo = ChannelTabInfo.getInfo(service, videosTab)
                var pageVideos = mapInfoItems(tabInfo.relatedItems.orEmpty()).videos
                    .map { if (it.channelAvatarUrl.isBlank()) it.copy(channelAvatarUrl = channelAvatar) else it }
                var nextP = tabInfo.nextPage
                if (nextP != null) {
                    val more = runCatching { ChannelTabInfo.getMoreItems(service, videosTab, nextP) }.getOrNull()
                    if (more != null) {
                        val extra = mapInfoItems(more.items.orEmpty()).videos
                            .map { if (it.channelAvatarUrl.isBlank()) it.copy(channelAvatarUrl = channelAvatar) else it }
                        pageVideos = (pageVideos + extra).distinctBy { it.url }
                        nextP = more.nextPage
                    }
                }
                videosNextPage = nextP
                pageVideos
            }.getOrDefault(emptyList())
        } else {
            emptyList()
        }

        var liveNextPage: Page? = null
        val liveItems = if (liveTab != null) {
            runCatching {
                val tabInfo = ChannelTabInfo.getInfo(service, liveTab)
                liveNextPage = tabInfo.nextPage
                mapInfoItems(tabInfo.relatedItems.orEmpty()).videos
                    .map { if (it.channelAvatarUrl.isBlank()) it.copy(channelAvatarUrl = channelAvatar) else it }
            }.getOrDefault(emptyList())
        } else {
            emptyList()
        }

        val liveNow = liveItems.filter { it.isLive }
        val pastLive = liveItems.filter { !it.isLive }

        val channelShorts = if (shortsTab != null) {
            runCatching {
                val tabInfo = ChannelTabInfo.getInfo(service, shortsTab)
                tabInfo.relatedItems.orEmpty()
                    .filterIsInstance<StreamInfoItem>()
                    .mapNotNull { item ->
                        val vid = ShortsRepository.extractVideoId(item.url.orEmpty()) ?: return@mapNotNull null
                        ShortItem(
                            videoId = vid,
                            watchUrl = "https://www.youtube.com/watch?v=$vid",
                            shortsUrl = "https://www.youtube.com/shorts/$vid",
                            title = item.name.orEmpty().ifBlank { "Short" },
                            channelName = item.uploaderName.orEmpty().ifBlank { resolvedChannelName },
                            channelUrl = item.uploaderUrl.orEmpty().ifBlank { resolvedChannelUrl },
                            channelAvatarUrl = bestImageUrl(item.uploaderAvatars).ifBlank { channelAvatar },
                            thumbnailUrl = bestImageUrl(item.thumbnails).ifBlank { "https://i.ytimg.com/vi/$vid/hqdefault.jpg" }
                        )
                    }
                    .distinctBy { it.videoId }
            }.getOrDefault(emptyList())
        } else {
            emptyList()
        }

        ChannelDetails(
            name = resolvedChannelName,
            url = resolvedChannelUrl,
            avatarUrl = channelAvatar,
            bannerUrl = bestImageUrl(channelInfo.banners),
            subscriberCount = channelInfo.subscriberCount,
            description = TextCleaner.cleanDescription(channelInfo.description.orEmpty()),
            videos = videos,
            shorts = channelShorts,
            liveStreams = liveNow,
            pastLiveStreams = pastLive,
            videosTabHandler = videosTab,
            videosNextPage = videosNextPage,
            liveTabHandler = liveTab,
            liveNextPage = liveNextPage
        )
    }

    suspend fun fetchMoreChannelVideos(
        tabHandler: ListLinkHandler,
        page: Page,
        fallbackAvatarUrl: String
    ): Pair<List<VideoItem>, Page?> = withContext(Dispatchers.IO) {
        ensureInitialized()
        val service = ServiceList.YouTube
        val more = ChannelTabInfo.getMoreItems(service, tabHandler, page)
        val items = mapInfoItems(more.items.orEmpty()).videos
            .map { if (it.channelAvatarUrl.isBlank()) it.copy(channelAvatarUrl = fallbackAvatarUrl) else it }
        items to more.nextPage
    }

    suspend fun fetchVideoComments(videoUrl: String): List<VideoCommentItem> =
        withContext(Dispatchers.IO) {
            ensureInitialized()
            runCatching {
                val info = CommentsInfo.getInfo(ServiceList.YouTube, videoUrl)
                info.relatedItems.orEmpty()
                    .filterIsInstance<CommentsInfoItem>()
                    .take(40)
                    .map { item ->
                        VideoCommentItem(
                            id = item.commentId.orEmpty().ifBlank { "${item.uploaderName}_${item.commentText?.content.hashCode()}" },
                            authorName = TextCleaner.cleanChatText(item.uploaderName.orEmpty()).ifBlank { "User" },
                            authorAvatarUrl = bestImageUrl(item.uploaderAvatars),
                            text = TextCleaner.cleanDescription(item.commentText?.content.orEmpty()),
                            publishedText = item.textualUploadDate.orEmpty(),
                            likeCount = item.likeCount
                        )
                    }
                    .filter { it.text.isNotBlank() }
            }.getOrDefault(emptyList())
        }

    suspend fun fetchSubscriptionsFeed(
        subscriptions: List<SubscriptionEntity>
    ): List<VideoItem> = coroutineScope {
        if (subscriptions.isEmpty()) return@coroutineScope emptyList()
        val gate = Semaphore(permits = 4)
        subscriptions.map { sub ->
            async(Dispatchers.IO) {
                gate.withPermit {
                    runCatching {
                        fetchChannelDetails(sub.channelUrl).videos.take(8)
                    }.getOrDefault(emptyList())
                }
            }
        }.awaitAll()
            .flatten()
            .distinctBy { it.url }
    }

    suspend fun fetchHdrStreamsIfAvailable(videoUrl: String): List<VideoStreamOption> =
        withContext(Dispatchers.IO) {
            if (!CodecSupportHelper.canPlayHdr()) return@withContext emptyList()
            val normalizedUrl = normalizePlayableVideoUrl(videoUrl)
            val videoId = VideoCode.extractAnyVideoId(normalizedUrl)
                ?: VideoCode.extractAnyVideoId(videoUrl)
                ?: return@withContext emptyList()
            val iosDetails = fetchVideoDetailsViaInnertube(videoId, normalizedUrl, "IOS").details
                ?: return@withContext emptyList()
            iosDetails.videoStreams.filter { it.isHdr && it.url.isNotBlank() }
        }

    private fun buildVideoOptions(
        progressive: List<VideoStream>,
        adaptive: List<VideoStream>,
        preferVideoOnly: Boolean,
        hasAudio: Boolean = true
    ): List<VideoStreamOption> {
        val allowHdr = CodecSupportHelper.canPlayHdr()
        val all = (adaptive + progressive)
            .filter { it.isUrl && it.content.isNotBlank() }
            .mapNotNull { stream ->
                val height = parseResolutionHeight(stream.resolution)
                val fps = stream.fps
                val rawLabel = buildQualityLabel(stream.resolution, fps)
                val rawFormat = stream.format?.name ?: "MP4"
                val codec = stream.codec.orEmpty()
                val isHdr = CodecSupportHelper.isHdrStream(
                    itag = stream.itag,
                    codecString = codec,
                    qualityLabel = stream.resolution.orEmpty()
                )
                if (isHdr && (!allowHdr || !CodecSupportHelper.hdrCodecSupported(codec))) {
                    return@mapNotNull null
                }
                if (!isHdr && codec.contains("av01", ignoreCase = true) && !CodecSupportHelper.hasHardwareAv1) {
                    return@mapNotNull null
                }
                val label = if (isHdr && !rawLabel.contains("HDR", ignoreCase = true)) {
                    "$rawLabel HDR"
                } else {
                    rawLabel
                }
                val readableCodec = CodecSupportHelper.readableCodec(codec, rawFormat)
                val mimeType = stream.format?.mimeType ?: "video/mp4"
                VideoStreamOption(
                    id = "${stream.itag}_${stream.isVideoOnly}_$label",
                    qualityLabel = label,
                    height = height,
                    fps = fps,
                    formatName = readableCodec,
                    codec = codec,
                    mimeType = mimeType,
                    url = stream.content,
                    isVideoOnly = stream.isVideoOnly,
                    bitrate = stream.bitrate,
                    isHdr = isHdr
                )
            }

        // Prioritize hardware-accelerated codecs (H.264/VP9 over software AV1) so 4K plays smoothly.
        val playablePool = if (!hasAudio && all.any { !it.isVideoOnly }) {
            all.filter { !it.isVideoOnly }
        } else {
            all
        }
        return playablePool
            .sortedWith(
                compareByDescending<VideoStreamOption> { it.height }
                    .thenByDescending { it.fps }
                    .thenByDescending { it.isHdr }
                    .thenByDescending { CodecSupportHelper.codecPriority(it.codec) }
                    .thenBy { if (preferVideoOnly) !it.isVideoOnly else it.isVideoOnly }
                    .thenByDescending { it.bitrate }
            )
            .distinctBy { it.qualityLabel }
    }

    private fun buildAudioOptions(audioStreams: List<AudioStream>): List<AudioStreamOption> {
        return audioStreams
            .filter { it.isUrl && it.content.isNotBlank() }
            .map { stream ->
                val formatName = stream.format?.name ?: "M4A"
                val mimeType = stream.format?.mimeType ?: "audio/mp4"
                val trackType = stream.audioTrackType?.name
                AudioStreamOption(
                    id = "${stream.itag}_${stream.audioTrackId.orEmpty()}_${stream.averageBitrate}",
                    bitrateKbps = stream.averageBitrate.coerceAtLeast(0),
                    formatName = formatName,
                    mimeType = mimeType,
                    url = stream.content,
                    trackId = stream.audioTrackId,
                    trackName = stream.audioTrackName,
                    localeCode = stream.audioLocale?.toLanguageTag(),
                    trackType = trackType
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
    }

    private fun mapInfoItems(items: List<InfoItem>): FeedPage {
        val videos = mutableListOf<VideoItem>()
        val shorts = mutableListOf<ShortItem>()
        val channels = mutableListOf<ChannelSearchItem>()
        for (item in items) {
            when (item) {
                is StreamInfoItem -> {
                    val itemUrl = item.url.orEmpty()
                    val cUrl = item.uploaderUrl.orEmpty()
                    val rawAvatar = bestImageUrl(item.uploaderAvatars)
                    if (rawAvatar.isNotBlank()) {
                        ChannelAvatarCache.put(cUrl, rawAvatar)
                    }
                    val cachedAvatar = rawAvatar.ifBlank { ChannelAvatarCache.get(cUrl) }
                    if (item.isShortFormContent || itemUrl.contains("/shorts/")) {
                        val vid = ShortsRepository.extractVideoId(itemUrl)
                        if (!vid.isNullOrBlank()) {
                            shorts += ShortItem(
                                videoId = vid,
                                watchUrl = "https://www.youtube.com/watch?v=$vid",
                                shortsUrl = "https://www.youtube.com/shorts/$vid",
                                title = item.name.orEmpty().ifBlank { "Short" },
                                channelName = item.uploaderName.orEmpty(),
                                channelUrl = cUrl,
                                channelAvatarUrl = cachedAvatar,
                                thumbnailUrl = bestImageUrl(item.thumbnails)
                                    .ifBlank { "https://i.ytimg.com/vi/$vid/hqdefault.jpg" }
                            )
                        }
                    } else {
                        videos += VideoItem(
                            url = itemUrl,
                            title = item.name.orEmpty(),
                            channelName = item.uploaderName.orEmpty(),
                            channelUrl = cUrl,
                            thumbnailUrl = bestImageUrl(item.thumbnails),
                            channelAvatarUrl = cachedAvatar,
                            durationSeconds = item.duration,
                            viewCount = item.viewCount,
                            uploadedText = item.textualUploadDate.orEmpty(),
                            isLive = item.streamType == StreamType.LIVE_STREAM ||
                                item.streamType == StreamType.AUDIO_LIVE_STREAM
                        )
                    }
                }

                is ChannelInfoItem -> {
                    val cUrl = item.url.orEmpty()
                    val cAvatar = bestImageUrl(item.thumbnails)
                    ChannelAvatarCache.put(cUrl, cAvatar)
                    channels += ChannelSearchItem(
                        name = item.name.orEmpty(),
                        url = cUrl,
                        avatarUrl = cAvatar,
                        subscriberCount = item.subscriberCount,
                        description = TextCleaner.cleanDescription(item.description.orEmpty())
                    )
                }
            }
        }
        return FeedPage(
            videos = videos.distinctBy { it.url },
            shorts = shorts.distinctBy { it.videoId },
            channels = channels.distinctBy { it.url }
        )
    }

    private fun bestImageUrl(images: List<Image>?): String {
        if (images.isNullOrEmpty()) return ""
        return images.maxByOrNull { img ->
            val w = img.width.coerceAtLeast(0)
            val h = img.height.coerceAtLeast(0)
            val url = img.url.orEmpty().lowercase()
            val urlBonus = when {
                "maxresdefault" in url -> 4_000_000L
                "hq720" in url -> 2_000_000L
                "sddefault" in url -> 900_000L
                "hqdefault" in url -> 400_000L
                "mqdefault" in url -> 100_000L
                else -> 0L
            }
            (w.toLong() * h.toLong()) + urlBonus
        }?.url ?: images.first().url.orEmpty()
    }

    private fun parseResolutionHeight(resolution: String?): Int {
        if (resolution.isNullOrBlank()) return 0
        val match = Regex("(\\d+)").find(resolution) ?: return 0
        return match.groupValues[1].toIntOrNull() ?: 0
    }

    private fun buildQualityLabel(resolution: String?, fps: Int): String {
        val base = resolution?.takeIf { it.isNotBlank() } ?: "Auto"
        return if (fps > 30 && !base.endsWith("60")) "$base$fps" else base
    }

    private fun normalizePlayableVideoUrl(rawUrl: String): String {
        val trimmed = rawUrl.trim()
        val id = VideoCode.extractAnyVideoId(trimmed)
        return if (!id.isNullOrBlank()) "https://www.youtube.com/watch?v=$id" else trimmed
    }
}
