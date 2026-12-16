package com.sachinth19.cadence.data

import org.json.JSONObject

enum class SmartOrder(val title: String) {
    Newest("Newest"),
    MostPlayed("Most played"),
    LeastPlayed("Least played"),
    Artist("Artist"),
    Random("Random"),
}

/** A playlist that fills itself. Rules that are 0, false or empty don't apply. */
data class SmartPlaylist(
    val id: String,
    val name: String,
    val addedWithinDays: Int = 0,
    val notPlayedForDays: Int = 0,
    val minimumPlays: Int = 0,
    val favouritesOnly: Boolean = false,
    val artist: String = "",
    val order: SmartOrder = SmartOrder.Newest,
    val limit: Int = 0,
) {
    fun select(tracks: List<Track>, now: Long): List<Track> {
        val matching = tracks.filter { track ->
            (addedWithinDays == 0 || track.dateAdded >= now - addedWithinDays * DAY) &&
                (notPlayedForDays == 0 || track.lastPlayed < now - notPlayedForDays * DAY) &&
                track.playCount >= minimumPlays &&
                (!favouritesOnly || track.favourite) &&
                (artist.isBlank() || track.artist.contains(artist.trim(), ignoreCase = true))
        }
        val sorted = when (order) {
            SmartOrder.Newest -> matching.sortedByDescending { it.dateAdded }
            SmartOrder.MostPlayed -> matching.sortedByDescending { it.playCount }
            SmartOrder.LeastPlayed -> matching.sortedWith(compareBy({ it.playCount }, { it.lastPlayed }))
            SmartOrder.Artist -> matching.sortedWith(SortField.Artist.comparator)
            // The same order all day, so the list doesn't jump around while it's open.
            SmartOrder.Random -> matching.sortedBy { (it.id + now / DAY).hashCode() * 31 }
        }
        return if (limit > 0) sorted.take(limit) else sorted
    }

    fun toJson(): JSONObject = JSONObject()
        .put("id", id).put("name", name)
        .put("addedWithinDays", addedWithinDays).put("notPlayedForDays", notPlayedForDays)
        .put("minimumPlays", minimumPlays).put("favouritesOnly", favouritesOnly)
        .put("artist", artist).put("order", order.name).put("limit", limit)

    companion object {
        private const val DAY = 86_400_000L

        fun fromJson(o: JSONObject) = SmartPlaylist(
            id = o.getString("id"),
            name = o.getString("name"),
            addedWithinDays = o.optInt("addedWithinDays"),
            notPlayedForDays = o.optInt("notPlayedForDays"),
            minimumPlays = o.optInt("minimumPlays"),
            favouritesOnly = o.optBoolean("favouritesOnly"),
            artist = o.optString("artist"),
            order = SmartOrder.entries.firstOrNull { it.name == o.optString("order") } ?: SmartOrder.Newest,
            limit = o.optInt("limit"),
        )

        /** What a new library starts with. */
        fun defaults() = listOf(
            SmartPlaylist(newId(), "Added This Month", addedWithinDays = 30),
            SmartPlaylist(newId(), "Not Played Lately", notPlayedForDays = 90, order = SmartOrder.LeastPlayed),
        )
    }
}
