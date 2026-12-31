package com.glasstube.app.data.extractor

import android.content.Context
import android.hardware.display.DisplayManager
import android.media.MediaCodecInfo
import android.media.MediaCodecList
import android.os.Build
import android.view.Display

/**
 * Inspects device MediaCodec hardware decoders and HDR display capabilities once
 * so 4K/1440p streams prefer hardware-accelerated VP9/H.264/AV1 and true original
 * HDR10/HLG streams are unlocked only on Android 12+ devices with real HDR hardware.
 */
object CodecSupportHelper {

    private val HDR_ITAGS = setOf(
        330, 331, 332, 333, 334, 335, 336, 337, // VP9 Profile 2 HDR
        694, 695, 696, 697, 698, 699, 700, 701, 702 // AV1 10-bit HDR
    )

    @Volatile
    private var hdrDisplaySupported: Boolean = false

    val hasHardwareAv1: Boolean by lazy { hasHardwareDecoderFor("video/av01") }
    val hasHardwareVp9: Boolean by lazy { hasHardwareDecoderFor("video/x-vnd.on2.vp9") }
    val hasHardwareVp9Hdr: Boolean by lazy { hasHardwareHdrProfile("video/x-vnd.on2.vp9") }
    val hasHardwareAv1Hdr: Boolean by lazy { hasHardwareHdrProfile("video/av01") }

    fun initialize(context: Context) {
        hdrDisplaySupported = detectHdrDisplay(context.applicationContext)
    }

    /**
     * True HDR + SurfaceView is restricted to Android 12+ (API 31) with an HDR display
     * and a hardware 10-bit VP9/AV1 decoder to prevent washed-out tone mapping or SurfaceView
     * Compose transform/clipping issues on older Android releases.
     */
    fun canPlayHdr(): Boolean {
        return Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            hdrDisplaySupported &&
            (hasHardwareVp9Hdr || hasHardwareAv1Hdr)
    }

    fun hdrCodecSupported(codecString: String): Boolean {
        val lower = codecString.lowercase()
        return when {
            lower.startsWith("vp9") || lower.startsWith("vp09") -> hasHardwareVp9Hdr
            lower.startsWith("av01") -> hasHardwareAv1Hdr
            else -> hasHardwareVp9Hdr || hasHardwareAv1Hdr
        }
    }

    fun isHdrStream(
        itag: Int,
        codecString: String,
        qualityLabel: String,
        transferCharacteristics: String = ""
    ): Boolean {
        if (itag in HDR_ITAGS) return true
        if (qualityLabel.contains("HDR", ignoreCase = true)) return true
        if (transferCharacteristics.contains("SMPTEST2084", ignoreCase = true) ||
            transferCharacteristics.contains("ARIB_STD_B67", ignoreCase = true)
        ) {
            return true
        }
        val lower = codecString.lowercase()
        if (lower.startsWith("vp09.02") || lower.startsWith("vp09.03")) return true
        // Only treat AV1 10-bit as HDR when paired with known HDR transfer metadata / HDR label / HDR itag above.
        return false
    }

    fun codecPriority(codecString: String): Int {
        val lower = codecString.lowercase()
        return when {
            lower.startsWith("avc") -> 3
            lower.startsWith("vp9") || lower.startsWith("vp09") -> if (hasHardwareVp9) 3 else 1
            lower.startsWith("av01") -> if (hasHardwareAv1) 3 else 0
            else -> 2
        }
    }

    fun readableCodec(codecString: String, formatName: String): String {
        val lower = codecString.lowercase()
        return when {
            lower.startsWith("avc") -> "H.264"
            lower.startsWith("vp9") || lower.startsWith("vp09") -> "VP9"
            lower.startsWith("av01") -> "AV1"
            else -> formatName
        }
    }

    private fun hasHardwareDecoderFor(mimeType: String): Boolean {
        return runCatching {
            val list = MediaCodecList(MediaCodecList.REGULAR_CODECS)
            list.codecInfos.any { info ->
                !info.isEncoder &&
                    info.supportedTypes.any { it.equals(mimeType, ignoreCase = true) } &&
                    isHardware(info)
            }
        }.getOrDefault(false)
    }

    private fun isHardware(info: MediaCodecInfo): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            info.isHardwareAccelerated && !info.isSoftwareOnly
        } else {
            val name = info.name.lowercase()
            !name.startsWith("omx.google.") && !name.startsWith("c2.android.")
        }
    }

    private fun hasHardwareHdrProfile(mimeType: String): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return false
        return runCatching {
            val list = MediaCodecList(MediaCodecList.REGULAR_CODECS)
            list.codecInfos.any { info ->
                if (info.isEncoder || !isHardware(info)) return@any false
                if (info.supportedTypes.none { it.equals(mimeType, ignoreCase = true) }) return@any false
                val caps = runCatching { info.getCapabilitiesForType(mimeType) }.getOrNull() ?: return@any false
                caps.profileLevels.any { pl ->
                    when (mimeType) {
                        "video/x-vnd.on2.vp9" ->
                            pl.profile == MediaCodecInfo.CodecProfileLevel.VP9Profile2HDR ||
                                pl.profile == MediaCodecInfo.CodecProfileLevel.VP9Profile2HDR10Plus ||
                                pl.profile == MediaCodecInfo.CodecProfileLevel.VP9Profile2
                        "video/av01" ->
                            pl.profile == MediaCodecInfo.CodecProfileLevel.AV1ProfileMain10HDR10 ||
                                pl.profile == MediaCodecInfo.CodecProfileLevel.AV1ProfileMain10HDR10Plus ||
                                pl.profile == MediaCodecInfo.CodecProfileLevel.AV1ProfileMain10
                        else -> false
                    }
                }
            }
        }.getOrDefault(false)
    }

    private fun detectHdrDisplay(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return false
        return runCatching {
            val dm = context.getSystemService(DisplayManager::class.java) ?: return@runCatching false
            val display = dm.getDisplay(Display.DEFAULT_DISPLAY) ?: return@runCatching false
            val types = display.hdrCapabilities?.supportedHdrTypes ?: return@runCatching false
            types.isNotEmpty()
        }.getOrDefault(false)
    }
}
