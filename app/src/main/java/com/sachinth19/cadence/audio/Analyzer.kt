package com.sachinth19.cadence.audio

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sqrt

/**
 * Turns the audio stream into spectrum bands and VU levels for the visualizers.
 *
 * Audio is processed ahead of when it is heard, so every ~23 ms slice is stamped with its position
 * in the stream and shown once the playback clock reaches it. When nothing has drawn a meter for a
 * second the analysis stops.
 */
class Analyzer {
    private class Slice(val dueMs: Double, val bands: FloatArray, val vuL: Float, val vuR: Float)

    private val lock = Any()
    private val pending = ArrayDeque<Slice>()
    private val targetBands = FloatArray(BANDS)
    private val shownBands = FloatArray(BANDS)
    private val targetVu = FloatArray(2)
    private val shownVu = FloatArray(2)
    private var lastStep = 0L

    // Playback clock: stream time that has been heard since the last flush.
    private var clockMs = 0.0
    private var clockStarted = 0L
    private var clockRunning = false
    private var rate = 1f

    // Audio thread only.
    private val fft = Fft(SIZE)
    private val window = FloatArray(SIZE) { (0.5 - 0.5 * cos(2 * PI * it / SIZE)).toFloat() }
    private val left = FloatArray(SIZE)
    private val right = FloatArray(SIZE)
    private val re = FloatArray(SIZE)
    private val im = FloatArray(SIZE)
    private var filled = 0
    private var framesSeen = 0L

    // Audio thread

    fun push(l: Float, r: Float, sampleRate: Int) {
        left[filled] = l
        right[filled] = r
        filled++
        framesSeen++
        if (filled < SIZE) return
        filled = 0

        val idle = synchronized(lock) {
            val idle = System.nanoTime() - lastStep > 1_000_000_000L
            if (idle) pending.clear()
            idle
        }
        if (idle) return

        val slice = Slice(
            dueMs = (framesSeen - SIZE) * 1000.0 / sampleRate,
            bands = spectrum(),
            vuL = vuLevel(left),
            vuR = vuLevel(right),
        )
        synchronized(lock) {
            pending.addLast(slice)
            while (pending.size > MAX_PENDING) pending.removeFirst()
        }
    }

    /** The stream restarted: a seek, a new song or a format change. */
    fun flush() {
        filled = 0
        framesSeen = 0
        synchronized(lock) {
            pending.clear()
            clockMs = 0.0
            clockStarted = System.nanoTime()
        }
    }

    private fun spectrum(): FloatArray {
        for (i in 0 until SIZE) {
            re[i] = (left[i] + right[i]) * 0.5f * window[i]
            im[i] = 0f
        }
        fft.forward(re, im)
        val half = SIZE / 2
        return FloatArray(BANDS) { b ->
            // Log-spaced bands, like a hardware spectrum display.
            val lo = max(1, half.toDouble().pow(b.toDouble() / BANDS).toInt())
            val hi = max(lo + 1, min(half, half.toDouble().pow((b + 1.0) / BANDS).toInt()))
            var peak = 0f
            for (k in lo until hi) peak = max(peak, fft.magnitude(re, im, k))
            // +1.5 dB per band tilt: music has much less energy up high.
            val db = 20 * log10(2 * peak / SIZE + 1e-9f) + b * 1.5f
            ((db + 72) / 62).coerceIn(0f, 1f)
        }
    }

    /** Maps RMS to the meter scale with 0 VU at about −14 dBFS. */
    private fun vuLevel(samples: FloatArray): Float {
        var sum = 0f
        for (s in samples) sum += s * s
        val dbfs = 20 * log10(max(sqrt(sum / samples.size), 1e-6f))
        return ((dbfs + 34) / 23).coerceIn(0f, 1.08f)
    }

    // Main thread

    fun setClock(running: Boolean, rate: Float) = synchronized(lock) {
        val now = System.nanoTime()
        clockMs = heardMs(now)
        clockStarted = now
        clockRunning = running
        this.rate = rate
    }

    private fun heardMs(now: Long): Double =
        if (clockRunning) clockMs + (now - clockStarted) / 1e6 * rate else clockMs

    /** Moves the displays one step forward, at most ~45 times a second however many views read them. */
    private fun advanceIfDue() {
        val now = System.nanoTime()
        if (now - lastStep < STEP_NANOS) return
        lastStep = now

        var heard = heardMs(now)
        pending.lastOrNull()?.let { newest ->
            // Re-anchor if the estimate has drifted outside what the audio buffer can hold.
            if (clockRunning && (heard > newest.dueMs + 100 || heard < newest.dueMs - 2500)) {
                clockMs = newest.dueMs - 150
                clockStarted = now
                heard = clockMs
            }
        }

        var found = false
        while (pending.isNotEmpty() && pending.first().dueMs <= heard) {
            val slice = pending.removeFirst()
            if (!found) {
                slice.bands.copyInto(targetBands)
                targetVu[0] = slice.vuL
                targetVu[1] = slice.vuR
                found = true
            } else {
                for (i in 0 until BANDS) targetBands[i] = max(targetBands[i], slice.bands[i])
                targetVu[0] = max(targetVu[0], slice.vuL)
                targetVu[1] = max(targetVu[1], slice.vuR)
            }
        }
        if (!found && (!clockRunning || pending.isEmpty())) {
            for (i in 0 until BANDS) targetBands[i] *= 0.8f
            targetVu[0] *= 0.85f
            targetVu[1] *= 0.85f
        }

        // Fast attack, slower release: bars jump on a beat and fall back smoothly.
        for (i in 0 until BANDS) {
            val t = targetBands[i]
            shownBands[i] += (t - shownBands[i]) * if (t > shownBands[i]) 0.75f else 0.22f
        }
        for (c in 0..1) {
            val t = targetVu[c]
            shownVu[c] += (t - shownVu[c]) * if (t > shownVu[c]) 0.45f else 0.15f
        }
    }

    fun readBands(into: FloatArray) = synchronized(lock) {
        advanceIfDue()
        shownBands.copyInto(into)
        Unit
    }

    /** 0 = left, 1 = right. Returns 0…1.08 on the VU scale (−20…+3 VU). */
    fun readVu(channel: Int): Float = synchronized(lock) {
        advanceIfDue()
        shownVu[channel]
    }

    companion object {
        const val BANDS = 16
        private const val SIZE = 1024
        private const val MAX_PENDING = 128
        private const val STEP_NANOS = 1_000_000_000L / 45
    }
}
