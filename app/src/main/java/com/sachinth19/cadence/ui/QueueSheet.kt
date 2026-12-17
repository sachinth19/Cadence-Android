package com.sachinth19.cadence.ui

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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DragHandle
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.sachinth19.cadence.data.RepeatMode
import com.sachinth19.cadence.data.Track
import com.sachinth19.cadence.data.formatTime
import kotlin.math.abs
import kotlin.math.sign

private val rowHeight = 62.dp

/** What is playing and what comes next. Drag the handles to reorder. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QueueSheet(onDismiss: () -> Unit) {
    val player = LocalPlayer.current
    val pal = LocalPalette.current
    var dragging by remember { mutableStateOf<Long?>(null) }
    var offset by remember { mutableFloatStateOf(0f) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        containerColor = pal.sheet,
        contentColor = pal.text,
    ) {
        Column(Modifier.fillMaxHeight(0.85f).navigationBarsPadding()) {
            Row(Modifier.padding(start = 20.dp, end = 20.dp, bottom = 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                ModeKey(Icons.Rounded.Shuffle, "Shuffle", player.shuffle, Modifier.weight(1f)) { player.toggleShuffle() }
                ModeKey(
                    if (player.repeatMode == RepeatMode.One) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat,
                    if (player.repeatMode == RepeatMode.One) "Repeat Song" else "Repeat",
                    player.repeatMode != RepeatMode.Off, Modifier.weight(1f),
                ) { player.cycleRepeat() }
            }
            val current = player.current
            if (current != null) {
                QueueRow(current, isCurrent = true)
            } else {
                Text("Nothing playing", Modifier.padding(16.dp), style = pal.list, color = pal.secondaryText)
            }
            Row(Modifier.padding(start = 20.dp, end = 20.dp, top = 10.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Continue Playing", Modifier.weight(1f), style = pal.title)
                if (player.upNext.isNotEmpty()) KeyButton("Clear", { player.clearUpNext() })
            }
            LazyColumn(Modifier.weight(1f)) {
                items(player.upNext, key = { it.uid }) { item ->
                    val isDragged = dragging == item.uid
                    QueueRow(
                        item.track,
                        isCurrent = false,
                        Modifier
                            .zIndex(if (isDragged) 1f else 0f)
                            .graphicsLayer { translationY = if (isDragged) offset else 0f }
                            .background(if (isDragged) pal.card else Color.Transparent)
                            .clickable { player.jumpTo(item.uid) },
                    ) {
                        IconKey(Icons.Rounded.Close, "Remove from Up Next", { player.removeFromUpNext(item.uid) }, tint = pal.secondaryText, size = 18.dp)
                        Box(
                            Modifier
                                .size(44.dp)
                                .semantics {
                                    customActions = listOf(
                                        CustomAccessibilityAction("Move up") { player.moveInUpNext(item.uid, -1) },
                                        CustomAccessibilityAction("Move down") { player.moveInUpNext(item.uid, 1) },
                                    )
                                }
                                .pointerInput(item.uid) {
                                    val row = rowHeight.toPx()
                                    detectVerticalDragGestures(
                                        onDragStart = {
                                            dragging = item.uid
                                            offset = 0f
                                        },
                                        onDragEnd = { dragging = null },
                                        onDragCancel = { dragging = null },
                                    ) { event, amount ->
                                        event.consume()
                                        offset += amount
                                        while (abs(offset) > row / 2) {
                                            val direction = sign(offset)
                                            if (!player.moveInUpNext(item.uid, direction.toInt())) {
                                                offset = direction * row / 2
                                                break
                                            }
                                            offset -= direction * row
                                        }
                                    }
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(Icons.Rounded.DragHandle, "Reorder", Modifier.size(22.dp), tint = pal.secondaryText)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun QueueRow(
    track: Track,
    isCurrent: Boolean,
    modifier: Modifier = Modifier,
    buttons: @Composable () -> Unit = {},
) {
    val pal = LocalPalette.current
    Row(
        modifier.fillMaxWidth().height(rowHeight).padding(start = 20.dp, end = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Cover(track.artworkKey, Modifier.size(46.dp))
        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
            Text(
                track.title,
                style = if (isCurrent) pal.list.copy(fontWeight = FontWeight.Bold) else pal.list,
                color = if (isCurrent) pal.accent else pal.text,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            Text(track.artist, style = pal.caption, color = pal.secondaryText, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Text(formatTime(track.duration), Modifier.padding(end = 4.dp), style = pal.caption, color = pal.secondaryText)
        buttons()
    }
}

/** A wide button that stays lit while its mode is on. */
@Composable
private fun ModeKey(icon: ImageVector, text: String, isOn: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val pal = LocalPalette.current
    val color = if (isOn) onAccent(pal) else pal.text
    Row(
        modifier
            .height(44.dp)
            .clip(CircleShape)
            .background(if (isOn) pal.accent else pal.fill)
            .toggleable(isOn, role = Role.Switch) { onClick() },
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, Modifier.size(20.dp), tint = color)
        Text(text, style = pal.list.copy(fontSize = pal.sp(14), fontWeight = FontWeight.SemiBold), color = color, maxLines = 1)
    }
}
