package com.sonance.musicplayer.player

import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.util.Log
import androidx.core.content.ContextCompat

class MusicPlaybackService : Service() {

    private var screenOffReceiver: BroadcastReceiver? = null
    private var wakeLock: PowerManager.WakeLock? = null

    override fun onCreate() {
        super.onCreate()
        PlaybackNotificationManager.ensureChannel(applicationContext)
        registerScreenOffReceiver()
    }

    private fun registerScreenOffReceiver() {
        if (screenOffReceiver != null) return
        screenOffReceiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) {
                if (intent?.action == Intent.ACTION_SCREEN_OFF) {
                    val pm = PlaybackManager.peekInstance() ?: return
                    if (pm.isPlaying.value && pm.currentTrack.value != null && pm.getPlayerSettings().lockScreenPlaying) {
                        try {
                            val lockIntent = Intent(this@MusicPlaybackService, LockScreenPlayerActivity::class.java).apply {
                                addFlags(
                                    Intent.FLAG_ACTIVITY_NEW_TASK or
                                        Intent.FLAG_ACTIVITY_SINGLE_TOP or
                                        Intent.FLAG_ACTIVITY_NO_USER_ACTION
                                )
                            }
                            startActivity(lockIntent)
                        } catch (t: Throwable) {
                            Log.w(TAG, "Lockscreen player launch skipped by system: ${t.message}")
                        }
                    }
                }
            }
        }
        try {
            ContextCompat.registerReceiver(
                this,
                screenOffReceiver,
                IntentFilter(Intent.ACTION_SCREEN_OFF),
                ContextCompat.RECEIVER_NOT_EXPORTED
            )
        } catch (t: Throwable) {
            Log.w(TAG, "Failed registering screenOffReceiver: ${t.message}")
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        PlaybackNotificationManager.ensureChannel(applicationContext)
        return when (intent?.action) {
            ACTION_STOP_SERVICE -> {
                stopForegroundSafely()
                stopSelf()
                START_NOT_STICKY
            }
            ACTION_START_SERVICE -> {
                promoteToForegroundSafely()
                START_NOT_STICKY
            }
            else -> {
                // Defensive contract compliance if restarted by the OS with null/unknown intent:
                // promote cleanly first so ForegroundServiceDidNotStartInTime / CannotPostForegroundServiceNotification never fire.
                val promoted = promoteToForegroundSafely()
                val playingNow = PlaybackManager.peekInstance()?.isPlaying?.value == true
                if (!playingNow && promoted) {
                    stopForegroundSafely()
                    stopSelf()
                }
                START_NOT_STICKY
            }
        }
    }

    private fun promoteToForegroundSafely(): Boolean {
        PlaybackNotificationManager.ensureChannel(applicationContext)
        val notification = try {
            PlaybackNotificationManager.cachedNotification
                ?: PlaybackNotificationManager.buildFallbackNotification(applicationContext)
        } catch (t: Throwable) {
            Log.e(TAG, "Error obtaining foreground notification", t)
            stopSelf()
            return false
        }
        return try {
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
            acquireWakeLockSafely()
            true
        } catch (t: Throwable) {
            isForegroundRunning = false
            releaseWakeLockSafely()
            Log.w(TAG, "Foreground promotion aborted cleanly: ${t.message}")
            try {
                stopSelf()
            } catch (_: Throwable) {}
            false
        }
    }

    private fun acquireWakeLockSafely() {
        try {
            val wl = wakeLock ?: run {
                val pm = getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return
                pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, WAKE_LOCK_TAG).apply {
                    setReferenceCounted(false)
                }.also { wakeLock = it }
            }
            if (!wl.isHeld) {
                wl.acquire(WAKE_LOCK_TIMEOUT_MS)
            }
        } catch (t: Throwable) {
            Log.w(TAG, "WakeLock acquire skipped safely: ${t.message}")
        }
    }

    private fun releaseWakeLockSafely() {
        try {
            val wl = wakeLock
            if (wl != null && wl.isHeld) {
                wl.release()
            }
        } catch (t: Throwable) {
            Log.w(TAG, "WakeLock release skipped safely: ${t.message}")
        }
    }

    private fun stopForegroundSafely() {
        isForegroundRunning = false
        releaseWakeLockSafely()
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
        releaseWakeLockSafely()
        wakeLock = null
        try {
            screenOffReceiver?.let { unregisterReceiver(it) }
        } catch (_: Throwable) {}
        screenOffReceiver = null
        super.onDestroy()
        Log.i(TAG, "MusicPlaybackService destroyed")
    }

    companion object {
        private const val TAG = "MusicPlaybackService"
        private const val WAKE_LOCK_TAG = "SonanceMusicPlayer::PlaybackWakeLock"
        private const val WAKE_LOCK_TIMEOUT_MS = 6L * 60L * 60L * 1000L
        const val ACTION_START_SERVICE = "com.sonance.musicplayer.ACTION_START_SERVICE"
        const val ACTION_STOP_SERVICE = "com.sonance.musicplayer.ACTION_STOP_SERVICE"

        @Volatile
        var isForegroundRunning: Boolean = false
            private set
    }
}
