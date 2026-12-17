package com.sachinth19.cadence.ui

import android.Manifest
import android.app.Activity
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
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
        CadenceTheme {
            val ui = app.ui
            val pal = LocalPalette.current
            val showLyrics = ui.sheet == Sheet.Lyrics
            // The player and the lyrics are dark in every theme.
            val onCover = showLyrics || (ui.showPlayer && !ui.showEqualizer && !ui.showSettings)
            // The Retro player stands on light wood.
            val onWood = pal.isRetro && onCover && !showLyrics
            SystemBarIcons(dark = onWood || (!pal.isDark && !onCover))
            val importer = rememberImporter(app)
            NotificationPermission()

            Box(Modifier.fillMaxSize().background(pal.background)) {
                CompositionLocalProvider(LocalVisualsActive provides !ui.isCovered) { Pages(importer) }

                AnimatedVisibility(ui.showPlayer, enter = slideInVertically { it }, exit = slideOutVertically { it }) {
                    BackHandler { ui.showPlayer = false }
                    CompositionLocalProvider(LocalVisualsActive provides (!ui.showEqualizer && !showLyrics)) { NowPlayingScreen() }
                }
                AnimatedVisibility(ui.showSettings, enter = slideInVertically { it }, exit = slideOutVertically { it }) {
                    SettingsScreen(importer)
                }
                AnimatedVisibility(ui.showEqualizer, enter = slideInVertically { it }, exit = slideOutVertically { it }) {
                    BackHandler { ui.showEqualizer = false }
                    EqualizerScreen()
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

/** The open tab's page with the floating bar on top of it. */
@Composable
private fun Pages(importer: Importer) {
    val ui = LocalUi.current
    val pal = LocalPalette.current
    val library = LocalLibrary.current
    val glass = rememberGlass()
    val fold = remember { BarFold() }
    val states = rememberSaveableStateHolder()
    BackHandler(ui.canGoBack && !ui.isCovered) { ui.back() }
    LaunchedEffect(ui.page) { fold.isFolded = false }

    Box(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxSize().glassSource(glass).background(pal.background).nestedScroll(fold)) {
            AnimatedContent(
                ui.page, transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(120)) }, label = "page",
            ) { page ->
                // Lists stay where they were when their page is opened again.
                states.SaveableStateProvider(page.toString()) { LibraryPage(page, importer) }
            }
        }
        CompositionLocalProvider(LocalGlass provides glass) {
            Column(Modifier.align(Alignment.BottomCenter), horizontalAlignment = Alignment.CenterHorizontally) {
                library.importStatus?.let {
                    Text(
                        it, Modifier.frosted(CircleShape).padding(horizontal = 16.dp, vertical = 8.dp),
                        style = pal.caption.copy(fontWeight = FontWeight.Medium), color = pal.text,
                    )
                }
                BottomBar(fold)
            }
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
private fun SystemBarIcons(dark: Boolean) {
    val view = LocalView.current
    SideEffect {
        val window = (view.context as? Activity)?.window ?: return@SideEffect
        WindowCompat.getInsetsController(window, view).apply {
            isAppearanceLightStatusBars = dark
            isAppearanceLightNavigationBars = dark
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
