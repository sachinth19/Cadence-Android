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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Whether the full player takes its look from the current cover. */
@Composable
fun usesCoverLook(): Boolean =
    LocalUi.current.artworkBackground && !LocalPalette.current.isRetro && LocalPlayer.current.current?.artworkKey != null

/** The theme with the cover's strongest colour as its accent, for a page on top of [CoverBackdrop]. */
@Composable
fun coverPalette(): Palette {
    val pal = LocalPalette.current
    val artwork = LocalArtwork.current
    val key = LocalPlayer.current.current?.artworkKey
    val vivid by produceState<Int?>(null, key) {
        value = key?.let { withContext(Dispatchers.IO) { artwork.vividColor(it) } }
    }
    val text = if (pal.isDark) pal.text else Color.White
    val accent by animateColorAsState(vivid?.let { Color(it) } ?: if (pal.isDark) pal.accent else text, tween(600), label = "accent")
    return remember(pal, accent) { pal.onCover(text, accent) }
}

/** A heavily blurred cover that fills its space, darkened so text stays readable. */
@Composable
fun CoverBackdrop(dim: Float, modifier: Modifier = Modifier) {
    val pal = LocalPalette.current
    val artwork = LocalArtwork.current
    val key = LocalPlayer.current.current?.artworkKey
    val image by produceState<Bitmap?>(null, key) {
        value = key?.let { withContext(Dispatchers.IO) { artwork.blurred(it) } }
    }
    val base = if (pal.isDark) pal.background else Color(0xFF121214)
    Box(modifier.background(base)) {
        Crossfade(image, animationSpec = tween(700), label = "backdrop") { bitmap ->
            if (bitmap != null) {
                Image(
                    remember(bitmap) { bitmap.asImageBitmap() }, null, Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop, filterQuality = FilterQuality.High,
                )
            }
        }
        val scrim = listOf(base.copy(alpha = dim * 0.8f), base.copy(alpha = dim), base.copy(alpha = (dim + 0.2f).coerceAtMost(1f)))
        Spacer(
            Modifier
                .fillMaxSize()
                .background(Brush.verticalGradient(scrim))
                .then(if (pal.isPaper) Modifier.paperDots() else if (pal.isTerminal) Modifier.scanlinesBehind(0.2f) else Modifier)
        )
    }
}
