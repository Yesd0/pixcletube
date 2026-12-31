package com.glasstube.app.data.extractor

import android.content.Context
import com.glasstube.app.data.local.PlaylistItemEntity
import com.glasstube.app.data.local.SearchHistoryEntity
import com.glasstube.app.data.local.SubscriptionEntity
import com.glasstube.app.data.local.WatchHistoryEntity
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sqrt

/**
 * Interaction types mapped directly to numeric interest-profile weight deltas.
 */
enum class InteractionType(val weight: Double) {
    INTERESTED(6.0),            // Explicit "Interested" boost from 3-dots menu
    WATCH_COMPLETE(5.0),        // Watched > 70%
    LIKE(4.0),                  // Liked video
    SHARE(4.0),                 // Shared video
    DOWNLOAD(4.0),              // Downloaded video offline
    SUBSCRIBE(4.0),             // Subscribed to creator
    SAVE_PLAYLIST(3.5),         // Saved to playlist / Watch later
    REWATCH(3.0),               // Rewatched video
    WATCH_PARTIAL(2.0),         // Watched 20% to 70%
    COMMENT_OPEN(1.5),          // Opened comments / live chat
    SKIP(-2.5),                 // Skipped < 15%
    DISMISS(-2.5),              // Explicitly dismissed
    UNCLICKED_IMPRESSION(-1.5), // Applied after 3 unclicked impressions
    NOT_INTERESTED(-8.0),       // Explicit "Not interested" strong penalty
    MUTE_CHANNEL(-10.0)         // Explicit "Don't recommend channel"
}

data class TasteSummary(
    val topCategories: List<String> = emptyList(),
    val topTopics: List<String> = emptyList(),
    val interestedCount: Int = 0,
    val dismissedCount: Int = 0,
    val mutedChannelsCount: Int = 0,
    val totalSignals: Int = 0
)

/**
 * Lightweight metadata representation derived purely from existing video fields.
 */
data class VideoMetadata(
    val videoId: String,
    val title: String,
    val description: String = "",
    val tags: List<String> = emptyList(),
    val category: String = "",
    val channelUrl: String = "",
    val channelName: String = "",
    val viewCount: Long = 0L,
    val likeCount: Long = 0L,
    val uploadTimestampMs: Long = 0L,
    val uploadedText: String = "",
    val durationSeconds: Long = 0L,
    val isLive: Boolean = false,
    val source: String = "interest"
)

data class ScoreBreakdown(
    val total: Double,
    val similarity: Double,
    val freshness: Double,
    val popularity: Double,
    val penalty: Double
)

data class ScoredCandidate(
    val video: VideoItem,
    val metadata: VideoMetadata,
    val tokens: Set<String>,
    val category: String,
    val tagCluster: String,
    val breakdown: ScoreBreakdown
)

/**
 * Persistent JSON-backed user interest profile with daily 0.90 decay multiplier.
 */
data class UserInterestProfile(
    val tagWeights: MutableMap<String, Double> = HashMap(),
    val categoryWeights: MutableMap<String, Double> = HashMap(),
    val creatorWeights: MutableMap<String, Double> = HashMap(),
    val unclickedImpressions: MutableMap<String, Int> = LinkedHashMap(),
    val impressionPenalizedIds: MutableSet<String> = HashSet(),
    val watchedVideoIds: MutableSet<String> = LinkedHashSet(),
    val dismissedVideoIds: MutableSet<String> = HashSet(),
    val interestedVideoIds: MutableSet<String> = LinkedHashSet(),
    val mutedChannelKeys: MutableSet<String> = LinkedHashSet(),
    var preferredDurationSec: Double = 600.0,
    var durationSamples: Int = 0,
    var totalSignalsCount: Int = 0,
    var lastDecayTimestampMs: Long = System.currentTimeMillis()
)

private data class CachedCandidatePool(
    val createdAtMs: Long,
    val cacheKey: String,
    val candidates: List<ScoredCandidate>
)

data class RawCandidate(
    val video: VideoItem,
    val metadata: VideoMetadata,
    val tokens: Set<String>,
    val category: String,
    val tagCluster: String
)

/**
 * Lightweight, ultra-fast, rule-based + vector-lite (TF-IDF) on-device recommendation engine.
 *
 * Core components:
 *  1) Local cache storing pre-scored candidate pools for 20 minutes (within 15–30 min TTL)
 *     alongside a JSON user interest profile with a 0.90 daily decay multiplier.
 *  2) Real-time interaction tracking (+5.0 >70% watch, +4.0 like/share/subscribe,
 *     +2.0 20–70% watch, -2.5 skip <15% / dismiss, -1.5 after 3 unclicked impressions).
 *  3) Fast scoring formula: 50% TF-IDF tag/keyword similarity + 25% upload freshness decay
 *     + 25% normalized view-to-like popularity minus watched/dismissed/impression penalties.
 *  4) Anti-filter-bubble feed re-ranker: removes watched IDs, caps each creator at 2 per
 *     10-item window, caps any category or tag cluster at 40% of the feed, reserves every
 *     6th and 7th slot for discovery outside the user's top 2 tags, and provides a
 *     cold-start fallback blending trending videos with four distinct categories.
 */
class RecommendationEngine(context: Context) {

    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val lock = Any()
    private val persistExecutor = java.util.concurrent.Executors.newSingleThreadExecutor { r ->
        Thread(r, "pixcle-recsys-io").apply { isDaemon = true }
    }
    @Volatile
    private var persistScheduled = false

    private val profile = UserInterestProfile()
    private var cachedPool: CachedCandidatePool? = null
    private var lastBootstrapSignature: String = ""

    init {
        loadProfile()
        synchronized(lock) {
            applyDailyDecayLocked(System.currentTimeMillis())
        }
    }

    // -------------------------------------------------------------------------
    // 1. Interaction Tracking
    // -------------------------------------------------------------------------

    fun recordInteraction(
        type: InteractionType,
        videoId: String,
        title: String,
        description: String = "",
        tags: List<String> = emptyList(),
        category: String = "",
        channelUrl: String = "",
        channelName: String = ""
    ) {
        if (videoId.isBlank() && title.isBlank()) return
        val now = System.currentTimeMillis()
        val resolvedCategory = category.ifBlank { inferCategory(title, description, tags, channelName) }
        val extractedTags = buildMetadataTokens(title, description, tags, channelName)

        synchronized(lock) {
            applyDailyDecayLocked(now)

            when (type) {
                InteractionType.INTERESTED -> {
                    if (videoId.isNotBlank()) {
                        profile.interestedVideoIds.add(videoId)
                        profile.dismissedVideoIds.remove(videoId)
                        profile.unclickedImpressions.remove(videoId)
                        profile.impressionPenalizedIds.remove(videoId)
                    }
                    val cKey = normalizeCreatorKey(channelUrl, channelName)
                    if (cKey.isNotBlank()) profile.mutedChannelKeys.remove(cKey)
                }

                InteractionType.WATCH_COMPLETE,
                InteractionType.WATCH_PARTIAL,
                InteractionType.REWATCH -> {
                    if (videoId.isNotBlank()) {
                        profile.watchedVideoIds.add(videoId)
                        profile.dismissedVideoIds.remove(videoId)
                        profile.unclickedImpressions.remove(videoId)
                        profile.impressionPenalizedIds.remove(videoId)
                    }
                }

                InteractionType.SKIP,
                InteractionType.DISMISS,
                InteractionType.NOT_INTERESTED -> {
                    if (videoId.isNotBlank()) {
                        profile.dismissedVideoIds.add(videoId)
                        profile.interestedVideoIds.remove(videoId)
                        profile.unclickedImpressions.remove(videoId)
                    }
                }

                InteractionType.MUTE_CHANNEL -> {
                    val cKey = normalizeCreatorKey(channelUrl, channelName)
                    if (cKey.isNotBlank()) profile.mutedChannelKeys.add(cKey)
                    if (videoId.isNotBlank()) {
                        profile.dismissedVideoIds.add(videoId)
                        profile.interestedVideoIds.remove(videoId)
                    }
                }

                InteractionType.LIKE,
                InteractionType.SHARE,
                InteractionType.DOWNLOAD,
                InteractionType.SAVE_PLAYLIST,
                InteractionType.COMMENT_OPEN,
                InteractionType.SUBSCRIBE -> {
                    if (videoId.isNotBlank()) {
                        profile.unclickedImpressions.remove(videoId)
                    }
                }

                InteractionType.UNCLICKED_IMPRESSION -> Unit
            }

            if (type != InteractionType.UNCLICKED_IMPRESSION) {
                profile.totalSignalsCount++
            }

            val delta = type.weight
            applyTagDeltasLocked(extractedTags, delta)
            if (resolvedCategory.isNotBlank() && resolvedCategory != CATEGORY_GENERAL) {
                applyWeightDeltaLocked(profile.categoryWeights, resolvedCategory, delta)
            }
            val cKey = normalizeCreatorKey(channelUrl, channelName)
            if (cKey.isNotBlank()) {
                val creatorFactor = when (type) {
                    InteractionType.SUBSCRIBE,
                    InteractionType.MUTE_CHANNEL -> 1.25
                    InteractionType.INTERESTED -> 1.0
                    InteractionType.NOT_INTERESTED -> 0.5
                    else -> 0.75
                }
                applyWeightDeltaLocked(profile.creatorWeights, cKey, delta * creatorFactor)
            }

            trimProfileLocked()
            persistProfileLocked()
        }
    }

    fun recordWatchSignal(
        videoUrl: String,
        title: String,
        channelUrl: String,
        channelName: String,
        positionMs: Long,
        durationSeconds: Long
    ) {
        if (videoUrl.isBlank() || title.isBlank()) return
        val ratio = if (durationSeconds > 5L) {
            (positionMs / 1000.0 / durationSeconds.toDouble()).coerceIn(0.0, 1.0)
        } else {
            0.35
        }

        val type = when {
            ratio > 0.70 -> InteractionType.WATCH_COMPLETE // +5.0
            ratio >= 0.20 -> InteractionType.WATCH_PARTIAL // +2.0
            durationSeconds > 20L && ratio < 0.15 -> InteractionType.SKIP // -2.5
            else -> InteractionType.WATCH_PARTIAL // short/unknown clip treated gently
        }

        if (type != InteractionType.SKIP && durationSeconds in 20L..7_200L && ratio >= 0.30) {
            synchronized(lock) {
                val alpha = if (profile.durationSamples < 5) 0.35 else 0.12
                profile.preferredDurationSec =
                    profile.preferredDurationSec * (1.0 - alpha) + durationSeconds * alpha
                profile.durationSamples++
            }
        }

        recordInteraction(
            type = type,
            videoId = videoUrl,
            title = title,
            channelUrl = channelUrl,
            channelName = channelName
        )
    }

    fun recordPositiveFeedback(
        title: String,
        channelUrl: String,
        channelName: String,
        strength: Double = InteractionType.LIKE.weight,
        videoId: String = "",
        type: InteractionType = InteractionType.LIKE
    ) {
        // Keep exact enum weights when matching default strengths; support custom caller strength cleanly
        val now = System.currentTimeMillis()
        val resolvedCategory = inferCategory(title, "", emptyList(), channelName)
        val tokens = buildMetadataTokens(title, "", emptyList(), channelName)

        synchronized(lock) {
            applyDailyDecayLocked(now)
            if (videoId.isNotBlank()) profile.unclickedImpressions.remove(videoId)
            applyTagDeltasLocked(tokens, strength)
            if (resolvedCategory != CATEGORY_GENERAL) {
                applyWeightDeltaLocked(profile.categoryWeights, resolvedCategory, strength)
            }
            val cKey = normalizeCreatorKey(channelUrl, channelName)
            if (cKey.isNotBlank()) {
                val creatorScale = if (type == InteractionType.SUBSCRIBE) 1.2 else 0.7
                applyWeightDeltaLocked(profile.creatorWeights, cKey, strength * creatorScale)
            }
            trimProfileLocked()
            persistProfileLocked()
        }
    }

    fun recordSearchQuery(query: String) {
        val tokens = buildMetadataTokens(query, "", emptyList(), "")
        if (tokens.isEmpty()) return
        val now = System.currentTimeMillis()
        val cat = inferCategory(query, "", emptyList(), "")

        synchronized(lock) {
            applyDailyDecayLocked(now)
            applyTagDeltasLocked(tokens, 3.0)
            if (cat != CATEGORY_GENERAL) {
                applyWeightDeltaLocked(profile.categoryWeights, cat, 2.5)
            }
            trimProfileLocked()
            persistProfileLocked()
        }
    }

    fun dismissVideo(video: VideoItem) {
        recordInteraction(
            type = InteractionType.DISMISS,
            videoId = video.url,
            title = video.title,
            channelUrl = video.channelUrl,
            channelName = video.channelName
        )
    }

    fun markInterested(video: VideoItem) {
        recordInteraction(
            type = InteractionType.INTERESTED,
            videoId = video.url,
            title = video.title,
            channelUrl = video.channelUrl,
            channelName = video.channelName
        )
    }

    fun markNotInterested(video: VideoItem) {
        recordInteraction(
            type = InteractionType.NOT_INTERESTED,
            videoId = video.url,
            title = video.title,
            channelUrl = video.channelUrl,
            channelName = video.channelName
        )
    }

    fun muteChannel(channelUrl: String, channelName: String, triggerVideo: VideoItem? = null) {
        recordInteraction(
            type = InteractionType.MUTE_CHANNEL,
            videoId = triggerVideo?.url.orEmpty(),
            title = triggerVideo?.title ?: channelName,
            channelUrl = channelUrl,
            channelName = channelName
        )
    }

    fun isVideoInterested(videoUrl: String): Boolean = synchronized(lock) {
        videoUrl in profile.interestedVideoIds
    }

    fun isChannelMuted(channelUrl: String, channelName: String): Boolean = synchronized(lock) {
        val key = normalizeCreatorKey(channelUrl, channelName)
        key.isNotBlank() && key in profile.mutedChannelKeys
    }

    fun getTasteSummary(): TasteSummary = synchronized(lock) {
        val topCats = profile.categoryWeights.entries
            .filter { it.value > 0.5 && it.key != CATEGORY_GENERAL }
            .sortedByDescending { it.value }
            .map { it.key }
            .take(4)
        val topTopics = profile.tagWeights.entries
            .filter { it.value > 0.6 && ' ' !in it.key && it.key.length >= 3 }
            .sortedByDescending { it.value }
            .map { it.key }
            .take(6)
        TasteSummary(
            topCategories = topCats,
            topTopics = topTopics,
            interestedCount = profile.interestedVideoIds.size,
            dismissedCount = profile.dismissedVideoIds.size,
            mutedChannelsCount = profile.mutedChannelKeys.size,
            totalSignals = profile.totalSignalsCount
        )
    }

    fun resetTasteProfile() {
        synchronized(lock) {
            profile.tagWeights.clear()
            profile.categoryWeights.clear()
            profile.creatorWeights.clear()
            profile.unclickedImpressions.clear()
            profile.impressionPenalizedIds.clear()
            profile.watchedVideoIds.clear()
            profile.dismissedVideoIds.clear()
            profile.interestedVideoIds.clear()
            profile.mutedChannelKeys.clear()
            profile.preferredDurationSec = 600.0
            profile.durationSamples = 0
            profile.totalSignalsCount = 0
            profile.lastDecayTimestampMs = System.currentTimeMillis()
            cachedPool = null
            lastBootstrapSignature = ""
            persistProfileLocked()
        }
    }

    /**
     * Tracks unclicked impressions. After 3 unclicked impressions of a video,
     * applies the -1.5 penalty to its tags and category (once per video).
     */
    fun recordImpressions(videos: List<VideoItem>) {
        if (videos.isEmpty()) return
        val now = System.currentTimeMillis()
        synchronized(lock) {
            applyDailyDecayLocked(now)
            videos.forEach { v ->
                val id = v.url
                if (id.isBlank() || id in profile.watchedVideoIds) return@forEach
                val nextCount = (profile.unclickedImpressions[id] ?: 0) + 1
                profile.unclickedImpressions[id] = nextCount
                if (nextCount >= UNCLICKED_PENALTY_THRESHOLD && id !in profile.impressionPenalizedIds) {
                    profile.impressionPenalizedIds.add(id)
                    val tokens = buildMetadataTokens(v.title, "", emptyList(), v.channelName)
                    val cat = inferCategory(v.title, "", emptyList(), v.channelName)
                    applyTagDeltasLocked(tokens, InteractionType.UNCLICKED_IMPRESSION.weight)
                    if (cat != CATEGORY_GENERAL) {
                        applyWeightDeltaLocked(
                            profile.categoryWeights,
                            cat,
                            InteractionType.UNCLICKED_IMPRESSION.weight
                        )
                    }
                }
            }
            while (profile.unclickedImpressions.size > MAX_IMPRESSIONS) {
                val oldest = profile.unclickedImpressions.entries.firstOrNull()?.key ?: break
                profile.unclickedImpressions.remove(oldest)
                profile.impressionPenalizedIds.remove(oldest)
            }
            trimProfileLocked()
            persistProfileLocked()
        }
    }

    // -------------------------------------------------------------------------
    // 2. Room History Sync & Top Topic Retrieval
    // -------------------------------------------------------------------------

    fun bootstrapFromRoom(
        watchHistory: List<WatchHistoryEntity>,
        searchHistory: List<SearchHistoryEntity>,
        subscriptions: List<SubscriptionEntity>,
        playlistItems: List<PlaylistItemEntity> = emptyList()
    ) {
        val sig = buildString {
            append(watchHistory.size).append(':').append(watchHistory.firstOrNull()?.videoUrl.orEmpty()).append('|')
            append(searchHistory.size).append(':').append(searchHistory.firstOrNull()?.query.orEmpty()).append('|')
            append(subscriptions.size).append('|').append(playlistItems.size)
        }
        synchronized(lock) {
            if (sig == lastBootstrapSignature && profile.tagWeights.isNotEmpty()) return
            lastBootstrapSignature = sig
            val now = System.currentTimeMillis()
            applyDailyDecayLocked(now)

            watchHistory.take(60).forEach { w ->
                profile.watchedVideoIds.add(w.videoUrl)
                val ageDays = ((now - w.watchedAt).coerceAtLeast(0L) / MS_PER_DAY)
                val decay = DAILY_DECAY_FACTOR.pow(ageDays)
                val ratio = if (w.durationSeconds > 5L) {
                    (w.positionMs / 1000.0 / w.durationSeconds.toDouble()).coerceIn(0.0, 1.0)
                } else 0.45
                val baseWeight = when {
                    ratio > 0.70 -> InteractionType.WATCH_COMPLETE.weight
                    ratio >= 0.20 -> InteractionType.WATCH_PARTIAL.weight
                    w.durationSeconds > 20L && ratio < 0.15 -> InteractionType.SKIP.weight
                    else -> InteractionType.WATCH_PARTIAL.weight
                }
                val scaled = baseWeight * decay * 0.45
                val tokens = buildMetadataTokens(w.title, "", emptyList(), w.channelName)
                val cat = inferCategory(w.title, "", emptyList(), w.channelName)
                applyTagDeltasLocked(tokens, scaled)
                if (cat != CATEGORY_GENERAL) applyWeightDeltaLocked(profile.categoryWeights, cat, scaled)
                val cKey = normalizeCreatorKey(w.channelUrl, w.channelName)
                if (cKey.isNotBlank()) applyWeightDeltaLocked(profile.creatorWeights, cKey, scaled * 0.7)
            }

            searchHistory.take(25).forEach { s ->
                val ageDays = ((now - s.searchedAt).coerceAtLeast(0L) / MS_PER_DAY)
                val decay = DAILY_DECAY_FACTOR.pow(ageDays)
                val tokens = buildMetadataTokens(s.query, "", emptyList(), "")
                applyTagDeltasLocked(tokens, 2.8 * decay * 0.5)
                val cat = inferCategory(s.query, "", emptyList(), "")
                if (cat != CATEGORY_GENERAL) applyWeightDeltaLocked(profile.categoryWeights, cat, 2.2 * decay * 0.5)
            }

            playlistItems.take(30).forEach { p ->
                val tokens = buildMetadataTokens(p.title, "", emptyList(), p.channelName)
                applyTagDeltasLocked(tokens, InteractionType.SHARE.weight * 0.45)
                val cat = inferCategory(p.title, "", emptyList(), p.channelName)
                if (cat != CATEGORY_GENERAL) {
                    applyWeightDeltaLocked(profile.categoryWeights, cat, InteractionType.SHARE.weight * 0.4)
                }
            }

            subscriptions.take(40).forEach { sub ->
                val cKey = normalizeCreatorKey(sub.channelUrl, sub.channelName)
                if (cKey.isNotBlank()) {
                    applyWeightDeltaLocked(profile.creatorWeights, cKey, InteractionType.SUBSCRIBE.weight * 0.6)
                }
            }

            trimProfileLocked()
            persistProfileLocked()
        }
    }

    fun topPersonalizedTopicQueries(maxCount: Int = 6): List<String> {
        val now = System.currentTimeMillis()
        synchronized(lock) {
            applyDailyDecayLocked(now)
            val ranked = profile.tagWeights.entries
                .asSequence()
                .filter { it.value > 0.35 && it.key.length >= 3 }
                .sortedByDescending { it.value }
                .map { it.key }
                .take(maxCount * 3)
                .toList()

            val chosen = mutableListOf<String>()
            for (cand in ranked) {
                if (chosen.size >= maxCount) break
                val redundant = chosen.any { existing ->
                    existing == cand || existing.contains(cand) || cand.contains(existing)
                }
                if (!redundant) chosen += cand
            }
            return chosen
        }
    }

    fun getTopTwoTagsSnapshot(): Set<String> = synchronized(lock) {
        profile.tagWeights.entries
            .asSequence()
            .filter { it.value > 0.0 && ' ' !in it.key }
            .sortedByDescending { it.value }
            .map { it.key }
            .take(2)
            .toSet()
    }

    fun getProfileSnapshot(): UserInterestProfile = synchronized(lock) {
        profile.copy(
            tagWeights = HashMap(profile.tagWeights),
            categoryWeights = HashMap(profile.categoryWeights),
            creatorWeights = HashMap(profile.creatorWeights),
            unclickedImpressions = LinkedHashMap(profile.unclickedImpressions),
            impressionPenalizedIds = HashSet(profile.impressionPenalizedIds),
            watchedVideoIds = LinkedHashSet(profile.watchedVideoIds),
            dismissedVideoIds = HashSet(profile.dismissedVideoIds),
            interestedVideoIds = LinkedHashSet(profile.interestedVideoIds),
            mutedChannelKeys = LinkedHashSet(profile.mutedChannelKeys)
        )
    }

    fun invalidateCandidateCache() {
        synchronized(lock) { cachedPool = null }
    }

    // -------------------------------------------------------------------------
    // 3. Candidate Pooling, Cold-Start Fallback & Feed Generation
    // -------------------------------------------------------------------------

    /**
     * Generates a diverse, anti-filter-bubble personalized Home feed.
     * Uses a 20-minute cached candidate pool when available so re-ranks run in milliseconds.
     */
    suspend fun generateHomeRecommendations(
        repository: YoutubeRepository,
        watchHistory: List<WatchHistoryEntity>,
        searchHistory: List<SearchHistoryEntity>,
        subscriptions: List<SubscriptionEntity>,
        playlistItems: List<PlaylistItemEntity> = emptyList(),
        targetCount: Int = 36,
        forceRefresh: Boolean = false
    ): List<VideoItem> = coroutineScope {
        val isColdStart = watchHistory.isEmpty() &&
            searchHistory.isEmpty() &&
            subscriptions.isEmpty() &&
            playlistItems.isEmpty()

        if (isColdStart) {
            return@coroutineScope generateColdStartFeed(
                repository = repository,
                targetCount = targetCount,
                forceRefresh = forceRefresh
            )
        }

        bootstrapFromRoom(watchHistory, searchHistory, subscriptions, playlistItems)

        val now = System.currentTimeMillis()
        val extraWatchedIds = watchHistory.map { it.videoUrl }.toSet()
        val cacheKey = buildString {
            append("home|")
            append(searchHistory.firstOrNull()?.query.orEmpty()).append('|')
            append(subscriptions.size).append('|')
            append(watchHistory.firstOrNull()?.videoUrl.orEmpty())
        }

        val snapshotProfile = getProfileSnapshot()

        // Fast path: reuse pre-scored candidate pool within 20-minute TTL
        val hitPool = synchronized(lock) {
            val pool = cachedPool
            if (!forceRefresh && pool != null && pool.cacheKey == cacheKey && (now - pool.createdAtMs) < CANDIDATE_POOL_TTL_MS) {
                pool
            } else null
        }

        val scoredCandidates = if (hitPool != null) {
            // Re-score cached candidates in <2 ms using latest profile weights & penalties
            val rawRehydrated = hitPool.candidates.map { sc ->
                RawCandidate(sc.video, sc.metadata, sc.tokens, sc.category, sc.tagCluster)
            }
            scoreCandidates(rawRehydrated, snapshotProfile, extraWatchedIds, now)
        } else {
            val rawPool = buildPersonalizedCandidatePool(
                repository = repository,
                watchHistory = watchHistory,
                searchHistory = searchHistory,
                subscriptions = subscriptions
            )
            val scored = scoreCandidates(rawPool, snapshotProfile, extraWatchedIds, now)
            if (scored.isNotEmpty()) {
                synchronized(lock) {
                    cachedPool = CachedCandidatePool(
                        createdAtMs = now,
                        cacheKey = cacheKey,
                        candidates = scored
                    )
                }
            }
            scored
        }

        if (scoredCandidates.isEmpty()) return@coroutineScope emptyList()

        rerankFeed(
            scoredCandidates = scoredCandidates,
            profile = snapshotProfile,
            extraWatchedIds = extraWatchedIds,
            targetCount = targetCount
        )
    }

    /**
     * Generates an infinite stream of fresh Home recommendations beyond the initial batch,
     * rotating through personalized topics, related videos, subscriptions, and discovery categories.
     */
    suspend fun generateMoreHomeRecommendations(
        repository: YoutubeRepository,
        watchHistory: List<WatchHistoryEntity>,
        searchHistory: List<SearchHistoryEntity>,
        subscriptions: List<SubscriptionEntity>,
        excludeUrls: Set<String>,
        round: Int,
        targetCount: Int = 20
    ): List<VideoItem> = coroutineScope {
        repository.ensureInitialized()
        val now = System.currentTimeMillis()
        val snapshotProfile = getProfileSnapshot()
        val modifiers = listOf("latest", "popular", "explained", "best", "highlights", "documentary", "review", "2026")
        val mod = modifiers[round.coerceAtLeast(0) % modifiers.size]

        val coreTopics = buildList {
            topPersonalizedTopicQueries(8).forEach { q -> add(q) }
            searchHistory.take(6).map { it.query.trim() }.filter { it.length >= 3 }.forEach { q ->
                if (none { it.equals(q, ignoreCase = true) }) add(q)
            }
        }
        val extraDiscovery = listOf(
            "Science & Tech" to "science engineering $mod",
            "Education" to "history documentary $mod",
            "Music" to "live music session $mod",
            "Gaming" to "gaming gameplay $mod",
            "Sports" to "sports highlights $mod",
            "Lifestyle" to "travel food vlog $mod",
            "Comedy" to "comedy standup $mod",
            "Cinema" to "filmmaking movie essay $mod"
        )

        val pickedQueries = mutableListOf<Pair<String, String>>()
        if (coreTopics.isNotEmpty()) {
            val t1 = coreTopics[(round * 2) % coreTopics.size]
            pickedQueries += ("interest" to "$t1 $mod")
            if (coreTopics.size > 1) {
                val t2 = coreTopics[(round * 2 + 1) % coreTopics.size]
                pickedQueries += ("interest" to t2)
            }
        }
        val d1 = extraDiscovery[round % extraDiscovery.size]
        val d2 = extraDiscovery[(round + 3) % extraDiscovery.size]
        pickedQueries += ("discovery:${d1.first}" to d1.second)
        pickedQueries += ("discovery:${d2.first}" to d2.second)

        val gate = Semaphore(permits = 4)
        val jobs = mutableListOf<Deferred<List<RawCandidate>>>()
        pickedQueries.distinctBy { it.second.lowercase() }.forEach { (srcTag, query) ->
            val forcedCat = if (srcTag.startsWith("discovery:")) srcTag.removePrefix("discovery:") else ""
            val src = if (forcedCat.isNotBlank()) "discovery" else "interest"
            jobs += async(Dispatchers.IO) {
                gate.withPermit {
                    runCatching {
                        repository.search(query, null).videos
                            .take(12)
                            .map { it.toRawCandidate(source = src, forcedCategory = forcedCat) }
                    }.getOrDefault(emptyList())
                }
            }
        }

        // Also seed related videos from rotating watch history items
        val seedVideo = watchHistory.take(12).getOrNull(round % max(1, minOf(12, watchHistory.size)))
        if (seedVideo != null) {
            jobs += async(Dispatchers.IO) {
                gate.withPermit {
                    runCatching {
                        repository.fetchVideoDetails(seedVideo.videoUrl).relatedVideos
                            .take(10)
                            .map { it.toRawCandidate(source = "related") }
                    }.getOrDefault(emptyList())
                }
            }
        }

        if (subscriptions.isNotEmpty() && round % 2 == 0) {
            val sub = subscriptions[round % subscriptions.size]
            jobs += async(Dispatchers.IO) {
                gate.withPermit {
                    runCatching {
                        repository.fetchChannelDetails(sub.channelUrl).videos
                            .drop(2)
                            .take(8)
                            .map { it.toRawCandidate(source = "creator") }
                    }.getOrDefault(emptyList())
                }
            }
        }

        val rawPool = jobs.awaitAll()
            .flatten()
            .distinctBy { it.video.url }
            .filter { it.video.url !in excludeUrls }

        if (rawPool.isEmpty()) return@coroutineScope emptyList()

        val scored = scoreCandidates(rawPool, snapshotProfile, excludeUrls, now)
        val reranked = rerankFeed(
            scoredCandidates = scored,
            profile = snapshotProfile,
            extraWatchedIds = excludeUrls,
            targetCount = targetCount
        )
        if (reranked.isNotEmpty()) {
            reranked
        } else {
            scored.sortedByDescending { it.breakdown.total }
                .map { it.video }
                .filter { it.url !in excludeUrls }
                .take(targetCount)
        }
    }

    /**
     * Cold-start fallback for new users: blends Trending videos with 4 distinct categories,
     * routed through the same diversity re-ranker so no creator or category dominates.
     */
    suspend fun generateColdStartFeed(
        repository: YoutubeRepository,
        targetCount: Int = 36,
        forceRefresh: Boolean = false
    ): List<VideoItem> = coroutineScope {
        val now = System.currentTimeMillis()
        val cacheKey = "cold_start"
        val snapshotProfile = getProfileSnapshot()

        val hitPool = synchronized(lock) {
            val pool = cachedPool
            if (!forceRefresh && pool != null && pool.cacheKey == cacheKey && (now - pool.createdAtMs) < CANDIDATE_POOL_TTL_MS) {
                pool
            } else null
        }

        val scoredCandidates = if (hitPool != null) {
            hitPool.candidates
        } else {
            repository.ensureInitialized()
            val gate = Semaphore(permits = 4)
            val jobs = mutableListOf<Deferred<List<RawCandidate>>>()

            jobs += async(Dispatchers.IO) {
                gate.withPermit {
                    runCatching {
                        repository.fetchTrending(null).videos
                            .take(14)
                            .map { it.toRawCandidate(source = "trending") }
                    }.getOrDefault(emptyList())
                }
            }

            COLD_START_CATEGORIES.forEach { (catName, query) ->
                jobs += async(Dispatchers.IO) {
                    gate.withPermit {
                        runCatching {
                            repository.search(query, null).videos
                                .take(10)
                                .map { it.toRawCandidate(source = "discovery", forcedCategory = catName) }
                        }.getOrDefault(emptyList())
                    }
                }
            }

            val rawPool = jobs.awaitAll()
                .flatten()
                .distinctBy { it.video.url }

            val scored = scoreCandidates(rawPool, snapshotProfile, emptySet(), now)
            if (scored.isNotEmpty()) {
                synchronized(lock) {
                    cachedPool = CachedCandidatePool(
                        createdAtMs = now,
                        cacheKey = cacheKey,
                        candidates = scored
                    )
                }
            }
            scored
        }

        if (scoredCandidates.isEmpty()) return@coroutineScope emptyList()

        // Interleave Trending + 4 distinct categories cleanly through our anti-bubble re-ranker
        val buckets = scoredCandidates
            .groupBy { if (it.metadata.source == "trending") "Trending" else it.category }
            .mapValues { (_, list) -> list.sortedByDescending { it.breakdown.total }.toMutableList() }

        val bucketOrder = listOf("Trending") + COLD_START_CATEGORIES.map { it.first }
        val blended = mutableListOf<ScoredCandidate>()
        var round = 0
        while (blended.size < targetCount * 2 && round < 20) {
            var added = false
            for (bKey in bucketOrder) {
                val list = buckets[bKey] ?: continue
                if (list.isNotEmpty()) {
                    blended += list.removeAt(0)
                    added = true
                }
            }
            if (!added) break
            round++
        }

        rerankFeed(
            scoredCandidates = blended.distinctBy { it.video.url },
            profile = snapshotProfile,
            extraWatchedIds = emptySet(),
            targetCount = targetCount,
            preserveOrderWeight = true
        )
    }

    private suspend fun buildPersonalizedCandidatePool(
        repository: YoutubeRepository,
        watchHistory: List<WatchHistoryEntity>,
        searchHistory: List<SearchHistoryEntity>,
        subscriptions: List<SubscriptionEntity>
    ): List<RawCandidate> = coroutineScope {
        repository.ensureInitialized()
        val coreTopics = buildList<String> {
            val graphTopics = topPersonalizedTopicQueries(4)
            val recentSearches = searchHistory.take(3).map { it.query.trim() }.filter { it.length >= 3 }
            (recentSearches.take(2) + graphTopics).forEach { q ->
                if (none { it.equals(q, ignoreCase = true) }) add(q)
            }
        }.take(4)

        val topCats = synchronized(lock) {
            profile.categoryWeights.entries.sortedByDescending { it.value }.map { it.key }.take(2).toSet()
        }
        val discoverySeeds = COLD_START_CATEGORIES
            .filter { (cat, _) -> cat !in topCats }
            .shuffled()
            .take(2)

        val gate = Semaphore(permits = 4)
        val jobs = mutableListOf<Deferred<List<RawCandidate>>>()

        // Interest topic candidates
        coreTopics.forEach { topic ->
            jobs += async(Dispatchers.IO) {
                gate.withPermit {
                    runCatching {
                        repository.search(topic, null).videos
                            .take(10)
                            .map { it.toRawCandidate(source = "interest") }
                    }.getOrDefault(emptyList())
                }
            }
        }

        // Discovery candidates deliberately outside top 2 categories/tags
        discoverySeeds.forEach { (catName, query) ->
            jobs += async(Dispatchers.IO) {
                gate.withPermit {
                    runCatching {
                        repository.search(query, null).videos
                            .take(8)
                            .map { it.toRawCandidate(source = "discovery", forcedCategory = catName) }
                    }.getOrDefault(emptyList())
                }
            }
        }

        // Rotating subscribed creators (max 3 uploads each)
        subscriptions.shuffled().take(3).forEach { sub ->
            jobs += async(Dispatchers.IO) {
                gate.withPermit {
                    runCatching {
                        repository.fetchChannelDetails(sub.channelUrl).videos
                            .take(3)
                            .map { it.toRawCandidate(source = "creator") }
                    }.getOrDefault(emptyList())
                }
            }
        }

        // Single completed watch related seed + trending pulse
        val seedWatch = watchHistory
            .filter { it.durationSeconds <= 0L || it.positionMs > it.durationSeconds * 400L }
            .take(8)
            .shuffled()
            .firstOrNull()
        if (seedWatch != null) {
            jobs += async(Dispatchers.IO) {
                gate.withPermit {
                    runCatching {
                        repository.fetchVideoDetails(seedWatch.videoUrl).relatedVideos
                            .take(8)
                            .map { it.toRawCandidate(source = "related") }
                    }.getOrDefault(emptyList())
                }
            }
        }

        jobs += async(Dispatchers.IO) {
            gate.withPermit {
                runCatching {
                    repository.fetchTrending(null).videos
                        .take(12)
                        .map { it.toRawCandidate(source = "trending") }
                }.getOrDefault(emptyList())
            }
        }

        jobs.awaitAll().flatten().distinctBy { it.video.url }
    }

    // -------------------------------------------------------------------------
    // 4. Fast Scoring Engine: 50% TF-IDF + 25% Freshness + 25% Popularity - Penalties
    // -------------------------------------------------------------------------

    fun scoreCandidates(
        candidates: List<RawCandidate>,
        snapshotProfile: UserInterestProfile,
        extraWatchedIds: Set<String> = emptySet(),
        nowMs: Long = System.currentTimeMillis()
    ): List<ScoredCandidate> {
        if (candidates.isEmpty()) return emptyList()

        // Lightweight corpus IDF built directly over candidate pool in <1 ms
        val docCount = candidates.size.toDouble()
        val df = HashMap<String, Int>()
        candidates.forEach { cand ->
            cand.tokens.forEach { tok -> df[tok] = (df[tok] ?: 0) + 1 }
        }
        val idf = HashMap<String, Double>(df.size)
        df.forEach { (tok, freq) ->
            idf[tok] = ln((docCount + 1.0) / (freq.toDouble() + 1.0)) + 1.0
        }

        val maxLogViews = max(
            1.0,
            candidates.maxOfOrNull { log10(max(10.0, it.metadata.viewCount.toDouble())) } ?: 6.0
        )

        val userTagNorm = sqrt(
            snapshotProfile.tagWeights.values.filter { it > 0.0 }.sumOf { it * it }
        ).coerceAtLeast(1.0)

        return candidates.map { cand ->
            val meta = cand.metadata

            // 50% — Lightweight TF-IDF tag/keyword + category similarity [0.0..1.0]
            var weightedOverlap = 0.0
            cand.tokens.forEach { tok ->
                val userW = snapshotProfile.tagWeights[tok] ?: 0.0
                if (userW != 0.0) {
                    val tokIdf = idf[tok] ?: 1.0
                    weightedOverlap += userW * tokIdf
                }
            }
            val catWeight = snapshotProfile.categoryWeights[cand.category] ?: 0.0
            val creatorWeight = snapshotProfile.creatorWeights[normalizeCreatorKey(meta.channelUrl, meta.channelName)] ?: 0.0
            val rawSim = (weightedOverlap / (userTagNorm * sqrt(max(2.0, cand.tokens.size.toDouble())))) +
                (catWeight * 0.035) +
                (creatorWeight * 0.020)
            val similarity = (0.50 + 0.50 * (rawSim / (1.0 + abs(rawSim)))).coerceIn(0.0, 1.0)

            // 25% — Upload freshness decay [0.0..1.0]
            val freshness = computeFreshnessScore(meta.uploadTimestampMs, meta.uploadedText, meta.isLive, nowMs)

            // 25% — Normalized view-to-like popularity [0.0..1.0]
            val normViews = if (meta.viewCount > 0L) {
                (log10(max(10.0, meta.viewCount.toDouble())) / maxLogViews).coerceIn(0.0, 1.0)
            } else 0.35
            val likeRatioScore = if (meta.likeCount > 0L && meta.viewCount > 0L) {
                val ratio = meta.likeCount.toDouble() / meta.viewCount.toDouble()
                (ratio / 0.06).coerceIn(0.0, 1.0) // ~6% like ratio saturates cleanly at 1.0
            } else {
                normViews
            }
            val popularity = (0.65 * normViews + 0.35 * likeRatioScore).coerceIn(0.0, 1.0)

            // Penalties for watched, dismissed/skipped, or >=3 unclicked impressions
            val isWatched = meta.videoId in snapshotProfile.watchedVideoIds || meta.videoId in extraWatchedIds
            val isDismissed = meta.videoId in snapshotProfile.dismissedVideoIds
            val unclickedCount = snapshotProfile.unclickedImpressions[meta.videoId] ?: 0
            val penalty = when {
                isWatched -> 2.0
                isDismissed -> 0.85
                unclickedCount >= UNCLICKED_PENALTY_THRESHOLD -> 0.30
                else -> 0.0
            }

            val total = (0.50 * similarity + 0.25 * freshness + 0.25 * popularity) - penalty
            ScoredCandidate(
                video = cand.video,
                metadata = meta,
                tokens = cand.tokens,
                category = cand.category,
                tagCluster = cand.tagCluster,
                breakdown = ScoreBreakdown(
                    total = total,
                    similarity = similarity,
                    freshness = freshness,
                    popularity = popularity,
                    penalty = penalty
                )
            )
        }
    }

    // -------------------------------------------------------------------------
    // 5. Anti-Filter-Bubble Post-Processing Feed Re-Ranker
    // -------------------------------------------------------------------------

    /**
     * Enforces all diversity rules strictly:
     *  - Removes all already-watched video IDs
     *  - Max 2 videos per creator per 10-item sliding window
     *  - Max 40% of feed from any single category or tag cluster
     *  - Reserves every 6th and 7th slot (0-based index % 10 == 5 or 6, ~20% -> 15%+ guaranteed)
     *    for discovery videos outside the user's top 2 tags
     */
    fun rerankFeed(
        scoredCandidates: List<ScoredCandidate>,
        profile: UserInterestProfile,
        extraWatchedIds: Set<String> = emptySet(),
        targetCount: Int = 36,
        preserveOrderWeight: Boolean = false
    ): List<VideoItem> {
        val watchedAll = profile.watchedVideoIds + extraWatchedIds
        val pool = scoredCandidates
            .distinctBy { it.video.url }
            .filter { sc ->
                val cKey = normalizeCreatorKey(sc.metadata.channelUrl, sc.metadata.channelName)
                sc.video.url !in watchedAll &&
                    sc.video.url !in profile.dismissedVideoIds &&
                    (cKey.isBlank() || cKey !in profile.mutedChannelKeys)
            }
            .let { list -> if (preserveOrderWeight) list.toMutableList() else list.sortedByDescending { it.breakdown.total }.toMutableList() }

        if (pool.isEmpty()) return emptyList()

        val topTwoTags = profile.tagWeights.entries
            .asSequence()
            .filter { it.value > 0.0 && ' ' !in it.key }
            .sortedByDescending { it.value }
            .map { it.key }
            .take(2)
            .toSet()

        val effectiveTarget = targetCount.coerceAtMost(pool.size)
        val maxCategoryCap = max(1, floor(effectiveTarget * MAX_CATEGORY_SHARE).toInt())

        val selected = mutableListOf<ScoredCandidate>()
        val windowCreators = ArrayDeque<String>()
        val categoryCounts = HashMap<String, Int>()
        val clusterCounts = HashMap<String, Int>()

        fun creatorAllowed(creatorKey: String): Boolean {
            if (creatorKey.isBlank()) return true
            return windowCreators.count { it == creatorKey } < MAX_CREATOR_PER_WINDOW
        }

        fun categoryAllowed(cat: String, cluster: String): Boolean {
            val catCount = categoryCounts[cat] ?: 0
            if (catCount >= maxCategoryCap) return false
            if (cluster.isNotBlank() && (clusterCounts[cluster] ?: 0) >= maxCategoryCap) return false
            return true
        }

        fun isDiscoveryOutsideTopTwo(cand: ScoredCandidate): Boolean {
            if (topTwoTags.isEmpty()) return cand.metadata.source == "discovery" || cand.metadata.source == "trending"
            return cand.tokens.none { it in topTwoTags }
        }

        while (pool.isNotEmpty() && selected.size < effectiveTarget) {
            val slotInWindow = selected.size % CREATOR_WINDOW_SIZE
            val isDiscoverySlot = slotInWindow == 5 || slotInWindow == 6 // 6th & 7th slots

            var pickIdx = if (isDiscoverySlot) {
                pool.indexOfFirst { cand ->
                    val cKey = normalizeCreatorKey(cand.metadata.channelUrl, cand.metadata.channelName)
                    isDiscoveryOutsideTopTwo(cand) && creatorAllowed(cKey) && categoryAllowed(cand.category, cand.tagCluster)
                }
            } else {
                -1
            }

            if (pickIdx < 0) {
                pickIdx = pool.indexOfFirst { cand ->
                    val cKey = normalizeCreatorKey(cand.metadata.channelUrl, cand.metadata.channelName)
                    creatorAllowed(cKey) && categoryAllowed(cand.category, cand.tagCluster)
                }
            }

            // Relax category cap only if no strict candidate remains, keeping creator window cap
            if (pickIdx < 0) {
                pickIdx = pool.indexOfFirst { cand ->
                    creatorAllowed(normalizeCreatorKey(cand.metadata.channelUrl, cand.metadata.channelName))
                }
            }

            if (pickIdx < 0) break

            val chosen = pool.removeAt(pickIdx)
            selected += chosen
            val cKey = normalizeCreatorKey(chosen.metadata.channelUrl, chosen.metadata.channelName)
            if (windowCreators.size >= CREATOR_WINDOW_SIZE) windowCreators.removeFirst()
            windowCreators.addLast(cKey)
            categoryCounts[chosen.category] = (categoryCounts[chosen.category] ?: 0) + 1
            if (chosen.tagCluster.isNotBlank()) {
                clusterCounts[chosen.tagCluster] = (clusterCounts[chosen.tagCluster] ?: 0) + 1
            }
        }

        return selected.map { it.video }
    }

    /**
     * Re-ranks Up Next / Related videos for relevance and creator diversity.
     */
    fun rankUpNextVideos(
        currentVideo: VideoDetails,
        rawRelated: List<VideoItem>
    ): List<VideoItem> {
        if (rawRelated.size <= 2) return rawRelated
        val now = System.currentTimeMillis()
        val currentCreator = normalizeCreatorKey(currentVideo.channelUrl, currentVideo.channelName)
        val currentTokens = buildMetadataTokens(currentVideo.title, currentVideo.description, emptyList(), currentVideo.channelName)
        val snapshotProfile = getProfileSnapshot()

        val rawCandidates = rawRelated
            .distinctBy { it.url }
            .filter { item ->
                val cKey = normalizeCreatorKey(item.channelUrl, item.channelName)
                item.url != currentVideo.url &&
                    item.url !in snapshotProfile.dismissedVideoIds &&
                    (cKey.isBlank() || cKey !in snapshotProfile.mutedChannelKeys)
            }
            .map { it.toRawCandidate(source = "related") }

        val scored = scoreCandidates(rawCandidates, snapshotProfile, setOf(currentVideo.url), now)
            .map { sc ->
                val cKey = normalizeCreatorKey(sc.metadata.channelUrl, sc.metadata.channelName)
                val ctxOverlap = jaccardSimilarity(sc.tokens, currentTokens) * 0.45
                val sameCreatorPenalty = if (cKey == currentCreator) -0.55 else 0.0
                Pair(sc, sc.breakdown.total + ctxOverlap + sameCreatorPenalty)
            }
            .sortedByDescending { it.second }
            .toMutableList()

        val result = mutableListOf<VideoItem>()
        val recentCreators = ArrayDeque<String>()
        while (scored.isNotEmpty()) {
            val pickIdx = scored.indexOfFirst { (sc, _) ->
                val cKey = normalizeCreatorKey(sc.metadata.channelUrl, sc.metadata.channelName)
                recentCreators.count { it == cKey } < MAX_CREATOR_PER_WINDOW
            }.takeIf { it >= 0 } ?: 0
            val chosen = scored.removeAt(pickIdx).first
            result += chosen.video
            val cKey = normalizeCreatorKey(chosen.metadata.channelUrl, chosen.metadata.channelName)
            if (recentCreators.size >= CREATOR_WINDOW_SIZE) recentCreators.removeFirst()
            recentCreators.addLast(cKey)
        }
        return result
    }

    // -------------------------------------------------------------------------
    // 6. Internal Helpers: Tokenization, Category Inference, Decay, JSON Storage
    // -------------------------------------------------------------------------

    private fun VideoItem.toRawCandidate(source: String, forcedCategory: String = ""): RawCandidate {
        val cat = forcedCategory.ifBlank { inferCategory(title, "", emptyList(), channelName) }
        val tokens = buildMetadataTokens(title, "", emptyList(), channelName)
        val cluster = tokens.firstOrNull { ' ' !in it } ?: cat.lowercase()
        val meta = VideoMetadata(
            videoId = url,
            title = title,
            category = cat,
            channelUrl = channelUrl,
            channelName = channelName,
            viewCount = viewCount,
            uploadedText = uploadedText,
            durationSeconds = durationSeconds,
            isLive = isLive,
            source = source
        )
        return RawCandidate(this, meta, tokens, cat, cluster)
    }

    private fun buildMetadataTokens(
        title: String,
        description: String,
        tags: List<String>,
        channelName: String
    ): Set<String> {
        val combined = buildString {
            append(title).append(' ')
            if (tags.isNotEmpty()) append(tags.joinToString(" ")).append(' ')
            if (description.isNotBlank()) append(description.take(240)).append(' ')
            append(channelName)
        }
        val unigrams = combined.lowercase()
            .split(NON_WORD_REGEX)
            .map { it.trim() }
            .filter { tok ->
                tok.length >= 3 &&
                    tok !in STOPWORDS &&
                    !tok.all { it.isDigit() }
            }
            .take(18)

        if (unigrams.isEmpty()) return emptySet()
        val out = LinkedHashSet<String>(unigrams.size + 6)
        unigrams.forEach { out.add(it) }
        for (i in 0 until minOf(unigrams.size - 1, 6)) {
            val bigram = "${unigrams[i]} ${unigrams[i + 1]}"
            if (bigram.length in 7..28) out.add(bigram)
        }
        return out
    }

    private fun inferCategory(
        title: String,
        description: String,
        tags: List<String>,
        channelName: String
    ): String {
        val blob = "${title} ${tags.joinToString(" ")} ${description.take(120)} ${channelName}".lowercase()
        val words = blob.split(NON_WORD_REGEX).filter { it.isNotEmpty() }.toSet()
        for ((cat, keywords) in CATEGORY_KEYWORDS) {
            val matched = keywords.any { kw ->
                if (' ' in kw) blob.contains(kw) else kw in words
            }
            if (matched) return cat
        }
        return CATEGORY_GENERAL
    }

    private fun computeFreshnessScore(
        uploadTimestampMs: Long,
        uploadedText: String,
        isLive: Boolean,
        nowMs: Long
    ): Double {
        if (isLive) return 1.0
        val ageDays = if (uploadTimestampMs > 0L) {
            ((nowMs - uploadTimestampMs).coerceAtLeast(0L) / MS_PER_DAY)
        } else {
            parseAgeDays(uploadedText)
        }
        return 0.5.pow(ageDays / FRESHNESS_HALF_LIFE_DAYS).coerceIn(0.0, 1.0)
    }

    private fun parseAgeDays(uploadedText: String): Double {
        val t = uploadedText.lowercase().trim()
        if (t.isEmpty()) return 30.0
        val num = NUMBER_REGEX.find(t)?.value?.toDoubleOrNull() ?: 1.0
        return when {
            t.contains("second") || t.contains("minute") -> 0.05
            t.contains("hour") -> (num / 24.0).coerceAtLeast(0.05)
            t.contains("day") -> num
            t.contains("week") -> num * 7.0
            t.contains("month") -> num * 30.0
            t.contains("year") -> num * 365.0
            else -> 30.0
        }
    }

    private fun applyDailyDecayLocked(nowMs: Long) {
        val elapsedMs = (nowMs - profile.lastDecayTimestampMs).coerceAtLeast(0L)
        val elapsedDays = elapsedMs / MS_PER_DAY
        if (elapsedDays < 0.02) return // ~30 min min step avoids excessive churn

        val factor = DAILY_DECAY_FACTOR.pow(elapsedDays)
        decayMapInPlace(profile.tagWeights, factor)
        decayMapInPlace(profile.categoryWeights, factor)
        decayMapInPlace(profile.creatorWeights, factor)
        profile.lastDecayTimestampMs = nowMs
    }

    private fun decayMapInPlace(map: MutableMap<String, Double>, factor: Double) {
        val iter = map.entries.iterator()
        while (iter.hasNext()) {
            val e = iter.next()
            val decayed = e.value * factor
            if (abs(decayed) < 0.05) {
                iter.remove()
            } else {
                e.setValue(decayed)
            }
        }
    }

    private fun applyTagDeltasLocked(tokens: Set<String>, delta: Double) {
        tokens.forEach { tok ->
            val factor = if (' ' in tok) 1.1 else 1.0
            applyWeightDeltaLocked(profile.tagWeights, tok, delta * factor)
        }
    }

    private fun applyWeightDeltaLocked(map: MutableMap<String, Double>, key: String, delta: Double) {
        if (key.isBlank()) return
        val next = ((map[key] ?: 0.0) + delta).coerceIn(-12.0, 40.0)
        if (abs(next) < 0.05) map.remove(key) else map[key] = next
    }

    private fun trimProfileLocked() {
        trimWeightMap(profile.tagWeights, MAX_TAGS)
        trimWeightMap(profile.categoryWeights, MAX_CATEGORIES)
        trimWeightMap(profile.creatorWeights, MAX_CREATORS)
        while (profile.watchedVideoIds.size > MAX_WATCHED_IDS) {
            val first = profile.watchedVideoIds.firstOrNull() ?: break
            profile.watchedVideoIds.remove(first)
        }
        while (profile.dismissedVideoIds.size > MAX_DISMISSED_IDS) {
            val first = profile.dismissedVideoIds.firstOrNull() ?: break
            profile.dismissedVideoIds.remove(first)
        }
        while (profile.interestedVideoIds.size > MAX_INTERESTED_IDS) {
            val first = profile.interestedVideoIds.firstOrNull() ?: break
            profile.interestedVideoIds.remove(first)
        }
        while (profile.mutedChannelKeys.size > MAX_MUTED_CHANNELS) {
            val first = profile.mutedChannelKeys.firstOrNull() ?: break
            profile.mutedChannelKeys.remove(first)
        }
    }

    private fun trimWeightMap(map: MutableMap<String, Double>, maxSize: Int) {
        if (map.size <= maxSize) return
        val drop = map.entries
            .sortedBy { abs(it.value) }
            .take(map.size - maxSize)
        drop.forEach { map.remove(it.key) }
    }

    private fun jaccardSimilarity(a: Set<String>, b: Set<String>): Double {
        if (a.isEmpty() || b.isEmpty()) return 0.0
        val inter = a.count { it in b }
        if (inter == 0) return 0.0
        return inter.toDouble() / (a.size + b.size - inter).toDouble()
    }

    private fun normalizeCreatorKey(url: String, name: String): String {
        return url.ifBlank { name }.trim().lowercase()
    }

    private fun loadProfile() {
        runCatching {
            val raw = prefs.getString(KEY_PROFILE_JSON, null) ?: return
            val obj = JSONObject(raw)
            synchronized(lock) {
                obj.optJSONObject("tags")?.let { t ->
                    t.keys().forEach { k -> profile.tagWeights[k] = t.optDouble(k, 0.0) }
                }
                obj.optJSONObject("categories")?.let { c ->
                    c.keys().forEach { k -> profile.categoryWeights[k] = c.optDouble(k, 0.0) }
                }
                obj.optJSONObject("creators")?.let { cr ->
                    cr.keys().forEach { k -> profile.creatorWeights[k] = cr.optDouble(k, 0.0) }
                }
                obj.optJSONObject("impressions")?.let { im ->
                    im.keys().forEach { k -> profile.unclickedImpressions[k] = im.optInt(k, 0) }
                }
                obj.optJSONArray("penalized")?.let { arr ->
                    for (i in 0 until arr.length()) profile.impressionPenalizedIds.add(arr.optString(i))
                }
                obj.optJSONArray("watched")?.let { arr ->
                    for (i in 0 until arr.length()) profile.watchedVideoIds.add(arr.optString(i))
                }
                obj.optJSONArray("dismissed")?.let { arr ->
                    for (i in 0 until arr.length()) profile.dismissedVideoIds.add(arr.optString(i))
                }
                obj.optJSONArray("interested")?.let { arr ->
                    for (i in 0 until arr.length()) profile.interestedVideoIds.add(arr.optString(i))
                }
                obj.optJSONArray("mutedChannels")?.let { arr ->
                    for (i in 0 until arr.length()) profile.mutedChannelKeys.add(arr.optString(i))
                }
                profile.preferredDurationSec = obj.optDouble("prefDur", 600.0)
                profile.durationSamples = obj.optInt("durSamples", 0)
                profile.totalSignalsCount = obj.optInt("totalSignals", 0)
                profile.lastDecayTimestampMs = obj.optLong("lastDecayMs", System.currentTimeMillis())
                lastBootstrapSignature = obj.optString("bootstrapSig", "")
            }
        }
    }

    private fun persistProfileLocked() {
        if (persistScheduled) return
        persistScheduled = true
        persistExecutor.execute {
            runCatching {
                Thread.sleep(150L)
                val serialized = synchronized(lock) {
                    persistScheduled = false
                    JSONObject().apply {
                        put("tags", JSONObject().apply { profile.tagWeights.forEach { (k, v) -> put(k, v) } })
                        put("categories", JSONObject().apply { profile.categoryWeights.forEach { (k, v) -> put(k, v) } })
                        put("creators", JSONObject().apply { profile.creatorWeights.forEach { (k, v) -> put(k, v) } })
                        put("impressions", JSONObject().apply { profile.unclickedImpressions.forEach { (k, v) -> put(k, v) } })
                        put("penalized", JSONArray().apply { profile.impressionPenalizedIds.forEach { put(it) } })
                        put("watched", JSONArray().apply { profile.watchedVideoIds.forEach { put(it) } })
                        put("dismissed", JSONArray().apply { profile.dismissedVideoIds.forEach { put(it) } })
                        put("interested", JSONArray().apply { profile.interestedVideoIds.forEach { put(it) } })
                        put("mutedChannels", JSONArray().apply { profile.mutedChannelKeys.forEach { put(it) } })
                        put("prefDur", profile.preferredDurationSec)
                        put("durSamples", profile.durationSamples)
                        put("totalSignals", profile.totalSignalsCount)
                        put("lastDecayMs", profile.lastDecayTimestampMs)
                        put("bootstrapSig", lastBootstrapSignature)
                    }.toString()
                }
                prefs.edit().putString(KEY_PROFILE_JSON, serialized).apply()
            }.onFailure {
                synchronized(lock) { persistScheduled = false }
            }
        }
    }

    companion object {
        private const val PREFS_NAME = "pixcletube_recsys_v3"
        private const val KEY_PROFILE_JSON = "user_interest_profile_json"

        // Caching & Decay
        private const val MS_PER_DAY = 86_400_000.0
        private const val CANDIDATE_POOL_TTL_MS = 20L * 60L * 1000L // 20 min (within 15–30 min requirement)
        private const val DAILY_DECAY_FACTOR = 0.90
        private const val FRESHNESS_HALF_LIFE_DAYS = 14.0
        private const val UNCLICKED_PENALTY_THRESHOLD = 3

        // Anti-Filter-Bubble Re-Ranker Constants
        private const val CREATOR_WINDOW_SIZE = 10
        private const val MAX_CREATOR_PER_WINDOW = 2
        private const val MAX_CATEGORY_SHARE = 0.40

        // Bounds
        private const val MAX_TAGS = 300
        private const val MAX_CATEGORIES = 24
        private const val MAX_CREATORS = 160
        private const val MAX_IMPRESSIONS = 500
        private const val MAX_WATCHED_IDS = 1200
        private const val MAX_DISMISSED_IDS = 600
        private const val MAX_INTERESTED_IDS = 400
        private const val MAX_MUTED_CHANNELS = 200

        private const val CATEGORY_GENERAL = "General"

        private val NON_WORD_REGEX = Regex("[^\\p{L}\\p{N}]+")
        private val NUMBER_REGEX = Regex("\\d+(\\.\\d+)?")

        // 4 distinct categories blended with Trending for Cold-Start Fallback
        private val COLD_START_CATEGORIES = listOf(
            "Science & Tech" to "science technology explained",
            "Music" to "new official music video",
            "Gaming" to "gaming highlights gameplay",
            "Education" to "history documentary explained"
        )

        private val CATEGORY_KEYWORDS: List<Pair<String, Set<String>>> = listOf(
            "Education" to setOf("tutorial", "course", "learn", "explained", "history", "documentary", "lecture", "lesson", "study", "math", "physics", "chemistry", "biology"),
            "Science & Tech" to setOf("tech", "technology", "coding", "programming", "python", "kotlin", "android", "iphone", "review", "ai", "robot", "space", "nasa", "science", "software", "hardware", "pc"),
            "Gaming" to setOf("gaming", "gameplay", "minecraft", "valorant", "fortnite", "gta", "freefire", "free fire", "pubg", "bgmi", "esports", "stream", "playthrough", "boss", "mod"),
            "Music" to setOf("music", "song", "album", "official audio", "lyric", "lyrics", "cover", "remix", "guitar", "piano", "concert", "live performance", "rap", "beats"),
            "Sports" to setOf("cricket", "football", "soccer", "nba", "f1", "formula", "match", "highlights", "goal", "ufc", "boxing", "tennis", "workout", "fitness", "gym"),
            "Comedy" to setOf("comedy", "funny", "meme", "memes", "prank", "standup", "stand up", "roast", "parody", "skit", "laugh"),
            "News" to setOf("news", "breaking", "update", "politics", "economy", "market", "finance", "crypto", "report", "interview"),
            "Podcasts" to setOf("podcast", "episode", "talk show", "conversation", "roundtable"),
            "Lifestyle" to setOf("vlog", "travel", "food", "recipe", "cooking", "fashion", "routine", "home", "diy", "art", "design", "car", "cars")
        )

        private val STOPWORDS = setOf(
            "the", "and", "for", "with", "that", "this", "from", "your", "have", "are", "was",
            "were", "been", "not", "but", "what", "when", "where", "who", "why", "how", "all",
            "any", "can", "will", "just", "more", "most", "out", "into", "over", "after", "before",
            "about", "they", "them", "their", "our", "you", "his", "her", "its", "one", "two",
            "new", "official", "video", "full", "hd", "4k", "1080p", "shorts", "short", "viral",
            "episode", "part", "feat", "live", "best", "top", "watch", "making", "made",
            "only", "real", "very", "ever", "days", "day", "time", "life", "world", "here", "there"
        )
    }
}
