package com.sachinth19.cadence.ui

import android.content.Context
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.interaction.DragInteraction
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sachinth19.cadence.data.LoadedLyrics
import com.sachinth19.cadence.data.LyricLine
import com.sachinth19.cadence.data.Lyrics
import com.sachinth19.cadence.data.LyricsSource
import com.sachinth19.cadence.data.Track
import com.sachinth19.cadence.data.isLive
import java.util.Locale
import kotlin.math.abs
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** What the lyrics page is showing. */
private sealed interface LyricsState {
    data object Loading : LyricsState
    data object Searching : LyricsState
    data object Missing : LyricsState
    data object Offline : LyricsState
    data class Ready(val found: LoadedLyrics) : LyricsState
}

/** Lyrics over the blurred cover, following the song. Tap a line to jump to it. */
@Composable
fun LyricsScreen() {
    val ui = LocalUi.current
    val player = LocalPlayer.current
    val store = LocalLibrary.current.lyrics
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val pal = LocalPalette.current.let { theme -> remember(theme) { theme.onCover() } }
    val track = player.current
    var version by remember { mutableIntStateOf(0) }
    var searchAgain by remember { mutableStateOf(false) }
    var showMenu by remember { mutableStateOf(false) }
    var state by remember(track?.id) { mutableStateOf<LyricsState>(LyricsState.Loading) }

    LaunchedEffect(track?.id, version) {
        if (track == null || track.isLive) {
            state = LyricsState.Missing
            return@LaunchedEffect
        }
        val local = store.load(track)
        if (local != null) {
            state = LyricsState.Ready(local)
            return@LaunchedEffect
        }
        val mayAsk = searchAgain || (ui.onlineLyrics && !store.searchedLately(track))
        searchAgain = false
        if (!mayAsk) {
            state = LyricsState.Missing
            return@LaunchedEffect
        }
        state = LyricsState.Searching
        state = try {
            if (store.search(track)) store.load(track)?.let { LyricsState.Ready(it) } ?: LyricsState.Missing else LyricsState.Missing
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            LyricsState.Offline
        }
    }
    val search: () -> Unit = {
        searchAgain = true
        version++
    }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null || track == null) return@rememberLauncherForActivityResult
        scope.launch {
            if (store.choose(track, uri)) version++
            else Toast.makeText(context, "No lyrics found in that file.", Toast.LENGTH_LONG).show()
        }
    }
    val choose: () -> Unit = { picker.launch(arrayOf("*/*")) }

    // Reading along shouldn't let the screen go dark.
    val view = LocalView.current
    LaunchedEffect(player.isPlaying) {
        view.keepScreenOn = player.isPlaying
        try {
            awaitCancellation()
        } finally {
            view.keepScreenOn = false
        }
    }

    ProvidePalette(pal) {
        Box(Modifier.fillMaxSize().blockTouches()) {
            CoverBackdrop(dim = 0.5f, Modifier.fillMaxSize())
            Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
                Row(Modifier.fillMaxWidth().height(76.dp).padding(start = 24.dp, end = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Cover(track?.artworkKey, Modifier.size(54.dp), corner = 10.dp)
                    Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                        Text(
                            track?.title ?: "Not Playing", style = pal.list.copy(fontWeight = FontWeight.Bold), color = pal.text,
                            maxLines = 1, overflow = TextOverflow.Ellipsis,
                        )
                        Text(track?.artist.orEmpty(), style = pal.caption, color = pal.secondaryText, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    IconKey(
                        if (player.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        if (player.isPlaying) "Pause" else "Play", { player.togglePlayPause() }, size = 28.dp, enabled = track != null,
                    )
                    if (track != null) RoundKey(Icons.Rounded.MoreHoriz, "Lyrics options", { showMenu = true })
                    HSpace(8.dp)
                    RoundKey(Icons.Rounded.KeyboardArrowDown, "Close lyrics", { ui.sheet = null })
                }
                Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    when (val current = state) {
                        LyricsState.Loading -> Unit
                        LyricsState.Searching -> Text("Looking for lyrics…", style = pal.list, color = pal.secondaryText)
                        LyricsState.Missing -> Message(
                            "No Lyrics", "Nothing in the song, beside it or on LRCLIB. You can choose an .lrc or text file.",
                        ) {
                            KeyButton("Choose File", choose)
                            KeyButton("Search", search, icon = Icons.Rounded.Search)
                        }
                        LyricsState.Offline -> Message("No Connection", "Couldn't reach LRCLIB to look for lyrics.") {
                            KeyButton("Try Again", search, icon = Icons.Rounded.Search)
                        }
                        is LyricsState.Ready -> LyricLines(current.found.shown)
                    }
                }
            }
        }
    }

    if (showMenu && track != null) {
        val found = (state as? LyricsState.Ready)?.found
        LyricsMenu(
            found,
            onDismiss = { showMenu = false },
            onDelay = { seconds ->
                found?.let { state = LyricsState.Ready(it.copy(delay = seconds)) }
                scope.launch { store.setDelay(track, seconds) }
            },
            onChoose = choose,
            onSearch = {
                showMenu = false
                scope.launch { replaceWithSearch(track, context, store::search) { version++ } }
            },
            onRemove = {
                showMenu = false
                scope.launch {
                    store.remove(track)
                    version++
                }
            },
        )
    }
}

private suspend fun replaceWithSearch(
    track: Track, context: Context, search: suspend (Track) -> Boolean, onFound: () -> Unit,
) {
    val message = try {
        if (search(track)) null else "LRCLIB doesn't have this song."
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        "Couldn't reach LRCLIB. Check your connection."
    }
    if (message == null) onFound() else Toast.makeText(context, message, Toast.LENGTH_LONG).show()
}

@Composable
private fun LyricsMenu(
    found: LoadedLyrics?,
    onDismiss: () -> Unit,
    onDelay: (Double) -> Unit,
    onChoose: () -> Unit,
    onSearch: () -> Unit,
    onRemove: () -> Unit,
) {
    val pal = LocalPalette.current
    MenuSheet("Lyrics", onDismiss) {
        Column(Modifier.padding(horizontal = 20.dp, vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            if (found != null) {
                Text(
                    when (found.source) {
                        LyricsSource.Chosen -> "From a file you chose"
                        LyricsSource.File -> "From the file beside the song"
                        LyricsSource.Tags -> "From the song's tags"
                        LyricsSource.Online -> "From LRCLIB, saved on this phone"
                    },
                    style = pal.caption, color = pal.secondaryText,
                )
                if (found.lyrics.isSynced) {
                    Section("Timing") {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            KeyButton("Earlier", { onDelay(found.delay - 0.5) })
                            Text(String.format(Locale.US, "%+.1f s", found.delay), style = pal.list, color = pal.text)
                            KeyButton("Later", { onDelay(found.delay + 0.5) })
                        }
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                KeyButton("Choose File", onChoose)
                // A file beside the song or in its tags is used first, so searching couldn't replace it.
                if (found == null || found.source == LyricsSource.Online) KeyButton("Search", onSearch)
                if (found?.source == LyricsSource.Online || found?.source == LyricsSource.Chosen) KeyButton("Remove", onRemove)
            }
        }
    }
}

/** Fades the list out towards its top and bottom edge. */
private fun Modifier.fadingEdges(size: Dp) = graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
    .drawWithContent {
        drawContent()
        val edge = (size.toPx() / this.size.height).coerceAtMost(0.4f)
        drawRect(
            Brush.verticalGradient(0f to Color.Transparent, edge to Color.Black, 1 - edge to Color.Black, 1f to Color.Transparent),
            blendMode = BlendMode.DstIn,
        )
    }

@Composable
private fun LyricLines(lyrics: Lyrics) {
    val player = LocalPlayer.current
    val list = rememberLazyListState()
    val current by remember(lyrics) { derivedStateOf { lyrics.lineAt(player.currentTime + 0.25) } }
    // The list stays where a finger left it for a few seconds.
    var touched by remember { mutableLongStateOf(0L) }
    LaunchedEffect(list) {
        list.interactionSource.interactions.collect {
            if (it is DragInteraction) touched = System.currentTimeMillis()
        }
    }
    BoxWithConstraints(Modifier.fillMaxSize().fadingEdges(72.dp)) {
        val room = maxHeight
        LaunchedEffect(lyrics, current) {
            if (current < 0) return@LaunchedEffect
            val wait = touched + 3000 - System.currentTimeMillis()
            if (wait > 0) delay(wait)
            list.glideTo(current)
        }
        LazyColumn(
            Modifier.fillMaxSize(), list,
            contentPadding = if (lyrics.isSynced) PaddingValues(horizontal = 24.dp, vertical = room * 0.36f) else PaddingValues(24.dp, 72.dp),
        ) {
            itemsIndexed(lyrics.lines) { i, line ->
                if (lyrics.isSynced) {
                    SyncedLine(line, distance = if (current < 0) i + 1 else abs(i - current), isCurrent = i == current) {
                        touched = 0
                        player.seek(line.time ?: 0.0)
                    }
                } else {
                    PlainLine(line.text)
                }
            }
        }
    }
}

/** Scrolls smoothly until a line sits a little above the middle. */
private suspend fun LazyListState.glideTo(index: Int) {
    val target = layoutInfo.viewportSize.height * 0.36f
    val padding = layoutInfo.beforeContentPadding
    val item = layoutInfo.visibleItemsInfo.firstOrNull { it.index == index }
    if (item == null) {
        // Too far away to glide: get close first.
        scrollToItem(index, (padding - target).toInt())
    } else {
        animateScrollBy(item.offset + padding - target, tween(650))
    }
}

@Composable
private fun PlainLine(text: String) {
    val pal = LocalPalette.current
    Text(
        text.ifEmpty { " " }, Modifier.fillMaxWidth().padding(vertical = 3.dp),
        style = pal.list.copy(fontSize = pal.list.fontSize * 1.25f, lineHeight = pal.list.fontSize * 1.9f), color = pal.text,
    )
}

@Composable
private fun SyncedLine(line: LyricLine, distance: Int, isCurrent: Boolean, onClick: () -> Unit) {
    val pal = LocalPalette.current
    val alpha by animateFloatAsState(
        when (distance) {
            0 -> 1f
            1 -> 0.55f
            2 -> 0.4f
            else -> 0.28f
        },
        tween(450), label = "alpha",
    )
    val scale by animateFloatAsState(if (isCurrent) 1f else 0.92f, tween(450), label = "scale")
    val size = 31.sp
    // Lines further away are out of focus, like the edges of a photo.
    val blur by animateDpAsState(if (distance < 2 || LocalUi.current.reduceBlur) 0.dp else minOf(distance - 1, 4).dp, tween(450), label = "blur")
    Text(
        if (isCurrent && line.words.isNotEmpty()) litWords(line) else buildAnnotatedString { append(line.text.ifEmpty { "♪" }) },
        Modifier
            .fillMaxWidth()
            .clickable(remember { MutableInteractionSource() }, indication = null, onClickLabel = "Play from here", onClick = onClick)
            .padding(vertical = 11.dp)
            .blur(blur, BlurredEdgeTreatment.Unbounded)
            .graphicsLayer {
                this.alpha = alpha
                scaleX = scale
                scaleY = scale
                transformOrigin = TransformOrigin(0f, 0.5f)
            },
        style = pal.list.copy(
            fontSize = size, lineHeight = size * 1.2f,
            fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.8).sp,
        ),
        color = pal.text,
    )
}

/** The current line, with the words that are still to come dimmed. */
@Composable
private fun litWords(line: LyricLine) = run {
    val player = LocalPlayer.current
    val pal = LocalPalette.current
    val frame = rememberAnimationFrame(player.isPlaying, settle = false)
    val sung by remember(line) {
        derivedStateOf {
            // Either of these changing means the position has moved.
            frame.longValue + player.currentTime
            val now = player.position() + 0.05
            line.words.indexOfLast { it.time <= now }
        }
    }
    val end = line.words.getOrNull(sung)?.end ?: 0
    buildAnnotatedString {
        append(line.text)
        addStyle(SpanStyle(color = pal.text.copy(alpha = 0.5f)), end, line.text.length)
    }
}
