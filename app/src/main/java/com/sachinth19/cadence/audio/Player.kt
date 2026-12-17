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
import androidx.media3.common.Metadata
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Tracks
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.exoplayer.audio.DefaultAudioTrackBufferSizeProvider
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.extractor.DefaultExtractorsFactory
import androidx.media3.extractor.Extractor
import androidx.media3.extractor.ExtractorsFactory
import androidx.media3.extractor.metadata.icy.IcyInfo
import androidx.media3.session.MediaSession
import com.sachinth19.cadence.data.Artwork
import com.sachinth19.cadence.data.RadioBrowser
import com.sachinth19.cadence.data.RepeatMode
import com.sachinth19.cadence.data.Track
import com.sachinth19.cadence.data.isHls
import com.sachinth19.cadence.data.isLive
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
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

/** The sound in a file. Values are 0 where the format doesn't say. */
data class StreamInfo(val sampleRate: Int, val bits: Int, val channels: Int, val bitrate: Int)

/** How much of the original recording a file keeps. */
enum class Quality(val title: String) { HiRes("Hi-Res"), Lossless("Lossless") }

/** Playback engine, queue, shuffle/repeat, sleep timer and A-B repeat. Use from the main thread. */
class Player(
    context: Context,
    private val prefs: SharedPreferences,
    private val artwork: Artwork,
    private val scope: CoroutineScope,
    private val songs: SongAnalyzer,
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

    /** What the file holds, for the sound details. */
    var stream by mutableStateOf<StreamInfo?>(null)
        private set

    /** Null for compressed formats such as MP3. */
    var quality by mutableStateOf<Quality?>(null)
        private set

    /** What a live station says it is playing, e.g. "Artist - Title". */
    private var onAir by mutableStateOf<String?>(null)
    private var isConnecting by mutableStateOf(false)
    private var isSilent by mutableStateOf(false)
    private var reconnects by mutableIntStateOf(0)

    /** Wave and loudness of the current song, once it has been analysed. */
    var analysis by mutableStateOf<SongAnalysis?>(null)
        private set

    /** Playback speed, 0.5…2.0. Pitch is preserved. */
    var rate by mutableFloatStateOf(prefs.getFloat("rate", 1f))
        private set

    /** −1 (left) … 0 … +1 (right). */
    var balance by mutableFloatStateOf(prefs.getFloat("balance", 0f))
        private set
    var limiterEnabled by mutableStateOf(prefs.getBoolean("limiter", true))
        private set

    /** Plays the samples as they are: no equalizer, limiter, balance, even volume or speed change. */
    var bitPerfect by mutableStateOf(prefs.getBoolean("bitPerfect", false))
        private set

    /** Plays every song at about the same loudness. */
    var evenVolume by mutableStateOf(prefs.getBoolean("evenVolume", false))
        private set

    /** Seconds that songs overlap; 0 is off. */
    var crossfade by mutableIntStateOf(prefs.getInt("crossfade", 0))
        private set

    /** Leaves out silence at the beginning and end of songs. */
    var skipSilence by mutableStateOf(prefs.getBoolean("skipSilence", false))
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
    private val tailEffects = EffectsProcessor(null)
    private val session = context.getSharedPreferences("session", Context.MODE_PRIVATE)
    val exo: ExoPlayer = buildExoPlayer(context, effects, handleFocus = true)
    private val crossfader = Crossfader(exo) { buildExoPlayer(context, tailEffects, handleFocus = false) }

    val current: Track? by derivedStateOf { queue.getOrNull(currentIndex)?.track }
    val upNext: List<QueueItem> by derivedStateOf {
        if (currentIndex < 0) emptyList() else queue.drop(currentIndex + 1)
    }
    val isLive: Boolean get() = current?.isLive == true

    /** What is on at a live station, or how the connection is doing. Null for songs. */
    val liveLine: String?
        get() = when {
            !isLive -> null
            isSilent -> "This station isn't answering"
            isConnecting || reconnects > 0 -> "Connecting…"
            else -> onAir ?: "On air"
        }
    val duration: Double get() = current?.duration ?: 0.0
    val progress: Float get() = if (duration > 0) (currentTime / duration).toFloat().coerceIn(0f, 1f) else 0f
    val sleepTimerActive: Boolean get() = sleepDeadline > 0 || sleepAtEndOfTrack

    /** The list playback was started from, in its original order (used when shuffle is turned off). */
    private var sourceOrder = emptyList<Track>()
    private var nextUid = 0L
    private var countedCurrent = false
    private var analysisJob: Job? = null
    private var savedPosition = 0.0
    private var lastBeat = 0L

    init {
        exo.addListener(Listener())
        applySpeed()
        applyRepeatMode()
        updateEffects()
        scope.launch {
            while (true) {
                heartbeat()
                delay(if (isPlaying && (loopEnd != null || crossfader.isActive)) 30L else 250L)
            }
        }
    }

    private fun buildExoPlayer(context: Context, effects: EffectsProcessor, handleFocus: Boolean): ExoPlayer {
        val renderers = object : DefaultRenderersFactory(context) {
            override fun buildAudioSink(
                context: Context,
                enableFloatOutput: Boolean,
                enableAudioTrackPlaybackParams: Boolean,
            ): AudioSink {
                val output = DefaultAudioSink.Builder(context)
                    .setEnableFloatOutput(true)
                    .setEnableAudioTrackPlaybackParams(true)
                    // A short buffer keeps equalizer changes close to what you hear.
                    .setAudioTrackBufferSizeProvider(
                        DefaultAudioTrackBufferSizeProvider.Builder()
                            .setMinPcmBufferDurationUs(150_000)
                            .setMaxPcmBufferDurationUs(300_000)
                            .build()
                    )
                    .build()
                return EffectsSink(output, effects)
            }
        }
        val extractors = ExtractorsFactory {
            arrayOf<Extractor>(AiffExtractor()) + DefaultExtractorsFactory().createExtractors()
        }
        val attributes = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
            .build()
        // Radio stations often move between http and https.
        val http = DefaultHttpDataSource.Factory().setAllowCrossProtocolRedirects(true).setUserAgent(RadioBrowser.AGENT)
        return ExoPlayer.Builder(context, renderers)
            .setMediaSourceFactory(DefaultMediaSourceFactory(DefaultDataSource.Factory(context, http), extractors))
            .setAudioAttributes(attributes, handleFocus)
            .setHandleAudioBecomingNoisy(handleFocus)
            .setWakeMode(C.WAKE_MODE_LOCAL)
            .setSeekBackIncrementMs(SKIP_MS)
            .setSeekForwardIncrementMs(SKIP_MS)
            .build()
    }

    // Starting playback

    fun play(tracks: List<Track>, start: Track? = null) {
        val index = fillQueue(tracks, start)
        if (index < 0) return
        exo.setMediaItems(queue.map(::mediaItem), index, 0)
        exo.prepare()
        exo.play()
    }

    /** Fills the queue for a media session, which then hands the returned items to [exo] itself. */
    fun queueForSession(tracks: List<Track>, start: Track?): MediaSession.MediaItemsWithStartPosition {
        val index = fillQueue(tracks, start)
        return MediaSession.MediaItemsWithStartPosition(queue.map(::mediaItem), max(index, 0), 0)
    }

    /** The current queue and position, for resuming playback from the notification or a headset. */
    fun sessionItems() = MediaSession.MediaItemsWithStartPosition(
        queue.map(::mediaItem), max(currentIndex, 0), (currentTime * 1000).toLong(),
    )

    /** Returns the index to start from, or −1 if there is nothing to play. */
    private fun fillQueue(tracks: List<Track>, start: Track?): Int {
        if (tracks.isEmpty()) return -1
        crossfader.stop()
        sourceOrder = tracks
        val selected = tracks.indexOfFirst { it.id == start?.id }
        if (shuffle && !tracks.first().isLive) {
            val first = if (selected >= 0) selected else tracks.indices.random()
            val rest = tracks.filterIndexed { i, _ -> i != first }.shuffled()
            queue = (listOf(tracks[first]) + rest).map(::queued)
            currentIndex = 0
        } else {
            queue = tracks.map(::queued)
            currentIndex = max(selected, 0)
        }
        startedSong()
        saveQueue()
        return currentIndex
    }

    fun playShuffled(tracks: List<Track>) {
        changeShuffle(true)
        play(tracks)
    }

    fun playInOrder(tracks: List<Track>) {
        changeShuffle(false)
        play(tracks)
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
            .setMimeType(if (track.isHls) MimeTypes.APPLICATION_M3U8 else null)
            .setMediaMetadata(metadata)
            .build()
    }

    /** The exact position, for animations that need it more often than [currentTime] changes. */
    fun position(): Double = if (current == null) 0.0 else exo.currentPosition / 1000.0

    private fun startedSong() {
        currentTime = 0.0
        countedCurrent = false
        onAir = null
        isSilent = false
        reconnects = 0
        applySpeed()
        applyRepeatMode()
        exo.setWakeMode(if (isLive) C.WAKE_MODE_NETWORK else C.WAKE_MODE_LOCAL)
        clearAbRepeat()
        analyseCurrent()
        savePosition()
    }

    private fun analyseCurrent() {
        analysisJob?.cancel()
        analysis = null
        applyVolume()
        val track = current ?: return
        analysisJob = scope.launch {
            val result = songs.analyse(track)
            if (current?.id != track.id) return@launch
            analysis = result
            applyVolume()
            // Have the next song ready, so its volume is right from the first note.
            upNext.firstOrNull()?.let { songs.analyse(it.track) }
        }
    }

    private fun applyVolume() {
        val even = if (evenVolume && !bitPerfect) {
            (analysis ?: current?.let(songs::cached))?.evenGain ?: 1f
        } else {
            1f
        }
        exo.volume = even * crossfader.fadeIn
    }

    // Remembering the queue

    private fun saveQueue() {
        session.edit()
            .putString("queue", queue.joinToString(",") { it.track.id })
            .putString("source", sourceOrder.joinToString(",") { it.id })
            .apply()
    }

    fun savePosition() {
        savedPosition = currentTime
        prefs.edit().putInt("session.index", currentIndex).putFloat("session.position", currentTime.toFloat()).apply()
    }

    /** Brings back the queue and position from the last time, paused. */
    fun restore(tracks: List<Track>) {
        if (queue.isNotEmpty()) return
        val byId = tracks.associateBy { it.id }
        fun saved(key: String) = session.getString(key, null).orEmpty().split(",")
        val ids = saved("queue")
        val index = prefs.getInt("session.index", -1)
        val track = ids.getOrNull(index)?.let(byId::get) ?: return
        val position = prefs.getFloat("session.position", 0f).toDouble()
        sourceOrder = saved("source").mapNotNull(byId::get)
        queue = ids.mapNotNull(byId::get).map(::queued)
        currentIndex = ids.take(index).count { it in byId }
        startedSong()
        currentTime = position.coerceIn(0.0, track.duration)
        countedCurrent = currentTime >= min(track.duration * 0.5, 240.0)
        savePosition()
        exo.setMediaItems(queue.map(::mediaItem), currentIndex, (currentTime * 1000).toLong())
    }

    /** Puts edited song details into the queue. */
    fun refresh(tracks: List<Track>) {
        val byId = tracks.associateBy { it.id }
        queue = queue.map { item -> byId[item.track.id]?.let { item.copy(track = it) } ?: item }
        for (i in queue.indices) if (queue[i].track.id in byId) exo.replaceMediaItem(i, mediaItem(queue[i]))
    }

    // Transport

    fun resume() {
        if (current == null) return
        if (isLive) {
            // Joins again where the station is now, not where it was paused.
            isSilent = false
            reconnects = 0
            exo.stop()
            exo.seekToDefaultPosition()
        }
        if (exo.playbackState == Media3Player.STATE_IDLE) exo.prepare()
        exo.play()
    }

    fun pause() = exo.pause()

    fun togglePlayPause() {
        if (isPlaying || (isLive && !isSilent && (isConnecting || reconnects > 0))) pause() else resume()
    }

    fun next() {
        crossfader.stop()
        when {
            currentIndex < 0 -> Unit
            currentIndex < queue.lastIndex -> exo.seekTo(currentIndex + 1, 0)
            repeatMode == RepeatMode.All -> exo.seekTo(0, 0)
            else -> stop()
        }
    }

    fun previous() {
        if (currentIndex < 0) return
        crossfader.stop()
        if ((exo.currentPosition > 3000 && !isLive) || currentIndex == 0) seek(0.0) else exo.seekTo(currentIndex - 1, 0)
    }

    /** The STOP key: pause and rewind to the start of the song. */
    fun stopAndRewind() {
        if (current == null) return
        pause()
        seek(0.0)
    }

    fun stop() {
        crossfader.stop()
        exo.stop()
        exo.clearMediaItems()
        queue = emptyList()
        currentIndex = -1
        formatInfo = ""
        quality = null
        stream = null
        startedSong()
        saveQueue()
    }

    fun seek(seconds: Double) {
        if (current == null || isLive) return
        val target = seconds.coerceIn(0.0, max(duration, 0.0))
        crossfader.stop()
        applyVolume()
        exo.seekTo((target * 1000).toLong())
        currentTime = target
        savePosition()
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
        if (current == null || isLive) return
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

    /** Repeats the part from [start] to [end] seconds. */
    fun loop(start: Double, end: Double) {
        loopStart = start
        loopEnd = end
        seek(start)
        resume()
    }

    fun clearAbRepeat() {
        loopStart = null
        loopEnd = null
    }

    // Settings

    fun changeRate(value: Float) {
        rate = value.coerceIn(0.5f, 2f)
        applySpeed()
        prefs.edit().putFloat("rate", rate).apply()
    }

    private fun applySpeed() {
        val speed = if (bitPerfect || isLive) 1f else rate
        exo.setPlaybackSpeed(speed)
        analyzer.setClock(isPlaying, speed)
    }

    fun changeBitPerfect(on: Boolean) {
        bitPerfect = on
        prefs.edit().putBoolean("bitPerfect", on).apply()
        applySpeed()
        updateEffects()
        applyVolume()
    }

    fun changeEvenVolume(on: Boolean) {
        evenVolume = on
        prefs.edit().putBoolean("evenVolume", on).apply()
        applyVolume()
    }

    fun changeSkipSilence(on: Boolean) {
        skipSilence = on
        prefs.edit().putBoolean("skipSilence", on).apply()
    }

    fun changeCrossfade(seconds: Int) {
        crossfade = seconds
        prefs.edit().putInt("crossfade", seconds).apply()
        crossfader.stop()
        applyVolume()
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

    /** Reads the sound settings again after a backup was restored. */
    fun reload() {
        rate = prefs.getFloat("rate", 1f)
        balance = prefs.getFloat("balance", 0f)
        limiterEnabled = prefs.getBoolean("limiter", true)
        bitPerfect = prefs.getBoolean("bitPerfect", false)
        evenVolume = prefs.getBoolean("evenVolume", false)
        crossfade = prefs.getInt("crossfade", 0)
        skipSilence = prefs.getBoolean("skipSilence", false)
        applySpeed()
        updateEffects()
        applyVolume()
    }

    fun applyEqualizer(equalizer: Equalizer) {
        effects.settings = effects.settings.copy(
            filters = equalizer.filters(),
            preampDb = equalizer.effectivePreamp,
            equalizerEnabled = equalizer.isEnabled,
        )
        tailEffects.settings = effects.settings
    }

    private fun updateEffects() {
        effects.settings = effects.settings.copy(
            limiterEnabled = limiterEnabled, balance = balance, bypass = bitPerfect,
        )
        tailEffects.settings = effects.settings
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
        saveQueue()
    }

    fun cycleRepeat() {
        repeatMode = repeatMode.next
        applyRepeatMode()
        prefs.edit().putString("repeat", repeatMode.name).apply()
    }

    private fun applyRepeatMode() {
        // A station that ends has lost its connection, so it starts again.
        exo.repeatMode = if (isLive) Media3Player.REPEAT_MODE_ONE else when (repeatMode) {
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
        saveQueue()
    }

    private fun replaceUpNext(items: List<QueueItem>) {
        val first = currentIndex + 1
        val oldSize = queue.size
        queue = queue.take(first) + items
        if (first < oldSize) exo.removeMediaItems(first, oldSize)
        if (items.isNotEmpty()) exo.addMediaItems(items.map(::mediaItem))
        saveQueue()
    }

    fun jumpTo(uid: Long) {
        val index = queue.indexOfFirst { it.uid == uid }
        if (index < 0) return
        crossfader.stop()
        applyVolume()
        exo.seekTo(index, 0)
        resume()
    }

    fun removeFromUpNext(uid: Long) {
        val index = queue.indexOfFirst { it.uid == uid }
        if (index <= currentIndex) return
        queue = queue.filterIndexed { i, _ -> i != index }
        exo.removeMediaItem(index)
        saveQueue()
    }

    /** Moves an Up Next song by one place; positive [direction] is down. */
    fun moveInUpNext(uid: Long, direction: Int): Boolean {
        val from = queue.indexOfFirst { it.uid == uid }
        val to = from + direction
        if (from <= currentIndex || to <= currentIndex || to > queue.lastIndex) return false
        queue = queue.toMutableList().apply { add(to, removeAt(from)) }
        exo.moveMediaItem(from, to)
        saveQueue()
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
        val now = SystemClock.elapsedRealtime()
        val sinceLastBeat = now - lastBeat
        lastBeat = now
        if (!isPlaying) return
        if (isLive) {
            currentTime += sinceLastBeat / 1000.0
            return
        }

        val position = exo.currentPosition / 1000.0
        currentTime = if (duration > 0) min(position, duration) else position

        val a = loopStart
        val b = loopEnd
        if (a != null && b != null && position >= b) {
            seek(a)
            return
        }
        if (abs(currentTime - savedPosition) > 10) savePosition()
        if (a == null && !sleepAtEndOfTrack && repeatMode != RepeatMode.One && moveOn(position)) return
        val track = current ?: return
        if (!countedCurrent && track.duration > 0 && position >= min(track.duration * 0.5, 240.0)) {
            countedCurrent = true
            onTrackPlayed(track.id)
        }
    }

    /** Crossfades and leaves out silence. True if the next song has been started. */
    private fun moveOn(position: Double): Boolean {
        val sound = analysis?.takeIf { skipSilence }
        if (sound != null && position < sound.start - 0.4) {
            exo.seekTo(((sound.start - 0.1) * 1000).toLong())
            return true
        }
        val following = when {
            currentIndex < queue.lastIndex -> currentIndex + 1
            repeatMode == RepeatMode.All && queue.size > 1 -> 0
            else -> null
        }
        val nextStart = following?.let { soundStartMs(queue[it].track) } ?: 0L
        // Where the sound ends, with a moment to spare; the end of the file otherwise.
        val length = if (exo.duration > 0) exo.duration else 0L
        val end = if (sound != null && sound.end > 0) min(length, (sound.end * 1000).toLong() + 250) else length
        if (crossfade > 0 && end > 0) {
            val wasFading = crossfader.isFading
            crossfader.tick(crossfade * 1000L, end, following, nextStart)
            if (wasFading || crossfader.isFading) applyVolume()
            if (!wasFading && crossfader.isFading) return true
        }
        if (sound != null && following != null && !crossfader.isFading && end < length - 500 && position * 1000 >= end) {
            exo.seekTo(following, nextStart)
            return true
        }
        return false
    }

    /** Where a song begins when silence is left out. */
    private fun soundStartMs(track: Track): Long {
        val start = songs.cached(track)?.takeIf { skipSilence }?.start ?: return 0
        return if (start > 0.4f) ((start - 0.1f) * 1000).toLong() else 0
    }

    private inner class Listener : Media3Player.Listener {
        override fun onIsPlayingChanged(playing: Boolean) {
            isPlaying = playing
            analyzer.setClock(playing, if (bitPerfect || isLive) 1f else rate)
            if (playing) {
                isSilent = false
                reconnects = 0
                return
            }
            savePosition()
            // The main player stops for a moment while it moves to the next song.
            if (!exo.playWhenReady) {
                crossfader.stop()
                applyVolume()
            }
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

        override fun onMetadata(metadata: Metadata) {
            for (i in 0 until metadata.length()) {
                val info = metadata.get(i) as? IcyInfo ?: continue
                onAir = info.title?.trim()?.trim('-')?.trim()?.ifEmpty { null }
            }
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            isConnecting = playbackState == Media3Player.STATE_BUFFERING
            if (playbackState == Media3Player.STATE_ENDED && queue.isNotEmpty()) stop()
        }

        override fun onTracksChanged(tracks: Tracks) {
            val group = tracks.groups.firstOrNull { it.type == C.TRACK_TYPE_AUDIO && it.isSelected } ?: return
            val format = group.getTrackFormat(0)
            formatInfo = describe(format)
            stream = StreamInfo(
                sampleRate = max(format.sampleRate, 0),
                bits = when (format.pcmEncoding) {
                    C.ENCODING_PCM_16BIT -> 16
                    C.ENCODING_PCM_24BIT -> 24
                    C.ENCODING_PCM_32BIT, C.ENCODING_PCM_FLOAT -> 32
                    else -> 0
                },
                channels = max(format.channelCount, 0),
                bitrate = max(format.bitrate, 0),
            )
            quality = when {
                current?.isLossless != true && format.sampleMimeType != MimeTypes.AUDIO_ALAC -> null
                format.sampleRate > 48000 || format.pcmEncoding in HIGH_RESOLUTION -> Quality.HiRes
                else -> Quality.Lossless
            }
        }

        /** Skips files that were moved, deleted or can't be decoded. */
        override fun onPlayerError(error: PlaybackException) {
            if (isLive) reconnect()
            else if (currentIndex in 0 until queue.lastIndex) {
                exo.seekTo(currentIndex + 1, 0)
                exo.prepare()
            } else {
                stop()
            }
        }
    }

    /** Tries a station a few more times before giving up on it. */
    private fun reconnect() {
        val id = current?.id
        if (reconnects >= 3) {
            isSilent = true
            return
        }
        reconnects++
        scope.launch {
            delay(1500L * reconnects)
            if (current?.id != id || exo.playerError == null) return@launch
            exo.seekToDefaultPosition()
            exo.prepare()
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
        val HIGH_RESOLUTION = setOf(C.ENCODING_PCM_24BIT, C.ENCODING_PCM_32BIT, C.ENCODING_PCM_FLOAT)
    }
}
