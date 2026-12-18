package com.sonance.musicplayer.player

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.sonance.musicplayer.data.MusicRepository
import com.sonance.musicplayer.widget.SonanceMusicWidgetProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class MediaNotificationReceiver : BroadcastReceiver() {

    companion object {
        const val ACTION_PREV = "com.sonance.musicplayer.ACTION_PREV"
        const val ACTION_TOGGLE_PLAY = "com.sonance.musicplayer.ACTION_TOGGLE_PLAY"
        const val ACTION_NEXT = "com.sonance.musicplayer.ACTION_NEXT"
        const val ACTION_FAVORITE = "com.sonance.musicplayer.ACTION_FAVORITE"
        const val ACTION_TOGGLE_SHUFFLE = "com.sonance.musicplayer.ACTION_TOGGLE_SHUFFLE"
        const val ACTION_CYCLE_REPEAT = "com.sonance.musicplayer.ACTION_CYCLE_REPEAT"
        const val ACTION_CLOSE = "com.sonance.musicplayer.ACTION_CLOSE"

        private val receiverScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    }

    override fun onReceive(context: Context?, intent: Intent?) {
        if (context == null || intent == null) return
        val action = intent.action ?: return
        val appContext = context.applicationContext
        PlaybackNotificationManager.ensureChannel(appContext)

        val repo = MusicRepository.getInstance(appContext)
        val playbackManager = PlaybackManager.getInstance(appContext, repo)

        if (playbackManager.currentTrack.value == null && repo.tracks.value.isEmpty() && action != ACTION_CLOSE) {
            val pendingResult = try {
                goAsync()
            } catch (_: Throwable) {
                null
            }
            receiverScope.launch {
                try {
                    repo.awaitInitialLoad(1500L)
                    dispatchAction(appContext, repo, playbackManager, action)
                } catch (t: Throwable) {
                    android.util.Log.w("MediaNotifReceiver", "Async broadcast error: ${t.message}")
                } finally {
                    try {
                        pendingResult?.finish()
                    } catch (_: Throwable) {}
                }
            }
            return
        }

        try {
            dispatchAction(appContext, repo, playbackManager, action)
        } catch (t: Throwable) {
            android.util.Log.w("MediaNotifReceiver", "Ignored broadcast error: ${t.message}")
        }
    }

    private fun dispatchAction(
        appContext: Context,
        repo: MusicRepository,
        playbackManager: PlaybackManager,
        action: String
    ) {
        if (playbackManager.currentTrack.value == null && repo.tracks.value.isNotEmpty()) {
            playbackManager.restoreLastPlaybackState(repo.tracks.value)
        }
        when (action) {
            ACTION_PREV -> playbackManager.skipToPrevious()
            ACTION_TOGGLE_PLAY -> playbackManager.togglePlayPause()
            ACTION_NEXT -> playbackManager.skipToNext()
            ACTION_FAVORITE -> playbackManager.toggleFavoriteCurrent()
            ACTION_TOGGLE_SHUFFLE -> playbackManager.toggleShuffle()
            ACTION_CYCLE_REPEAT -> playbackManager.cycleRepeatMode()
            ACTION_CLOSE -> playbackManager.stopPlaybackAndDismiss()
        }
        if (SonanceMusicWidgetProvider.hasAnyPinnedWidgets(appContext)) {
            SonanceMusicWidgetProvider.updateFromPlaybackManager(appContext, playbackManager)
        }
    }
}
