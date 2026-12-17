package com.sachinth19.cadence.ui

import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.sachinth19.cadence.data.SmartPlaylist
import com.sachinth19.cadence.data.Track

/** Everything that can fill the space above the tab bar. */
sealed interface Page {
    data object Home : Page
    data object Library : Page
    data object Search : Page
    data object Radio : Page
    data object Songs : Page
    data object Albums : Page
    data object Artists : Page
    data object Playlists : Page
    data object Folders : Page
    data object Favourites : Page
    data object RecentlyAdded : Page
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

enum class Tab(val title: String, val root: Page) {
    Home("Home", Page.Home),
    Library("Library", Page.Library),
    Radio("Radio", Page.Radio),
    Search("Search", Page.Search),
}

/** Panels that slide up over the page. */
enum class Sheet { Queue, Options, Song, Lyrics, Ringtone, SoundDetails }

/** Interface state and appearance settings. */
class UiState(private val prefs: SharedPreferences) {
    /** The open tab's pages, the visible one last. */
    private var stack by mutableStateOf(listOf<Page>(Page.Home))
    var tab by mutableStateOf(Tab.Home)
        private set
    val page: Page get() = stack.last()
    val canGoBack: Boolean get() = stack.size > 1 || tab != Tab.Home

    var search by mutableStateOf("")
    var showPlayer by mutableStateOf(false)
    var showEqualizer by mutableStateOf(false)
    var showSettings by mutableStateOf(false)
    var sheet by mutableStateOf<Sheet?>(null)
    var renamingPlaylist by mutableStateOf<String?>(null)
    var editingTrack by mutableStateOf<Track?>(null)
    var editingSmartPlaylist by mutableStateOf<SmartPlaylist?>(null)

    /** Something covers the library. */
    val isCovered: Boolean get() = showPlayer || showEqualizer || showSettings

    var theme by mutableStateOf(savedTheme())
        private set
    var accent by mutableStateOf(savedAccent())
        private set

    /** Show the song's own wave in the player instead of a plain seek bar. */
    var songWave by mutableStateOf(prefs.getBoolean("songWave", true))
        private set

    /** Solid bars instead of frosted glass. */
    var reduceBlur by mutableStateOf(prefs.getBoolean("reduceBlur", false))
        private set

    /** Look for missing lyrics on LRCLIB. */
    var onlineLyrics by mutableStateOf(prefs.getBoolean("onlineLyrics", true))
        private set

    /** Whether the app has already asked to show the playback notification. */
    var askedForNotifications: Boolean
        get() = prefs.getBoolean("askedForNotifications", false)
        set(value) = prefs.edit().putBoolean("askedForNotifications", value).apply()

    // Themes of earlier versions are no longer there; they were dark.
    private fun savedTheme() = AppTheme.entries.firstOrNull { it.name == prefs.getString("theme", null) } ?: AppTheme.Dark

    private fun savedAccent() = AccentChoice.entries.firstOrNull { it.name == prefs.getString("accent", null) } ?: AccentChoice.Theme

    fun open(page: Page) {
        if (page != this.page) stack = stack + page
    }

    /** Opens a tab; its first page if it is open already. */
    fun openTab(tab: Tab) {
        this.tab = tab
        stack = listOf(tab.root)
    }

    fun back() {
        if (stack.size > 1) stack = stack.dropLast(1) else openTab(Tab.Home)
    }

    /** Leaves the pages of something that was deleted. */
    fun leave(page: Page) {
        if (page in stack) stack = (stack - page).ifEmpty { listOf(tab.root) }
    }

    /** Leaves the player for a page of the library. */
    fun show(page: Page) {
        sheet = null
        showPlayer = false
        this.open(page)
    }

    /** Reads the settings again after a backup was restored. */
    fun reload() {
        theme = savedTheme()
        accent = savedAccent()
        songWave = prefs.getBoolean("songWave", true)
        reduceBlur = prefs.getBoolean("reduceBlur", false)
        onlineLyrics = prefs.getBoolean("onlineLyrics", true)
    }

    fun changeTheme(value: AppTheme) {
        theme = value
        prefs.edit().putString("theme", value.name).apply()
    }

    fun changeAccent(value: AccentChoice) {
        accent = value
        prefs.edit().putString("accent", value.name).apply()
    }

    fun changeSongWave(on: Boolean) {
        songWave = on
        prefs.edit().putBoolean("songWave", on).apply()
    }

    fun changeReduceBlur(on: Boolean) {
        reduceBlur = on
        prefs.edit().putBoolean("reduceBlur", on).apply()
    }

    fun changeOnlineLyrics(on: Boolean) {
        onlineLyrics = on
        prefs.edit().putBoolean("onlineLyrics", on).apply()
    }
}
