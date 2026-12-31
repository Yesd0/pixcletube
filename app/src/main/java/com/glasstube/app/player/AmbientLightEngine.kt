package com.glasstube.app.player

import android.graphics.Bitmap
import android.graphics.Color as AndroidColor
import androidx.compose.ui.graphics.Color
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.sqrt

data class AmbientLightFrame(
    val left: Color,
    val right: Color,
    val top: Color,
    val bottom: Color,
    val isSceneCut: Boolean,
    val transitionDurationMs: Int
)

/**
 * Lightweight, zero-dependency, on-device Smart Ambilight Engine (< 1 ms per frame).
 *
 * Features:
 * - Black-bar and muddy-gray filtering so letterbox borders never dull the glow.
 * - 12-bin perceptual HSV dominant-hue clustering weighted by saturation² * value.
 * - Dark-scene and HDR contrast awareness (dims smoothly toward OLED black).
 * - Adaptive EMA smoothing: silky pans (~850 ms), crisp scene cuts (~220 ms),
 *   plus anti-strobe damping when rapid flashes occur.
 */
class AmbientLightEngine {

    private var prevLeft = Color(0xFF101014)
    private var prevRight = Color(0xFF101014)
    private var prevTop = Color(0xFF0A0A0E)
    private var prevBottom = Color(0xFF0A0A0E)
    private var initialized = false
    private val recentCutTimestamps = ArrayDeque<Long>(4)

    fun reset() {
        prevLeft = Color(0xFF101014)
        prevRight = Color(0xFF101014)
        prevTop = Color(0xFF0A0A0E)
        prevBottom = Color(0xFF0A0A0E)
        initialized = false
        recentCutTimestamps.clear()
    }

    fun processBitmap(bmp: Bitmap, isHdr: Boolean = false): AmbientLightFrame {
        val w = bmp.width.coerceAtLeast(1)
        val h = bmp.height.coerceAtLeast(1)
        val edgeX = (w / 6).coerceAtLeast(1)
        val edgeY = (h / 4).coerceAtLeast(1)
        val innerX = if (w > edgeX * 2) edgeX until (w - edgeX) else 0 until w
        val innerY = if (h > edgeY * 2) edgeY until (h - edgeY) else 0 until h

        val rawLeft = clusterEdgeColor(bmp, 0 until edgeX, innerY, isHdr)
        val rawRight = clusterEdgeColor(bmp, (w - edgeX).coerceAtLeast(0) until w, innerY, isHdr)
        val rawTop = clusterEdgeColor(bmp, innerX, 0 until edgeY, isHdr)
        val rawBottom = clusterEdgeColor(bmp, innerX, (h - edgeY).coerceAtLeast(0) until h, isHdr)

        val now = System.currentTimeMillis()
        if (!initialized) {
            initialized = true
            prevLeft = rawLeft
            prevRight = rawRight
            prevTop = rawTop
            prevBottom = rawBottom
            return AmbientLightFrame(rawLeft, rawRight, rawTop, rawBottom, false, 680)
        }

        val maxDelta = maxOf(
            perceptualDistance(prevLeft, rawLeft),
            perceptualDistance(prevRight, rawRight),
            perceptualDistance(prevTop, rawTop),
            perceptualDistance(prevBottom, rawBottom)
        )

        val rawCut = maxDelta >= 0.42f
        if (rawCut) {
            recentCutTimestamps.addLast(now)
            while (recentCutTimestamps.isNotEmpty() && now - recentCutTimestamps.first() > 1_500L) {
                recentCutTimestamps.removeFirst()
            }
        }
        val isStrobing = recentCutTimestamps.size >= 3

        val (alpha, durationMs, sceneCut) = when {
            isStrobing -> Triple(0.22f, 920, false)
            rawCut -> Triple(0.88f, 220, true)
            maxDelta >= 0.16f -> Triple(0.58f, 520, false)
            else -> Triple(0.28f, 860, false)
        }

        prevLeft = lerpColor(prevLeft, rawLeft, alpha)
        prevRight = lerpColor(prevRight, rawRight, alpha)
        prevTop = lerpColor(prevTop, rawTop, alpha)
        prevBottom = lerpColor(prevBottom, rawBottom, alpha)

        return AmbientLightFrame(
            left = prevLeft,
            right = prevRight,
            top = prevTop,
            bottom = prevBottom,
            isSceneCut = sceneCut,
            transitionDurationMs = durationMs
        )
    }

    /**
     * Checks whether a bitmap readback (e.g. from PixelCopy on a protected/10-bit SurfaceView)
     * actually contains usable non-black pixel energy.
     */
    fun hasUsableSignal(bmp: Bitmap): Boolean {
        var nonBlack = 0
        var total = 0
        val stepX = max(1, bmp.width / 8)
        val stepY = max(1, bmp.height / 6)
        var x = 0
        while (x < bmp.width) {
            var y = 0
            while (y < bmp.height) {
                val px = bmp.getPixel(x, y)
                val maxCh = maxOf(AndroidColor.red(px), AndroidColor.green(px), AndroidColor.blue(px))
                if (maxCh > 12) nonBlack++
                total++
                y += stepY
            }
            x += stepX
        }
        return total > 0 && nonBlack > 0
    }

    private fun clusterEdgeColor(
        bmp: Bitmap,
        xs: IntRange,
        ys: IntRange,
        isHdr: Boolean
    ): Color {
        val binWeight = FloatArray(12)
        val binR = FloatArray(12)
        val binG = FloatArray(12)
        val binB = FloatArray(12)

        var fallbackR = 0f
        var fallbackG = 0f
        var fallbackB = 0f
        var fallbackCount = 0
        var maxV = 0f
        val hsv = FloatArray(3)

        for (x in xs) {
            if (x !in 0 until bmp.width) continue
            for (y in ys) {
                if (y !in 0 until bmp.height) continue
                val px = bmp.getPixel(x, y)
                val r = AndroidColor.red(px) / 255f
                val g = AndroidColor.green(px) / 255f
                val b = AndroidColor.blue(px) / 255f
                AndroidColor.RGBToHSV(
                    AndroidColor.red(px),
                    AndroidColor.green(px),
                    AndroidColor.blue(px),
                    hsv
                )
                val hue = hsv[0]
                val sat = hsv[1]
                val value = hsv[2]
                if (value > maxV) maxV = value

                // Skip letterbox black bars for fallback brightness calculation
                if (value >= 0.08f) {
                    fallbackR += r
                    fallbackG += g
                    fallbackB += b
                    fallbackCount++
                }

                // Ignore dead black bars and washed-out gray mud when clustering dominant hues
                if (value >= 0.12f && sat >= 0.08f) {
                    val bin = ((hue / 30f).toInt()).coerceIn(0, 11)
                    val w = (sat * sat) * (0.35f + value * 0.65f)
                    binWeight[bin] += w
                    binR[bin] += r * w
                    binG[bin] += g * w
                    binB[bin] += b * w
                }
            }
        }

        // Genuinely dark scene: dim smoothly to deep OLED black (preserves HDR contrast)
        if (maxV < 0.09f || fallbackCount == 0) {
            return if (isHdr) Color.Black else Color(0xFF0A0A0E)
        }

        var bestBin = -1
        var bestWeight = 0f
        for (i in 0 until 12) {
            if (binWeight[i] > bestWeight) {
                bestWeight = binWeight[i]
                bestBin = i
            }
        }

        val baseR: Float
        val baseG: Float
        val baseB: Float
        if (bestBin >= 0 && bestWeight > 0.02f) {
            // Merge adjacent hue bin slightly for smoother gradient accuracy
            val prevBin = (bestBin + 11) % 12
            val nextBin = (bestBin + 1) % 12
            var wSum = binWeight[bestBin]
            var rSum = binR[bestBin]
            var gSum = binG[bestBin]
            var bSum = binB[bestBin]
            if (binWeight[prevBin] > bestWeight * 0.35f) {
                wSum += binWeight[prevBin] * 0.5f
                rSum += binR[prevBin] * 0.5f
                gSum += binG[prevBin] * 0.5f
                bSum += binB[prevBin] * 0.5f
            }
            if (binWeight[nextBin] > bestWeight * 0.35f) {
                wSum += binWeight[nextBin] * 0.5f
                rSum += binR[nextBin] * 0.5f
                gSum += binG[nextBin] * 0.5f
                bSum += binB[nextBin] * 0.5f
            }
            baseR = (rSum / wSum).coerceIn(0f, 1f)
            baseG = (gSum / wSum).coerceIn(0f, 1f)
            baseB = (bSum / wSum).coerceIn(0f, 1f)
        } else {
            baseR = (fallbackR / fallbackCount).coerceIn(0f, 1f)
            baseG = (fallbackG / fallbackCount).coerceIn(0f, 1f)
            baseB = (fallbackB / fallbackCount).coerceIn(0f, 1f)
        }

        val avg = (baseR + baseG + baseB) / 3f
        val satBoost = if (isHdr) 1.25f else 1.52f
        val lumScale = if (isHdr) 0.52f else 1.05f
        val minFloor = if (isHdr) 0.0f else 0.04f
        val maxCeil = if (isHdr) 0.58f else 0.90f

        val finalR = ((avg + (baseR - avg) * satBoost) * lumScale).coerceIn(minFloor, maxCeil)
        val finalG = ((avg + (baseG - avg) * satBoost) * lumScale).coerceIn(minFloor, maxCeil)
        val finalB = ((avg + (baseB - avg) * satBoost) * lumScale).coerceIn(minFloor, maxCeil)
        return Color(finalR, finalG, finalB, 1f)
    }

    private fun perceptualDistance(a: Color, b: Color): Float {
        val dr = a.red - b.red
        val dg = a.green - b.green
        val db = a.blue - b.blue
        return sqrt(0.30f * dr * dr + 0.59f * dg * dg + 0.11f * db * db)
    }

    private fun lerpColor(a: Color, b: Color, t: Float): Color {
        val k = t.coerceIn(0f, 1f)
        return Color(
            red = a.red + (b.red - a.red) * k,
            green = a.green + (b.green - a.green) * k,
            blue = a.blue + (b.blue - a.blue) * k,
            alpha = 1f
        )
    }
}
