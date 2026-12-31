package com.glasstube.app.data.extractor

import okhttp3.ConnectionPool
import okhttp3.Dispatcher
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.RequestBody.Companion.toRequestBody
import org.schabi.newpipe.extractor.downloader.Downloader
import org.schabi.newpipe.extractor.downloader.Request
import org.schabi.newpipe.extractor.downloader.Response
import org.schabi.newpipe.extractor.exceptions.ReCaptchaException
import java.io.IOException
import java.util.concurrent.TimeUnit

/**
 * Shared OkHttpClient and NewPipeExtractor Downloader using HTTP/2 connection pooling
 * so stream extraction, ExoPlayer streaming, and parallel downloads reuse warm sockets.
 */
object HttpClientProvider {
    val sharedClient: OkHttpClient by lazy {
        val dispatcher = Dispatcher().apply {
            maxRequests = 64
            maxRequestsPerHost = 20
        }
        OkHttpClient.Builder()
            .dispatcher(dispatcher)
            .connectionPool(ConnectionPool(16, 5, TimeUnit.MINUTES))
            .protocols(listOf(Protocol.HTTP_2, Protocol.HTTP_1_1))
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(25, TimeUnit.SECONDS)
            .writeTimeout(25, TimeUnit.SECONDS)
            .callTimeout(35, TimeUnit.SECONDS)
            .followRedirects(true)
            .retryOnConnectionFailure(true)
            .build()
    }

    /** Dedicated streaming client without callTimeout so long Range downloads never cut off mid-chunk. */
    val streamingClient: OkHttpClient by lazy {
        val dispatcher = Dispatcher().apply {
            maxRequests = 48
            maxRequestsPerHost = 16
        }
        sharedClient.newBuilder()
            .dispatcher(dispatcher)
            .callTimeout(0, TimeUnit.SECONDS)
            .connectTimeout(12, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .build()
    }
}

class OkHttpDownloader(
    val client: OkHttpClient = HttpClientProvider.sharedClient
) : Downloader() {

    private val scopedYoutubeAuthHeaders = ThreadLocal<Map<String, String>?>()

    /**
     * Temporarily attaches signed-in YouTube auth headers (Cookie / SAPISIDHASH) strictly to
     * www.youtube.com / m.youtube.com requests on this IO thread during a synchronous NewPipe fallback.
     * Never sent to googlevideo.com, youtubei.googleapis.com, or non-browser Innertube clients.
     */
    fun <T> withYoutubeAuthHeaders(headers: Map<String, String>, block: () -> T): T {
        if (headers.isEmpty()) return block()
        val previous = scopedYoutubeAuthHeaders.get()
        scopedYoutubeAuthHeaders.set(headers)
        return try {
            block()
        } finally {
            if (previous == null) scopedYoutubeAuthHeaders.remove() else scopedYoutubeAuthHeaders.set(previous)
        }
    }

    @Throws(IOException::class, ReCaptchaException::class)
    override fun execute(request: Request): Response {
        val url = request.url()
        val method = request.httpMethod()
        val headers = request.headers()
        val dataToSend = request.dataToSend()

        val okRequestBuilder = okhttp3.Request.Builder().url(url)

        val authHeaders = scopedYoutubeAuthHeaders.get()
        val injectAuth = !authHeaders.isNullOrEmpty() && shouldAttachYoutubeAuth(url, dataToSend)

        var hasUserAgent = false
        for ((name, values) in headers) {
            if (name.equals("User-Agent", ignoreCase = true)) {
                hasUserAgent = true
            }
            if (injectAuth && (
                    name.equals("Authorization", ignoreCase = true) ||
                        name.equals("X-Goog-AuthUser", ignoreCase = true) ||
                        name.equals("X-Goog-PageId", ignoreCase = true)
                    )
            ) {
                continue
            }
            if (injectAuth && name.equals("Cookie", ignoreCase = true)) {
                val userCookie = authHeaders?.get("Cookie").orEmpty()
                if (userCookie.isNotBlank()) {
                    val existing = values.joinToString("; ")
                    val merged = if (existing.contains("CONSENT=") && !userCookie.contains("CONSENT=")) {
                        val consentPart = existing.split(';').map { it.trim() }.firstOrNull { it.startsWith("CONSENT=") }
                        if (!consentPart.isNullOrBlank()) "$userCookie; $consentPart" else userCookie
                    } else {
                        userCookie
                    }
                    okRequestBuilder.header("Cookie", merged)
                    continue
                }
            }
            for (value in values) {
                okRequestBuilder.addHeader(name, value)
            }
        }
        if (injectAuth && authHeaders != null) {
            authHeaders.forEach { (k, v) ->
                if (v.isNotBlank()) {
                    if (k.equals("Cookie", ignoreCase = true) && headers.keys.any { it.equals("Cookie", ignoreCase = true) }) {
                        // Already merged above.
                    } else {
                        okRequestBuilder.header(k, v)
                    }
                }
            }
        }
        if (!hasUserAgent) {
            okRequestBuilder.header("User-Agent", DEFAULT_USER_AGENT)
        }

        val requiresBody = method.equals("POST", ignoreCase = true) ||
            method.equals("PUT", ignoreCase = true) ||
            method.equals("PATCH", ignoreCase = true)

        if (requiresBody) {
            val contentType = headers.entries
                .firstOrNull { it.key.equals("Content-Type", ignoreCase = true) }
                ?.value
                ?.firstOrNull()
                ?.toMediaTypeOrNull()
            val body = (dataToSend ?: ByteArray(0)).toRequestBody(contentType)
            okRequestBuilder.method(method, body)
        } else {
            okRequestBuilder.method(method, null)
        }

        return client.newCall(okRequestBuilder.build()).execute().use { response ->
            if (response.code == 429) {
                throw ReCaptchaException("reCAPTCHA challenge or rate limit encountered", url)
            }
            val bodyString = response.body.string()
            Response(
                response.code,
                response.message,
                response.headers.toMultimap(),
                bodyString,
                response.request.url.toString()
            )
        }
    }

    private fun shouldAttachYoutubeAuth(url: String, dataToSend: ByteArray?): Boolean {
        val lower = url.lowercase()
        val allowedHost = lower.startsWith("https://www.youtube.com/") ||
            lower.startsWith("https://m.youtube.com/") ||
            lower.startsWith("https://youtube.com/")
        if (!allowedHost) return false
        if (lower.contains("/youtubei/v1/player") && dataToSend != null && dataToSend.isNotEmpty() && dataToSend.size < 16_384) {
            val payload = String(dataToSend, Charsets.UTF_8)
            val isNativeAnonymousClient = payload.contains("\"ANDROID_VR\"") ||
                payload.contains("\"IOS\"") ||
                payload.contains("\"ANDROID\"") ||
                payload.contains("\"VISIONOS\"")
            if (isNativeAnonymousClient) return false
        }
        return true
    }

    companion object {
        const val DEFAULT_USER_AGENT =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 " +
                "(KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"
    }
}
