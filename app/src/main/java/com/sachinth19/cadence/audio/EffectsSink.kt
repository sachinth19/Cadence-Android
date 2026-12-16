package com.sachinth19.cadence.audio

import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MimeTypes
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.ForwardingAudioSink
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Runs the effects on 32-bit float audio before it reaches the output. ExoPlayer skips its own
 * processors for float audio, and its 16-bit path would cut hi-res files down.
 */
class EffectsSink(sink: AudioSink, private val effects: EffectsProcessor) : ForwardingAudioSink(sink) {
    private var encoding = C.ENCODING_INVALID
    private var scratch = allocate(0)

    /** Processed audio the output hasn't taken yet. It must be offered again until it has. */
    private var pending: ByteBuffer? = null

    override fun configure(inputFormat: Format, specifiedBufferSize: Int, outputChannels: IntArray?) {
        val isPcm = inputFormat.sampleMimeType == MimeTypes.AUDIO_RAW &&
            EffectsProcessor.sampleSize(inputFormat.pcmEncoding) > 0
        if (!isPcm) {
            encoding = C.ENCODING_INVALID
            super.configure(inputFormat, specifiedBufferSize, outputChannels)
            return
        }
        encoding = inputFormat.pcmEncoding
        effects.configure(
            inputFormat.sampleRate, inputFormat.channelCount, inputFormat.encoderDelay, inputFormat.encoderPadding,
        )
        val output = inputFormat.buildUpon()
            .setPcmEncoding(C.ENCODING_PCM_FLOAT)
            .setEncoderDelay(0)
            .setEncoderPadding(0)
            .build()
        super.configure(output, specifiedBufferSize, outputChannels)
    }

    override fun handleBuffer(buffer: ByteBuffer, presentationTimeUs: Long, encodedAccessUnitCount: Int): Boolean {
        if (encoding == C.ENCODING_INVALID) {
            return super.handleBuffer(buffer, presentationTimeUs, encodedAccessUnitCount)
        }
        val processed = pending ?: process(buffer).also { pending = it }
        if (processed.hasRemaining() &&
            !super.handleBuffer(processed, presentationTimeUs, encodedAccessUnitCount)
        ) {
            return false
        }
        pending = null
        buffer.position(buffer.limit())
        return true
    }

    private fun process(input: ByteBuffer): ByteBuffer {
        val needed = input.remaining() / EffectsProcessor.sampleSize(encoding) * 4
        if (scratch.capacity() < needed) scratch = allocate(needed)
        scratch.clear()
        effects.process(input, encoding, scratch)
        scratch.flip()
        return scratch
    }

    override fun flush() {
        pending = null
        effects.flush()
        super.flush()
    }

    override fun reset() {
        pending = null
        super.reset()
    }

    private companion object {
        fun allocate(size: Int): ByteBuffer = ByteBuffer.allocateDirect(size).order(ByteOrder.nativeOrder())
    }
}
