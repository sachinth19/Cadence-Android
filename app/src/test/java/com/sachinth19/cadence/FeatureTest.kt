package com.sachinth19.cadence

import androidx.media3.common.C
import com.sachinth19.cadence.audio.AiffExtractor
import com.sachinth19.cadence.audio.AiffFormat
import com.sachinth19.cadence.audio.EffectSettings
import com.sachinth19.cadence.audio.EffectsProcessor
import com.sachinth19.cadence.audio.Equalizer
import com.sachinth19.cadence.audio.FilterKind
import com.sachinth19.cadence.audio.FilterSpec
import com.sachinth19.cadence.audio.Loudness
import com.sachinth19.cadence.audio.parseAutoEq
import com.sachinth19.cadence.data.CoverColors
import com.sachinth19.cadence.data.FoundLyrics
import com.sachinth19.cadence.data.Play
import com.sachinth19.cadence.data.SmartOrder
import com.sachinth19.cadence.data.SmartPlaylist
import com.sachinth19.cadence.data.Station
import com.sachinth19.cadence.data.TagReader
import com.sachinth19.cadence.data.Track
import com.sachinth19.cadence.data.YearInMusic
import com.sachinth19.cadence.data.cleanTitle
import com.sachinth19.cadence.data.groupArtists
import com.sachinth19.cadence.data.isHls
import com.sachinth19.cadence.data.isLive
import com.sachinth19.cadence.data.parseLyrics
import com.sachinth19.cadence.data.pickLyrics
import com.sachinth19.cadence.data.splitArtists
import com.sachinth19.cadence.data.tidyStations
import com.sachinth19.cadence.extras.RingtoneMaker
import com.sachinth19.cadence.extras.isNewer
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.Calendar
import kotlin.math.PI
import kotlin.math.sin

class FeatureTest {
    private fun track(id: String, artist: String = "A", plays: Int = 0, added: Long = 0, last: Long = 0, favourite: Boolean = false) =
        Track(id, "uri", "path/$id.mp3", "Song $id", artist, "Album", 1, 120.0, null, plays, last, added, favourite)

    @Test
    fun versionsCompareByNumber() {
        assertTrue(isNewer("0.10.0", "0.9.1"))
        assertTrue(isNewer("v1.0", "0.9.9"))
        assertFalse(isNewer("0.2.0", "0.2.0"))
        assertFalse(isNewer("0.1.9", "0.2.0"))
    }

    @Test
    fun artistsAreSplit() {
        assertEquals(listOf("Sushin Shyam", "Dabzee", "Vedan"), splitArtists("Sushin Shyam/Dabzee/Vedan"))
        assertEquals(listOf("A", "B", "C"), splitArtists("A feat. B & C"))
        assertEquals(listOf("A", "B"), splitArtists("A (ft. B)"))
        assertEquals(listOf("AC/DC"), splitArtists("AC/DC"))
        assertEquals(listOf("Lil Nas X"), splitArtists("Lil Nas X"))
        val artists = groupArtists(listOf(track("1", "A, B"), track("2", "b")))
        assertEquals(listOf("A" to 1, "B" to 2), artists.map { it.name to it.tracks.size })
    }

    @Test
    fun lyricsAreRead() {
        val lyrics = parseLyrics("[ti:Song]\n[offset:500]\n[00:12.50]First\n[01:02.5][00:20]<00:20.1>Twice\n")!!
        assertEquals(listOf(12.0, 19.5, 62.0), lyrics.lines.map { it.time })
        assertEquals(listOf("First", "Twice", "Twice"), lyrics.lines.map { it.text })
        assertEquals(-1, lyrics.lineAt(3.0))
        assertEquals(1, lyrics.lineAt(30.0))
        assertFalse(parseLyrics("Just words\nand more")!!.isSynced)
        assertNull(parseLyrics("\n\n"))
    }

    @Test
    fun autoEqFilesAreRead() {
        val file = """
            Preamp: -6.2 dB
            Filter 1: ON LSC Fc 105 Hz Gain 5.5 dB Q 0.70
            Filter 2: ON PK Fc 2500.5 Hz Gain -3.1 dB Q 1.41
            Filter 3: OFF PK Fc 100 Hz Gain 1 dB Q 1
        """.trimIndent()
        val correction = parseAutoEq(file)!!
        assertEquals(-6.2f, correction.preamp, 1e-4f)
        assertEquals(listOf(FilterKind.LowShelf, FilterKind.Bell), correction.bands.map { it.kind })
        assertEquals(2500.5f, correction.bands[1].frequency, 1e-3f)
        assertEquals(-3.1f, correction.bands[1].gain, 1e-4f)
        assertNull(parseAutoEq("hello"))
    }

    @Test
    fun autoPreampMatchesTheHighestBoost() {
        assertEquals(6f, Equalizer.peakGain(listOf(FilterSpec(FilterKind.Bell, 1000f, 6f, 1f))), 0.05f)
        assertEquals(0f, Equalizer.peakGain(listOf(FilterSpec(FilterKind.Bell, 1000f, -6f, 1f))), 0.01f)
    }

    @Test
    fun smartPlaylistsFollowTheirRules() {
        val day = 86_400_000L
        val now = 1000 * day
        val tracks = listOf(
            track("1", plays = 5, added = now - 2 * day, last = now - day),
            track("2", plays = 1, added = now - 50 * day, last = now - 100 * day, favourite = true),
            track("3", added = now - 10 * day),
        )
        fun ids(p: SmartPlaylist) = p.select(tracks, now).map { it.id }
        assertEquals(listOf("1", "3"), ids(SmartPlaylist("", "", addedWithinDays = 30)))
        assertEquals(listOf("3", "2"), ids(SmartPlaylist("", "", notPlayedForDays = 90, order = SmartOrder.LeastPlayed)))
        assertEquals(listOf("2"), ids(SmartPlaylist("", "", favouritesOnly = true)))
        assertEquals(listOf("1"), ids(SmartPlaylist("", "", order = SmartOrder.MostPlayed, limit = 1)))
    }

    @Test
    fun theYearIsCounted() {
        val march = Calendar.getInstance().apply { set(2026, Calendar.MARCH, 5, 12, 0) }.timeInMillis
        val before = Calendar.getInstance().apply { set(2025, Calendar.MARCH, 5, 12, 0) }.timeInMillis
        val year = YearInMusic.of(2026, listOf(Play("1", march), Play("1", march), Play("2", march), Play("1", before)), listOf(track("1", "A/B"), track("2", "B")))
        assertEquals(3, year.plays)
        assertEquals(6, year.minutes)
        assertEquals("1" to 2, year.songs.first().let { it.first.id to it.second })
        assertEquals("B" to 3, year.artists.first())
        assertEquals(3, year.months[2])
    }

    private fun process(processor: EffectsProcessor, input: ByteBuffer, encoding: Int): FloatArray {
        val output = ByteBuffer.allocate(input.remaining() * 4).order(ByteOrder.nativeOrder())
        processor.process(input, encoding, output)
        output.flip()
        return FloatArray(output.remaining() / 4) { output.getFloat() }
    }

    @Test
    fun bitPerfectKeepsEverySample() {
        val processor = EffectsProcessor(null)
        processor.settings = EffectSettings(listOf(FilterSpec(FilterKind.Bell, 1000f, 12f, 1f)), -6f, balance = 1f, bypass = true)
        processor.configure(96000, 2, 0, 0)
        val values = intArrayOf(-8388608, 8388607, 1, -1, 0, 123456)
        val input = ByteBuffer.allocate(values.size * 3)
        for (v in values) input.put(v.toByte()).put((v shr 8).toByte()).put((v shr 16).toByte())
        input.flip()
        val output = process(processor, input, C.ENCODING_PCM_24BIT)
        assertArrayEquals(values.map { it / 8388608f }.toFloatArray(), output, 0f)
    }

    @Test
    fun encoderPaddingIsTrimmed() {
        val processor = EffectsProcessor(null)
        processor.settings = EffectSettings(bypass = true)
        processor.configure(44100, 1, 3, 2)
        val input = ByteBuffer.allocate(20).order(ByteOrder.nativeOrder())
        for (i in 0 until 10) input.putShort((i * 1000).toShort())
        input.flip()
        val output = process(processor, input, C.ENCODING_PCM_16BIT)
        assertArrayEquals(FloatArray(5) { (it + 3) * 1000 / 32768f }, output, 0f)
    }

    @Test
    fun loudnessOfAToneIsRight() {
        // BS.1770: a 997 Hz sine at 0 dBFS in one channel measures −3.01 LUFS.
        val meter = Loudness(48000, 1)
        meter.add(FloatArray(48000 * 3) { sin(2 * PI * 997 * it / 48000).toFloat() }, 48000 * 3)
        assertEquals(-3.01, meter.result()!!, 0.05)
        assertNull(Loudness(48000, 1).apply { add(FloatArray(48000), 48000) }.result())
    }

    @Test
    fun aiffHeadersAreRead() {
        // 2 channels, 100 frames, 24 bits, 44100 Hz as an 80-bit float.
        val chunk = byteArrayOf(0, 2, 0, 0, 0, 100, 0, 24, 0x40, 0x0E, 0xAC.toByte(), 0x44, 0, 0, 0, 0, 0, 0)
        val format = AiffFormat.parse(chunk)!!
        assertEquals(listOf(2, 24, 44100, 6), listOf(format.channels, format.bits, format.sampleRate, format.frameSize))
        val bytes = byteArrayOf(1, 2, 3, 4, 5, 6)
        AiffExtractor.swapBytes(bytes, 6, 3)
        assertArrayEquals(byteArrayOf(3, 2, 1, 6, 5, 4), bytes)
    }

    @Test
    fun id3LyricsAreRead() {
        fun frame(id: String, data: ByteArray) =
            id.toByteArray() + ByteBuffer.allocate(6).putInt(data.size).array() + data
        val words = byteArrayOf(1) + "eng".toByteArray() + byteArrayOf(0xFF.toByte(), 0xFE.toByte(), 0, 0) +
            byteArrayOf(0xFF.toByte(), 0xFE.toByte()) + "മഴ".toByteArray(Charsets.UTF_16LE)
        val body = frame("TIT2", byteArrayOf(3) + "Title".toByteArray()) + frame("USLT", words)
        val size = body.size
        val file = "ID3".toByteArray() + byteArrayOf(3, 0, 0, 0, 0, (size shr 7).toByte(), (size and 0x7F).toByte()) + body
        val tags = TagReader.id3(ByteArrayInputStream(file))
        assertNotNull(tags)
        assertEquals("Title", tags!!["TIT2"])
        assertEquals("മഴ", tags.lyrics)
    }

    @Test
    fun ringtonesAreValidWaveFiles() {
        val wave = RingtoneMaker.wave(ByteArray(8), 2, 44100)
        assertEquals(52, wave.size)
        val header = ByteBuffer.wrap(wave).order(ByteOrder.LITTLE_ENDIAN)
        assertEquals(44, header.getInt(4))
        assertEquals(44100, header.getInt(24))
        assertEquals(176400, header.getInt(28))
        assertEquals(8, header.getInt(40))
    }

    @Test
    fun wordTimesAreRead() {
        val line = parseLyrics("[00:10.00]<00:10.00> Hello <00:10.50> big <00:11.00> world <00:12.00>")!!.lines.single()
        assertEquals("Hello big world", line.text)
        assertEquals(listOf("Hello", "big", "world"), line.words.map { line.text.substring(it.start, it.end) })
        assertEquals(listOf(10.0, 10.5, 11.0), line.words.map { it.time })
        assertEquals(12.0, parseLyrics("[00:10]Hi")!!.shifted(2.0).lines.single().time!!, 1e-9)
    }

    @Test
    fun downloadedTitlesAreCleaned() {
        assertEquals("Illuminati", cleanTitle("Illuminati (From \"Aavesham\") [320kbps]", listOf("Dabzee")))
        assertEquals("Illuminati", cleanTitle("01. Dabzee - Illuminati - SomeSite.com", listOf("Dabzee")))
        assertEquals("Blinding Lights", cleanTitle("Blinding_Lights", emptyList()))
        assertEquals("99 Problems", cleanTitle("99 Problems", emptyList()))
        assertEquals("7-Eleven", cleanTitle("7-Eleven", emptyList()))
        assertEquals("(Intro)", cleanTitle("(Intro)", emptyList()))
    }

    @Test
    fun onlineLyricsMustFitTheSong() {
        val right = FoundLyrics("Illuminati", "Sushin Shyam, Dabzee", 151.0, "[00:01]a", "a")
        val long = right.copy(duration = 160.0)
        val other = FoundLyrics("Illuminati", "Someone Else", 200.0, "[00:01]x", "x")
        val artists = listOf("Dabzee")
        assertEquals("[00:01]a", pickLyrics(listOf(other, long, right), "Illuminati", artists, 150.0))
        assertEquals("a", pickLyrics(listOf(other, long), "Illuminati", artists, 150.0))
        assertNull(pickLyrics(listOf(other), "Illuminati", artists, 150.0))
        assertNull(pickLyrics(listOf(right), "Another Song", artists, 151.0))
    }

    @Test
    fun coversGiveTheirStrongestColour() {
        val grey = 0xFF808080.toInt()
        val color = CoverColors.vivid(IntArray(100) { if (it < 60) grey else if (it < 90) 0xFF103080.toInt() else 0xFF802010.toInt() })!!
        assertTrue((color and 0xFF) > (color shr 16 and 0xFF))
        assertNull(CoverColors.vivid(IntArray(100) { grey }))
    }

    @Test
    fun blurKeepsFlatAreasAndSpreadsPoints() {
        val flat = IntArray(64) { 0xFF405060.toInt() }
        CoverColors.blur(flat, 8, 8, 2)
        assertTrue(flat.all { it == 0xFF405060.toInt() })
        val point = IntArray(81) { 0xFF000000.toInt() }.also { it[40] = 0xFFFFFFFF.toInt() }
        CoverColors.blur(point, 9, 9, 1)
        assertTrue(point[40] and 0xFF in 1..60)
        assertTrue(point[31] and 0xFF > 0)
    }

    private fun station(id: String, name: String, url: String, hls: Boolean = false) =
        Station(id, name, url, "Malayalam", "India", "AAC", 64, hls, "")

    @Test
    fun stationsAreTidied() {
        val found = tidyStations(
            listOf(
                station("1", "  Radio   One ", "http://a.example/live"),
                station("2", "Radio One HD", "https://a.example/live/"),
                station("3", "", "http://b.example/live"),
                station("4", "Broken", "mms://c.example/live"),
                station("5", "radio one", "http://d.example/live"),
                station("6", "Radio Two", "http://e.example/live"),
            )
        )
        assertEquals(listOf("1", "6"), found.map { it.id })
        assertEquals("Radio One", found.first().name)
    }

    @Test
    fun stationsAreLiveEntries() {
        val plain = station("abc", "One", "http://a.example/live").track(null)
        val list = station("abc", "One", "http://a.example/live", hls = true).track(null)
        assertTrue(plain.isLive && list.isLive && !track("1").isLive)
        assertTrue(list.isHls && !plain.isHls)
        assertEquals("AAC", plain.format)
        assertEquals("AAC", list.format)
        assertEquals("Malayalam · AAC 64 kbps", plain.artist)
    }
}
