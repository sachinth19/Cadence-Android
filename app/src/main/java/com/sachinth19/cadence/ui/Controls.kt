package com.sachinth19.cadence.ui

import android.content.Context
import android.database.ContentObserver
import android.graphics.Bitmap
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import androidx.compose.animation.core.animateFloatAsState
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
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.LongState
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
import androidx.compose.ui.composed
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sachinth19.cadence.audio.Player
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/** False while something covers these views; animations stop to save battery. */
val LocalVisualsActive = compositionLocalOf { true }

/**
 * A frame clock at about 30 fps. Runs while [running], plus two seconds for bars to fall when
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

/** Album art, or a note on a plain tile. Give it a size or a width. */
@Composable
fun Cover(key: String?, modifier: Modifier = Modifier, pixels: Int = 192, corner: Dp = 8.dp) {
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
            Box(Modifier.fillMaxSize().background(pal.card).background(pal.fill), contentAlignment = Alignment.Center) {
                Icon(Icons.Rounded.MusicNote, null, Modifier.fillMaxSize(0.42f), tint = pal.secondaryText)
            }
        }
    }
}

/** Text colour on an accent-coloured background. */
fun onAccent(pal: Palette): Color = if (pal.accent.luminance() < 0.34f) Color.White else Color.Black

/** A pill-shaped button. [strong] is for the main one of a page. */
@Composable
fun KeyButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    enabled: Boolean = true,
    strong: Boolean = false,
) {
    val pal = LocalPalette.current
    val color = when {
        pal.isRetro -> Retro.ink
        strong -> pal.background.copy(alpha = 1f)
        else -> pal.text
    }
    val surface = when (pal.look) {
        Look.Plain -> Modifier.clip(CircleShape).background(if (strong) pal.text else pal.fill)
        Look.Paper -> Modifier.sketchBorder(pal.text, 1.6.dp, if (strong) pal.text else Color.Transparent)
        Look.Retro -> Modifier
            .clip(RoundedCornerShape(5.dp))
            .background(Brush.verticalGradient(if (strong) listOf(Color(0xFFFFD27A), Retro.amber) else Retro.metal))
            .border(1.dp, Color.Black.copy(alpha = 0.5f), RoundedCornerShape(5.dp))
    }
    Row(
        modifier
            .alpha(if (enabled) 1f else 0.4f)
            .then(surface)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
    ) {
        if (icon != null) Icon(icon, null, Modifier.size(18.dp), tint = color)
        Text(text, style = pal.list.copy(fontSize = pal.sp(14), fontWeight = FontWeight.SemiBold), color = color, maxLines = 1)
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

/** Reports where a finger is across the width, from 0 to 1, leaving [inset] free at both ends. */
private fun Modifier.slides(enabled: Boolean, inset: Dp, onChange: (Float) -> Unit, onFinish: () -> Unit): Modifier = composed {
    val change by rememberUpdatedState(onChange)
    val finish by rememberUpdatedState(onFinish)
    if (!enabled) return@composed this
    pointerInput(inset) {
        val edge = inset.toPx()
        detectTapGestures {
            change(((it.x - edge) / (size.width - 2 * edge)).coerceIn(0f, 1f))
            finish()
        }
    }.pointerInput(inset) {
        val edge = inset.toPx()
        fun fraction(x: Float) = ((x - edge) / (size.width - 2 * edge)).coerceIn(0f, 1f)
        detectHorizontalDragGestures(
            onDragStart = { change(fraction(it.x)) },
            onDragEnd = { finish() },
            onDragCancel = { finish() },
        ) { event, _ ->
            event.consume()
            change(fraction(event.position.x))
        }
    }
}

private fun Modifier.slider(description: String, value: Float, enabled: Boolean, onChange: (Float) -> Unit) = semantics {
    contentDescription = description
    progressBarRangeInfo = ProgressBarRangeInfo(value.coerceIn(0f, 1f), 0f..1f)
    if (enabled) setProgress {
        onChange(it.coerceIn(0f, 1f))
        true
    }
}

/** Slider with a thumb. [value] is 0…1. */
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
    Canvas(
        modifier
            .height(36.dp)
            .fillMaxWidth()
            .alpha(if (enabled) 1f else 0.4f)
            .slider(description, value, enabled) {
                onChange(it)
                onFinish()
            }
            .slides(enabled, 12.dp, onChange, onFinish)
    ) {
        val inset = 12.dp.toPx()
        val x = inset + value.coerceIn(0f, 1f) * (size.width - 2 * inset)
        val from = if (origin == 0f) 0f else inset + origin * (size.width - 2 * inset)
        val y = size.height / 2
        val track = 4.dp.toPx()
        drawRoundRect(pal.text.copy(alpha = 0.16f), Offset(0f, y - track / 2), Size(size.width, track), CornerRadius(track / 2))
        drawRoundRect(pal.accent, Offset(minOf(from, x), y - track / 2), Size(abs(x - from), track), CornerRadius(track / 2))
        drawCircle(Color.Black.copy(alpha = 0.22f), 11.dp.toPx(), Offset(x, y + 1.dp.toPx()))
        drawCircle(Color.White, 10.5.dp.toPx(), Offset(x, y))
    }
}

/** A thick line without a thumb, used for the position in the player. */
fun DrawScope.drawLevel(value: Float, thickness: Float, color: Color) {
    val corner = CornerRadius(thickness / 2)
    val top = Offset(0f, (size.height - thickness) / 2)
    val shape = Path().apply { addRoundRect(RoundRect(Rect(top, Size(size.width, thickness)), corner)) }
    clipPath(shape) {
        drawRect(color.copy(alpha = 0.28f), top, Size(size.width, thickness))
        drawRect(color.copy(alpha = 0.92f), top, Size(size.width * value.coerceIn(0f, 1f), thickness))
    }
}

@Composable
fun <T> Segmented(options: List<T>, selected: T, label: (T) -> String, modifier: Modifier = Modifier, onSelect: (T) -> Unit) {
    Row(modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        for (option in options) Chip(label(option), option == selected) { onSelect(option) }
    }
}

@Composable
fun Chip(text: String, selected: Boolean, onClick: () -> Unit) {
    val pal = LocalPalette.current
    val surface = when (pal.look) {
        Look.Plain -> Modifier.clip(CircleShape).background(if (selected) pal.accent else pal.fill)
        Look.Paper -> Modifier.sketchBorder(if (selected) pal.accent else pal.secondaryText, 1.4.dp, if (selected) pal.accent else Color.Transparent)
        Look.Retro -> Modifier
            .clip(RoundedCornerShape(5.dp))
            .background(if (selected) pal.accent else Color.Black.copy(alpha = 0.35f))
            .border(1.dp, Color(0x40FFE2BA), RoundedCornerShape(5.dp))
    }
    Text(
        text,
        Modifier
            .then(surface)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { this.selected = selected }
            .padding(horizontal = 14.dp, vertical = 9.dp),
        style = pal.list.copy(fontSize = pal.sp(14), fontWeight = FontWeight.SemiBold),
        color = if (selected) onAccent(pal) else pal.text,
        maxLines = 1,
    )
}

/** The look of a switch. Whatever contains it handles the tap. */
@Composable
fun Toggle(on: Boolean, modifier: Modifier = Modifier) {
    val pal = LocalPalette.current
    val position by animateFloatAsState(if (on) 1f else 0f, tween(200), label = "switch")
    val lit = if (LocalUi.current.accent == AccentChoice.Theme && pal.look == Look.Plain) Color(0xFF34C25A) else pal.accent
    Canvas(modifier.size(51.dp, 31.dp)) {
        val corner = CornerRadius(size.height / 2)
        drawRoundRect(pal.text.copy(alpha = 0.18f), cornerRadius = corner)
        drawRoundRect(lit, cornerRadius = corner, alpha = position)
        val r = size.height / 2 - 2.dp.toPx()
        val x = 2.dp.toPx() + r + position * (size.width - 4.dp.toPx() - 2 * r)
        drawCircle(Color.Black.copy(alpha = 0.18f), r, Offset(x, size.height / 2 + 1.dp.toPx()))
        drawCircle(Color.White, r, Offset(x, size.height / 2))
    }
}

fun speedLabel(rate: Float): String =
    if (rate % 1f == 0f) "${rate.toInt()}×" else String.format(Locale.US, "%.2f", rate).trimEnd('0') + "×"

private fun badges(player: Player): List<String> = buildList {
    if (player.bitPerfect) add("Bit-Perfect")
    else if (player.rate != 1f) add(speedLabel(player.rate))
    if (player.sleepAtEndOfTrack) add("Sleep: end of song")
    if (player.sleepMinutesLeft > 0) add("Sleep ${player.sleepMinutesLeft} min")
    if (player.loopStart != null) add(if (player.loopEnd == null) "A–" else "A–B")
    if (player.balance != 0f) add(if (player.balance < 0) "Bal L" else "Bal R")
    player.quality?.let { add(it.title) }
}

/** Sound quality, speed, sleep timer, A-B repeat and balance, shown only when set. */
@Composable
fun StatusBadges(modifier: Modifier = Modifier) {
    val pal = LocalPalette.current
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        for (text in badges(LocalPlayer.current)) {
            Text(
                text,
                Modifier.background(pal.accent.copy(alpha = 0.2f), CircleShape).padding(horizontal = 9.dp, vertical = 3.dp),
                style = pal.caption.copy(fontSize = pal.sp(11), fontWeight = FontWeight.SemiBold),
                color = pal.accent, maxLines = 1,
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
        // Keep the line between steps while a finger is on it.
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
    Text(text, modifier, style = pal.caption.copy(fontWeight = FontWeight.SemiBold), color = pal.secondaryText)
}

@Composable
fun HSpace(width: Dp) = Spacer(Modifier.width(width))

/** Swallows taps so they don't reach what is underneath. */
@Composable
fun Modifier.blockTouches(): Modifier =
    clickable(remember { MutableInteractionSource() }, indication = null, onClick = {})
