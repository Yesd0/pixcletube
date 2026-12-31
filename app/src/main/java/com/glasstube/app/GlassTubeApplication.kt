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
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import okio.Path.Companion.toOkioPath
import java.io.File

/**
 * Application container providing shared database, YouTube extractor repository,
 * local AccountRepository, AppSettingsRepository, Media3 PlayerManager, DownloadCoordinator,
 * and a tightly capped Coil ImageLoader to keep disk and RAM cache lean.
 */
class GlassTubeApplication : Application(), SingletonImageLoader.Factory {

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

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
        createDownloadNotificationChannel()
        database = GlassTubeDatabase.getInstance(this)
        youtubeRepository = YoutubeRepository().apply { ensureInitialized() }
        recommendationEngine = RecommendationEngine(this)
        playbackGuardian = PlaybackGuardian(this)
        shortsRepository = ShortsRepository(this, youtubeRepository)
        accountRepository = AccountRepository(this)
        youtubeWebRepository = YouTubeWebRepository(this)
        appSettingsRepository = AppSettingsRepository(this)
        val initialRegion = appSettingsRepository.state.value.contentRegionCode
        youtubeRepository.setContentRegion(initialRegion)
        youtubeWebRepository.setContentRegion(initialRegion)
        shortsRepository.setContentRegion(initialRegion)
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
            AppCacheManager.removeOrphanedLegacyCaches(this@GlassTubeApplication)
        }
    }

    override fun newImageLoader(context: Context): ImageLoader {
        return ImageLoader.Builder(context)
            .memoryCache {
                MemoryCache.Builder()
                    .maxSizePercent(context, 0.12)
                    .build()
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(File(context.cacheDir, "image_cache").toOkioPath())
                    .maxSizeBytes(32L * 1024L * 1024L)
                    .build()
            }
            .build()
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (level >= ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN) {
            runCatching {
                SingletonImageLoader.get(this).memoryCache?.clear()
            }
            ThumbnailResolutionCache.clear()
            ChannelAvatarCache.clear()
            shortsRepository.clearStreamCache()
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
