package com.sachinth19.cadence.ui

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.unit.dp

/** A picture of the page that bars on top of it can blur. */
class Glass(val layer: GraphicsLayer) {
    var origin by mutableStateOf(Offset.Zero)
}

/** The page behind the current bar; null where nothing can be blurred. */
val LocalGlass = compositionLocalOf<Glass?> { null }

@Composable
fun rememberGlass(): Glass {
    val layer = rememberGraphicsLayer()
    return remember(layer) { Glass(layer) }
}

/** Keeps what is drawn here, so that a bar with [frosted] can show it blurred. */
fun Modifier.glassSource(glass: Glass): Modifier =
    onGloballyPositioned { glass.origin = it.positionInRoot() }
        .drawWithContent {
            glass.layer.record { this@drawWithContent.drawContent() }
            drawLayer(glass.layer)
        }

/** The bars of Paper and Retro aren't glass: one is drawn on paper, the other a piece of wood. */
@Composable
private fun Modifier.solid(): Modifier {
    val pal = LocalPalette.current
    if (pal.isPaper) return sketchBorder(pal.text.copy(alpha = 0.75f), 1.6.dp, Color(0xFF26292F))
    val shape = RoundedCornerShape(12.dp)
    return clip(shape).background(Brush.verticalGradient(Retro.wood)).border(1.dp, Color(0x66FFD9A0), shape)
}

/** Frosted glass. Before Android 12, and with Reduce Blur on, it is a nearly solid colour. */
@Composable
fun Modifier.frosted(shape: Shape, edge: Boolean = true): Modifier {
    val pal = LocalPalette.current
    if (edge && pal.look != Look.Plain) return solid()
    val glass = LocalGlass.current
    val blurs = glass != null && !LocalUi.current.reduceBlur && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    val blurred = rememberGraphicsLayer()
    var position by remember { mutableStateOf(Offset.Zero) }
    val surface = onGloballyPositioned { position = it.positionInRoot() }
        .clip(shape)
        .drawBehind {
            if (blurs && glass != null) {
                val radius = 28.dp.toPx()
                val shift = glass.origin - position
                blurred.renderEffect = BlurEffect(radius, radius, TileMode.Clamp)
                blurred.clip = true
                blurred.record { translate(shift.x, shift.y) { drawLayer(glass.layer) } }
                drawLayer(blurred)
                drawRect(pal.glass)
            } else {
                drawRect(pal.glass.copy(alpha = 0.97f))
            }
        }
    return if (edge) surface.border(0.5.dp, pal.text.copy(alpha = 0.12f), shape) else surface
}
