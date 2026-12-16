package com.sachinth19.cadence.data

import java.util.Locale
import java.util.UUID

fun newId(): String = UUID.randomUUID().toString()

data class Track(
    val id: String,
    val uri: String,
    /** Folder path plus file name, e.g. `primary:Music/Jazz/So What.flac`. Identifies the file. */
    val path: String,
    val title: String,
    val artist: String,
    val album: String,
    val trackNumber: Int,
    /** Seconds. */
    val duration: Double,
    val artworkKey: String?,
    val playCount: Int = 0,
    val lastPlayed: Long = 0,
    val dateAdded: Long = 0,
    val favourite: Boolean = false,
) {
    val format: String get() = path.substringAfterLast('/').substringAfterLast('.', "").uppercase(Locale.ROOT)

    val isLossless: Boolean get() = format in LOSSLESS

    private companion object {
        val LOSSLESS = setOf("FLAC", "WAV", "AIFF", "AIF", "AIFC", "ALAC")
    }
}

/** A saved position in a song. */
data class Bookmark(val id: String, val trackId: String, val time: Double)

data class Playlist(val id: String, val name: String, val trackIds: List<String> = emptyList())

/** A folder the user imported. Its songs are every library track stored inside it. */
data class MusicFolder(val id: String, val uri: String, val path: String, val name: String) {
    fun contains(track: Track) = track.path.startsWith("$path/")

    /** The path as people know it, without the storage volume. */
    val displayPath: String get() = path.substringAfter(':')
}

data class Album(val name: String, val artist: String, val tracks: List<Track>) {
    val artworkKey: String? get() = tracks.firstNotNullOfOrNull { it.artworkKey }
    val duration: Double get() = tracks.sumOf { it.duration }
}

/** Everything by one artist, including songs shared with others. */
data class Artist(val name: String, val tracks: List<Track>) {
    val artworkKey: String? get() = tracks.firstNotNullOfOrNull { it.artworkKey }
}

private val artistSeparator = Regex("""\s*(?:/|;|\||,\s|\s&\s|\sx\s|\(?\b(?:feat|ft|featuring)\b\.?)\s*""", RegexOption.IGNORE_CASE)

/** Splits credits such as "Sushin Shyam/Dabzee/Vedan" or "A feat. B" into single artists. */
fun splitArtists(text: String): List<String> {
    // Names that contain a separator themselves.
    if (text.equals("AC/DC", ignoreCase = true)) return listOf(text)
    return text.split(artistSeparator)
        .map { it.trim().removeSuffix(")").trim() }
        .filter { it.isNotEmpty() }
        .distinctBy { it.lowercase() }
        .ifEmpty { listOf(text) }
}

fun groupArtists(tracks: List<Track>): List<Artist> {
    val names = LinkedHashMap<String, String>()
    val songs = HashMap<String, MutableList<Track>>()
    for (track in tracks) {
        for (name in splitArtists(track.artist)) {
            val key = name.lowercase()
            names.putIfAbsent(key, name)
            songs.getOrPut(key) { mutableListOf() }.add(track)
        }
    }
    return names.map { (key, name) -> Artist(name, songs.getValue(key)) }
        .sortedWith { a, b -> naturalCompare(a.name, b.name) }
}

enum class RepeatMode {
    Off, All, One;

    val next: RepeatMode get() = entries[(ordinal + 1) % entries.size]
}

fun formatTime(seconds: Double): String {
    if (!seconds.isFinite() || seconds < 0) return "0:00"
    val total = seconds.toInt()
    val h = total / 3600
    val m = total % 3600 / 60
    val s = total % 60
    return if (h > 0) String.format(Locale.US, "%d:%02d:%02d", h, m, s)
    else String.format(Locale.US, "%d:%02d", m, s)
}

fun List<Track>.matching(query: String): List<Track> {
    val q = query.trim()
    if (q.isEmpty()) return this
    return filter {
        it.title.contains(q, ignoreCase = true) ||
            it.artist.contains(q, ignoreCase = true) ||
            it.album.contains(q, ignoreCase = true)
    }
}

enum class SortField(val title: String) {
    Title("Title"),
    Artist("Artist"),
    Album("Album"),
    Time("Time"),
    Plays("Plays"),
    Format("Format"),
    Added("Date Added");

    val comparator: Comparator<Track>
        get() = when (this) {
            Title -> text { it.title }
            Artist -> text<Track> { it.artist }.then(text<Track> { it.album }).thenBy { it.trackNumber }.then(text<Track> { it.title })
            Album -> text<Track> { it.album }.thenBy { it.trackNumber }.then(text<Track> { it.title })
            Time -> compareBy { it.duration }
            Plays -> compareBy<Track> { it.playCount }.then(text<Track> { it.title })
            Format -> compareBy<Track> { it.format }.then(text<Track> { it.title })
            Added -> compareBy<Track> { it.dateAdded }.then(text<Track> { it.title })
        }
}

private fun <T> text(value: (T) -> String): Comparator<T> =
    Comparator { a, b -> naturalCompare(value(a), value(b)) }

/** Case-insensitive comparison that orders "Track 2" before "Track 10". */
fun naturalCompare(a: String, b: String): Int {
    var i = 0
    var j = 0
    while (i < a.length && j < b.length) {
        if (a[i].isAsciiDigit() && b[j].isAsciiDigit()) {
            val startA = i
            val startB = j
            while (i < a.length && a[i].isAsciiDigit()) i++
            while (j < b.length && b[j].isAsciiDigit()) j++
            val numberA = a.substring(startA, i).trimStart('0')
            val numberB = b.substring(startB, j).trimStart('0')
            if (numberA.length != numberB.length) return numberA.length - numberB.length
            val order = numberA.compareTo(numberB)
            if (order != 0) return order
        } else {
            val order = a[i].lowercaseChar().compareTo(b[j].lowercaseChar())
            if (order != 0) return order
            i++
            j++
        }
    }
    return (a.length - i) - (b.length - j)
}

private fun Char.isAsciiDigit() = this in '0'..'9'

/** Songs that share a title and artist and are within 2 seconds of each other in length. */
fun findDuplicates(tracks: List<Track>): List<Track> {
    fun norm(s: String) = s.lowercase().split(Regex("\\s+")).filter { it.isNotEmpty() }.joinToString(" ")
    val result = mutableListOf<Track>()
    for (group in tracks.groupBy { norm(it.title) to norm(it.artist) }.values) {
        if (group.size < 2) continue
        var cluster = mutableListOf<Track>()
        for (track in group.sortedBy { it.duration }) {
            if (cluster.isNotEmpty() && track.duration - cluster.last().duration > 2) {
                if (cluster.size > 1) result += cluster
                cluster = mutableListOf()
            }
            cluster.add(track)
        }
        if (cluster.size > 1) result += cluster
    }
    return result.sortedWith(compareBy({ it.title.lowercase() }, { it.artist.lowercase() }, { it.path }))
}
