package com.sachinth19.cadence.audio

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sinh
import kotlin.math.sqrt

/** Filter shapes available in parametric mode. */
enum class FilterKind(val title: String, val usesGain: Boolean) {
    Bell("Bell", true),
    LowShelf("Low Shelf", true),
    HighShelf("High Shelf", true),
    LowPass("Low Pass", false),
    HighPass("High Pass", false),
    Notch("Notch", false),
}

/** One equalizer filter, independent of the sample rate. */
data class FilterSpec(val kind: FilterKind, val frequency: Float, val gain: Float, val q: Float)

/** Normalised second-order filter (RBJ Audio EQ Cookbook). */
class Biquad(val b0: Double, val b1: Double, val b2: Double, val a1: Double, val a2: Double) {

    /** Gain in dB at [frequency]. */
    fun responseDb(frequency: Double, sampleRate: Double): Double {
        val w = 2 * PI * frequency / sampleRate
        val numRe = b0 + b1 * cos(w) + b2 * cos(2 * w)
        val numIm = b1 * sin(w) + b2 * sin(2 * w)
        val denRe = 1 + a1 * cos(w) + a2 * cos(2 * w)
        val denIm = a1 * sin(w) + a2 * sin(2 * w)
        val power = (numRe * numRe + numIm * numIm) / max(denRe * denRe + denIm * denIm, 1e-12)
        return 10 * log10(max(power, 1e-12))
    }

    companion object {
        /** Returns null when the filter would do nothing at this sample rate. */
        fun of(spec: FilterSpec, sampleRate: Double): Biquad? {
            if (spec.kind.usesGain && abs(spec.gain) < 0.01f) return null
            if (spec.frequency >= sampleRate * 0.49) return null

            val w0 = 2 * PI * spec.frequency / sampleRate
            val c = cos(w0)
            val alpha = sin(w0) / (2 * spec.q)
            val a = 10.0.pow(spec.gain / 40.0)
            val s = 2 * sqrt(a) * alpha

            return when (spec.kind) {
                FilterKind.Bell -> normalised(
                    1 + alpha * a, -2 * c, 1 - alpha * a,
                    1 + alpha / a, -2 * c, 1 - alpha / a,
                )
                FilterKind.LowShelf -> normalised(
                    a * ((a + 1) - (a - 1) * c + s),
                    2 * a * ((a - 1) - (a + 1) * c),
                    a * ((a + 1) - (a - 1) * c - s),
                    (a + 1) + (a - 1) * c + s,
                    -2 * ((a - 1) + (a + 1) * c),
                    (a + 1) + (a - 1) * c - s,
                )
                FilterKind.HighShelf -> normalised(
                    a * ((a + 1) + (a - 1) * c + s),
                    -2 * a * ((a - 1) + (a + 1) * c),
                    a * ((a + 1) + (a - 1) * c - s),
                    (a + 1) - (a - 1) * c + s,
                    2 * ((a - 1) - (a + 1) * c),
                    (a + 1) - (a - 1) * c - s,
                )
                FilterKind.LowPass -> normalised(
                    (1 - c) / 2, 1 - c, (1 - c) / 2,
                    1 + alpha, -2 * c, 1 - alpha,
                )
                FilterKind.HighPass -> normalised(
                    (1 + c) / 2, -(1 + c), (1 + c) / 2,
                    1 + alpha, -2 * c, 1 - alpha,
                )
                FilterKind.Notch -> normalised(
                    1.0, -2 * c, 1.0,
                    1 + alpha, -2 * c, 1 - alpha,
                )
            }
        }

        /** Q for a bandwidth given in octaves. */
        fun qForBandwidth(octaves: Double): Float = (1 / (2 * sinh(ln(2.0) / 2 * octaves))).toFloat()

        private fun normalised(b0: Double, b1: Double, b2: Double, a0: Double, a1: Double, a2: Double) =
            Biquad(b0 / a0, b1 / a0, b2 / a0, a1 / a0, a2 / a0)
    }
}

/**
 * Look-ahead peak limiter. The gain is the moving average of a held minimum, so it is already
 * low enough when a peak leaves the delay line and the output never exceeds [THRESHOLD].
 */
class Limiter(private val channels: Int, sampleRate: Int) {
    private val length = max(sampleRate / 200, 1)
    private val delay = Array(channels) { FloatArray(length) }
    // One longer than the delay, so every gain that is averaged already accounts for the outgoing frame.
    private val window = length + 1
    private val targets = FloatArray(window) { 1f }
    private val envelope = DoubleArray(length) { 1.0 }
    private val release = 1 - exp(-1.0 / (0.12 * sampleRate))
    private var sum = length.toDouble()
    private var held = 1.0
    private var lowest = 1f
    private var lowestAge = 0
    private var pos = 0
    private var targetPos = 0

    /** Processes one frame in place, delaying it by [length] samples. */
    fun process(frame: FloatArray, enabled: Boolean) {
        var peak = 0f
        for (c in 0 until channels) peak = max(peak, abs(frame[c]))
        val target = if (enabled && peak > THRESHOLD) THRESHOLD / peak else 1f

        targets[targetPos] = target
        lowestAge++
        if (target <= lowest) {
            lowest = target
            lowestAge = 0
        } else if (lowestAge >= window) {
            lowest = 1f
            for (i in 1..window) {
                val t = targets[(targetPos + i) % window]
                if (t <= lowest) {
                    lowest = t
                    lowestAge = window - i
                }
            }
        }

        held = if (lowest < held) lowest.toDouble() else held + (lowest - held) * release
        sum += held - envelope[pos]
        envelope[pos] = held
        val gain = min(sum / length, 1.0).toFloat()

        for (c in 0 until channels) {
            val line = delay[c]
            val out = line[pos]
            line[pos] = frame[c]
            frame[c] = out * gain
        }
        if (++pos == length) pos = 0
        if (++targetPos == window) targetPos = 0
    }

    companion object {
        const val THRESHOLD = 0.98f
    }
}

/** In-place radix-2 FFT of a fixed power-of-two size. */
class Fft(private val size: Int) {
    private val cosTable = FloatArray(size / 2) { cos(2 * PI * it / size).toFloat() }
    private val sinTable = FloatArray(size / 2) { sin(2 * PI * it / size).toFloat() }

    fun forward(re: FloatArray, im: FloatArray) {
        var j = 0
        for (i in 1 until size) {
            var bit = size shr 1
            while (j and bit != 0) {
                j = j xor bit
                bit = bit shr 1
            }
            j = j xor bit
            if (i < j) {
                val r = re[i]; re[i] = re[j]; re[j] = r
                val m = im[i]; im[i] = im[j]; im[j] = m
            }
        }
        var len = 2
        while (len <= size) {
            val half = len / 2
            val step = size / len
            for (start in 0 until size step len) {
                for (k in 0 until half) {
                    val c = cosTable[k * step]
                    val s = sinTable[k * step]
                    val a = start + k
                    val b = a + half
                    val xr = re[b] * c + im[b] * s
                    val xi = im[b] * c - re[b] * s
                    re[b] = re[a] - xr
                    im[b] = im[a] - xi
                    re[a] += xr
                    im[a] += xi
                }
            }
            len = len shl 1
        }
    }

    fun magnitude(re: FloatArray, im: FloatArray, bin: Int): Float = hypot(re[bin], im[bin])
}
