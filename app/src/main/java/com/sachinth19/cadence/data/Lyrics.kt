package com.sachinth19.cadence.data

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/** [time] is in seconds; null when the lyrics aren't synchronised. */
data class LyricLine(val time: Double?, val text: String)

data class Lyrics(val lines: List<LyricLine>) {
    val isSynced: Boolean = lines.any { it.time != null }

    /** The line being sung at [seconds], or −1 before the first. */
    fun lineAt(seconds: Double): Int = if (isSynced) lines.indexOfLast { (it.time ?: 0.0) <= seconds } else -1
}

private val timeTag = Regex("""\[(\d{1,3}):(\d{1,2})(?:[.:](\d{1,3}))?\]""")
private val wordTag = Regex("""<\d{1,3}:\d{1,2}(?:[.:]\d{1,3})?>""")
private val infoTag = Regex("""^\s*\[([a-zA-Z#]+):(.*)\]\s*$""")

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
        val words = raw.substring(tags.last().range.last + 1).replace(wordTag, "").trim()
        for (tag in tags) {
            val (minutes, seconds, fraction) = tag.destructured
            val part = if (fraction.isEmpty()) 0.0 else "0.$fraction".toDouble()
            timed += LyricLine(minutes.toInt() * 60 + seconds.toInt() + part, words)
        }
    }
    if (timed.isNotEmpty()) {
        return Lyrics(timed.map { it.copy(time = maxOf(it.time!! - offset, 0.0)) }.sortedBy { it.time })
    }
    val lines = plain.dropWhile { it.text.isEmpty() }.dropLastWhile { it.text.isEmpty() }
    return if (lines.isEmpty()) null else Lyrics(lines)
}

/** Finds lyrics: a file the user chose, an .lrc beside the song, or the song's own tags. */
class LyricsStore(context: Context, private val scanner: MusicScanner) {
    private val dir = File(context.filesDir, "lyrics").apply { mkdirs() }

    suspend fun load(track: Track): Lyrics? = withContext(Dispatchers.IO) {
        sequenceOf(
            { File(dir, track.id).takeIf { it.exists() }?.readText() },
            { scanner.lyricsFile(track) },
            { scanner.embeddedLyrics(track) },
        ).firstNotNullOfOrNull { source -> source()?.let(::parseLyrics) }
    }

    /** Uses a lyrics file the user picked. False if it has no lyrics in it. */
    suspend fun choose(track: Track, uri: Uri): Boolean = withContext(Dispatchers.IO) {
        val text = scanner.text(uri) ?: return@withContext false
        if (parseLyrics(text) == null) return@withContext false
        runCatching { File(dir, track.id).writeText(text) }.isSuccess
    }
}
