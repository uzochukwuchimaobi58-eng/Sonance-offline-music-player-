package com.sonance.musicplayer.player

import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.util.Log

class MusicPlaybackService : Service() {

    override fun onCreate() {
        super.onCreate()
        PlaybackNotificationManager.ensureChannel(applicationContext)
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        PlaybackNotificationManager.ensureChannel(applicationContext)
        when (intent?.action) {
            ACTION_STOP_SERVICE -> {
                stopForegroundSafely()
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_START_SERVICE -> {
                promoteToForegroundSafely()
                return START_NOT_STICKY
            }
            else -> {
                // Defensive contract compliance if restarted by the OS with null/unknown intent:
                // promote cleanly first so ForegroundServiceDidNotStartInTime / CannotPostForegroundServiceNotification never fire.
                promoteToForegroundSafely()
                val playingNow = PlaybackManager.peekInstance()?.isPlaying?.value == true
                if (!playingNow) {
                    stopForegroundSafely()
                    stopSelf()
                }
                return START_NOT_STICKY
            }
        }
    }

    private fun promoteToForegroundSafely() {
        val notification = PlaybackNotificationManager.cachedNotification
            ?: PlaybackNotificationManager.buildFallbackNotification(applicationContext)
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(
                    PlaybackNotificationManager.NOTIFICATION_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
                )
            } else {
                startForeground(PlaybackNotificationManager.NOTIFICATION_ID, notification)
            }
            isForegroundRunning = true
        } catch (t: Throwable) {
            isForegroundRunning = false
            Log.e(TAG, "Error promoting MusicPlaybackService to foreground", t)
            stopSelf()
        }
    }

    private fun stopForegroundSafely() {
        isForegroundRunning = false
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                stopForeground(STOP_FOREGROUND_REMOVE)
            } else {
                @Suppress("DEPRECATION")
                stopForeground(true)
            }
        } catch (t: Throwable) {
            Log.w(TAG, "Error stopping foreground state", t)
        }
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        super.onTaskRemoved(rootIntent)
        val playingNow = PlaybackManager.peekInstance()?.isPlaying?.value == true
        if (!playingNow) {
            stopForegroundSafely()
            stopSelf()
        } else {
            Log.i(TAG, "App swiped away from recents while playing; continuing background playback.")
        }
    }

    override fun onDestroy() {
        isForegroundRunning = false
        super.onDestroy()
        Log.i(TAG, "MusicPlaybackService destroyed")
    }

    companion object {
        private const val TAG = "MusicPlaybackService"
        const val ACTION_START_SERVICE = "com.sonance.musicplayer.ACTION_START_SERVICE"
        const val ACTION_STOP_SERVICE = "com.sonance.musicplayer.ACTION_STOP_SERVICE"

        @Volatile
        var isForegroundRunning: Boolean = false
            private set
    }
}
