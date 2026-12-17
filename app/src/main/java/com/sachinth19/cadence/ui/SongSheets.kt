package com.sachinth19.cadence.ui

import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Radio
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.sachinth19.cadence.audio.SongAnalysis
import com.sachinth19.cadence.data.Track
import com.sachinth19.cadence.data.formatTime
import com.sachinth19.cadence.data.isLive
import com.sachinth19.cadence.data.splitArtists
import com.sachinth19.cadence.extras.CardStyle
import kotlinx.coroutines.launch

/** Colours of the current theme for a picture to share. */
fun Palette.cardStyle() = CardStyle(
    background = background.toArgb(), text = text.toArgb(),
    secondary = text.copy(alpha = 0.65f).toArgb(), accent = accent.toArgb(),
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
        if (track.isLive) {
            StationMenu(track, onDismiss)
            return@MenuSheet
        }
        val isFavourite = library.isFavourite(track.id)
        MenuRow(
            if (isFavourite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
            if (isFavourite) "Remove from Favourites" else "Add to Favourites",
        ) { library.toggleFavourite(setOf(track.id)) }
        for (artist in splitArtists(track.artist)) {
            MenuRow(Icons.Rounded.Person, "Go to $artist") { ui.show(Page.ArtistDetail(artist)) }
        }
        MenuRow(Icons.Rounded.Album, "Go to Album") { ui.show(Page.AlbumDetail(track.album)) }
        MenuRow(Icons.Rounded.Share, "Share as a Picture") {
            scope.launch {
                val wave = player.analysis?.wave ?: SongAnalysis.placeholder(track.id)
                runCatching { context.startActivity(app.cards.song(track, wave, pal.cardStyle())) }
                onDismiss()
            }
        }
        if (app.ringtones.isSupported) {
            MenuRow(Icons.Rounded.NotificationsActive, "Make a Ringtone") { ui.sheet = Sheet.Ringtone }
        }
        MenuRow(Icons.Rounded.Equalizer, "Equalizer") {
            ui.sheet = null
            ui.showEqualizer = true
        }
        MenuRow(Icons.Rounded.GraphicEq, "Sound Details") { ui.sheet = Sheet.SoundDetails }
        MenuRow(Icons.Rounded.Edit, "Edit Details") {
            ui.editingTrack = library.track(track.id) ?: track
            onDismiss()
        }
    }
}

/** What can be done with a live station. */
@Composable
private fun StationMenu(track: Track, onDismiss: () -> Unit) {
    val radio = LocalApp.current.radio
    val ui = LocalUi.current
    val station = radio.station(track)
    if (station != null) {
        val isFavourite = radio.isFavourite(station)
        MenuRow(
            if (isFavourite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
            if (isFavourite) "Remove from Favourites" else "Add to Favourites",
        ) { radio.toggleFavourite(station); onDismiss() }
    }
    MenuRow(Icons.Rounded.Radio, "More Stations") {
        ui.sheet = null
        ui.showPlayer = false
        ui.openTab(Tab.Radio)
    }
    MenuRow(Icons.Rounded.Equalizer, "Equalizer") {
        ui.sheet = null
        ui.showEqualizer = true
    }
    MenuRow(Icons.Rounded.GraphicEq, "Sound Details") { ui.sheet = Sheet.SoundDetails }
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
                KeyButton("Listen", { player.loop(start, end) }, icon = Icons.Rounded.PlayArrow, enabled = player.current?.id == track.id)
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
                }, icon = Icons.Rounded.NotificationsActive)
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
