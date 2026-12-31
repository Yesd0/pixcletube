package com.glasstube.app.player

import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.HttpDataSource
import androidx.media3.datasource.TransferListener
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.util.concurrent.Callable
import java.util.concurrent.Future
import java.util.concurrent.SynchronousQueue
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference

/**
 * Splits unbounded HTTP reads on YouTube CDN streams into 4 MB HTTP Range chunks with
 * asynchronous 1-chunk RAM lookahead prefetch so 4K/60fps playback never hits
 * YouTube's single-request bandwidth throttle or inter-chunk round-trip stalls.
 */
@OptIn(UnstableApi::class)
class ChunkedRangeDataSource(
    private val upstreamFactory: DataSource.Factory
) : DataSource {

    private val upstream: DataSource = upstreamFactory.createDataSource()

    private var originalSpec: DataSpec? = null
    private var chunkingActive = false
    private var nextPosition = 0L
    private var requestedEndPosition = C.LENGTH_UNSET.toLong()
    private var currentChunkRequestedLen = 0L
    private var currentChunkBytesRead = 0L

    private var inMemoryChunk: ByteArray? = null
    private var inMemoryOffset = 0
    private var prefetchFuture: Future<ByteArray?>? = null
    private val prefetchSourceRef = AtomicReference<DataSource?>(null)

    override fun addTransferListener(transferListener: TransferListener) {
        upstream.addTransferListener(transferListener)
    }

    override fun open(dataSpec: DataSpec): Long {
        cancelPrefetch()
        inMemoryChunk = null
        inMemoryOffset = 0
        originalSpec = dataSpec

        if (dataSpec.length != C.LENGTH_UNSET.toLong() && dataSpec.length <= CHUNK_SIZE_BYTES) {
            chunkingActive = false
            return upstream.open(dataSpec)
        }

        chunkingActive = true
        nextPosition = dataSpec.position
        requestedEndPosition = if (dataSpec.length != C.LENGTH_UNSET.toLong()) {
            dataSpec.position + dataSpec.length
        } else {
            C.LENGTH_UNSET.toLong()
        }

        val chunkLen = computeChunkLength(nextPosition)
        val firstChunkSpec = dataSpec.buildUpon()
            .setPosition(nextPosition)
            .setLength(chunkLen)
            .build()

        val upstreamLen = upstream.open(firstChunkSpec)
        currentChunkRequestedLen = chunkLen
        currentChunkBytesRead = 0L

        val contentRange = parseContentRange(upstream.responseHeaders)
        val returnLength: Long = when {
            contentRange != null -> {
                val (rangeStart, rangeEnd, total) = contentRange
                if (total > 0L && (requestedEndPosition == C.LENGTH_UNSET.toLong() || total < requestedEndPosition)) {
                    requestedEndPosition = total
                }
                val actualChunkLen = (rangeEnd - rangeStart + 1L).coerceAtLeast(0L)
                if (actualChunkLen > 0L) {
                    currentChunkRequestedLen = actualChunkLen
                }
                if (requestedEndPosition != C.LENGTH_UNSET.toLong()) {
                    (requestedEndPosition - dataSpec.position).coerceAtLeast(0L)
                } else {
                    dataSpec.length
                }
            }

            // Server ignored Range and returned 200 OK full/chunked body: disable chunking to prevent OOM & duplicate bytes.
            upstreamLen == C.LENGTH_UNSET.toLong() -> {
                chunkingActive = false
                return upstreamLen
            }

            upstreamLen > chunkLen -> {
                chunkingActive = false
                return upstreamLen
            }

            upstreamLen < chunkLen -> {
                currentChunkRequestedLen = upstreamLen
                requestedEndPosition = dataSpec.position + upstreamLen
                upstreamLen
            }

            else -> dataSpec.length
        }

        val prefetchStart = nextPosition + currentChunkRequestedLen
        if (chunkingActive && shouldPrefetch(prefetchStart)) {
            startPrefetch(dataSpec, prefetchStart, computeChunkLength(prefetchStart))
        }
        return returnLength
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        if (length == 0) return 0
        if (!chunkingActive) {
            return upstream.read(buffer, offset, length)
        }

        while (true) {
            if (requestedEndPosition != C.LENGTH_UNSET.toLong() && nextPosition >= requestedEndPosition) {
                return C.RESULT_END_OF_INPUT
            }

            val mem = inMemoryChunk
            if (mem != null) {
                val available = mem.size - inMemoryOffset
                if (available > 0) {
                    val toCopy = minOf(length, available)
                    System.arraycopy(mem, inMemoryOffset, buffer, offset, toCopy)
                    inMemoryOffset += toCopy
                    nextPosition += toCopy
                    currentChunkBytesRead += toCopy
                    return toCopy
                }
                inMemoryChunk = null
                inMemoryOffset = 0
                if (!advanceToNextChunk()) {
                    return C.RESULT_END_OF_INPUT
                }
                continue
            }

            val bytesRead = upstream.read(buffer, offset, length)
            if (bytesRead > 0) {
                nextPosition += bytesRead
                currentChunkBytesRead += bytesRead
                return bytesRead
            }

            if (bytesRead == C.RESULT_END_OF_INPUT) {
                if (requestedEndPosition != C.LENGTH_UNSET.toLong() && nextPosition >= requestedEndPosition) {
                    return C.RESULT_END_OF_INPUT
                }
                if (currentChunkBytesRead < currentChunkRequestedLen) {
                    return C.RESULT_END_OF_INPUT
                }
                if (!advanceToNextChunk()) {
                    return C.RESULT_END_OF_INPUT
                }
            }
        }
    }

    override fun getUri(): Uri? = upstream.uri ?: originalSpec?.uri

    override fun getResponseHeaders(): Map<String, List<String>> = upstream.responseHeaders

    override fun close() {
        cancelPrefetch()
        inMemoryChunk = null
        inMemoryOffset = 0
        originalSpec = null
        chunkingActive = false
        try {
            upstream.close()
        } catch (_: IOException) {
            // Safe close
        }
    }

    private fun advanceToNextChunk(): Boolean {
        val spec = originalSpec ?: return false
        if (!shouldPrefetch(nextPosition)) return false

        val future = prefetchFuture
        prefetchFuture = null
        if (future != null) {
            val prefetched = runCatching { future.get(PREFETCH_WAIT_TIMEOUT_SEC, TimeUnit.SECONDS) }
                .onFailure {
                    future.cancel(true)
                    runCatching { prefetchSourceRef.getAndSet(null)?.close() }
                }
                .getOrNull()
            if (prefetched != null && prefetched.isNotEmpty()) {
                runCatching { upstream.close() }
                inMemoryChunk = prefetched
                inMemoryOffset = 0
                currentChunkRequestedLen = prefetched.size.toLong()
                currentChunkBytesRead = 0L
                val nextStart = nextPosition + prefetched.size
                if (shouldPrefetch(nextStart)) {
                    startPrefetch(spec, nextStart, computeChunkLength(nextStart))
                }
                return true
            }
        }

        runCatching { upstream.close() }

        val chunkLen = computeChunkLength(nextPosition)
        if (chunkLen <= 0L) return false

        val nextSpec = spec.buildUpon()
            .setPosition(nextPosition)
            .setLength(chunkLen)
            .build()

        return try {
            val len = upstream.open(nextSpec)
            val contentRange = parseContentRange(upstream.responseHeaders)
            val actualLen = when {
                contentRange != null -> {
                    val (rStart, rEnd, total) = contentRange
                    if (total > 0L && (requestedEndPosition == C.LENGTH_UNSET.toLong() || total < requestedEndPosition)) {
                        requestedEndPosition = total
                    }
                    (rEnd - rStart + 1L).coerceAtLeast(0L)
                }
                len > 0L -> len
                else -> chunkLen
            }
            currentChunkRequestedLen = actualLen
            currentChunkBytesRead = 0L
            if (actualLen == 0L || len == 0L) {
                false
            } else {
                val nextStart = nextPosition + actualLen
                if (shouldPrefetch(nextStart)) {
                    startPrefetch(spec, nextStart, computeChunkLength(nextStart))
                }
                true
            }
        } catch (e: HttpDataSource.InvalidResponseCodeException) {
            if (e.responseCode == 416) false else throw e
        }
    }

    private fun startPrefetch(spec: DataSpec, startPos: Long, len: Long) {
        if (len <= 0L) return
        val maxBytes = len.coerceAtMost(CHUNK_SIZE_BYTES).toInt()
        val subSpec = spec.buildUpon().setPosition(startPos).setLength(maxBytes.toLong()).build()
        prefetchFuture = runCatching {
            prefetchExecutor.submit(Callable<ByteArray?> {
                val ds = upstreamFactory.createDataSource()
                prefetchSourceRef.set(ds)
                try {
                    ds.open(subSpec)
                    val out = ByteArrayOutputStream(maxBytes.coerceAtLeast(64 * 1024))
                    val buf = ByteArray(64 * 1024)
                    var remaining = maxBytes
                    while (!Thread.currentThread().isInterrupted && remaining > 0) {
                        val toRead = minOf(buf.size, remaining)
                        val r = ds.read(buf, 0, toRead)
                        if (r == C.RESULT_END_OF_INPUT) break
                        if (r > 0) {
                            out.write(buf, 0, r)
                            remaining -= r
                        }
                    }
                    if (Thread.currentThread().isInterrupted) null else out.toByteArray()
                } catch (_: Exception) {
                    null
                } finally {
                    prefetchSourceRef.compareAndSet(ds, null)
                    runCatching { ds.close() }
                }
            })
        }.getOrNull()
    }

    private fun cancelPrefetch() {
        prefetchFuture?.cancel(true)
        prefetchFuture = null
        runCatching { prefetchSourceRef.getAndSet(null)?.close() }
    }

    private fun shouldPrefetch(position: Long): Boolean {
        return requestedEndPosition == C.LENGTH_UNSET.toLong() || position < requestedEndPosition
    }

    private fun computeChunkLength(position: Long): Long {
        return if (requestedEndPosition != C.LENGTH_UNSET.toLong()) {
            minOf(CHUNK_SIZE_BYTES, (requestedEndPosition - position).coerceAtLeast(0L))
        } else {
            CHUNK_SIZE_BYTES
        }
    }

    private fun parseContentRange(headers: Map<String, List<String>>): Triple<Long, Long, Long>? {
        val header = headers.entries.firstOrNull {
            it.key.equals("Content-Range", ignoreCase = true)
        }?.value?.firstOrNull() ?: return null
        val match = CONTENT_RANGE_REGEX.find(header) ?: return null
        val start = match.groupValues[1].toLongOrNull() ?: return null
        val end = match.groupValues[2].toLongOrNull() ?: return null
        val total = match.groupValues[3].toLongOrNull() ?: -1L
        if (end < start) return null
        return Triple(start, end, total)
    }

    class Factory(
        private val upstreamFactory: DataSource.Factory
    ) : DataSource.Factory {
        override fun createDataSource(): DataSource {
            return ChunkedRangeDataSource(upstreamFactory)
        }
    }

    companion object {
        const val CHUNK_SIZE_BYTES = 4L * 1024L * 1024L
        private const val PREFETCH_WAIT_TIMEOUT_SEC = 4L
        private val CONTENT_RANGE_REGEX = Regex("""bytes\s+(\d+)-(\d+)/(\d+|\*)""", RegexOption.IGNORE_CASE)
        private val prefetchExecutor = ThreadPoolExecutor(
            0,
            8,
            30L,
            TimeUnit.SECONDS,
            SynchronousQueue<Runnable>(),
            { runnable ->
                Thread(runnable, "pixcle-prefetch").apply { isDaemon = true }
            },
            ThreadPoolExecutor.AbortPolicy()
        )
    }
}
