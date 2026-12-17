package com.sachinth19.cadence.data

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/** A word of a line, from [start] up to [end] in its text, sung at [time] seconds. */
data class LyricWord(val time: Double, val start: Int, val end: Int)

/** [time] is in seconds; null when the lyrics aren't synchronised. */
data class LyricLine(val time: Double?, val text: String, val words: List<LyricWord> = emptyList())

data class Lyrics(val lines: List<LyricLine>) {
    val isSynced: Boolean = lines.any { it.time != null }

    /** The line being sung at [seconds], or −1 before the first. */
    fun lineAt(seconds: Double): Int = if (isSynced) lines.indexOfLast { (it.time ?: 0.0) <= seconds } else -1

    /** The same lyrics, [by] seconds later. */
    fun shifted(by: Double): Lyrics = if (by == 0.0) this else Lyrics(
        lines.map { line ->
            line.copy(
                time = line.time?.let { maxOf(it + by, 0.0) },
                words = line.words.map { it.copy(time = it.time + by) },
            )
        }
    )
}

private val timeTag = Regex("""\[(\d{1,3}):(\d{1,2})(?:[.:](\d{1,3}))?\]""")
private val wordTag = Regex("""<(\d{1,3}):(\d{1,2})(?:[.:](\d{1,3}))?>""")
private val infoTag = Regex("""^\s*\[([a-zA-Z#]+):(.*)\]\s*$""")

private fun seconds(tag: MatchResult): Double {
    val (minutes, seconds, fraction) = tag.destructured
    return minutes.toInt() * 60 + seconds.toInt() + if (fraction.isEmpty()) 0.0 else "0.$fraction".toDouble()
}

/** The text after a line's time, and its words when they have times of their own. */
private fun parseWords(text: String): Pair<String, List<LyricWord>> {
    val tags = wordTag.findAll(text).toList()
    if (tags.isEmpty()) return text.trim() to emptyList()
    val line = StringBuilder(text.substring(0, tags.first().range.first).trimStart())
    val words = mutableListOf<LyricWord>()
    tags.forEachIndexed { i, tag ->
        val end = tags.getOrNull(i + 1)?.range?.first ?: text.length
        val part = text.substring(tag.range.last + 1, end)
        if (part.startsWith(" ") && line.isNotEmpty() && !line.endsWith(" ")) line.append(' ')
        val word = part.trim()
        if (word.isEmpty()) return@forEachIndexed
        words += LyricWord(seconds(tag), line.length, line.length + word.length)
        line.append(word)
        if (part.endsWith(" ")) line.append(' ')
    }
    return line.toString().trimEnd() to words
}

/** Reads .lrc text, or plain lyrics without times. Null if there is nothing to show. */
fun parseLyrics(text: String): Lyrics? {
    val timed = mutableListOf<LyricLine>()
    val plain = mutableListOf<LyricLine>()
    var offset = 0.0
    for (raw in text.lines()) {
        val tags = timeTag.findAll(raw).toList()
        if (tags.isEmpty()) {
            val info = infoTag.find(raw)
            if (info == null) {
                plain += LyricLine(null, raw.trim())
            } else if (info.groupValues[1].equals("offset", ignoreCase = true)) {
                offset = (info.groupValues[2].trim().toDoubleOrNull() ?: 0.0) / 1000
            }
            continue
        }
        val (line, words) = parseWords(raw.substring(tags.last().range.last + 1))
        // Word times only fit a line that is sung once.
        for (tag in tags) timed += LyricLine(seconds(tag), line, if (tags.size == 1) words else emptyList())
    }
    if (timed.isNotEmpty()) {
        return Lyrics(timed.sortedBy { it.time }).shifted(-offset)
    }
    val lines = plain.dropWhile { it.text.isEmpty() }.dropLastWhile { it.text.isEmpty() }
    return if (lines.isEmpty()) null else Lyrics(lines)
}

enum class LyricsSource { Chosen, File, Tags, Online }

/** Lyrics as found. [delay] is the user's own correction, in seconds. */
data class LoadedLyrics(val lyrics: Lyrics, val source: LyricsSource, val delay: Double) {
    val shown: Lyrics = lyrics.shifted(delay)
}

/** Finds lyrics: a file the user chose, an .lrc beside the song, the song's own tags, or LRCLIB. */
class LyricsStore(context: Context, private val scanner: MusicScanner) {
    private val dir = File(context.filesDir, "lyrics").apply { mkdirs() }
    private val online = File(dir, "online").apply { mkdirs() }
    private val delays = File(dir, "delays").apply { mkdirs() }

    private val Track.chosen get() = File(dir, id)
    private val Track.found get() = File(online, id)

    suspend fun load(track: Track): LoadedLyrics? = withContext(Dispatchers.IO) {
        val delay = runCatching { File(delays, track.id).readText().toDouble() }.getOrDefault(0.0)
        fun read(source: LyricsSource): String? = when (source) {
            LyricsSource.Chosen -> track.chosen.takeIf { it.exists() }?.readText()
            LyricsSource.File -> scanner.lyricsFile(track)
            LyricsSource.Tags -> scanner.embeddedLyrics(track)
            LyricsSource.Online -> track.found.takeIf { it.exists() }?.readText()
        }
        LyricsSource.entries.firstNotNullOfOrNull { source ->
            read(source)?.let(::parseLyrics)?.let { LoadedLyrics(it, source, delay) }
        }
    }

    /** True if LRCLIB was asked lately and had nothing, or its lyrics were removed. */
    fun searchedLately(track: Track): Boolean {
        val age = System.currentTimeMillis() - track.found.lastModified()
        return track.found.exists() && track.found.length() == 0L && age < MISS_DAYS * 86_400_000L
    }

    /** Looks on LRCLIB and keeps what it finds. Throws when there is no connection. */
    suspend fun search(track: Track): Boolean = withContext(Dispatchers.IO) {
        val text = LyricsSearch.find(track)?.takeIf { parseLyrics(it) != null }
        runCatching { track.found.writeText(text.orEmpty()) }
        text != null
    }

    /** Uses a lyrics file the user picked. False if it has no lyrics in it. */
    suspend fun choose(track: Track, uri: Uri): Boolean = withContext(Dispatchers.IO) {
        val text = scanner.text(uri) ?: return@withContext false
        if (parseLyrics(text) == null) return@withContext false
        runCatching { track.chosen.writeText(text) }.isSuccess
    }

    /** Forgets lyrics that were chosen or found online. Files beside the song aren't touched. */
    suspend fun remove(track: Track) = withContext(Dispatchers.IO) {
        track.chosen.delete()
        File(delays, track.id).delete()
        runCatching { track.found.writeText("") }
        Unit
    }

    suspend fun setDelay(track: Track, seconds: Double) = withContext(Dispatchers.IO) {
        runCatching { File(delays, track.id).writeText(seconds.toString()) }
        Unit
    }

    private companion object {
        const val MISS_DAYS = 14
    }
}
