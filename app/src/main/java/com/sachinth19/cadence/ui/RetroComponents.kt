package com.sachinth19.cadence.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sachinth19.cadence.audio.Analyzer
import com.sachinth19.cadence.data.formatTime
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

private fun gray(value: Float) = Color(value, value, value)

// Materials

fun Modifier.brushedMetal() = drawWithCache {
    val base = Brush.verticalGradient(listOf(gray(0.86f), gray(0.72f), gray(0.80f)))
    val line = 1.dp.toPx()
    val count = (size.height / line).toInt()
    val grain = List(count) { y ->
        val noise = abs(sin(y * 12.9898) * 43758.5453) % 1.0
        (if (y % 2 == 0) Color.White else Color.Black).copy(alpha = (0.025 + 0.06 * noise).toFloat())
    }
    onDrawBehind {
        drawRect(base)
        grain.forEachIndexed { y, color ->
            drawRect(color, Offset(0f, y * line), Size(size.width, line * 0.6f))
        }
    }
}

fun Modifier.walnut() = drawWithCache {
    val base = Brush.horizontalGradient(listOf(Retro.walnutDark, Retro.walnutLight, Retro.walnutDark))
    val unit = 1.dp.toPx()
    val width = size.width / unit
    val height = size.height / unit
    val grain = buildList {
        var x = 1.5f
        var i = 0
        while (x < width) {
            val path = Path()
            path.moveTo(x * unit, 0f)
            var y = 0f
            while (y <= height) {
                val dx = sin(y / 23 + i * 1.7f) * 1.4f + sin(y / 7 + i) * 0.4f
                path.lineTo((x + dx) * unit, y * unit)
                y += 4f
            }
            add(path)
            x += 2.6f
            i++
        }
    }
    onDrawBehind {
        drawRect(base)
        grain.forEachIndexed { i, path ->
            drawPath(
                path,
                Color.Black.copy(alpha = if (i % 3 == 0) 0.35f else 0.16f),
                style = Stroke((if (i % 4 == 0) 1.2f else 0.6f) * unit),
            )
        }
        drawRect(Color.White.copy(alpha = 0.12f), size = Size(unit, size.height))
        drawRect(Color.Black.copy(alpha = 0.5f), Offset(size.width - unit, 0f), Size(unit, size.height))
    }
}

/** Dark lines over the content, like a CRT or an LCD. */
fun Modifier.scanlines(alpha: Float) = drawWithContent {
    drawContent()
    val step = 2.5.dp.toPx()
    val line = 1.dp.toPx()
    var y = 0f
    while (y < size.height) {
        drawRect(Color.Black.copy(alpha = alpha), Offset(0f, y), Size(size.width, line))
        y += step
    }
}

/** The same lines behind the content, so covers and text stay clean. */
fun Modifier.scanlinesBehind(alpha: Float) = drawBehind {
    val step = 2.5.dp.toPx()
    val line = 1.dp.toPx()
    var y = 0f
    while (y < size.height) {
        drawRect(Color.Black.copy(alpha = alpha), Offset(0f, y), Size(size.width, line))
        y += step
    }
}

/** Dark green LCD glass with scanlines, reflection and a bevelled bezel. */
@Composable
fun LcdGlass(modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) {
    val shape = RoundedCornerShape(6.dp)
    Box(
        modifier
            .border(1.dp, Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.35f), Color.White.copy(alpha = 0.7f))), RoundedCornerShape(7.dp))
            .padding(1.dp)
            .clip(shape)
            .background(Brush.verticalGradient(listOf(Color(0.04f, 0.11f, 0.07f), Color(0.015f, 0.045f, 0.03f))))
            .scanlines(0.22f)
            .drawWithContent {
                drawContent()
                drawRect(
                    Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.08f), Color.Transparent), endY = size.height / 2)
                )
            }
            .border(2.dp, Color.Black.copy(alpha = 0.85f), shape)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        content = content,
    )
}

/** Time readout with faint "ghost" segments behind it, like a real LCD. */
@Composable
fun LcdTime(seconds: Double, size: Float) {
    val text = formatTime(seconds)
    Box {
        Text(text.map { if (it == ':') ':' else '8' }.joinToString(""), style = Retro.lcd(size), color = Retro.lcdGreen.copy(alpha = 0.07f))
        Text(text, style = Retro.lcd(size).glow(Retro.lcdGreen, 4f))
    }
}

/** Scrolls text that doesn't fit, like a 90s player's title display. */
@Composable
fun LcdMarquee(text: String, modifier: Modifier = Modifier, size: Float = 13f) {
    val active = LocalVisualsActive.current
    Text(
        text,
        modifier = modifier.then(if (active) Modifier.basicMarquee(iterations = Int.MAX_VALUE) else Modifier),
        style = Retro.lcd(size).glow(Retro.lcdGreen, 2.5f),
        maxLines = 1,
        overflow = TextOverflow.Clip,
    )
}

/** Segmented LED spectrum analyzer. */
@Composable
fun LedSpectrum(modifier: Modifier = Modifier, segments: Int = 9) {
    val player = LocalPlayer.current
    val frame = rememberAnimationFrame(player.isPlaying)
    val bands = remember { FloatArray(Analyzer.BANDS) }
    Canvas(modifier) {
        frame.longValue
        player.analyzer.readBands(bands)
        val gap = 2.dp.toPx()
        val segmentGap = 1.5.dp.toPx()
        val w = (size.width - gap * (bands.size - 1)) / bands.size
        val h = (size.height - segmentGap * (segments - 1)) / segments
        bands.forEachIndexed { i, value ->
            val lit = (value * segments).roundToInt()
            for (s in 0 until segments) {
                val color = when {
                    s >= segments - 1 -> Retro.red
                    s >= segments - 3 -> Retro.amber
                    else -> Retro.lcdGreen
                }
                drawRect(
                    if (s < lit) color else color.copy(alpha = 0.08f),
                    Offset(i * (w + gap), size.height - (s + 1) * h - s * segmentGap),
                    Size(w, h),
                )
            }
        }
    }
}

// VU meter

private val vuMarks = listOf(-20, -10, -7, -5, -3, -2, -1, 0, 1, 2, 3)
private val vuLabels = listOf(-20 to "20", -10 to "10", -5 to "5", 0 to "0", 3 to "+3")

@Composable
fun VuMeter(channel: Int, modifier: Modifier = Modifier) {
    val player = LocalPlayer.current
    val frame = rememberAnimationFrame(player.isPlaying)
    val measurer = rememberTextMeasurer()
    val ink = Color.Black.copy(alpha = 0.75f)
    val shape = RoundedCornerShape(4.dp)
    Box(
        modifier
            .clip(shape)
            .drawWithCache {
                val faceplate = Brush.verticalGradient(listOf(Color(1f, 0.91f, 0.68f), Color(0.96f, 0.68f, 0.30f)))
                val pivot = Offset(size.width / 2, size.height * 1.12f)
                val radius = min(size.height * 0.92f, size.width * 0.62f)
                fun point(degrees: Float, r: Float): Offset {
                    val a = degrees * PI.toFloat() / 180
                    return Offset(pivot.x + r * sin(a), pivot.y - r * cos(a))
                }
                fun angle(db: Int) = -48f + (db + 20) / 23f * 96f
                fun arc(from: Float, to: Float) = Path().apply {
                    val start = point(from, radius * 0.8f)
                    moveTo(start.x, start.y)
                    var d = from
                    while (d < to) {
                        d = min(d + 2, to)
                        val p = point(d, radius * 0.8f)
                        lineTo(p.x, p.y)
                    }
                }
                val scale = arc(angle(-20), angle(0))
                val redZone = arc(angle(0), angle(3))
                onDrawBehind {
                    drawRect(faceplate)
                    drawPath(scale, ink, style = Stroke(1.dp.toPx()))
                    drawPath(redZone, Retro.red, style = Stroke(3.dp.toPx()))
                    for (db in vuMarks) {
                        drawLine(
                            if (db > 0) Retro.red else ink,
                            point(angle(db), radius * 0.8f), point(angle(db), radius * 0.88f), 1.dp.toPx(),
                        )
                    }
                    for ((db, label) in vuLabels) {
                        centeredText(measurer, label, TextStyle(fontSize = 7.sp, fontWeight = FontWeight.SemiBold, color = if (db > 0) Retro.red else ink), point(angle(db), radius * 0.98f))
                    }
                    centeredText(measurer, "VU", TextStyle(fontSize = 11.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Serif, color = ink), Offset(size.width / 2, size.height * 0.74f))
                    centeredText(measurer, if (channel == 0) "L" else "R", TextStyle(fontSize = 8.sp, fontWeight = FontWeight.Black, color = ink), Offset(10.dp.toPx(), size.height - 9.dp.toPx()))
                }
            }
            .border(1.5.dp, Color.Black.copy(alpha = 0.65f), shape)
    ) {
        Canvas(Modifier.fillMaxSize()) {
            frame.longValue
            val value = player.analyzer.readVu(channel)
            val pivot = Offset(size.width / 2, size.height * 1.12f)
            val length = min(size.height * 0.92f, size.width * 0.62f) * 0.92f
            val a = (-48 + value * 96) * PI.toFloat() / 180
            drawLine(
                Color.Black.copy(alpha = 0.85f), pivot,
                Offset(pivot.x + length * sin(a), pivot.y - length * cos(a)), 1.2.dp.toPx(),
            )
            drawRect(Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.35f), Color.Transparent), endY = size.height / 2))
        }
    }
}

fun DrawScope.centeredText(measurer: TextMeasurer, text: String, style: TextStyle, center: Offset) {
    val layout = measurer.measure(text, style)
    drawText(layout, topLeft = center - Offset(layout.size.width / 2f, layout.size.height / 2f))
}

// Controls

/** Aluminium push-key. [latched] keeps it pressed down, like a cassette PLAY key. */
@Composable
fun RetroKey(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    latched: Boolean = false,
    enabled: Boolean = true,
    description: String? = null,
    padding: Dp = 10.dp,
    content: @Composable BoxScope.() -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val down = pressed || latched
    val shape = RoundedCornerShape(4.dp)
    Box(
        modifier
            .offset(y = if (down) 1.5.dp else 0.dp)
            .shadow(if (down) 0.5.dp else 3.dp, shape)
            .background(
                Brush.verticalGradient(if (down) listOf(gray(0.60f), gray(0.73f)) else listOf(gray(0.95f), gray(0.70f))),
                shape,
            )
            .border(1.dp, Color.Black.copy(alpha = 0.45f), shape)
            .clickable(interaction, indication = null, enabled = enabled, role = Role.Button, onClick = onClick)
            .then(if (description != null) Modifier.semantics { contentDescription = description } else Modifier)
            .padding(horizontal = padding, vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        CompositionLocalProvider(LocalContentColor provides Color.Black.copy(alpha = if (enabled) 0.75f else 0.3f)) { content() }
    }
}

val retroKeyText = TextStyle(fontSize = 11.sp, fontWeight = FontWeight.Black, letterSpacing = 0.8.sp)

@Composable
fun RetroIconKey(
    icon: ImageVector,
    description: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    latched: Boolean = false,
) {
    RetroKey(onClick, modifier, latched, description = description) {
        Icon(icon, null, Modifier.size(22.dp))
    }
}

/** Small key with an LED that lights when the function is on. */
@Composable
fun LedKey(title: String, isOn: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    RetroKey(onClick, modifier.semantics { stateDescription = if (isOn) "On" else "Off" }, padding = 3.dp) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Spacer(
                Modifier
                    .size(7.dp)
                    .drawBehind {
                        if (isOn) {
                            drawCircle(
                                Brush.radialGradient(listOf(Retro.amber, Color.Transparent), radius = size.width * 1.5f),
                                radius = size.width * 1.5f,
                            )
                        }
                        drawCircle(if (isOn) Retro.amber else gray(0.3f))
                    }
            )
            Text(title, Modifier.widthIn(min = 28.dp), style = retroKeyText.copy(fontSize = 9.sp), color = LocalContentColor.current, maxLines = 1, textAlign = TextAlign.Center)
        }
    }
}

/** Rotary knob. Drag up or down to turn it. [value] is 0…1. */
@Composable
fun Knob(value: Float, onChange: (Float) -> Unit, label: String, diameter: Dp) {
    val currentValue by rememberUpdatedState(value)
    val change by rememberUpdatedState(onChange)
    var turning by remember { mutableFloatStateOf(0f) }
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Canvas(
            Modifier
                .size(diameter + 22.dp)
                .semantics {
                    contentDescription = label
                    progressBarRangeInfo = ProgressBarRangeInfo(value, 0f..1f)
                    setProgress { change(it.coerceIn(0f, 1f)); true }
                }
                .pointerInput(Unit) {
                    detectDragGestures(onDragStart = { turning = currentValue }) { event, drag ->
                        event.consume()
                        turning = (turning + (drag.x - drag.y) / 150.dp.toPx()).coerceIn(0f, 1f)
                        change(turning)
                    }
                }
        ) {
            val d = diameter.toPx()
            for (i in 0..10) rotate(-135f + i * 27f) {
                drawRect(Color.Black.copy(alpha = 0.55f), Offset(center.x - 0.75.dp.toPx(), center.y - d / 2 - 9.dp.toPx()), Size(1.5.dp.toPx(), 4.dp.toPx()))
            }
            drawCircle(Brush.radialGradient(listOf(gray(0.28f), gray(0.06f)), radius = d * 0.6f), d / 2 + 2.dp.toPx())
            drawCircle(Brush.sweepGradient(listOf(gray(0.9f), gray(0.55f), gray(0.92f), gray(0.5f), gray(0.9f))), d * 0.43f)
            drawCircle(Brush.verticalGradient(listOf(gray(0.95f), gray(0.7f)), center.y - d * 0.31f, center.y + d * 0.31f), d * 0.31f)
            rotate(-135f + value * 270f) {
                drawRoundRect(
                    Retro.amber,
                    Offset(center.x - 2.dp.toPx(), center.y - d * 0.36f),
                    Size(4.dp.toPx(), d * 0.2f),
                    CornerRadius(2.dp.toPx()),
                )
            }
        }
        Text(label, style = Retro.engraved())
    }
}

// Cassette

@Composable
fun Cassette(title: String, artist: String, modifier: Modifier = Modifier) {
    val player = LocalPlayer.current
    val shape = RoundedCornerShape(8.dp)
    Column(
        modifier
            .background(Color.Black, shape)
            .border(1.5.dp, Brush.verticalGradient(listOf(Color.Black, gray(0.55f))), shape)
            .drawWithContent {
                drawContent()
                drawRect(
                    Brush.linearGradient(
                        listOf(Color.White.copy(alpha = 0.13f), Color.Transparent, Color.White.copy(alpha = 0.04f)),
                        Offset.Zero, Offset(size.width, size.height),
                    )
                )
            }
            .padding(8.dp)
            .background(Brush.verticalGradient(listOf(gray(0.24f), gray(0.12f))), RoundedCornerShape(6.dp))
            .padding(8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(3.dp))
                .drawBehind {
                    drawRect(Retro.cream)
                    val stripe = 5.dp.toPx()
                    drawRect(Retro.amber, Offset(0f, size.height - stripe), Size(size.width / 2, stripe))
                    drawRect(Color(0.86f, 0.32f, 0.14f), Offset(size.width / 2, size.height - stripe), Size(size.width / 2, stripe))
                }
                .padding(start = 10.dp, end = 10.dp, top = 3.dp, bottom = 9.dp)
        ) {
            Text(title, style = Retro.handwriting(17f), color = Retro.ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(artist, style = Retro.handwriting(12f), color = Retro.ink.copy(alpha = 0.75f), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Reels(progress = { player.progress }, playing = player.isPlaying, Modifier.fillMaxWidth().weight(1f))
    }
}

/** Two tape reels; the left pack shrinks and the right one grows as the song plays. */
@Composable
private fun Reels(progress: () -> Float, playing: Boolean, modifier: Modifier) {
    val frame = rememberAnimationFrame(playing, settle = false)
    Canvas(modifier) {
        val seconds = frame.longValue % 3_600_000_000_000L / 1e9
        val window = Path().apply {
            addRoundRect(
                RoundRect(
                    Rect(size.width * 0.08f, 1.dp.toPx(), size.width * 0.92f, size.height - 1.dp.toPx()),
                    CornerRadius(size.height / 2),
                )
            )
        }
        clipPath(window) {
            drawRect(Color(0.09f, 0.07f, 0.06f))
            val hub = min(size.height * 0.24f, 26.dp.toPx())
            val full = min(size.height * 0.62f, size.width * 0.24f)
            val p = progress()
            val reels = listOf(
                Offset(size.width * 0.3f, size.height / 2) to hub + (full - hub) * sqrt(1 - p),
                Offset(size.width * 0.7f, size.height / 2) to hub + (full - hub) * sqrt(p),
            )
            for ((center, radius) in reels) {
                drawCircle(Color(0.30f, 0.18f, 0.11f), radius, center)
                drawCircle(Retro.cream, hub, center)
                val turn = Math.toDegrees(-seconds * 5 * hub / radius) % 360
                for (i in 0 until 6) rotate((turn + i * 60).toFloat(), center) {
                    drawRect(gray(0.2f), Offset(center.x - hub * 0.1f, center.y - hub * 0.95f), Size(hub * 0.2f, hub * 0.42f))
                }
                drawCircle(gray(0.15f), hub * 0.35f, center)
            }
        }
    }
}

/** A record peeking out from behind an album cover. */
@Composable
fun VinylDisc(modifier: Modifier = Modifier) {
    Canvas(modifier.clip(CircleShape)) {
        val r = min(size.width, size.height) / 2
        drawCircle(gray(0.05f), r)
        var groove = r * 0.94f
        while (groove > r * 0.36f) {
            drawCircle(Color.White.copy(alpha = 0.06f), groove, style = Stroke(0.5.dp.toPx()))
            groove -= 2.5.dp.toPx()
        }
        drawCircle(
            Brush.sweepGradient(
                listOf(Color.Transparent, Color.White.copy(alpha = 0.12f), Color.Transparent, Color.White.copy(alpha = 0.08f), Color.Transparent)
            ),
            r,
        )
        drawCircle(Retro.amber, r * 0.32f)
        drawCircle(Color.Black, r * 0.03f)
    }
}
