package com.sachinth19.cadence.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Cancel
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.sachinth19.cadence.data.Track
import com.sachinth19.cadence.data.matching

private enum class Scope { All, Songs, Albums, Artists, Playlists }

/** Finds songs, albums, artists and playlists while typing. */
@Composable
fun SearchPage() {
    val ui = LocalUi.current
    val pal = LocalPalette.current
    val library = LocalLibrary.current
    val player = LocalPlayer.current
    val list = rememberLazyListState()
    var scope by rememberSaveable { mutableStateOf(Scope.All) }
    var menu by remember { mutableStateOf<Track?>(null) }
    val query = ui.search.trim()
    fun found(text: String) = text.contains(query, ignoreCase = true)

    val songs = remember(library.tracks, query) { if (query.isEmpty()) emptyList() else library.defaultOrder.matching(query) }
    val albums = remember(library.tracks, query) { if (query.isEmpty()) emptyList() else library.albums.filter { found(it.name) || found(it.artist) } }
    val artists = remember(library.tracks, query) { if (query.isEmpty()) emptyList() else library.artists.filter { found(it.name) } }
    val playlists = if (query.isEmpty()) emptyList() else library.playlists.filter { found(it.name) }
    val smart = if (query.isEmpty()) emptyList() else library.smartPlaylists.filter { found(it.name) }

    Frame("Search", list.scrolled()) {
        LazyColumn(Modifier.fillMaxSize().imePadding(), list, contentPadding = pagePadding()) {
            item(key = "title") { LargeTitle("Search") }
            item(key = "field") { SearchField(ui.search, "Artists, Songs, Albums and More", Modifier.padding(horizontal = 20.dp)) { ui.search = it } }
            if (query.isEmpty()) {
                val recent = library.recentlyPlayed.take(12)
                if (recent.isEmpty()) {
                    item(key = "hint") { Message("Search Your Music", "Songs, artists, albums and playlists on this phone.") }
                } else {
                    item(key = "recent") { ShelfTitle("Recently Played") }
                    items(recent, key = { it.id }) { track ->
                        SongRow(track, player.current?.id == track.id, { player.play(recent, track) }, { menu = track }, Modifier.padding(start = 20.dp, end = 8.dp))
                    }
                }
                return@LazyColumn
            }
            item(key = "scope") { Segmented(Scope.entries, scope, { it.name }, Modifier.padding(horizontal = 20.dp, vertical = 12.dp)) { scope = it } }
            fun limit(kind: Scope) = if (scope == kind) Int.MAX_VALUE else if (scope == Scope.All) 4 else 0

            for (artist in artists.take(limit(Scope.Artists))) {
                item(key = "artist ${artist.name}") {
                    ResultRow(artist.artworkKey, artist.name, "Artist", round = true) { ui.open(Page.ArtistDetail(artist.name)) }
                }
            }
            for (album in albums.take(limit(Scope.Albums))) {
                item(key = "album ${album.name}") {
                    ResultRow(album.artworkKey, album.name, "Album · ${album.artist}") { ui.open(Page.AlbumDetail(album.name)) }
                }
            }
            for (playlist in playlists.take(limit(Scope.Playlists))) {
                item(key = playlist.id) {
                    val key = library.tracksIn(playlist).firstNotNullOfOrNull { it.artworkKey }
                    ResultRow(key, playlist.name, "Playlist") { ui.open(Page.PlaylistDetail(playlist.id)) }
                }
            }
            for (playlist in smart.take(limit(Scope.Playlists))) {
                item(key = playlist.id) { ResultRow(null, playlist.name, "Smart playlist") { ui.open(Page.SmartDetail(playlist.id)) } }
            }
            val shown = if (scope == Scope.All || scope == Scope.Songs) songs else emptyList()
            items(shown, key = { "song ${it.id}" }) { track ->
                SongRow(track, player.current?.id == track.id, { player.play(shown, track) }, { menu = track }, Modifier.padding(start = 20.dp, end = 8.dp))
            }
            val nothing = when (scope) {
                Scope.All -> songs.isEmpty() && albums.isEmpty() && artists.isEmpty() && playlists.isEmpty() && smart.isEmpty()
                Scope.Songs -> songs.isEmpty()
                Scope.Albums -> albums.isEmpty()
                Scope.Artists -> artists.isEmpty()
                Scope.Playlists -> playlists.isEmpty() && smart.isEmpty()
            }
            if (nothing) {
                item(key = "nothing") {
                    Text("Nothing matches “$query”.", Modifier.padding(20.dp), style = pal.list, color = pal.secondaryText)
                }
            }
        }
    }
    menu?.let { track -> TrackMenu(listOf(track), track.title, null, { player.play(songs.ifEmpty { listOf(track) }, track) }) { menu = null } }
}

@Composable
private fun ResultRow(artworkKey: String?, title: String, subtitle: String, round: Boolean = false, onClick: () -> Unit) {
    val pal = LocalPalette.current
    Row(
        Modifier.fillMaxWidth().height(62.dp).clickable(onClick = onClick).padding(start = 20.dp, end = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Cover(artworkKey, Modifier.size(48.dp), corner = if (round) 24.dp else 8.dp)
        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
            Text(title, style = pal.list.copy(fontWeight = FontWeight.Medium), color = pal.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(subtitle, style = pal.caption, color = pal.secondaryText, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, Modifier.size(22.dp), tint = pal.secondaryText)
    }
}

@Composable
fun SearchField(text: String, hint: String, modifier: Modifier = Modifier, focused: Boolean = false, onChange: (String) -> Unit) {
    val pal = LocalPalette.current
    val keyboard = LocalSoftwareKeyboardController.current
    val focus = remember { FocusRequester() }
    if (focused) LaunchedEffect(Unit) { focus.requestFocus() }
    BasicTextField(
        text, onChange,
        modifier.fillMaxWidth().focusRequester(focus),
        textStyle = pal.list.copy(color = pal.text),
        singleLine = true,
        cursorBrush = SolidColor(pal.accent),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = { keyboard?.hide() }),
        decorationBox = { field ->
            Row(
                Modifier.height(44.dp).clip(RoundedCornerShape(14.dp)).background(pal.fill).padding(start = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Rounded.Search, null, Modifier.size(21.dp), tint = pal.secondaryText)
                Box(Modifier.weight(1f).padding(horizontal = 8.dp), contentAlignment = Alignment.CenterStart) {
                    if (text.isEmpty()) Text(hint, style = pal.list, color = pal.secondaryText, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    field()
                }
                if (text.isNotEmpty()) IconKey(Icons.Rounded.Cancel, "Clear", { onChange("") }, tint = pal.secondaryText, size = 18.dp)
            }
        },
    )
}
