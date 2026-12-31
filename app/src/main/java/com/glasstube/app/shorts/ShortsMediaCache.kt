package com.glasstube.app.shorts

import android.content.Context
import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.CacheWriter
import androidx.media3.datasource.cache.LeastRecentlyUsedCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import androidx.media3.datasource.okhttp.OkHttpDataSource
import com.glasstube.app.data.extractor.HttpClientProvider
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.withContext
import org.schabi.newpipe.extractor.services.youtube.YoutubeParsingHelper
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

/**
 * Dedicated 120 MB LRU disk cache + cancellable opening-chunk prefetcher for Shorts.
 * Prefetches the opening bytes (moov atom + initial seconds) of upcoming Shorts so
 * swiping starts playback nearly instantly and loops with zero network traffic.
 */
@OptIn(UnstableApi::class)
object ShortsMediaCache {
    private const val MAX_CACHE_BYTES = 36L * 1024L * 1024L
    const val PREFETCH_VIDEO_BYTES = 512_000L
    const val PREFETCH_AUDIO_BYTES = 128_000L
    private const val MAX_TRACKED_KEYS = 80

    @Volatile
    private var cache: SimpleCache? = null
    private val prefetchedKeys = ConcurrentHashMap.newKeySet<String>()

    fun getCache(context: Context): SimpleCache {
        return cache ?: synchronized(this) {
            cache ?: SimpleCache(
                File(context.applicationContext.cacheDir, "shorts_stream_cache"),
                LeastRecentlyUsedCacheEvictor(MAX_CACHE_BYTES),
                StandaloneDatabaseProvider(context.applicationContext)
            ).also { cache = it }
        }
    }

    fun clearCache(context: Context) {
        prefetchedKeys.clear()
        val active = cache
        if (active == null) {
            synchronized(this) {
                if (cache == null) {
                    runCatching {
                        File(context.applicationContext.cacheDir, "shorts_stream_cache").deleteRecursively()
                    }
                }
            }
            return
        }
        runCatching {
            active.keys.toList().forEach { key ->
                active.removeResource(key)
            }
        }
    }

    private fun buildHeaderClient(defaultUserAgent: String, isPrefetch: Boolean) =
        HttpClientProvider.streamingClient.newBuilder()
            .apply {
                if (isPrefetch) {
                    connectTimeout(6, TimeUnit.SECONDS)
                    readTimeout(6, TimeUnit.SECONDS)
                    callTimeout(8, TimeUnit.SECONDS)
                }
            }
            .addInterceptor { chain ->
                val orig = chain.request()
                val urlStr = orig.url.toString()
                val builder = orig.newBuilder()
                if (YoutubeParsingHelper.isVisionOsStreamingUrl(urlStr)) {
                    builder.header("User-Agent", YoutubeParsingHelper.getVisionOsUserAgent(null))
                } else if (orig.header("User-Agent").isNullOrBlank()) {
                    builder.header("User-Agent", defaultUserAgent)
                }
                if (YoutubeParsingHelper.isWebStreamingUrl(urlStr)) {
                    builder
                        .header("Origin", "https://www.youtube.com")
                        .header("Referer", "https://www.youtube.com")
                }
                chain.proceed(builder.build())
            }
            .build()

    fun createCacheDataSourceFactory(
        context: Context,
        userAgent: String,
        isPrefetch: Boolean = false
    ): CacheDataSource.Factory {
        val upstreamFactory = OkHttpDataSource.Factory(buildHeaderClient(userAgent, isPrefetch))
            .setUserAgent(userAgent)
        return CacheDataSource.Factory()
            .setCache(getCache(context))
            .setUpstreamDataSourceFactory(upstreamFactory)
            .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)
    }

    suspend fun prefetchStream(
        context: Context,
        source: ShortStreamSource,
        videoMaxBytes: Long = PREFETCH_VIDEO_BYTES,
        audioMaxBytes: Long = PREFETCH_AUDIO_BYTES
    ) = withContext(Dispatchers.IO) {
        if (source.isHls) return@withContext

        val videoUrl = source.selectedQuality?.url ?: source.videoUrl
        val audioUrl = if (source.selectedQuality != null) {
            if (source.selectedQuality.isVideoOnly) source.selectedAudio?.url else null
        } else {
            source.audioUrl
        }

        val factory = createCacheDataSourceFactory(context.applicationContext, source.userAgent, isPrefetch = true)
        if (!audioUrl.isNullOrBlank()) {
            prefetchUrl(factory, audioUrl, audioMaxBytes)
        }
        if (videoUrl.isNotBlank()) {
            prefetchUrl(factory, videoUrl, videoMaxBytes)
        }
    }

    private suspend fun prefetchUrl(
        factory: CacheDataSource.Factory,
        url: String,
        maxBytes: Long
    ) {
        if (maxBytes <= 0L) return
        val key = "$url#$maxBytes"
        if (!prefetchedKeys.add(key)) return
        if (prefetchedKeys.size > MAX_TRACKED_KEYS) {
            prefetchedKeys.clear()
            prefetchedKeys.add(key)
        }

        val dataSpec = DataSpec.Builder()
            .setUri(Uri.parse(url))
            .setPosition(0L)
            .setLength(maxBytes)
            .build()
        val cacheDataSource = factory.createDataSourceForDownloading()
        val writer = CacheWriter(cacheDataSource, dataSpec, ByteArray(32 * 1024), null)
        val job = currentCoroutineContext()[Job]
        val handle = job?.invokeOnCompletion { cause ->
            if (cause != null) writer.cancel()
        }
        try {
            writer.cache()
        } catch (ce: CancellationException) {
            prefetchedKeys.remove(key)
            throw ce
        } catch (_: Throwable) {
            prefetchedKeys.remove(key)
        } finally {
            handle?.dispose()
        }
    }
}
