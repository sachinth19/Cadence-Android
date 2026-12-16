package com.sachinth19.cadence.ui

import android.graphics.ComposePathEffect
import android.graphics.CornerPathEffect
import android.graphics.DiscretePathEffect
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.PointMode
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.toComposePathEffect
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Makes a line look drawn by hand: broken into short pieces, nudged and rounded off again. */
private fun wobble(segment: Float, amount: Float): PathEffect =
    ComposePathEffect(CornerPathEffect(segment), DiscretePathEffect(segment, amount)).toComposePathEffect()

/** The faint dots of a sketchbook page. */
fun Modifier.paperDots(): Modifier = drawWithCache {
    val step = 14.dp.toPx()
    val dots = buildList {
        var y = step / 2
        while (y < this@drawWithCache.size.height) {
            var x = step / 2
            while (x < this@drawWithCache.size.width) {
                add(Offset(x, y))
                x += step
            }
            y += step
        }
    }
    onDrawBehind { drawPoints(dots, PointMode.Points, Color(0x1AFFFAEB), 1.4.dp.toPx(), StrokeCap.Round) }
}

/** A hand-drawn box around the content. */
fun Modifier.sketchBorder(color: Color, width: Dp = 1.8.dp, fill: Color = Color.Transparent): Modifier = drawWithCache {
    val inset = width.toPx() + 1.dp.toPx()
    val right = size.width - inset
    val bottom = size.height - inset
    val path = Path().apply {
        moveTo(inset, inset)
        lineTo(right, inset)
        lineTo(right, bottom)
        lineTo(inset, bottom)
        close()
    }
    val stroke = Stroke(width.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round, pathEffect = wobble(16.dp.toPx(), 1.2.dp.toPx()))
    onDrawBehind {
        if (fill != Color.Transparent) drawRect(fill, Offset(inset, inset), Size(right - inset, bottom - inset))
        drawPath(path, color, style = stroke)
    }
}

/** The wavy red line under a song title. */
fun Modifier.wavyUnderline(color: Color): Modifier = drawBehind {
    val u = size.height / 12
    val w = size.width.coerceAtMost(290.dp.toPx())
    fun x(value: Float) = value / 290 * w
    val path = Path().apply {
        moveTo(x(3f), 7 * u)
        cubicTo(x(60f), 2 * u, x(120f), 10 * u, x(180f), 5 * u)
        cubicTo(x(220f), 2 * u, x(260f), 4 * u, x(286f), 7 * u)
    }
    drawPath(path, color, style = Stroke(3.dp.toPx(), cap = StrokeCap.Round))
}

/** Button inside a chalk circle that doesn't quite close. */
@Composable
fun SketchButton(
    icon: ImageVector,
    description: String,
    diameter: Dp,
    onClick: () -> Unit,
    color: Color = LocalPalette.current.text,
) {
    val ring = remember {
        PathParser().parsePathString("M52 4C22 3 4 24 5 52c1 27 20 44 47 43 28-1 45-20 43-47C93 22 74 5 47 6").toPath()
    }
    Box(
        Modifier
            .size(diameter)
            .clickable(role = Role.Button, onClickLabel = description, onClick = onClick)
            .drawBehind {
                scale(size.width / 100, Offset.Zero) {
                    drawPath(ring, color, style = Stroke(3f, cap = StrokeCap.Round))
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, description, Modifier.size(diameter * 0.46f), tint = color)
    }
}

/** The album cover in a chalk frame; a drawing of a train when the song has none. */
@Composable
fun PaperCover(key: String?, modifier: Modifier = Modifier) {
    if (key == null) {
        TrainDrawing(modifier.aspectRatio(1f))
        return
    }
    val color = LocalPalette.current.text
    Box(modifier.aspectRatio(1f), contentAlignment = Alignment.Center) {
        Cover(key, Modifier.fillMaxSize().padding(18.dp), pixels = 1000, corner = 1.dp)
        Canvas(Modifier.fillMaxSize()) {
            val u = size.width / 310
            val hand = wobble(22 * u, 2.2f * u)
            val bold = Stroke(3 * u, cap = StrokeCap.Round, join = StrokeJoin.Round, pathEffect = hand)
            val thin = Stroke(1.6f * u, cap = StrokeCap.Round, pathEffect = hand)
            val far = size.width - 15 * u
            val frame = Path().apply {
                moveTo(15 * u, 15 * u)
                lineTo(far, 15 * u)
                lineTo(far, far)
                lineTo(15 * u, far)
                close()
            }
            drawPath(frame, color, style = bold)
            val edge = 8 * u
            val end = size.width - edge
            // The pen overshoots at the corners.
            for ((from, to) in listOf(
                Offset(2 * u, edge) to Offset(size.width - 2 * u, edge - 2 * u),
                Offset(3 * u, end + 2 * u) to Offset(size.width - 3 * u, end),
                Offset(edge, 3 * u) to Offset(edge + u, size.width - 4 * u),
                Offset(end, 4 * u) to Offset(end + u, size.width - 3 * u),
            )) {
                val line = Path().apply {
                    moveTo(from.x, from.y)
                    lineTo(to.x, to.y)
                }
                drawPath(line, color.copy(alpha = 0.75f), style = thin)
            }
        }
    }
}

private class Mark(
    data: String,
    val fill: Color? = null,
    val line: Boolean = true,
    val color: Color? = null,
    val width: Float = 2.3f,
) {
    val path: Path = PathParser().parsePathString(data).toPath()
}

private fun trainMarks(page: Color): List<Mark> {
    val glow = Color(0xFFF6C667)
    val coral = Color(0xFFFF7D63)
    fun circle(x: Int, y: Int, r: Int) = "M${x - r} ${y}a$r $r 0 1 0 ${2 * r} 0a$r $r 0 1 0 ${-2 * r} 0Z"
    val hatch = listOf(36, 88, 140).joinToString("") { x -> (0..6).joinToString("") { "M${x + 4 + it * 9 / 2} 152l-12 30" } }
    val gravel = (0..43).joinToString("") { "M${20 + it * 33 / 5} 250l-4 9" }
    return listOf(
        Mark("M12 14H334V296H12Z"),
        Mark(circle(262, 66, 46), glow.copy(alpha = 0.09f), line = false),
        Mark(circle(262, 66, 36), glow.copy(alpha = 0.13f), line = false),
        Mark(circle(262, 66, 27), glow.copy(alpha = 0.92f)),
        Mark("M250 48a22 22 0 0 0 6 38", width = 1.3f),
        Mark((262..282 step 4).joinToString("") { "M$it 54l-10 24" }, color = page.copy(alpha = 0.6f), width = 1.5f),
        Mark("M40 60h44M58 70h52M176 44h30M166 54h26", width = 1.5f),
        Mark("M12 236H334M12 246H334"),
        Mark("M22 124H232q34 2 48 40l14 52q2 12-12 12H22z", page),
        Mark("M22 206H290M22 138h214", width = 1.5f),
        Mark("M36 150h38v34H36zM88 150h38v34H88zM140 150h38v34h-38zM196 148h34q20 2 30 36h-64z", glow.copy(alpha = 0.88f)),
        Mark(hatch, color = page.copy(alpha = 0.5f), width = 1.5f),
        Mark("M284 203L334 184V232Z", glow.copy(alpha = 0.16f), line = false),
        Mark(circle(276, 204, 7), coral, color = coral),
        Mark("M286 200l34-10M287 206l36 4", color = coral, width = 1.8f),
        Mark(listOf(54, 90, 198, 234).joinToString("") { circle(it, 230, 9) }, page),
        Mark("M310 296V150M302 296h16M310 150q0-18-18-18M283 132h18l5 13h-28z"),
        Mark("M60 284h78M66 272h66M72 284v10M126 284v10"),
        Mark(gravel, width = 1.1f),
    )
}

@Composable
private fun TrainDrawing(modifier: Modifier) {
    val pal = LocalPalette.current
    val marks = remember(pal) { trainMarks(pal.background) }
    val hand = remember { wobble(14f, 1.1f) }
    Canvas(modifier.clip(RectangleShape)) {
        scale(size.width / 346, Offset.Zero) {
            for (mark in marks) {
                if (mark.fill != null) drawPath(mark.path, mark.fill, style = Fill)
                if (mark.line) {
                    drawPath(
                        mark.path, mark.color ?: pal.text.copy(alpha = if (mark.width < 1.2f) 0.45f else 1f),
                        style = Stroke(mark.width, cap = StrokeCap.Round, join = StrokeJoin.Round, pathEffect = hand),
                    )
                }
            }
        }
    }
}
