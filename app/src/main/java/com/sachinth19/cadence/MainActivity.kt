package com.sachinth19.cadence

import android.media.AudioManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.sachinth19.cadence.ui.CadenceRoot

class MainActivity : ComponentActivity() {
    private val app get() = application as CadenceApp

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        volumeControlStream = AudioManager.STREAM_MUSIC
        setContent { CadenceRoot(app) }
    }

    override fun onStart() {
        super.onStart()
        app.connect()
        app.updater.checkIfDue()
    }

    override fun onStop() {
        app.disconnect()
        app.player.savePosition()
        app.library.flush()
        super.onStop()
    }
}
