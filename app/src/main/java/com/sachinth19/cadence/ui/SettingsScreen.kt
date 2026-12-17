package com.sachinth19.cadence.ui

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.util.Base64
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.CloudSync
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.NewReleases
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.sachinth19.cadence.BuildConfig
import com.sachinth19.cadence.extras.Updater
import kotlinx.coroutines.launch

/** The pages of Settings. [finds] is what the search looks through. */
private enum class Category(val title: String, val icon: ImageVector, val finds: List<String>) {
    Playback(
        "Playback", Icons.Rounded.PlayCircle,
        listOf("Equalizer", "Crossfade", "Skip Silence", "Even Volume", "Limiter", "Bit-Perfect"),
    ),
    Lyrics("Lyrics", Icons.Rounded.Lyrics, listOf("Find Lyrics Online")),
    Appearance("Appearance", Icons.Rounded.Palette, listOf("Theme", "Accent Colour", "Song Wave")),
    Performance("Performance", Icons.Rounded.Speed, listOf("Reduce Blur")),
    Music("Local Music", Icons.Rounded.LibraryMusic, listOf("Music Folders", "Add Folder", "Rescan")),
    Data("Backup and Restore", Icons.Rounded.CloudSync, listOf("Back Up", "Restore")),
    Updates("Updates", Icons.Rounded.SystemUpdate, listOf("Check for Updates", "Check Automatically", "What's New")),
    About("About", Icons.Rounded.Info, listOf("Version", "Source Code", "Licenses")),
}

/** Everything that is set once and left alone, sorted into pages. */
@Composable
fun SettingsScreen(importer: Importer) {
    val ui = LocalUi.current
    var shown by rememberSaveable { mutableStateOf<Category?>(null) }
    BackHandler { if (shown != null) shown = null else ui.showSettings = false }
    Box(Modifier.fillMaxSize().blockTouches()) {
        AnimatedContent(
            shown,
            transitionSpec = {
                val forward = targetState != null
                (slideInHorizontally(tween(280)) { if (forward) it else -it / 4 } + fadeIn(tween(200))) togetherWith
                    (slideOutHorizontally(tween(280)) { if (forward) -it / 4 else it } + fadeOut(tween(200)))
            },
            label = "settings",
        ) { category ->
            if (category == null) Overview { shown = it } else CategoryPage(category, importer) { shown = null }
        }
    }
}

@Composable
private fun Overview(onOpen: (Category) -> Unit) {
    val ui = LocalUi.current
    val pal = LocalPalette.current
    val list = rememberLazyListState()
    var query by rememberSaveable { mutableStateOf("") }
    Frame("Settings", list.scrolled(), { ui.showSettings = false }) {
        LazyColumn(Modifier.fillMaxSize().imePadding(), list, contentPadding = settingsPadding()) {
            item { LargeTitle("Settings") }
            item { SearchField(query, "Search settings", Modifier.padding(horizontal = 20.dp)) { query = it } }
            item {
                val text = query.trim()
                if (text.isEmpty()) {
                    val app = LocalApp.current
                    Group { CategoryRow(Category.Playback, null, onOpen); CategoryRow(Category.Lyrics, null, onOpen) }
                    Group {
                        CategoryRow(Category.Appearance, ui.theme.title, onOpen)
                        CategoryRow(Category.Performance, null, onOpen)
                    }
                    Group { CategoryRow(Category.Music, null, onOpen); CategoryRow(Category.Data, null, onOpen) }
                    Group { CategoryRow(Category.Updates, app.updater.installed, onOpen); CategoryRow(Category.About, null, onOpen) }
                } else {
                    val found = Category.entries.flatMap { category ->
                        (category.finds + category.title).filter { it.contains(text, ignoreCase = true) }.map { it to category }
                    }
                    if (found.isEmpty()) {
                        Text("No settings match “$text”.", Modifier.padding(20.dp), style = pal.list, color = pal.secondaryText)
                    } else {
                        Group {
                            for ((name, category) in found) LinkRow(name, category.title, category.icon) { onOpen(category) }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CategoryRow(category: Category, value: String?, onOpen: (Category) -> Unit) =
    LinkRow(category.title, value, category.icon) { onOpen(category) }

@Composable
private fun CategoryPage(category: Category, importer: Importer, onBack: () -> Unit) {
    val list = rememberLazyListState()
    Frame(category.title, list.scrolled(), onBack) {
        LazyColumn(Modifier.fillMaxSize(), list, contentPadding = settingsPadding()) {
            item { LargeTitle(category.title) }
            item {
                Column {
                    when (category) {
                        Category.Playback -> PlaybackSettings()
                        Category.Lyrics -> LyricsSettings()
                        Category.Appearance -> AppearanceSettings()
                        Category.Performance -> PerformanceSettings()
                        Category.Music -> MusicSettings(importer)
                        Category.Data -> DataSettings()
                        Category.Updates -> UpdateSettings()
                        Category.About -> AboutSettings()
                    }
                }
            }
        }
    }
}

@Composable
private fun settingsPadding(): PaddingValues {
    val system = WindowInsets.systemBars.asPaddingValues()
    return PaddingValues(top = system.calculateTopPadding() + topBarHeight, bottom = system.calculateBottomPadding() + 32.dp)
}

// Building blocks

/** Rows on a rounded card, with an optional name above and a note below. */
@Composable
private fun Group(title: String? = null, note: String? = null, rows: @Composable () -> Unit) {
    val pal = LocalPalette.current
    Column(Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 18.dp)) {
        if (title != null) {
            Text(title, Modifier.padding(start = 16.dp, bottom = 8.dp), style = pal.caption.copy(fontWeight = FontWeight.SemiBold), color = pal.secondaryText)
        }
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(pal.card)) { rows() }
        if (note != null) Text(note, Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp), style = pal.caption, color = pal.secondaryText)
    }
}

@Composable
private fun LinkRow(title: String, value: String? = null, icon: ImageVector? = null, onClick: () -> Unit) {
    val pal = LocalPalette.current
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(start = 16.dp, end = 12.dp).heightIn(min = 54.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Icon(icon, null, Modifier.size(24.dp), tint = pal.text)
            HSpace(14.dp)
        }
        Text(title, Modifier.weight(1f).padding(vertical = 12.dp), style = pal.list, color = pal.text)
        if (value != null) {
            Text(value, Modifier.widthIn(max = 170.dp).padding(start = 8.dp), style = pal.caption, color = pal.secondaryText, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, Modifier.size(22.dp), tint = pal.secondaryText)
    }
}

@Composable
private fun ToggleRow(title: String, subtitle: String, on: Boolean, onChange: (Boolean) -> Unit) =
    Box(Modifier.padding(horizontal = 16.dp, vertical = 11.dp)) { SwitchRow(title, subtitle, on, onChange) }

@Composable
private fun InfoRow(text: String, detail: String? = null) {
    val pal = LocalPalette.current
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)) {
        Text(text, style = pal.list, color = pal.text)
        if (detail != null) Text(detail, style = pal.caption, color = pal.secondaryText)
    }
}

// Pages

@Composable
private fun PlaybackSettings() {
    val ui = LocalUi.current
    val player = LocalPlayer.current
    val equalizer = LocalEqualizer.current
    Group { LinkRow("Equalizer", if (equalizer.isEnabled) "On" else "Off", Icons.Rounded.Equalizer) { ui.showEqualizer = true } }
    Group("Crossfade", "Blends the end of a song into the next one.") {
        Segmented(
            listOf(0, 2, 4, 6, 8, 12), player.crossfade, { if (it == 0) "Off" else "$it s" }, Modifier.padding(16.dp),
        ) { player.changeCrossfade(it) }
    }
    Group("Between Songs") {
        ToggleRow("Skip Silence", "Leaves out quiet gaps at the beginning and end of songs.", player.skipSilence) { player.changeSkipSilence(it) }
        ToggleRow("Even Volume", "Turns loud songs down so every song sounds about as loud.", player.evenVolume) { player.changeEvenVolume(it) }
    }
    Group("Audio Quality") {
        ToggleRow("Limiter", "Stops loud peaks from distorting when the equalizer boosts.", player.limiterEnabled) { player.changeLimiter(it) }
        ToggleRow(
            "Bit-Perfect", "Sends the file's samples on unchanged. Skips the equalizer, limiter, balance, even volume and speed.",
            player.bitPerfect,
        ) { player.changeBitPerfect(it) }
    }
}

@Composable
private fun LyricsSettings() {
    val ui = LocalUi.current
    Group(note = "Lyrics in the song's tags or in an .lrc file beside it are always used first.") {
        ToggleRow(
            "Find Lyrics Online", "Looks on LRCLIB, a free lyrics database, when a song has none. Only its title and artist are sent.",
            ui.onlineLyrics,
        ) { ui.changeOnlineLyrics(it) }
    }
}

@Composable
private fun AppearanceSettings() {
    val ui = LocalUi.current
    Group("Theme") { Segmented(AppTheme.entries, ui.theme, { it.title }, Modifier.padding(16.dp)) { ui.changeTheme(it) } }
    Group("Accent Colour", "For switches, sliders and the song that is playing. Albums and the player take their colour from the cover.") {
        FlowRow(Modifier.padding(14.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            for (choice in AccentChoice.entries) AccentDot(choice, ui.accent == choice) { ui.changeAccent(choice) }
        }
    }
    Group("Player") {
        ToggleRow("Song Wave", "Shows the song's own wave, moving with the music, instead of a plain seek bar.", ui.songWave) { ui.changeSongWave(it) }
    }
}

@Composable
private fun PerformanceSettings() {
    val ui = LocalUi.current
    Group(note = if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) "Frosted glass needs Android 12 or later." else null) {
        ToggleRow("Reduce Blur", "Swaps frosted glass for solid bars. Can help if scrolling isn't smooth.", ui.reduceBlur) { ui.changeReduceBlur(it) }
    }
}

@Composable
private fun MusicSettings(importer: Importer) {
    val library = LocalLibrary.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    Group("Music Folders", "New and deleted songs in these folders are noticed automatically.") {
        for (folder in library.folders) InfoRow(folder.name, folder.displayPath)
        LinkRow("Add Folder", icon = Icons.Rounded.CreateNewFolder, onClick = importer.addFolder)
        LinkRow("Add Files", icon = Icons.Rounded.MusicNote, onClick = importer.addFiles)
    }
    Group {
        LinkRow("Rescan Now", library.importStatus, Icons.Rounded.Refresh) {
            scope.launch {
                library.rescanAll()
                Toast.makeText(context, "Library is up to date.", Toast.LENGTH_LONG).show()
            }
        }
    }
}

@Composable
private fun DataSettings() {
    val app = LocalApp.current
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
    Group(note = "Playlists, favourites, play counts, edited details and settings. Not the music itself.") {
        LinkRow("Back Up", icon = Icons.Rounded.Save) { save.launch("cadence-backup.json") }
        LinkRow("Restore", icon = Icons.Rounded.Restore) { restore.launch(arrayOf("application/json", "application/octet-stream", "text/plain")) }
    }
}

@Composable
private fun UpdateSettings() {
    val updater = LocalApp.current.updater
    var showNotes by remember { mutableStateOf(false) }
    val status = when (val state = updater.state) {
        Updater.State.Checking -> "Checking…"
        Updater.State.UpToDate -> "You have the latest version."
        is Updater.State.Downloading -> "Downloading ${(state.progress * 100).toInt()}%"
        is Updater.State.Failed -> state.message
        Updater.State.Idle -> null
    }
    Group(note = status) {
        InfoRow("Version ${updater.installed}")
        LinkRow("Check for Updates", icon = Icons.Rounded.SystemUpdate) { updater.checkNow() }
        ToggleRow("Check Automatically", "Once a day, from GitHub.", updater.automatic) { updater.changeAutomatic(it) }
    }
    Group { LinkRow("What's New", icon = Icons.Rounded.NewReleases) { showNotes = true } }
    if (showNotes) {
        val notes = remember { String(Base64.decode(BuildConfig.CHANGES, Base64.DEFAULT)) }
        NotesDialog("Cadence ${updater.installed}", notes) { showNotes = false }
    }
}

@Composable
private fun AboutSettings() {
    val context = LocalContext.current
    Group(note = "MIT License. Font: Inter, SIL Open Font License.") {
        InfoRow("Cadence ${LocalApp.current.updater.installed}", "A local music player for Android.")
        LinkRow("Source Code on GitHub", icon = Icons.Rounded.Code) {
            runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/${Updater.REPOSITORY}"))) }
        }
    }
}
