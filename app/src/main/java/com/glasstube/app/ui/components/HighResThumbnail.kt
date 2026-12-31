package com.glasstube.app.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import com.glasstube.app.shorts.ShortsRepository
import java.util.Collections
import java.util.LinkedHashMap

/**
 * Bounded LRU winner cache so once a video's highest-resolution YouTube thumbnail
 * (maxresdefault -> hq720 -> sddefault -> original) resolves, scrolling never retries 404s
 * or grows memory unboundedly.
 */
object ThumbnailResolutionCache {
    private const val MAX_ENTRIES = 400
    private val resolved: MutableMap<String, String> = Collections.synchronizedMap(
        object : LinkedHashMap<String, String>(128, 0.75f, true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, String>?): Boolean {
                return size > MAX_ENTRIES
            }
        }
    )

    fun get(videoUrl: String): String? = resolved[videoUrl]

    fun put(videoUrl: String, winningUrl: String) {
        if (videoUrl.isNotBlank() && winningUrl.isNotBlank()) {
            resolved[videoUrl] = winningUrl
        }
    }

    fun clear() {
        resolved.clear()
    }
}

/**
 * Renders the crispest available YouTube thumbnail without ever leaving a gray/404 placeholder.
 * Tries 1280x720 maxresdefault.jpg -> hq720.jpg -> sddefault.jpg -> original extracted URL.
 */
@Composable
fun HighResThumbnail(
    videoUrl: String,
    fallbackThumbnailUrl: String,
    contentDescription: String,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Crop,
    preferMaxRes: Boolean = true
) {
    val context = LocalContext.current
    val candidates = remember(videoUrl, fallbackThumbnailUrl, preferMaxRes) {
        val cachedWinner = ThumbnailResolutionCache.get(videoUrl)
        if (!cachedWinner.isNullOrBlank()) {
            return@remember listOf(cachedWinner)
        }
        val list = mutableListOf<String>()
        val videoId = ShortsRepository.extractVideoId(videoUrl)
        if (preferMaxRes && !videoId.isNullOrBlank() && videoId.length == 11) {
            list += "https://i.ytimg.com/vi/$videoId/maxresdefault.jpg"
            list += "https://i.ytimg.com/vi/$videoId/hq720.jpg"
            list += "https://i.ytimg.com/vi/$videoId/sddefault.jpg"
        }
        if (fallbackThumbnailUrl.isNotBlank()) {
            list += fallbackThumbnailUrl
        }
        list.distinct()
    }

    var candidateIdx by remember(candidates) { mutableIntStateOf(0) }
    val activeUrl = candidates.getOrNull(candidateIdx) ?: fallbackThumbnailUrl

    AsyncImage(
        model = remember(context, activeUrl) {
            ImageRequest.Builder(context)
                .data(activeUrl)
                .crossfade(false)
                .build()
        },
        contentDescription = contentDescription,
        contentScale = contentScale,
        onSuccess = {
            if (videoUrl.isNotBlank() && activeUrl.isNotBlank()) {
                ThumbnailResolutionCache.put(videoUrl, activeUrl)
            }
        },
        onError = {
            if (candidateIdx + 1 < candidates.size) {
                candidateIdx++
            }
        },
        modifier = modifier
    )
}
