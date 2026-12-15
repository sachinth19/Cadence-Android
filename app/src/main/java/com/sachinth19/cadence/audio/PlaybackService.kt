package com.sachinth19.cadence.audio

import android.app.PendingIntent
import android.content.Intent
import android.os.Bundle
import androidx.media3.session.CommandButton
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionResult
import com.google.common.collect.ImmutableList
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import com.sachinth19.cadence.CadenceApp
import com.sachinth19.cadence.MainActivity

/** Keeps music playing in the background and provides notification, lock screen and headset controls. */
class PlaybackService : MediaSessionService() {
    private var session: MediaSession? = null

    private val player get() = (application as CadenceApp).player

    override fun onCreate() {
        super.onCreate()
        val open = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE,
        )
        session = MediaSession.Builder(this, player.exo)
            .setSessionActivity(open)
            .setCallback(Callback())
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

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = session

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

    private inner class Callback : MediaSession.Callback {
        override fun onConnect(
            session: MediaSession,
            controller: MediaSession.ControllerInfo,
        ): MediaSession.ConnectionResult {
            val commands = MediaSession.ConnectionResult.DEFAULT_SESSION_COMMANDS.buildUpon()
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
    }

    private companion object {
        val SKIP_BACK = SessionCommand("cadence.SKIP_BACK", Bundle.EMPTY)
        val SKIP_FORWARD = SessionCommand("cadence.SKIP_FORWARD", Bundle.EMPTY)
    }
}
