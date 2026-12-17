package com.sachinth19.cadence.data

import kotlin.math.max
import kotlin.math.min

/** Colour work on plain ARGB pixels. */
object CoverColors {
    private const val HUES = 24

    /** The colour that stands out most in a picture, bright enough for a dark page. Null if it has none. */
    fun vivid(pixels: IntArray): Int? {
        val weight = DoubleArray(HUES)
        val sums = Array(HUES) { DoubleArray(3) }
        var total = 0.0
        for (p in pixels) {
            val r = (p shr 16 and 0xFF) / 255.0
            val g = (p shr 8 and 0xFF) / 255.0
            val b = (p and 0xFF) / 255.0
            val value = max(r, max(g, b))
            val spread = value - min(r, min(g, b))
            val saturation = if (value > 0) spread / value else 0.0
            if (saturation < 0.28 || value < 0.2) continue
            val w = saturation * saturation * value
            val i = (hue(r, g, b, value, spread) * HUES).toInt().coerceIn(0, HUES - 1)
            weight[i] += w
            sums[i][0] += r * w
            sums[i][1] += g * w
            sums[i][2] += b * w
            total += w
        }
        // A few coloured specks on a black and white cover don't count.
        if (total < pixels.size * 0.006) return null
        // Neighbouring hues support each other, so a colour split over two bins still wins.
        val best = (0 until HUES).maxBy { weight[it] + 0.5 * (weight[(it + 1) % HUES] + weight[(it + HUES - 1) % HUES]) }
        if (weight[best] == 0.0) return null
        return brighten(sums[best][0] / weight[best], sums[best][1] / weight[best], sums[best][2] / weight[best])
    }

    private fun hue(r: Double, g: Double, b: Double, value: Double, spread: Double): Double {
        val h = when (value) {
            r -> (g - b) / spread
            g -> 2 + (b - r) / spread
            else -> 4 + (r - g) / spread
        } / 6
        return if (h < 0) h + 1 else h
    }

    /** Raises the colour to full brightness, then mixes in white until it reads well on black. */
    private fun brighten(r: Double, g: Double, b: Double): Int {
        val scale = 0.96 / max(r, max(g, b)).coerceAtLeast(0.01)
        val c = doubleArrayOf(r * scale, g * scale, b * scale)
        var mix = 0.0
        while (mix < 0.7 && luminance(c, mix) < 0.36) mix += 0.04
        fun channel(i: Int) = ((c[i] + (1 - c[i]) * mix) * 255).toInt().coerceIn(0, 255)
        return (0xFF shl 24) or (channel(0) shl 16) or (channel(1) shl 8) or channel(2)
    }

    private fun luminance(c: DoubleArray, mix: Double): Double {
        fun linear(i: Int): Double {
            val v = c[i] + (1 - c[i]) * mix
            return if (v <= 0.04045) v / 12.92 else Math.pow((v + 0.055) / 1.055, 2.4)
        }
        return 0.2126 * linear(0) + 0.7152 * linear(1) + 0.0722 * linear(2)
    }

    /** Three box blurs, which together look like a soft lens blur. Changes [pixels]. */
    fun blur(pixels: IntArray, width: Int, height: Int, radius: Int) {
        val scratch = IntArray(pixels.size)
        repeat(3) {
            pass(pixels, scratch, width, height, radius, 1, width)
            pass(scratch, pixels, height, width, radius, width, 1)
        }
    }

    /** Averages along lines of [length] pixels that are [step] apart; lines start [lineStep] apart. */
    private fun pass(from: IntArray, to: IntArray, length: Int, lines: Int, radius: Int, step: Int, lineStep: Int) {
        val window = radius * 2 + 1
        for (line in 0 until lines) {
            val start = line * lineStep
            var r = 0
            var g = 0
            var b = 0
            fun pixel(i: Int) = from[start + i.coerceIn(0, length - 1) * step]
            for (i in -radius..radius) {
                val p = pixel(i)
                r += p shr 16 and 0xFF
                g += p shr 8 and 0xFF
                b += p and 0xFF
            }
            for (i in 0 until length) {
                to[start + i * step] = (0xFF shl 24) or (r / window shl 16) or (g / window shl 8) or (b / window)
                val added = pixel(i + radius + 1)
                val removed = pixel(i - radius)
                r += (added shr 16 and 0xFF) - (removed shr 16 and 0xFF)
                g += (added shr 8 and 0xFF) - (removed shr 8 and 0xFF)
                b += (added and 0xFF) - (removed and 0xFF)
            }
        }
    }
}
