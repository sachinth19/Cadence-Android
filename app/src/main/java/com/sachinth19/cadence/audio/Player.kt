package com.sachinth19.cadence.audio

import android.content.Context
import android.content.SharedPreferences
import android.net.Uri
import android.os.SystemClock
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Tracks
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.exoplayer.audio.DefaultAudioTrackBufferSizeProvider
import com.sachinth19.cadence.data.Artwork
import com.sachinth19.cadence.data.RepeatMode
import com.sachinth19.cadence.data.Track
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min
import androidx.media3.common.Player as Media3Player

/** A song in the queue. [uid] tells repeated songs apart. */
data class QueueItem(val uid: Long, val track: Track)

/** Playback engine, queue, shuffle/repeat, sleep timer and A-B repeat. Use from the main thread. */
class Player(
    context: Context,
    private val prefs: SharedPreferences,
    private val artwork: Artwork,
    private val scope: CoroutineScope,
    private val onTrackPlayed: (String) -> Unit,
) {
    var queue by mutableStateOf(emptyList<QueueItem>())
        private set
    var currentIndex by mutableIntStateOf(-1)
        private set
    var isPlaying by mutableStateOf(false)
        private set
    var shuffle by mutableStateOf(prefs.getBoolean("shuffle", false))
        private set
    var repeatMode by mutableStateOf(
        RepeatMode.entries.firstOrNull { it.name == prefs.getString("repeat", null) } ?: RepeatMode.Off
    )
        private set

    /** Seconds into the current song. */
    var currentTime by mutableDoubleStateOf(0.0)
        private set

    /** e.g. "FLAC 44.1KHZ 16BIT STEREO", shown on the LCD. */
    var formatInfo by mutableStateOf("")
        private set

    /** Playback speed, 0.5…2.0. Pitch is preserved. */
    var rate by mutableFloatStateOf(prefs.getFloat("rate", 1f))
        private set

    /** −1 (left) … 0 … +1 (right). */
    var balance by mutableFloatStateOf(prefs.getFloat("balance", 0f))
        private set
    var limiterEnabled by mutableStateOf(prefs.getBoolean("limiter", true))
        private set

    var sleepAtEndOfTrack by mutableStateOf(false)
        private set

    /** Elapsed-realtime deadline, or 0 when no timer is set. */
    private var sleepDeadline by mutableLongStateOf(0L)
    var sleepMinutesLeft by mutableIntStateOf(0)
        private set

    /** A-B repeat points (seconds) for the current song. */
    var loopStart by mutableStateOf<Double?>(null)
        private set
    var loopEnd by mutableStateOf<Double?>(null)
        private set

    val analyzer = Analyzer()
    private val effects = EffectsProcessor(analyzer)
    val exo: ExoPlayer = buildExoPlayer(context)

    val current: Track? by derivedStateOf { queue.getOrNull(currentIndex)?.track }
    val upNext: List<QueueItem> by derivedStateOf {
        if (currentIndex < 0) emptyList() else queue.drop(currentIndex + 1)
    }
    val duration: Double get() = current?.duration ?: 0.0
    val progress: Float get() = if (duration > 0) (currentTime / duration).toFloat().coerceIn(0f, 1f) else 0f
    val sleepTimerActive: Boolean get() = sleepDeadline > 0 || sleepAtEndOfTrack

    /** The list playback was started from, in its original order (used when shuffle is turned off). */
    private var sourceOrder = emptyList<Track>()
    private var nextUid = 0L
    private var countedCurrent = false

    init {
        exo.addListener(Listener())
        exo.setPlaybackSpeed(rate)
        applyRepeatMode()
        updateEffects()
        scope.launch {
            while (true) {
                heartbeat()
                delay(if (loopEnd != null && isPlaying) 30L else 250L)
            }
        }
    }

    private fun buildExoPlayer(context: Context): ExoPlayer {
        val renderers = object : DefaultRenderersFactory(context) {
            override fun buildAudioSink(
                context: Context,
                enableFloatOutput: Boolean,
                enableAudioTrackPlaybackParams: Boolean,
            ): AudioSink = DefaultAudioSink.Builder(context)
                .setAudioProcessors(arrayOf<AudioProcessor>(effects))
                // A short buffer keeps equalizer changes close to what you hear.
                .setAudioTrackBufferSizeProvider(
                    DefaultAudioTrackBufferSizeProvider.Builder()
                        .setMinPcmBufferDurationUs(150_000)
                        .setMaxPcmBufferDurationUs(300_000)
                        .build()
                )
                .build()
        }
        val attributes = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
            .build()
        return ExoPlayer.Builder(context, renderers)
            .setAudioAttributes(attributes, true)
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_LOCAL)
            .setSeekBackIncrementMs(SKIP_MS)
            .setSeekForwardIncrementMs(SKIP_MS)
            .build()
    }

    // Starting playback

    fun play(tracks: List<Track>, start: Track? = null) {
        if (tracks.isEmpty()) return
        sourceOrder = tracks
        val index = tracks.indexOfFirst { it.id == start?.id }
        if (shuffle) {
            val first = if (index >= 0) index else tracks.indices.random()
            val rest = tracks.filterIndexed { i, _ -> i != first }.shuffled()
            load(listOf(tracks[first]) + rest, 0)
        } else {
            load(tracks, max(index, 0))
        }
    }

    fun playShuffled(tracks: List<Track>) {
        changeShuffle(true)
        play(tracks)
    }

    fun playInOrder(tracks: List<Track>) {
        changeShuffle(false)
        play(tracks)
    }

    private fun load(tracks: List<Track>, index: Int) {
        queue = tracks.map(::queued)
        currentIndex = index
        startedSong()
        exo.setMediaItems(queue.map(::mediaItem), index, 0)
        exo.prepare()
        exo.play()
    }

    private fun queued(track: Track) = QueueItem(nextUid++, track)

    private fun mediaItem(item: QueueItem): MediaItem {
        val track = item.track
        val metadata = MediaMetadata.Builder()
            .setTitle(track.title)
            .setArtist(track.artist)
            .setAlbumTitle(track.album)
            .setArtworkUri(track.artworkKey?.let { Uri.fromFile(artwork.file(it)) })
            .build()
        return MediaItem.Builder()
            .setMediaId(item.uid.toString())
            .setUri(track.uri)
            .setMediaMetadata(metadata)
            .build()
    }

    private fun startedSong() {
        currentTime = 0.0
        countedCurrent = false
        clearAbRepeat()
    }

    // Transport

    fun resume() {
        if (current == null) return
        if (exo.playbackState == Media3Player.STATE_IDLE) exo.prepare()
        exo.play()
    }

    fun pause() = exo.pause()

    fun togglePlayPause() {
        if (isPlaying) pause() else resume()
    }

    fun next() {
        when {
            currentIndex < 0 -> Unit
            currentIndex < queue.lastIndex -> exo.seekTo(currentIndex + 1, 0)
            repeatMode == RepeatMode.All -> exo.seekTo(0, 0)
            else -> stop()
        }
    }

    fun previous() {
        if (currentIndex < 0) return
        if (exo.currentPosition > 3000 || currentIndex == 0) seek(0.0) else exo.seekTo(currentIndex - 1, 0)
    }

    /** The STOP key: pause and rewind to the start of the song. */
    fun stopAndRewind() {
        if (current == null) return
        pause()
        seek(0.0)
    }

    fun stop() {
        exo.stop()
        exo.clearMediaItems()
        queue = emptyList()
        currentIndex = -1
        formatInfo = ""
        startedSong()
    }

    fun seek(seconds: Double) {
        if (current == null) return
        val target = seconds.coerceIn(0.0, max(duration, 0.0))
        exo.seekTo((target * 1000).toLong())
        currentTime = target
    }

    /** Jumps forward or back by [seconds] within the current song. */
    fun skip(seconds: Double) = seek(min(exo.currentPosition / 1000.0 + seconds, duration - 0.5))

    // Sleep timer

    /** Pauses after [minutes], or cancels the timer with null. */
    fun setSleepTimer(minutes: Int?) {
        changeSleepAtEnd(false)
        sleepDeadline = if (minutes == null) 0L else SystemClock.elapsedRealtime() + minutes * 60_000L
        sleepMinutesLeft = minutes ?: 0
    }

    fun setSleepAtEnd() {
        sleepDeadline = 0
        sleepMinutesLeft = 0
        changeSleepAtEnd(true)
    }

    private fun changeSleepAtEnd(on: Boolean) {
        sleepAtEndOfTrack = on
        exo.pauseAtEndOfMediaItems = on
    }

    // A-B repeat

    /** First call marks A, second marks B (and starts looping), third clears. */
    fun cycleAbRepeat() {
        if (current == null) return
        val now = exo.currentPosition / 1000.0
        val start = loopStart
        if (start == null) {
            loopStart = now
        } else if (loopEnd == null) {
            if (now <= start + 0.5) return
            loopEnd = now
            seek(start)
        } else {
            clearAbRepeat()
        }
    }

    private fun clearAbRepeat() {
        loopStart = null
        loopEnd = null
    }

    // Settings

    fun changeRate(value: Float) {
        rate = value.coerceIn(0.5f, 2f)
        exo.setPlaybackSpeed(rate)
        analyzer.setClock(isPlaying, rate)
        prefs.edit().putFloat("rate", rate).apply()
    }

    fun changeBalance(value: Float) {
        balance = if (abs(value) < 0.03f) 0f else value.coerceIn(-1f, 1f)
        updateEffects()
        prefs.edit().putFloat("balance", balance).apply()
    }

    fun changeLimiter(on: Boolean) {
        limiterEnabled = on
        updateEffects()
        prefs.edit().putBoolean("limiter", on).apply()
    }

    fun applyEqualizer(equalizer: Equalizer) {
        effects.settings = effects.settings.copy(
            filters = equalizer.filters(),
            preampDb = equalizer.preamp,
            equalizerEnabled = equalizer.isEnabled,
        )
    }

    private fun updateEffects() {
        effects.settings = effects.settings.copy(limiterEnabled = limiterEnabled, balance = balance)
    }

    fun toggleShuffle() = changeShuffle(!shuffle)

    private fun changeShuffle(on: Boolean) {
        if (on == shuffle) return
        shuffle = on
        prefs.edit().putBoolean("shuffle", on).apply()

        val track = current ?: return
        if (on) {
            replaceUpNext(upNext.shuffled())
        } else {
            val position = sourceOrder.indexOfFirst { it.id == track.id }
            if (position >= 0) replaceUpNext(sourceOrder.drop(position + 1).map(::queued))
        }
    }

    fun cycleRepeat() {
        repeatMode = repeatMode.next
        applyRepeatMode()
        prefs.edit().putString("repeat", repeatMode.name).apply()
    }

    private fun applyRepeatMode() {
        exo.repeatMode = when (repeatMode) {
            RepeatMode.Off -> Media3Player.REPEAT_MODE_OFF
            RepeatMode.All -> Media3Player.REPEAT_MODE_ALL
            RepeatMode.One -> Media3Player.REPEAT_MODE_ONE
        }
    }

    // Queue editing

    fun playNext(tracks: List<Track>) = insert(currentIndex + 1, tracks)

    fun addToQueue(tracks: List<Track>) = insert(queue.size, tracks)

    private fun insert(index: Int, tracks: List<Track>) {
        if (currentIndex < 0) {
            play(tracks)
            return
        }
        val items = tracks.map(::queued)
        queue = queue.take(index) + items + queue.drop(index)
        exo.addMediaItems(index, items.map(::mediaItem))
    }

    private fun replaceUpNext(items: List<QueueItem>) {
        val first = currentIndex + 1
        val oldSize = queue.size
        queue = queue.take(first) + items
        if (first < oldSize) exo.removeMediaItems(first, oldSize)
        if (items.isNotEmpty()) exo.addMediaItems(items.map(::mediaItem))
    }

    fun jumpTo(uid: Long) {
        val index = queue.indexOfFirst { it.uid == uid }
        if (index < 0) return
        exo.seekTo(index, 0)
        resume()
    }

    fun removeFromUpNext(uid: Long) {
        val index = queue.indexOfFirst { it.uid == uid }
        if (index <= currentIndex) return
        queue = queue.filterIndexed { i, _ -> i != index }
        exo.removeMediaItem(index)
    }

    /** Moves an Up Next song by one place; positive [direction] is down. */
    fun moveInUpNext(uid: Long, direction: Int): Boolean {
        val from = queue.indexOfFirst { it.uid == uid }
        val to = from + direction
        if (from <= currentIndex || to <= currentIndex || to > queue.lastIndex) return false
        queue = queue.toMutableList().apply { add(to, removeAt(from)) }
        exo.moveMediaItem(from, to)
        return true
    }

    fun clearUpNext() = replaceUpNext(emptyList())

    // Engine events

    private fun heartbeat() {
        if (sleepDeadline > 0) {
            val left = sleepDeadline - SystemClock.elapsedRealtime()
            if (left <= 0) {
                setSleepTimer(null)
                pause()
            } else {
                sleepMinutesLeft = ceil(left / 60_000.0).toInt()
            }
        }
        if (!isPlaying) return

        val position = exo.currentPosition / 1000.0
        currentTime = if (duration > 0) min(position, duration) else position

        val a = loopStart
        val b = loopEnd
        if (a != null && b != null && position >= b) {
            seek(a)
            return
        }
        val track = current ?: return
        if (!countedCurrent && track.duration > 0 && position >= min(track.duration * 0.5, 240.0)) {
            countedCurrent = true
            onTrackPlayed(track.id)
        }
    }

    private inner class Listener : Media3Player.Listener {
        override fun onIsPlayingChanged(playing: Boolean) {
            isPlaying = playing
            analyzer.setClock(playing, rate)
        }

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            val uid = mediaItem?.mediaId?.toLongOrNull() ?: return
            // Editing the queue around the current song isn't a new song.
            if (reason == Media3Player.MEDIA_ITEM_TRANSITION_REASON_PLAYLIST_CHANGED) return
            val index = queue.indexOfFirst { it.uid == uid }
            if (index < 0) return
            val wrapped = index == 0 && currentIndex == queue.lastIndex && queue.size > 2
            currentIndex = index
            startedSong()
            // A shuffled queue gets a new order each time it starts over.
            if (wrapped && shuffle && repeatMode == RepeatMode.All) replaceUpNext(upNext.shuffled())
        }

        override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
            if (reason != Media3Player.PLAY_WHEN_READY_CHANGE_REASON_END_OF_MEDIA_ITEM) return
            changeSleepAtEnd(false)
            if (currentIndex < queue.lastIndex) exo.seekTo(currentIndex + 1, 0) else seek(0.0)
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            if (playbackState == Media3Player.STATE_ENDED && queue.isNotEmpty()) stop()
        }

        override fun onTracksChanged(tracks: Tracks) {
            val group = tracks.groups.firstOrNull { it.type == C.TRACK_TYPE_AUDIO && it.isSelected } ?: return
            formatInfo = describe(group.getTrackFormat(0))
        }

        /** Skips files that were moved, deleted or can't be decoded. */
        override fun onPlayerError(error: PlaybackException) {
            if (currentIndex in 0 until queue.lastIndex) {
                exo.seekTo(currentIndex + 1, 0)
                exo.prepare()
            } else {
                stop()
            }
        }
    }

    private fun describe(format: Format): String {
        val parts = mutableListOf<String>()
        current?.format?.let(parts::add)
        if (format.sampleRate > 0) {
            val khz = format.sampleRate / 1000.0
            parts += if (khz % 1.0 == 0.0) "${khz.toInt()}KHZ" else String.format(Locale.US, "%.1fKHZ", khz)
        }
        when (format.pcmEncoding) {
            C.ENCODING_PCM_16BIT -> parts += "16BIT"
            C.ENCODING_PCM_24BIT -> parts += "24BIT"
            C.ENCODING_PCM_32BIT, C.ENCODING_PCM_FLOAT -> parts += "32BIT"
        }
        when (val channels = format.channelCount) {
            1 -> parts += "MONO"
            2 -> parts += "STEREO"
            else -> if (channels > 0) parts += "${channels}CH"
        }
        return parts.joinToString(" ")
    }

    private companion object {
        const val SKIP_MS = 10_000L
    }
}
