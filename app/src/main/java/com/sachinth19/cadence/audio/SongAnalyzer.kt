package com.sachinth19.cadence.audio

import android.content.Context
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import android.util.LruCache
import androidx.media3.common.C
import com.sachinth19.cadence.data.Track
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.nio.ByteOrder
import kotlin.coroutines.coroutineContext
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * The shape of a song for its wave, how loud it is, and where its sound begins and ends in seconds,
 * leaving out silence.
 */
class SongAnalysis(val wave: FloatArray, val lufs: Float?, val start: Float, val end: Float) {
    /** Volume that brings loud songs down to a common level. Quiet songs are left alone. */
    val evenGain: Float get() = if (lufs == null) 1f else 10f.pow((TARGET_LUFS - lufs) / 20).coerceIn(0.1f, 1f)

    companion object {
        const val POINTS = 160
        private const val TARGET_LUFS = -16f

        /** A plausible wave to show until the song has been analysed. */
        fun placeholder(id: String): FloatArray {
            val seed = abs(id.hashCode() % 1000) / 1000f * 6.28f
            return FloatArray(POINTS) { i ->
                0.35f + 0.3f * abs(sin(i * 0.13f + seed)) + 0.25f * abs(sin(i * 0.47f + seed * 2))
            }
        }
    }
}

/** Decodes audio files outside the player: one quick pass per song for its wave and loudness, and for ringtones. */
class SongAnalyzer(private val context: Context) {
    private val dir = File(context.filesDir, "waves").apply { mkdirs() }
    private val cache = LruCache<String, SongAnalysis>(60)
    private val lock = Mutex()

    fun cached(track: Track): SongAnalysis? = cache.get(track.id)

    /** Returns the saved result, or analyses the song. Null if Android can't decode it. */
    suspend fun analyse(track: Track): SongAnalysis? {
        cache.get(track.id)?.let { return it }
        return lock.withLock {
            cache.get(track.id) ?: withContext(Dispatchers.Default) {
                val file = File(dir, track.id)
                val result = read(file) ?: compute(track)?.also { write(file, it) }
                result?.also { cache.put(track.id, it) }
            }
        }
    }

    private suspend fun compute(track: Track): SongAnalysis? {
        if (track.duration <= 0) return null
        val sums = DoubleArray(SongAnalysis.POINTS)
        val counts = IntArray(SongAnalysis.POINTS)
        var loudness: Loudness? = null
        var position = 0L
        var first = -1.0
        var last = 0.0
        val decoded = decode(Uri.parse(track.uri), 0.0, track.duration + 1) { samples, frames, channels, rate ->
            val meter = loudness ?: Loudness(rate, channels).also { loudness = it }
            meter.add(samples, frames)
            for (i in 0 until frames) {
                for (c in 0 until channels) {
                    if (abs(samples[i * channels + c]) > SILENCE) {
                        last = (position + i).toDouble() / rate
                        if (first < 0) first = last
                    }
                }
                val point = ((position + i) / (track.duration * rate) * SongAnalysis.POINTS).toInt()
                if (point < SongAnalysis.POINTS) {
                    val s = samples[i * channels]
                    sums[point] += (s * s).toDouble()
                    counts[point]++
                }
            }
            position += frames
        }
        if (!decoded || position == 0L) return null
        val wave = FloatArray(SongAnalysis.POINTS) { if (counts[it] > 0) sqrt(sums[it] / counts[it]).toFloat() else 0f }
        val top = max(wave.max(), 1e-4f)
        for (i in wave.indices) wave[i] = (wave[i] / top).pow(0.8f)
        return SongAnalysis(wave, loudness?.result()?.toFloat(), max(first, 0.0).toFloat(), if (first < 0) track.duration.toFloat() else last.toFloat())
    }

    /**
     * Decodes from [start] to [end] seconds into interleaved float samples.
     * Returns false if the file can't be decoded.
     */
    suspend fun decode(
        uri: Uri,
        start: Double,
        end: Double,
        onSamples: (samples: FloatArray, frames: Int, channels: Int, sampleRate: Int) -> Unit,
    ): Boolean {
        val extractor = MediaExtractor()
        var codec: MediaCodec? = null
        try {
            extractor.setDataSource(context, uri, null)
            val index = (0 until extractor.trackCount).firstOrNull {
                extractor.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true
            } ?: return false
            extractor.selectTrack(index)
            val format = extractor.getTrackFormat(index)
            val decoder = MediaCodec.createDecoderByType(format.getString(MediaFormat.KEY_MIME)!!)
            codec = decoder
            decoder.configure(format, null, null, 0)
            decoder.start()
            if (start > 0) extractor.seekTo((start * 1e6).toLong(), MediaExtractor.SEEK_TO_PREVIOUS_SYNC)

            val info = MediaCodec.BufferInfo()
            var samples = FloatArray(0)
            var inputDone = false
            var rate = format.getInteger(MediaFormat.KEY_SAMPLE_RATE)
            var channels = format.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
            var encoding = C.ENCODING_PCM_16BIT
            while (true) {
                coroutineContext.ensureActive()
                if (!inputDone) {
                    val slot = decoder.dequeueInputBuffer(TIMEOUT_US)
                    if (slot >= 0) {
                        val buffer = decoder.getInputBuffer(slot)!!
                        val size = extractor.readSampleData(buffer, 0)
                        if (size < 0 || extractor.sampleTime > end * 1e6) {
                            decoder.queueInputBuffer(slot, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            inputDone = true
                        } else {
                            decoder.queueInputBuffer(slot, 0, size, extractor.sampleTime, 0)
                            extractor.advance()
                        }
                    }
                }
                val slot = decoder.dequeueOutputBuffer(info, TIMEOUT_US)
                if (slot == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    val output = decoder.outputFormat
                    rate = output.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                    channels = output.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                    if (output.containsKey(MediaFormat.KEY_PCM_ENCODING)) {
                        encoding = output.getInteger(MediaFormat.KEY_PCM_ENCODING)
                    }
                }
                if (slot < 0) continue
                val sampleSize = EffectsProcessor.sampleSize(encoding)
                if (sampleSize == 0) return false
                val buffer = decoder.getOutputBuffer(slot)!!.order(ByteOrder.nativeOrder())
                val frames = info.size / (sampleSize * channels)
                if (frames > 0) {
                    // The seek lands on an earlier frame, so drop what comes before the start.
                    val time = info.presentationTimeUs / 1e6
                    val skip = ((start - time) * rate).toInt().coerceIn(0, frames)
                    val keep = ((end - time) * rate).toInt().coerceIn(skip, frames) - skip
                    if (keep > 0) {
                        val count = keep * channels
                        if (samples.size < count) samples = FloatArray(count)
                        val from = info.offset + skip * channels * sampleSize
                        for (i in 0 until count) {
                            samples[i] = EffectsProcessor.readSample(buffer, from + i * sampleSize, encoding)
                        }
                        onSamples(samples, keep, channels, rate)
                    }
                }
                decoder.releaseOutputBuffer(slot, false)
                if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) return true
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            return false
        } finally {
            runCatching { codec?.stop() }
            runCatching { codec?.release() }
            extractor.release()
        }
    }

    private fun read(file: File): SongAnalysis? {
        if (!file.exists()) return null
        return runCatching {
            DataInputStream(file.inputStream().buffered()).use { input ->
                val lufs = input.readFloat()
                val wave = FloatArray(SongAnalysis.POINTS) { input.readFloat() }
                // Files from version 0.2.0 end here, so reading on fails and the song is analysed again.
                SongAnalysis(wave, lufs.takeIf { !it.isNaN() }, input.readFloat(), input.readFloat())
            }
        }.getOrNull()
    }

    private fun write(file: File, analysis: SongAnalysis) {
        runCatching {
            DataOutputStream(file.outputStream().buffered()).use { output ->
                output.writeFloat(analysis.lufs ?: Float.NaN)
                analysis.wave.forEach(output::writeFloat)
                output.writeFloat(analysis.start)
                output.writeFloat(analysis.end)
            }
        }
    }

    private companion object {
        const val TIMEOUT_US = 5000L

        /** About −50 dB. Anything quieter counts as silence. */
        const val SILENCE = 0.003f
    }
}
