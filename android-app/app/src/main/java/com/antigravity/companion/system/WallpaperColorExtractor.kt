package com.antigravity.companion.system

import android.graphics.Bitmap
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cbrt
import kotlin.math.pow
import kotlin.math.sqrt

data class ExtractedSeedColor(
    val hue: Float,
    val chroma: Float,
)

/**
 * Pure-Kotlin perceptual OKLCH dominant vibrant accent extractor.
 * Scores sampled pixels by hue bin popularity weighted by perceptual chroma and balanced lightness,
 * ignoring muddy darks and washed-out whites so extracted themes look vivid and harmonious.
 */
object WallpaperColorExtractor {

    fun extractFromBitmap(bitmap: Bitmap): ExtractedSeedColor {
        val sampleW = 48
        val sampleH = 48
        val small = Bitmap.createScaledBitmap(bitmap, sampleW, sampleH, true)
        val pixels = IntArray(sampleW * sampleH)
        small.getPixels(pixels, 0, sampleW, 0, 0, sampleW, sampleH)
        if (small != bitmap) small.recycle()
        return extractFromArgbPixels(pixels)
    }

    fun extractFromArgbPixels(argbPixels: IntArray): ExtractedSeedColor {
        if (argbPixels.isEmpty()) return ExtractedSeedColor(hue = 268f, chroma = 0.16f)

        val binCount = 36 // 10-degree hue buckets
        val binWeight = DoubleArray(binCount)
        val binHueSumSin = DoubleArray(binCount)
        val binHueSumCos = DoubleArray(binCount)
        val binChromaSum = DoubleArray(binCount)

        for (pixel in argbPixels) {
            val r = ((pixel ushr 16) and 0xFF) / 255.0
            val g = ((pixel ushr 8) and 0xFF) / 255.0
            val b = (pixel and 0xFF) / 255.0

            val (l, c, hDeg) = srgbToOklch(r, g, b)
            if (l < 0.16 || l > 0.92 || c < 0.03) continue

            // Favor vivid mid-tone colors
            val lightnessScore = 1.0 - kotlin.math.abs(l - 0.58)
            val weight = (c * c * 40.0 + c) * lightnessScore.coerceAtLeast(0.15)
            val bin = ((hDeg / 10.0).toInt()).coerceIn(0, binCount - 1)
            val rad = hDeg * (PI / 180.0)

            binWeight[bin] += weight
            binHueSumSin[bin] += kotlin.math.sin(rad) * weight
            binHueSumCos[bin] += kotlin.math.cos(rad) * weight
            binChromaSum[bin] += c * weight
        }

        var bestBin = -1
        var bestScore = 0.0
        for (i in 0 until binCount) {
            // Smooth across adjacent bins so split hues aren't penalized
            val prev = (i + binCount - 1) % binCount
            val next = (i + 1) % binCount
            val smoothScore = binWeight[i] + 0.35 * (binWeight[prev] + binWeight[next])
            if (smoothScore > bestScore) {
                bestScore = smoothScore
                bestBin = i
            }
        }

        if (bestBin == -1 || binWeight[bestBin] <= 0.0) {
            return ExtractedSeedColor(hue = 258f, chroma = 0.06f)
        }

        var meanHue = Math.toDegrees(atan2(binHueSumSin[bestBin], binHueSumCos[bestBin])).toFloat()
        if (meanHue < 0f) meanHue += 360f
        val meanChroma = (binChromaSum[bestBin] / binWeight[bestBin]).toFloat().coerceIn(0.08f, 0.22f)
        return ExtractedSeedColor(hue = meanHue, chroma = meanChroma)
    }

    internal fun srgbToOklch(r: Double, g: Double, b: Double): Triple<Double, Double, Double> {
        val lr = srgbToLinear(r)
        val lg = srgbToLinear(g)
        val lb = srgbToLinear(b)

        val l = cbrt(0.4122214708 * lr + 0.5363325363 * lg + 0.0514459929 * lb)
        val m = cbrt(0.2119034982 * lr + 0.6806995451 * lg + 0.1073969566 * lb)
        val s = cbrt(0.0883024619 * lr + 0.2817188376 * lg + 0.6299787005 * lb)

        val okL = 0.2104542553 * l + 0.7936177850 * m - 0.0040720468 * s
        val okA = 1.9779984951 * l - 2.4285922050 * m + 0.4505937099 * s
        val okB = 0.0259040371 * l + 0.7827717662 * m - 0.8086757660 * s

        val chroma = sqrt(okA * okA + okB * okB)
        var hue = Math.toDegrees(atan2(okB, okA))
        if (hue < 0.0) hue += 360.0
        return Triple(okL, chroma, hue)
    }

    private fun srgbToLinear(c: Double): Double =
        if (c <= 0.04045) c / 12.92 else ((c + 0.055) / 1.055).pow(2.4)
}
