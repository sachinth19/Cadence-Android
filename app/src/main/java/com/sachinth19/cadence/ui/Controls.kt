package com.sachinth19.cadence.ui

import android.content.Context
import android.database.ContentObserver
import android.graphics.Bitmap
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.LongState
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sachinth19.cadence.audio.Analyzer
import com.sachinth19.cadence.audio.Player
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt

/** False while something covers these views; animations stop to save battery. */
val LocalVisualsActive = compositionLocalOf { true }

/**
 * A frame clock at about 30 fps. Runs while [running], plus two seconds for meters to fall when
 * [settle] is set. Compose stops it whenever the app is in the background.
 */
@Composable
fun rememberAnimationFrame(running: Boolean, settle: Boolean = true): LongState {
    val frame = remember { mutableLongStateOf(0L) }
    val active = LocalVisualsActive.current
    LaunchedEffect(running, active, settle) {
        if (!active || (!running && !settle)) return@LaunchedEffect
        val started = withFrameNanos { it }
        while (running || frame.longValue - started < 2_000_000_000L) {
            withFrameNanos { frame.longValue = it }
            delay(26)
        }
    }
    return frame
}

/** The small live visualizer at the top right. */
@Composable
fun MiniVisualizer(modifier: Modifier = Modifier) {
    val pal = LocalPalette.current
    if (pal.isRetro) {
        val shape = RoundedCornerShape(4.dp)
        LedSpectrum(
            modifier
                .background(Color.Black, shape)
                .border(0.5.dp, Color.White.copy(alpha = 0.15f), shape)
                .padding(3.dp),
            segments = 6,
        )
        return
    }
    val player = LocalPlayer.current
    val frame = rememberAnimationFrame(player.isPlaying)
    val bands = remember { FloatArray(Analyzer.BANDS) }
    Canvas(modifier) {
        frame.longValue
        player.analyzer.readBands(bands)
        val gap = 2.dp.toPx()
        val w = (size.width - gap * (bands.size - 1)) / bands.size
        bands.forEachIndexed { i, value ->
            val color = pal.visualizerColor(i, bands.size)
            val h = max(2.dp.toPx(), value * size.height)
            val x = i * (w + gap)
            if (pal.isTerminal) {
                drawRect(color.copy(alpha = 0.4f + 0.6f * value.coerceAtMost(1f)), Offset(x, size.height - h), Size(w, h))
            } else {
                drawRoundRect(
                    color.copy(alpha = 0.35f + 0.65f * value.coerceAtMost(1f)),
                    Offset(x, (size.height - h) / 2), Size(w, h), CornerRadius(w / 2),
                )
            }
        }
    }
}

/** A sunset-and-grid backdrop for the Synthwave player. */
private fun Modifier.synthwaveGrid() = drawBehind {
    val horizon = size.height * 0.35f
    val pink = Color(1.0f, 0.22f, 0.62f)
    val sun = size.height * 0.3f
    drawCircle(
        Brush.verticalGradient(
            listOf(Color(1f, 0.75f, 0.3f).copy(alpha = 0.22f), pink.copy(alpha = 0.18f), Color.Transparent),
            horizon - sun, horizon + sun * 0.2f,
        ),
        sun, Offset(size.width / 2, horizon),
    )
    for (i in 1..6) {
        val t = i / 6f
        val y = horizon + (size.height - horizon) * t * t
        drawLine(pink.copy(alpha = 0.18f), Offset(0f, y), Offset(size.width, y), 1.dp.toPx())
    }
    for (i in -24..24) {
        drawLine(
            pink.copy(alpha = 0.14f),
            Offset(size.width / 2 + i * 6.dp.toPx(), horizon),
            Offset(size.width / 2 + i * 60.dp.toPx(), size.height),
            1.dp.toPx(),
        )
    }
}

/** Theme background for the players, optionally tinted with the current cover's colour. */
@Composable
fun Modifier.playerBackground(): Modifier {
    val pal = LocalPalette.current
    val ui = LocalUi.current
    val artwork = LocalArtwork.current
    val key = LocalPlayer.current.current?.artworkKey
    val cover by produceState<Int?>(null, key) {
        value = key?.let { withContext(Dispatchers.IO) { artwork.averageColor(it) } }
    }
    val tint by animateColorAsState(
        cover?.takeIf { ui.artworkBackground }?.let { Color(it) } ?: Color.Transparent, tween(600), label = "tint",
    )
    var result = background(pal.bar)
    if (pal.isSynthwave) result = result.synthwaveGrid()
    if (pal.isTerminal) result = result.scanlinesBehind(0.25f)
    if (pal.isPaper) result = result.paperDots()
    return result.drawBehind {
        drawRect(Brush.linearGradient(listOf(tint.copy(alpha = tint.alpha * 0.55f), tint.copy(alpha = tint.alpha * 0.12f))))
    }
}

/** Album art, or a note on a tinted tile. Give it a size or a width. */
@Composable
fun Cover(key: String?, modifier: Modifier = Modifier, pixels: Int = 192, corner: Dp = 6.dp) {
    val pal = LocalPalette.current
    val artwork = LocalArtwork.current
    val bitmap by produceState<Bitmap?>(key?.let { artwork.cached(it, pixels) }, key, pixels) {
        value = key?.let { withContext(Dispatchers.IO) { artwork.load(it, pixels) } }
    }
    Box(modifier.clip(RoundedCornerShape(corner)), contentAlignment = Alignment.Center) {
        val image = bitmap
        if (image != null) {
            Image(image.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        } else {
            Box(
                Modifier
                    .fillMaxSize()
                    .background(Brush.linearGradient(listOf(pal.accent.copy(alpha = 0.35f), pal.accent.copy(alpha = 0.15f)))),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Filled.MusicNote, null, Modifier.fillMaxSize(0.45f), tint = pal.text.copy(alpha = 0.7f))
            }
        }
    }
}

/** Label of a button or chip. The bundled fonts have a single weight and run small. */
fun Palette.buttonType(size: Int) = when {
    isPaper -> list.copy(fontSize = (size + 4).sp)
    list.fontFamily == monoFont -> list.copy(fontSize = (size + 1).sp)
    else -> list.copy(fontSize = size.sp, fontWeight = FontWeight.SemiBold)
}

/** Text colour on an accent-coloured background. */
fun onAccent(pal: Palette): Color = if (pal.accent.luminance() < 0.34f) Color.White else Color.Black

/** Theme-matched push button. */
@Composable
fun KeyButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    enabled: Boolean = true,
) {
    val pal = LocalPalette.current
    if (pal.isRetro) {
        RetroKey(onClick, modifier, enabled = enabled) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                if (icon != null) Icon(icon, null, Modifier.size(15.dp))
                Text(text.uppercase(), style = retroKeyText, color = LocalContentColor.current, maxLines = 1)
            }
        }
        return
    }
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val shape = pal.buttonShape
    val fill = when (pal.theme) {
        AppTheme.Terminal -> Modifier
            .background(if (pressed) pal.accent else Color.Transparent, shape)
            .border(1.5.dp, pal.accent, shape)
        AppTheme.Paper -> Modifier.sketchBorder(pal.text, fill = if (pressed) pal.text.copy(alpha = 0.18f) else Color.Transparent)
        AppTheme.Synthwave -> Modifier.background(
            Brush.horizontalGradient(listOf(pal.accent, Color(0.55f, 0.25f, 1.0f))), shape,
            alpha = if (pressed) 0.7f else 1f,
        )
        else -> Modifier.background(pal.buttonFill.copy(alpha = if (pressed) 0.65f else 1f), shape)
    }
    val color = when {
        pal.isPaper -> pal.text
        pal.isTerminal && !pressed -> pal.accent
        else -> pal.buttonText
    }
    Row(
        modifier
            .alpha(if (enabled) 1f else 0.4f)
            .then(fill)
            .clip(shape)
            .clickable(interaction, indication = null, enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterHorizontally),
    ) {
        if (icon != null) Icon(icon, null, Modifier.size(16.dp), tint = color)
        Text(text, style = pal.buttonType(13), color = color, maxLines = 1)
    }
}

/** Icon with a 44 dp touch target. */
@Composable
fun IconKey(
    icon: ImageVector,
    description: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tint: Color = LocalPalette.current.text,
    size: Dp = 24.dp,
    enabled: Boolean = true,
) {
    Box(
        modifier
            .defaultMinSize(44.dp, 44.dp)
            .clip(CircleShape)
            .clickable(enabled = enabled, role = Role.Button, onClickLabel = description, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, description, Modifier.size(size), tint = if (enabled) tint else tint.copy(alpha = 0.3f))
    }
}

/** Horizontal fader; an aluminium cap on the Retro Deck, a plain thumb elsewhere. [value] is 0…1. */
@Composable
fun Fader(
    value: Float,
    onChange: (Float) -> Unit,
    description: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    onFinish: () -> Unit = {},
    /** Where the lit part starts: 0 for the left edge, 0.5 for centred controls. */
    origin: Float = 0f,
) {
    val pal = LocalPalette.current
    val change by rememberUpdatedState(onChange)
    val finish by rememberUpdatedState(onFinish)
    val input = if (!enabled) Modifier else Modifier
        .pointerInput(Unit) {
            val inset = 11.dp.toPx()
            fun fraction(x: Float) = ((x - inset) / (size.width - 2 * inset)).coerceIn(0f, 1f)
            detectTapGestures {
                change(fraction(it.x))
                finish()
            }
        }
        .pointerInput(Unit) {
            val inset = 11.dp.toPx()
            fun fraction(x: Float) = ((x - inset) / (size.width - 2 * inset)).coerceIn(0f, 1f)
            detectHorizontalDragGestures(
                onDragStart = { change(fraction(it.x)) },
                onDragEnd = { finish() },
                onDragCancel = { finish() },
            ) { event, _ ->
                event.consume()
                change(fraction(event.position.x))
            }
        }
    Canvas(
        modifier
            .height(36.dp)
            .fillMaxWidth()
            .alpha(if (enabled) 1f else 0.4f)
            .semantics {
                contentDescription = description
                progressBarRangeInfo = ProgressBarRangeInfo(value.coerceIn(0f, 1f), 0f..1f)
                if (enabled) setProgress {
                    change(it.coerceIn(0f, 1f))
                    finish()
                    true
                }
            }
            .then(input)
    ) {
        val inset = 11.dp.toPx()
        val x = inset + value.coerceIn(0f, 1f) * (size.width - 2 * inset)
        val from = if (origin == 0f) 0f else inset + origin * (size.width - 2 * inset)
        val y = size.height / 2
        val track = (if (pal.isRetro) 6 else 4).dp.toPx()
        drawRoundRect(
            if (pal.isRetro) Color.Black.copy(alpha = 0.75f) else pal.text.copy(alpha = 0.18f),
            Offset(0f, y - track / 2), Size(size.width, track), CornerRadius(track / 2),
        )
        val lit = 4.dp.toPx()
        drawRoundRect(
            pal.accent,
            Offset(minOf(from, x), y - lit / 2), Size(abs(x - from), lit), CornerRadius(lit / 2),
        )
        if (pal.isRetro) {
            val w = 22.dp.toPx()
            val h = 20.dp.toPx()
            val corner = CornerRadius(3.dp.toPx())
            drawRoundRect(Color.Black.copy(alpha = 0.4f), Offset(x - w / 2, y - h / 2 + 1.5.dp.toPx()), Size(w, h), corner)
            drawRoundRect(
                Brush.verticalGradient(listOf(Color(0.96f, 0.96f, 0.96f), Color(0.62f, 0.62f, 0.62f)), y - h / 2, y + h / 2),
                Offset(x - w / 2, y - h / 2), Size(w, h), corner,
            )
            drawRect(Color.Black.copy(alpha = 0.55f), Offset(x - 1.dp.toPx(), y - 5.dp.toPx()), Size(2.dp.toPx(), 10.dp.toPx()))
        } else if (pal.isTerminal) {
            drawRect(pal.accent, Offset(x - 4.dp.toPx(), y - 8.dp.toPx()), Size(8.dp.toPx(), 16.dp.toPx()))
        } else {
            drawCircle(Color.Black.copy(alpha = 0.2f), 8.dp.toPx(), Offset(x, y + 1.dp.toPx()))
            drawCircle(if (pal.theme == AppTheme.Normal) Color.White else pal.accent, 7.5.dp.toPx(), Offset(x, y))
        }
    }
}

/** Seek bar for the current song; seeks when the finger lifts. */
@Composable
fun Scrubber(preview: MutableState<Float?>, modifier: Modifier = Modifier) {
    val player = LocalPlayer.current
    Fader(
        value = preview.value ?: player.progress,
        onChange = { preview.value = it },
        description = "Seek",
        modifier = modifier,
        enabled = player.current != null,
        onFinish = {
            preview.value?.let { player.seek(it * player.duration) }
            preview.value = null
        },
    )
}

@Composable
fun <T> Segmented(options: List<T>, selected: T, label: (T) -> String, modifier: Modifier = Modifier, onSelect: (T) -> Unit) {
    Row(modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        for (option in options) Chip(label(option), option == selected) { onSelect(option) }
    }
}

@Composable
fun Chip(text: String, selected: Boolean, onClick: () -> Unit) {
    val pal = LocalPalette.current
    val shape = pal.buttonShape
    Text(
        pal.label(text),
        Modifier
            .clip(shape)
            .then(
                if (pal.isPaper) {
                    Modifier.sketchBorder(if (selected) pal.accent else pal.secondaryText, 1.4.dp, if (selected) pal.accent else Color.Transparent)
                } else {
                    Modifier
                        .background(if (selected) pal.accent else pal.eqPanel, shape)
                        .border(1.dp, if (selected) pal.accent else pal.secondaryText.copy(alpha = 0.35f), shape)
                }
            )
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        style = pal.buttonType(12),
        color = if (selected) onAccent(pal) else pal.text,
        maxLines = 1,
    )
}

/** "EQ" with an on/off switch, for the themes without the Retro Deck's EQ key. */
@Composable
fun EqSwitch(modifier: Modifier = Modifier) {
    val pal = LocalPalette.current
    val equalizer = LocalEqualizer.current
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        Text(
            "EQ",
            style = pal.caption.copy(fontWeight = FontWeight.Bold),
            color = if (equalizer.isEnabled) pal.accent else pal.secondaryText,
        )
        Switch(
            equalizer.isEnabled, equalizer::changeEnabled,
            Modifier.scale(0.7f).semantics { contentDescription = "Equalizer" },
        )
    }
}

fun speedLabel(rate: Float): String =
    if (rate % 1f == 0f) "${rate.toInt()}×" else String.format(Locale.US, "%.2f", rate).trimEnd('0') + "×"

private fun badges(player: Player): List<String> = buildList {
    if (player.bitPerfect) add("BIT-PERFECT")
    else if (player.rate != 1f) add(speedLabel(player.rate))
    if (player.sleepAtEndOfTrack) add("SLEEP: END OF SONG")
    if (player.sleepMinutesLeft > 0) add("SLEEP ${player.sleepMinutesLeft} MIN")
    if (player.loopStart != null) add(if (player.loopEnd == null) "A–" else "A–B")
    if (player.balance != 0f) add(if (player.balance < 0) "BAL L" else "BAL R")
    player.quality?.let { add(it.title.uppercase()) }
}

/** Speed, sleep timer, A-B repeat and balance, shown only when set. */
@Composable
fun StatusBadges(modifier: Modifier = Modifier) {
    val pal = LocalPalette.current
    Row(modifier.height(20.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        for (text in badges(LocalPlayer.current)) {
            Text(
                text,
                Modifier
                    .background(pal.accent.copy(alpha = 0.18f), CircleShape)
                    .padding(horizontal = 8.dp, vertical = 2.dp),
                style = pal.caption.copy(fontSize = 10.sp, fontWeight = FontWeight.SemiBold),
                color = pal.accent,
            )
        }
    }
}

/** The phone's media volume as 0…1, kept in step with the volume keys. */
class SystemVolume(private val manager: AudioManager) {
    private val steps = manager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
    var value by mutableFloatStateOf(read())
        private set

    private fun read() = manager.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat() / steps

    fun refresh() {
        // Keep the knob between steps while it is being turned.
        if ((value * steps).roundToInt() != (read() * steps).roundToInt()) value = read()
    }

    fun change(fraction: Float) {
        value = fraction.coerceIn(0f, 1f)
        // Throws in some Do Not Disturb modes.
        runCatching { manager.setStreamVolume(AudioManager.STREAM_MUSIC, (value * steps).roundToInt(), 0) }
    }
}

@Composable
fun rememberSystemVolume(): SystemVolume {
    val context = LocalContext.current
    val volume = remember {
        SystemVolume(context.getSystemService(Context.AUDIO_SERVICE) as AudioManager)
    }
    DisposableEffect(volume) {
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) = volume.refresh()
        }
        context.contentResolver.registerContentObserver(Settings.System.CONTENT_URI, true, observer)
        onDispose { context.contentResolver.unregisterContentObserver(observer) }
    }
    return volume
}

@Composable
fun SectionLabel(text: String, modifier: Modifier = Modifier) {
    val pal = LocalPalette.current
    val style = pal.caption.copy(fontWeight = FontWeight.Bold)
    if (pal.isRetro) {
        Text(text.uppercase(), modifier, style = style.copy(letterSpacing = 1.2.sp).glow(Retro.amber.copy(alpha = 0.85f), 2f))
    } else {
        Text(text, modifier, style = style, color = pal.secondaryText)
    }
}

@Composable
fun HSpace(width: Dp) = Spacer(Modifier.width(width))
