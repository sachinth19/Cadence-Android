package com.sachinth19.cadence.data

import android.content.Context
import java.io.File
import java.util.Calendar

/** One listen. [time] is when it was counted. */
data class Play(val trackId: String, val time: Long)

class YearInMusic(
    val year: Int,
    val plays: Int,
    val minutes: Int,
    val songs: List<Pair<Track, Int>>,
    val artists: List<Pair<String, Int>>,
    val albums: List<Pair<String, Int>>,
    /** Plays in each month, January first. */
    val months: List<Int>,
) {
    companion object {
        fun of(year: Int, history: List<Play>, tracks: List<Track>): YearInMusic {
            val byId = tracks.associateBy { it.id }
            val calendar = Calendar.getInstance()
            val months = IntArray(12)
            val listened = mutableListOf<Track>()
            for (play in history) {
                calendar.timeInMillis = play.time
                if (calendar.get(Calendar.YEAR) != year) continue
                months[calendar.get(Calendar.MONTH)]++
                byId[play.trackId]?.let(listened::add)
            }
            return YearInMusic(
                year = year,
                plays = listened.size,
                minutes = (listened.sumOf { it.duration } / 60).toInt(),
                songs = top(listened) { listOf(it.id) }.map { (id, count) -> byId.getValue(id) to count },
                artists = top(listened) { splitArtists(it.artist) },
                albums = top(listened) { listOf(it.album) },
                months = months.toList(),
            )
        }

        private fun top(tracks: List<Track>, keys: (Track) -> List<String>): List<Pair<String, Int>> =
            tracks.flatMap(keys).groupingBy { it }.eachCount().toList().sortedByDescending { it.second }.take(5)
    }
}

/** Every counted play, one line each, appended as they happen. Call off the main thread. */
class History(context: Context) {
    private val file = File(context.filesDir, "history.txt")

    val exists: Boolean get() = file.exists()

    @Synchronized
    fun read(): List<Play> = runCatching {
        file.readLines().mapNotNull { line ->
            val time = line.substringBefore(' ').toLongOrNull() ?: return@mapNotNull null
            Play(line.substringAfter(' '), time)
        }
    }.getOrDefault(emptyList())

    @Synchronized
    fun add(plays: List<Play>) {
        runCatching { file.appendText(plays.joinToString("") { "${it.time} ${it.trackId}\n" }) }
    }

    @Synchronized
    fun replace(plays: List<Play>) {
        runCatching { file.writeText(plays.joinToString("") { "${it.time} ${it.trackId}\n" }) }
    }
}
