package com.sachinth19.cadence.audio

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.AudioProcessor.AudioFormat
import androidx.media3.common.audio.BaseAudioProcessor
import java.nio.ByteBuffer
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt

/** What the processor should do; replaced as a whole whenever a setting changes. */
data class EffectSettings(
    val filters: List<FilterSpec?> = emptyList(),
    val preampDb: Float = 0f,
    val equalizerEnabled: Boolean = true,
    val limiterEnabled: Boolean = true,
    /** −1 (left) … 0 … +1 (right). */
    val balance: Float = 0f,
)

/** Equalizer → limiter → balance, with a feed to the [Analyzer]. Runs before ExoPlayer's speed stage. */
class EffectsProcessor(private val analyzer: Analyzer) : BaseAudioProcessor() {
    @Volatile
    var settings = EffectSettings()

    private var applied: EffectSettings? = null
    private var sections = arrayOfNulls<Biquad>(0)
    private var z1 = emptyArray<DoubleArray>()
    private var z2 = emptyArray<DoubleArray>()
    private var frame = FloatArray(0)
    private var limiter: Limiter? = null
    private var preamp = 1f

    override fun onConfigure(inputAudioFormat: AudioFormat): AudioFormat {
        if (inputAudioFormat.encoding != C.ENCODING_PCM_16BIT) {
            throw AudioProcessor.UnhandledAudioFormatException(inputAudioFormat)
        }
        return inputAudioFormat
    }

    override fun onFlush() {
        val channels = inputAudioFormat.channelCount
        if (channels <= 0) return
        applied = null
        z1 = emptyArray()
        z2 = emptyArray()
        frame = FloatArray(channels)
        limiter = Limiter(channels, inputAudioFormat.sampleRate)
        analyzer.flush()
    }

    override fun onReset() {
        limiter = null
        applied = null
    }

    private fun apply(new: EffectSettings) {
        val rate = inputAudioFormat.sampleRate.toDouble()
        val channels = inputAudioFormat.channelCount
        sections = Array(new.filters.size) { i ->
            if (new.equalizerEnabled) new.filters[i]?.let { Biquad.of(it, rate) } else null
        }
        if (z1.size != channels || z1.any { it.size != sections.size }) {
            z1 = Array(channels) { DoubleArray(sections.size) }
            z2 = Array(channels) { DoubleArray(sections.size) }
        }
        preamp = if (new.equalizerEnabled) 10f.pow(new.preampDb / 20) else 1f
        applied = new
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val size = inputBuffer.remaining()
        if (size == 0) return
        val current = settings
        if (current !== applied) apply(current)

        val channels = frame.size
        val rate = inputAudioFormat.sampleRate
        val limiter = limiter ?: Limiter(channels, rate).also { this.limiter = it }
        val leftGain = min(1f, 1f - current.balance)
        val rightGain = min(1f, 1f + current.balance)
        val output = replaceOutputBuffer(size)

        repeat(size / (2 * channels)) {
            for (c in 0 until channels) {
                var x = (inputBuffer.getShort() * preamp / 32768f).toDouble()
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
            limiter.process(frame, current.limiterEnabled)
            analyzer.push(frame[0], if (channels > 1) frame[1] else frame[0], rate)
            if (channels == 2) {
                frame[0] *= leftGain
                frame[1] *= rightGain
            }
            for (c in 0 until channels) {
                output.putShort((frame[c] * 32767f).coerceIn(-32768f, 32767f).roundToInt().toShort())
            }
        }
        inputBuffer.position(inputBuffer.limit())
        output.flip()
    }
}
