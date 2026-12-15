package com.sachinth19.cadence.data

import android.content.Context
import android.content.Intent
import android.database.ContentObserver
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.util.AtomicFile
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import kotlin.math.abs

/** The music library: tracks, playlists, folders and bookmarks, saved as JSON. Use from the main thread. */
class Library(private val context: Context, artwork: Artwork, private val scope: CoroutineScope) {
    var tracks by mutableStateOf(emptyList<Track>())
        private set
    var playlists by mutableStateOf(emptyList<Playlist>())
        private set
    var folders by mutableStateOf(emptyList<MusicFolder>())
        private set
    var bookmarks by mutableStateOf(emptyList<Bookmark>())
        private set
    var importStatus by mutableStateOf<String?>(null)
        private set
    var isLoaded by mutableStateOf(false)
        private set

    private val scanner = MusicScanner(context, artwork)
    private val file = AtomicFile(File(context.filesDir, "library.json"))
    private val scanLock = Mutex()
    private val writeLock = Mutex()
    private var saveJob: Job? = null
    private var rescanJob: Job? = null

    private val tracksById by derivedStateOf { tracks.associateBy { it.id } }

    val albums by derivedStateOf {
        tracks.groupBy { it.album }
            .map { (name, songs) ->
                val artists = songs.map { it.artist }.distinct()
                Album(name, artists.singleOrNull() ?: "Various Artists", songs.sortedWith(SortField.Album.comparator))
            }
            .sortedWith { a, b -> naturalCompare(a.name, b.name) }
    }

    val defaultOrder by derivedStateOf { tracks.sortedWith(SortField.Artist.comparator) }

    val recentlyPlayed by derivedStateOf {
        tracks.filter { it.lastPlayed > 0 }.sortedByDescending { it.lastPlayed }.take(SMART_LIST_SIZE)
    }

    val mostPlayed by derivedStateOf {
        tracks.filter { it.playCount > 0 }
            .sortedWith(compareByDescending<Track> { it.playCount }.thenByDescending { it.lastPlayed })
            .take(SMART_LIST_SIZE)
    }

    /** Never-played songs first, then the least played. */
    val leastPlayed by derivedStateOf {
        tracks.sortedWith(compareBy<Track> { it.playCount }.thenBy { it.lastPlayed }).take(SMART_LIST_SIZE)
    }

    val duplicates by derivedStateOf { findDuplicates(tracks) }

    init {
        scope.launch {
            load()
            isLoaded = true
            rescanAll()
        }
        // Android reports new and deleted audio files here, whichever app changed them.
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) = scheduleRescan()
        }
        context.contentResolver.registerContentObserver(
            MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, true, observer,
        )
    }

    fun playlist(id: String) = playlists.firstOrNull { it.id == id }

    fun folder(id: String) = folders.firstOrNull { it.id == id }

    fun tracksIn(playlist: Playlist): List<Track> = playlist.trackIds.mapNotNull { tracksById[it] }

    /** Songs inside [folder] and its subfolders, in file-name order. */
    fun tracksIn(folder: MusicFolder): List<Track> =
        tracks.filter(folder::contains).sortedWith { a, b -> naturalCompare(a.path, b.path) }

    // Import

    fun addFolder(tree: Uri) {
        keepAccess(tree)
        scope.launch {
            val folder = withContext(Dispatchers.IO) { scanner.folder(tree) }
            val known = folders.firstOrNull { it.path == folder.path }
            if (known == null) {
                folders = (folders + folder).sortedWith { a, b -> naturalCompare(a.name, b.name) }
                save()
            }
            rescan(known ?: folder)
        }
    }

    fun addFiles(uris: List<Uri>) {
        uris.forEach(::keepAccess)
        scope.launch {
            scanLock.withLock {
                val files = withContext(Dispatchers.IO) { uris.mapNotNull(scanner::file) }
                importNew(files)
            }
        }
    }

    private fun keepAccess(uri: Uri) {
        runCatching {
            context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }

    /** Picks up new files in the folder and drops songs whose files are gone. */
    suspend fun rescan(folder: MusicFolder) = scanLock.withLock {
        // Null means an ejected card or a lost permission: leave its songs alone until it's back.
        val files = withContext(Dispatchers.IO) { scanner.files(folder) } ?: return@withLock
        // Removed while the scan was waiting or running.
        if (folders.none { it.id == folder.id }) return@withLock
        val present = files.mapTo(HashSet()) { it.path }
        val missing = tracks.filter { folder.contains(it) && it.path !in present }.map { it.id }.toSet()
        if (missing.isNotEmpty()) removeFromLibrary(missing)
        importNew(files)
    }

    private suspend fun importNew(files: List<AudioFile>) {
        val known = tracks.mapTo(HashSet()) { it.path }
        val new = files.filter { it.path !in known }
        if (new.isEmpty()) return
        val now = System.currentTimeMillis()
        try {
            new.chunked(IMPORT_BATCH).forEachIndexed { i, batch ->
                importStatus = "Importing ${i * IMPORT_BATCH + 1} of ${new.size}…"
                val read = withContext(Dispatchers.IO) { batch.mapNotNull(scanner::read) }
                tracks = tracks + read.map { it.copy(dateAdded = now) }
            }
        } finally {
            importStatus = null
            save()
        }
    }

    suspend fun rescanAll() {
        for (folder in folders) rescan(folder)
    }

    /** Waits for changes to settle, then rescans every folder. */
    fun scheduleRescan() {
        if (!isLoaded) return
        rescanJob?.cancel()
        rescanJob = scope.launch {
            delay(3000)
            // A separate job, so the next change only cancels the wait and never a scan in progress.
            scope.launch { rescanAll() }
        }
    }

    fun rescanFolder(folder: MusicFolder) {
        scope.launch { rescan(folder) }
    }

    /** Removes the folder from the list. Its songs stay in the library unless [removingSongs]. */
    fun removeFolder(folder: MusicFolder, removingSongs: Boolean) {
        folders = folders.filter { it.id != folder.id }
        if (removingSongs) removeFromLibrary(tracks.filter(folder::contains).map { it.id }.toSet()) else save()
    }

    fun removeFromLibrary(ids: Set<String>) {
        tracks = tracks.filter { it.id !in ids }
        playlists = playlists.map { p -> p.copy(trackIds = p.trackIds.filter { it !in ids }) }
        bookmarks = bookmarks.filter { it.trackId !in ids }
        save()
    }

    // Play history

    fun markPlayed(id: String) {
        tracks = tracks.map {
            if (it.id == id) it.copy(playCount = it.playCount + 1, lastPlayed = System.currentTimeMillis()) else it
        }
        save()
    }

    // Bookmarks

    fun bookmarksFor(trackId: String) = bookmarks.filter { it.trackId == trackId }.sortedBy { it.time }

    fun addBookmark(trackId: String, time: Double) {
        if (bookmarks.any { it.trackId == trackId && abs(it.time - time) < 1 }) return
        bookmarks = bookmarks + Bookmark(newId(), trackId, time)
        save()
    }

    fun removeBookmark(id: String) {
        bookmarks = bookmarks.filter { it.id != id }
        save()
    }

    // Playlists

    fun createPlaylist(trackIds: List<String> = emptyList()): Playlist {
        val base = "New Playlist"
        val name = generateSequence(1) { it + 1 }
            .map { if (it == 1) base else "$base $it" }
            .first { candidate -> playlists.none { it.name == candidate } }
        val playlist = Playlist(newId(), name, trackIds.distinct())
        playlists = playlists + playlist
        save()
        return playlist
    }

    private fun edit(id: String, change: (Playlist) -> Playlist) {
        playlists = playlists.map { if (it.id == id) change(it) else it }
        save()
    }

    fun rename(id: String, name: String) {
        if (name.isNotBlank()) edit(id) { it.copy(name = name.trim()) }
    }

    fun deletePlaylist(id: String) {
        playlists = playlists.filter { it.id != id }
        save()
    }

    fun addToPlaylist(id: String, trackIds: List<String>) =
        edit(id) { it.copy(trackIds = (it.trackIds + trackIds).distinct()) }

    fun removeFromPlaylist(id: String, trackIds: Set<String>) =
        edit(id) { p -> p.copy(trackIds = p.trackIds.filter { it !in trackIds }) }

    // Persistence

    /** Writes half a second after the last change, so bursts of edits become one write. */
    private fun save() {
        saveJob?.cancel()
        saveJob = scope.launch {
            delay(500)
            scope.launch { write() }
        }
    }

    /** Saves right away; called when the app leaves the screen. */
    fun flush() {
        if (!isLoaded) return
        saveJob?.cancel()
        scope.launch { write() }
    }

    private suspend fun write() = writeLock.withLock {
        val tracks = tracks
        val playlists = playlists
        val folders = folders
        val bookmarks = bookmarks
        withContext(Dispatchers.IO) {
            val json = JSONObject()
                .put("tracks", array(tracks) { trackToJson(it) })
                .put("playlists", array(playlists) {
                    JSONObject().put("id", it.id).put("name", it.name).put("trackIds", JSONArray(it.trackIds))
                })
                .put("folders", array(folders) {
                    JSONObject().put("id", it.id).put("uri", it.uri).put("path", it.path).put("name", it.name)
                })
                .put("bookmarks", array(bookmarks) {
                    JSONObject().put("id", it.id).put("trackId", it.trackId).put("time", it.time)
                })
            runCatching {
                val stream = file.startWrite()
                try {
                    stream.write(json.toString().toByteArray())
                    file.finishWrite(stream)
                } catch (e: Exception) {
                    file.failWrite(stream)
                }
            }
        }
        Unit
    }

    private suspend fun load() {
        val json = withContext(Dispatchers.IO) {
            runCatching { JSONObject(String(file.readFully())) }.getOrNull()
        } ?: return
        tracks = json.list("tracks", ::trackFromJson)
        playlists = json.list("playlists") { o ->
            val ids = o.getJSONArray("trackIds")
            Playlist(o.getString("id"), o.getString("name"), List(ids.length()) { ids.getString(it) })
        }
        folders = json.list("folders") {
            MusicFolder(it.getString("id"), it.getString("uri"), it.getString("path"), it.getString("name"))
        }
        bookmarks = json.list("bookmarks") { Bookmark(it.getString("id"), it.getString("trackId"), it.getDouble("time")) }
    }

    private fun trackToJson(t: Track) = JSONObject()
        .put("id", t.id).put("uri", t.uri).put("path", t.path)
        .put("title", t.title).put("artist", t.artist).put("album", t.album)
        .put("trackNumber", t.trackNumber).put("duration", t.duration)
        .put("artworkKey", t.artworkKey)
        .put("playCount", t.playCount).put("lastPlayed", t.lastPlayed).put("dateAdded", t.dateAdded)

    private fun trackFromJson(o: JSONObject) = Track(
        id = o.getString("id"),
        uri = o.getString("uri"),
        path = o.getString("path"),
        title = o.getString("title"),
        artist = o.getString("artist"),
        album = o.getString("album"),
        trackNumber = o.optInt("trackNumber"),
        duration = o.optDouble("duration", 0.0),
        artworkKey = o.optString("artworkKey").takeIf { it.isNotEmpty() },
        playCount = o.optInt("playCount"),
        lastPlayed = o.optLong("lastPlayed"),
        dateAdded = o.optLong("dateAdded"),
    )

    private fun <T> array(items: List<T>, encode: (T) -> JSONObject) =
        JSONArray().also { array -> items.forEach { array.put(encode(it)) } }

    private fun <T> JSONObject.list(key: String, decode: (JSONObject) -> T): List<T> {
        val array = optJSONArray(key) ?: return emptyList()
        return (0 until array.length()).mapNotNull { i -> runCatching { decode(array.getJSONObject(i)) }.getOrNull() }
    }

    private companion object {
        const val SMART_LIST_SIZE = 100
        const val IMPORT_BATCH = 20
    }
}
