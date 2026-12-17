package com.sachinth19.cadence.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.sachinth19.cadence.audio.Analyzer
import com.sachinth19.cadence.data.RepeatMode
import com.sachinth19.cadence.data.formatTime
import com.sachinth19.cadence.data.isLive
import java.util.Locale
import kotlin.math.max
import kotlin.math.roundToInt

/** Dark lines over the content, like a CRT or an LCD. */
private fun Modifier.scanlines(alpha: Float) = drawWithContent {
    drawContent()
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
private fun LcdGlass(modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) {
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
private fun LcdTime(seconds: Double, size: Float) {
    val text = formatTime(seconds)
    Box {
        Text(text.map { if (it == ':') ':' else '8' }.joinToString(""), style = Retro.lcd(size), color = Retro.lcdGreen.copy(alpha = 0.07f))
        Text(text, style = Retro.lcd(size).glow(Retro.lcdGreen, 4f))
    }
}

/** Scrolls text that doesn't fit, like a 90s player's title display. */
@Composable
private fun LcdMarquee(text: String, modifier: Modifier = Modifier, size: Float = 13f) {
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
private fun LedSpectrum(modifier: Modifier = Modifier, segments: Int = 9) {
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

/** The green display of the Retro player. [seconds] replaces the time while the song is being dragged. */
@Composable
fun LcdPanel(timeSize: Float, titleSize: Float, spectrum: Dp, seconds: Double?) {
    val player = LocalPlayer.current
    val track = player.current
    LcdGlass(Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    when {
                        player.isPlaying -> Icons.Rounded.PlayArrow
                        track == null -> Icons.Rounded.Stop
                        else -> Icons.Rounded.Pause
                    },
                    null, Modifier.size(16.dp), tint = Retro.lcdGreen,
                )
                HSpace(8.dp)
                LcdTime(seconds ?: player.currentTime, timeSize)
                Spacer(Modifier.weight(1f))
                Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    LcdText(
                        when {
                            track == null -> "TRK --/--"
                            player.isLive -> "LIVE RADIO"
                            else -> String.format(Locale.US, "TRK %02d/%02d", player.currentIndex + 1, player.queue.size)
                        }
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Indicator("A-B", player.loopEnd != null)
                        Indicator("SLP", player.sleepTimerActive)
                        Indicator("SHUF", player.shuffle)
                        Indicator(if (player.repeatMode == RepeatMode.One) "RPT1" else "RPT", player.repeatMode != RepeatMode.Off)
                    }
                }
            }
            LcdMarquee(
                when {
                    track == null -> "CADENCE  ·  TAP A SONG TO PLAY"
                    player.isLive -> "${track.title}  ·  ${player.liveLine}".uppercase()
                    else -> "${track.artist}  —  ${track.title}  ·  ${track.album}".uppercase()
                },
                size = titleSize,
            )
            LedSpectrum(Modifier.fillMaxWidth().height(spectrum))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                LcdText(player.formatInfo.ifEmpty { if (track == null) "NO RECORD" else track.format })
                player.quality?.let { LcdText(it.title.uppercase()) }
                if (player.rate != 1f && !player.isLive) LcdText(speedLabel(player.rate))
                LcdText(if (player.isLive) "ON AIR" else "-" + formatTime(max(player.duration - (seconds ?: player.currentTime), 0.0)))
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
