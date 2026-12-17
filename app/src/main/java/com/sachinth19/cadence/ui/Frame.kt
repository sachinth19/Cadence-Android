package com.sachinth19.cadence.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBackIos
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Height of the bar at the top of a page, without the status bar. */
val topBarHeight = 52.dp

/** Space a page leaves at its end, so nothing stays hidden behind the tab bar. */
val bottomBarSpace = 156.dp

/** Padding of a page's list. [underBar] is for pages that start with a picture behind the status bar. */
@Composable
fun pagePadding(underBar: Boolean = false): PaddingValues {
    val system = WindowInsets.systemBars.asPaddingValues()
    return PaddingValues(
        top = if (underBar) 0.dp else system.calculateTopPadding() + topBarHeight,
        bottom = system.calculateBottomPadding() + bottomBarSpace,
    )
}

/** The sheet a page is written on. */
@Composable
fun Modifier.pageSurface(): Modifier {
    val pal = LocalPalette.current
    val page = background(pal.background)
    return when (pal.look) {
        Look.Plain -> page
        Look.Paper -> page.paperDots()
        Look.Retro -> page.background(Brush.verticalGradient(listOf(Color(0x40A8692F), Color.Transparent)))
    }
}

/** A raised area in the theme's own material. */
@Composable
fun Modifier.card(corner: Dp = 22.dp): Modifier {
    val pal = LocalPalette.current
    return when (pal.look) {
        Look.Plain -> clip(RoundedCornerShape(corner)).background(pal.card)
        Look.Paper -> sketchBorder(pal.text.copy(alpha = 0.5f), 1.5.dp, pal.card).padding(2.dp)
        Look.Retro -> {
            val shape = RoundedCornerShape(8.dp)
            clip(shape).background(pal.card).border(1.dp, Brush.verticalGradient(listOf(Color(0x40FFE2BA), Color(0x80000000))), shape)
        }
    }
}

/** How far a list has moved from its start, from 0 to 1 after [distance]. */
@Composable
fun LazyListState.scrolled(distance: Dp = 56.dp): () -> Float {
    val pixels = with(LocalDensity.current) { distance.toPx() }
    return remember(this, pixels) {
        { if (firstVisibleItemIndex > 0) 1f else (firstVisibleItemScrollOffset / pixels).coerceIn(0f, 1f) }
    }
}

@Composable
fun LazyGridState.scrolled(distance: Dp = 56.dp): () -> Float {
    val pixels = with(LocalDensity.current) { distance.toPx() }
    return remember(this, pixels) {
        { if (firstVisibleItemIndex > 0) 1f else (firstVisibleItemScrollOffset / pixels).coerceIn(0f, 1f) }
    }
}

/**
 * A page with a bar that turns to frosted glass and shows [title] once the list below has moved.
 * [scrolled] goes from 0 to 1.
 */
@Composable
fun Frame(
    title: String,
    scrolled: () -> Float,
    onBack: (() -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {},
    content: @Composable () -> Unit,
) {
    val pal = LocalPalette.current
    val glass = rememberGlass()
    Box(Modifier.fillMaxSize().background(pal.background)) {
        Box(Modifier.fillMaxSize().glassSource(glass).pageSurface()) { content() }
        CompositionLocalProvider(LocalGlass provides glass) {
            Box(Modifier.fillMaxWidth()) {
                Spacer(Modifier.matchParentSize().graphicsLayer { alpha = scrolled() }.frosted(RectangleShape, edge = false))
                Row(
                    Modifier.statusBarsPadding().fillMaxWidth().height(topBarHeight).padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (onBack != null) RoundKey(Icons.AutoMirrored.Rounded.ArrowBackIos, "Back", onBack)
                    Text(
                        title,
                        Modifier.weight(1f).padding(horizontal = 4.dp).graphicsLayer { alpha = scrolled() },
                        style = pal.list.copy(fontWeight = FontWeight.SemiBold), color = pal.text,
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                    actions()
                }
            }
        }
    }
}

/** A round button that stays readable on a cover. */
@Composable
fun RoundKey(icon: ImageVector, description: String, onClick: () -> Unit, modifier: Modifier = Modifier, size: Dp = 40.dp, tint: Color = LocalPalette.current.text) {
    val pal = LocalPalette.current
    Box(
        modifier
            .size(size)
            .clip(CircleShape)
            .background(pal.background.copy(alpha = 0.35f))
            .background(pal.fill)
            .then(if (pal.isPaper) Modifier.border(1.5.dp, pal.text.copy(alpha = 0.6f), CircleShape) else Modifier)
            .clickable(role = Role.Button, onClickLabel = description, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, description, Modifier.size(size * 0.48f), tint = tint)
    }
}

/** The name of a page in large letters. */
@Composable
fun LargeTitle(text: String, subtitle: String? = null) {
    val pal = LocalPalette.current
    Column(Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, bottom = 10.dp)) {
        Text(text, style = pal.heading, maxLines = 2, overflow = TextOverflow.Ellipsis)
        if (subtitle != null) Text(subtitle, Modifier.padding(top = 2.dp), style = pal.caption, color = pal.secondaryText)
    }
}

/** The name of a shelf. With [onMore] it opens the whole list. */
@Composable
fun ShelfTitle(text: String, modifier: Modifier = Modifier, onMore: (() -> Unit)? = null) {
    val pal = LocalPalette.current
    Row(
        modifier
            .fillMaxWidth()
            .then(if (onMore != null) Modifier.clickable(onClickLabel = "Show all", onClick = onMore) else Modifier)
            .padding(start = 20.dp, end = 20.dp, top = 24.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text, style = pal.title, maxLines = 1)
        if (onMore != null) Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, Modifier.size(26.dp), tint = pal.secondaryText)
    }
}
