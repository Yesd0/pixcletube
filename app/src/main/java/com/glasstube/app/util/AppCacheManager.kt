package com.glasstube.app.util

import android.content.Context
import coil3.SingletonImageLoader
import com.glasstube.app.GlassTubeApplication
import com.glasstube.app.data.extractor.ChannelAvatarCache
import com.glasstube.app.shorts.ShortsMediaCache
import com.glasstube.app.ui.components.ThumbnailResolutionCache
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Safely measures and clears ONLY temporary caches (thumbnails, stream buffers, temp exports).
 * Never touches accounts, YouTube login cookies, Room history/playlists/subscriptions, or downloads.
 */
object AppCacheManager {

    private const val ORPHANED_MEDIA_CACHE_DIR = "media_stream_cache"
    private const val SHORTS_CACHE_DIR = "shorts_stream_cache"
    private const val IMAGE_CACHE_DIR = "image_cache"

    suspend fun calculateCacheSizeBytes(context: Context): Long = withContext(Dispatchers.IO) {
        runCatching {
            val app = context.applicationContext
            val internal = runCatching { dirSizeBytes(app.cacheDir) }.getOrDefault(0L)
            val external = runCatching { app.externalCacheDir?.let { dirSizeBytes(it) } ?: 0L }.getOrDefault(0L)
            internal + external
        }.getOrDefault(0L)
    }

    suspend fun clearTemporaryCache(context: Context): Long = withContext(Dispatchers.IO) {
        val app = context.applicationContext

        // 1. Clear Coil memory + bounded disk cache
        runCatching {
            val loader = SingletonImageLoader.get(app)
            loader.memoryCache?.clear()
            loader.diskCache?.clear()
        }

        // 2. Evict active Shorts SimpleCache safely via SimpleCache API (keeps index consistent)
        runCatching {
            ShortsMediaCache.clearCache(app)
        }

        // 3. Clear bounded in-memory lookup caches
        runCatching { ThumbnailResolutionCache.clear() }
        runCatching { ChannelAvatarCache.clear() }
        runCatching { (app as? GlassTubeApplication)?.shortsRepository?.clearStreamCache() }

        // 4. Delete leftover temp files and orphaned directories inside cacheDir ONLY
        runCatching {
            app.cacheDir?.listFiles()?.forEach { child ->
                if (child.name != SHORTS_CACHE_DIR && child.name != IMAGE_CACHE_DIR) {
                    runCatching { child.deleteRecursively() }
                }
            }
        }
        runCatching {
            app.externalCacheDir?.listFiles()?.forEach { child ->
                runCatching { child.deleteRecursively() }
            }
        }

        calculateCacheSizeBytes(app)
    }

    suspend fun removeOrphanedLegacyCaches(context: Context) = withContext(Dispatchers.IO) {
        runCatching {
            val root = context.applicationContext.cacheDir ?: return@runCatching
            val orphaned = File(root, ORPHANED_MEDIA_CACHE_DIR)
            if (orphaned.exists()) {
                runCatching { orphaned.deleteRecursively() }
            }
            root.listFiles()?.forEach { file ->
                if (file.isFile && file.name.endsWith("_export.mp4")) {
                    runCatching { file.delete() }
                }
            }
        }
    }

    private fun dirSizeBytes(root: File?): Long {
        if (root == null || !root.exists()) return 0L
        if (root.isFile) return root.length()
        var total = 0L
        val stack = ArrayDeque<File>()
        stack.addLast(root)
        while (stack.isNotEmpty()) {
            val current = stack.removeLast()
            val children = current.listFiles() ?: continue
            for (child in children) {
                if (child.isDirectory) stack.addLast(child) else total += child.length()
            }
        }
        return total
    }
}
