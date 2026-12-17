package com.sachinth19.cadence.ui

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Forward10
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Replay10
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sachinth19.cadence.data.Lyrics
import com.sachinth19.cadence.data.RepeatMode
import com.sachinth19.cadence.data.formatTime
import com.sachinth19.cadence.data.isLive
import com.sachinth19.cadence.data.splitArtists
import kotlin.math.max
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

/** The full player over the blurred cover, in the cover's own colour. Pull it down to close. */
@Composable
fun NowPlayingScreen() {
    val ui = LocalUi.current
    val scope = rememberCoroutineScope()
    val offset = remember { Animatable(0f) }
    Box(
        Modifier
            .fillMaxSize()
            .graphicsLayer { translationY = offset.value }
            .blockTouches()
            .pointerInput(Unit) {
                detectVerticalDragGestures(
                    onDragEnd = {
                        if (offset.value > 120.dp.toPx()) ui.showPlayer = false else scope.launch { offset.animateTo(0f) }
                    },
                    onDragCancel = { scope.launch { offset.animateTo(0f) } },
                ) { event, amount ->
                    event.consume()
                    val target = (offset.value + amount).coerceAtLeast(0f)
                    scope.launch { offset.snapTo(target) }
                }
            }
    ) {
        if (LocalPalette.current.isRetro) {
            TurntableDeck()
            return@Box
        }
        CoverBackdrop(dim = if (LocalPalette.current.isPaper) 0.6f else 0.42f, Modifier.fillMaxSize())
        ProvidePalette(playerPalette()) {
            Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
                PlayerTop()
                BoxWithConstraints(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    val room = maxHeight
                    if (maxWidth > maxHeight) {
                        Row(Modifier.fillMaxSize().padding(horizontal = 28.dp), verticalAlignment = Alignment.CenterVertically) {
                            PlayerCover(Modifier.size(room - 16.dp))
                            HSpace(28.dp)
                            Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) { Controls() }
                        }
                    } else {
                        val cover = minOf(maxWidth - 56.dp, room - (if (LocalPalette.current.isPaper) 420.dp else 400.dp)).coerceAtLeast(120.dp)
                        Column(
                            Modifier.fillMaxSize().padding(horizontal = 28.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.SpaceEvenly,
                        ) {
                            PlayerCover(Modifier.size(cover))
                            Column { Controls() }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PlayerTop() {
    val ui = LocalUi.current
    val pal = LocalPalette.current
    val track = LocalPlayer.current.current
    val hasAlbum = track != null && !track.isLive && track.album.isNotBlank()
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Spacer(Modifier.padding(top = 6.dp).size(38.dp, 5.dp).background(pal.text.copy(alpha = 0.45f), CircleShape))
        Row(Modifier.fillMaxWidth().height(54.dp).padding(start = 10.dp, end = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            IconKey(Icons.Rounded.KeyboardArrowDown, "Close player", { ui.showPlayer = false }, size = 30.dp)
            Column(
                Modifier.weight(1f).padding(horizontal = 4.dp)
                    .clickable(enabled = hasAlbum, onClickLabel = "Show album") { track?.let { ui.show(Page.AlbumDetail(it.album)) } },
            ) {
                if (track != null && (hasAlbum || track.isLive)) {
                    Text(if (track.isLive) "Live" else "Playing from", style = pal.caption.copy(fontSize = pal.sp(11)), color = pal.secondaryText, maxLines = 1)
                    Text(
                        if (track.isLive) "Radio" else track.album, style = pal.caption.copy(fontWeight = FontWeight.SemiBold), color = pal.text,
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            FavouriteKey(pal.text, pal.accent)
            if (track?.isLive != true) IconKey(Icons.Rounded.Lyrics, "Lyrics", { ui.sheet = Sheet.Lyrics })
            IconKey(Icons.Rounded.Tune, "Playback options", { ui.sheet = Sheet.Options })
            IconKey(Icons.Rounded.MoreVert, "Song options", { ui.sheet = Sheet.Song })
        }
    }
}

/** The heart of the current song or station. */
@Composable
fun FavouriteKey(tint: Color, lit: Color) {
    val library = LocalLibrary.current
    val radio = LocalApp.current.radio
    val track = LocalPlayer.current.current
    val station = track?.takeIf { it.isLive }?.let(radio::station)
    val loved = when {
        track == null -> false
        track.isLive -> station != null && radio.isFavourite(station)
        else -> library.isFavourite(track.id)
    }
    IconKey(
        if (loved) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
        if (loved) "Remove from Favourites" else "Add to Favourites",
        {
            if (station != null) radio.toggleFavourite(station)
            else if (track != null && !track.isLive) library.toggleFavourite(setOf(track.id))
        },
        tint = if (loved) lit else tint, enabled = track != null,
    )
}

/** Swipe it sideways for the next or previous song. It steps back while the music is paused. */
@Composable
private fun PlayerCover(modifier: Modifier) {
    val player = LocalPlayer.current
    val isPaper = LocalPalette.current.isPaper
    val scope = rememberCoroutineScope()
    val offset = remember { Animatable(0f) }
    val scale by animateFloatAsState(
        if (player.isPlaying) 1f else 0.86f, spring(dampingRatio = 0.65f, stiffness = Spring.StiffnessMediumLow), label = "cover",
    )
    Crossfade(
        player.current?.artworkKey,
        modifier
            .graphicsLayer {
                translationX = offset.value
                scaleX = scale
                scaleY = scale
            }
            .pointerInput(player) {
                detectHorizontalDragGestures(
                    onDragEnd = {
                        val moved = offset.value
                        if (moved < -size.width / 4) player.next() else if (moved > size.width / 4) player.previous()
                        scope.launch { offset.animateTo(0f) }
                    },
                    onDragCancel = { scope.launch { offset.animateTo(0f) } },
                ) { event, amount ->
                    event.consume()
                    val target = offset.value + amount
                    scope.launch { offset.snapTo(target) }
                }
            },
        animationSpec = tween(350), label = "picture",
    ) { key ->
        if (isPaper) PaperCover(key, Modifier.fillMaxSize()) else Cover(key, Modifier.fillMaxSize(), pixels = 1000, corner = 16.dp)
    }
}

@Composable
private fun Controls() {
    val app = LocalApp.current
    val player = LocalPlayer.current
    val ui = LocalUi.current
    val pal = LocalPalette.current
    val track = player.current
    val preview = remember { mutableStateOf<Float?>(null) }
    val shown = preview.value?.let { it * player.duration } ?: player.currentTime

    Text(
        track?.title ?: "Not Playing", Modifier.fillMaxWidth().basicMarquee(),
        style = pal.title.copy(fontSize = if (pal.isPaper) 36.sp else 25.sp), maxLines = 1,
    )
    if (pal.isPaper) Spacer(Modifier.fillMaxWidth().height(11.dp).wavyUnderline(pal.accent))
    Text(
        track?.let { if (it.isLive) it.artist else "${it.artist} — ${it.album}" } ?: " ",
        Modifier.padding(top = 2.dp).clickable(enabled = track != null && !track.isLive, onClickLabel = "Show artist") {
            track?.let { ui.show(Page.ArtistDetail(splitArtists(it.artist).first())) }
        },
        style = pal.list, color = pal.secondaryText, maxLines = 1, overflow = TextOverflow.Ellipsis,
    )
    CurrentLine(Modifier.padding(top = 8.dp))
    if (ui.songWave) SongWave(preview) else SeekBar(preview)
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        Text(formatTime(shown), Modifier.align(Alignment.CenterStart), style = pal.caption, color = pal.secondaryText)
        StatusBadges(Modifier.clip(CircleShape).clickable(onClickLabel = "Sound details") { ui.sheet = Sheet.SoundDetails })
        Text(if (player.isLive) "Live" else "-" + formatTime(max(player.duration - shown, 0.0)), Modifier.align(Alignment.CenterEnd), style = pal.caption, color = pal.secondaryText)
    }
    Row(
        Modifier.fillMaxWidth().padding(vertical = 10.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconKey(Icons.Rounded.Replay10, "Back 10 seconds", { player.skip(-10.0) }, size = 30.dp, enabled = !player.isLive)
        IconKey(Icons.Rounded.SkipPrevious, "Previous", { player.previous() }, size = 42.dp)
        if (pal.isPaper) SketchButton(
            if (player.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
            if (player.isPlaying) "Pause" else "Play", 78.dp, app::toggle, pal.accent,
        ) else Box(
            Modifier.size(72.dp).clip(CircleShape).background(pal.text)
                .clickable(role = Role.Button, onClickLabel = if (player.isPlaying) "Pause" else "Play", onClick = app::toggle),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                if (player.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                if (player.isPlaying) "Pause" else "Play", Modifier.size(44.dp), tint = Color(0xFF1A1A1D),
            )
        }
        IconKey(Icons.Rounded.SkipNext, "Next", { player.next() }, size = 42.dp)
        IconKey(Icons.Rounded.Forward10, "Forward 10 seconds", { player.skip(10.0) }, size = 30.dp, enabled = !player.isLive)
    }
    val volume = rememberSystemVolume()
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.AutoMirrored.Rounded.VolumeUp, null, Modifier.size(22.dp), tint = pal.secondaryText)
        HSpace(10.dp)
        Fader(volume.value, volume::change, "Volume", Modifier.weight(1f))
    }
    Row(Modifier.fillMaxWidth().padding(top = 4.dp)) {
        PlayerTab(Icons.Rounded.Shuffle, "Shuffle", player.shuffle) { player.toggleShuffle() }
        PlayerTab(
            if (player.repeatMode == RepeatMode.One) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat,
            if (player.repeatMode == RepeatMode.One) "Repeat 1" else "Repeat", player.repeatMode != RepeatMode.Off,
        ) { player.cycleRepeat() }
        PlayerTab(Icons.Rounded.Equalizer, "EQ", LocalEqualizer.current.isEnabled && !player.bitPerfect) { ui.showEqualizer = true }
        PlayerTab(Icons.AutoMirrored.Rounded.QueueMusic, "Up Next", false) { ui.sheet = Sheet.Queue }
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
            .clip(RoundedCornerShape(14.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { if (isOn) contentDescription = "$text, on" }
            .padding(vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        Icon(icon, null, Modifier.size(23.dp), tint = color)
        Text(text, style = pal.caption.copy(fontSize = pal.sp(12)), color = color, maxLines = 1)
    }
}

/** Song position as a thick line that swells under the finger. */
@Composable
private fun SeekBar(preview: MutableState<Float?>) {
    val player = LocalPlayer.current
    val pal = LocalPalette.current
    val thickness by animateDpAsState(if (preview.value != null) 13.dp else 7.dp, label = "seek")
    Canvas(Modifier.fillMaxWidth().height(40.dp).seekGestures(preview, tap = true)) {
        drawLevel(if (player.isLive) 1f else preview.value ?: player.progress, thickness.toPx(), pal.accent)
    }
}

/** The line being sung. Tap it for all of the lyrics. Its place stays free when there are none. */
@Composable
private fun CurrentLine(modifier: Modifier) {
    val ui = LocalUi.current
    val player = LocalPlayer.current
    val pal = LocalPalette.current
    val store = LocalLibrary.current.lyrics
    // Stations have no lyrics, but many tell what they are playing.
    val track = player.current?.takeUnless { it.isLive }
    val lyrics by produceState<Lyrics?>(null, track?.id, ui.sheet == Sheet.Lyrics) {
        value = null
        value = track?.let { store.load(it)?.shown }
        if (track != null && value == null && ui.onlineLyrics && !store.searchedLately(track)) {
            value = try {
                if (store.search(track)) store.load(track)?.shown else null
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                null
            }
        }
    }
    val line by remember {
        derivedStateOf {
            val found = lyrics
            val live = player.liveLine
            when {
                live != null -> live
                found == null -> ""
                !found.isSynced -> "Lyrics"
                else -> found.lines.getOrNull(found.lineAt(player.currentTime + 0.25))?.text?.ifEmpty { "♪" } ?: "♪"
            }
        }
    }
    Box(modifier.fillMaxWidth().height(28.dp), contentAlignment = Alignment.CenterStart) {
        Crossfade(line, animationSpec = tween(250), label = "line") { text ->
            if (text.isNotEmpty()) {
                Row(
                    Modifier.clickable(enabled = !player.isLive, onClickLabel = "Show lyrics") { ui.sheet = Sheet.Lyrics },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text, Modifier.weight(1f, fill = false), style = pal.list.copy(fontWeight = FontWeight.SemiBold), color = pal.text,
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                    if (!player.isLive) Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, Modifier.size(20.dp), tint = pal.secondaryText)
                }
            }
        }
    }
}
