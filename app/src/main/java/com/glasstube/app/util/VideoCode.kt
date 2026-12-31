package com.glasstube.app.util

import android.net.Uri

/**
 * Deterministic, offline, cross-device video code codec.
 *
 * Maps every 11-character YouTube video ID bijectively to a permanent
 * human-typeable code formatted as `#XXXXX-XXXX-XXXXX` using:
 *  - 66-bit URL-safe Base64 unpack
 *  - fixed bijective XOR mask
 *  - 4-bit checksum (prevents normal `#hashtags` and typos from false-matching)
 *  - 14-char case-insensitive Crockford Base32 encoding
 *
 * Accepts `#XXXXX-XXXX-XXXXX`, `XXXXX-XXXX-XXXXX`, `#XXXXXXXXXXXXXX`,
 * lowercase/spaced input, `O/I/L` typo normalization, and pasted `Code: #...`.
 */
object VideoCode {
    private const val B64 = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789-_"
    private const val CROCK = "0123456789ABCDEFGHJKMNPQRSTVWXYZ"
    private val DASHED_545_REGEX = Regex("""^[A-Za-z0-9]{5}\s*[-\u2013\u2014]?\s*[A-Za-z0-9]{4}\s*[-\u2013\u2014]?\s*[A-Za-z0-9]{5}$""")
    private val RAW_ID_REGEX = Regex("""^[A-Za-z0-9_-]{11}$""")
    private val STRIP_SEPARATOR_REGEX = Regex("""[\s\-\u2013\u2014]+""")
    private val MASK = intArrayOf(
        1, 0, 1, 1, 0, 0, 1, 0, 0, 1, 1, 0, 1, 0, 0, 1,
        1, 1, 0, 0, 0, 1, 1, 0, 0, 0, 1, 1, 1, 0, 0, 1,
        1, 0, 0, 1, 0, 1, 1, 0, 0, 1, 0, 0, 1, 1, 0, 1,
        1, 1, 1, 0, 0, 0, 1, 0, 0, 1, 0, 1, 1, 0, 1, 1,
        1, 0
    )

    fun extractAnyVideoId(url: String): String? {
        val trimmed = url.trim()
        if (trimmed.isBlank()) return null
        if (RAW_ID_REGEX.matches(trimmed)) return trimmed
        val withScheme = if ("://" !in trimmed && (trimmed.contains("youtu.be") || trimmed.contains("youtube.com"))) {
            "https://$trimmed"
        } else {
            trimmed
        }
        val uri = runCatching { Uri.parse(withScheme) }.getOrNull() ?: return null
        if (!uri.isHierarchical) return null
        runCatching { uri.getQueryParameter("v") }.getOrNull()
            ?.takeIf { RAW_ID_REGEX.matches(it) }
            ?.let { return it }
        val host = uri.host.orEmpty().lowercase()
        val segments = uri.pathSegments.orEmpty()
        if (host.contains("youtu.be") && segments.isNotEmpty()) {
            val id = segments.firstOrNull().orEmpty()
            if (RAW_ID_REGEX.matches(id)) return id
        }
        val markerIdx = segments.indexOfFirst {
            val s = it.lowercase()
            s == "shorts" || s == "live" || s == "embed" || s == "v"
        }
        if (markerIdx >= 0 && markerIdx + 1 < segments.size) {
            val id = segments[markerIdx + 1]
            if (RAW_ID_REGEX.matches(id)) return id
        }
        return null
    }

    fun fromVideoUrl(videoUrl: String): String? {
        val vid = extractAnyVideoId(videoUrl) ?: return null
        return encodeFromVideoId(vid)
    }

    fun encodeFromVideoId(videoId: String): String? {
        if (videoId.length != 11) return null
        val bits = IntArray(66)
        var pos = 0
        for (ch in videoId) {
            val v = B64.indexOf(ch)
            if (v < 0) return null
            for (s in 5 downTo 0) {
                bits[pos++] = (v shr s) and 1
            }
        }
        val masked = IntArray(66) { i -> bits[i] xor MASK[i] }
        val checksum = computeChecksum4(masked)
        val full = IntArray(70)
        System.arraycopy(masked, 0, full, 0, 66)
        for (s in 3 downTo 0) {
            full[66 + (3 - s)] = (checksum shr s) and 1
        }
        val out = StringBuilder(17)
        out.append('#')
        for (g in 0 until 70 step 5) {
            var v = 0
            for (j in 0 until 5) {
                v = (v shl 1) or full[g + j]
            }
            out.append(CROCK[v])
            val charIndex = g / 5
            if (charIndex == 4 || charIndex == 8) out.append('-')
        }
        return out.toString()
    }

    fun decodeToVideoId(rawInput: String): String? {
        var trimmed = rawInput.trim()
        if (trimmed.startsWith("code:", ignoreCase = true)) {
            trimmed = trimmed.substring(5).trim()
        }
        val hasHash = trimmed.startsWith('#')
        val body = if (hasHash) trimmed.substring(1).trim() else trimmed
        if (!hasHash && !DASHED_545_REGEX.matches(body)) {
            return null
        }
        val normalized = STRIP_SEPARATOR_REGEX.replace(body, "")
            .uppercase()
            .replace('O', '0')
            .replace('I', '1')
            .replace('L', '1')
        if (normalized.length != 14) return null

        val full = IntArray(70)
        var pos = 0
        for (ch in normalized) {
            val idx = CROCK.indexOf(ch)
            if (idx < 0) return null
            for (s in 4 downTo 0) {
                full[pos++] = (idx shr s) and 1
            }
        }
        val masked = IntArray(66)
        System.arraycopy(full, 0, masked, 0, 66)
        val gotChecksum = (full[66] shl 3) or (full[67] shl 2) or (full[68] shl 1) or full[69]
        if (gotChecksum != computeChecksum4(masked)) return null

        val sb = StringBuilder(11)
        for (g in 0 until 66 step 6) {
            var v = 0
            for (j in 0 until 6) {
                v = (v shl 1) or (masked[g + j] xor MASK[g + j])
            }
            sb.append(B64[v])
        }
        return sb.toString()
    }

    fun decodeToWatchUrl(rawInput: String): String? {
        val id = decodeToVideoId(rawInput) ?: return null
        return "https://www.youtube.com/watch?v=$id"
    }

    fun isValidCode(rawInput: String): Boolean = decodeToVideoId(rawInput) != null

    fun normalizeDisplayCode(rawInput: String): String? {
        val id = decodeToVideoId(rawInput) ?: return null
        return encodeFromVideoId(id)
    }

    private fun computeChecksum4(bits66: IntArray): Int {
        var acc = 0xB
        for (i in bits66.indices) {
            acc = (acc * 5 + (bits66[i] * 3 + 1) * ((i % 7) + 1)) and 0xFF
        }
        return ((acc shr 4) xor acc) and 0xF
    }
}
