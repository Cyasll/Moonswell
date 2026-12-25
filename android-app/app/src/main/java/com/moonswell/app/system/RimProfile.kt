package com.moonswell.app.system

import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

/** Distances and corner radii are in dp. Mask dimensions and stride are in pixels. */
internal object RimProfile {
    const val DEPTH = 14f

    fun opacity(distance: Float): Int {
        val remaining = 1f - (distance / DEPTH).coerceIn(0f, 1f)
        return (255f * remaining * remaining * remaining).roundToInt()
    }

    /** Subtle 4.8 second cycle. Only called while the device is actively being operated. */
    fun pulse(elapsed: Long): Float =
        .95f + .05f * cos((elapsed % 4800L) * (Math.PI / 2400.0)).toFloat()

    fun mask(width: Int, height: Int, stride: Int, corners: FloatArray, samples: Float = 1f): ByteArray {
        val pixels = ByteArray(height * stride)
        val extent = (max(DEPTH, corners.max()) * samples).toInt() + 2
        for (y in 0 until height) {
            val top = y < height / 2
            val dy = (min(y, height - 1 - y) + .5f) / samples
            var x = 0
            while (x < width) {
                if (x == extent && width > 2 * extent) {
                    // The middle of each scanline has constant distance from the nearest edge.
                    if (dy < DEPTH) pixels.fill(opacity(dy).toByte(), y * stride + x, y * stride + width - extent)
                    x = width - extent
                }
                val left = x < width / 2
                val dx = (min(x, width - 1 - x) + .5f) / samples
                val radius = corners[if (top) (if (left) 0 else 1) else (if (left) 3 else 2)]
                val distance = if (dx < radius && dy < radius) {
                    val a = radius - dx
                    val b = radius - dy
                    radius - sqrt(a * a + b * b)
                } else min(dx, dy)
                // Pixels outside the rounded outline are removed by the antialiased drawing path.
                pixels[y * stride + x] = opacity(distance).toByte()
                x++
            }
        }
        return pixels
    }
}
