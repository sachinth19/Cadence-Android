package com.sachinth19.cadence.ui

import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.sachinth19.cadence.data.SmartPlaylist
import com.sachinth19.cadence.data.Track

/** Pages of the library. */
sealed interface Page {
    data object Songs : Page
    data object Albums : Page
    data object Artists : Page
    data object Favourites : Page
    data object RecentlyPlayed : Page
    data object MostPlayed : Page
    data object LeastPlayed : Page
    data object Duplicates : Page
    data object Year : Page
    data class AlbumDetail(val name: String) : Page
    data class ArtistDetail(val name: String) : Page
    data class SmartDetail(val id: String) : Page
    data class PlaylistDetail(val id: String) : Page
    data class FolderDetail(val id: String) : Page
}

/** Panels that slide up over the library. */
enum class Sheet { Queue, Options, Song, Lyrics, Ringtone, SoundDetails }

/** The full player of the Retro theme. */
enum class RetroPlayer(val title: String) { Turntable("Turntable"), Cassette("Cassette") }

/** Interface state and appearance settings. */
class UiState(private val prefs: SharedPreferences) {
    var page by mutableStateOf<Page>(Page.Songs)
    var search by mutableStateOf("")
    var searching by mutableStateOf(false)
    var showPlayer by mutableStateOf(false)
    var showEqualizer by mutableStateOf(false)
    var showSettings by mutableStateOf(false)
    var sheet by mutableStateOf<Sheet?>(null)
    var renamingPlaylist by mutableStateOf<String?>(null)
    var editingTrack by mutableStateOf<Track?>(null)
    var editingSmartPlaylist by mutableStateOf<SmartPlaylist?>(null)

    /** Something covers the library. */
    val isCovered: Boolean get() = showPlayer || showEqualizer || showSettings

    var theme by mutableStateOf(AppTheme.entries.firstOrNull { it.name == prefs.getString("theme", null) } ?: AppTheme.Paper)
        private set
    var accent by mutableStateOf(AccentChoice.entries.firstOrNull { it.name == prefs.getString("accent", null) } ?: AccentChoice.Theme)
        private set
    var retroPlayer by mutableStateOf(RetroPlayer.entries.firstOrNull { it.name == prefs.getString("retroPlayer", null) } ?: RetroPlayer.Turntable)
        private set
    var showVisualizer by mutableStateOf(prefs.getBoolean("showVisualizer", true))
        private set

    /** Look for missing lyrics on LRCLIB. */
    var onlineLyrics by mutableStateOf(prefs.getBoolean("onlineLyrics", true))
        private set

    /** Give the player the current cover's colours and a blurred cover behind it. */
    var artworkBackground by mutableStateOf(prefs.getBoolean("artworkBackground", false))
        private set

    /** Whether the app has already asked to show the playback notification. */
    var askedForNotifications: Boolean
        get() = prefs.getBoolean("askedForNotifications", false)
        set(value) = prefs.edit().putBoolean("askedForNotifications", value).apply()

    /** Leaves the player for a page of the library. */
    fun show(page: Page) {
        sheet = null
        showPlayer = false
        this.open(page)
    }

    /** Reads the settings again after a backup was restored. */
    fun reload() {
        theme = AppTheme.entries.firstOrNull { it.name == prefs.getString("theme", null) } ?: theme
        accent = AccentChoice.entries.firstOrNull { it.name == prefs.getString("accent", null) } ?: accent
        retroPlayer = RetroPlayer.entries.firstOrNull { it.name == prefs.getString("retroPlayer", null) } ?: retroPlayer
        showVisualizer = prefs.getBoolean("showVisualizer", true)
        artworkBackground = prefs.getBoolean("artworkBackground", false)
        onlineLyrics = prefs.getBoolean("onlineLyrics", true)
    }

    fun open(page: Page) {
        this.page = page
        closeSearch()
    }

    fun closeSearch() {
        searching = false
        search = ""
    }

    fun changeTheme(value: AppTheme) {
        theme = value
        prefs.edit().putString("theme", value.name).apply()
    }

    fun changeAccent(value: AccentChoice) {
        accent = value
        prefs.edit().putString("accent", value.name).apply()
    }

    fun changeRetroPlayer(value: RetroPlayer) {
        retroPlayer = value
        prefs.edit().putString("retroPlayer", value.name).apply()
    }

    fun changeShowVisualizer(on: Boolean) {
        showVisualizer = on
        prefs.edit().putBoolean("showVisualizer", on).apply()
    }

    fun changeOnlineLyrics(on: Boolean) {
        onlineLyrics = on
        prefs.edit().putBoolean("onlineLyrics", on).apply()
    }

    fun changeArtworkBackground(on: Boolean) {
        artworkBackground = on
        prefs.edit().putBoolean("artworkBackground", on).apply()
    }
}
