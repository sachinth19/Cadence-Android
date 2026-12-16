package com.sachinth19.cadence.data

import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.DocumentsContract.Document
import android.provider.OpenableColumns
import java.util.Locale

class AudioFile(val uri: Uri, val path: String, val name: String)

/** Finds audio files in folders the user picked and reads their tags. Call off the main thread. */
class MusicScanner(private val context: Context, private val artwork: Artwork) {
    private val resolver get() = context.contentResolver

    fun folder(tree: Uri): MusicFolder {
        val rootId = DocumentsContract.getTreeDocumentId(tree)
        val name = displayName(DocumentsContract.buildDocumentUriUsingTree(tree, rootId))
            ?: rootId.substringAfterLast('/').substringAfterLast(':')
        return MusicFolder(id = newId(), uri = tree.toString(), path = rootId.trimEnd('/'), name = name)
    }

    /** Audio files in the folder and its subfolders, or null if it can't be read right now. */
    fun files(folder: MusicFolder): List<AudioFile>? {
        val tree = Uri.parse(folder.uri)
        val found = mutableListOf<AudioFile>()
        val rootId = DocumentsContract.getTreeDocumentId(tree)
        val root = DocumentsContract.buildDocumentUriUsingTree(tree, rootId)
        if (displayName(root) == null) return null

        val columns = arrayOf(Document.COLUMN_DOCUMENT_ID, Document.COLUMN_DISPLAY_NAME, Document.COLUMN_MIME_TYPE)
        val pending = ArrayDeque(listOf(rootId to folder.path))
        while (pending.isNotEmpty()) {
            val (id, path) = pending.removeFirst()
            val children = DocumentsContract.buildChildDocumentsUriUsingTree(tree, id)
            val cursor = runCatching { resolver.query(children, columns, null, null, null) }.getOrNull() ?: return null
            cursor.use {
                while (it.moveToNext()) {
                    val childId = it.getString(0) ?: continue
                    val name = it.getString(1) ?: continue
                    if (name.startsWith(".")) continue
                    val childPath = "$path/$name"
                    if (it.getString(2) == Document.MIME_TYPE_DIR) {
                        pending.addLast(childId to childPath)
                    } else if (isAudio(name)) {
                        found += AudioFile(DocumentsContract.buildDocumentUriUsingTree(tree, childId), childPath, name)
                    }
                }
            }
        }
        return found.sortedWith { a, b -> naturalCompare(a.path, b.path) }
    }

    /** A single file picked by the user. */
    fun file(uri: Uri): AudioFile? {
        val name = displayName(uri) ?: return null
        val id = runCatching { DocumentsContract.getDocumentId(uri) }.getOrNull() ?: uri.toString()
        // Local files have path-like ids; give the rest a unique path that still ends in the file name.
        val path = if (id.endsWith("/$name")) id else "$id/$name"
        return if (isAudio(name)) AudioFile(uri, path, name) else null
    }

    private fun displayName(uri: Uri): String? = runCatching {
        resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
            if (it.moveToFirst()) it.getString(0) else null
        }
    }.getOrNull()

    private fun isAudio(name: String) = name.substringAfterLast('.', "").lowercase(Locale.ROOT) in EXTENSIONS

    /** Returns null for files Android can't read. */
    fun read(file: AudioFile): Track? {
        if (file.name.substringAfterLast('.').lowercase(Locale.ROOT).startsWith("aif")) return readAiff(file)
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(context, file.uri)
            fun tag(key: Int) = retriever.extractMetadata(key)?.trim()?.takeIf { it.isNotEmpty() }

            val durationMs = tag(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0
            if (durationMs <= 0) return null
            val baseName = file.name.substringBeforeLast('.')
            val album = tag(MediaMetadataRetriever.METADATA_KEY_ALBUM) ?: UNKNOWN_ALBUM
            val artist = tag(MediaMetadataRetriever.METADATA_KEY_ARTIST)
                ?: tag(MediaMetadataRetriever.METADATA_KEY_ALBUMARTIST) ?: "Unknown Artist"
            val number = tag(MediaMetadataRetriever.METADATA_KEY_CD_TRACK_NUMBER)
                ?.substringBefore('/')?.trim()?.toIntOrNull()
                ?: baseName.takeWhile { it in '0'..'9' }.toIntOrNull() ?: 0
            // Unknown albums get per-file art so unrelated songs don't share a cover.
            val artId = if (album == UNKNOWN_ALBUM) file.path else "$artist|$album"

            return Track(
                id = newId(),
                uri = file.uri.toString(),
                path = file.path,
                title = tag(MediaMetadataRetriever.METADATA_KEY_TITLE) ?: baseName,
                artist = artist,
                album = album,
                trackNumber = number,
                duration = durationMs / 1000.0,
                artworkKey = retriever.embeddedPicture?.let { artwork.store(it, artId) },
            )
        } catch (e: Exception) {
            return null
        } finally {
            runCatching { retriever.release() }
        }
    }

    /** Android doesn't know AIFF, so its header and tags are read here. */
    private fun readAiff(file: AudioFile): Track? = runCatching {
        val tags = resolver.openInputStream(file.uri)?.use(TagReader::aiff) ?: return null
        val format = tags.format ?: return null
        val album = tags["TALB"] ?: UNKNOWN_ALBUM
        val artist = tags["TPE1"] ?: tags["TPE2"] ?: "Unknown Artist"
        val artId = if (album == UNKNOWN_ALBUM) file.path else "$artist|$album"
        Track(
            id = newId(),
            uri = file.uri.toString(),
            path = file.path,
            title = tags["TIT2"] ?: file.name.substringBeforeLast('.'),
            artist = artist,
            album = album,
            trackNumber = tags["TRCK"]?.substringBefore('/')?.trim()?.toIntOrNull() ?: 0,
            duration = format.durationUs / 1e6,
            artworkKey = tags.picture?.let { artwork.store(it, artId) },
        )
    }.getOrNull()

    /** The text of a lyrics file with the same name beside the song. */
    fun lyricsFile(track: Track): String? {
        val uri = Uri.parse(track.uri)
        val id = runCatching { DocumentsContract.getDocumentId(uri) }.getOrNull() ?: return null
        if (!DocumentsContract.isTreeUri(uri)) return null
        val sibling = DocumentsContract.buildDocumentUriUsingTree(uri, id.substringBeforeLast('.') + ".lrc")
        return text(sibling)
    }

    fun embeddedLyrics(track: Track): String? = runCatching {
        resolver.openInputStream(Uri.parse(track.uri))?.use { TagReader.lyrics(it, track.format) }
    }.getOrNull()

    fun text(uri: Uri): String? = runCatching {
        resolver.openInputStream(uri)?.use { decodeText(it.readBytes()) }
    }.getOrNull()

    private companion object {
        const val UNKNOWN_ALBUM = "Unknown Album"
        val EXTENSIONS = setOf(
            "mp3", "m4a", "m4b", "aac", "alac", "wav", "flac", "ogg", "oga", "opus", "aif", "aiff", "aifc",
        )
    }
}
