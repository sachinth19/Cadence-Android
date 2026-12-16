package com.sachinth19.cadence.ui

import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Album
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.sachinth19.cadence.audio.SongAnalysis
import com.sachinth19.cadence.data.Lyrics
import com.sachinth19.cadence.data.formatTime
import com.sachinth19.cadence.data.splitArtists
import com.sachinth19.cadence.extras.CardStyle
import kotlinx.coroutines.launch

/** Colours of the current theme for a picture to share. */
fun Palette.cardStyle() = CardStyle(
    background = background.toArgb(), text = text.toArgb(),
    secondary = text.copy(alpha = 0.65f).toArgb(), accent = accent.toArgb(), handwritten = isPaper,
)

/** What can be done with the song that is playing. */
@Composable
fun SongSheet(onDismiss: () -> Unit) {
    val app = LocalApp.current
    val ui = LocalUi.current
    val player = LocalPlayer.current
    val library = LocalLibrary.current
    val pal = LocalPalette.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val track = player.current
    MenuSheet(track?.title ?: "Not Playing", onDismiss) {
        if (track == null) return@MenuSheet
        val isFavourite = library.isFavourite(track.id)
        MenuRow(
            if (isFavourite) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
            if (isFavourite) "Remove from Favourites" else "Add to Favourites",
        ) { library.toggleFavourite(setOf(track.id)) }
        for (artist in splitArtists(track.artist)) {
            MenuRow(Icons.Filled.Person, "Go to $artist") { ui.show(Page.ArtistDetail(artist)) }
        }
        MenuRow(Icons.Filled.Album, "Go to Album") { ui.show(Page.AlbumDetail(track.album)) }
        MenuRow(Icons.Filled.Share, "Share as a Picture") {
            scope.launch {
                val wave = player.analysis?.wave ?: SongAnalysis.placeholder(track.id)
                runCatching { context.startActivity(app.cards.song(track, wave, pal.cardStyle())) }
                onDismiss()
            }
        }
        if (app.ringtones.isSupported) {
            MenuRow(Icons.Filled.NotificationsActive, "Make a Ringtone") { ui.sheet = Sheet.Ringtone }
        }
        MenuRow(Icons.Filled.Edit, "Edit Details") {
            ui.editingTrack = library.track(track.id) ?: track
            onDismiss()
        }
    }
}

// Lyrics

/** Lyrics that follow the song. Tap a line to jump to it. */
@Composable
fun LyricsSheet(onDismiss: () -> Unit) {
    val player = LocalPlayer.current
    val library = LocalLibrary.current
    val pal = LocalPalette.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val track = player.current
    var version by remember { mutableStateOf(0) }
    var loading by remember { mutableStateOf(true) }
    val lyrics by produceState<Lyrics?>(null, track?.id, version) {
        loading = true
        value = null
        value = track?.let { library.lyrics.load(it) }
        loading = false
    }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null || track == null) return@rememberLauncherForActivityResult
        scope.launch {
            if (library.lyrics.choose(track, uri)) version++
            else Toast.makeText(context, "No lyrics found in that file.", Toast.LENGTH_LONG).show()
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = pal.sidebar,
        contentColor = pal.text,
    ) {
        Column(Modifier.fillMaxHeight(0.9f).navigationBarsPadding()) {
            Row(Modifier.padding(horizontal = 20.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(track?.title ?: "Not Playing", Modifier.weight(1f), style = pal.list.copy(fontWeight = FontWeight.Bold), color = pal.text, maxLines = 1)
                if (track != null) KeyButton(if (lyrics == null) "Add" else "Replace", { picker.launch(arrayOf("*/*")) })
            }
            val shown = lyrics
            when {
                shown != null -> LyricLines(shown)
                !loading -> Message(
                    "No Lyrics",
                    "Put an .lrc file with the same name beside the song, or tap Add to choose one. Lyrics inside the song's tags show by themselves.",
                )
            }
        }
    }
}

@Composable
private fun LyricLines(lyrics: Lyrics) {
    val player = LocalPlayer.current
    val pal = LocalPalette.current
    val list = rememberLazyListState()
    val current by remember(lyrics) { derivedStateOf { lyrics.lineAt(player.currentTime + 0.2) } }
    LaunchedEffect(lyrics, current) {
        if (current >= 0 && !list.isScrollInProgress) {
            val height = list.layoutInfo.viewportSize.height
            list.animateScrollToItem(current, -height / 3)
        }
    }
    LazyColumn(Modifier.fillMaxWidth(), list, contentPadding = PaddingValues(horizontal = 24.dp, vertical = 24.dp)) {
        itemsIndexed(lyrics.lines) { i, line ->
            val isCurrent = i == current
            Text(
                line.text.ifEmpty { if (lyrics.isSynced) "♪" else " " },
                Modifier
                    .fillMaxWidth()
                    .then(if (line.time != null) Modifier.clickable { player.seek(line.time) } else Modifier)
                    .padding(vertical = if (lyrics.isSynced) 9.dp else 3.dp),
                style = pal.list.copy(
                    fontSize = pal.list.fontSize * if (lyrics.isSynced) 1.4f else 1.15f,
                    lineHeight = pal.list.fontSize * 1.9f,
                    fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Normal,
                    textAlign = if (lyrics.isSynced) TextAlign.Center else TextAlign.Start,
                ),
                color = when {
                    !lyrics.isSynced -> pal.text
                    isCurrent -> pal.accent
                    else -> pal.text.copy(alpha = 0.5f)
                },
            )
        }
    }
}

// Ringtone

/** Cuts a part of the song. Starts from the A-B points, or from the current position. */
@Composable
fun RingtoneSheet(onDismiss: () -> Unit) {
    val app = LocalApp.current
    val player = LocalPlayer.current
    val pal = LocalPalette.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val track = remember { player.current } ?: return
    val first = remember { (player.loopStart ?: player.currentTime).coerceIn(0.0, (track.duration - 5).coerceAtLeast(0.0)) }
    var start by remember { mutableDoubleStateOf(first) }
    var end by remember { mutableDoubleStateOf((player.loopEnd ?: (first + 30)).coerceAtMost(track.duration)) }
    var saving by remember { mutableStateOf(false) }
    var saved by remember { mutableStateOf<Uri?>(null) }
    fun tell(text: String) = Toast.makeText(context, text, Toast.LENGTH_LONG).show()

    MenuSheet("Make a Ringtone", onDismiss) {
        Column(Modifier.padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Text(track.title, style = pal.list, color = pal.text, maxLines = 1)
            CutPoint("Start", start, track.duration) {
                start = it.coerceIn(0.0, (end - 1).coerceAtLeast(0.0))
                saved = null
            }
            CutPoint("End", end, track.duration) {
                end = it.coerceIn(minOf(start + 1, track.duration), track.duration)
                saved = null
            }
            Text("${(end - start).toInt()} seconds", style = pal.caption, color = pal.secondaryText)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                KeyButton("Listen", { player.loop(start, end) }, icon = Icons.Filled.PlayArrow, enabled = player.current?.id == track.id)
                KeyButton(if (saving) "Saving…" else if (saved != null) "Saved" else "Save", {
                    saving = true
                    scope.launch {
                        saved = app.ringtones.save(track, start, end)
                        saving = false
                        if (saved == null) tell("Couldn't make a ringtone from this song.")
                    }
                }, enabled = !saving && saved == null)
            }
            saved?.let { uri ->
                Text("It's in your phone's ringtone list now.", style = pal.caption, color = pal.secondaryText)
                KeyButton("Use as My Ringtone", {
                    if (app.ringtones.canSetDefault) {
                        tell(if (app.ringtones.setDefault(uri)) "Ringtone set." else "Couldn't set the ringtone.")
                        onDismiss()
                    } else {
                        tell("Allow Cadence to change settings, then come back and tap again.")
                        runCatching { context.startActivity(app.ringtones.permissionIntent()) }
                    }
                }, icon = Icons.Filled.NotificationsActive)
            }
        }
    }
}

@Composable
private fun CutPoint(title: String, value: Double, duration: Double, onChange: (Double) -> Unit) {
    val pal = LocalPalette.current
    Column {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("$title  ${formatTime(value)}.${(value * 10).toInt() % 10}", Modifier.weight(1f), style = pal.list, color = pal.text)
            KeyButton("−0.5", { onChange(value - 0.5) })
            KeyButton("+0.5", { onChange(value + 0.5) })
        }
        Fader((value / duration).toFloat(), { onChange(it * duration) }, title)
    }
}
