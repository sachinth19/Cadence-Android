package com.sachinth19.cadence.ui

import android.content.Intent
import android.net.Uri
import android.util.Base64
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.sachinth19.cadence.BuildConfig
import com.sachinth19.cadence.extras.Updater
import kotlinx.coroutines.launch

/** Everything that is set once and left alone. */
@Composable
fun SettingsScreen(importer: Importer) {
    val ui = LocalUi.current
    val pal = LocalPalette.current
    Column(
        Modifier
            .fillMaxSize()
            .background(pal.background)
            .then(if (pal.isPaper) Modifier.paperDots() else if (pal.isTerminal) Modifier.scanlinesBehind(0.10f) else Modifier)
            .blockTouches()
            .windowInsetsPadding(WindowInsets.safeDrawing)
    ) {
        Row(Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconKey(Icons.AutoMirrored.Filled.ArrowBack, "Close settings", { ui.showSettings = false })
            HSpace(4.dp)
            Text(pal.title(if (pal.isTerminal) "settings" else "Settings"), style = pal.heading, maxLines = 1)
        }
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            Appearance()
            Divider()
            LibrarySettings(importer)
            Divider()
            PlaybackSettings()
            Divider()
            Updates()
            Divider()
            About()
        }
    }
}

@Composable
private fun Divider() =
    Spacer(Modifier.fillMaxWidth().height(1.dp).background(LocalPalette.current.text.copy(alpha = 0.12f)))

@Composable
private fun Heading(text: String) {
    val pal = LocalPalette.current
    Text(pal.label(text), style = pal.list.copy(fontSize = pal.list.fontSize * 1.2f), color = pal.accent)
}

/** A setting that opens something or runs once. */
@Composable
private fun ActionRow(title: String, subtitle: String? = null, onClick: () -> Unit) {
    val pal = LocalPalette.current
    Column(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 6.dp)) {
        Text(title, style = pal.list, color = pal.text)
        if (subtitle != null) Text(subtitle, style = pal.caption, color = pal.secondaryText)
    }
}

@Composable
private fun Appearance() {
    val ui = LocalUi.current
    Heading("Appearance")
    Section("Theme") {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            for (theme in AppTheme.entries) Chip(theme.title, ui.theme == theme) { ui.changeTheme(theme) }
        }
    }
    if (ui.theme == AppTheme.Retro) {
        Section("Retro Player") { Segmented(RetroPlayer.entries, ui.retroPlayer, { it.title }) { ui.changeRetroPlayer(it) } }
    }
    Section("Accent Colour") {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            for (choice in AccentChoice.entries) AccentDot(choice, ui.accent == choice) { ui.changeAccent(choice) }
        }
    }
    SwitchRow("Album Colours", "The player takes its colours and a blurred background from the cover. Not used in Retro.", ui.artworkBackground) { ui.changeArtworkBackground(it) }
    SwitchRow("Visualizer", "Move the wave with the music.", ui.showVisualizer) { ui.changeShowVisualizer(it) }
}

@Composable
private fun LibrarySettings(importer: Importer) {
    val app = LocalApp.current
    val library = LocalLibrary.current
    val ui = LocalUi.current
    val pal = LocalPalette.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    fun tell(text: String) = Toast.makeText(context, text, Toast.LENGTH_LONG).show()

    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) scope.launch { tell(if (app.saveBackup(uri)) "Backup saved." else "Couldn't save the backup.") }
    }
    val restore = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            scope.launch {
                tell(
                    if (app.restoreBackup(uri)) "Backup restored. Add your music folder if songs are missing."
                    else "That file isn't a Cadence backup."
                )
            }
        }
    }

    Heading("Library")
    Section("Music Folders") {
        for (folder in library.folders) Text("${folder.name}  ·  ${folder.displayPath}", style = pal.list, color = pal.text)
        if (library.folders.isEmpty()) Text("No folders yet.", style = pal.list, color = pal.secondaryText)
        KeyButton("Add Folder", importer.addFolder, icon = Icons.Filled.CreateNewFolder)
    }
    ActionRow("Rescan Now", library.importStatus ?: "Looks for new and deleted songs.") {
        scope.launch {
            library.rescanAll()
            tell("Library is up to date.")
        }
    }
    SwitchRow(
        "Find Lyrics Online", "Looks on LRCLIB, a free lyrics database, when a song has none. Only its title and artist are sent.",
        ui.onlineLyrics,
    ) { ui.changeOnlineLyrics(it) }
    ActionRow("Back Up", "Playlists, favourites, play counts, edited details and settings. Not the music itself.") {
        save.launch("cadence-backup.json")
    }
    ActionRow("Restore", "From a backup file.") { restore.launch(arrayOf("application/json", "application/octet-stream", "text/plain")) }
}

@Composable
private fun PlaybackSettings() {
    val player = LocalPlayer.current
    Heading("Playback")
    Section("Crossfade") {
        Segmented(listOf(0, 2, 4, 6, 8, 12), player.crossfade, { if (it == 0) "Off" else "$it s" }) { player.changeCrossfade(it) }
    }
    SwitchRow("Skip Silence", "Leaves out quiet gaps at the beginning and end of songs.", player.skipSilence) { player.changeSkipSilence(it) }
    SwitchRow("Even Volume", "Turns loud songs down so every song sounds about as loud.", player.evenVolume) { player.changeEvenVolume(it) }
    SwitchRow("Limiter", "Stops loud peaks from distorting when the equalizer boosts.", player.limiterEnabled) { player.changeLimiter(it) }
    SwitchRow(
        "Bit-Perfect", "Sends the file's samples on unchanged. Skips the equalizer, limiter, balance, even volume and speed.",
        player.bitPerfect,
    ) { player.changeBitPerfect(it) }
}

@Composable
private fun Updates() {
    val updater = LocalApp.current.updater
    var showNotes by remember { mutableStateOf(false) }
    Heading("Updates")
    ActionRow(
        "Check for Updates",
        when (val state = updater.state) {
            Updater.State.Checking -> "Checking…"
            Updater.State.UpToDate -> "You have the latest version, ${updater.installed}."
            is Updater.State.Downloading -> "Downloading ${(state.progress * 100).toInt()}%"
            is Updater.State.Failed -> state.message
            Updater.State.Idle -> "You have version ${updater.installed}."
        },
    ) { updater.checkNow() }
    SwitchRow("Check Automatically", "Once a day, from GitHub.", updater.automatic) { updater.changeAutomatic(it) }
    ActionRow("What's New") { showNotes = true }
    if (showNotes) {
        val notes = remember { String(Base64.decode(BuildConfig.CHANGES, Base64.DEFAULT)) }
        NotesDialog("Cadence ${updater.installed}", notes) { showNotes = false }
    }
}

@Composable
private fun About() {
    val context = LocalContext.current
    Heading("About")
    ActionRow("Source Code on GitHub", "MIT License. Fonts: Share Tech Mono and Patrick Hand, SIL Open Font License.") {
        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/${Updater.REPOSITORY}"))) }
    }
}
