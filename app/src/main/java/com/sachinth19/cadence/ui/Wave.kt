package com.sachinth19.cadence.ui

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.unit.dp
import com.sachinth19.cadence.audio.Analyzer
import com.sachinth19.cadence.audio.SongAnalysis
import com.sachinth19.cadence.data.formatTime
import kotlin.math.max
import kotlin.math.sin

/**
 * Seeks in the current song. The finger's place is kept in [preview] as 0…1 and applied when it
 * lifts. A tap also seeks when [tap] is set.
 */
fun Modifier.seekGestures(preview: MutableState<Float?>, tap: Boolean): Modifier = composed {
    val player = LocalPlayer.current
    if (player.current == null) return@composed this
    val drag = pointerInput(player) {
        fun fraction(x: Float) = (x / size.width).coerceIn(0f, 1f)
        detectHorizontalDragGestures(
            onDragStart = { preview.value = fraction(it.x) },
            onDragEnd = {
                preview.value?.let { player.seek(it * player.duration) }
                preview.value = null
            },
            onDragCancel = { preview.value = null },
        ) { event, _ ->
            event.consume()
            preview.value = fraction(event.position.x)
        }
    }
    val gestures = if (!tap) drag else drag.pointerInput(player) {
        detectTapGestures { player.seek((it.x / size.width).coerceIn(0f, 1f) * player.duration) }
    }
    gestures.semantics {
        contentDescription = "Seek"
        progressBarRangeInfo = ProgressBarRangeInfo(player.progress, 0f..1f)
        setProgress {
            player.seek(it.coerceIn(0f, 1f) * player.duration)
            true
        }
    }
}

/** The song's own wave, bouncing with the music. It is the visualizer and the seek bar in one. */
@Composable
fun SongWave(preview: MutableState<Float?>, modifier: Modifier = Modifier) {
    val player = LocalPlayer.current
    val ui = LocalUi.current
    val pal = LocalPalette.current
    val moving = player.isPlaying && ui.showVisualizer
    val frame = rememberAnimationFrame(moving)
    val bands = remember { FloatArray(Analyzer.BANDS) }
    val id = player.current?.id
    val analysis = player.analysis
    val rough = remember(id) { SongAnalysis.placeholder(id.orEmpty()) }
    // The real shape grows out of the rough one when it is ready.
    val blend by animateFloatAsState(if (analysis != null) 1f else 0f, tween(500), label = "wave")

    Canvas(modifier.fillMaxWidth().height(74.dp).seekGestures(preview, tap = true)) {
        val seconds = frame.longValue % 3_600_000_000_000L / 1e9f
        if (ui.showVisualizer) player.analyzer.readBands(bands) else bands.fill(0f)
        val step = (if (pal.isPaper) 6f else 5.4f).dp.toPx()
        val count = max((size.width / step).toInt(), 1)
        val slot = size.width / count
        val bar = slot * 0.6f
        val played = preview.value ?: player.progress
        val rest = if (pal.isPaper) pal.text.copy(alpha = 0.52f) else pal.text.copy(alpha = 0.28f)
        val tallest = size.height - 14.dp.toPx()
        for (i in 0 until count) {
            val point = (i * SongAnalysis.POINTS / count).coerceAtMost(SongAnalysis.POINTS - 1)
            val shape = rough[point] + ((analysis?.wave?.get(point) ?: rough[point]) - rough[point]) * blend
            // Neighbours follow different bands, so the whole wave dances and not just one side.
            val live = bands[(i * 7 + i / 3) % bands.size]
            val h = max(3.dp.toPx(), tallest * (0.12f + 0.88f * shape) * (0.5f + 0.5f * live))
            val x = i * slot + (slot - bar) / 2
            val y = (size.height - h) / 2
            val isPlayed = (i + 0.5f) / count <= played
            val color = when {
                !isPlayed -> rest
                pal.isSynthwave -> lerp(pal.visualizer.first(), pal.visualizer.last(), i / count.toFloat())
                else -> pal.accent
            }
            when {
                pal.isTerminal -> drawRect(color, Offset(x, y), Size(bar, h))
                pal.isPaper -> rotate(1.6f * sin(i * 2.1f + seconds * 4), Offset(x, size.height / 2)) {
                    drawRoundRect(color, Offset(x, y), Size(bar, h), CornerRadius(bar / 2))
                }
                else -> drawRoundRect(color, Offset(x, y), Size(bar, h), CornerRadius(bar / 2))
            }
        }
        val x = played * size.width
        val line = 3.dp.toPx()
        drawRoundRect(pal.accent, Offset(x - line / 2, 6.dp.toPx()), Size(line, size.height - 6.dp.toPx()), CornerRadius(line / 2))
        val r = (if (preview.value != null) 10 else 7).dp.toPx()
        if (pal.isTerminal) {
            drawRect(pal.accent, Offset(x - r * 0.8f, 0f), Size(r * 1.6f, r * 1.6f))
        } else {
            drawCircle(pal.accent, r, Offset(x, 8.dp.toPx()))
        }
    }
}

/**
 * The thin line on top of the mini player. Drag it to move through the song: it thickens and
 * shows the time. Taps pass through, so they still open the player.
 */
@Composable
fun SeekLine(modifier: Modifier = Modifier) {
    val player = LocalPlayer.current
    val pal = LocalPalette.current
    val preview = remember { mutableStateOf<Float?>(null) }
    val dragging = preview.value
    val thickness by animateDpAsState(if (dragging != null) 7.dp else 3.dp, label = "line")
    BoxWithConstraints(modifier.fillMaxWidth().height(18.dp).seekGestures(preview, tap = false)) {
        Canvas(Modifier.fillMaxSize()) {
            val h = thickness.toPx()
            val x = (preview.value ?: player.progress) * size.width
            drawRect(pal.text.copy(alpha = 0.18f), size = Size(size.width, h))
            drawRect(pal.accent, size = Size(x, h))
            if (player.current != null) drawCircle(pal.accent, if (preview.value != null) 8.dp.toPx() else 4.dp.toPx(), Offset(x, h / 2))
        }
        if (dragging != null) {
            val left = (maxWidth * dragging - 28.dp).coerceIn(4.dp, (maxWidth - 64.dp).coerceAtLeast(4.dp))
            Text(
                formatTime(dragging * player.duration),
                Modifier
                    .offset(x = left, y = (-40).dp)
                    .background(pal.accent, RoundedCornerShape(if (pal.isTerminal) 0.dp else 10.dp))
                    .padding(horizontal = 10.dp, vertical = 4.dp),
                style = pal.list,
                color = onAccent(pal),
                maxLines = 1,
                softWrap = false,
            )
        }
    }
}
