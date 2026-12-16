package com.sachinth19.cadence.extras

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.sachinth19.cadence.CadenceApp
import com.sachinth19.cadence.MainActivity
import com.sachinth19.cadence.R

/** Home screen widget with the current song and playback buttons. */
class PlayerWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        val app = context.applicationContext as CadenceApp
        app.whenReady { update(app) }
    }

    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext as CadenceApp
        when (intent.action) {
            PREVIOUS, TOGGLE, NEXT -> {
                // Starts the playback service, which keeps the music going after this returns.
                app.connect()
                app.whenReady {
                    when (intent.action) {
                        PREVIOUS -> app.player.previous()
                        NEXT -> app.player.next()
                        else -> app.toggle()
                    }
                }
            }
            else -> super.onReceive(context, intent)
        }
    }

    companion object {
        private const val PREVIOUS = "com.sachinth19.cadence.PREVIOUS"
        private const val TOGGLE = "com.sachinth19.cadence.TOGGLE"
        private const val NEXT = "com.sachinth19.cadence.NEXT"

        fun update(app: CadenceApp) {
            val manager = AppWidgetManager.getInstance(app) ?: return
            val ids = manager.getAppWidgetIds(ComponentName(app, PlayerWidget::class.java))
            if (ids.isEmpty()) return
            val track = app.player.current
            val views = RemoteViews(app.packageName, R.layout.widget_player)
            views.setTextViewText(R.id.title, track?.title ?: "Cadence")
            views.setTextViewText(R.id.artist, track?.artist ?: "Tap to open")
            val cover = track?.artworkKey?.let { app.artwork.load(it, 200) }
            if (cover != null) views.setImageViewBitmap(R.id.cover, cover)
            else views.setImageViewResource(R.id.cover, R.drawable.widget_note)
            views.setImageViewResource(R.id.toggle, if (app.player.isPlaying) R.drawable.widget_pause else R.drawable.widget_play)
            views.setContentDescription(R.id.toggle, if (app.player.isPlaying) "Pause" else "Play")

            fun action(name: String) = PendingIntent.getBroadcast(
                app, 0, Intent(app, PlayerWidget::class.java).setAction(name), PendingIntent.FLAG_IMMUTABLE,
            )
            views.setOnClickPendingIntent(R.id.previous, action(PREVIOUS))
            views.setOnClickPendingIntent(R.id.toggle, action(TOGGLE))
            views.setOnClickPendingIntent(R.id.next, action(NEXT))
            val open = PendingIntent.getActivity(app, 0, Intent(app, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
            views.setOnClickPendingIntent(R.id.widget, open)
            manager.updateAppWidget(ids, views)
        }
    }
}
