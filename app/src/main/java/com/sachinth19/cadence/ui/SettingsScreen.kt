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
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.CloudSync
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.ContentCut
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.NewReleases
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.Verified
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.sachinth19.cadence.BuildConfig
import com.sachinth19.cadence.R
import com.sachinth19.cadence.extras.Updater
import kotlinx.coroutines.launch

/** The pages of Settings. [finds] is what the search looks through. */
private enum class Category(val title: String, val icon: ImageVector, val color: Color, val finds: List<String>) {
    Playback(
        "Sound", Icons.Rounded.GraphicEq, Color(0xFFE8503A),
        listOf("Equalizer", "Crossfade", "Skip Silence", "Even Volume", "Limiter", "Bit-Perfect"),
    ),
    Lyrics("Lyrics", Icons.Rounded.Lyrics, Color(0xFFD9822B), listOf("Find Lyrics Online")),
    Appearance("Appearance", Icons.Rounded.Palette, Color(0xFF7A5AF0), listOf("Theme", "Accent Colour", "Song Wave", "Reduce Blur")),
    Music("Music Folders", Icons.Rounded.Folder, Color(0xFF2F80ED), listOf("Add Folder", "Add Files", "Rescan")),
    Data("Backup", Icons.Rounded.CloudSync, Color(0xFF1F9D6B), listOf("Back Up", "Restore")),
    Updates("Updates", Icons.Rounded.SystemUpdate, Color(0xFF168AA5), listOf("Check for Updates", "Check Automatically", "What's New")),
    About("About", Icons.Rounded.Info, Color(0xFF6B7280), listOf("Version", "Source Code", "Licenses")),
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
    val app = LocalApp.current
    val ui = LocalUi.current
    val pal = LocalPalette.current
    val library = LocalLibrary.current
    val player = LocalPlayer.current
    val list = rememberLazyListState()
    var query by rememberSaveable { mutableStateOf("") }
    val text = query.trim()
    Frame("Settings", list.scrolled(), { ui.showSettings = false }) {
        LazyColumn(Modifier.fillMaxSize().imePadding(), list, contentPadding = settingsPadding()) {
            item(key = "title") { LargeTitle("Settings") }
            item(key = "search") { SearchField(query, "Search settings", Modifier.padding(horizontal = 20.dp)) { query = it } }
            if (text.isNotEmpty()) {
                item(key = "found") { SearchResults(text, onOpen) }
                return@LazyColumn
            }
            item(key = "app") { AppCard { onOpen(Category.About) } }
            item(key = "quick") { QuickTiles() }
            item(key = "themes") {
                Text("Theme", Modifier.padding(start = 20.dp, top = 26.dp, bottom = 12.dp), style = pal.title)
                ThemeStrip()
            }
            item(key = "pages") {
                val folders = library.folders.size
                Group {
                    CategoryRow(Category.Playback, if (player.crossfade > 0) "Crossfade ${player.crossfade} s" else null, onOpen)
                    Line()
                    CategoryRow(Category.Lyrics, if (ui.onlineLyrics) "Online" else "Files only", onOpen)
                    Line()
                    CategoryRow(Category.Appearance, if (ui.accent == AccentChoice.Theme) null else ui.accent.title, onOpen)
                }
                Group {
                    CategoryRow(Category.Music, if (folders == 1) "1 folder" else "$folders folders", onOpen)
                    Line()
                    CategoryRow(Category.Data, null, onOpen)
                }
                Group {
                    CategoryRow(Category.Updates, if (app.updater.automatic) "Automatic" else "By hand", onOpen)
                    Line()
                    CategoryRow(Category.About, null, onOpen)
                }
            }
        }
    }
}

@Composable
private fun SearchResults(text: String, onOpen: (Category) -> Unit) {
    val pal = LocalPalette.current
    val found = Category.entries.flatMap { category ->
        (category.finds + category.title).filter { it.contains(text, ignoreCase = true) }.map { it to category }
    }
    if (found.isEmpty()) {
        Text("No settings match “$text”.", Modifier.padding(20.dp), style = pal.list, color = pal.secondaryText)
    } else {
        Group {
            for ((name, category) in found) LinkRow(name, category.title, category.icon, category.color) { onOpen(category) }
        }
    }
}

/** The app's icon with what is in the library. */
@Composable
private fun AppCard(onClick: () -> Unit) {
    val pal = LocalPalette.current
    val library = LocalLibrary.current
    val updater = LocalApp.current.updater
    val hours = remember(library.tracks) { (library.tracks.sumOf { it.duration } / 3600).toInt() }
    Row(
        Modifier.padding(start = 20.dp, end = 20.dp, top = 18.dp).fillMaxWidth().card().clickable(onClick = onClick).padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(62.dp).clip(RoundedCornerShape(16.dp)).background(Brush.radialGradient(listOf(Color(0xFF124C38), Color(0xFF041C15)))),
            contentAlignment = Alignment.Center,
        ) {
            // The icon's picture has a margin that launchers cut off.
            Image(painterResource(R.mipmap.ic_launcher_foreground), null, Modifier.requiredSize(93.dp))
        }
        Column(Modifier.weight(1f).padding(start = 16.dp)) {
            Text("Cadence", style = pal.title)
            Text("Version ${updater.installed}", style = pal.caption, color = pal.secondaryText)
            Text(
                "${library.tracks.size} songs · ${library.albums.size} albums · $hours h", Modifier.padding(top = 2.dp),
                style = pal.caption, color = pal.secondaryText, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** The switches people reach for most. Hold the equalizer to open it. */
@Composable
private fun QuickTiles() {
    val ui = LocalUi.current
    val player = LocalPlayer.current
    val equalizer = LocalEqualizer.current
    Column(Modifier.padding(start = 20.dp, end = 20.dp, top = 12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            QuickTile(Icons.Rounded.Equalizer, "Equalizer", equalizer.isEnabled, Modifier.weight(1f), { ui.showEqualizer = true }) {
                equalizer.changeEnabled(!equalizer.isEnabled)
            }
            QuickTile(Icons.Rounded.Verified, "Bit-Perfect", player.bitPerfect, Modifier.weight(1f)) { player.changeBitPerfect(!player.bitPerfect) }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            QuickTile(Icons.AutoMirrored.Rounded.VolumeUp, "Even Volume", player.evenVolume, Modifier.weight(1f)) { player.changeEvenVolume(!player.evenVolume) }
            QuickTile(Icons.Rounded.ContentCut, "Skip Silence", player.skipSilence, Modifier.weight(1f)) { player.changeSkipSilence(!player.skipSilence) }
        }
    }
}

@Composable
private fun QuickTile(icon: ImageVector, title: String, on: Boolean, modifier: Modifier, onHold: (() -> Unit)? = null, onClick: () -> Unit) {
    val pal = LocalPalette.current
    val fill by animateColorAsState(if (on) pal.accent else pal.accent.copy(alpha = 0f), label = "tile")
    val color = if (on) onAccent(pal) else pal.text
    Column(
        modifier
            .card()
            .background(fill)
            .combinedClickable(
                role = Role.Switch, onLongClickLabel = if (onHold != null) "Open" else null, onLongClick = onHold, onClick = onClick,
            )
            .semantics { stateDescription = if (on) "On" else "Off" }
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(icon, null, Modifier.size(25.dp), tint = color)
        Column {
            Text(title, style = pal.list.copy(fontWeight = FontWeight.SemiBold), color = color, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(if (on) "On" else "Off", style = pal.caption, color = color.copy(alpha = 0.7f))
        }
    }
}

/** All themes as small pictures of the player. */
@Composable
private fun ThemeStrip() {
    val ui = LocalUi.current
    val pal = LocalPalette.current
    val systemDark = isSystemInDarkTheme()
    LazyRow(contentPadding = PaddingValues(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        items(AppTheme.entries, key = { it.name }) { theme ->
            val isChosen = ui.theme == theme
            Column(
                Modifier.width(92.dp).selectable(isChosen, role = Role.RadioButton) { ui.changeTheme(theme) },
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                val shape = RoundedCornerShape(18.dp)
                val look = remember(theme, systemDark) { Palette.of(theme, systemDark, null) }
                Canvas(
                    Modifier
                        .size(92.dp, 128.dp)
                        .border(if (isChosen) 3.dp else 1.dp, if (isChosen) pal.accent else pal.text.copy(alpha = 0.2f), shape)
                        .padding(if (isChosen) 5.dp else 1.dp)
                        .clip(RoundedCornerShape(if (isChosen) 13.dp else 17.dp))
                ) { drawThemePicture(theme, look) }
                Text(
                    theme.title, style = pal.caption.copy(fontWeight = if (isChosen) FontWeight.Bold else FontWeight.Medium),
                    color = if (isChosen) pal.text else pal.secondaryText, maxLines = 1,
                )
            }
        }
    }
}

private fun DrawScope.drawThemePicture(theme: AppTheme, look: Palette) {
    val w = size.width
    val h = size.height
    if (theme == AppTheme.Retro) {
        drawRect(Brush.verticalGradient(listOf(Color(0xFFDCB07A), Color(0xFFB98349))))
        drawCircle(Color(0xFF151413), w * 0.42f, Offset(w * 0.42f, h * 0.33f))
        drawCircle(Color(0xFFE8593A), w * 0.14f, Offset(w * 0.42f, h * 0.33f))
        drawLine(Color(0xFFF2F0EC), Offset(w * 0.9f, h * 0.08f), Offset(w * 0.72f, h * 0.45f), w * 0.04f, StrokeCap.Round)
        drawRoundRect(Color(0xFF0B2114), Offset(w * 0.1f, h * 0.68f), Size(w * 0.8f, h * 0.14f), CornerRadius(w * 0.04f))
        drawRect(Retro.lcdGreen, Offset(w * 0.17f, h * 0.735f), Size(w * 0.42f, h * 0.03f))
        drawCircle(Color(0xFFD4442A), w * 0.075f, Offset(w * 0.5f, h * 0.91f))
        return
    }
    drawRect(if (theme == AppTheme.Automatic) Color.White else look.background)
    if (theme == AppTheme.Automatic) {
        drawPath(Path().apply { moveTo(w, 0f); lineTo(w, h); lineTo(0f, h); close() }, Color(0xFF111113))
    }
    val cover = Size(w * 0.72f, w * 0.72f)
    val corner = Offset(w * 0.14f, h * 0.1f)
    if (look.isPaper) {
        drawRect(look.accent.copy(alpha = 0.55f), corner, cover)
        drawRect(look.text, corner, cover, style = Stroke(w * 0.025f))
    } else {
        drawRoundRect(Brush.linearGradient(listOf(Color(0xFF7A3F8F), Color(0xFFFF8A5C)), corner, corner + Offset(cover.width, cover.height)), corner, cover, CornerRadius(w * 0.09f))
    }
    val ink = if (theme == AppTheme.Automatic) Color(0xFF8B8B90) else look.text
    drawRoundRect(ink, Offset(w * 0.14f, h * 0.69f), Size(w * 0.46f, h * 0.035f), CornerRadius(w * 0.02f))
    drawRoundRect(ink.copy(alpha = 0.45f), Offset(w * 0.14f, h * 0.755f), Size(w * 0.3f, h * 0.028f), CornerRadius(w * 0.02f))
    if (look.isPaper) drawCircle(look.accent, w * 0.07f, Offset(w * 0.5f, h * 0.89f), style = Stroke(w * 0.025f))
    else drawCircle(ink, w * 0.075f, Offset(w * 0.5f, h * 0.89f))
}

@Composable
private fun CategoryRow(category: Category, value: String?, onOpen: (Category) -> Unit) =
    LinkRow(category.title, value, category.icon, category.color) { onOpen(category) }

/** Between two rows of a group, in line with their text. */
@Composable
private fun Line() = Spacer(Modifier.padding(start = 62.dp).fillMaxWidth().height(0.5.dp).background(LocalPalette.current.line))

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
        Column(Modifier.fillMaxWidth().card()) { rows() }
        if (note != null) Text(note, Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp), style = pal.caption, color = pal.secondaryText)
    }
}

@Composable
private fun LinkRow(title: String, value: String? = null, icon: ImageVector? = null, color: Color? = null, onClick: () -> Unit) {
    val pal = LocalPalette.current
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(start = 16.dp, end = 12.dp).heightIn(min = 54.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            // Paper and Retro have few colours of their own and keep to them.
            if (color != null && pal.look == Look.Plain) {
                Box(Modifier.size(32.dp).clip(RoundedCornerShape(9.dp)).background(color), contentAlignment = Alignment.Center) {
                    Icon(icon, null, Modifier.size(20.dp), tint = Color.White)
                }
            } else {
                Box(Modifier.size(32.dp), contentAlignment = Alignment.Center) { Icon(icon, null, Modifier.size(24.dp), tint = pal.accent) }
            }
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
    ThemeStrip()
    Group("Accent Colour", "For switches, sliders and the song that is playing. Albums and the player take their colour from the cover.") {
        FlowRow(Modifier.padding(14.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            for (choice in AccentChoice.entries) AccentDot(choice, ui.accent == choice) { ui.changeAccent(choice) }
        }
    }
    Group("Player") {
        ToggleRow("Song Wave", "Shows the song's own wave, moving with the music, instead of a plain seek bar.", ui.songWave) { ui.changeSongWave(it) }
    }
    Group("Performance", if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) "Frosted glass needs Android 12 or later." else null) {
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
    Group(note = "MIT License. Fonts: Inter, Patrick Hand and Share Tech Mono, SIL Open Font License. Stations: Radio Browser.") {
        InfoRow("Cadence ${LocalApp.current.updater.installed}", "A music and radio player for Android.")
        LinkRow("Source Code on GitHub", icon = Icons.Rounded.Code) {
            runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/${Updater.REPOSITORY}"))) }
        }
    }
}
