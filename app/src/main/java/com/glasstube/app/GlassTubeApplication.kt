package com.glasstube.app

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.ComponentCallbacks2
import android.content.Context
import coil3.ImageLoader
import coil3.SingletonImageLoader
import coil3.disk.DiskCache
import coil3.memory.MemoryCache
import com.glasstube.app.data.account.AccountRepository
import com.glasstube.app.data.account.YouTubeWebRepository
import com.glasstube.app.data.extractor.ChannelAvatarCache
import com.glasstube.app.data.extractor.CodecSupportHelper
import com.glasstube.app.data.extractor.RecommendationEngine
import com.glasstube.app.data.extractor.YoutubeRepository
import com.glasstube.app.data.local.AppSettingsRepository
import com.glasstube.app.data.local.GlassTubeDatabase
import com.glasstube.app.download.DownloadCoordinator
import com.glasstube.app.player.PlaybackGuardian
import com.glasstube.app.player.PlayerManager
import com.glasstube.app.shorts.ShortsRepository
import com.glasstube.app.ui.components.ThumbnailResolutionCache
import com.glasstube.app.util.AppCacheManager
import com.glasstube.app.util.CrashGuard
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import okio.Path.Companion.toOkioPath
import java.io.File

/**
 * Application container providing shared database, YouTube extractor repository,
 * local AccountRepository, AppSettingsRepository, Media3 PlayerManager, DownloadCoordinator,
 * and a safely initialized, tightly capped Coil ImageLoader.
 */
class GlassTubeApplication : Application() {

    private val appExceptionHandler = CoroutineExceptionHandler { _, _ -> }
    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO + appExceptionHandler)
    @Volatile
    private var imageLoaderInitialized = false

    lateinit var database: GlassTubeDatabase
        private set
    lateinit var youtubeRepository: YoutubeRepository
        private set
    lateinit var recommendationEngine: RecommendationEngine
        private set
    lateinit var playbackGuardian: PlaybackGuardian
        private set
    lateinit var shortsRepository: ShortsRepository
        private set
    lateinit var accountRepository: AccountRepository
        private set
    lateinit var youtubeWebRepository: YouTubeWebRepository
        private set
    lateinit var appSettingsRepository: AppSettingsRepository
        private set
    lateinit var playerManager: PlayerManager
        private set
    lateinit var downloadCoordinator: DownloadCoordinator
        private set

    override fun onCreate() {
        super.onCreate()
        CrashGuard.install(this)
        runCatching { CodecSupportHelper.initialize(this) }
        runCatching { createDownloadNotificationChannel() }
        runCatching {
            SingletonImageLoader.setSafe { ctx ->
                imageLoaderInitialized = true
                buildLeanImageLoader(ctx)
            }
        }
        database = GlassTubeDatabase.getInstance(this)
        youtubeWebRepository = YouTubeWebRepository(this)
        youtubeRepository = YoutubeRepository(
            authHeadersProvider = { youtubeWebRepository.buildAuthHeadersForYoutube() },
            webConfigProvider = { youtubeWebRepository.ensureWebConfigForPlayer() }
        ).apply { ensureInitialized() }
        recommendationEngine = RecommendationEngine(this)
        playbackGuardian = PlaybackGuardian(this)
        shortsRepository = ShortsRepository(
            context = this,
            youtubeRepository = youtubeRepository,
            authHeadersProvider = { youtubeWebRepository.buildAuthHeadersForYoutube() }
        )
        accountRepository = AccountRepository(this)
        appSettingsRepository = AppSettingsRepository(this)
        runCatching {
            val initialRegion = appSettingsRepository.state.value.contentRegionCode
            youtubeRepository.setContentRegion(initialRegion)
            youtubeWebRepository.setContentRegion(initialRegion)
            shortsRepository.setContentRegion(initialRegion)
        }
        playerManager = PlayerManager(
            context = this,
            repository = youtubeRepository,
            watchHistoryDao = database.watchHistoryDao(),
            recommendationEngine = recommendationEngine,
            playbackGuardian = playbackGuardian
        )
        downloadCoordinator = DownloadCoordinator(
            context = this,
            downloadDao = database.downloadDao()
        )
        appScope.launch {
            runCatching {
                AppCacheManager.removeOrphanedLegacyCaches(this@GlassTubeApplication)
            }
        }
    }

    private fun buildLeanImageLoader(context: Context): ImageLoader {
        val builder = ImageLoader.Builder(this)
        runCatching {
            builder.memoryCache {
                MemoryCache.Builder()
                    .maxSizePercent(this, 0.12)
                    .build()
            }
        }
        runCatching {
            val dir = File(cacheDir ?: context.cacheDir, "image_cache")
            if (!dir.exists()) dir.mkdirs()
            val okioPath = dir.toOkioPath()
            builder.diskCache {
                DiskCache.Builder()
                    .directory(okioPath)
                    .maxSizeBytes(32L * 1024L * 1024L)
                    .build()
            }
        }
        return runCatching { builder.build() }.getOrElse { ImageLoader.Builder(this).build() }
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (level >= ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN) {
            runCatching {
                if (imageLoaderInitialized) {
                    SingletonImageLoader.get(this).memoryCache?.clear()
                }
            }
            runCatching { ThumbnailResolutionCache.clear() }
            runCatching { ChannelAvatarCache.clear() }
            runCatching { if (::shortsRepository.isInitialized) shortsRepository.clearStreamCache() }
        }
    }

    private fun createDownloadNotificationChannel() {
        val manager = getSystemService(NotificationManager::class.java) ?: return
        val channel = NotificationChannel(
            DOWNLOAD_CHANNEL_ID,
            getString(R.string.download_channel_name),
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = getString(R.string.download_channel_description)
        }
        manager.createNotificationChannel(channel)
    }

    companion object {
        const val DOWNLOAD_CHANNEL_ID = "glasstube_downloads"
    }
}
