package com.sachinth19.cadence

import android.content.ComponentName
import android.media.AudioManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture
import com.sachinth19.cadence.audio.PlaybackService
import com.sachinth19.cadence.ui.CadenceRoot

class MainActivity : ComponentActivity() {
    private var controller: ListenableFuture<MediaController>? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        volumeControlStream = AudioManager.STREAM_MUSIC
        setContent { CadenceRoot(application as CadenceApp) }
    }

    override fun onStart() {
        super.onStart()
        // Connecting starts the playback service, which shows the notification once music plays.
        val token = SessionToken(this, ComponentName(this, PlaybackService::class.java))
        controller = MediaController.Builder(this, token).buildAsync()
    }

    override fun onStop() {
        controller?.let { MediaController.releaseFuture(it) }
        controller = null
        (application as CadenceApp).library.flush()
        super.onStop()
    }
}
