package com.sachinth19.cadence.data

import com.sachinth19.cadence.audio.AiffFormat
import java.io.ByteArrayInputStream
import java.io.DataInputStream
import java.io.EOFException
import java.io.InputStream
import java.nio.charset.Charset
import java.util.Locale

class Tags(
    private val text: Map<String, String>,
    val picture: ByteArray? = null,
    val lyrics: String? = null,
    val format: AiffFormat? = null,
) {
    /** A text frame by its ID3 name, e.g. `TIT2` for the title. */
    operator fun get(frame: String): String? = text[frame]
}

/** Reads what Android's own tag reader leaves out: lyrics, and everything in AIFF files. */
object TagReader {
    private const val MAX_TAG = 32 * 1024 * 1024

    fun lyrics(input: InputStream, format: String): String? {
        val stream = DataInputStream(input.buffered())
        return when (format) {
            "MP3", "AAC" -> id3(stream)?.lyrics
            "AIF", "AIFF", "AIFC" -> aiff(stream)?.lyrics
            "FLAC" -> flacLyrics(stream)
            "M4A", "M4B", "ALAC" -> mp4Lyrics(stream)
            else -> null
        }?.trim()?.takeIf { it.isNotEmpty() }
    }

    // ID3v2

    fun id3(input: InputStream): Tags? {
        val stream = DataInputStream(input)
        val header = ByteArray(10)
        stream.readFully(header)
        if (header[0] != 'I'.code.toByte() || header[1] != 'D'.code.toByte() || header[2] != '3'.code.toByte()) return null
        val version = header[3].toInt()
        val size = synchsafe(header, 6)
        if (version !in 2..4 || size > MAX_TAG) return null
        var body = ByteArray(size).also(stream::readFully)
        val flags = header[5].toInt()
        if (flags and 0x80 != 0 && version < 4) body = removeUnsync(body)

        var pos = 0
        if (flags and 0x40 != 0 && version > 2) {
            pos = if (version == 4) synchsafe(body, 0) else int32(body, 0) + 4
        }
        val idLength = if (version == 2) 3 else 4
        val headerLength = if (version == 2) 6 else 10
        val text = HashMap<String, String>()
        var picture: ByteArray? = null
        var lyrics: String? = null
        while (pos + headerLength <= body.size && body[pos] != 0.toByte()) {
            val id = String(body, pos, idLength, Charsets.ISO_8859_1)
            val length = when (version) {
                2 -> int24(body, pos + 3)
                3 -> int32(body, pos + 4)
                else -> synchsafe(body, pos + 4)
            }
            if (length < 0 || pos + headerLength + length > body.size) break
            var data = body.copyOfRange(pos + headerLength, pos + headerLength + length)
            if (version == 4) {
                val frameFlags = body[pos + 9].toInt()
                if (frameFlags and 0x01 != 0 && data.size >= 4) data = data.copyOfRange(4, data.size)
                if (frameFlags and 0x02 != 0) data = removeUnsync(data)
            }
            pos += headerLength + length
            if (data.size < 2) continue
            when {
                id == "USLT" || id == "ULT" -> lyrics = lyrics ?: unsynced(data)
                id == "SYLT" || id == "SLT" -> synced(data)?.let { lyrics = it }
                id == "APIC" && picture == null -> picture = pictureData(data)
                id.startsWith("T") && id != "TXXX" && id != "TXX" ->
                    text[id] = decode(data, 1, data.size, data[0].toInt()).trimEnd('\u0000').trim()
            }
        }
        return Tags(text.filterValues { it.isNotEmpty() }, picture, lyrics)
    }

    private fun charset(encoding: Int): Charset = when (encoding) {
        1 -> Charsets.UTF_16
        2 -> Charsets.UTF_16BE
        3 -> Charsets.UTF_8
        else -> Charsets.ISO_8859_1
    }

    private fun decode(data: ByteArray, from: Int, to: Int, encoding: Int): String {
        if (from >= to) return ""
        // UTF-16 without its byte order mark is little-endian in practice.
        val marked = to - from >= 2 && (data[from].toInt() and 0xFF) + (data[from + 1].toInt() and 0xFF) == 0xFF + 0xFE
        val charset = if (encoding == 1 && !marked) Charsets.UTF_16LE else charset(encoding)
        return String(data, from, to - from, charset)
    }

    /** Index of the terminator that ends the string at [from]. */
    private fun end(data: ByteArray, from: Int, encoding: Int): Int {
        val wide = encoding == 1 || encoding == 2
        var i = from
        while (i < data.size) {
            if (data[i] == 0.toByte() && (!wide || i + 1 >= data.size || data[i + 1] == 0.toByte())) return i
            i += if (wide) 2 else 1
        }
        return data.size
    }

    private fun width(encoding: Int) = if (encoding == 1 || encoding == 2) 2 else 1

    private fun unsynced(data: ByteArray): String? {
        val encoding = data[0].toInt()
        val start = end(data, 4, encoding) + width(encoding)
        return decode(data, start, data.size, encoding).trimEnd('\u0000').takeIf { it.isNotBlank() }
    }

    /** Synchronised lyrics, returned as the text of an .lrc file. */
    private fun synced(data: ByteArray): String? {
        if (data.size < 7 || data[4].toInt() != 2) return null
        val encoding = data[0].toInt()
        var pos = end(data, 6, encoding) + width(encoding)
        val result = StringBuilder()
        while (pos < data.size) {
            val end = end(data, pos, encoding)
            val time = end + width(encoding)
            if (time + 4 > data.size) break
            val ms = int32(data, time)
            val line = decode(data, pos, end, encoding).replace("\n", "").trim()
            result.append("[%02d:%02d.%02d]".format(Locale.US, ms / 60000, ms / 1000 % 60, ms / 10 % 100))
                .append(line).append('\n')
            pos = time + 4
        }
        return result.toString().takeIf { it.isNotEmpty() }
    }

    private fun pictureData(data: ByteArray): ByteArray? {
        val encoding = data[0].toInt()
        val type = end(data, 1, 0) + 1
        val start = end(data, type + 1, encoding) + width(encoding)
        return if (start < data.size) data.copyOfRange(start, data.size) else null
    }

    private fun removeUnsync(data: ByteArray): ByteArray {
        val out = ByteArray(data.size)
        var n = 0
        var i = 0
        while (i < data.size) {
            out[n++] = data[i]
            if (data[i] == 0xFF.toByte() && i + 1 < data.size && data[i + 1] == 0.toByte()) i++
            i++
        }
        return out.copyOf(n)
    }

    // AIFF

    fun aiff(input: InputStream): Tags? {
        val stream = DataInputStream(input.buffered())
        val header = ByteArray(12).also(stream::readFully)
        if (String(header, 0, 4, Charsets.ISO_8859_1) != "FORM") return null
        var format: AiffFormat? = null
        var tags: Tags? = null
        try {
            while (true) {
                val id = ByteArray(4).also(stream::readFully).toString(Charsets.ISO_8859_1)
                val size = stream.readInt().toLong() and 0xFFFFFFFFL
                if ((id == "COMM" || id == "ID3 " || id == "id3 ") && size < MAX_TAG) {
                    val chunk = ByteArray(size.toInt()).also(stream::readFully)
                    if (id == "COMM") format = AiffFormat.parse(chunk) else tags = id3(ByteArrayInputStream(chunk))
                    if (size % 2 == 1L) skip(stream, 1)
                } else {
                    skip(stream, size + size % 2)
                }
            }
        } catch (e: EOFException) {
            // The last chunk has been read.
        }
        val found = tags
        return if (found == null) Tags(emptyMap(), format = format)
        else Tags(listOf("TIT2", "TPE1", "TPE2", "TALB", "TRCK").mapNotNull { k -> found[k]?.let { k to it } }.toMap(), found.picture, found.lyrics, format)
    }

    // FLAC

    private fun flacLyrics(stream: DataInputStream): String? {
        if (stream.readInt() != 0x664C6143) return null
        while (true) {
            val header = stream.readInt()
            val size = header and 0xFFFFFF
            if (header ushr 24 and 0x7F == 4) {
                return vorbisComment(ByteArray(size).also(stream::readFully), setOf("LYRICS", "SYNCEDLYRICS", "UNSYNCEDLYRICS"))
            }
            if (header < 0) return null
            skip(stream, size.toLong())
        }
    }

    fun vorbisComment(block: ByteArray, keys: Set<String>): String? {
        var pos = 0
        fun next(): Int {
            val value = littleInt(block, pos)
            pos += 4
            return value
        }
        pos += next()
        repeat(next()) {
            val length = next()
            if (length < 0 || pos + length > block.size) return null
            val comment = String(block, pos, length, Charsets.UTF_8)
            pos += length
            if (comment.substringBefore('=').uppercase() in keys) return comment.substringAfter('=')
        }
        return null
    }

    // MP4

    /** Walks moov → udta → meta → ilst → ©lyr → data. */
    private fun mp4Lyrics(stream: DataInputStream): String? {
        while (true) {
            var size = stream.readInt().toLong() and 0xFFFFFFFFL
            val type = stream.readInt()
            var header = 8
            if (size == 1L) {
                size = stream.readLong()
                header = 16
            }
            if (type == MOOV) {
                if (size > MAX_TAG) return null
                val moov = ByteArray((size - header).toInt()).also(stream::readFully)
                val udta = box(moov, 0, moov.size, UDTA) ?: return null
                val meta = box(moov, udta.first, udta.last + 1, META) ?: return null
                val ilst = box(moov, meta.first + 4, meta.last + 1, ILST) ?: return null
                val lyrics = box(moov, ilst.first, ilst.last + 1, LYRICS) ?: return null
                val data = box(moov, lyrics.first, lyrics.last + 1, DATA) ?: return null
                return String(moov, data.first + 8, data.last + 1 - data.first - 8, Charsets.UTF_8)
            }
            if (size < header) return null
            skip(stream, size - header)
        }
    }

    /** The contents of the first box of [type] between two positions. */
    private fun box(data: ByteArray, from: Int, to: Int, type: Int): IntRange? {
        var pos = from
        while (pos + 8 <= to) {
            val size = int32(data, pos)
            if (size < 8 || pos + size > to) return null
            if (int32(data, pos + 4) == type) return pos + 8 until pos + size
            pos += size
        }
        return null
    }

    private const val MOOV = 0x6D6F6F76
    private const val UDTA = 0x75647461
    private const val META = 0x6D657461
    private const val ILST = 0x696C7374
    private const val DATA = 0x64617461
    private val LYRICS = 0xA96C7972.toInt()

    private fun skip(stream: DataInputStream, count: Long) {
        var left = count
        while (left > 0) {
            val skipped = stream.skip(left)
            if (skipped > 0) {
                left -= skipped
            } else {
                stream.readByte()
                left--
            }
        }
    }

    private fun u8(b: ByteArray, i: Int) = b[i].toInt() and 0xFF
    private fun int24(b: ByteArray, i: Int) = (u8(b, i) shl 16) or (u8(b, i + 1) shl 8) or u8(b, i + 2)
    private fun int32(b: ByteArray, i: Int) = (u8(b, i) shl 24) or int24(b, i + 1)
    private fun littleInt(b: ByteArray, i: Int) = u8(b, i) or (u8(b, i + 1) shl 8) or (u8(b, i + 2) shl 16) or (u8(b, i + 3) shl 24)
    private fun synchsafe(b: ByteArray, i: Int) = (u8(b, i) shl 21) or (u8(b, i + 1) shl 14) or (u8(b, i + 2) shl 7) or u8(b, i + 3)
}

/** Text files come in UTF-8 or UTF-16, with or without a byte order mark. */
fun decodeText(bytes: ByteArray): String = when {
    bytes.size >= 2 && bytes[0] == 0xFF.toByte() && bytes[1] == 0xFE.toByte() -> String(bytes, Charsets.UTF_16)
    bytes.size >= 2 && bytes[0] == 0xFE.toByte() && bytes[1] == 0xFF.toByte() -> String(bytes, Charsets.UTF_16)
    else -> String(bytes, Charsets.UTF_8).removePrefix("\uFEFF")
}
