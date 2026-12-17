package com.sachinth19.cadence.data

import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import kotlin.math.abs

/** One result from LRCLIB. */
data class FoundLyrics(val title: String, val artist: String, val duration: Double, val synced: String, val plain: String)

private val bracketed = Regex("""\s*[(\[{][^)\]}]*[)\]}]""")
private val leadingNumber = Regex("""^\d{1,3}\s*[.\-)]\s+""")
private val webAddress = Regex("""(?:www\.)?\w[\w-]*\.(?:com|net|in|org|info|co|me|fm|se)\b""", RegexOption.IGNORE_CASE)

/** A title without what downloads often add to it: "(From …)", "[320kbps]", website names, the artist. */
fun cleanTitle(title: String, artists: List<String>): String {
    val text = title.replace('_', ' ').replace(bracketed, " ").replace(leadingNumber, "")
    val parts = text.split(" - ", " | ", " – ")
        .map { it.replace(webAddress, " ").replace(Regex("""\s+"""), " ").trim(' ', '-', '|') }
        .filter { part -> part.isNotEmpty() && artists.none { it.equals(part, ignoreCase = true) } }
    return parts.firstOrNull() ?: title.trim()
}

/** Letters and digits only, so spelling differences in punctuation don't matter. */
private fun normal(text: String) = text.lowercase().filter { it.isLetterOrDigit() }

/**
 * The lyrics that belong to a song, as the text of a lyrics file. Times are only trusted when the
 * length matches closely; otherwise the words are used without them.
 */
fun pickLyrics(results: List<FoundLyrics>, title: String, artists: List<String>, duration: Double): String? {
    val wantedTitle = normal(title)
    val wantedArtists = artists.map(::normal).filter { it.isNotEmpty() }
    val matches = results.filter { result ->
        val found = normal(result.title)
        val foundArtist = normal(result.artist)
        val sameArtist = wantedArtists.any { it in foundArtist || (foundArtist.length > 2 && foundArtist in it) }
        val sameTitle = found == wantedTitle
        val similarTitle = wantedTitle.length > 3 && found.length > 3 && (found in wantedTitle || wantedTitle in found)
        // Two different songs can share a title, so without the artist the length has to agree too.
        (sameArtist && (sameTitle || similarTitle)) || (sameTitle && abs(result.duration - duration) <= 2)
    }.sortedBy { abs(it.duration - duration) }
    matches.firstOrNull { it.synced.isNotBlank() && abs(it.duration - duration) <= 3 }?.let { return it.synced }
    return matches.firstOrNull { it.plain.isNotBlank() && abs(it.duration - duration) <= 20 }?.plain
}

/** Looks songs up on LRCLIB, a free lyrics database. Only the title and artist are sent. */
object LyricsSearch {
    private const val ADDRESS = "https://lrclib.net/api/search"

    /** Null if the song isn't there. Throws [IOException] when it can't be reached. Call off the main thread. */
    fun find(track: Track): String? {
        val artists = splitArtists(track.artist).filter { it != "Unknown Artist" }
        val title = cleanTitle(track.title, artists)
        val first = artists.firstOrNull()
        if (first != null) {
            pickLyrics(request("track_name" to title, "artist_name" to first), title, artists, track.duration)?.let { return it }
        }
        return pickLyrics(request("track_name" to title), title, artists, track.duration)
    }

    private fun request(vararg query: Pair<String, String>): List<FoundLyrics> {
        val fields = query.joinToString("&") { (key, value) -> "$key=${URLEncoder.encode(value, "UTF-8")}" }
        val connection = URL("$ADDRESS?$fields").openConnection() as HttpURLConnection
        try {
            connection.connectTimeout = 15_000
            connection.readTimeout = 20_000
            connection.setRequestProperty("User-Agent", "Cadence-Android (https://github.com/sachinth19/Cadence-Android)")
            val code = connection.responseCode
            if (code == 404) return emptyList()
            if (code != 200) throw IOException("HTTP $code")
            val array = JSONArray(connection.inputStream.use { it.readBytes() }.decodeToString())
            return List(array.length()) { i ->
                val o = array.getJSONObject(i)
                FoundLyrics(text(o, "trackName"), text(o, "artistName"), o.optDouble("duration", 0.0), text(o, "syncedLyrics"), text(o, "plainLyrics"))
            }
        } catch (e: JSONException) {
            throw IOException(e)
        } finally {
            connection.disconnect()
        }
    }

    private fun text(o: JSONObject, key: String) = if (o.isNull(key)) "" else o.getString(key)
}
