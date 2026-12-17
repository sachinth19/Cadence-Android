package com.sachinth19.cadence

import android.app.Application
import android.content.ComponentName
import android.content.Context
import android.content.SharedPreferences
import android.net.Uri
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture
import com.sachinth19.cadence.audio.Equalizer
import com.sachinth19.cadence.audio.PlaybackService
import com.sachinth19.cadence.audio.Player
import com.sachinth19.cadence.audio.SongAnalyzer
import com.sachinth19.cadence.data.Artwork
import com.sachinth19.cadence.data.Library
import com.sachinth19.cadence.data.RadioBrowser
import com.sachinth19.cadence.data.RadioStore
import com.sachinth19.cadence.data.Station
import com.sachinth19.cadence.extras.Backup
import com.sachinth19.cadence.extras.PlayerWidget
import com.sachinth19.cadence.extras.RingtoneMaker
import com.sachinth19.cadence.extras.ShareCard
import com.sachinth19.cadence.extras.Updater
import com.sachinth19.cadence.ui.UiState
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.media3.common.Player as Media3Player

/** Owns the objects shared by the interface, the playback service and the widget. */
class CadenceApp : Application() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val ready = CompletableDeferred<Unit>()
    private var controller: ListenableFuture<MediaController>? = null

    private lateinit var prefs: SharedPreferences
    lateinit var artwork: Artwork
        private set
    lateinit var library: Library
        private set
    lateinit var radio: RadioStore
        private set
    lateinit var player: Player
        private set
    lateinit var equalizer: Equalizer
        private set
    lateinit var ui: UiState
        private set
    lateinit var updater: Updater
        private set
    lateinit var ringtones: RingtoneMaker
        private set
    lateinit var cards: ShareCard
        private set
    private lateinit var backup: Backup

    override fun onCreate() {
        super.onCreate()
        prefs = getSharedPreferences("settings", Context.MODE_PRIVATE)
        val songs = SongAnalyzer(this)
        artwork = Artwork(this)
        library = Library(this, artwork, scope)
        radio = RadioStore(prefs, artwork)
        player = Player(this, prefs, artwork, scope, songs) { library.markPlayed(it) }
        equalizer = Equalizer(prefs) { player.applyEqualizer(it) }
        player.applyEqualizer(equalizer)
        ui = UiState(prefs)
        updater = Updater(this, prefs, scope)
        ringtones = RingtoneMaker(this, songs)
        cards = ShareCard(this, artwork)
        backup = Backup(this, prefs, library)

        library.onLoaded = {
            player.restore(library.tracks + radio.remembered())
            ready.complete(Unit)
        }
        player.exo.addListener(object : Media3Player.Listener {
            override fun onEvents(exo: Media3Player, events: Media3Player.Events) {
                val changed = events.containsAny(
                    Media3Player.EVENT_IS_PLAYING_CHANGED,
                    Media3Player.EVENT_MEDIA_ITEM_TRANSITION,
                    Media3Player.EVENT_TIMELINE_CHANGED,
                )
                if (changed) PlayerWidget.update(this@CadenceApp)
            }
        })
    }

    /** Runs [block] once the library and the last queue are there. */
    fun whenReady(block: () -> Unit) {
        scope.launch {
            ready.await()
            block()
        }
    }

    /** Connecting starts the playback service, which shows the notification once music plays. */
    fun connect() {
        if (controller != null) return
        val token = SessionToken(this, ComponentName(this, PlaybackService::class.java))
        controller = MediaController.Builder(this, token).buildAsync()
    }

    fun disconnect() {
        controller?.let { MediaController.releaseFuture(it) }
        controller = null
    }

    /** Play or pause; starts the whole library when nothing is queued. */
    fun toggle() {
        if (player.current == null) player.play(library.defaultOrder) else player.togglePlayPause()
    }

    /** Plays a station; Next and Previous go through [stations]. */
    fun play(station: Station, stations: List<Station>) {
        val tracks = radio.tracks(stations)
        player.play(tracks, tracks.firstOrNull { it.id == station.trackId })
        radio.started(station)
        scope.launch {
            radio.icon(station)?.let { player.refresh(listOf(station.track(it))) }
            withContext(Dispatchers.IO) { RadioBrowser.played(station) }
        }
    }

    suspend fun saveBackup(uri: Uri) = backup.save(uri)

    suspend fun restoreBackup(uri: Uri): Boolean {
        val restored = backup.restore(uri)
        if (restored) {
            ui.reload()
            equalizer.reload()
            radio.reload()
            player.reload()
        }
        return restored
    }
}
