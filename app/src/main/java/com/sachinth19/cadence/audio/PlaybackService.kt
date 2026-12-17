package com.sachinth19.cadence.audio

import android.app.PendingIntent
import android.content.Intent
import android.os.Bundle
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.session.CommandButton
import androidx.media3.session.LibraryResult
import androidx.media3.session.MediaLibraryService
import androidx.media3.session.MediaLibraryService.LibraryParams
import androidx.media3.session.MediaLibraryService.MediaLibrarySession
import androidx.media3.session.MediaSession
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionError
import androidx.media3.session.SessionResult
import com.google.common.collect.ImmutableList
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.SettableFuture
import com.sachinth19.cadence.CadenceApp
import com.sachinth19.cadence.MainActivity
import com.sachinth19.cadence.data.CoverProvider
import com.sachinth19.cadence.data.Track
import com.sachinth19.cadence.data.matching

/**
 * Keeps music playing in the background, provides notification, lock screen and headset controls,
 * and lets Android Auto browse the library.
 */
class PlaybackService : MediaLibraryService() {
    private var session: MediaLibrarySession? = null

    private val app get() = application as CadenceApp
    private val player get() = app.player

    override fun onCreate() {
        super.onCreate()
        val open = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE,
        )
        session = MediaLibrarySession.Builder(this, player.exo, Callback())
            .setSessionActivity(open)
            .setCustomLayout(
                ImmutableList.of(
                    button(CommandButton.ICON_SKIP_BACK_10, "Back 10 seconds", SKIP_BACK),
                    button(CommandButton.ICON_SKIP_FORWARD_10, "Forward 10 seconds", SKIP_FORWARD),
                )
            )
            .build()
            // Registering it here shows the notification whether or not the app is open.
            .also { addSession(it) }
    }

    private fun button(icon: Int, name: String, command: SessionCommand) =
        CommandButton.Builder(icon).setDisplayName(name).setSessionCommand(command).build()

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaLibrarySession? = session

    override fun onTaskRemoved(rootIntent: Intent?) {
        if (!player.isPlaying) stopSelf()
    }

    override fun onDestroy() {
        // The player outlives the service, so only the session is released here.
        player.pause()
        session?.release()
        session = null
        super.onDestroy()
    }

    /** Runs [block] once the library and the last queue have loaded. */
    private fun <T> whenReady(block: () -> T): ListenableFuture<T> {
        val future = SettableFuture.create<T>()
        app.whenReady {
            try {
                future.set(block())
            } catch (e: Exception) {
                future.setException(e)
            }
        }
        return future
    }

    // Library tree: root → lists → songs. A song's id is "<list id>|<track id>".

    private fun folder(id: String, title: String, artworkKey: String? = null): MediaItem = MediaItem.Builder()
        .setMediaId(id)
        .setMediaMetadata(
            MediaMetadata.Builder()
                .setTitle(title)
                .setIsBrowsable(true)
                .setIsPlayable(false)
                .setArtworkUri(artworkKey?.let { CoverProvider.uri(this, it) })
                .build()
        )
        .build()

    private fun song(list: String, track: Track): MediaItem = MediaItem.Builder()
        .setMediaId("$list|${track.id}")
        .setMediaMetadata(
            MediaMetadata.Builder()
                .setTitle(track.title)
                .setArtist(track.artist)
                .setAlbumTitle(track.album)
                .setIsBrowsable(false)
                .setIsPlayable(true)
                .setArtworkUri(track.artworkKey?.let { CoverProvider.uri(this, it) })
                .build()
        )
        .build()

    private fun songsIn(list: String): List<Track> {
        val library = app.library
        val name = list.substringAfter(':')
        return when (list.substringBefore(':')) {
            "songs" -> library.defaultOrder
            "favourites" -> library.favourites
            "recent" -> library.recentlyPlayed
            "radio" -> app.radio.tracks(app.radio.favourites)
            "album" -> library.albums.firstOrNull { it.name == name }?.tracks.orEmpty()
            "artist" -> library.artists.firstOrNull { it.name == name }?.tracks.orEmpty()
            "playlist" -> library.playlist(name)?.let(library::tracksIn).orEmpty()
            "search" -> library.defaultOrder.matching(name)
            else -> emptyList()
        }
    }

    private fun children(id: String): List<MediaItem> {
        val library = app.library
        return when (id) {
            ROOT -> listOf(
                folder("favourites", "Favourites"),
                folder("playlists", "Playlists"),
                folder("albums", "Albums"),
                folder("artists", "Artists"),
                folder("songs", "Songs"),
                folder("recent", "Recently Played"),
                folder("radio", "Radio"),
            )
            "playlists" -> library.playlists.map { folder("playlist:${it.id}", it.name) }
            "albums" -> library.albums.map { folder("album:${it.name}", it.name, it.artworkKey) }
            "artists" -> library.artists.map { folder("artist:${it.name}", it.name, it.artworkKey) }
            else -> songsIn(id).map { song(id, it) }
        }
    }

    private fun item(id: String): MediaItem? = when {
        id == ROOT -> folder(ROOT, "Cadence")
        '|' in id -> songsIn(id.substringBeforeLast('|'))
            .firstOrNull { it.id == id.substringAfterLast('|') }
            ?.let { song(id.substringBeforeLast('|'), it) }
        else -> folder(id, id.substringAfter(':'))
    }

    private inner class Callback : MediaLibrarySession.Callback {
        override fun onConnect(
            session: MediaSession,
            controller: MediaSession.ControllerInfo,
        ): MediaSession.ConnectionResult {
            val commands = MediaSession.ConnectionResult.DEFAULT_SESSION_AND_LIBRARY_COMMANDS.buildUpon()
                .add(SKIP_BACK)
                .add(SKIP_FORWARD)
                .build()
            return MediaSession.ConnectionResult.AcceptedResultBuilder(session)
                .setAvailableSessionCommands(commands)
                .build()
        }

        override fun onCustomCommand(
            session: MediaSession,
            controller: MediaSession.ControllerInfo,
            customCommand: SessionCommand,
            args: Bundle,
        ): ListenableFuture<SessionResult> {
            when (customCommand.customAction) {
                SKIP_BACK.customAction -> player.skip(-10.0)
                SKIP_FORWARD.customAction -> player.skip(10.0)
            }
            return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
        }

        override fun onGetLibraryRoot(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            params: LibraryParams?,
        ): ListenableFuture<LibraryResult<MediaItem>> =
            Futures.immediateFuture(LibraryResult.ofItem(folder(ROOT, "Cadence"), params))

        override fun onGetItem(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            mediaId: String,
        ): ListenableFuture<LibraryResult<MediaItem>> = whenReady {
            item(mediaId)?.let { LibraryResult.ofItem(it, null) }
                ?: LibraryResult.ofError(SessionError.ERROR_BAD_VALUE)
        }

        override fun onGetChildren(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            parentId: String,
            page: Int,
            pageSize: Int,
            params: LibraryParams?,
        ): ListenableFuture<LibraryResult<ImmutableList<MediaItem>>> = whenReady {
            LibraryResult.ofItemList(slice(children(parentId), page, pageSize), params)
        }

        override fun onSearch(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            query: String,
            params: LibraryParams?,
        ): ListenableFuture<LibraryResult<Void>> = whenReady {
            session.notifySearchResultChanged(browser, query, songsIn("search:$query").size, params)
            LibraryResult.ofVoid()
        }

        override fun onGetSearchResult(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            query: String,
            page: Int,
            pageSize: Int,
            params: LibraryParams?,
        ): ListenableFuture<LibraryResult<ImmutableList<MediaItem>>> = whenReady {
            LibraryResult.ofItemList(slice(children("search:$query"), page, pageSize), params)
        }

        /** Android Auto chose a song, or someone asked for music by voice. */
        override fun onSetMediaItems(
            mediaSession: MediaSession,
            controller: MediaSession.ControllerInfo,
            mediaItems: List<MediaItem>,
            startIndex: Int,
            startPositionMs: Long,
        ): ListenableFuture<MediaSession.MediaItemsWithStartPosition> = whenReady {
            val request = mediaItems.firstOrNull()
            val query = request?.requestMetadata?.searchQuery
            val id = request?.mediaId.orEmpty()
            if (query != null) {
                val found = app.library.defaultOrder.matching(query)
                player.queueForSession(found.ifEmpty { app.library.defaultOrder }, null)
            } else {
                val tracks = songsIn(id.substringBeforeLast('|'))
                val start = tracks.firstOrNull { it.id == id.substringAfterLast('|') }
                player.queueForSession(tracks.ifEmpty { app.library.defaultOrder }, start)
            }
        }

        override fun onPlaybackResumption(
            mediaSession: MediaSession,
            controller: MediaSession.ControllerInfo,
        ): ListenableFuture<MediaSession.MediaItemsWithStartPosition> = whenReady {
            check(player.current != null) { "Nothing to resume" }
            player.sessionItems()
        }
    }

    private companion object {
        const val ROOT = "root"
        val SKIP_BACK = SessionCommand("cadence.SKIP_BACK", Bundle.EMPTY)
        val SKIP_FORWARD = SessionCommand("cadence.SKIP_FORWARD", Bundle.EMPTY)

        fun slice(items: List<MediaItem>, page: Int, size: Int): List<MediaItem> =
            items.drop((page.toLong() * size).coerceAtMost(items.size.toLong()).toInt()).take(size)
    }
}
