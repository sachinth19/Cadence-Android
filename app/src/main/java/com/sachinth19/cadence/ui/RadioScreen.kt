package com.sachinth19.cadence.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Radio
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.sachinth19.cadence.data.RadioChoice
import com.sachinth19.cadence.data.Station
import java.io.IOException
import kotlinx.coroutines.delay

private sealed interface RadioResult {
    data object Loading : RadioResult
    data object Failed : RadioResult
    data class Found(val stations: List<Station>) : RadioResult
}

/** Live stations from all over India and the world. */
@Composable
fun RadioPage() {
    val app = LocalApp.current
    val radio = app.radio
    val pal = LocalPalette.current
    val player = LocalPlayer.current
    val list = rememberLazyListState()
    var text by rememberSaveable { mutableStateOf("") }
    var attempt by remember { mutableIntStateOf(0) }
    val result by produceState<RadioResult>(RadioResult.Loading, radio.choice, text.trim(), attempt) {
        value = RadioResult.Loading
        // Waits until the typing pauses.
        if (text.isNotBlank()) delay(450)
        value = try {
            RadioResult.Found(radio.find(radio.choice, text.trim()))
        } catch (e: IOException) {
            RadioResult.Failed
        }
    }

    Frame("Radio", list.scrolled()) {
        LazyColumn(Modifier.fillMaxSize().imePadding(), list, contentPadding = pagePadding()) {
            item(key = "title") { LargeTitle("Radio") }
            item(key = "field") { SearchField(text, "Find a station", Modifier.padding(horizontal = 20.dp)) { text = it } }
            if (text.isBlank()) {
                if (radio.favourites.isNotEmpty()) {
                    item(key = "favourites") {
                        ShelfTitle("Your Stations")
                        StationShelf(radio.favourites)
                    }
                }
                if (radio.recent.isNotEmpty()) {
                    item(key = "recent") {
                        ShelfTitle("Recent")
                        StationShelf(radio.recent)
                    }
                }
            }
            item(key = "choice") {
                ShelfTitle("Stations")
                Segmented(RadioChoice.entries, radio.choice, { it.title }, Modifier.padding(start = 20.dp, bottom = 10.dp)) { radio.changeChoice(it) }
            }
            when (val current = result) {
                RadioResult.Loading -> item(key = "loading") {
                    Text("Looking for stations…", Modifier.padding(20.dp), style = pal.list, color = pal.secondaryText)
                }
                RadioResult.Failed -> item(key = "failed") {
                    Message("No Connection", "Couldn't reach the station directory.") {
                        KeyButton("Try Again", { attempt++ }, icon = Icons.Rounded.Refresh)
                    }
                }
                is RadioResult.Found -> {
                    if (current.stations.isEmpty()) {
                        item(key = "nothing") {
                            Text("No stations found.", Modifier.padding(20.dp), style = pal.list, color = pal.secondaryText)
                        }
                    }
                    items(current.stations, key = { it.id }) { station ->
                        StationRow(station, player.current?.id == station.trackId) { app.play(station, current.stations) }
                    }
                }
            }
        }
    }
}

@Composable
private fun StationRow(station: Station, isCurrent: Boolean, onClick: () -> Unit) {
    val radio = LocalApp.current.radio
    val player = LocalPlayer.current
    val pal = LocalPalette.current
    Row(
        Modifier.fillMaxWidth().clickable(onClickLabel = "Listen", onClick = onClick).padding(start = 20.dp, end = 8.dp).height(66.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        StationPicture(station, Modifier.size(50.dp), 10.dp)
        Column(Modifier.weight(1f).padding(horizontal = 13.dp)) {
            Text(
                station.name, style = pal.list.copy(fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Medium),
                color = if (isCurrent) pal.accent else pal.text, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            Text(
                (if (isCurrent) player.liveLine else null) ?: station.details,
                style = pal.caption, color = pal.secondaryText, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
        val isFavourite = radio.isFavourite(station)
        IconKey(
            if (isFavourite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
            if (isFavourite) "Remove ${station.name} from Favourites" else "Add ${station.name} to Favourites",
            { radio.toggleFavourite(station) }, tint = if (isFavourite) pal.accent else pal.secondaryText, size = 21.dp,
        )
    }
}

/** Stations side by side. */
@Composable
fun StationShelf(stations: List<Station>) {
    val app = LocalApp.current
    val pal = LocalPalette.current
    LazyRow(contentPadding = PaddingValues(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        items(stations, key = { it.id }) { station ->
            Column(Modifier.width(112.dp).clickable(onClickLabel = "Listen") { app.play(station, stations) }) {
                StationPicture(station, Modifier.size(112.dp), 16.dp)
                Text(
                    station.name, Modifier.padding(top = 7.dp), style = pal.caption.copy(fontWeight = FontWeight.Medium),
                    color = pal.text, maxLines = 2, overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/** The station's own picture, or an aerial if it has none. */
@Composable
private fun StationPicture(station: Station, modifier: Modifier, corner: Dp) {
    val pal = LocalPalette.current
    val radio = LocalApp.current.radio
    val key by produceState<String?>(null, station.id) { value = radio.icon(station) }
    val picture = key
    if (picture != null) {
        // Many pictures are see-through and made for a white page.
        Box(modifier.clip(RoundedCornerShape(corner)).background(Color.White)) { Cover(picture, Modifier.fillMaxSize(), pixels = 300, corner = 0.dp) }
    } else {
        Box(modifier.clip(RoundedCornerShape(corner)).background(pal.card).background(pal.fill), contentAlignment = Alignment.Center) {
            Icon(Icons.Rounded.Radio, null, Modifier.fillMaxSize(0.44f), tint = pal.secondaryText)
        }
    }
}
