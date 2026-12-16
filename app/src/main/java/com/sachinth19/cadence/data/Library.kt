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
    /** Called once the saved library has been read. */
    var onLoaded: () -> Unit = {}

    var tracks by mutableStateOf(emptyList<Track>())
        private set
    var playlists by mutableStateOf(emptyList<Playlist>())
        private set
    var folders by mutableStateOf(emptyList<MusicFolder>())
        private set
    var smartPlaylists by mutableStateOf(emptyList<SmartPlaylist>())
        private set
    var bookmarks by mutableStateOf(emptyList<Bookmark>())
        private set
    var importStatus by mutableStateOf<String?>(null)
        private set
    var isLoaded by mutableStateOf(false)
        private set

    private val scanner = MusicScanner(context, artwork)
    private val history = History(context)
    val lyrics = LyricsStore(context, scanner)

    /** Songs in a restored backup whose files haven't been found yet, by path. */
    private var awaited = emptyMap<String, Track>()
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

    val artists by derivedStateOf { groupArtists(defaultOrder) }

    val favourites by derivedStateOf { defaultOrder.filter { it.favourite } }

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
            onLoaded()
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

    fun smartPlaylist(id: String) = smartPlaylists.firstOrNull { it.id == id }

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
                tracks = tracks + read.map { track ->
                    awaited[track.path]?.let { withBackup(track, it) } ?: track.copy(dateAdded = now)
                }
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
        scope.launch(Dispatchers.IO) { history.add(listOf(Play(id, System.currentTimeMillis()))) }
    }

    suspend fun yearInMusic(year: Int): YearInMusic {
        val tracks = tracks
        return withContext(Dispatchers.IO) { YearInMusic.of(year, history.read(), tracks) }
    }

    // Song details

    fun track(id: String): Track? = tracksById[id]

    fun isFavourite(id: String) = tracksById[id]?.favourite == true

    fun toggleFavourite(ids: Set<String>) {
        val on = tracks.any { it.id in ids && !it.favourite }
        tracks = tracks.map { if (it.id in ids) it.copy(favourite = on) else it }
        save()
    }

    /** Changes what Cadence shows for a song. The music file itself isn't touched. */
    fun editTrack(edited: Track) {
        tracks = tracks.map {
            if (it.id == edited.id) {
                it.copy(
                    title = edited.title, artist = edited.artist, album = edited.album,
                    trackNumber = edited.trackNumber, artworkKey = edited.artworkKey,
                )
            } else {
                it
            }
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

    // Smart playlists

    /** Adds a smart playlist, or replaces the one with the same id. */
    fun saveSmartPlaylist(playlist: SmartPlaylist) {
        smartPlaylists = if (smartPlaylists.any { it.id == playlist.id }) {
            smartPlaylists.map { if (it.id == playlist.id) playlist else it }
        } else {
            smartPlaylists + playlist
        }
        save()
    }

    fun deleteSmartPlaylist(id: String) {
        smartPlaylists = smartPlaylists.filter { it.id != id }
        save()
    }

    // Backup

    /** The library as JSON, without the music and covers. */
    suspend fun export(): JSONObject {
        val json = toJson()
        val plays = withContext(Dispatchers.IO) { history.read() }
        return json.put("history", array(plays) { JSONObject().put("id", it.trackId).put("time", it.time) })
    }

    /**
     * Brings back a backup. Songs are matched by file path; those not found yet are remembered and
     * matched when their folder is added. Throws if the file isn't a backup.
     */
    suspend fun restore(json: JSONObject) = scanLock.withLock {
        require(json.has("tracks") && json.has("playlists")) { "Not a Cadence backup" }
        val saved = json.list("tracks", ::trackFromJson)
        val byPath = saved.associateBy { it.path }
        val ids = HashMap<String, String>()
        tracks = tracks.map { track ->
            val backup = byPath[track.path] ?: return@map track
            ids[backup.id] = track.id
            withBackup(track, backup).copy(id = track.id)
        }
        fun id(old: String) = ids[old] ?: old
        val known = tracks.mapTo(HashSet()) { it.path }
        awaited = saved.filter { it.path !in known }.associateBy { it.path }

        val restored = json.list("playlists", ::playlistFromJson).map { p -> p.copy(trackIds = p.trackIds.map(::id)) }
        playlists = playlists.filter { p -> restored.none { it.id == p.id || it.name == p.name } } + restored
        val smart = json.list("smartPlaylists", SmartPlaylist.Companion::fromJson)
        smartPlaylists = smartPlaylists.filter { p -> smart.none { it.id == p.id || it.name == p.name } } + smart
        val marks = json.list("bookmarks", ::bookmarkFromJson).map { it.copy(trackId = id(it.trackId)) }
        bookmarks = bookmarks.filter { b -> marks.none { it.id == b.id } } + marks
        val plays = json.list("history") { Play(id(it.getString("id")), it.getLong("time")) }
        withContext(Dispatchers.IO) { history.replace((history.read() + plays).distinct().sortedBy { it.time }) }
        save()
    }

    private fun withBackup(track: Track, backup: Track) = track.copy(
        id = backup.id,
        title = backup.title, artist = backup.artist, album = backup.album, trackNumber = backup.trackNumber,
        playCount = maxOf(track.playCount, backup.playCount),
        lastPlayed = maxOf(track.lastPlayed, backup.lastPlayed),
        dateAdded = backup.dateAdded,
        favourite = track.favourite || backup.favourite,
    )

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

    /** Built away from the main thread from a consistent snapshot. */
    private suspend fun toJson(): JSONObject {
        val tracks = tracks
        val playlists = playlists
        val smartPlaylists = smartPlaylists
        val folders = folders
        val bookmarks = bookmarks
        val awaited = awaited
        return withContext(Dispatchers.Default) {
            JSONObject()
                .put("version", 2)
                .put("tracks", array(tracks, ::trackToJson))
                .put("playlists", array(playlists) {
                    JSONObject().put("id", it.id).put("name", it.name).put("trackIds", JSONArray(it.trackIds))
                })
                .put("smartPlaylists", array(smartPlaylists) { it.toJson() })
                .put("folders", array(folders) {
                    JSONObject().put("id", it.id).put("uri", it.uri).put("path", it.path).put("name", it.name)
                })
                .put("bookmarks", array(bookmarks) {
                    JSONObject().put("id", it.id).put("trackId", it.trackId).put("time", it.time)
                })
                .put("awaited", array(awaited.values.toList(), ::trackToJson))
        }
    }

    private suspend fun write() = writeLock.withLock {
        val json = toJson()
        withContext(Dispatchers.IO) {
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
        }
        if (json == null) {
            smartPlaylists = SmartPlaylist.defaults()
            return
        }
        tracks = json.list("tracks", ::trackFromJson)
        playlists = json.list("playlists", ::playlistFromJson)
        smartPlaylists =
            if (json.has("smartPlaylists")) json.list("smartPlaylists", SmartPlaylist.Companion::fromJson) else SmartPlaylist.defaults()
        folders = json.list("folders") {
            MusicFolder(it.getString("id"), it.getString("uri"), it.getString("path"), it.getString("name"))
        }
        bookmarks = json.list("bookmarks", ::bookmarkFromJson)
        awaited = json.list("awaited", ::trackFromJson).associateBy { it.path }

        // Version 0.1.0 only kept totals; carry them over so the year's numbers start complete.
        val known = tracks.filter { it.lastPlayed > 0 }
        withContext(Dispatchers.IO) {
            if (!history.exists) history.add(known.flatMap { t -> List(t.playCount) { Play(t.id, t.lastPlayed) } })
        }
    }

    private fun playlistFromJson(o: JSONObject): Playlist {
        val ids = o.getJSONArray("trackIds")
        return Playlist(o.getString("id"), o.getString("name"), List(ids.length()) { ids.getString(it) })
    }

    private fun bookmarkFromJson(o: JSONObject) =
        Bookmark(o.getString("id"), o.getString("trackId"), o.getDouble("time"))

    private fun trackToJson(t: Track) = JSONObject()
        .put("id", t.id).put("uri", t.uri).put("path", t.path)
        .put("title", t.title).put("artist", t.artist).put("album", t.album)
        .put("trackNumber", t.trackNumber).put("duration", t.duration)
        .put("artworkKey", t.artworkKey)
        .put("playCount", t.playCount).put("lastPlayed", t.lastPlayed).put("dateAdded", t.dateAdded)
        .put("favourite", t.favourite)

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
        favourite = o.optBoolean("favourite"),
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
