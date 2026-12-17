package com.sachinth19.cadence.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RemoveCircleOutline
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.sachinth19.cadence.data.SortField
import com.sachinth19.cadence.data.Track
import com.sachinth19.cadence.data.formatTime
import com.sachinth19.cadence.data.matching
import com.sachinth19.cadence.data.splitArtists
import java.text.DateFormat
import java.util.Date
import kotlin.math.abs
import kotlin.math.sign
import kotlinx.coroutines.launch

/**
 * A page of songs. Tap plays, long-press selects, ⋯ opens the menu. With [cover] the page starts with
 * that picture behind the status bar and takes its colour. [onMenu] adds ⋯ for the whole list.
 */
@Composable
fun TrackPage(
    title: String,
    tracks: List<Track>,
    emptyMessage: String = "Nothing here yet.",
    playlistId: String? = null,
    showFormats: Boolean = false,
    numbered: Boolean = false,
    defaultSort: SortField? = null,
    cover: String? = null,
    onMenu: (() -> Unit)? = null,
    extra: LazyListScope.() -> Unit = {},
    header: @Composable () -> Unit,
) {
    val tint = if (cover != null) coverTint(cover) else LocalPalette.current
    ProvidePalette(tint) {
        TrackPageContent(title, tracks, emptyMessage, playlistId, showFormats, numbered, defaultSort, cover != null, onMenu, extra, header)
    }
}

@Composable
private fun TrackPageContent(
    title: String,
    tracks: List<Track>,
    emptyMessage: String,
    playlistId: String?,
    showFormats: Boolean,
    numbered: Boolean,
    defaultSort: SortField?,
    hasCover: Boolean,
    onMenu: (() -> Unit)?,
    extra: LazyListScope.() -> Unit,
    header: @Composable () -> Unit,
) {
    val ui = LocalUi.current
    val pal = LocalPalette.current
    val player = LocalPlayer.current
    val list = rememberLazyListState()
    var sort by rememberSaveable { mutableStateOf(defaultSort) }
    var descending by rememberSaveable { mutableStateOf(false) }
    var format by rememberSaveable { mutableStateOf<String?>(null) }
    var searching by rememberSaveable { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    var sorting by remember { mutableStateOf(false) }
    var selected by remember { mutableStateOf(emptySet<String>()) }
    var menu by remember { mutableStateOf<List<Track>?>(null) }

    val formats = remember(tracks) { tracks.map { it.format }.distinct().sorted() }
    val activeFormat = format?.takeIf { it in formats }
    val rows = remember(tracks, sort, descending, activeFormat, query) {
        val shown = tracks.matching(query).let { found -> if (activeFormat == null) found else found.filter { it.format == activeFormat } }
        val field = sort
        when {
            field == null -> shown
            descending -> shown.sortedWith(field.comparator.reversed())
            else -> shown.sortedWith(field.comparator)
        }
    }

    BackHandler(searching) {
        searching = false
        query = ""
    }
    BackHandler(selected.isNotEmpty()) { selected = emptySet() }

    Frame(
        title = if (selected.isEmpty()) title else "${selected.size} selected",
        scrolled = if (selected.isEmpty()) list.scrolled(if (hasCover) 260.dp else 56.dp) else ({ 1f }),
        onBack = if (selected.isEmpty()) ui::back else ({ selected = emptySet() }),
        actions = {
            if (selected.isNotEmpty()) {
                RoundKey(Icons.Rounded.MoreHoriz, "Options for selected songs", { menu = rows.filter { it.id in selected } })
            } else {
                if (tracks.isNotEmpty()) {
                    RoundKey(Icons.Rounded.Search, "Search this list", {
                        searching = !searching
                        query = ""
                    })
                    RoundKey(Icons.AutoMirrored.Rounded.Sort, "Sort songs", { sorting = true })
                }
                if (onMenu != null) RoundKey(Icons.Rounded.MoreHoriz, "Options for $title", onMenu)
            }
        },
    ) {
        LazyColumn(Modifier.fillMaxSize().imePadding(), list, contentPadding = pagePadding(underBar = hasCover)) {
            item(key = "header") { Column { header() } }
            if (tracks.isEmpty()) {
                item(key = "empty") {
                    Text(emptyMessage, Modifier.padding(horizontal = 20.dp, vertical = 24.dp), style = pal.list, color = pal.secondaryText)
                }
                return@LazyColumn
            }
            if (searching) {
                item(key = "search") {
                    SearchField(query, "Search this list", Modifier.padding(horizontal = 20.dp, vertical = 8.dp), focused = true) { query = it }
                }
            }
            if (showFormats && formats.size > 1) {
                item(key = "formats") {
                    Segmented(
                        listOf<String?>(null) + formats, activeFormat, { it ?: "All" },
                        Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
                    ) { format = it }
                }
            }
            items(rows, key = { it.id }) { track ->
                SwipeRow(
                    onPlayNext = { player.playNext(listOf(track)) },
                    onQueue = { player.addToQueue(listOf(track)) },
                ) {
                    TrackRow(
                        track = track,
                        sort = sort,
                        numbered = numbered && sort == null,
                        isCurrent = player.current?.id == track.id,
                        isSelected = track.id in selected,
                        onClick = {
                            if (selected.isEmpty()) player.play(rows, track) else selected = selected.toggle(track.id)
                        },
                        onLongClick = { selected = selected.toggle(track.id) },
                        onMenu = { menu = listOf(track) },
                    )
                }
            }
            extra()
        }
    }

    if (sorting) {
        SortMenu(sort, descending, hasOwnOrder = defaultSort == null, { sorting = false }) { field, down ->
            sort = field
            descending = down
        }
    }
    menu?.let { chosen ->
        TrackMenu(
            chosen,
            title = chosen.singleOrNull()?.title ?: "${chosen.size} songs",
            playlistId = playlistId,
            onPlay = chosen.singleOrNull()?.let { track -> { player.play(rows, track) } },
        ) {
            menu = null
            selected = emptySet()
        }
    }
}

/** Tapping the chosen order again turns it around. */
@Composable
private fun SortMenu(
    sort: SortField?,
    descending: Boolean,
    hasOwnOrder: Boolean,
    onDismiss: () -> Unit,
    onSort: (SortField?, Boolean) -> Unit,
) = MenuSheet("Sort", onDismiss) {
    if (hasOwnOrder) {
        MenuRow(if (sort == null) Icons.Rounded.Check else null, "Default order") {
            onSort(null, false)
            onDismiss()
        }
    }
    for (field in SortField.entries) {
        val active = sort == field
        val icon = if (!active) null else if (descending) Icons.Rounded.ArrowDownward else Icons.Rounded.ArrowUpward
        MenuRow(icon, field.title) {
            // Most plays and newest songs are the useful end of these.
            onSort(field, if (active) !descending else field == SortField.Plays || field == SortField.Added)
            onDismiss()
        }
    }
}

/** Swipe right to play the song next, left to add it to the end of the queue. */
@Composable
private fun SwipeRow(onPlayNext: () -> Unit, onQueue: () -> Unit, content: @Composable () -> Unit) {
    val pal = LocalPalette.current
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    val offset = remember { Animatable(0f) }
    val playNext by rememberUpdatedState(onPlayNext)
    val queue by rememberUpdatedState(onQueue)
    val trigger = with(LocalDensity.current) { 88.dp.toPx() }
    Box(
        Modifier.pointerInput(Unit) {
            var position = 0f
            detectHorizontalDragGestures(
                onDragStart = { position = 0f },
                onDragEnd = {
                    if (position >= trigger) playNext() else if (position <= -trigger) queue()
                    scope.launch { offset.animateTo(0f) }
                },
                onDragCancel = { scope.launch { offset.animateTo(0f) } },
            ) { event, amount ->
                event.consume()
                val before = abs(position) >= trigger
                position = (position + amount).coerceIn(-trigger * 1.3f, trigger * 1.3f)
                if (!before && abs(position) >= trigger) haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                val target = position
                scope.launch { offset.snapTo(target) }
            }
        }
    ) {
        val moved by remember { derivedStateOf { sign(offset.value).toInt() } }
        if (moved != 0) {
            Row(
                Modifier.matchParentSize().background(pal.fill).padding(horizontal = 20.dp),
                horizontalArrangement = if (moved > 0) Arrangement.Start else Arrangement.End,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(if (moved > 0) "Play next" else "Add to queue", style = pal.list.copy(fontWeight = FontWeight.SemiBold), color = pal.text)
            }
        }
        Box(
            Modifier
                .graphicsLayer { translationX = offset.value }
                .background(if (moved != 0) pal.background else Color.Transparent)
        ) { content() }
    }
}

private fun Set<String>.toggle(id: String) = if (id in this) this - id else this + id

@Composable
private fun TrackRow(
    track: Track,
    sort: SortField?,
    numbered: Boolean,
    isCurrent: Boolean,
    isSelected: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onMenu: () -> Unit,
) {
    val pal = LocalPalette.current
    Row(
        Modifier
            .fillMaxWidth()
            .background(if (isSelected) pal.fill else Color.Transparent)
            .combinedClickable(onLongClick = onLongClick, onClick = onClick)
            .padding(start = 20.dp, end = 8.dp)
            .heightIn(min = if (numbered) 56.dp else 62.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(if (numbered) 28.dp else 48.dp), contentAlignment = Alignment.Center) {
            if (!numbered) Cover(track.artworkKey, Modifier.fillMaxSize())
            val badge = when {
                isSelected -> Icons.Rounded.CheckCircle
                isCurrent -> Icons.Rounded.GraphicEq
                else -> null
            }
            if (badge != null) {
                Box(
                    Modifier.fillMaxSize().clip(RoundedCornerShape(8.dp)).background(Color.Black.copy(alpha = if (numbered) 0f else 0.5f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(badge, if (isSelected) "Selected" else "Playing", Modifier.size(22.dp), tint = if (numbered) pal.accent else Color.White)
                }
            } else if (numbered) {
                Text(if (track.trackNumber > 0) "${track.trackNumber}" else "–", style = pal.list, color = pal.secondaryText, maxLines = 1)
            }
        }
        Column(Modifier.weight(1f).padding(horizontal = 12.dp, vertical = 8.dp)) {
            Text(
                track.title,
                style = pal.list.copy(fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Medium),
                color = if (isCurrent) pal.accent else pal.text,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            Text(track.artist, style = pal.caption, color = pal.secondaryText, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Text(detail(track, sort), style = pal.caption, color = pal.secondaryText, maxLines = 1)
        IconKey(Icons.Rounded.MoreHoriz, "Options for ${track.title}", onMenu, tint = pal.secondaryText, size = 20.dp)
    }
}

/** The value on the right follows the chosen order; otherwise it is the length. */
private fun detail(track: Track, sort: SortField?): String = when (sort) {
    SortField.Plays -> if (track.playCount == 1) "1 play" else "${track.playCount} plays"
    SortField.Added -> if (track.dateAdded > 0) DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(track.dateAdded)) else ""
    SortField.Format -> track.format
    else -> formatTime(track.duration)
}

// Menus

/** Actions for one or more songs, an album or a whole folder. */
@Composable
fun TrackMenu(
    tracks: List<Track>,
    title: String,
    playlistId: String?,
    onPlay: (() -> Unit)?,
    onDismiss: () -> Unit,
) {
    val player = LocalPlayer.current
    val library = LocalLibrary.current
    val ui = LocalUi.current
    var choosingPlaylist by remember { mutableStateOf(false) }
    val ids = tracks.map { it.id }

    val single = tracks.singleOrNull()

    MenuSheet(if (choosingPlaylist) "Add to Playlist" else title, onDismiss) {
        if (choosingPlaylist) {
            MenuRow(Icons.Rounded.Add, "New Playlist") {
                val playlist = library.createPlaylist(ids)
                onDismiss()
                ui.open(Page.PlaylistDetail(playlist.id))
                ui.renamingPlaylist = playlist.id
            }
            for (playlist in library.playlists.filter { it.id != playlistId }) {
                MenuRow(Icons.AutoMirrored.Rounded.QueueMusic, playlist.name) {
                    library.addToPlaylist(playlist.id, ids)
                    onDismiss()
                }
            }
            return@MenuSheet
        }
        MenuRow(Icons.Rounded.PlayArrow, "Play") {
            if (onPlay != null) onPlay() else player.play(tracks)
            onDismiss()
        }
        if (tracks.size > 1) {
            MenuRow(Icons.Rounded.Shuffle, "Shuffle") { player.playShuffled(tracks); onDismiss() }
        }
        MenuRow(Icons.AutoMirrored.Rounded.PlaylistPlay, "Play Next") { player.playNext(tracks); onDismiss() }
        MenuRow(Icons.AutoMirrored.Rounded.QueueMusic, "Add to Queue") { player.addToQueue(tracks); onDismiss() }
        MenuRow(Icons.AutoMirrored.Rounded.PlaylistAdd, "Add to Playlist…") { choosingPlaylist = true }
        val favourite = ids.all(library::isFavourite)
        MenuRow(
            if (favourite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
            if (favourite) "Remove from Favourites" else "Add to Favourites",
        ) { library.toggleFavourite(ids.toSet()); onDismiss() }
        if (single != null) {
            MenuRow(Icons.Rounded.Album, "Go to Album") {
                ui.open(Page.AlbumDetail(single.album))
                onDismiss()
            }
            MenuRow(Icons.Rounded.Person, "Go to Artist") {
                ui.open(Page.ArtistDetail(splitArtists(single.artist).first()))
                onDismiss()
            }
            MenuRow(Icons.Rounded.Edit, "Edit Details") { ui.editingTrack = single; onDismiss() }
        }
        if (playlistId != null) {
            MenuRow(Icons.Rounded.RemoveCircleOutline, "Remove from Playlist") {
                library.removeFromPlaylist(playlistId, ids.toSet())
                onDismiss()
            }
        }
        MenuRow(Icons.Rounded.Delete, "Remove from Library") {
            library.removeFromLibrary(ids.toSet())
            onDismiss()
        }
    }
}

@Composable
fun MenuSheet(title: String, onDismiss: () -> Unit, content: @Composable () -> Unit) {
    val app = LocalUi.current
    val system = isSystemInDarkTheme()
    val dark = if (app.theme == AppTheme.Automatic) system else app.theme == AppTheme.Dark
    // Panels keep the theme's own colours, also when opened from a page tinted by a cover.
    val pal = remember(dark, app.accent) { Palette.of(dark, app.accent.color) }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        containerColor = pal.sheet,
        contentColor = pal.text,
    ) {
        ProvidePalette(pal) {
            Column(Modifier.verticalScroll(rememberScrollState()).navigationBarsPadding().padding(bottom = 12.dp)) {
                Text(
                    title, Modifier.padding(start = 24.dp, end = 24.dp, bottom = 10.dp),
                    style = pal.title, maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
                content()
            }
        }
    }
}

/** A row of a panel. Without an [icon] its place stays free. */
@Composable
fun MenuRow(icon: ImageVector?, text: String, onClick: () -> Unit) {
    val pal = LocalPalette.current
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 24.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(23.dp)) { if (icon != null) Icon(icon, null, Modifier.fillMaxSize(), tint = pal.text) }
        HSpace(16.dp)
        Text(text, style = pal.list, color = pal.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}
