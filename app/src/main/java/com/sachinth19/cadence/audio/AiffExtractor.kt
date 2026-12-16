package com.sachinth19.cadence.audio

import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MimeTypes
import androidx.media3.common.ParserException
import androidx.media3.common.util.ParsableByteArray
import androidx.media3.extractor.Extractor
import androidx.media3.extractor.ExtractorInput
import androidx.media3.extractor.ExtractorOutput
import androidx.media3.extractor.PositionHolder
import androidx.media3.extractor.SeekMap
import androidx.media3.extractor.SeekPoint
import androidx.media3.extractor.TrackOutput
import kotlin.math.min

/** Format of the sound in an AIFF file, from its COMM chunk. */
class AiffFormat(val channels: Int, val frames: Long, val bits: Int, val sampleRate: Int, val littleEndian: Boolean) {
    val sampleSize = (bits + 7) / 8
    val frameSize = sampleSize * channels
    val durationUs: Long get() = frames * 1_000_000 / sampleRate

    companion object {
        /** Null for compressed AIFF-C and unusual sample sizes. */
        fun parse(chunk: ByteArray): AiffFormat? {
            if (chunk.size < 18) return null
            fun u8(i: Int) = chunk[i].toInt() and 0xFF
            val channels = u8(0) shl 8 or u8(1)
            val frames = (u8(2).toLong() shl 24) or (u8(3).toLong() shl 16) or (u8(4).toLong() shl 8) or u8(5).toLong()
            val bits = u8(6) shl 8 or u8(7)
            // The sample rate is an 80-bit float: a 15-bit exponent and a 64-bit mantissa.
            val exponent = ((u8(8) and 0x7F) shl 8 or u8(9)) - 16383
            var mantissa = 0L
            for (i in 10..13) mantissa = mantissa shl 8 or u8(i).toLong()
            val rate = if (exponent in 0..31) (mantissa shr (31 - exponent)).toInt() else 0
            val type = if (chunk.size >= 22) String(chunk, 18, 4, Charsets.ISO_8859_1) else "NONE"
            if (channels !in 1..8 || rate <= 0 || bits !in listOf(16, 24, 32)) return null
            if (type !in listOf("NONE", "twos", "sowt")) return null
            return AiffFormat(channels, frames, bits, rate, type == "sowt")
        }
    }
}

/** Plays uncompressed AIFF, which neither Android nor ExoPlayer supports. */
class AiffExtractor : Extractor {
    private lateinit var output: ExtractorOutput
    private lateinit var track: TrackOutput
    private var format: AiffFormat? = null
    private var dataStart = -1L
    private var dataEnd = -1L
    private var framesRead = 0L
    private val data = ParsableByteArray(0)

    override fun sniff(input: ExtractorInput): Boolean {
        val header = ByteArray(12)
        if (!input.peekFully(header, 0, 12, true)) return false
        val type = String(header, 8, 4, Charsets.ISO_8859_1)
        return String(header, 0, 4, Charsets.ISO_8859_1) == "FORM" && (type == "AIFF" || type == "AIFC")
    }

    override fun init(output: ExtractorOutput) {
        this.output = output
        track = output.track(0, C.TRACK_TYPE_AUDIO)
        output.endTracks()
    }

    override fun read(input: ExtractorInput, seekPosition: PositionHolder): Int {
        if (dataStart < 0) readHeader(input)
        val format = format ?: throw ParserException.createForMalformedContainer("No COMM chunk", null)

        val left = dataEnd - input.position
        val frames = min(left / format.frameSize, FRAMES_PER_READ.toLong()).toInt()
        if (frames <= 0) return Extractor.RESULT_END_OF_INPUT
        val size = frames * format.frameSize
        data.reset(size)
        if (!input.readFully(data.data, 0, size, true)) return Extractor.RESULT_END_OF_INPUT
        if (!format.littleEndian) swapBytes(data.data, size, format.sampleSize)
        track.sampleData(data, size)
        track.sampleMetadata(framesRead * 1_000_000 / format.sampleRate, C.BUFFER_FLAG_KEY_FRAME, size, 0, null)
        framesRead += frames
        return Extractor.RESULT_CONTINUE
    }

    private fun readHeader(input: ExtractorInput) {
        input.skipFully(12)
        val header = ByteArray(8)
        while (true) {
            input.readFully(header, 0, 8)
            val id = String(header, 0, 4, Charsets.ISO_8859_1)
            val size = ParsableByteArray(header).apply { setPosition(4) }.readUnsignedInt()
            if (id == "COMM") {
                val chunk = ByteArray(size.toInt())
                input.readFully(chunk, 0, chunk.size)
                format = AiffFormat.parse(chunk)
                    ?: throw ParserException.createForUnsupportedContainerFeature("Unsupported AIFF encoding")
                if (size % 2 == 1L) input.skipFully(1)
            } else if (id == "SSND") {
                val offsets = ByteArray(8)
                input.readFully(offsets, 0, 8)
                val offset = ParsableByteArray(offsets).readUnsignedInt()
                dataStart = input.position + offset
                dataEnd = input.position + size - 8
                input.skipFully(offset.toInt())
                break
            } else {
                input.skipFully((size + size % 2).toInt())
            }
        }
        val format = format ?: throw ParserException.createForMalformedContainer("No COMM chunk", null)
        val encoding = when (format.sampleSize) {
            2 -> C.ENCODING_PCM_16BIT
            3 -> C.ENCODING_PCM_24BIT
            else -> C.ENCODING_PCM_32BIT
        }
        track.format(
            Format.Builder()
                .setSampleMimeType(MimeTypes.AUDIO_RAW)
                .setChannelCount(format.channels)
                .setSampleRate(format.sampleRate)
                .setPcmEncoding(encoding)
                .setMaxInputSize(FRAMES_PER_READ * format.frameSize)
                .build()
        )
        output.seekMap(Seeker(format, dataStart))
    }

    override fun seek(position: Long, timeUs: Long) {
        val format = format
        framesRead = if (format == null || dataStart < 0) 0 else (position - dataStart).coerceAtLeast(0) / format.frameSize
        if (position == 0L) {
            dataStart = -1
            framesRead = 0
        }
    }

    override fun release() = Unit

    private class Seeker(private val format: AiffFormat, private val start: Long) : SeekMap {
        override fun isSeekable() = true
        override fun getDurationUs() = format.durationUs
        override fun getSeekPoints(timeUs: Long): SeekMap.SeekPoints {
            val frame = (timeUs * format.sampleRate / 1_000_000).coerceIn(0, maxOf(format.frames - 1, 0))
            return SeekMap.SeekPoints(SeekPoint(frame * 1_000_000 / format.sampleRate, start + frame * format.frameSize))
        }
    }

    companion object {
        private const val FRAMES_PER_READ = 4096

        fun swapBytes(bytes: ByteArray, size: Int, sampleSize: Int) {
            var i = 0
            while (i + sampleSize <= size) {
                var a = i
                var b = i + sampleSize - 1
                while (a < b) {
                    val t = bytes[a]
                    bytes[a++] = bytes[b]
                    bytes[b--] = t
                }
                i += sampleSize
            }
        }
    }
}
