package com.sachinth19.cadence.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.sachinth19.cadence.data.RepeatMode
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.sin

/** Colours of the turntable. */
private object Deck {
    val ink = Color(0xFF2B1A0C)
    val red = Color(0xFFB5331A)
    val dark = Color(0xFF2C2A28)
    val steel = listOf(Color(0xFF8D8F90), Color.White, Color(0xFF7D8081))
}

/** The stage is drawn on a 390 × 428 grid that scales with the screen. */
private const val STAGE_WIDTH = 390f
private const val STAGE_HEIGHT = 428f

/** Light oak with a fine, slightly uneven grain. */
fun Modifier.oak() = drawWithCache {
    val base = Brush.linearGradient(listOf(Color(0xFFDCB07A), Color(0xFFBD8A50)), Offset(size.width * 0.7f, 0f), Offset(size.width * 0.3f, size.height))
    val unit = 1.dp.toPx()
    val grain = List((size.height / (4 * unit)).toInt() + 1) { i ->
        val noise = abs(sin(i * 12.9898) * 43758.5453) % 1.0
        val y = i * 4 * unit + noise.toFloat() * 2 * unit
        Triple(y, y + size.width * 0.035f, noise.toFloat())
    }
    onDrawBehind {
        drawRect(base)
        for ((from, to, noise) in grain) {
            val color = if (noise > 0.72f) Color(0xFFFFEBC8).copy(alpha = 0.18f) else Color(0xFF693810).copy(alpha = 0.06f + noise * 0.14f)
            drawLine(color, Offset(0f, from), Offset(size.width, to), (0.6f + noise) * unit)
        }
    }
}

/** A record on a wooden deck with a green display: the Retro theme's player. */
@Composable
fun TurntableDeck() {
    val preview = remember { mutableStateOf<Float?>(null) }
    Box(Modifier.fillMaxSize().oak().blockTouches().windowInsetsPadding(WindowInsets.safeDrawing)) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            if (maxWidth > maxHeight) {
                val stageWidth = min(maxWidth.value * 0.48f, maxHeight.value * STAGE_WIDTH / STAGE_HEIGHT).dp
                Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
                    Stage(Modifier.fillMaxHeight().width(stageWidth))
                    DeckPanel(preview, Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(16.dp))
                }
            } else {
                Column(Modifier.fillMaxSize()) {
                    Stage(Modifier.weight(1f).fillMaxWidth())
                    DeckPanel(preview, Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, bottom = 12.dp))
                }
            }
        }
    }
}

@Composable
private fun DeckPanel(preview: MutableState<Float?>, modifier: Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        LcdPanel(timeSize = 36f, titleSize = 17f, spectrum = 38.dp, seconds = preview.value?.let { it * LocalPlayer.current.duration })
        DeckSlider(preview)
        DeckTransport()
        DeckTabs()
    }
}

@Composable
private fun Stage(modifier: Modifier) {
    val ui = LocalUi.current
    val player = LocalPlayer.current
    var showCover by remember { mutableStateOf(false) }
    BoxWithConstraints(modifier) {
        val u = min(maxWidth.value / STAGE_WIDTH, maxHeight.value / STAGE_HEIGHT)
        fun x(units: Float) = (units * u).dp
        // The arm keeps to the right edge when the screen is wider than the drawing.
        val shift = maxWidth - x(STAGE_WIDTH)
        val radius = 185f

        Canvas(Modifier.fillMaxSize()) {
            scale(u * density, Offset.Zero) { record(Offset(152f, 238f), radius) }
        }
        Label(
            Modifier
                .offset(x(152f - 64.6f), x(238f - 64.6f))
                .size(x(129.2f))
        )
        Box(
            Modifier
                .offset(x(152f - radius), x(238f - radius))
                .size(x(radius * 2))
                .clip(CircleShape)
                .semantics {
                    contentDescription = "Record. Opens the album cover"
                    onClick { showCover = true; true }
                }
                .pointerInput(player) {
                    detectTapGestures(
                        onDoubleTap = { player.skip(if (it.x < size.width / 2) -10.0 else 10.0) },
                        onTap = { if (player.current != null) showCover = true },
                    )
                }
        )
        Tonearm(u, Modifier.offset(x = shift).size(x(STAGE_WIDTH), x(STAGE_HEIGHT)))
        DeckIcon(Icons.Rounded.KeyboardArrowDown, "Close player", Modifier.offset(8.dp, 4.dp), 28.dp) { ui.showPlayer = false }
        Row(Modifier.align(Alignment.BottomEnd).padding(end = 10.dp)) {
            FavouriteKey(Deck.ink, Deck.red)
            if (!player.isLive) DeckIcon(Icons.Rounded.Lyrics, "Lyrics") { ui.sheet = Sheet.Lyrics }
            DeckIcon(Icons.Rounded.MoreVert, "Song options") { ui.sheet = Sheet.Song }
            DeckIcon(Icons.Rounded.Tune, "Playback options") { ui.sheet = Sheet.Options }
        }
    }
    if (showCover) {
        Dialog({ showCover = false }) {
            Cover(
                player.current?.artworkKey,
                Modifier.fillMaxWidth().aspectRatio(1f).clickable(onClickLabel = "Close") { showCover = false },
                pixels = 1000, corner = 8.dp,
            )
        }
    }
}

@Composable
private fun DeckIcon(icon: ImageVector, description: String, modifier: Modifier = Modifier, size: Dp = 23.dp, onClick: () -> Unit) =
    IconKey(icon, description, onClick, modifier, tint = Deck.ink, size = size)

/** The vinyl, its platter with strobe dots and a still reflection. Units are stage units. */
private fun DrawScope.record(center: Offset, radius: Float) {
    for (i in 1..5) drawCircle(Color(0xFF281405).copy(alpha = 0.09f), radius + i * 2.4f, center + Offset(0f, 9f))
    drawCircle(Color(0xFF3B3A38), radius, center)
    for (i in 0 until 90) rotate(i * 4f, center) {
        drawCircle(Color(0xFFE8E3D8), 1.6f, Offset(center.x, center.y - radius + 5))
    }
    val vinyl = radius - 10
    drawCircle(Color(0xFF121110), vinyl, center)
    var groove = 70f
    var i = 0
    while (groove < vinyl - 4) {
        drawCircle(Color.White.copy(alpha = if (i % 3 == 0) 0.11f else 0.045f), groove, center, style = Stroke(1f))
        groove += 3.9f
        i++
    }
    drawCircle(
        Brush.sweepGradient(
            0f to Color.Transparent, 0.08f to Color.White.copy(alpha = 0.14f), 0.16f to Color.Transparent,
            0.5f to Color.Transparent, 0.58f to Color.White.copy(alpha = 0.20f), 0.66f to Color.Transparent,
            1f to Color.Transparent, center = center,
        ),
        vinyl, center,
    )
}

/** The round label turns with the record: the album cover, or a printed one if there is none. */
@Composable
private fun Label(modifier: Modifier) {
    val player = LocalPlayer.current
    val active = LocalVisualsActive.current
    val angle = remember { mutableFloatStateOf(0f) }
    LaunchedEffect(player.isPlaying, active) {
        if (!player.isPlaying || !active) return@LaunchedEffect
        var last = withFrameNanos { it }
        while (true) {
            withFrameNanos { now ->
                // One turn every 3.6 seconds, a little slower than a real LP.
                angle.floatValue = (angle.floatValue + (now - last) / 1e9f * 100) % 360
                last = now
            }
        }
    }
    Box(modifier, contentAlignment = Alignment.Center) {
        Box(Modifier.fillMaxSize().graphicsLayer { rotationZ = angle.floatValue }.clip(CircleShape)) {
            val key = player.current?.artworkKey
            if (key != null) Cover(key, Modifier.fillMaxSize(), pixels = 400, corner = 0.dp) else PrintedLabel()
        }
        Canvas(Modifier.fillMaxSize(0.07f)) { drawCircle(Color(0xFFE9E6DF)) }
    }
}

@Composable
private fun PrintedLabel() = Canvas(Modifier.fillMaxSize()) {
    drawRect(Color(0xFF17506B))
    drawRect(Color(0xFFE8593A), Offset(0f, size.height / 2), Size(size.width, size.height / 2))
    drawCircle(Color(0xFFF4D06A), size.width * 0.144f, Offset(size.width / 2, size.height * 0.36f))
    for ((y, w) in listOf(0.62f to 0.89f, 0.73f to 0.77f, 0.83f to 0.56f)) {
        drawRect(Color(0xFFF7E7C9), Offset(size.width * (1 - w) / 2, size.height * y), Size(size.width * w, size.height * 0.022f))
    }
}

/** Swings inwards as the song plays and lifts off the record when paused. */
@Composable
private fun Tonearm(u: Float, modifier: Modifier) {
    val player = LocalPlayer.current
    val onRecord by animateFloatAsState(if (player.current != null) 1f else 0f, tween(900), label = "arm")
    val lift by animateFloatAsState(if (player.isPlaying) 0f else 1f, tween(450), label = "lift")
    Canvas(modifier) {
        scale(u * density, Offset.Zero) {
            val pivot = Offset(340f, 102f)
            val angle = onRecord * (11 + player.progress * 14)
            fun arm(shadow: Boolean) {
                val steel = Brush.horizontalGradient(Deck.steel, pivot.x - 4, pivot.x + 4)
                val black = Color.Black.copy(alpha = 0.26f)
                fun block(x: Float, y: Float, w: Float, h: Float, color: Color, corner: Float = 3f) =
                    drawRoundRect(if (shadow) black else color, Offset(pivot.x + x, pivot.y + y), Size(w, h), CornerRadius(corner))
                rotate(angle, pivot) {
                    block(-11.5f, -53f, 23f, 32f, Deck.dark)
                    if (shadow) block(-3.3f, -27f, 6.6f, 227f, black)
                    else drawRoundRect(steel, Offset(pivot.x - 3.3f, pivot.y - 27), Size(6.6f, 227f), CornerRadius(3f))
                    rotate(16f, Offset(pivot.x, pivot.y + 200)) {
                        block(-10.5f, 195f, 21f, 44f, Color(0xFF1C1B1A))
                        block(-5.7f, 235f, 11.4f, 8.6f, Color(0xFFE8593A), 0f)
                    }
                }
            }
            drawCircle(Color.Black.copy(alpha = 0.2f), 36f, pivot + Offset(3f, 6f))
            drawCircle(Deck.dark, 35.3f, pivot)
            drawCircle(Brush.linearGradient(Deck.steel, pivot - Offset(28f, 28f), pivot + Offset(28f, 28f)), 27.7f, pivot)
            // The shadow drifts away from the arm as it rises.
            translate(4 + lift * 7, 7 + lift * 9) { arm(shadow = true) }
            translate(-lift * 3, -lift * 4) { arm(shadow = false) }
            drawCircle(Deck.dark, 11.5f, pivot)
        }
    }
}

/** Seek slider with a metal thumb. */
@Composable
private fun DeckSlider(preview: MutableState<Float?>) {
    val player = LocalPlayer.current
    Canvas(Modifier.fillMaxWidth().height(40.dp).seekGestures(preview, tap = true)) {
        val y = size.height / 2
        val x = (preview.value ?: player.progress) * size.width
        val groove = 6.dp.toPx()
        drawRoundRect(Deck.ink.copy(alpha = 0.4f), Offset(0f, y - groove / 2), Size(size.width, groove), CornerRadius(groove / 2))
        val lit = 4.dp.toPx()
        drawRoundRect(Deck.ink, Offset(0f, y - lit / 2), Size(x, lit), CornerRadius(lit / 2))
        val w = 16.dp.toPx()
        val h = 28.dp.toPx()
        val left = (x - w / 2).coerceIn(0f, size.width - w)
        drawRoundRect(Color(0xFF321905).copy(alpha = 0.4f), Offset(left, y - h / 2 + 2.dp.toPx()), Size(w, h), CornerRadius(4.dp.toPx()))
        drawRoundRect(
            Brush.horizontalGradient(listOf(Color(0xFFA9A7A2), Color.White, Color(0xFFA9A7A2)), left, left + w),
            Offset(left, y - h / 2), Size(w, h), CornerRadius(4.dp.toPx()),
        )
    }
}

@Composable
private fun DeckTransport() {
    val app = LocalApp.current
    val player = LocalPlayer.current
    val black = listOf(Color(0xFF55514D), Color(0xFF1B1A19))
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(24.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        DeckKey(Icons.Rounded.SkipPrevious, "Previous", 56.dp, black) { player.previous() }
        DeckKey(
            if (player.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
            if (player.isPlaying) "Pause" else "Play",
            76.dp, listOf(Color(0xFFFF8A66), Color(0xFFD4442A), Deck.red),
        ) { app.toggle() }
        DeckKey(Icons.Rounded.SkipNext, "Next", 56.dp, black) { player.next() }
    }
}

@Composable
private fun DeckKey(icon: ImageVector, description: String, size: Dp, colors: List<Color>, onClick: () -> Unit) {
    Box(
        Modifier
            .size(size)
            .shadow(6.dp, CircleShape)
            .drawBehind {
                drawCircle(Brush.radialGradient(colors, Offset(this.size.width * 0.35f, this.size.height * 0.28f), this.size.width * 0.7f))
                drawCircle(Color.White.copy(alpha = 0.18f), this.size.width / 2 - 1.dp.toPx(), style = Stroke(1.dp.toPx()))
            }
            .clip(CircleShape)
            .clickable(role = Role.Button, onClickLabel = description, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, description, Modifier.size(size * 0.5f), tint = Color(0xFFF7ECD9))
    }
}

@Composable
private fun DeckTabs() {
    val player = LocalPlayer.current
    val equalizer = LocalEqualizer.current
    val ui = LocalUi.current
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        DeckTab(Icons.Rounded.Shuffle, "Shuffle", player.shuffle) { player.toggleShuffle() }
        DeckTab(
            if (player.repeatMode == RepeatMode.One) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat,
            if (player.repeatMode == RepeatMode.One) "Repeat 1" else "Repeat",
            player.repeatMode != RepeatMode.Off,
        ) { player.cycleRepeat() }
        DeckTab(Icons.Rounded.Equalizer, "EQ", equalizer.isEnabled && !player.bitPerfect) { ui.showEqualizer = true }
        DeckTab(Icons.AutoMirrored.Rounded.QueueMusic, "Up Next", false) { ui.sheet = Sheet.Queue }
    }
}

@Composable
private fun RowScope.DeckTab(icon: ImageVector, text: String, isOn: Boolean, onClick: () -> Unit) {
    Column(
        Modifier
            .weight(1f)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { if (isOn) contentDescription = "$text, on" }
            .padding(top = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        Icon(icon, null, Modifier.size(21.dp), tint = Deck.ink)
        Text(text, style = TextStyle(fontSize = 13.sp, fontWeight = FontWeight.SemiBold), color = Deck.ink, maxLines = 1)
        Spacer(Modifier.fillMaxWidth().height(3.dp).background(if (isOn) Deck.red else Color.Transparent))
    }
}
