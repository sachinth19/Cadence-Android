package com.sachinth19.cadence.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.sachinth19.cadence.data.SmartOrder
import com.sachinth19.cadence.data.SmartPlaylist
import com.sachinth19.cadence.extras.Updater
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

/** Asks for a name; [onDelete] adds a Delete button. */
@Composable
fun NameDialog(
    title: String,
    initial: String,
    action: String,
    onDismiss: () -> Unit,
    onDelete: (() -> Unit)? = null,
    onName: (String) -> Unit,
) {
    var name by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { OutlinedTextField(name, { name = it }, singleLine = true, label = { Text("Name") }) },
        confirmButton = {
            TextButton({
                onName(name)
                onDismiss()
            }, enabled = name.isNotBlank()) { Text(action) }
        },
        dismissButton = {
            Row {
                if (onDelete != null) {
                    TextButton({
                        onDelete()
                        onDismiss()
                    }) { Text("Delete") }
                }
                TextButton(onDismiss) { Text("Cancel") }
            }
        },
    )
}

/** Changes a song's details and cover inside Cadence. */
@Composable
fun EditTrackDialog() {
    val ui = LocalUi.current
    val library = LocalLibrary.current
    val player = LocalPlayer.current
    val artwork = LocalArtwork.current
    val pal = LocalPalette.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val track = ui.editingTrack ?: return

    var title by remember(track.id) { mutableStateOf(track.title) }
    var artist by remember(track.id) { mutableStateOf(track.artist) }
    var album by remember(track.id) { mutableStateOf(track.album) }
    var number by remember(track.id) { mutableStateOf(if (track.trackNumber > 0) track.trackNumber.toString() else "") }
    var cover by remember(track.id) { mutableStateOf(track.artworkKey) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val key = withContext(Dispatchers.IO) {
                runCatching {
                    context.contentResolver.openInputStream(uri)?.use { artwork.storeChosen(it.readBytes(), track.id) }
                }.getOrNull()
            }
            if (key != null) cover = key
        }
    }

    AlertDialog(
        onDismissRequest = { ui.editingTrack = null },
        title = { Text("Edit Details") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    Modifier.fillMaxWidth().clickable(onClickLabel = "Choose a cover") { picker.launch("image/*") },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Cover(cover, Modifier.size(72.dp))
                    HSpace(14.dp)
                    Text("Change cover", color = pal.accent)
                }
                OutlinedTextField(title, { title = it }, label = { Text("Title") }, singleLine = true)
                OutlinedTextField(artist, { artist = it }, label = { Text("Artist") }, singleLine = true)
                OutlinedTextField(album, { album = it }, label = { Text("Album") }, singleLine = true)
                OutlinedTextField(
                    number, { text -> number = text.filter { it.isDigit() }.take(4) }, label = { Text("Track number") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                )
                Text("Saved in Cadence. The music file isn't changed.", style = pal.caption, color = pal.secondaryText)
            }
        },
        confirmButton = {
            TextButton({
                val edited = track.copy(
                    title = title.trim(), artist = artist.trim().ifEmpty { "Unknown Artist" },
                    album = album.trim().ifEmpty { "Unknown Album" },
                    trackNumber = number.toIntOrNull() ?: 0, artworkKey = cover,
                )
                library.editTrack(edited)
                player.refresh(listOf(edited))
                ui.editingTrack = null
            }, enabled = title.isNotBlank()) { Text("Save") }
        },
        dismissButton = { TextButton({ ui.editingTrack = null }) { Text("Cancel") } },
    )
}

/** Rules for a playlist that fills itself. */
@Composable
fun SmartPlaylistDialog() {
    val ui = LocalUi.current
    val library = LocalLibrary.current
    val playlist = ui.editingSmartPlaylist ?: return
    val exists = library.smartPlaylist(playlist.id) != null
    fun change(changed: SmartPlaylist) {
        ui.editingSmartPlaylist = changed
    }

    AlertDialog(
        onDismissRequest = { ui.editingSmartPlaylist = null },
        title = { Text("Smart Playlist") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                OutlinedTextField(playlist.name, { change(playlist.copy(name = it)) }, label = { Text("Name") }, singleLine = true)
                Choices("Added in the last", listOf(0 to "Any time", 7 to "Week", 30 to "Month", 365 to "Year"), playlist.addedWithinDays) {
                    change(playlist.copy(addedWithinDays = it))
                }
                Choices("Not played for", listOf(0 to "Any", 30 to "1 month", 90 to "3 months", 180 to "6 months"), playlist.notPlayedForDays) {
                    change(playlist.copy(notPlayedForDays = it))
                }
                Choices("Played at least", listOf(0 to "Any", 1 to "Once", 5 to "5 times", 20 to "20 times"), playlist.minimumPlays) {
                    change(playlist.copy(minimumPlays = it))
                }
                Choices("Songs", listOf(false to "All", true to "Favourites"), playlist.favouritesOnly) {
                    change(playlist.copy(favouritesOnly = it))
                }
                OutlinedTextField(playlist.artist, { change(playlist.copy(artist = it)) }, label = { Text("Artist contains") }, singleLine = true)
                Choices("Order", SmartOrder.entries.map { it to it.title }, playlist.order) { change(playlist.copy(order = it)) }
                Choices("Limit", listOf(0 to "None", 25 to "25", 50 to "50", 100 to "100"), playlist.limit) { change(playlist.copy(limit = it)) }
            }
        },
        confirmButton = {
            TextButton({
                library.saveSmartPlaylist(playlist.copy(name = playlist.name.trim()))
                ui.editingSmartPlaylist = null
                if (!exists) ui.open(Page.SmartDetail(playlist.id))
            }, enabled = playlist.name.isNotBlank()) { Text("Save") }
        },
        dismissButton = { TextButton({ ui.editingSmartPlaylist = null }) { Text("Cancel") } },
    )
}

@Composable
private fun <T> Choices(title: String, options: List<Pair<T, String>>, selected: T, onSelect: (T) -> Unit) {
    Section(title) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            for ((value, label) in options) Chip(label, value == selected) { onSelect(value) }
        }
    }
}

/** Release notes without their Markdown marks. */
fun plainNotes(markdown: String): String = markdown.lines()
    .map { line ->
        val text = line.trim().replace("**", "").replace("`", "")
        when {
            text.startsWith("#") -> "\n" + text.trimStart('#').trim()
            text.startsWith("- ") || text.startsWith("* ") -> "•  " + text.drop(2)
            else -> text
        }
    }
    .joinToString("\n").replace(Regex("\n{3,}"), "\n\n").trim()

@Composable
fun NotesDialog(title: String, notes: String, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(plainNotes(notes).ifEmpty { "No notes for this version." }, Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState())) },
        confirmButton = { TextButton(onDismiss) { Text("Close") } },
    )
}

/** "Cadence 0.5.0 is available": update, be reminded tomorrow, or skip this version. */
@Composable
fun UpdateDialog() {
    val updater = LocalApp.current.updater
    val pal = LocalPalette.current
    val release = updater.available
    var showNotes by remember { mutableStateOf(false) }
    if (!updater.showDialog || release == null) return
    if (showNotes) {
        NotesDialog("What's new in ${release.version}", release.notes) { showNotes = false }
        return
    }
    val state = updater.state
    val progress = (state as? Updater.State.Downloading)?.progress
    AlertDialog(
        onDismissRequest = { if (progress == null) updater.remindLater() },
        title = { Text("Cadence ${release.version} is available") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("You have ${updater.installed}. The download is ${String.format(Locale.US, "%.1f MB", release.bytes / 1e6)}.")
                Text("What's new", Modifier.clickable { showNotes = true }.padding(vertical = 8.dp), color = pal.accent)
                if (progress != null) LinearProgressIndicator({ progress }, Modifier.fillMaxWidth())
                if (state is Updater.State.Failed) Text(state.message, color = pal.accent)
            }
        },
        confirmButton = {
            if (progress != null) {
                TextButton({ updater.cancelDownload() }) { Text("Stop") }
            } else {
                Column(horizontalAlignment = Alignment.End) {
                    TextButton({ updater.update() }) { Text("Update") }
                    TextButton({ updater.remindLater() }) { Text("Remind me later") }
                    TextButton({ updater.skip() }) { Text("Cancel") }
                }
            }
        },
    )
}
