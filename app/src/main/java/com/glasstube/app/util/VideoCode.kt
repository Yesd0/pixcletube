package com.glasstube.app.util

import com.glasstube.app.shorts.ShortsRepository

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
 * Because it is purely mathematical, a video's `#CODE` never changes and resolves
 * to the exact same video on every device with zero server or database needed.
 */
object VideoCode {
    private const val B64 = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789-_"
    private const val CROCK = "0123456789ABCDEFGHJKMNPQRSTVWXYZ"
    private val MASK = intArrayOf(
        1, 0, 1, 1, 0, 0, 1, 0, 0, 1, 1, 0, 1, 0, 0, 1,
        1, 1, 0, 0, 0, 1, 1, 0, 0, 0, 1, 1, 1, 0, 0, 1,
        1, 0, 0, 1, 0, 1, 1, 0, 0, 1, 0, 0, 1, 1, 0, 1,
        1, 1, 1, 0, 0, 0, 1, 0, 0, 1, 0, 1, 1, 0, 1, 1,
        1, 0
    )

    fun fromVideoUrl(videoUrl: String): String? {
        val vid = ShortsRepository.extractVideoId(videoUrl) ?: return null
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
        val trimmed = rawInput.trim()
        if (!trimmed.startsWith('#')) return null
        val normalized = trimmed.substring(1)
            .replace("-", "")
            .replace(" ", "")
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
