package com.sachinth19.cadence.extras

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.provider.Settings
import com.sachinth19.cadence.audio.SongAnalyzer
import com.sachinth19.cadence.data.Track
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.min
import kotlin.math.roundToInt

/** Cuts part of a song into a ringtone file. */
class RingtoneMaker(private val context: Context, private val songs: SongAnalyzer) {

    /** Saving to the Ringtones folder without extra permissions needs Android 10. */
    val isSupported: Boolean get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q

    /** Returns the new ringtone, or null if the song can't be decoded or saved. */
    suspend fun save(track: Track, start: Double, end: Double): Uri? {
        if (!isSupported) return null
        return withContext(Dispatchers.Default) {
            val pcm = ByteArrayOutputStream()
            var channels = 0
            var rate = 0
            var written = 0L
            val total = end - start
            val decoded = songs.decode(Uri.parse(track.uri), start, end) { samples, frames, c, r ->
                channels = c
                rate = r
                val bytes = ByteBuffer.allocate(frames * c * 2).order(ByteOrder.LITTLE_ENDIAN)
                for (i in 0 until frames) {
                    val time = (written + i).toDouble() / r
                    val fade = min(time / FADE, (total - time) / FADE).coerceIn(0.0, 1.0)
                    for (k in 0 until c) {
                        bytes.putShort((samples[i * c + k].coerceIn(-1f, 1f) * fade * 32767).roundToInt().toShort())
                    }
                }
                pcm.write(bytes.array(), 0, bytes.capacity())
                written += frames
            }
            if (!decoded || written == 0L) null else store(track.title, wave(pcm.toByteArray(), channels, rate))
        }
    }

    private suspend fun store(title: String, data: ByteArray): Uri? = withContext(Dispatchers.IO) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return@withContext null
        val resolver = context.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, "${title.replace(Regex("[\\\\/:*?\"<>|]"), " ").trim()} (Ringtone).wav")
            put(MediaStore.MediaColumns.TITLE, "$title (Ringtone)")
            put(MediaStore.MediaColumns.MIME_TYPE, "audio/x-wav")
            put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_RINGTONES)
            put(MediaStore.Audio.AudioColumns.IS_RINGTONE, true)
            put(MediaStore.Audio.AudioColumns.IS_MUSIC, false)
        }
        runCatching {
            val uri = requireNotNull(
                resolver.insert(MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY), values)
            )
            requireNotNull(resolver.openOutputStream(uri)).use { it.write(data) }
            uri
        }.getOrNull()
    }

    val canSetDefault: Boolean get() = Settings.System.canWrite(context)

    /** Android's page for letting Cadence change the ringtone. */
    fun permissionIntent() = Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, Uri.parse("package:${context.packageName}"))

    fun setDefault(uri: Uri): Boolean = runCatching {
        RingtoneManager.setActualDefaultRingtoneUri(context, RingtoneManager.TYPE_RINGTONE, uri)
    }.isSuccess

    companion object {
        private const val FADE = 0.4

        /** 16-bit samples with a WAV header. */
        fun wave(pcm: ByteArray, channels: Int, rate: Int): ByteArray {
            val buffer = ByteBuffer.allocate(44 + pcm.size).order(ByteOrder.LITTLE_ENDIAN)
            buffer.put("RIFF".toByteArray()).putInt(36 + pcm.size).put("WAVEfmt ".toByteArray())
            buffer.putInt(16).putShort(1).putShort(channels.toShort()).putInt(rate).putInt(rate * channels * 2)
            buffer.putShort((channels * 2).toShort()).putShort(16)
            buffer.put("data".toByteArray()).putInt(pcm.size).put(pcm)
            return buffer.array()
        }
    }
}
