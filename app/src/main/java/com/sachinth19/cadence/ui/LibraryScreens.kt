package com.sachinth19.cadence.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.HourglassEmpty
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.Whatshot
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sachinth19.cadence.data.Album
import com.sachinth19.cadence.data.Artist
import com.sachinth19.cadence.data.MusicFolder
import com.sachinth19.cadence.data.Playlist
import com.sachinth19.cadence.data.SmartPlaylist
import com.sachinth19.cadence.data.SortField
import com.sachinth19.cadence.data.Track
import com.sachinth19.cadence.data.YearInMusic
import com.sachinth19.cadence.data.newId
import com.sachinth19.cadence.data.splitArtists
import java.util.Calendar
import kotlin.math.max
import kotlinx.coroutines.launch

@Composable
fun LibraryPage(page: Page, importer: Importer) {
    val library = LocalLibrary.current
    if (!library.isLoaded) return
    when (page) {
        Page.Home -> HomePage(importer)
        Page.Library -> LibraryHome(importer)
        Page.Search -> SearchPage()
        Page.Radio -> RadioPage()
        Page.Songs -> TrackPage(
            "Songs", library.defaultOrder, showFormats = true, defaultSort = SortField.Artist,
            emptyMessage = "Add a music folder to see your songs.",
        ) { PlainHeader("Songs", songCount(library.defaultOrder), library.defaultOrder) }
        Page.Albums -> AlbumsPage(importer)
        Page.Artists -> ArtistsPage(importer)
        Page.Playlists -> PlaylistsPage()
        Page.Folders -> FoldersPage(importer)
        Page.Year -> YearPage()
        Page.Favourites -> ListPage("Favourites", library.favourites, "Tap the heart in the player, or ⋯ beside a song.")
        Page.RecentlyAdded -> {
            val newest = remember(library.tracks) { library.tracks.sortedByDescending { it.dateAdded }.take(200) }
            ListPage("Recently Added", newest, "Add a music folder to see your songs.")
        }
        Page.RecentlyPlayed -> ListPage("Recently Played", library.recentlyPlayed, "Songs appear here once you've listened to at least half of them.")
        Page.MostPlayed -> ListPage("Most Played", library.mostPlayed, "Play some music and your favourites will show up here.")
        Page.LeastPlayed -> ListPage("Rarely Played", library.leastPlayed, "Your library is empty.")
        Page.Duplicates -> ListPage("Duplicates", library.duplicates, "No duplicate songs found. They have the same title and artist, and almost the same length.")
        is Page.AlbumDetail -> library.albums.firstOrNull { it.name == page.name }
            ?.let { AlbumPage(it) } ?: Gone("Album Not Found", "It may have been removed.")
        is Page.ArtistDetail -> library.artists.firstOrNull { it.name.equals(page.name, ignoreCase = true) }
            ?.let { ArtistPage(it) } ?: Gone("Artist Not Found", "Their songs may have been removed.")
        is Page.SmartDetail -> library.smartPlaylist(page.id)
            ?.let { SmartPlaylistPage(it) } ?: Gone("Playlist Not Found", "It may have been deleted.")
        is Page.PlaylistDetail -> library.playlist(page.id)
            ?.let { PlaylistPage(it) } ?: Gone("Playlist Not Found", "It may have been deleted.")
        is Page.FolderDetail -> library.folder(page.id)
            ?.let { FolderPage(it) } ?: Gone("Folder Not Found", "It may have been removed.")
    }
}

@Composable
private fun Gone(title: String, text: String) {
    val ui = LocalUi.current
    Frame(title, { 0f }, ui::back) { Message(title, text) }
}

private fun songCount(tracks: List<Track>): String {
    val count = if (tracks.size == 1) "1 song" else "${tracks.size} songs"
    val minutes = (tracks.sumOf { it.duration } / 60).toInt()
    val length = if (minutes >= 60) "${minutes / 60} h ${minutes % 60} min" else "$minutes min"
    return "$count · $length"
}

private fun artwork(tracks: List<Track>) = tracks.firstNotNullOfOrNull { it.artworkKey }

@Composable
private fun gridColumns() = (LocalConfiguration.current.screenWidthDp / 190).coerceAtLeast(2)

/** Keeps the outer covers of a grid in line with the titles above. */
private fun Modifier.gridCell(index: Int, columns: Int) = padding(
    start = if (index % columns == 0) 20.dp else 8.dp,
    end = if (index % columns == columns - 1) 20.dp else 8.dp,
    top = 8.dp, bottom = 8.dp,
)

// Library

@Composable
private fun LibraryHome(importer: Importer) {
    val ui = LocalUi.current
    val library = LocalLibrary.current
    val grid = rememberLazyGridState()
    val columns = gridColumns()
    val newest = remember(library.tracks) { library.newestAlbums().take(30) }
    var adding by remember { mutableStateOf(false) }

    Frame("Library", grid.scrolled(), actions = {
        RoundKey(Icons.Rounded.Add, "Add music", { adding = true })
        RoundKey(Icons.Rounded.Settings, "Settings", { ui.showSettings = true })
    }) {
        LazyVerticalGrid(
            GridCells.Fixed(columns), Modifier.fillMaxSize(), grid,
            contentPadding = pagePadding(),
        ) {
            fun wide(content: @Composable () -> Unit) = item(span = { GridItemSpan(maxLineSpan) }) { content() }
            wide { LargeTitle("Library") }
            wide {
                Column(Modifier.padding(horizontal = 20.dp)) {
                    LibraryRow(Icons.AutoMirrored.Rounded.QueueMusic, "Playlists") { ui.open(Page.Playlists) }
                    LibraryRow(Icons.Rounded.Mic, "Artists") { ui.open(Page.Artists) }
                    LibraryRow(Icons.Rounded.Album, "Albums") { ui.open(Page.Albums) }
                    LibraryRow(Icons.Rounded.MusicNote, "Songs") { ui.open(Page.Songs) }
                    LibraryRow(Icons.Rounded.Favorite, "Favourites") { ui.open(Page.Favourites) }
                    LibraryRow(Icons.Rounded.Folder, "Folders") { ui.open(Page.Folders) }
                    LibraryRow(Icons.Rounded.History, "Recently Played") { ui.open(Page.RecentlyPlayed) }
                    LibraryRow(Icons.Rounded.Whatshot, "Most Played") { ui.open(Page.MostPlayed) }
                    LibraryRow(Icons.Rounded.HourglassEmpty, "Rarely Played") { ui.open(Page.LeastPlayed) }
                    LibraryRow(Icons.Rounded.ContentCopy, "Duplicates") { ui.open(Page.Duplicates) }
                    LibraryRow(Icons.Rounded.CalendarMonth, "Year in Music") { ui.open(Page.Year) }
                }
            }
            if (library.tracks.isEmpty()) {
                wide { EmptyLibrary(importer) }
            } else {
                wide { ShelfTitle("Recently Added") { ui.open(Page.RecentlyAdded) } }
                itemsIndexed(newest, key = { _, album -> album.name }) { i, album ->
                    AlbumCell(album, Modifier.gridCell(i, columns)) { ui.open(Page.AlbumDetail(album.name)) }
                }
            }
        }
    }
    if (adding) {
        MenuSheet("Add", { adding = false }) {
            MenuRow(Icons.Rounded.CreateNewFolder, "Music Folder") { adding = false; importer.addFolder() }
            MenuRow(Icons.Rounded.MusicNote, "Audio Files") { adding = false; importer.addFiles() }
            MenuRow(Icons.AutoMirrored.Rounded.QueueMusic, "New Playlist") {
                adding = false
                val playlist = library.createPlaylist()
                ui.open(Page.PlaylistDetail(playlist.id))
                ui.renamingPlaylist = playlist.id
            }
            MenuRow(Icons.Rounded.AutoAwesome, "New Smart Playlist") {
                adding = false
                ui.editingSmartPlaylist = SmartPlaylist(newId(), "")
            }
        }
    }
}

@Composable
private fun LibraryRow(icon: ImageVector, text: String, onClick: () -> Unit) {
    val pal = LocalPalette.current
    Column(Modifier.clickable(onClick = onClick)) {
        Row(Modifier.fillMaxWidth().height(54.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, null, Modifier.size(25.dp), tint = pal.text)
            Text(text, Modifier.weight(1f).padding(start = 16.dp), style = pal.list.copy(fontSize = pal.sp(18)), color = pal.text, maxLines = 1)
            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, Modifier.size(22.dp), tint = pal.secondaryText)
        }
        Spacer(Modifier.padding(start = 41.dp).fillMaxWidth().height(0.5.dp).background(pal.line))
    }
}

// Headers

/** A large title with Play and Shuffle. */
@Composable
private fun PlainHeader(title: String, subtitle: String, tracks: List<Track>) {
    LargeTitle(title, subtitle)
    val player = LocalPlayer.current
    if (tracks.isEmpty()) return
    Row(Modifier.padding(horizontal = 20.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        KeyButton("Play", { player.playInOrder(tracks) }, Modifier.weight(1f).height(48.dp), Icons.Rounded.PlayArrow, strong = true)
        KeyButton("Shuffle", { player.playShuffled(tracks) }, Modifier.weight(1f).height(48.dp), Icons.Rounded.Shuffle)
    }
}

/** The cover across the whole width, melting into the page, with the name and round buttons below. */
@Composable
private fun CoverHeader(title: String, subtitle: String, details: String, artworkKey: String, tracks: List<Track>, onSubtitle: (() -> Unit)? = null) {
    val pal = LocalPalette.current
    val player = LocalPlayer.current
    val library = LocalLibrary.current
    Box(Modifier.fillMaxWidth()) {
        Cover(artworkKey, Modifier.align(Alignment.TopCenter).widthIn(max = 640.dp).fillMaxWidth().aspectRatio(1f).meltsAway(0.5f), pixels = 1000, corner = 0.dp)
        // Keeps the status bar readable on any cover.
        Spacer(Modifier.fillMaxWidth().height(110.dp).background(Brush.verticalGradient(listOf(pal.background.copy(alpha = 0.6f), pal.background.copy(alpha = 0f)))))
        Column(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(start = 24.dp, end = 24.dp, bottom = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                title, style = pal.heading.copy(fontSize = pal.sp(28), textAlign = TextAlign.Center), color = pal.text,
                maxLines = 2, overflow = TextOverflow.Ellipsis,
            )
            if (subtitle.isNotEmpty()) {
                Text(
                    subtitle, if (onSubtitle != null) Modifier.clickable(onClick = onSubtitle).padding(2.dp) else Modifier.padding(2.dp),
                    style = pal.list.copy(fontSize = pal.sp(18), fontWeight = FontWeight.Medium), color = pal.text,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
            Text(details, style = pal.caption, color = pal.secondaryText)
        }
    }
    Row(
        Modifier.fillMaxWidth().padding(vertical = 18.dp),
        horizontalArrangement = Arrangement.spacedBy(26.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RoundKey(Icons.Rounded.Shuffle, "Shuffle", { player.playShuffled(tracks) }, size = 52.dp)
        Box(
            Modifier.size(72.dp).clip(CircleShape).background(pal.text).clickable(role = Role.Button) { player.playInOrder(tracks) },
            contentAlignment = Alignment.Center,
        ) { Icon(Icons.Rounded.PlayArrow, "Play", Modifier.size(44.dp), tint = pal.background) }
        val loved = tracks.isNotEmpty() && tracks.all { library.isFavourite(it.id) }
        RoundKey(
            if (loved) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
            if (loved) "Remove from Favourites" else "Add to Favourites",
            { library.toggleFavourite(tracks.map { it.id }.toSet()) }, size = 52.dp,
        )
    }
}

/** A list with a cover on top if any of its songs has one. */
@Composable
private fun ListPage(
    title: String,
    tracks: List<Track>,
    empty: String,
    subtitle: String = "",
    playlistId: String? = null,
    onMenu: (() -> Unit)? = null,
) {
    val cover = artwork(tracks)
    TrackPage(title, tracks, empty, playlistId, cover = cover, onMenu = onMenu) {
        if (cover != null) CoverHeader(title, subtitle, songCount(tracks), cover, tracks) else PlainHeader(title, subtitle, tracks)
    }
}

// Details

@Composable
private fun AlbumPage(album: Album) {
    val ui = LocalUi.current
    val library = LocalLibrary.current
    var menu by remember { mutableStateOf(false) }
    val cover = album.artworkKey
    val artist = splitArtists(album.tracks.first().artist).first()
    val others = remember(library.tracks, artist) {
        library.albums.filter { other -> other.name != album.name && other.tracks.any { artist in splitArtists(it.artist) } }
    }
    TrackPage(
        album.name, album.tracks, cover = cover, numbered = true, onMenu = { menu = true },
        extra = {
            if (others.isNotEmpty()) {
                item(key = "more") {
                    ShelfTitle("More by $artist") { ui.open(Page.ArtistDetail(artist)) }
                    AlbumShelf(others)
                }
            }
        },
    ) {
        if (cover != null) {
            CoverHeader(album.name, album.artist, songCount(album.tracks), cover, album.tracks) { ui.open(Page.ArtistDetail(artist)) }
        } else {
            PlainHeader(album.name, "${album.artist} · ${songCount(album.tracks)}", album.tracks)
        }
    }
    if (menu) TrackMenu(album.tracks, album.name, playlistId = null, onPlay = null) { menu = false }
}

@Composable
private fun ArtistPage(artist: Artist) {
    val library = LocalLibrary.current
    var menu by remember { mutableStateOf(false) }
    val cover = artist.artworkKey
    val ids = remember(artist) { artist.tracks.mapTo(HashSet()) { it.id } }
    val albums = remember(library.tracks, ids) { library.albums.filter { album -> album.tracks.any { it.id in ids } } }
    // The best known songs first.
    val songs = remember(artist) { artist.tracks.sortedByDescending { it.playCount } }
    TrackPage(
        artist.name, songs, cover = cover, onMenu = { menu = true },
        extra = {
            item(key = "albums") {
                ShelfTitle("Albums")
                AlbumShelf(albums)
            }
        },
    ) {
        if (cover != null) CoverHeader(artist.name, "", songCount(artist.tracks), cover, songs) else PlainHeader(artist.name, songCount(artist.tracks), songs)
        ShelfTitle("Songs")
    }
    if (menu) TrackMenu(artist.tracks, artist.name, playlistId = null, onPlay = null) { menu = false }
}

@Composable
private fun PlaylistPage(playlist: Playlist) {
    val library = LocalLibrary.current
    var menu by remember { mutableStateOf(false) }
    ListPage(
        playlist.name, library.tracksIn(playlist), "Tap ⋯ beside a song and choose Add to Playlist.",
        "Playlist", playlist.id, onMenu = { menu = true },
    )
    if (menu) PlaylistMenu(playlist) { menu = false }
}

@Composable
private fun SmartPlaylistPage(playlist: SmartPlaylist) {
    val library = LocalLibrary.current
    var menu by remember { mutableStateOf(false) }
    val all = remember(library.tracks, playlist) { playlist.select(library.tracks, System.currentTimeMillis()) }
    ListPage(playlist.name, all, "No songs match these rules yet.", "Smart Playlist", onMenu = { menu = true })
    if (menu) SmartPlaylistMenu(playlist) { menu = false }
}

@Composable
private fun FolderPage(folder: MusicFolder) {
    val library = LocalLibrary.current
    var menu by remember { mutableStateOf(false) }
    val all = remember(library.tracks, folder) { library.tracksIn(folder) }
    ListPage(folder.name, all, "This folder has no audio files yet. Add some, then rescan it.", folder.displayPath, onMenu = { menu = true })
    if (menu) FolderMenu(folder) { menu = false }
}

// Lists

@Composable
private fun AlbumsPage(importer: Importer) {
    val ui = LocalUi.current
    val library = LocalLibrary.current
    val grid = rememberLazyGridState()
    val columns = gridColumns()
    Frame("Albums", grid.scrolled(), ui::back) {
        LazyVerticalGrid(GridCells.Fixed(columns), Modifier.fillMaxSize(), grid, contentPadding = pagePadding()) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                if (library.tracks.isEmpty()) EmptyLibrary(importer)
                else LargeTitle("Albums", if (library.albums.size == 1) "1 album" else "${library.albums.size} albums")
            }
            itemsIndexed(library.albums, key = { _, album -> album.name }) { i, album ->
                AlbumCell(album, Modifier.gridCell(i, columns)) { ui.open(Page.AlbumDetail(album.name)) }
            }
        }
    }
}

@Composable
private fun ArtistsPage(importer: Importer) {
    val ui = LocalUi.current
    val library = LocalLibrary.current
    val list = rememberLazyListState()
    Frame("Artists", list.scrolled(), ui::back) {
        LazyColumn(Modifier.fillMaxSize(), list, contentPadding = pagePadding()) {
            item(key = "header") {
                if (library.tracks.isEmpty()) EmptyLibrary(importer)
                else LargeTitle("Artists", if (library.artists.size == 1) "1 artist" else "${library.artists.size} artists")
            }
            items(library.artists, key = { it.name }) { artist ->
                EntryRow(artist.name, songCount(artist.tracks), { ui.open(Page.ArtistDetail(artist.name)) }) {
                    Cover(artist.artworkKey, Modifier.size(52.dp), corner = 26.dp)
                }
            }
        }
    }
}

@Composable
private fun PlaylistsPage() {
    val ui = LocalUi.current
    val library = LocalLibrary.current
    val list = rememberLazyListState()
    var menuPlaylist by remember { mutableStateOf<Playlist?>(null) }
    var menuSmart by remember { mutableStateOf<SmartPlaylist?>(null) }
    val create = {
        val playlist = library.createPlaylist()
        ui.open(Page.PlaylistDetail(playlist.id))
        ui.renamingPlaylist = playlist.id
    }
    Frame("Playlists", list.scrolled(), ui::back, actions = { RoundKey(Icons.Rounded.Add, "New playlist", create) }) {
        LazyColumn(Modifier.fillMaxSize(), list, contentPadding = pagePadding()) {
            item { LargeTitle("Playlists") }
            item { EntryRow("New Playlist…", null, create) { IconTile(Icons.Rounded.Add) } }
            item { EntryRow("Favourites", songCount(library.favourites), { ui.open(Page.Favourites) }) { IconTile(Icons.Rounded.Favorite) } }
            items(library.playlists, key = { it.id }) { playlist ->
                val tracks = library.tracksIn(playlist)
                EntryRow(playlist.name, songCount(tracks), { ui.open(Page.PlaylistDetail(playlist.id)) }, { menuPlaylist = playlist }) {
                    Cover(artwork(tracks), Modifier.size(52.dp))
                }
            }
            item { ShelfTitle("Smart Playlists") }
            item { EntryRow("New Smart Playlist…", null, { ui.editingSmartPlaylist = SmartPlaylist(newId(), "") }) { IconTile(Icons.Rounded.Add) } }
            items(library.smartPlaylists, key = { it.id }) { playlist ->
                EntryRow(playlist.name, "Updates itself", { ui.open(Page.SmartDetail(playlist.id)) }, { menuSmart = playlist }) {
                    IconTile(Icons.Rounded.AutoAwesome)
                }
            }
        }
    }
    menuPlaylist?.let { playlist -> PlaylistMenu(playlist) { menuPlaylist = null } }
    menuSmart?.let { playlist -> SmartPlaylistMenu(playlist) { menuSmart = null } }
}

@Composable
private fun FoldersPage(importer: Importer) {
    val ui = LocalUi.current
    val library = LocalLibrary.current
    val list = rememberLazyListState()
    var menu by remember { mutableStateOf<MusicFolder?>(null) }
    Frame("Folders", list.scrolled(), ui::back, actions = { RoundKey(Icons.Rounded.CreateNewFolder, "Add folder", importer.addFolder) }) {
        LazyColumn(Modifier.fillMaxSize(), list, contentPadding = pagePadding()) {
            item { LargeTitle("Folders") }
            item { EntryRow("Add Folder…", null, importer.addFolder) { IconTile(Icons.Rounded.Add) } }
            items(library.folders, key = { it.id }) { folder ->
                EntryRow(folder.name, folder.displayPath, { ui.open(Page.FolderDetail(folder.id)) }, { menu = folder }) { IconTile(Icons.Rounded.Folder) }
            }
        }
    }
    menu?.let { folder -> FolderMenu(folder) { menu = null } }
}

@Composable
private fun EntryRow(
    title: String,
    subtitle: String?,
    onClick: () -> Unit,
    onMenu: (() -> Unit)? = null,
    picture: @Composable () -> Unit,
) {
    val pal = LocalPalette.current
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(start = 20.dp, end = 8.dp).height(68.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        picture()
        Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
            Text(title, style = pal.list.copy(fontWeight = FontWeight.Medium), color = pal.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (subtitle != null) Text(subtitle, style = pal.caption, color = pal.secondaryText, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (onMenu != null) IconKey(Icons.Rounded.MoreHoriz, "Options for $title", onMenu, tint = pal.secondaryText, size = 20.dp)
    }
}

@Composable
private fun IconTile(icon: ImageVector) {
    val pal = LocalPalette.current
    Box(Modifier.size(52.dp).clip(RoundedCornerShape(10.dp)).background(pal.fill), contentAlignment = Alignment.Center) {
        Icon(icon, null, Modifier.size(25.dp), tint = pal.text)
    }
}

// Year in Music

@Composable
private fun YearPage() {
    val app = LocalApp.current
    val ui = LocalUi.current
    val library = LocalLibrary.current
    val pal = LocalPalette.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val list = rememberLazyListState()
    val thisYear = remember { Calendar.getInstance().get(Calendar.YEAR) }
    var year by rememberSaveable { mutableStateOf(thisYear) }
    val stats by produceState<YearInMusic?>(null, year, library.tracks) { value = library.yearInMusic(year) }
    Frame("$year in Music", list.scrolled(), ui::back, actions = {
        IconKey(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, "Previous year", { year-- }, size = 28.dp)
        IconKey(Icons.AutoMirrored.Rounded.KeyboardArrowRight, "Next year", { year++ }, enabled = year < thisYear, size = 28.dp)
    }) {
        LazyColumn(Modifier.fillMaxSize(), list, contentPadding = pagePadding()) {
            val shown = stats?.takeIf { it.year == year }
            item { LargeTitle("$year in Music", shown?.takeIf { it.plays > 0 }?.let { "${it.minutes} minutes · ${it.plays} plays" }) }
            if (shown == null) return@LazyColumn
            if (shown.plays == 0) {
                item {
                    Text(
                        "Nothing played in $year yet. A song counts once you've heard half of it.",
                        Modifier.padding(horizontal = 20.dp), style = pal.list, color = pal.secondaryText,
                    )
                }
                return@LazyColumn
            }
            item {
                Column(Modifier.padding(horizontal = 20.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    YearCard("By Month") { MonthBars(shown.months) }
                    YearCard("Top Songs") { Ranking(shown.songs.map { (track, count) -> "${track.title} — ${track.artist}" to count }) }
                    YearCard("Top Artists") { Ranking(shown.artists) }
                    YearCard("Top Albums") { Ranking(shown.albums) }
                    KeyButton("Share as a Picture", {
                        scope.launch { runCatching { context.startActivity(app.cards.year(shown, pal.cardStyle())) } }
                    }, Modifier.fillMaxWidth().height(48.dp), Icons.Rounded.Share, strong = true)
                }
            }
        }
    }
}

@Composable
private fun YearCard(title: String, content: @Composable () -> Unit) {
    val pal = LocalPalette.current
    Column(
        Modifier.fillMaxWidth().card(20.dp).padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(title, style = pal.title)
        content()
    }
}

@Composable
private fun MonthBars(months: List<Int>) {
    val pal = LocalPalette.current
    val top = months.max().coerceAtLeast(1)
    Row(Modifier.fillMaxWidth().height(110.dp), horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.Bottom) {
        months.forEachIndexed { i, count ->
            Column(
                Modifier.weight(1f).semantics(mergeDescendants = true) { contentDescription = "Month ${i + 1}: $count plays" },
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Spacer(
                    Modifier.fillMaxWidth().height((3 + 80 * count / top).dp)
                        .background(if (count > 0) pal.accent else pal.fill, RoundedCornerShape(4.dp))
                )
                Text("JFMAMJJASOND".substring(i, i + 1), style = pal.caption.copy(fontSize = pal.sp(11)), color = pal.secondaryText)
            }
        }
    }
}

@Composable
private fun Ranking(rows: List<Pair<String, Int>>) {
    val pal = LocalPalette.current
    rows.forEachIndexed { i, (name, count) ->
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("${i + 1}", Modifier.width(28.dp), style = pal.list.copy(fontWeight = FontWeight.Bold), color = pal.secondaryText)
            Text(name, Modifier.weight(1f), style = pal.list, color = pal.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(if (count == 1) "1 play" else "$count plays", Modifier.padding(start = 8.dp), style = pal.caption, color = pal.secondaryText)
        }
    }
}

// Empty states

@Composable
fun EmptyLibrary(importer: Importer) {
    Message("No Music Yet", "Add a folder of music. New songs in it are picked up automatically.") {
        KeyButton("Add Folder", importer.addFolder, icon = Icons.Rounded.CreateNewFolder, strong = true)
        KeyButton("Add Files", importer.addFiles, icon = Icons.Rounded.Add)
    }
}

@Composable
fun Message(title: String, text: String, buttons: @Composable () -> Unit = {}) {
    val pal = LocalPalette.current
    Column(
        Modifier.fillMaxSize().padding(32.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(Icons.Rounded.LibraryMusic, null, Modifier.size(54.dp), tint = pal.secondaryText)
        Text(title, style = pal.title)
        Text(text, style = pal.list.copy(textAlign = TextAlign.Center), color = pal.secondaryText)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { buttons() }
    }
}

// Menus

@Composable
private fun FolderMenu(folder: MusicFolder, onDismiss: () -> Unit) {
    val library = LocalLibrary.current
    val player = LocalPlayer.current
    val ui = LocalUi.current
    fun remove(withSongs: Boolean) {
        ui.leave(Page.FolderDetail(folder.id))
        library.removeFolder(folder, withSongs)
        onDismiss()
    }
    MenuSheet(folder.name, onDismiss) {
        MenuRow(Icons.Rounded.PlayArrow, "Play") { player.playInOrder(library.tracksIn(folder)); onDismiss() }
        MenuRow(Icons.Rounded.Shuffle, "Shuffle") { player.playShuffled(library.tracksIn(folder)); onDismiss() }
        MenuRow(Icons.Rounded.Refresh, "Rescan Folder") { library.rescanFolder(folder); onDismiss() }
        MenuRow(Icons.Rounded.Delete, "Remove Folder") { remove(withSongs = false) }
        MenuRow(Icons.Rounded.Delete, "Remove Folder and Its Songs") { remove(withSongs = true) }
    }
}

@Composable
private fun SmartPlaylistMenu(playlist: SmartPlaylist, onDismiss: () -> Unit) {
    val library = LocalLibrary.current
    val ui = LocalUi.current
    MenuSheet(playlist.name, onDismiss) {
        MenuRow(Icons.Rounded.Edit, "Edit Rules") { ui.editingSmartPlaylist = playlist; onDismiss() }
        MenuRow(Icons.Rounded.Delete, "Delete Playlist") {
            ui.leave(Page.SmartDetail(playlist.id))
            library.deleteSmartPlaylist(playlist.id)
            onDismiss()
        }
    }
}

@Composable
private fun PlaylistMenu(playlist: Playlist, onDismiss: () -> Unit) {
    val library = LocalLibrary.current
    val ui = LocalUi.current
    MenuSheet(playlist.name, onDismiss) {
        MenuRow(Icons.Rounded.Edit, "Rename") { ui.renamingPlaylist = playlist.id; onDismiss() }
        MenuRow(Icons.Rounded.Delete, "Delete Playlist") {
            ui.leave(Page.PlaylistDetail(playlist.id))
            library.deletePlaylist(playlist.id)
            onDismiss()
        }
    }
}
