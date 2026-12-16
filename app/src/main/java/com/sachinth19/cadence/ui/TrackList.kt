package com.sachinth19.cadence.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.automirrored.filled.PlaylistPlay
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.RemoveCircleOutline
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sachinth19.cadence.data.SortField
import com.sachinth19.cadence.data.Track
import com.sachinth19.cadence.data.formatTime
import com.sachinth19.cadence.data.splitArtists
import kotlinx.coroutines.launch
import java.text.DateFormat
import java.util.Date
import kotlin.math.abs
import kotlin.math.sign

/**
 * Songs under a [header]. Rows keep the list's own order until a sort column is tapped.
 * Tap plays, long-press selects, ⋮ opens the menu.
 */
@Composable
fun TrackList(
    page: Page,
    tracks: List<Track>,
    emptyMessage: String = "Nothing here yet.",
    playlistId: String? = null,
    showFormats: Boolean = false,
    defaultSort: SortField? = null,
    header: @Composable () -> Unit,
) = key(page) {
    TrackListContent(tracks, emptyMessage, playlistId, showFormats, defaultSort, header)
}

@Composable
private fun TrackListContent(
    tracks: List<Track>,
    emptyMessage: String,
    playlistId: String?,
    showFormats: Boolean,
    defaultSort: SortField?,
    header: @Composable () -> Unit,
) {
    val player = LocalPlayer.current
    var sort by remember { mutableStateOf(defaultSort) }
    var descending by remember { mutableStateOf(false) }
    var format by remember { mutableStateOf<String?>(null) }
    var selected by remember { mutableStateOf(emptySet<String>()) }
    var menu by remember { mutableStateOf<List<Track>?>(null) }

    val formats = remember(tracks) { tracks.map { it.format }.distinct().sorted() }
    val activeFormat = format?.takeIf { it in formats }
    val rows = remember(tracks, sort, descending, activeFormat) {
        val shown = if (activeFormat == null) tracks else tracks.filter { it.format == activeFormat }
        val field = sort
        when {
            field == null -> shown
            descending -> shown.sortedWith(field.comparator.reversed())
            else -> shown.sortedWith(field.comparator)
        }
    }

    BackHandler(selected.isNotEmpty()) { selected = emptySet() }

    Column(Modifier.fillMaxSize()) {
        if (selected.isNotEmpty()) {
            SelectionBar(
                count = selected.size,
                onMenu = { menu = rows.filter { it.id in selected } },
                onClear = { selected = emptySet() },
            )
        }
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(bottom = 12.dp)) {
            item(key = "header") { Column { header() } }
            if (tracks.isEmpty()) {
                item(key = "empty") {
                    val pal = LocalPalette.current
                    Text(emptyMessage, Modifier.padding(horizontal = 16.dp, vertical = 24.dp), style = pal.list, color = pal.secondaryText)
                }
                return@LazyColumn
            }
            if (showFormats && formats.size > 1) {
                item(key = "formats") {
                    Segmented(
                        listOf<String?>(null) + formats, activeFormat, { it ?: "All" },
                        Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                    ) { format = it }
                }
            }
            item(key = "columns") {
                SortBar(sort, descending) { field ->
                    when {
                        sort != field -> {
                            sort = field
                            // Most plays and newest songs are the useful end of these columns.
                            descending = field == SortField.Plays || field == SortField.Added
                        }
                        defaultSort == null && descending != (field == SortField.Plays || field == SortField.Added) -> {
                            sort = null
                            descending = false
                        }
                        else -> descending = !descending
                    }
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

/** Swipe right to play the song next, left to add it to the end of Up Next. */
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
                Modifier.matchParentSize().background(pal.accent.copy(alpha = 0.22f)).padding(horizontal = 20.dp),
                horizontalArrangement = if (moved > 0) Arrangement.Start else Arrangement.End,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(if (moved > 0) "Play next" else "Add to queue", style = pal.list, color = pal.accent)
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
private fun SelectionBar(count: Int, onMenu: () -> Unit, onClear: () -> Unit) {
    val pal = LocalPalette.current
    Row(
        Modifier.fillMaxWidth().background(pal.accent.copy(alpha = 0.18f)).padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconKey(Icons.Filled.Close, "Clear selection", onClear)
        Text("$count selected", Modifier.weight(1f), style = pal.list.copy(fontWeight = FontWeight.Bold), color = pal.text)
        IconKey(Icons.Filled.MoreVert, "Options for selected songs", onMenu)
    }
}

/** The column headers of the Mac app's song table, as a strip that scrolls sideways. */
@Composable
private fun SortBar(sort: SortField?, descending: Boolean, onSort: (SortField) -> Unit) {
    val pal = LocalPalette.current
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 8.dp)) {
        for (field in SortField.entries) {
            val active = sort == field
            Row(
                Modifier.clickable { onSort(field) }.padding(horizontal = 8.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    pal.label(field.title),
                    style = pal.caption.copy(fontWeight = if (active) FontWeight.Bold else FontWeight.Medium),
                    color = if (active) pal.accent else pal.secondaryText,
                )
                if (active) {
                    Icon(
                        if (descending) Icons.Filled.ArrowDownward else Icons.Filled.ArrowUpward,
                        if (descending) "Descending" else "Ascending",
                        Modifier.padding(start = 2.dp).size(12.dp), tint = pal.accent,
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun TrackRow(
    track: Track,
    sort: SortField?,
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
            .background(if (isSelected) pal.accent.copy(alpha = 0.14f) else Color.Transparent)
            .combinedClickable(onLongClick = onLongClick, onClick = onClick)
            .padding(start = 16.dp)
            .heightIn(min = 60.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(44.dp), contentAlignment = Alignment.Center) {
            Cover(track.artworkKey, Modifier.fillMaxSize(), corner = 4.dp)
            val badge = when {
                isSelected -> Icons.Filled.CheckCircle
                isCurrent -> Icons.AutoMirrored.Filled.VolumeUp
                else -> null
            }
            if (badge != null) {
                Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.55f)), contentAlignment = Alignment.Center) {
                    Icon(badge, if (isSelected) "Selected" else "Playing", Modifier.size(22.dp), tint = if (pal.theme == AppTheme.Normal) Color.White else pal.accent)
                }
            }
        }
        Column(Modifier.weight(1f).padding(horizontal = 12.dp, vertical = 8.dp)) {
            Text(
                track.title,
                style = if (isCurrent) pal.list.copy(fontWeight = FontWeight.Bold) else pal.list,
                color = if (isCurrent) pal.accent else pal.text,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            Text("${track.artist} — ${track.album}", style = pal.caption, color = pal.secondaryText, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Column(horizontalAlignment = Alignment.End) {
            Text(formatTime(track.duration), style = pal.caption, color = pal.numbers)
            Text(detail(track, sort), style = pal.caption.copy(fontSize = 10.sp), color = pal.secondaryText, maxLines = 1)
        }
        IconKey(Icons.Filled.MoreVert, "Options for ${track.title}", onMenu, tint = pal.secondaryText, size = 18.dp)
    }
}

/** The second value on the right follows the sorted column; otherwise it is the format. */
private fun detail(track: Track, sort: SortField?): String = when (sort) {
    SortField.Plays -> if (track.playCount == 1) "1 play" else "${track.playCount} plays"
    SortField.Added -> if (track.dateAdded > 0) DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(track.dateAdded)) else ""
    else -> track.format
}

// Menus

/** Actions for one or more songs, an album or a whole folder. */
@OptIn(ExperimentalMaterial3Api::class)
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
            MenuRow(Icons.Filled.Add, "New Playlist") {
                val playlist = library.createPlaylist(ids)
                onDismiss()
                ui.open(Page.PlaylistDetail(playlist.id))
                ui.renamingPlaylist = playlist.id
            }
            for (playlist in library.playlists.filter { it.id != playlistId }) {
                MenuRow(Icons.AutoMirrored.Filled.QueueMusic, playlist.name) {
                    library.addToPlaylist(playlist.id, ids)
                    onDismiss()
                }
            }
            return@MenuSheet
        }
        MenuRow(Icons.Filled.PlayArrow, "Play") {
            if (onPlay != null) onPlay() else player.play(tracks)
            onDismiss()
        }
        if (tracks.size > 1) {
            MenuRow(Icons.Filled.Shuffle, "Shuffle") { player.playShuffled(tracks); onDismiss() }
        }
        MenuRow(Icons.AutoMirrored.Filled.PlaylistPlay, "Play Next") { player.playNext(tracks); onDismiss() }
        MenuRow(Icons.AutoMirrored.Filled.QueueMusic, "Add to Up Next") { player.addToQueue(tracks); onDismiss() }
        MenuRow(Icons.AutoMirrored.Filled.PlaylistAdd, "Add to Playlist…") { choosingPlaylist = true }
        val favourite = ids.all(library::isFavourite)
        MenuRow(
            if (favourite) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
            if (favourite) "Remove from Favourites" else "Add to Favourites",
        ) { library.toggleFavourite(ids.toSet()); onDismiss() }
        if (single != null) {
            MenuRow(Icons.Filled.Person, "Go to Artist") {
                ui.open(Page.ArtistDetail(splitArtists(single.artist).first()))
                onDismiss()
            }
            MenuRow(Icons.Filled.Edit, "Edit Details") { ui.editingTrack = single; onDismiss() }
        }
        if (playlistId != null) {
            MenuRow(Icons.Filled.RemoveCircleOutline, "Remove from Playlist") {
                library.removeFromPlaylist(playlistId, ids.toSet())
                onDismiss()
            }
        }
        MenuRow(Icons.Filled.Delete, "Remove from Library") {
            library.removeFromLibrary(ids.toSet())
            onDismiss()
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MenuSheet(title: String, onDismiss: () -> Unit, content: @Composable () -> Unit) {
    val pal = LocalPalette.current
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = pal.sidebar,
        contentColor = pal.text,
    ) {
        Column(Modifier.verticalScroll(rememberScrollState()).navigationBarsPadding().padding(bottom = 12.dp)) {
            Text(
                title, Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
                style = pal.list.copy(fontWeight = FontWeight.Bold, fontSize = 16.sp), color = pal.text,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            content()
        }
    }
}

@Composable
fun MenuRow(icon: ImageVector, text: String, onClick: () -> Unit) {
    val pal = LocalPalette.current
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 20.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, Modifier.size(22.dp), tint = pal.accent)
        HSpace(16.dp)
        Text(text, style = pal.list, color = pal.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}
