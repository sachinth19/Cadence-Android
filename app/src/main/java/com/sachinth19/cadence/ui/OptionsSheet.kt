package com.sachinth19.cadence.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.sachinth19.cadence.data.formatTime

private val speeds = listOf(0.5f, 0.75f, 1f, 1.25f, 1.5f, 2f)

/** Minutes; 0 is off and −1 the end of the song. */
private val sleepChoices = listOf(0, 15, 30, 45, 60, 90, -1)

/** Speed, balance, limiter, sleep timer, A-B repeat, bookmarks and appearance. */
@Composable
fun OptionsSheet(onDismiss: () -> Unit) = MenuSheet("Playback", onDismiss) {
    val player = LocalPlayer.current
    val library = LocalLibrary.current
    val ui = LocalUi.current
    val pal = LocalPalette.current
    val track = player.current

    Column(Modifier.padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(18.dp)) {
        Section("Speed") { Segmented(speeds, player.rate, ::speedLabel) { player.changeRate(it) } }

        Section("Balance") {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("L", style = pal.caption, color = pal.secondaryText)
                Fader((player.balance + 1) / 2, { player.changeBalance(it * 2 - 1) }, "Balance", Modifier.weight(1f), origin = 0.5f)
                Text("R", style = pal.caption, color = pal.secondaryText)
                KeyButton("Center", { player.changeBalance(0f) }, enabled = player.balance != 0f)
            }
        }

        SwitchRow("Limiter", "Stops loud peaks from distorting when the equalizer boosts.", player.limiterEnabled) { player.changeLimiter(it) }

        Section("Sleep Timer") {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                for (minutes in sleepChoices) {
                    when (minutes) {
                        0 -> Chip("Off", !player.sleepTimerActive) { player.setSleepTimer(null) }
                        -1 -> Chip("End of song", player.sleepAtEndOfTrack) { player.setSleepAtEnd() }
                        else -> Chip("$minutes min", false) { player.setSleepTimer(minutes) }
                    }
                }
            }
            if (player.sleepMinutesLeft > 0) {
                Text("${player.sleepMinutesLeft} min left", style = pal.caption, color = pal.accent)
            }
        }

        Section("A-B Repeat") {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                val start = player.loopStart
                val end = player.loopEnd
                KeyButton(
                    if (start == null) "Set A" else if (end == null) "Set B" else "Clear",
                    { player.cycleAbRepeat() }, enabled = track != null,
                )
                if (start != null) {
                    Text(
                        "A ${formatTime(start)}" + if (end != null) "  ·  B ${formatTime(end)}" else "",
                        style = pal.caption, color = pal.secondaryText,
                    )
                }
            }
        }

        Section("Bookmarks") {
            if (track == null) {
                Text("Play a song to add bookmarks.", style = pal.caption, color = pal.secondaryText)
            } else {
                KeyButton(
                    "Add at ${formatTime(player.currentTime)}",
                    { library.addBookmark(track.id, player.currentTime) }, icon = Icons.Filled.BookmarkAdd,
                )
                for (bookmark in library.bookmarksFor(track.id)) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            formatTime(bookmark.time),
                            Modifier.weight(1f).clickable { player.seek(bookmark.time) }.padding(vertical = 12.dp),
                            style = pal.list, color = pal.accent,
                        )
                        IconKey(Icons.Filled.Close, "Delete bookmark", { library.removeBookmark(bookmark.id) }, tint = pal.secondaryText, size = 18.dp)
                    }
                }
            }
        }

        Section("Theme") {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                for (theme in AppTheme.entries) Chip(theme.title, ui.theme == theme) { ui.changeTheme(theme) }
            }
        }

        Section("Accent Colour") {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                for (choice in AccentChoice.entries) AccentDot(choice, ui.accent == choice) { ui.changeAccent(choice) }
            }
        }

        SwitchRow("Visualizer", "Show the live spectrum at the top right.", ui.showVisualizer) { ui.changeShowVisualizer(it) }
        SwitchRow("Album Colour", "Tint the player with the cover's colour. Not used on the Retro Deck.", ui.artworkBackground) { ui.changeArtworkBackground(it) }
    }
}

@Composable
private fun Section(title: String, content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SectionLabel(title)
        content()
    }
}

@Composable
private fun SwitchRow(title: String, subtitle: String, on: Boolean, onChange: (Boolean) -> Unit) {
    val pal = LocalPalette.current
    Row(
        Modifier.fillMaxWidth().toggleable(on, role = Role.Switch, onValueChange = onChange),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = pal.list, color = pal.text)
            Text(subtitle, style = pal.caption, color = pal.secondaryText)
        }
        Switch(on, onCheckedChange = null)
    }
}

@Composable
private fun AccentDot(choice: AccentChoice, isSelected: Boolean, onClick: () -> Unit) {
    val pal = LocalPalette.current
    val fill = choice.color?.let { Brush.linearGradient(listOf(it, it)) }
        ?: Brush.sweepGradient(listOf(Retro.amber, Color(0xFFFF389E), Color(0xFF40EBFF), Retro.lcdGreen, Retro.amber))
    Spacer(
        Modifier
            .size(38.dp)
            .border(2.dp, if (isSelected) pal.text else Color.Transparent, CircleShape)
            .padding(5.dp)
            .background(fill, CircleShape)
            .clickable(role = Role.RadioButton, onClick = onClick)
            .semantics {
                contentDescription = choice.title
                selected = isSelected
            }
    )
}
