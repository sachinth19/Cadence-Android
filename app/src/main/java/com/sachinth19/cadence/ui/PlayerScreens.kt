package com.sachinth19.cadence.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Eject
import androidx.compose.material.icons.filled.Equalizer
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Forward10
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Lyrics
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PauseCircle
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.RepeatOne
import androidx.compose.material.icons.filled.Replay10
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sachinth19.cadence.data.RepeatMode
import com.sachinth19.cadence.data.formatTime
import kotlin.math.max
import kotlin.math.roundToInt

private fun repeatLabel(mode: RepeatMode) = if (mode == RepeatMode.One) "RPT1" else "RPT"

// Mini player

/** The bar under the library. Tap it to open the full player. */
@Composable
fun MiniPlayer() {
    val ui = LocalUi.current
    val pal = LocalPalette.current
    val interaction = remember { MutableInteractionSource() }
    val open = Modifier.clickable(interaction, indication = null, onClickLabel = "Open player") { ui.showPlayer = true }
    val insets = Modifier.windowInsetsPadding(
        WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal)
    )
    if (pal.isRetro) RetroMiniPlayer(open, insets) else ModernMiniPlayer(open, insets)
}

@Composable
private fun RetroMiniPlayer(open: Modifier, insets: Modifier) {
    val app = LocalApp.current
    val player = LocalPlayer.current
    val equalizer = LocalEqualizer.current
    val preview = remember { mutableStateOf<Float?>(null) }
    Row(open.fillMaxWidth().brushedMetal().then(insets).height(84.dp), verticalAlignment = Alignment.CenterVertically) {
        Spacer(Modifier.width(10.dp).fillMaxHeight().walnut())
        LcdGlass(Modifier.weight(1f).padding(horizontal = 10.dp).height(62.dp)) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                LcdMarquee(player.current?.let { "${it.title}  —  ${it.artist}".uppercase() } ?: "NO RECORD")
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                    LcdTime(preview.value?.let { it * player.duration } ?: player.currentTime, 15f)
                    LedProgress(preview, Modifier.padding(start = 12.dp).weight(1f).height(24.dp))
                }
            }
        }
        LedKey("EQ", equalizer.isEnabled) { equalizer.changeEnabled(!equalizer.isEnabled) }
        HSpace(5.dp)
        RetroIconKey(
            if (player.isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
            if (player.isPlaying) "Pause" else "Play",
            app::toggle,
            Modifier.height(44.dp),
        )
        HSpace(5.dp)
        RetroIconKey(Icons.Filled.SkipNext, "Next", { player.next() }, Modifier.height(44.dp))
        HSpace(10.dp)
        Spacer(Modifier.width(10.dp).fillMaxHeight().walnut())
    }
}

/** Song position as a row of LCD segments that grow while a finger drags along them. */
@Composable
private fun LedProgress(preview: MutableState<Float?>, modifier: Modifier) {
    val player = LocalPlayer.current
    Spacer(modifier.seekGestures(preview, tap = false).drawBehind {
        val count = 24
        val gap = 2.dp.toPx()
        val w = (size.width - gap * (count - 1)) / count
        val h = (if (preview.value != null) 14 else 6).dp.toPx()
        val lit = ((preview.value ?: player.progress) * count).roundToInt()
        for (i in 0 until count) {
            drawRect(Retro.lcdGreen.copy(alpha = if (i < lit) 0.9f else 0.1f), Offset(i * (w + gap), (size.height - h) / 2), Size(w, h))
        }
    })
}

@Composable
private fun ModernMiniPlayer(open: Modifier, insets: Modifier) {
    val app = LocalApp.current
    val player = LocalPlayer.current
    val pal = LocalPalette.current
    Column(open.fillMaxWidth().playerBackground()) {
        SeekLine()
        Row(
            insets.padding(start = 12.dp, end = 4.dp).height(56.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Cover(player.current?.artworkKey, Modifier.size(46.dp), corner = if (pal.theme == AppTheme.PitchBlack) 4.dp else 6.dp)
            Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                Text(
                    player.current?.title ?: "Not Playing",
                    style = pal.list.copy(fontWeight = FontWeight.Bold), color = pal.text,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
                Text(
                    player.current?.artist ?: "Cadence", style = pal.caption, color = pal.secondaryText,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
            EqSwitch()
            IconKey(
                if (player.isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                if (player.isPlaying) "Pause" else "Play",
                app::toggle,
                tint = if (pal.glow > 0) pal.accent else pal.text, size = 30.dp,
            )
            IconKey(Icons.Filled.SkipNext, "Next", { player.next() }, size = 26.dp)
        }
    }
}

// Full player

@Composable
fun NowPlayingScreen(importer: Importer) {
    when {
        !LocalPalette.current.isRetro -> ModernPlayer()
        LocalUi.current.retroPlayer == RetroPlayer.Turntable -> TurntableDeck()
        else -> RetroDeck(importer)
    }
}

/** Swallows taps so they don't reach the library underneath. */
@Composable
fun Modifier.blockTouches(): Modifier =
    clickable(remember { MutableInteractionSource() }, indication = null, onClick = {})

@Composable
private fun ModernPlayer() {
    if (usesCoverLook()) {
        val pal = coverPalette()
        Box(Modifier.fillMaxSize().blockTouches()) {
            CoverBackdrop(dim = 0.45f, Modifier.fillMaxSize())
            CompositionLocalProvider(LocalPalette provides pal, LocalContentColor provides pal.text) {
                PlayerPage(Modifier.fillMaxSize())
            }
        }
    } else {
        PlayerPage(Modifier.fillMaxSize().background(LocalPalette.current.background).playerBackground().blockTouches())
    }
}

@Composable
private fun PlayerPage(modifier: Modifier) {
    val ui = LocalUi.current
    val pal = LocalPalette.current
    Column(modifier.windowInsetsPadding(WindowInsets.safeDrawing)) {
        Row(Modifier.fillMaxWidth().height(56.dp).padding(start = 4.dp, end = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            IconKey(Icons.Filled.KeyboardArrowDown, "Close player", { ui.showPlayer = false }, size = 30.dp)
            Spacer(Modifier.weight(1f))
            FavouriteKey()
            IconKey(Icons.Filled.Lyrics, "Lyrics", { ui.sheet = Sheet.Lyrics })
            IconKey(Icons.Filled.Tune, "Playback options", { ui.sheet = Sheet.Options })
            IconKey(Icons.Filled.MoreVert, "Song options", { ui.sheet = Sheet.Song })
        }
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
            if (maxWidth > maxHeight) {
                Row(Modifier.fillMaxSize().padding(horizontal = 24.dp), verticalAlignment = Alignment.CenterVertically) {
                    LargeCover(Modifier.fillMaxHeight().aspectRatio(1f).padding(vertical = 8.dp))
                    HSpace(28.dp)
                    Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) { ModernControls() }
                }
            } else {
                val cover = minOf(maxWidth - 48.dp, maxHeight - (if (pal.isPaper) 350.dp else 370.dp)).coerceAtLeast(120.dp)
                Column(
                    Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    LargeCover(Modifier.size(cover))
                    Spacer(Modifier.height(20.dp))
                    ModernControls()
                }
            }
        }
    }
}

@Composable
private fun LargeCover(modifier: Modifier) {
    val key = LocalPlayer.current.current?.artworkKey
    when {
        LocalPalette.current.isPaper -> PaperCover(key, modifier)
        LocalPalette.current.isTerminal -> Cover(key, modifier, pixels = 1000, corner = 0.dp)
        else -> Cover(key, modifier, pixels = 1000, corner = 12.dp)
    }
}

/** Heart for the current song. */
@Composable
private fun FavouriteKey() {
    val library = LocalLibrary.current
    val pal = LocalPalette.current
    val id = LocalPlayer.current.current?.id
    val isOn = id != null && library.isFavourite(id)
    IconKey(
        if (isOn) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
        if (isOn) "Remove from Favourites" else "Add to Favourites",
        { id?.let { library.toggleFavourite(setOf(it)) } },
        tint = if (isOn) pal.accent else pal.text, enabled = id != null,
    )
}

@Composable
private fun ModernControls() {
    val app = LocalApp.current
    val player = LocalPlayer.current
    val ui = LocalUi.current
    val pal = LocalPalette.current
    val track = player.current
    val preview = remember { mutableStateOf<Float?>(null) }
    val shown = preview.value?.let { it * player.duration } ?: player.currentTime

    Text(
        track?.title ?: "Not Playing", Modifier.fillMaxWidth(),
        style = pal.heading.copy(fontSize = if (pal.isPaper) 36.sp else 22.sp), maxLines = 1, overflow = TextOverflow.Ellipsis,
    )
    if (pal.isPaper) Spacer(Modifier.fillMaxWidth().height(12.dp).wavyUnderline(pal.accent))
    Text(
        track?.let { "${it.artist} — ${it.album}" } ?: " ", Modifier.fillMaxWidth().padding(top = 2.dp),
        style = pal.list, color = pal.secondaryText, maxLines = 1, overflow = TextOverflow.Ellipsis,
    )
    Spacer(Modifier.height(10.dp))
    SongWave(preview)
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(formatTime(shown), style = pal.caption, color = pal.secondaryText)
        Box(Modifier.weight(1f).padding(horizontal = 6.dp), contentAlignment = Alignment.Center) {
            StatusBadges(Modifier.clickable(onClickLabel = "Sound details") { ui.sheet = Sheet.SoundDetails })
        }
        Text("-" + formatTime(max(player.duration - shown, 0.0)), style = pal.caption, color = pal.secondaryText)
    }
    if (pal.isPaper) {
        Row(
            Modifier.fillMaxWidth().padding(vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(28.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SketchButton(Icons.Filled.SkipPrevious, "Previous", 60.dp, { player.previous() })
            SketchButton(
                if (player.isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                if (player.isPlaying) "Pause" else "Play", 84.dp, app::toggle, pal.accent,
            )
            SketchButton(Icons.Filled.SkipNext, "Next", 60.dp, { player.next() })
        }
    } else {
        Row(
            Modifier.fillMaxWidth().padding(vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconKey(Icons.Filled.Replay10, "Back 10 seconds", { player.skip(-10.0) }, size = 28.dp)
            IconKey(Icons.Filled.SkipPrevious, "Previous", { player.previous() }, size = 38.dp)
            IconKey(
                if (player.isPlaying) Icons.Filled.PauseCircle else Icons.Filled.PlayCircle,
                if (player.isPlaying) "Pause" else "Play", app::toggle,
                tint = if (pal.glow > 0) pal.accent else pal.text, size = 72.dp,
            )
            IconKey(Icons.Filled.SkipNext, "Next", { player.next() }, size = 38.dp)
            IconKey(Icons.Filled.Forward10, "Forward 10 seconds", { player.skip(10.0) }, size = 28.dp)
        }
        val volume = rememberSystemVolume()
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.AutoMirrored.Filled.VolumeUp, null, Modifier.size(20.dp), tint = pal.secondaryText)
            HSpace(10.dp)
            Fader(volume.value, volume::change, "Volume", Modifier.weight(1f))
        }
    }
    Row(Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 8.dp)) {
        PlayerTab(Icons.Filled.Shuffle, "Shuffle", player.shuffle) { player.toggleShuffle() }
        PlayerTab(
            if (player.repeatMode == RepeatMode.One) Icons.Filled.RepeatOne else Icons.Filled.Repeat,
            if (player.repeatMode == RepeatMode.One) "Repeat 1" else "Repeat", player.repeatMode != RepeatMode.Off,
        ) { player.cycleRepeat() }
        PlayerTab(Icons.Filled.Equalizer, "EQ", LocalEqualizer.current.isEnabled && !player.bitPerfect) { ui.showEqualizer = true }
        PlayerTab(Icons.AutoMirrored.Filled.QueueMusic, "Up Next", false) { ui.sheet = Sheet.Queue }
    }
}

/** Icon with a label; in the accent colour while it is on. */
@Composable
private fun RowScope.PlayerTab(icon: ImageVector, text: String, isOn: Boolean, onClick: () -> Unit) {
    val pal = LocalPalette.current
    val color = if (isOn) pal.accent else pal.secondaryText
    Column(
        Modifier
            .weight(1f)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { if (isOn) contentDescription = "$text, on" }
            .padding(vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        Icon(icon, null, Modifier.size(22.dp), tint = color)
        Text(text, style = pal.caption, color = color, maxLines = 1)
    }
}

// Retro Deck

@Composable
private fun RetroDeck(importer: Importer) {
    val preview = remember { mutableStateOf<Float?>(null) }
    Row(Modifier.fillMaxSize().brushedMetal().blockTouches()) {
        Spacer(Modifier.width(14.dp).fillMaxHeight().walnut())
        BoxWithConstraints(Modifier.weight(1f).fillMaxHeight().windowInsetsPadding(WindowInsets.safeDrawing)) {
            val pad = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
            when {
                maxWidth > maxHeight -> Column(
                    Modifier.fillMaxSize().verticalScroll(rememberScrollState()).then(pad),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    DeckHeader()
                    Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            DeckCassette(Modifier.height(150.dp))
                            TransportKeys(importer)
                            DeckKeys()
                        }
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            LcdPanel()
                            Scrubber(preview)
                            VuAndVolume(90.dp)
                        }
                    }
                }
                maxHeight < 680.dp -> Column(
                    Modifier.fillMaxSize().verticalScroll(rememberScrollState()).then(pad),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) { DeckPortrait(importer, preview, Modifier.height(150.dp)) }
                else -> Column(
                    Modifier.fillMaxSize().then(pad),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) { DeckPortrait(importer, preview, Modifier.weight(1f)) }
            }
        }
        Spacer(Modifier.width(14.dp).fillMaxHeight().walnut())
    }
}

@Composable
private fun ColumnScope.DeckPortrait(importer: Importer, preview: MutableState<Float?>, cassette: Modifier) {
    DeckHeader()
    DeckCassette(cassette)
    LcdPanel()
    Scrubber(preview)
    VuAndVolume(104.dp)
    TransportKeys(importer)
    DeckKeys()
    Text("STEREO CASSETTE DECK  ·  MODEL CD-2", Modifier.align(Alignment.CenterHorizontally), style = Retro.engraved())
}

@Composable
private fun DeckHeader() {
    val ui = LocalUi.current
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        RetroIconKey(Icons.Filled.KeyboardArrowDown, "Close player", { ui.showPlayer = false })
        Text("CADENCE", Modifier.weight(1f), style = Retro.engraved(17f))
        RetroIconKey(Icons.Filled.Lyrics, "Lyrics", { ui.sheet = Sheet.Lyrics })
        RetroIconKey(Icons.Filled.MoreVert, "Song options", { ui.sheet = Sheet.Song })
        RetroIconKey(Icons.Filled.Tune, "Playback options", { ui.sheet = Sheet.Options })
    }
}

@Composable
private fun DeckCassette(modifier: Modifier) {
    val track = LocalPlayer.current.current
    Cassette(track?.title ?: "Cadence Mix", track?.artist ?: "Side A", modifier.fillMaxWidth())
}

/** The green display. [seconds] replaces the time while the song is being dragged. */
@Composable
fun LcdPanel(timeSize: Float = 28f, titleSize: Float = 14f, spectrum: Dp = 34.dp, seconds: Double? = null) {
    val player = LocalPlayer.current
    val track = player.current
    LcdGlass(Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    when {
                        player.isPlaying -> Icons.Filled.PlayArrow
                        track == null -> Icons.Filled.Stop
                        else -> Icons.Filled.Pause
                    },
                    null, Modifier.size(16.dp), tint = Retro.lcdGreen,
                )
                HSpace(8.dp)
                LcdTime(seconds ?: player.currentTime, timeSize)
                Spacer(Modifier.weight(1f))
                Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    LcdText(if (track == null) "TRK --/--" else "TRK %02d/%02d".format(player.currentIndex + 1, player.queue.size))
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Indicator("A-B", player.loopEnd != null)
                        Indicator("SLP", player.sleepTimerActive)
                        Indicator("SHUF", player.shuffle)
                        Indicator(repeatLabel(player.repeatMode), player.repeatMode != RepeatMode.Off)
                    }
                }
            }
            LcdMarquee(
                track?.let { "${it.artist}  —  ${it.title}  ·  ${it.album}".uppercase() }
                    ?: "CADENCE  ·  TAP A SONG TO PLAY",
                size = titleSize,
            )
            LedSpectrum(Modifier.fillMaxWidth().height(spectrum))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                LcdText(player.formatInfo.ifEmpty { if (track == null) "NO RECORD" else track.format })
                player.quality?.let { LcdText(it.title.uppercase()) }
                if (player.rate != 1f) LcdText(speedLabel(player.rate))
                LcdText("-" + formatTime(max(player.duration - (seconds ?: player.currentTime), 0.0)))
            }
        }
    }
}

@Composable
private fun LcdText(text: String) =
    Text(text, style = Retro.lcd(12f).glow(Retro.lcdGreen.copy(alpha = 0.85f), 2f), maxLines = 1)

@Composable
private fun Indicator(text: String, on: Boolean) {
    val style = Retro.lcd(11f)
    Text(
        text,
        style = if (on) style.glow(Retro.lcdGreen, 2f) else style.copy(color = Retro.lcdGreen.copy(alpha = 0.12f)),
        maxLines = 1,
    )
}

@Composable
private fun VuAndVolume(height: Dp) {
    val volume = rememberSystemVolume()
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(
            Modifier
                .weight(1f)
                .height(height)
                .background(Color.Black.copy(alpha = 0.85f), RoundedCornerShape(6.dp))
                .padding(7.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            VuMeter(0, Modifier.weight(1f).fillMaxHeight())
            VuMeter(1, Modifier.weight(1f).fillMaxHeight())
        }
        Knob(volume.value, volume::change, "VOLUME", 56.dp)
    }
}

@Composable
private fun TransportKeys(importer: Importer) {
    val player = LocalPlayer.current
    val library = LocalLibrary.current
    val key = Modifier.height(46.dp)
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        KeySlot { RetroIconKey(Icons.Filled.SkipPrevious, "Previous", { player.previous() }, it.then(key)) }
        KeySlot {
            RetroIconKey(
                Icons.Filled.PlayArrow, "Play",
                { if (player.current == null) player.play(library.defaultOrder) else player.resume() },
                it.then(key), latched = player.isPlaying,
            )
        }
        KeySlot {
            RetroIconKey(
                Icons.Filled.Pause, "Pause", { player.pause() },
                it.then(key), latched = !player.isPlaying && player.current != null,
            )
        }
        KeySlot { RetroIconKey(Icons.Filled.Stop, "Stop", { player.stopAndRewind() }, it.then(key)) }
        KeySlot { RetroIconKey(Icons.Filled.SkipNext, "Next", { player.next() }, it.then(key)) }
        KeySlot { RetroIconKey(Icons.Filled.Eject, "Add music", importer.addFolder, it.then(key)) }
    }
}

@Composable
private fun RowScope.KeySlot(content: @Composable (Modifier) -> Unit) =
    Box(Modifier.weight(1f)) { content(Modifier.fillMaxWidth()) }

@Composable
private fun DeckKeys() {
    val player = LocalPlayer.current
    val equalizer = LocalEqualizer.current
    val ui = LocalUi.current
    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        KeySlot { RetroKey({ player.skip(-10.0) }, it.fillMaxHeight(), description = "Back 10 seconds", padding = 3.dp) { KeyLabel("-10") } }
        KeySlot { slot -> LedKey("SHUF", player.shuffle, slot) { player.toggleShuffle() } }
        KeySlot { slot -> LedKey(repeatLabel(player.repeatMode), player.repeatMode != RepeatMode.Off, slot) { player.cycleRepeat() } }
        KeySlot { slot -> LedKey("EQ", equalizer.isEnabled, slot) { equalizer.changeEnabled(!equalizer.isEnabled) } }
        KeySlot { RetroKey({ ui.showEqualizer = true }, it.fillMaxHeight(), description = "Open equalizer", padding = 3.dp) { Icon(Icons.Filled.Equalizer, null, Modifier.size(18.dp)) } }
        KeySlot { RetroKey({ ui.sheet = Sheet.Queue }, it.fillMaxHeight(), description = "Up Next", padding = 3.dp) { Icon(Icons.AutoMirrored.Filled.QueueMusic, null, Modifier.size(18.dp)) } }
        KeySlot { RetroKey({ player.skip(10.0) }, it.fillMaxHeight(), description = "Forward 10 seconds", padding = 3.dp) { KeyLabel("+10") } }
    }
}

@Composable
private fun KeyLabel(text: String) =
    Text(text, style = retroKeyText.copy(fontSize = 10.sp, letterSpacing = 0.sp), color = LocalContentColor.current, maxLines = 1)
