package com.sachinth19.cadence.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.FastForward
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Radio
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sachinth19.cadence.data.formatTime

private val Tab.icon: ImageVector
    get() = when (this) {
        Tab.Home -> Icons.Rounded.Home
        Tab.Library -> Icons.Rounded.LibraryMusic
        Tab.Radio -> Icons.Rounded.Radio
        Tab.Search -> Icons.Rounded.Search
    }

/** Folds the bar while the page scrolls down and opens it again on the way up. */
class BarFold : NestedScrollConnection {
    var isFolded by mutableStateOf(false)

    override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
        if (consumed.y < -12f) isFolded = true else if (consumed.y > 12f) isFolded = false
        return Offset.Zero
    }
}

/**
 * The playing song above the tabs. Folded, both share one row: the open tab, the song and Search.
 */
@Composable
fun BottomBar(fold: BarFold, modifier: Modifier = Modifier) {
    val ui = LocalUi.current
    val pal = LocalPalette.current
    val shade = listOf(pal.background.copy(alpha = 0f), pal.background.copy(alpha = 0.75f))
    Box(modifier.fillMaxWidth().background(Brush.verticalGradient(shade)), contentAlignment = Alignment.BottomCenter) {
        AnimatedContent(
            fold.isFolded,
            Modifier.navigationBarsPadding().padding(horizontal = 16.dp, vertical = 10.dp).widthIn(max = 560.dp),
            transitionSpec = {
                (fadeIn(tween(220, delayMillis = 60)) togetherWith fadeOut(tween(120))) using SizeTransform(clip = false)
            },
            contentAlignment = Alignment.BottomCenter,
            label = "bar",
        ) { folded ->
            if (folded) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (ui.tab != Tab.Search) TabCircle(ui.tab) { fold.isFolded = false }
                    MiniPlayer(compact = true, Modifier.weight(1f))
                    TabCircle(Tab.Search) {
                        fold.isFolded = false
                        ui.openTab(Tab.Search)
                    }
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    MiniPlayer(compact = false, Modifier.fillMaxWidth())
                    Row(Modifier.fillMaxWidth().height(62.dp).frosted(CircleShape).padding(5.dp)) {
                        for (tab in Tab.entries) TabKey(tab, ui.tab == tab, Modifier.weight(1f)) { ui.openTab(tab) }
                    }
                }
            }
        }
    }
}

@Composable
private fun TabKey(tab: Tab, isOpen: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val pal = LocalPalette.current
    val fill by animateColorAsState(if (isOpen) pal.fill else pal.fill.copy(alpha = 0f), label = "tab")
    val color = if (isOpen) pal.text else pal.text.copy(alpha = 0.62f)
    Column(
        modifier
            .fillMaxHeight()
            .clip(CircleShape)
            .background(fill)
            .selectable(isOpen, role = Role.Tab, onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(tab.icon, null, Modifier.size(25.dp), tint = color)
        Text(tab.title, style = pal.caption.copy(fontSize = pal.sp(11), fontWeight = FontWeight.SemiBold), color = color, maxLines = 1)
    }
}

@Composable
private fun TabCircle(tab: Tab, onClick: () -> Unit) {
    Box(
        Modifier.size(50.dp).frosted(CircleShape).clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Icon(tab.icon, tab.title, Modifier.size(24.dp), tint = LocalPalette.current.text) }
}

/**
 * The song that is playing. Tap it or pull it up to open the player; drag sideways to move
 * through the song.
 */
@Composable
private fun MiniPlayer(compact: Boolean, modifier: Modifier) {
    val app = LocalApp.current
    val player = LocalPlayer.current
    val ui = LocalUi.current
    val pal = LocalPalette.current
    val preview = remember { mutableStateOf<Float?>(null) }
    val track = player.current
    val dragged = preview.value
    Row(
        modifier
            .height(if (compact) 50.dp else 56.dp)
            .frosted(CircleShape)
            .drawBehind {
                val shown = preview.value ?: return@drawBehind
                drawRect(pal.text.copy(alpha = 0.16f), size = Size(size.width * shown, size.height))
            }
            .clickable(onClickLabel = "Open player") { ui.showPlayer = true }
            .seekGestures(preview, tap = false)
            .pointerInput(Unit) {
                var pulled = 0f
                detectVerticalDragGestures(
                    onDragStart = { pulled = 0f },
                    onDragEnd = { if (pulled < -24.dp.toPx()) ui.showPlayer = true },
                ) { event, amount ->
                    event.consume()
                    pulled += amount
                }
            }
            .padding(start = if (compact) 7.dp else 9.dp, end = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Cover(track?.artworkKey, Modifier.size(if (compact) 36.dp else 40.dp), corner = 20.dp)
        Column(Modifier.weight(1f).padding(horizontal = 11.dp)) {
            Text(
                track?.title ?: "Not Playing", style = pal.list.copy(fontSize = pal.sp(14), fontWeight = FontWeight.SemiBold), color = if (pal.isRetro) Retro.lcdGreen else pal.text,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            val below = if (dragged != null) "${formatTime(dragged * player.duration)} of ${formatTime(player.duration)}" else player.liveLine ?: track?.artist
            if (below != null) {
                Text(below, style = pal.caption.copy(fontSize = pal.sp(12)), color = pal.secondaryText, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        IconKey(
            if (player.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
            if (player.isPlaying) "Pause" else "Play", app::toggle, size = 30.dp,
        )
        if (!compact) IconKey(Icons.Rounded.FastForward, "Next", { player.next() }, size = 28.dp)
    }
}
