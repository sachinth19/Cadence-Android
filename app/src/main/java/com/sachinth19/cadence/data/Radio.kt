package com.sachinth19.cadence.data

import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Collections

private const val LIVE = "radio:"

/** A live station, which has no length and can't be rewound. */
val Track.isLive: Boolean get() = path.startsWith(LIVE)

/** A live station that arrives in small files listed in a playlist. */
val Track.isHls: Boolean get() = path.startsWith("${LIVE}hls/")

/** An internet radio station. */
data class Station(
    val id: String,
    val name: String,
    val url: String,
    val language: String,
    val country: String,
    val codec: String,
    /** kbit/s, or 0 if unknown. */
    val bitrate: Int,
    val hls: Boolean,
    val icon: String,
) {
    val trackId: String get() = LIVE + id

    /** e.g. "Malayalam · AAC 64 kbps". */
    val details: String
        get() {
            val sound = listOfNotNull(codec.ifEmpty { null }, if (bitrate > 0) "$bitrate kbps" else null).joinToString(" ")
            return listOf(language.ifEmpty { country }, sound).filter { it.isNotEmpty() }.joinToString(" · ")
        }

    /** The station as an entry for the queue. */
    fun track(artworkKey: String?) = Track(
        id = trackId, uri = url, path = LIVE + (if (hls) "hls/" else "") + "$id.$codec",
        title = name, artist = details.ifEmpty { "Live radio" }, album = "Live Radio",
        trackNumber = 0, duration = 0.0, artworkKey = artworkKey,
    )

    fun toJson(): JSONObject = JSONObject()
        .put("id", id).put("name", name).put("url", url).put("language", language).put("country", country)
        .put("codec", codec).put("bitrate", bitrate).put("hls", hls).put("icon", icon)

    companion object {
        fun fromJson(o: JSONObject) = Station(
            o.getString("id"), o.getString("name"), o.getString("url"), o.optString("language"), o.optString("country"),
            o.optString("codec"), o.optInt("bitrate"), o.optBoolean("hls"), o.optString("icon"),
        )
    }
}

/** What the radio page can be narrowed down to. */
enum class RadioChoice(val title: String, val field: String, val value: String) {
    India("All India", "countrycode", "IN"),
    Malayalam("Malayalam", "language", "malayalam"),
    Hindi("Hindi", "language", "hindi"),
    Tamil("Tamil", "language", "tamil"),
    Telugu("Telugu", "language", "telugu"),
    Kannada("Kannada", "language", "kannada"),
    Bengali("Bengali", "language", "bengali"),
    Marathi("Marathi", "language", "marathi"),
    Punjabi("Punjabi", "language", "punjabi"),
    Gujarati("Gujarati", "language", "gujarati"),
    Odia("Odia", "language", "odia"),
    Assamese("Assamese", "language", "assamese"),
    Urdu("Urdu", "language", "urdu"),
    World("World", "", ""),
}

/** Cleans up what the directory returns: no empty or repeated entries, tidy names. */
fun tidyStations(stations: List<Station>): List<Station> = stations
    .map { it.copy(name = it.name.trim().replace(Regex("""\s+"""), " ")) }
    .filter { it.name.isNotEmpty() && it.url.startsWith("http") }
    .distinctBy { it.url.substringAfter("://").trimEnd('/', ';') }
    .distinctBy { it.name.lowercase() to it.bitrate }

/** Radio Browser, a free directory of stations kept by volunteers. Call off the main thread. */
object RadioBrowser {
    private val servers = listOf("de1", "nl1", "at1", "all")

    /** The server that answered last. */
    @Volatile private var preferred = 0

    /** The most popular stations first. Throws [IOException] without a connection. */
    fun stations(choice: RadioChoice, text: String): List<Station> {
        val place = if (choice.field.isEmpty()) emptyList() else listOf(choice.field to choice.value)
        val name = if (text.isEmpty()) emptyList() else listOf("name" to text)
        val found = search(place + name)
        // Many stations only carry their language in the name.
        val more = if (choice.field == "language" && text.isEmpty()) search(listOf("name" to choice.value)) else emptyList()
        return tidyStations(found + more)
    }

    /** Tells the directory that a station was played, which it uses to rank them. */
    fun played(station: Station) {
        runCatching { get("json/url/${station.id}") }
    }

    private fun search(query: List<Pair<String, String>>): List<Station> {
        val fields = query + listOf("hidebroken" to "true", "order" to "clickcount", "reverse" to "true", "limit" to "150")
        val text = get("json/stations/search?" + fields.joinToString("&") { (key, value) -> "$key=${URLEncoder.encode(value, "UTF-8")}" })
        try {
            val array = JSONArray(text)
            return List(array.length()) { i ->
                val o = array.getJSONObject(i)
                Station(
                    id = o.getString("stationuuid"),
                    name = o.optString("name"),
                    url = o.optString("url_resolved").ifEmpty { o.optString("url") },
                    language = o.optString("language").split(",").first().trim().replaceFirstChar { it.uppercase() },
                    country = o.optString("country"),
                    codec = o.optString("codec").uppercase().takeUnless { it == "UNKNOWN" }.orEmpty(),
                    bitrate = o.optInt("bitrate"),
                    hls = o.optInt("hls") == 1,
                    icon = o.optString("favicon").takeIf { it.startsWith("http") }.orEmpty(),
                )
            }
        } catch (e: JSONException) {
            throw IOException(e)
        }
    }

    private fun get(path: String): String {
        var failure = IOException("No server")
        for (i in servers.indices) {
            val server = (preferred + i) % servers.size
            try {
                val text = download("https://${servers[server]}.api.radio-browser.info/$path", 8_000_000).decodeToString()
                preferred = server
                return text
            } catch (e: IOException) {
                failure = e
            }
        }
        throw failure
    }

    /** Reads a file of at most [limit] bytes. */
    fun download(address: String, limit: Int): ByteArray {
        val connection = URL(address).openConnection() as HttpURLConnection
        try {
            connection.connectTimeout = 8_000
            connection.readTimeout = 15_000
            connection.setRequestProperty("User-Agent", AGENT)
            if (connection.responseCode != 200) throw IOException("HTTP ${connection.responseCode}")
            connection.inputStream.use { stream ->
                val result = ByteArrayOutputStream()
                val buffer = ByteArray(16 * 1024)
                while (true) {
                    val n = stream.read(buffer)
                    if (n < 0) break
                    result.write(buffer, 0, n)
                    if (result.size() > limit) throw IOException("Too large")
                }
                return result.toByteArray()
            }
        } finally {
            connection.disconnect()
        }
    }

    const val AGENT = "Cadence-Android (https://github.com/sachinth19/Cadence-Android)"
}

/** Favourite and recent stations, and the pictures of stations. */
class RadioStore(private val prefs: SharedPreferences, private val artwork: Artwork) {
    var favourites by mutableStateOf(read("radio.favourites"))
        private set
    var recent by mutableStateOf(read("radio.recent"))
        private set
    var choice by mutableStateOf(savedChoice())
        private set

    private val known = HashMap<String, Station>()
    private val results = HashMap<String, List<Station>>()
    private val triedIcons = Collections.synchronizedSet(HashSet<String>())
    private val downloads = Semaphore(4)

    private fun read(key: String): List<Station> = runCatching {
        val array = JSONArray(prefs.getString(key, "[]"))
        List(array.length()) { Station.fromJson(array.getJSONObject(it)) }
    }.getOrDefault(emptyList())

    private fun write(key: String, stations: List<Station>) {
        val array = JSONArray()
        for (station in stations) array.put(station.toJson())
        prefs.edit().putString(key, array.toString()).apply()
    }

    private fun savedChoice() = RadioChoice.entries.firstOrNull { it.name == prefs.getString("radio.choice", null) } ?: RadioChoice.India

    /** Reads everything again after a backup was restored. */
    fun reload() {
        favourites = read("radio.favourites")
        recent = read("radio.recent")
        choice = savedChoice()
    }

    fun changeChoice(value: RadioChoice) {
        choice = value
        prefs.edit().putString("radio.choice", value.name).apply()
    }

    /** Stations for the page. A list is only fetched once while the app is open. */
    suspend fun find(choice: RadioChoice, text: String): List<Station> {
        val key = "${choice.name} ${text.lowercase()}"
        return results[key] ?: withContext(Dispatchers.IO) { RadioBrowser.stations(choice, text) }
            .also { if (it.isNotEmpty()) results[key] = it }
    }

    fun isFavourite(station: Station) = favourites.any { it.id == station.id }

    fun toggleFavourite(station: Station) {
        favourites = if (isFavourite(station)) favourites.filter { it.id != station.id } else favourites + station
        write("radio.favourites", favourites)
    }

    /** The station behind an entry of the queue. */
    fun station(track: Track): Station? = known[track.id] ?: (favourites + recent).firstOrNull { it.trackId == track.id }

    fun tracks(stations: List<Station>): List<Track> = stations.map { station ->
        known[station.trackId] = station
        station.track(artwork.stored(iconId(station)))
    }

    /** Stations that can be in the queue from last time. */
    fun remembered(): List<Track> = tracks((recent + favourites).distinctBy { it.id })

    fun started(station: Station) {
        recent = (listOf(station) + recent.filter { it.id != station.id }).take(20)
        write("radio.recent", recent)
    }

    private fun iconId(station: Station) = "station|${station.id}"

    /** The key of the station's picture, fetched the first time. Null if it has none that Android can show. */
    suspend fun icon(station: Station): String? = withContext(Dispatchers.IO) {
        val stored = artwork.stored(iconId(station))
        if (stored != null) return@withContext stored
        if (station.icon.isEmpty() || !triedIcons.add(station.id)) return@withContext null
        downloads.withPermit {
            runCatching { RadioBrowser.download(station.icon, 2_000_000) }.getOrNull()
                ?.let { artwork.storePicture(it, iconId(station)) }
        }
    }
}
