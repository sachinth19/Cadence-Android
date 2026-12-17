package com.sachinth19.cadence.ui

import android.Manifest
import android.app.Activity
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.Text
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import com.sachinth19.cadence.CadenceApp
import kotlinx.coroutines.launch

/** Opens Android's pickers for adding music. */
class Importer(val addFolder: () -> Unit, val addFiles: () -> Unit)

@Composable
private fun rememberImporter(app: CadenceApp): Importer {
    val folder = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) app.library.addFolder(uri)
    }
    val files = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isNotEmpty()) app.library.addFiles(uris)
    }
    return remember(folder, files) {
        Importer(addFolder = { folder.launch(null) }, addFiles = { files.launch(arrayOf("audio/*", "application/ogg", "application/x-flac")) })
    }
}

@Composable
fun CadenceRoot(app: CadenceApp) {
    CompositionLocalProvider(
        LocalApp provides app,
        LocalPlayer provides app.player,
        LocalLibrary provides app.library,
        LocalEqualizer provides app.equalizer,
        LocalArtwork provides app.artwork,
        LocalUi provides app.ui,
    ) {
        CadenceTheme(app.ui) {
            val ui = app.ui
            val pal = LocalPalette.current
            // The Retro Deck's panels are light aluminium although the theme is dark.
            val showLyrics = ui.sheet == Sheet.Lyrics
            val coverLook = usesCoverLook() && ui.showPlayer && !ui.showEqualizer && !ui.showSettings
            val onMetal = pal.isRetro && (ui.showPlayer || ui.showEqualizer) && !ui.showSettings
            val light = !showLyrics && !coverLook && (!pal.isDark || onMetal)
            SystemBarIcons(darkStatus = light, darkNavigation = light || (pal.isRetro && !ui.showSettings && !showLyrics))
            val importer = rememberImporter(app)
            NotificationPermission()

            Box(
                Modifier
                    .fillMaxSize()
                    .background(pal.background)
                    .then(if (pal.isTerminal) Modifier.scanlinesBehind(0.10f) else if (pal.isPaper) Modifier.paperDots() else Modifier)
            ) {
                CompositionLocalProvider(
                    LocalVisualsActive provides !ui.isCovered
                ) { LibraryScaffold(importer) }

                AnimatedVisibility(ui.showPlayer, enter = slideInVertically { it }, exit = slideOutVertically { it }) {
                    BackHandler { ui.showPlayer = false }
                    CompositionLocalProvider(LocalVisualsActive provides (!ui.showEqualizer && !showLyrics)) {
                        NowPlayingScreen(importer)
                    }
                }
                AnimatedVisibility(ui.showEqualizer, enter = slideInVertically { it }, exit = slideOutVertically { it }) {
                    BackHandler { ui.showEqualizer = false }
                    EqualizerScreen()
                }
                AnimatedVisibility(ui.showSettings, enter = slideInVertically { it }, exit = slideOutVertically { it }) {
                    BackHandler { ui.showSettings = false }
                    SettingsScreen(importer)
                }
                AnimatedVisibility(showLyrics, enter = slideInVertically { it }, exit = slideOutVertically { it }) {
                    BackHandler { ui.sheet = null }
                    LyricsScreen()
                }
            }

            when (ui.sheet) {
                Sheet.Queue -> QueueSheet { ui.sheet = null }
                Sheet.Options -> OptionsSheet { ui.sheet = null }
                Sheet.Song -> SongSheet { ui.sheet = null }
                Sheet.Ringtone -> RingtoneSheet { ui.sheet = null }
                Sheet.SoundDetails -> SoundDetailsSheet { ui.sheet = null }
                Sheet.Lyrics, null -> Unit
            }
            RenameDialog()
            EditTrackDialog()
            SmartPlaylistDialog()
            UpdateDialog()
        }
    }
}

/** Asks once, when the first song starts, so the playback notification can appear on Android 13 and later. */
@Composable
private fun NotificationPermission() {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
    val ui = LocalUi.current
    val context = LocalContext.current
    val isPlaying = LocalPlayer.current.isPlaying
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
    LaunchedEffect(isPlaying) {
        val permission = Manifest.permission.POST_NOTIFICATIONS
        val granted = ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED
        if (isPlaying && !granted && !ui.askedForNotifications) {
            ui.askedForNotifications = true
            launcher.launch(permission)
        }
    }
}

/** Chooses dark or light icons for the status and navigation bars. */
@Composable
private fun SystemBarIcons(darkStatus: Boolean, darkNavigation: Boolean) {
    val view = LocalView.current
    SideEffect {
        val window = (view.context as? Activity)?.window ?: return@SideEffect
        WindowCompat.getInsetsController(window, view).apply {
            isAppearanceLightStatusBars = darkStatus
            isAppearanceLightNavigationBars = darkNavigation
        }
    }
}

@Composable
private fun LibraryScaffold(importer: Importer) {
    val ui = LocalUi.current
    val pal = LocalPalette.current
    val library = LocalLibrary.current
    val drawer = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()

    ModalNavigationDrawer(
        drawerState = drawer,
        drawerContent = {
            ModalDrawerSheet(Modifier.width(300.dp).drawerEdge(pal), drawerContainerColor = pal.sidebar, drawerContentColor = pal.text) {
                Sidebar(importer) { page ->
                    ui.open(page)
                    scope.launch { drawer.close() }
                }
            }
        },
    ) {
        BackHandler(drawer.isOpen) { scope.launch { drawer.close() } }
        BackHandler(!drawer.isOpen && ui.searching) { ui.closeSearch() }
        BackHandler(!drawer.isOpen && !ui.searching && ui.page != Page.Songs && !ui.isCovered) {
            ui.open(
                when (ui.page) {
                    is Page.AlbumDetail -> Page.Albums
                    is Page.ArtistDetail -> Page.Artists
                    else -> Page.Songs
                }
            )
        }
        Column(Modifier.fillMaxSize()) {
            Column(
                Modifier
                    .weight(1f)
                    .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
            ) {
                TopBar { scope.launch { drawer.open() } }
                library.importStatus?.let {
                    Text(it, Modifier.padding(horizontal = 16.dp, vertical = 4.dp), style = pal.caption, color = pal.accent)
                }
                Box(Modifier.weight(1f).fillMaxWidth()) { LibraryPage(ui.page, importer) }
            }
            MiniPlayer()
        }
    }
}

/** In Pitch Black the menu and the page are the same black, so a line marks the edge. */
private fun Modifier.drawerEdge(pal: Palette) = if (pal.theme != AppTheme.PitchBlack) this else drawWithContent {
    drawContent()
    drawRect(Color.White.copy(alpha = 0.22f), Offset(size.width - 1.dp.toPx(), 0f), Size(1.dp.toPx(), size.height))
}

@Composable
private fun TopBar(onMenu: () -> Unit) {
    val ui = LocalUi.current
    val pal = LocalPalette.current
    Row(
        Modifier.fillMaxWidth().height(56.dp).padding(start = 4.dp, end = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconKey(Icons.Filled.Menu, "Library menu", onMenu)
        if (ui.searching) {
            val focus = remember { FocusRequester() }
            LaunchedEffect(Unit) { focus.requestFocus() }
            BasicTextField(
                ui.search, { ui.search = it },
                Modifier.weight(1f).padding(horizontal = 8.dp).focusRequester(focus),
                textStyle = pal.list.copy(fontSize = 16.sp, color = pal.text),
                singleLine = true,
                cursorBrush = SolidColor(pal.accent),
                decorationBox = { field ->
                    Box(contentAlignment = Alignment.CenterStart) {
                        if (ui.search.isEmpty()) {
                            Text("Songs, artists, albums", style = pal.list.copy(fontSize = 16.sp), color = pal.secondaryText, maxLines = 1)
                        }
                        field()
                    }
                },
            )
            IconKey(Icons.Filled.Close, "Close search", { ui.closeSearch() })
        } else {
            Text(
                if (pal.isTerminal) "> cadence" else pal.label("Cadence"),
                Modifier.weight(1f).padding(horizontal = 4.dp),
                style = pal.list.copy(fontSize = 17.sp, fontWeight = FontWeight.Bold)
                    .let { if (pal.glow > 0) it.glow(pal.accent, pal.glow) else it.copy(color = pal.text) },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            IconKey(Icons.Filled.Search, "Search", { ui.searching = true })
        }
        IconKey(Icons.Filled.Tune, "Playback options", { ui.sheet = Sheet.Options })
        if (ui.showVisualizer && !ui.searching) {
            HSpace(4.dp)
            MiniVisualizer(Modifier.width(84.dp).height(24.dp))
        }
    }
}

@Composable
private fun RenameDialog() {
    val ui = LocalUi.current
    val library = LocalLibrary.current
    val playlist = ui.renamingPlaylist?.let(library::playlist) ?: return
    NameDialog("Rename Playlist", playlist.name, "Rename", { ui.renamingPlaylist = null }) { library.rename(playlist.id, it) }
}
