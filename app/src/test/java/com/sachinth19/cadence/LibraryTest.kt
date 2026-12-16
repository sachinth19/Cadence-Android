package com.sachinth19.cadence

import com.sachinth19.cadence.audio.EqPreset
import com.sachinth19.cadence.audio.Equalizer
import com.sachinth19.cadence.data.MusicFolder
import com.sachinth19.cadence.data.SortField
import com.sachinth19.cadence.data.Track
import com.sachinth19.cadence.data.findDuplicates
import com.sachinth19.cadence.data.formatTime
import com.sachinth19.cadence.data.matching
import com.sachinth19.cadence.data.naturalCompare
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LibraryTest {
    private fun track(id: String, title: String, artist: String = "A", duration: Double = 100.0, number: Int = 0) = Track(
        id = id, uri = "content://$id", path = "primary:Music/$id.flac", title = title, artist = artist,
        album = "Album", trackNumber = number, duration = duration, artworkKey = null,
    )

    @Test
    fun timesAreFormatted() {
        assertEquals("0:07", formatTime(7.9))
        assertEquals("3:05", formatTime(185.0))
        assertEquals("1:01:01", formatTime(3661.0))
        assertEquals("0:00", formatTime(Double.NaN))
    }

    @Test
    fun numbersSortNaturally() {
        assertEquals(listOf("Track 2", "track 10", "Track 11"), listOf("Track 11", "track 10", "Track 2").sortedWith(::naturalCompare))
    }

    @Test
    fun duplicatesNeedMatchingTagsAndLength() {
        val tracks = listOf(
            track("1", "Song", duration = 100.0),
            track("2", " song ", "a", duration = 101.5),
            track("3", "Song", duration = 140.0),
            track("4", "Other", duration = 100.0),
        )
        assertEquals(setOf("1", "2"), findDuplicates(tracks).map { it.id }.toSet())
    }

    @Test
    fun albumOrderFollowsTrackNumbers() {
        val tracks = listOf(track("1", "B", number = 2), track("2", "A", number = 10), track("3", "C", number = 1))
        assertEquals(listOf("3", "1", "2"), tracks.sortedWith(SortField.Album.comparator).map { it.id })
    }

    @Test
    fun searchLooksAtEveryTag() {
        val tracks = listOf(track("1", "Blue"), track("2", "Red", artist = "Bluebird"), track("3", "Green"))
        assertEquals(listOf("1", "2"), tracks.matching(" blue ").map { it.id })
    }

    @Test
    fun foldersContainOnlyTheirOwnSongs() {
        assertTrue(MusicFolder("f", "", "primary:Music", "Music").contains(track("1", "Song")))
        assertFalse(MusicFolder("f", "", "primary:Mus", "Mus").contains(track("1", "Song")))
    }

    @Test
    fun presetsSpreadAcrossThirtyTwoBands() {
        assertEquals(EqPreset.all.size, EqPreset.all.distinctBy { it.name }.size)
        assertTrue(EqPreset.all.all { it.gains.size == 10 })
        val wide = Equalizer.interpolate(listOf(6f, 5f, 4f, 2.5f, 1f, 0f, 0f, 0f, 0f, 0f))
        assertEquals(32, wide.size)
        assertEquals(6f, wide.first(), 0.001f)
        assertEquals(4f, wide[Equalizer.frequencies32.indexOf(125f)], 0.001f)
    }
}
