package com.sachinth19.cadence

import android.app.Application
import android.content.Context
import com.sachinth19.cadence.audio.Equalizer
import com.sachinth19.cadence.audio.Player
import com.sachinth19.cadence.data.Artwork
import com.sachinth19.cadence.data.Library
import com.sachinth19.cadence.ui.UiState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

/** Owns the objects shared by the interface and the playback service. */
class CadenceApp : Application() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    lateinit var artwork: Artwork
        private set
    lateinit var library: Library
        private set
    lateinit var player: Player
        private set
    lateinit var equalizer: Equalizer
        private set
    lateinit var ui: UiState
        private set

    override fun onCreate() {
        super.onCreate()
        val prefs = getSharedPreferences("settings", Context.MODE_PRIVATE)
        artwork = Artwork(this)
        library = Library(this, artwork, scope)
        player = Player(this, prefs, artwork, scope) { library.markPlayed(it) }
        equalizer = Equalizer(prefs) { player.applyEqualizer(it) }
        player.applyEqualizer(equalizer)
        ui = UiState(prefs)
    }
}
