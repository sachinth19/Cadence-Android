package com.sachinth19.cadence.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Album
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.HourglassEmpty
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.Whatshot
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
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
import com.sachinth19.cadence.data.formatTime
import com.sachinth19.cadence.data.matching
import com.sachinth19.cadence.data.newId
import kotlinx.coroutines.launch
import java.util.Calendar

// Sidebar

@Composable
fun Sidebar(importer: Importer, onOpen: (Page) -> Unit) {
    val ui = LocalUi.current
    val pal = LocalPalette.current
    val library = LocalLibrary.current
    var menuFolder by remember { mutableStateOf<MusicFolder?>(null) }
    var menuSmart by remember { mutableStateOf<SmartPlaylist?>(null) }
    var menuPlaylist by remember { mutableStateOf<Playlist?>(null) }

    Column(Modifier.fillMaxSize()) {
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(vertical = 12.dp)) {
            item { SidebarHeader("Library") }
            item { SidebarRow(Icons.Filled.MusicNote, "Songs", ui.page == Page.Songs) { onOpen(Page.Songs) } }
            item { SidebarRow(Icons.Filled.Album, "Albums", ui.page == Page.Albums || ui.page is Page.AlbumDetail) { onOpen(Page.Albums) } }
            item { SidebarRow(Icons.Filled.Person, "Artists", ui.page == Page.Artists || ui.page is Page.ArtistDetail) { onOpen(Page.Artists) } }
            item { SidebarRow(Icons.Filled.Favorite, "Favourites", ui.page == Page.Favourites) { onOpen(Page.Favourites) } }
            item { SidebarRow(Icons.Filled.History, "Recently Played", ui.page == Page.RecentlyPlayed) { onOpen(Page.RecentlyPlayed) } }
            item { SidebarRow(Icons.Filled.Whatshot, "Most Played", ui.page == Page.MostPlayed) { onOpen(Page.MostPlayed) } }
            item { SidebarRow(Icons.Filled.HourglassEmpty, "Least Played", ui.page == Page.LeastPlayed) { onOpen(Page.LeastPlayed) } }
            item { SidebarRow(Icons.Filled.ContentCopy, "Duplicates", ui.page == Page.Duplicates) { onOpen(Page.Duplicates) } }
            item { SidebarRow(Icons.Filled.CalendarMonth, "Year in Music", ui.page == Page.Year) { onOpen(Page.Year) } }
            item { SidebarHeader("Smart Playlists") }
            items(library.smartPlaylists, key = { it.id }) { playlist ->
                val page = Page.SmartDetail(playlist.id)
                SidebarRow(Icons.Filled.AutoAwesome, playlist.name, ui.page == page, { menuSmart = playlist }) { onOpen(page) }
            }
            item {
                SidebarRow(Icons.Filled.Add, "New Smart Playlist", false) {
                    ui.editingSmartPlaylist = SmartPlaylist(newId(), "")
                }
            }
            item { SidebarHeader(if (pal.isRetro) "Mixtapes" else "Playlists") }
            items(library.playlists, key = { it.id }) { playlist ->
                val page = Page.PlaylistDetail(playlist.id)
                SidebarRow(Icons.AutoMirrored.Filled.QueueMusic, playlist.name, ui.page == page, { menuPlaylist = playlist }) { onOpen(page) }
            }
            item { SidebarHeader("Folders") }
            items(library.folders, key = { it.id }) { folder ->
                val page = Page.FolderDetail(folder.id)
                SidebarRow(Icons.Filled.Folder, folder.name, ui.page == page, { menuFolder = folder }) { onOpen(page) }
            }
        }
        Spacer(Modifier.fillMaxWidth().height(1.dp).background(pal.text.copy(alpha = 0.12f)))
        SidebarRow(Icons.Filled.Settings, "Settings", false) { ui.showSettings = true }
        FlowRow(
            Modifier.padding(12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            KeyButton(if (pal.isRetro) "Mixtape" else "Playlist", {
                val playlist = library.createPlaylist()
                onOpen(Page.PlaylistDetail(playlist.id))
                ui.renamingPlaylist = playlist.id
            }, icon = Icons.Filled.Add)
            KeyButton("Folder", importer.addFolder, icon = Icons.Filled.CreateNewFolder)
            KeyButton("Files", importer.addFiles, icon = Icons.Filled.Add)
        }
    }

    menuFolder?.let { folder -> FolderMenu(folder) { menuFolder = null } }
    menuSmart?.let { playlist -> SmartPlaylistMenu(playlist) { menuSmart = null } }
    menuPlaylist?.let { playlist -> PlaylistMenu(playlist) { menuPlaylist = null } }
}

@Composable
private fun SidebarHeader(text: String) =
    SectionLabel(text, Modifier.padding(start = 20.dp, top = 16.dp, bottom = 6.dp))

@Composable
private fun SidebarRow(
    icon: ImageVector,
    text: String,
    selected: Boolean,
    onMenu: (() -> Unit)? = null,
    onClick: () -> Unit,
) {
    val pal = LocalPalette.current
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(if (selected) pal.accent.copy(alpha = 0.18f) else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(start = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, Modifier.padding(vertical = 12.dp).size(20.dp), tint = pal.accent)
        HSpace(12.dp)
        Text(text, Modifier.weight(1f), style = pal.list, color = pal.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (onMenu != null) IconKey(Icons.Filled.MoreVert, "Options for $text", onMenu, tint = pal.secondaryText, size = 18.dp)
    }
}

// Pages

@Composable
fun LibraryPage(page: Page, importer: Importer) {
    val library = LocalLibrary.current
    if (!library.isLoaded) return
    when (page) {
        Page.Songs -> SongsPage(importer)
        Page.Albums -> AlbumsPage(importer)
        Page.Artists -> ArtistsPage(importer)
        Page.Favourites -> SmartPage(
            page, "Favourites", songCount(library.favourites), library.favourites,
            "Tap the heart in the player, or ⋮ beside a song.",
        )
        Page.Year -> YearPage()
        Page.RecentlyPlayed -> SmartPage(
            page, "Recently Played", "Your last 100 songs, newest first.", library.recentlyPlayed,
            "Songs appear here once you've listened to at least half of them.",
        )
        Page.MostPlayed -> SmartPage(
            page, "Most Played", "Your top 100 songs by play count.", library.mostPlayed,
            "Play some music and your favourites will show up here.",
        )
        Page.LeastPlayed -> SmartPage(
            page, "Least Played", "Never-played songs first, then the rarely played.", library.leastPlayed,
            "Your library is empty.",
        )
        Page.Duplicates -> SmartPage(
            page, "Duplicates", "Same title and artist, within 2 seconds in length.", library.duplicates,
            "No duplicate songs found.",
        )
        is Page.AlbumDetail -> library.albums.firstOrNull { it.name == page.name }
            ?.let { AlbumPage(page, it) } ?: Message("Album Not Found", "It may have been removed.")
        is Page.ArtistDetail -> library.artists.firstOrNull { it.name.equals(page.name, ignoreCase = true) }
            ?.let { ArtistPage(page, it) } ?: Message("Artist Not Found", "Their songs may have been removed.")
        is Page.SmartDetail -> library.smartPlaylist(page.id)
            ?.let { SmartPlaylistPage(page, it) } ?: Message("Playlist Not Found", "It may have been deleted.")
        is Page.PlaylistDetail -> library.playlist(page.id)
            ?.let { PlaylistPage(page, it) } ?: Message("Playlist Not Found", "It may have been deleted.")
        is Page.FolderDetail -> library.folder(page.id)
            ?.let { FolderPage(page, it) } ?: Message("Folder Not Found", "It may have been removed.")
    }
}

@Composable
private fun SongsPage(importer: Importer) {
    val ui = LocalUi.current
    val library = LocalLibrary.current
    if (library.tracks.isEmpty()) {
        EmptyLibrary(importer)
        return
    }
    val tracks = remember(library.tracks, ui.search) { library.defaultOrder.matching(ui.search) }
    TrackList(Page.Songs, tracks, showFormats = true, defaultSort = SortField.Artist) {
        PageHeader("Songs", songCount(tracks), tracks)
    }
}

@Composable
private fun SmartPage(page: Page, title: String, subtitle: String, tracks: List<Track>, empty: String) {
    val ui = LocalUi.current
    val shown = remember(tracks, ui.search) { tracks.matching(ui.search) }
    TrackList(page, shown, emptyMessage = empty) { PageHeader(title, subtitle, shown) }
}

@Composable
private fun PlaylistPage(page: Page, playlist: Playlist) {
    val ui = LocalUi.current
    val library = LocalLibrary.current
    val pal = LocalPalette.current
    val all = library.tracksIn(playlist)
    TrackList(
        page, all.matching(ui.search), playlistId = playlist.id,
        emptyMessage = "Tap ⋮ beside a song and choose Add to Playlist.",
    ) {
        PageHeader(playlist.name, songCount(all), all, handwritten = true) {
            KeyButton(pal.label("Rename"), { ui.renamingPlaylist = playlist.id }, icon = Icons.Filled.Edit)
        }
    }
}

@Composable
private fun SmartPlaylistPage(page: Page, playlist: SmartPlaylist) {
    val ui = LocalUi.current
    val library = LocalLibrary.current
    val pal = LocalPalette.current
    val all = remember(library.tracks, playlist) { playlist.select(library.tracks, System.currentTimeMillis()) }
    TrackList(page, all.matching(ui.search), emptyMessage = "No songs match these rules yet.") {
        PageHeader(playlist.name, songCount(all), all, handwritten = true) {
            KeyButton(pal.label("Edit Rules"), { ui.editingSmartPlaylist = playlist }, icon = Icons.Filled.Edit)
        }
    }
}

@Composable
private fun FolderPage(page: Page, folder: MusicFolder) {
    val ui = LocalUi.current
    val library = LocalLibrary.current
    val pal = LocalPalette.current
    val all = remember(library.tracks, folder) { library.tracksIn(folder) }
    TrackList(
        page, all.matching(ui.search),
        emptyMessage = "This folder has no audio files yet. Add some, then tap Rescan.",
    ) {
        PageHeader(folder.name, "${songCount(all)}\n${folder.displayPath}", all, handwritten = true) {
            KeyButton(
                pal.label("Rescan"), { library.rescanFolder(folder) },
                icon = Icons.Filled.Refresh, enabled = library.importStatus == null,
            )
        }
    }
}

@Composable
private fun AlbumPage(page: Page, album: Album) {
    val pal = LocalPalette.current
    TrackList(page, album.tracks) {
        Row(Modifier.padding(start = 16.dp, top = 12.dp, end = 16.dp), verticalAlignment = Alignment.Bottom) {
            Cover(album.artworkKey, Modifier.size(120.dp), pixels = 400, corner = 8.dp)
            HSpace(16.dp)
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(pal.title(album.name), style = pal.heading, maxLines = 3, overflow = TextOverflow.Ellipsis)
                Text(album.artist, style = if (pal.isRetro) Retro.handwriting(17f) else pal.list, color = pal.secondaryText)
                Counter(songCount(album.tracks))
            }
        }
        PlayButtons(album.tracks)
    }
}

private fun songCount(tracks: List<Track>): String {
    val count = if (tracks.size == 1) "1 song" else "${tracks.size} songs"
    return "$count · ${formatTime(tracks.sumOf { it.duration })}"
}

@Composable
private fun Counter(text: String) {
    val pal = LocalPalette.current
    if (pal.isRetro) {
        Text(text.uppercase(), style = Retro.lcd(11f).glow(Retro.lcdGreen.copy(alpha = 0.8f), 2f))
    } else {
        Text(text, style = pal.caption, color = pal.secondaryText)
    }
}

@Composable
private fun PageHeader(
    title: String,
    subtitle: String,
    tracks: List<Track>,
    handwritten: Boolean = false,
    extra: @Composable () -> Unit = {},
) {
    val pal = LocalPalette.current
    Column(Modifier.padding(start = 16.dp, top = 12.dp, end = 16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        if (handwritten && pal.isRetro) {
            Text(title, style = Retro.handwriting(28f), color = Retro.cream, maxLines = 2, overflow = TextOverflow.Ellipsis)
        } else {
            Text(pal.title(title), style = pal.heading, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        Counter(subtitle)
    }
    PlayButtons(tracks, extra)
}

@Composable
private fun PlayButtons(tracks: List<Track>, extra: @Composable () -> Unit = {}) {
    val player = LocalPlayer.current
    FlowRow(
        Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        KeyButton("Play", { player.playInOrder(tracks) }, icon = Icons.Filled.PlayArrow, enabled = tracks.isNotEmpty())
        KeyButton("Shuffle", { player.playShuffled(tracks) }, icon = Icons.Filled.Shuffle, enabled = tracks.isNotEmpty())
        extra()
    }
}

// Artists

@Composable
private fun ArtistsPage(importer: Importer) {
    val ui = LocalUi.current
    val library = LocalLibrary.current
    val pal = LocalPalette.current
    if (library.tracks.isEmpty()) {
        EmptyLibrary(importer)
        return
    }
    val query = ui.search.trim()
    val artists = library.artists.filter { query.isEmpty() || it.name.contains(query, ignoreCase = true) }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 12.dp)) {
        item(key = "header") {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(pal.title(if (pal.isTerminal) "artists" else "Artists"), style = pal.heading)
                Counter(if (artists.size == 1) "1 artist" else "${artists.size} artists")
            }
        }
        items(artists, key = { it.name }) { artist ->
            Row(
                Modifier.fillMaxWidth().clickable { ui.open(Page.ArtistDetail(artist.name)) }.padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Cover(artist.artworkKey, Modifier.size(48.dp), corner = if (pal.isTerminal) 0.dp else 24.dp)
                HSpace(14.dp)
                Column {
                    Text(artist.name, style = pal.list, color = pal.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(songCount(artist.tracks), style = pal.caption, color = pal.secondaryText)
                }
            }
        }
    }
}

@Composable
private fun ArtistPage(page: Page, artist: Artist) {
    val ui = LocalUi.current
    TrackList(page, artist.tracks.matching(ui.search)) { PageHeader(artist.name, songCount(artist.tracks), artist.tracks) }
}

// Year in Music

@Composable
private fun YearPage() {
    val app = LocalApp.current
    val library = LocalLibrary.current
    val pal = LocalPalette.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val thisYear = remember { Calendar.getInstance().get(Calendar.YEAR) }
    var year by remember { mutableStateOf(thisYear) }
    val stats by produceState<YearInMusic?>(null, year, library.tracks) { value = library.yearInMusic(year) }
    val shown = stats?.takeIf { it.year == year } ?: return
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(18.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(pal.title("$year in Music"), Modifier.weight(1f), style = pal.heading, maxLines = 1)
            IconKey(Icons.AutoMirrored.Filled.KeyboardArrowLeft, "Previous year", { year-- })
            IconKey(Icons.AutoMirrored.Filled.KeyboardArrowRight, "Next year", { year++ }, enabled = year < thisYear)
        }
        if (shown.plays == 0) {
            Text("Nothing played in $year yet. A song counts once you've heard half of it.", style = pal.list, color = pal.secondaryText)
        } else {
            Counter("${shown.minutes} minutes · ${shown.plays} plays")
            MonthBars(shown.months)
            Ranking("Songs", shown.songs.map { (track, count) -> "${track.title} — ${track.artist}" to count })
            Ranking("Artists", shown.artists)
            Ranking("Albums", shown.albums)
            KeyButton("Share as a Picture", {
                scope.launch { runCatching { context.startActivity(app.cards.year(shown, pal.cardStyle())) } }
            }, icon = Icons.Filled.Share)
        }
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
                        .background(if (count > 0) pal.accent else pal.text.copy(alpha = 0.15f), RoundedCornerShape(if (pal.isTerminal) 0.dp else 3.dp))
                )
                Text("JFMAMJJASOND".substring(i, i + 1), style = pal.caption, color = pal.secondaryText)
            }
        }
    }
}

@Composable
private fun Ranking(title: String, rows: List<Pair<String, Int>>) {
    val pal = LocalPalette.current
    Section(title) {
        rows.forEachIndexed { i, (name, count) ->
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("${i + 1}", Modifier.width(28.dp), style = pal.list, color = pal.accent)
                Text(name, Modifier.weight(1f), style = pal.list, color = pal.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(if (count == 1) "1 play" else "$count plays", Modifier.padding(start = 8.dp), style = pal.caption, color = pal.numbers)
            }
        }
    }
}

// Albums

@Composable
private fun AlbumsPage(importer: Importer) {
    val ui = LocalUi.current
    val library = LocalLibrary.current
    val pal = LocalPalette.current
    if (library.tracks.isEmpty()) {
        EmptyLibrary(importer)
        return
    }
    val query = ui.search.trim()
    val albums = library.albums.filter {
        query.isEmpty() || it.name.contains(query, ignoreCase = true) || it.artist.contains(query, ignoreCase = true)
    }
    LazyVerticalGrid(
        GridCells.Adaptive(150.dp),
        contentPadding = PaddingValues(16.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        items(albums, key = { it.name }) { album -> AlbumCell(album, pal) { ui.open(Page.AlbumDetail(album.name)) } }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun AlbumCell(album: Album, pal: Palette, onOpen: () -> Unit) {
    var menu by remember { mutableStateOf(false) }
    Column(Modifier.combinedClickable(onLongClick = { menu = true }, onClick = onOpen)) {
        Box(Modifier.fillMaxWidth().aspectRatio(1.08f)) {
            VinylDisc(Modifier.align(Alignment.CenterEnd).fillMaxSize(0.88f).offset(x = 6.dp))
            Cover(album.artworkKey, Modifier.fillMaxSize().padding(end = 14.dp), pixels = 400, corner = if (pal.isRetro) 3.dp else 6.dp)
        }
        Text(
            pal.label(album.name), Modifier.padding(top = 6.dp),
            style = pal.list.copy(fontWeight = FontWeight.Bold), color = pal.text, maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
        Text(album.artist, style = pal.caption, color = pal.secondaryText, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
    if (menu) TrackMenu(album.tracks, album.name, playlistId = null, onPlay = null) { menu = false }
}

// Empty states

@Composable
private fun EmptyLibrary(importer: Importer) {
    val pal = LocalPalette.current
    Message(
        if (pal.isRetro) "No Records Loaded" else "No Music Yet",
        "Add a folder of music. New songs in it are picked up automatically.",
    ) {
        KeyButton("Add Folder", importer.addFolder, icon = Icons.Filled.CreateNewFolder)
        KeyButton("Add Files", importer.addFiles, icon = Icons.Filled.Add)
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
        Icon(Icons.Filled.LibraryMusic, null, Modifier.size(56.dp), tint = pal.secondaryText)
        Text(title, style = pal.list.copy(fontSize = 19.sp, fontWeight = FontWeight.Bold), color = pal.text)
        Text(text, style = pal.list.merge(TextStyle(textAlign = TextAlign.Center)), color = pal.secondaryText)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { buttons() }
    }
}

// Sidebar menus

@Composable
private fun FolderMenu(folder: MusicFolder, onDismiss: () -> Unit) {
    val library = LocalLibrary.current
    val player = LocalPlayer.current
    val ui = LocalUi.current
    fun remove(withSongs: Boolean) {
        if (ui.page == Page.FolderDetail(folder.id)) ui.open(Page.Songs)
        library.removeFolder(folder, withSongs)
        onDismiss()
    }
    MenuSheet(folder.name, onDismiss) {
        MenuRow(Icons.Filled.PlayArrow, "Play") { player.playInOrder(library.tracksIn(folder)); onDismiss() }
        MenuRow(Icons.Filled.Shuffle, "Shuffle") { player.playShuffled(library.tracksIn(folder)); onDismiss() }
        MenuRow(Icons.Filled.Refresh, "Rescan Folder") { library.rescanFolder(folder); onDismiss() }
        MenuRow(Icons.Filled.Delete, "Remove Folder") { remove(withSongs = false) }
        MenuRow(Icons.Filled.Delete, "Remove Folder and Its Songs") { remove(withSongs = true) }
    }
}

@Composable
private fun SmartPlaylistMenu(playlist: SmartPlaylist, onDismiss: () -> Unit) {
    val library = LocalLibrary.current
    val ui = LocalUi.current
    MenuSheet(playlist.name, onDismiss) {
        MenuRow(Icons.Filled.Edit, "Edit Rules") { ui.editingSmartPlaylist = playlist; onDismiss() }
        MenuRow(Icons.Filled.Delete, "Delete Playlist") {
            if (ui.page == Page.SmartDetail(playlist.id)) ui.open(Page.Songs)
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
        MenuRow(Icons.Filled.Edit, "Rename") { ui.renamingPlaylist = playlist.id; onDismiss() }
        MenuRow(Icons.Filled.Delete, "Delete Playlist") {
            if (ui.page == Page.PlaylistDetail(playlist.id)) ui.open(Page.Songs)
            library.deletePlaylist(playlist.id)
            onDismiss()
        }
    }
}
