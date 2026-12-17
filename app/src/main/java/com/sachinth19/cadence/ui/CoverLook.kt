package com.sachinth19.cadence.ui

import android.graphics.Bitmap
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.ContentScale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** A heavily blurred cover of the current song that fills its space, darkened so white text stays readable. */
@Composable
fun CoverBackdrop(dim: Float, modifier: Modifier = Modifier) {
    val artwork = LocalArtwork.current
    val pal = LocalPalette.current
    val key = LocalPlayer.current.current?.artworkKey
    val image by produceState<Bitmap?>(null, key) {
        value = key?.let { withContext(Dispatchers.IO) { artwork.blurred(it) } }
    }
    Box(modifier.background(if (pal.isPaper) Color(0xFF1C1E22) else Color(0xFF1A1A1D))) {
        Crossfade(image, animationSpec = tween(700), label = "backdrop") { bitmap ->
            if (bitmap != null) {
                Image(
                    remember(bitmap) { bitmap.asImageBitmap() }, null, Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop, filterQuality = FilterQuality.High,
                )
            }
        }
        val shades = listOf(Color.Black.copy(alpha = dim * 0.7f), Color.Black.copy(alpha = dim), Color.Black.copy(alpha = (dim + 0.12f).coerceAtMost(1f)))
        Spacer(Modifier.fillMaxSize().background(Brush.verticalGradient(shades)).then(if (pal.isPaper) Modifier.paperDots() else Modifier))
    }
}

/** The theme on a page of the cover's colour: deep in the dark theme, a pale wash in the light one. */
@Composable
fun coverTint(key: String?): Palette {
    val pal = LocalPalette.current
    val artwork = LocalArtwork.current
    val average by produceState(key?.let(artwork::knownAverage), key) {
        value = key?.let { withContext(Dispatchers.IO) { artwork.averageColor(it) } }
    }
    val page by animateColorAsState(
        average?.let {
            when {
                pal.look != Look.Plain -> lerp(Color(it), pal.background, 0.8f)
                pal.isDark -> lerp(Color(it), Color.Black, 0.62f)
                else -> lerp(Color(it), Color.White, 0.8f)
            }
        } ?: pal.background,
        tween(400), label = "page",
    )
    return remember(pal, page) { pal.tinted(page) }
}

/** Lets the lower part of a picture melt into what is behind it. [from] is where that starts, 0…1. */
fun Modifier.meltsAway(from: Float): Modifier = graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
    .drawWithContent {
        drawContent()
        drawRect(
            Brush.verticalGradient(0f to Color.Black, from to Color.Black, 1f to Color.Transparent),
            blendMode = BlendMode.DstIn,
        )
    }

/** White on the blurred cover, with the cover's strongest colour as the accent. */
@Composable
fun playerPalette(): Palette {
    val pal = LocalPalette.current
    val artwork = LocalArtwork.current
    val key = LocalPlayer.current.current?.artworkKey
    val vivid by produceState<Int?>(null, key) {
        value = key?.let { withContext(Dispatchers.IO) { artwork.vividColor(it) } }
    }
    val accent by animateColorAsState(vivid?.let { Color(it) } ?: Color.White, tween(600), label = "accent")
    return remember(pal, accent) { pal.onCover(accent) }
}
