package com.sachinth19.cadence.ui

import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** Pages of the library. */
sealed interface Page {
    data object Songs : Page
    data object Albums : Page
    data object RecentlyPlayed : Page
    data object MostPlayed : Page
    data object LeastPlayed : Page
    data object Duplicates : Page
    data class AlbumDetail(val name: String) : Page
    data class PlaylistDetail(val id: String) : Page
    data class FolderDetail(val id: String) : Page
}

/** Panels that slide up over the library. */
enum class Sheet { Queue, Options }

/** Interface state and appearance settings. */
class UiState(private val prefs: SharedPreferences) {
    var page by mutableStateOf<Page>(Page.Songs)
    var search by mutableStateOf("")
    var searching by mutableStateOf(false)
    var showPlayer by mutableStateOf(false)
    var showEqualizer by mutableStateOf(false)
    var sheet by mutableStateOf<Sheet?>(null)
    var renamingPlaylist by mutableStateOf<String?>(null)

    var theme by mutableStateOf(AppTheme.entries.firstOrNull { it.name == prefs.getString("theme", null) } ?: AppTheme.PitchBlack)
        private set
    var accent by mutableStateOf(AccentChoice.entries.firstOrNull { it.name == prefs.getString("accent", null) } ?: AccentChoice.Theme)
        private set
    var showVisualizer by mutableStateOf(prefs.getBoolean("showVisualizer", true))
        private set

    /** Tint the player with the current cover's colour. */
    var artworkBackground by mutableStateOf(prefs.getBoolean("artworkBackground", false))
        private set

    /** Whether the app has already asked to show the playback notification. */
    var askedForNotifications: Boolean
        get() = prefs.getBoolean("askedForNotifications", false)
        set(value) = prefs.edit().putBoolean("askedForNotifications", value).apply()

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

    fun changeShowVisualizer(on: Boolean) {
        showVisualizer = on
        prefs.edit().putBoolean("showVisualizer", on).apply()
    }

    fun changeArtworkBackground(on: Boolean) {
        artworkBackground = on
        prefs.edit().putBoolean("artworkBackground", on).apply()
    }
}
