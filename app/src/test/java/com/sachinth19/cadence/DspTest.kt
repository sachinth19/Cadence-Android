package com.sachinth19.cadence

import com.sachinth19.cadence.audio.Biquad
import com.sachinth19.cadence.audio.Fft
import com.sachinth19.cadence.audio.FilterKind
import com.sachinth19.cadence.audio.FilterSpec
import com.sachinth19.cadence.audio.Limiter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.sin
import kotlin.random.Random

class DspTest {
    private val rate = 48000.0

    private fun response(kind: FilterKind, gain: Float, at: Double) =
        Biquad.of(FilterSpec(kind, 1000f, gain, 1f), rate)!!.responseDb(at, rate)

    @Test
    fun bellReachesItsGainAtTheCentre() {
        assertEquals(6.0, response(FilterKind.Bell, 6f, 1000.0), 0.01)
        assertEquals(0.0, response(FilterKind.Bell, 6f, 20.0), 0.05)
    }

    @Test
    fun shelvesLiftOnlyTheirSide() {
        assertEquals(6.0, response(FilterKind.LowShelf, 6f, 20.0), 0.05)
        assertEquals(0.0, response(FilterKind.LowShelf, 6f, 20000.0), 0.05)
        assertEquals(0.0, response(FilterKind.HighShelf, 6f, 20.0), 0.05)
        assertEquals(6.0, response(FilterKind.HighShelf, 6f, 20000.0), 0.05)
    }

    @Test
    fun passFiltersCut() {
        assertTrue(response(FilterKind.LowPass, 0f, 10000.0) < -35)
        assertTrue(response(FilterKind.HighPass, 0f, 100.0) < -35)
        assertTrue(response(FilterKind.Notch, 0f, 1000.0) < -60)
    }

    @Test
    fun filtersWithNoEffectAreSkipped() {
        assertNull(Biquad.of(FilterSpec(FilterKind.Bell, 1000f, 0f, 1f), rate))
        assertNull(Biquad.of(FilterSpec(FilterKind.Bell, 20000f, 6f, 1f), 32000.0))
    }

    @Test
    fun limiterNeverExceedsItsThreshold() {
        val limiter = Limiter(1, 48000)
        val random = Random(1)
        val frame = FloatArray(1)
        repeat(48000) {
            frame[0] = (random.nextFloat() * 2 - 1) * if (it % 5000 < 300) 4f else 0.5f
            limiter.process(frame, enabled = true)
            assertTrue("frame $it: ${frame[0]}", abs(frame[0]) <= Limiter.THRESHOLD + 1e-4f)
        }
    }

    @Test
    fun limiterLeavesQuietAudioUnchanged() {
        val limiter = Limiter(1, 48000)
        val delay = 240
        val frame = FloatArray(1)
        fun sample(i: Int) = 0.5f * sin(2 * PI * 440 * i / 48000).toFloat()
        for (i in 0 until 4800) {
            frame[0] = sample(i)
            limiter.process(frame, enabled = true)
            if (i >= delay) assertEquals(sample(i - delay), frame[0], 1e-5f)
        }
    }

    @Test
    fun fftFindsATone() {
        val fft = Fft(1024)
        val re = FloatArray(1024) { sin(2 * PI * 64 * it / 1024).toFloat() }
        val im = FloatArray(1024)
        fft.forward(re, im)
        assertEquals(512f, fft.magnitude(re, im, 64), 0.1f)
        var other = 0f
        for (bin in 0 until 512) if (bin != 64) other = max(other, fft.magnitude(re, im, bin))
        assertTrue(other < 0.1f)
    }
}
