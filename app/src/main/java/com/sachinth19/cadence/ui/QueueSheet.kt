package com.sachinth19.cadence.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DragHandle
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.sachinth19.cadence.data.Track
import com.sachinth19.cadence.data.formatTime
import kotlin.math.abs
import kotlin.math.sign

private val rowHeight = 60.dp

/** Now Playing and Up Next. Drag the handles to reorder. */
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
        containerColor = pal.sidebar,
        contentColor = pal.text,
    ) {
        Column(Modifier.fillMaxHeight(0.85f).navigationBarsPadding()) {
            SectionLabel("Now Playing", Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
            val current = player.current
            if (current != null) {
                QueueRow(current, isCurrent = true)
            } else {
                Text("Nothing playing", Modifier.padding(16.dp), style = pal.list, color = pal.secondaryText)
            }
            Row(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                SectionLabel("Up Next", Modifier.weight(1f))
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
                            .background(if (isDragged) pal.background else Color.Transparent)
                            .clickable { player.jumpTo(item.uid) },
                    ) {
                        IconKey(Icons.Filled.Close, "Remove from Up Next", { player.removeFromUpNext(item.uid) }, tint = pal.secondaryText, size = 18.dp)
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
                            Icon(Icons.Filled.DragHandle, "Reorder", Modifier.size(22.dp), tint = pal.secondaryText)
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
        modifier.fillMaxWidth().height(rowHeight).padding(start = 16.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Cover(track.artworkKey, Modifier.size(40.dp), corner = 3.dp)
        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
            Text(
                track.title,
                style = if (isCurrent) pal.list.copy(fontWeight = FontWeight.Bold) else pal.list,
                color = if (isCurrent) pal.accent else pal.text,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            Text(track.artist, style = pal.caption, color = pal.secondaryText, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Text(formatTime(track.duration), Modifier.padding(end = 4.dp), style = pal.caption, color = pal.numbers)
        buttons()
    }
}
