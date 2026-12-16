package com.sachinth19.cadence.audio

import androidx.media3.common.C
import java.nio.ByteBuffer
import kotlin.math.min
import kotlin.math.pow

/** What the processor should do; replaced as a whole whenever a setting changes. */
data class EffectSettings(
    val filters: List<FilterSpec?> = emptyList(),
    val preampDb: Float = 0f,
    val equalizerEnabled: Boolean = true,
    val limiterEnabled: Boolean = true,
    /** −1 (left) … 0 … +1 (right). */
    val balance: Float = 0f,
    /** Pass samples through untouched. */
    val bypass: Boolean = false,
)

/**
 * Gapless trim → equalizer → limiter → balance on 32-bit float samples, with a feed to the
 * [Analyzer]. Called from the playback thread; only [settings] may be set from elsewhere.
 */
class EffectsProcessor(private val analyzer: Analyzer?) {
    @Volatile
    var settings = EffectSettings()

    private var sampleRate = 0
    private var channels = 0
    private var applied: EffectSettings? = null
    private var sections = arrayOfNulls<Biquad>(0)
    private var z1 = emptyArray<DoubleArray>()
    private var z2 = emptyArray<DoubleArray>()
    private var frame = FloatArray(0)
    private var limiter: Limiter? = null
    private var preamp = 1f

    // Encoder delay to drop at the start, and padding held back so it can be dropped at the end.
    private var skipFrames = 0
    private var held = FloatArray(0)
    private var heldStart = 0
    private var heldCount = 0
    private var heldFrames = 0

    /** Starts a new song. Filter state is kept when the format is the same, so albums play gaplessly. */
    fun configure(sampleRate: Int, channels: Int, encoderDelay: Int, encoderPadding: Int) {
        if (this.sampleRate != sampleRate || this.channels != channels) {
            this.sampleRate = sampleRate
            this.channels = channels
            frame = FloatArray(channels)
            clearState()
        }
        skipFrames = encoderDelay.coerceIn(0, sampleRate)
        heldFrames = encoderPadding.coerceIn(0, sampleRate)
        held = FloatArray(heldFrames * channels)
        heldStart = 0
        heldCount = 0
    }

    /** Playback jumped to another position. */
    fun flush() {
        skipFrames = 0
        heldStart = 0
        heldCount = 0
        clearState()
    }

    private fun clearState() {
        applied = null
        z1 = emptyArray()
        z2 = emptyArray()
        limiter = if (channels > 0) Limiter(channels, sampleRate) else null
        analyzer?.flush()
    }

    private fun apply(new: EffectSettings) {
        sections = Array(new.filters.size) { i ->
            if (new.equalizerEnabled) new.filters[i]?.let { Biquad.of(it, sampleRate.toDouble()) } else null
        }
        if (z1.size != channels || z1.any { it.size != sections.size }) {
            z1 = Array(channels) { DoubleArray(sections.size) }
            z2 = Array(channels) { DoubleArray(sections.size) }
        }
        preamp = if (new.equalizerEnabled) 10f.pow(new.preampDb / 20) else 1f
        applied = new
    }

    /** Reads every frame of [input] without moving its position and writes float samples to [output]. */
    fun process(input: ByteBuffer, encoding: Int, output: ByteBuffer) {
        val current = settings
        if (current !== applied) apply(current)
        val sampleSize = sampleSize(encoding)
        val frames = input.remaining() / (sampleSize * channels)
        var at = input.position()
        repeat(frames) {
            for (c in 0 until channels) {
                frame[c] = readSample(input, at, encoding)
                at += sampleSize
            }
            if (skipFrames > 0) {
                skipFrames--
            } else if (exchangeWithHeld()) {
                processFrame(current)
                for (c in 0 until channels) output.putFloat(frame[c])
            }
        }
    }

    /** Swaps the new frame for the oldest held one. False while the hold is still filling up. */
    private fun exchangeWithHeld(): Boolean {
        if (heldFrames == 0) return true
        if (heldCount < heldFrames) {
            System.arraycopy(frame, 0, held, heldCount * channels, channels)
            heldCount++
            return false
        }
        for (c in 0 until channels) {
            val i = heldStart * channels + c
            val old = held[i]
            held[i] = frame[c]
            frame[c] = old
        }
        if (++heldStart == heldFrames) heldStart = 0
        return true
    }

    private fun processFrame(current: EffectSettings) {
        if (!current.bypass) {
            for (c in 0 until channels) {
                var x = (frame[c] * preamp).toDouble()
                val s1 = z1[c]
                val s2 = z2[c]
                for (i in sections.indices) {
                    val f = sections[i]
                    if (f == null) {
                        s1[i] = 0.0
                        s2[i] = 0.0
                        continue
                    }
                    val y = f.b0 * x + s1[i]
                    s1[i] = f.b1 * x - f.a1 * y + s2[i]
                    s2[i] = f.b2 * x - f.a2 * y
                    x = y
                }
                frame[c] = x.toFloat()
            }
            limiter?.process(frame, current.limiterEnabled)
        }
        analyzer?.push(frame[0], if (channels > 1) frame[1] else frame[0], sampleRate)
        if (!current.bypass && channels == 2) {
            frame[0] *= min(1f, 1f - current.balance)
            frame[1] *= min(1f, 1f + current.balance)
        }
    }

    companion object {
        /** Bytes per sample, or 0 for encodings that aren't handled. */
        fun sampleSize(encoding: Int): Int = when (encoding) {
            C.ENCODING_PCM_8BIT -> 1
            C.ENCODING_PCM_16BIT -> 2
            C.ENCODING_PCM_24BIT -> 3
            C.ENCODING_PCM_32BIT, C.ENCODING_PCM_FLOAT -> 4
            else -> 0
        }

        /** Every 16 and 24-bit value has an exact float equivalent, so this conversion is lossless. */
        fun readSample(buffer: ByteBuffer, at: Int, encoding: Int): Float = when (encoding) {
            C.ENCODING_PCM_8BIT -> ((buffer.get(at).toInt() and 0xFF) - 128) / 128f
            C.ENCODING_PCM_16BIT -> buffer.getShort(at) / 32768f
            C.ENCODING_PCM_24BIT -> {
                val value = (buffer.get(at).toInt() and 0xFF) or
                    ((buffer.get(at + 1).toInt() and 0xFF) shl 8) or
                    (buffer.get(at + 2).toInt() shl 16)
                value / 8388608f
            }
            C.ENCODING_PCM_32BIT -> (buffer.getInt(at) / 2147483648.0).toFloat()
            else -> buffer.getFloat(at)
        }
    }
}
