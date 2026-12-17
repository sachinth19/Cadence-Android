package com.sachinth19.cadence.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sachinth19.cadence.data.Album
import com.sachinth19.cadence.data.Artist
import com.sachinth19.cadence.data.Library
import com.sachinth19.cadence.data.Track
import com.sachinth19.cadence.data.splitArtists

/** A large card at the top of Home. */
private class Pick(val label: String, val title: String, val subtitle: String, val artworkKey: String?, val page: Page, val tracks: List<Track>)

@Composable
private fun rememberPicks(): List<Pick> {
    val library = LocalLibrary.current
    return remember(library.tracks) {
        buildList {
            fun mix(label: String, title: String, page: Page, tracks: List<Track>) {
                if (tracks.isEmpty()) return
                val names = tracks.map { splitArtists(it.artist).first() }.distinct().take(3).joinToString(", ")
                add(Pick(label, title, names, tracks.firstNotNullOfOrNull { it.artworkKey }, page, tracks))
            }
            mix("Songs you love", "Favourites", Page.Favourites, library.favourites)
            val played = library.albums.map { it to it.tracks.sumOf { track -> track.playCount } }.filter { it.second > 0 }
                .sortedByDescending { it.second }.take(3).map { it.first }
            for (album in played) add(Pick("Often played", album.name, album.artist, album.artworkKey, Page.AlbumDetail(album.name), album.tracks))
            mix("On repeat", "Most Played", Page.MostPlayed, library.mostPlayed)
            // With nothing played yet, start with what came last.
            if (played.isEmpty()) {
                for (album in library.newestAlbums().take(4)) {
                    add(Pick("New", album.name, album.artist, album.artworkKey, Page.AlbumDetail(album.name), album.tracks))
                }
            }
            mix("Time for another listen", "Rarely Played", Page.LeastPlayed, library.leastPlayed)
        }
    }
}

/** Albums with the newest songs first. */
fun Library.newestAlbums(): List<Album> = albums.sortedByDescending { album -> album.tracks.maxOf { it.dateAdded } }

@Composable
fun HomePage(importer: Importer) {
    val app = LocalApp.current
    val ui = LocalUi.current
    val library = LocalLibrary.current
    val player = LocalPlayer.current
    val list = rememberLazyListState()
    val picks = rememberPicks()
    val newest = remember(library.tracks) { library.newestAlbums().take(12) }
    val recentAlbums = remember(library.tracks) {
        library.recentlyPlayed.map { it.album }.distinct().take(12).mapNotNull { name -> library.albums.firstOrNull { it.name == name } }
    }
    // Keeps its order while the app is open, so songs don't jump around after each play.
    val quick = remember(library.tracks.size) {
        (library.mostPlayed.filter { it.playCount > 0 }.take(40) + library.recentlyPlayed).distinctBy { it.id }.shuffled()
            .ifEmpty { library.tracks.shuffled() }.take(20)
    }
    val artists = remember(library.tracks) { library.artists.sortedByDescending { it.tracks.sumOf { track -> track.playCount } }.take(14) }

    Frame("Home", list.scrolled(), actions = { RoundKey(Icons.Rounded.Settings, "Settings", { ui.showSettings = true }) }) {
        LazyColumn(Modifier.fillMaxSize(), list, contentPadding = pagePadding()) {
            item { LargeTitle("Home") }
            if (library.tracks.isEmpty()) {
                item { EmptyLibrary(importer) }
                return@LazyColumn
            }
            item {
                Text(
                    "Top Picks for You", Modifier.padding(start = 20.dp, top = 6.dp, bottom = 10.dp),
                    style = LocalPalette.current.title,
                )
                LazyRow(contentPadding = PaddingValues(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(picks) { pick -> PickCard(pick, { player.playInOrder(pick.tracks) }) { ui.open(pick.page) } }
                }
            }
            item { ShelfTitle("Quick Picks") { ui.open(Page.Songs) } }
            item { QuickPicks(quick) }
            val stations = (app.radio.favourites + app.radio.recent).distinctBy { it.id }.take(12)
            if (stations.isNotEmpty()) {
                item { ShelfTitle("Radio") { ui.openTab(Tab.Radio) } }
                item { StationShelf(stations) }
            }
            if (recentAlbums.isNotEmpty()) {
                item { ShelfTitle("Recently Played") { ui.open(Page.RecentlyPlayed) } }
                item { AlbumShelf(recentAlbums) }
            }
            item { ShelfTitle("Recently Added") { ui.open(Page.RecentlyAdded) } }
            item { AlbumShelf(newest) }
            item { ShelfTitle("Artists") { ui.open(Page.Artists) } }
            item {
                LazyRow(contentPadding = PaddingValues(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    items(artists, key = { it.name }) { artist -> ArtistCell(artist) { ui.open(Page.ArtistDetail(artist.name)) } }
                }
            }
            item { ShelfTitle("More") }
            item {
                Column(Modifier.padding(horizontal = 20.dp)) {
                    LinkCard(Icons.Rounded.CalendarMonth, "Year in Music", "Your songs, artists and minutes") { ui.open(Page.Year) }
                }
            }
        }
    }
}

/** A cover that melts into its own colour, with the name on it. */
@Composable
private fun PickCard(pick: Pick, onPlay: () -> Unit, onOpen: () -> Unit) {
    val pal = coverTint(pick.artworkKey)
    Box(
        Modifier
            .size(252.dp, 336.dp)
            .clip(RoundedCornerShape(22.dp))
            .background(pal.background)
            .clickable(onClickLabel = "Open", onClick = onOpen)
    ) {
        Cover(pick.artworkKey, Modifier.size(252.dp).meltsAway(0.62f), pixels = 600, corner = 0.dp)
        Column(Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(start = 18.dp, end = 12.dp, bottom = 14.dp)) {
            Text(pick.label, style = pal.caption, color = pal.secondaryText, maxLines = 1)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f).padding(end = 8.dp)) {
                    Text(pick.title, style = pal.title, color = pal.text, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(pick.subtitle, style = pal.caption, color = pal.secondaryText, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Box(
                    Modifier.size(44.dp).clip(CircleShape).background(pal.text).clickable(role = Role.Button, onClick = onPlay),
                    contentAlignment = Alignment.Center,
                ) { Icon(Icons.Rounded.PlayArrow, "Play ${pick.title}", Modifier.size(28.dp), tint = pal.background) }
            }
        }
    }
}

/** Songs in columns of four. */
@Composable
private fun QuickPicks(tracks: List<Track>) {
    val player = LocalPlayer.current
    var menu by remember { mutableStateOf<Track?>(null) }
    LazyRow(contentPadding = PaddingValues(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        items(tracks.chunked(4)) { column ->
            Column(Modifier.width(306.dp)) {
                for (track in column) SongRow(track, player.current?.id == track.id, { player.play(tracks, track) }, { menu = track })
            }
        }
    }
    menu?.let { track -> TrackMenu(listOf(track), track.title, null, { player.play(tracks, track) }) { menu = null } }
}

/** A song with its cover, name and artist. */
@Composable
fun SongRow(track: Track, isCurrent: Boolean, onClick: () -> Unit, onMenu: () -> Unit, modifier: Modifier = Modifier) {
    val pal = LocalPalette.current
    Row(modifier.fillMaxWidth().height(62.dp).clickable(onClick = onClick), verticalAlignment = Alignment.CenterVertically) {
        Cover(track.artworkKey, Modifier.size(48.dp))
        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
            Text(
                track.title, style = pal.list.copy(fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Medium),
                color = if (isCurrent) pal.accent else pal.text, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            Text(track.artist, style = pal.caption, color = pal.secondaryText, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        IconKey(Icons.Rounded.MoreHoriz, "Options for ${track.title}", onMenu, tint = pal.secondaryText, size = 20.dp)
    }
}

@Composable
fun AlbumShelf(albums: List<Album>) {
    val ui = LocalUi.current
    LazyRow(contentPadding = PaddingValues(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        items(albums, key = { it.name }) { album -> AlbumCell(album, Modifier.width(158.dp)) { ui.open(Page.AlbumDetail(album.name)) } }
    }
}

@Composable
fun AlbumCell(album: Album, modifier: Modifier = Modifier, onOpen: () -> Unit) {
    val pal = LocalPalette.current
    var menu by remember { mutableStateOf(false) }
    Column(modifier.combinedClickable(onLongClickLabel = "Options", onLongClick = { menu = true }, onClick = onOpen)) {
        Cover(album.artworkKey, Modifier.fillMaxWidth().aspectRatio(1f), pixels = 400, corner = 12.dp)
        Text(
            album.name, Modifier.padding(top = 7.dp), style = pal.list.copy(fontSize = pal.sp(14), fontWeight = FontWeight.Medium),
            color = pal.text, maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
        Text(album.artist, style = pal.caption, color = pal.secondaryText, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
    if (menu) TrackMenu(album.tracks, album.name, playlistId = null, onPlay = null) { menu = false }
}

@Composable
private fun ArtistCell(artist: Artist, onOpen: () -> Unit) {
    val pal = LocalPalette.current
    Column(Modifier.width(104.dp).clickable(onClick = onOpen), horizontalAlignment = Alignment.CenterHorizontally) {
        Cover(artist.artworkKey, Modifier.size(104.dp), pixels = 300, corner = 52.dp)
        Text(
            artist.name, Modifier.padding(top = 7.dp), style = pal.caption.copy(fontWeight = FontWeight.Medium),
            color = pal.text, maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun LinkCard(icon: ImageVector, title: String, subtitle: String, onClick: () -> Unit) {
    val pal = LocalPalette.current
    Row(
        Modifier.fillMaxWidth().card(18.dp).clickable(onClick = onClick).padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, Modifier.size(26.dp), tint = pal.text)
        Column(Modifier.weight(1f).padding(start = 14.dp)) {
            Text(title, style = pal.list.copy(fontWeight = FontWeight.SemiBold), color = pal.text)
            Text(subtitle, style = pal.caption, color = pal.secondaryText)
        }
        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, Modifier.size(22.dp), tint = pal.secondaryText)
    }
}
