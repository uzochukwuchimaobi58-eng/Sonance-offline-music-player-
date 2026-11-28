package com.sonance.musicplayer.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.sonance.musicplayer.MainActivity
import com.sonance.musicplayer.R
import com.sonance.musicplayer.player.MediaNotificationReceiver
import com.sonance.musicplayer.player.PlaybackManager

class SonanceMusicWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        val pm = PlaybackManager.peekInstance()
        val track = pm?.currentTrack?.value
        val isPlaying = pm?.isPlaying?.value ?: false

        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val title = track?.title?.takeIf { it.isNotBlank() }
            ?: prefs.getString(KEY_TITLE, null)
            ?: "Tap to play music"
        val artist = track?.artist?.takeIf { it.isNotBlank() && it != "<unknown>" }
            ?: prefs.getString(KEY_ARTIST, null)
            ?: "Offline Hi-Fi & Equalizer"

        for (appWidgetId in appWidgetIds) {
            updateSingleWidget(context, appWidgetManager, appWidgetId, title, artist, isPlaying)
        }
    }

    companion object {
        private const val PREFS_NAME = "sonance_widget_state"
        private const val KEY_TITLE = "title"
        private const val KEY_ARTIST = "artist"

        fun updateWidgets(
            context: Context,
            title: String?,
            artist: String?,
            isPlaying: Boolean
        ) {
            val appContext = context.applicationContext
            val cleanTitle = title?.takeIf { it.isNotBlank() } ?: "Tap to play music"
            val cleanArtist = artist?.takeIf { it.isNotBlank() && it != "<unknown>" }
                ?: "Offline Hi-Fi & Equalizer"

            if (!title.isNullOrBlank()) {
                appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                    .edit()
                    .putString(KEY_TITLE, cleanTitle)
                    .putString(KEY_ARTIST, cleanArtist)
                    .apply()
            }

            try {
                val manager = AppWidgetManager.getInstance(appContext)
                val component = ComponentName(appContext, SonanceMusicWidgetProvider::class.java)
                val ids = manager.getAppWidgetIds(component)
                if (ids.isEmpty()) return
                for (id in ids) {
                    updateSingleWidget(appContext, manager, id, cleanTitle, cleanArtist, isPlaying)
                }
            } catch (_: Throwable) {}
        }

        private fun updateSingleWidget(
            context: Context,
            manager: AppWidgetManager,
            appWidgetId: Int,
            title: String,
            artist: String,
            isPlaying: Boolean
        ) {
            val views = RemoteViews(context.packageName, R.layout.widget_sonance_player)
            views.setTextViewText(R.id.widget_track_title, title)
            views.setTextViewText(R.id.widget_track_artist, artist)
            views.setImageViewResource(
                R.id.widget_btn_play_pause,
                if (isPlaying) R.drawable.ic_notification_pause else R.drawable.ic_notification_play
            )

            val openAppIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            val openAppPi = PendingIntent.getActivity(
                context,
                100,
                openAppIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.widget_open_area_art, openAppPi)
            views.setOnClickPendingIntent(R.id.widget_open_area_text, openAppPi)

            views.setOnClickPendingIntent(
                R.id.widget_btn_prev,
                buildBroadcastPendingIntent(context, 101, MediaNotificationReceiver.ACTION_PREV)
            )
            views.setOnClickPendingIntent(
                R.id.widget_btn_play_pause,
                buildBroadcastPendingIntent(context, 102, MediaNotificationReceiver.ACTION_TOGGLE_PLAY)
            )
            views.setOnClickPendingIntent(
                R.id.widget_btn_next,
                buildBroadcastPendingIntent(context, 103, MediaNotificationReceiver.ACTION_NEXT)
            )

            manager.updateAppWidget(appWidgetId, views)
        }

        private fun buildBroadcastPendingIntent(
            context: Context,
            requestCode: Int,
            actionName: String
        ): PendingIntent {
            val intent = Intent(context, MediaNotificationReceiver::class.java).apply {
                action = actionName
            }
            return PendingIntent.getBroadcast(
                context,
                requestCode,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        }
    }
}
