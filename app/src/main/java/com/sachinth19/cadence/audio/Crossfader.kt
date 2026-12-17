package com.sachinth19.cadence.audio

import android.os.SystemClock
import androidx.media3.exoplayer.ExoPlayer
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin

/**
 * Overlaps the end of one song with the start of the next. A second player takes over the last few
 * seconds of the song while the main player moves on, so the queue and notification stay correct.
 */
class Crossfader(private val main: ExoPlayer, createTail: () -> ExoPlayer) {
    private val tail by lazy(createTail)
    private var preparedId: String? = null
    private var tailStart = 0L
    private var fadeStarted = 0L
    private var fadeLength = 0L
    private var tailVolume = 1f

    val isFading: Boolean get() = fadeStarted > 0

    /** True when ticks need to come quickly. */
    val isActive: Boolean get() = isFading || preparedId != null

    /** How far the new song has faded in, 0…1. */
    var fadeIn = 1f
        private set

    /** Call often while playing. The next song starts at [nextStartMs]; [nextIndex] is null when none follows. */
    fun tick(lengthMs: Long, durationMs: Long, nextIndex: Int?, nextStartMs: Long) {
        if (isFading) {
            val t = (SystemClock.elapsedRealtime() - fadeStarted).toDouble() / fadeLength
            if (t >= 1) {
                stop()
            } else {
                fadeIn = sin(t * PI / 2).toFloat()
                tail.volume = tailVolume * cos(t * PI / 2).toFloat()
            }
            return
        }
        val item = main.currentMediaItem
        val position = main.currentPosition
        val start = durationMs - lengthMs
        if (item == null || nextIndex == null || lengthMs <= 0 || durationMs < lengthMs * 3 ||
            position < start - PREPARE_MS || position > durationMs - MINIMUM_MS
        ) {
            if (preparedId != null) stop()
            return
        }
        if (preparedId != item.mediaId) {
            preparedId = item.mediaId
            tailStart = max(start, position + PREPARE_MS / 2)
            tail.volume = 0f
            tail.playWhenReady = false
            tail.setMediaItem(item, tailStart)
            tail.prepare()
        } else if (position >= tailStart - LEAD_MS && !tail.playWhenReady) {
            tail.play()
        } else if (position >= tailStart && tail.isPlaying) {
            tailVolume = main.volume
            tail.volume = tailVolume
            fadeLength = max(durationMs - tailStart, MINIMUM_MS)
            fadeStarted = SystemClock.elapsedRealtime()
            fadeIn = 0f
            main.volume = 0f
            main.seekTo(nextIndex, nextStartMs)
        }
    }

    /** Ends a fade at once: the song was paused, skipped or moved. */
    fun stop() {
        if (preparedId == null && !isFading) return
        preparedId = null
        fadeStarted = 0
        fadeIn = 1f
        tail.stop()
        tail.clearMediaItems()
    }

    private companion object {
        const val PREPARE_MS = 3000L
        const val LEAD_MS = 80L
        const val MINIMUM_MS = 1000L
    }
}
