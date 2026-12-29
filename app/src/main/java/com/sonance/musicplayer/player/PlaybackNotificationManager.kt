package com.sonance.musicplayer.player

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.BitmapDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.support.v4.media.MediaMetadataCompat
import android.support.v4.media.session.MediaSessionCompat
import android.support.v4.media.session.PlaybackStateCompat
import android.util.Log
import android.util.Size
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import coil.imageLoader
import coil.request.ImageRequest
import coil.request.SuccessResult
import com.sonance.musicplayer.MainActivity
import com.sonance.musicplayer.R
import com.sonance.musicplayer.model.Track
import com.sonance.musicplayer.widget.SonanceMusicWidgetProvider
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class PlaybackNotificationManager(private val context: Context) {

    companion object {
        private const val TAG = "PlaybackNotification"
        const val CHANNEL_ID = "sonance_music_playback"
        const val NOTIFICATION_ID = 1001
        private const val ART_MAX_SIZE_PX = 192

        @Volatile
        var cachedNotification: Notification? = null
            private set

        @Volatile
        private var channelInitialized = false

        fun ensureChannel(context: Context) {
            if (channelInitialized) return
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                try {
                    val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
                    val channel = NotificationChannel(
                        CHANNEL_ID,
                        "Music Playback",
                        NotificationManager.IMPORTANCE_LOW
                    ).apply {
                        description = "Active music playback controls and media notification"
                        setShowBadge(false)
                        lockscreenVisibility = NotificationCompat.VISIBILITY_PUBLIC
                    }
                    nm.createNotificationChannel(channel)
                    channelInitialized = true
                } catch (t: Throwable) {
                    Log.w(TAG, "Channel creation warning: ${t.message}")
                }
            } else {
                channelInitialized = true
            }
        }

        fun buildFallbackNotification(context: Context): Notification {
            ensureChannel(context)
            return NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_notification_play)
                .setContentTitle("Playing Music")
                .setContentText("Music Player")
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setCategory(NotificationCompat.CATEGORY_TRANSPORT)
                .setPriority(NotificationCompat.PRIORITY_LOW)
                .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
                .build()
        }
    }

    private val appContext = context.applicationContext
    private val notificationManager: NotificationManager? =
        appContext.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager

    private val exceptionHandler = CoroutineExceptionHandler { _, throwable ->
        Log.e(TAG, "Notification coroutine error caught safely: ${throwable.message}", throwable)
    }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO + exceptionHandler)
    private val notifyLock = Any()
    private var notifyJob: Job? = null

    @Volatile
    private var mediaSession: MediaSessionCompat? = null

    @Volatile
    private var cachedArtTrackId: String? = null
    @Volatile
    private var cachedArtBitmap: Bitmap? = null

    private val openAppPendingIntent: PendingIntent by lazy {
        val openAppIntent = Intent(appContext, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        PendingIntent.getActivity(
            appContext,
            0,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private val favoritePendingIntent: PendingIntent by lazy {
        PendingIntent.getBroadcast(
            appContext,
            10,
            Intent(appContext, MediaNotificationReceiver::class.java).apply {
                action = MediaNotificationReceiver.ACTION_FAVORITE
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private val prevPendingIntent: PendingIntent by lazy {
        PendingIntent.getBroadcast(
            appContext,
            1,
            Intent(appContext, MediaNotificationReceiver::class.java).apply {
                action = MediaNotificationReceiver.ACTION_PREV
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private val playPausePendingIntent: PendingIntent by lazy {
        PendingIntent.getBroadcast(
            appContext,
            2,
            Intent(appContext, MediaNotificationReceiver::class.java).apply {
                action = MediaNotificationReceiver.ACTION_TOGGLE_PLAY
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private val nextPendingIntent: PendingIntent by lazy {
        PendingIntent.getBroadcast(
            appContext,
            3,
            Intent(appContext, MediaNotificationReceiver::class.java).apply {
                action = MediaNotificationReceiver.ACTION_NEXT
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private val closePendingIntent: PendingIntent by lazy {
        PendingIntent.getBroadcast(
            appContext,
            4,
            Intent(appContext, MediaNotificationReceiver::class.java).apply {
                action = MediaNotificationReceiver.ACTION_CLOSE
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun getOrInitMediaSession(): MediaSessionCompat? {
        mediaSession?.let { return it }
        return synchronized(this) {
            mediaSession ?: try {
                MediaSessionCompat(appContext, "SonanceMediaSession").apply {
                    isActive = true
                    setCallback(object : MediaSessionCompat.Callback() {
                        override fun onPlay() {
                            PlaybackManager.getInstance(appContext).resume()
                        }

                        override fun onPause() {
                            PlaybackManager.getInstance(appContext).pause()
                        }

                        override fun onSkipToNext() {
                            PlaybackManager.getInstance(appContext).skipToNext()
                        }

                        override fun onSkipToPrevious() {
                            PlaybackManager.getInstance(appContext).skipToPrevious()
                        }

                        override fun onSeekTo(pos: Long) {
                            PlaybackManager.getInstance(appContext).seekTo(pos)
                        }

                        override fun onStop() {
                            PlaybackManager.getInstance(appContext).stopPlaybackAndDismiss()
                        }

                        override fun onCustomAction(action: String?, extras: Bundle?) {
                            if (action == MediaNotificationReceiver.ACTION_FAVORITE) {
                                PlaybackManager.getInstance(appContext).toggleFavoriteCurrent()
                            }
                        }
                    })
                }.also { mediaSession = it }
            } catch (t: Throwable) {
                Log.e(TAG, "Error initializing MediaSession", t)
                null
            }
        }
    }

    fun updateNotification(
        track: Track?,
        isPlaying: Boolean,
        currentPosMs: Long = 0L,
        durationMs: Long = 0L
    ) {
        if (track == null) {
            cancelNotification()
            return
        }

        ensureChannel(appContext)
        val hasNotificationPermission = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                appContext,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }

        // Immediately post a lightweight/cached-art notification & promote ForegroundService
        // synchronously within any broadcast/media button exemption window before async art fetch.
        val quickArt = if (cachedArtTrackId == track.id) ensureSoftwareBitmap(cachedArtBitmap) else null
        try {
            buildAndPostNotification(
                track = track,
                isPlaying = isPlaying,
                currentPosMs = currentPosMs,
                durationMs = durationMs,
                artBitmap = quickArt,
                hasNotificationPermission = hasNotificationPermission,
                updateWidgets = false
            )
        } catch (t: Throwable) {
            Log.w(TAG, "Immediate notification sync warning: ${t.message}")
        }

        synchronized(notifyLock) {
            notifyJob?.cancel()
            notifyJob = scope.launch {
                val artBitmap = loadAlbumArtBitmap(track)

                withContext(Dispatchers.Main) {
                    try {
                        buildAndPostNotification(
                            track = track,
                            isPlaying = isPlaying,
                            currentPosMs = currentPosMs,
                            durationMs = durationMs,
                            artBitmap = artBitmap,
                            hasNotificationPermission = hasNotificationPermission,
                            updateWidgets = true
                        )
                    } catch (t: Throwable) {
                        Log.e(TAG, "Error posting notification", t)
                    }
                }
            }
        }
    }

    private fun ensureForegroundServiceStarted() {
        if (MusicPlaybackService.isForegroundRunning) return
        try {
            val serviceIntent = Intent(appContext, MusicPlaybackService::class.java).apply {
                action = MusicPlaybackService.ACTION_START_SERVICE
            }
            ContextCompat.startForegroundService(appContext, serviceIntent)
        } catch (t: Throwable) {
            Log.w(TAG, "Could not start foreground service cleanly: ${t.message}")
        }
    }

    private fun buildAndPostNotification(
        track: Track,
        isPlaying: Boolean,
        currentPosMs: Long,
        durationMs: Long,
        artBitmap: Bitmap?,
        hasNotificationPermission: Boolean,
        updateWidgets: Boolean = true
    ) {
        ensureChannel(appContext)
        val session = getOrInitMediaSession() ?: return

        val safeDuration = when {
            durationMs > 0L -> durationMs
            track.duration > 0L -> track.duration * 1000L
            else -> 0L
        }
        val safePos = if (safeDuration > 0L) currentPosMs.coerceIn(0L, safeDuration) else currentPosMs.coerceAtLeast(0L)

        // 1. Update MediaSession Metadata (single ALBUM_ART bitmap keeps Binder IPC well below 1 MB)
        val metadataBuilder = MediaMetadataCompat.Builder()
            .putString(MediaMetadataCompat.METADATA_KEY_TITLE, track.title)
            .putString(MediaMetadataCompat.METADATA_KEY_ARTIST, if (track.artist == "<unknown>") "Unknown Artist" else track.artist)
            .putString(MediaMetadataCompat.METADATA_KEY_ALBUM, track.album)
        if (safeDuration > 0L) {
            metadataBuilder.putLong(MediaMetadataCompat.METADATA_KEY_DURATION, safeDuration)
        }

        val safeArt = ensureSoftwareBitmap(artBitmap)
        if (safeArt != null) {
            metadataBuilder.putBitmap(MediaMetadataCompat.METADATA_KEY_ALBUM_ART, safeArt)
        }
        try {
            session.setMetadata(metadataBuilder.build())
        } catch (t: Throwable) {
            Log.w(TAG, "Metadata update warning: ${t.message}")
        }

        // 2. Update PlaybackStateCompat with actions including SEEK_TO and STOP
        val stateActions = PlaybackStateCompat.ACTION_PLAY or
                PlaybackStateCompat.ACTION_PAUSE or
                PlaybackStateCompat.ACTION_PLAY_PAUSE or
                PlaybackStateCompat.ACTION_SKIP_TO_NEXT or
                PlaybackStateCompat.ACTION_SKIP_TO_PREVIOUS or
                PlaybackStateCompat.ACTION_SEEK_TO or
                PlaybackStateCompat.ACTION_STOP

        val state = if (isPlaying) PlaybackStateCompat.STATE_PLAYING else PlaybackStateCompat.STATE_PAUSED
        val effectiveSpeed = if (isPlaying) 1.0f else 0f
        val stateBuilder = PlaybackStateCompat.Builder()
            .setActions(stateActions)
            .setState(state, safePos, effectiveSpeed, android.os.SystemClock.elapsedRealtime())

        val favIconRes = if (track.isFavorite) R.drawable.ic_notification_heart else R.drawable.ic_notification_heart_outline
        val customFavAction = PlaybackStateCompat.CustomAction.Builder(
            MediaNotificationReceiver.ACTION_FAVORITE,
            "Favorite",
            favIconRes
        ).build()
        stateBuilder.addCustomAction(customFavAction)

        try {
            session.setPlaybackState(stateBuilder.build())
        } catch (t: Throwable) {
            Log.w(TAG, "PlaybackState update warning: ${t.message}")
        }

        // 3. MediaStyle layout with cached PendingIntents
        val mediaStyle = androidx.media.app.NotificationCompat.MediaStyle()
            .setMediaSession(session.sessionToken)
            .setShowActionsInCompactView(1, 2, 3)
            .setShowCancelButton(true)
            .setCancelButtonIntent(closePendingIntent)

        val artistText = if (track.artist.isBlank() || track.artist == "<unknown>") "Unknown Artist" else track.artist
        val playPauseIcon = if (isPlaying) R.drawable.ic_notification_pause else R.drawable.ic_notification_play
        val playPauseTitle = if (isPlaying) "Pause" else "Play"

        val notification = NotificationCompat.Builder(appContext, CHANNEL_ID)
            .setStyle(mediaStyle)
            .setSmallIcon(R.drawable.ic_notification_play)
            .setContentTitle(track.title)
            .setContentText(artistText)
            .setSubText(track.album.ifBlank { "Music Player" })
            .setContentIntent(openAppPendingIntent)
            .setDeleteIntent(closePendingIntent)
            .setOngoing(isPlaying)
            .setOnlyAlertOnce(true)
            .setCategory(NotificationCompat.CATEGORY_TRANSPORT)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .apply {
                if (safeArt != null && !safeArt.isRecycled) {
                    setLargeIcon(safeArt)
                }
            }
            .addAction(favIconRes, "Favorite", favoritePendingIntent)
            .addAction(R.drawable.ic_notification_prev, "Previous", prevPendingIntent)
            .addAction(playPauseIcon, playPauseTitle, playPausePendingIntent)
            .addAction(R.drawable.ic_notification_next, "Next", nextPendingIntent)
            .addAction(R.drawable.ic_notification_close, "Close", closePendingIntent)
            .build()

        cachedNotification = notification

        if (isPlaying) {
            ensureForegroundServiceStarted()
        }

        if (hasNotificationPermission) {
            try {
                notificationManager?.notify(NOTIFICATION_ID, notification)
            } catch (t: Throwable) {
                Log.w(TAG, "Could not post notification: ${t.message}")
            }
        }
        if (updateWidgets) {
            val progressPct = if (safeDuration > 0L) ((safePos * 100L) / safeDuration).toInt().coerceIn(0, 100) else 0
            try {
                SonanceMusicWidgetProvider.updateWidgets(
                    context = appContext,
                    title = track.title,
                    artist = track.artist,
                    isPlaying = isPlaying,
                    isFavorite = track.isFavorite,
                    progressPercent = progressPct,
                    artBitmap = safeArt,
                    track = track
                )
            } catch (t: Throwable) {
                Log.w(TAG, "Widget update skipped safely: ${t.message}")
            }
        }
    }

    private fun ensureSoftwareBitmap(source: Bitmap?): Bitmap? {
        if (source == null || source.isRecycled || source.width <= 0 || source.height <= 0) return null
        val config = source.config
        val needsCopy = config == null ||
            (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && config == Bitmap.Config.HARDWARE)
        if (!needsCopy) return source
        return try {
            source.copy(Bitmap.Config.ARGB_8888, false)
        } catch (t: Throwable) {
            Log.w(TAG, "Failed converting bitmap config to software ARGB_8888: ${t.message}")
            null
        }
    }

    private suspend fun loadAlbumArtBitmap(track: Track): Bitmap? {
        val cached = cachedArtBitmap
        if (cachedArtTrackId == track.id && cached != null && !cached.isRecycled) {
            return ensureSoftwareBitmap(cached)
        }
        return try {
            var resolved: Bitmap? = null

            // 1. Try MediaStore track thumbnail on Android Q+ (loadThumbnail often returns HARDWARE config)
            if (track.url.startsWith("content://") && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                try {
                    val bmp = appContext.contentResolver.loadThumbnail(
                        Uri.parse(track.url),
                        Size(ART_MAX_SIZE_PX, ART_MAX_SIZE_PX),
                        null
                    )
                    resolved = downscaleIfLarge(bmp)
                } catch (_: Throwable) {}
            }

            // 2. Try coverArt / URI via Coil ImageLoader (handles downsampling & caching safely)
            val artUri = track.coverArt.trim()
            if (resolved == null && artUri.isNotEmpty() && artUri != "null") {
                try {
                    val request = ImageRequest.Builder(appContext)
                        .data(artUri)
                        .size(ART_MAX_SIZE_PX, ART_MAX_SIZE_PX)
                        .allowHardware(false)
                        .build()
                    val result = appContext.imageLoader.execute(request)
                    val drawable = (result as? SuccessResult)?.drawable
                    val bmp = (drawable as? BitmapDrawable)?.bitmap
                    if (bmp != null && !bmp.isRecycled) {
                        resolved = downscaleIfLarge(bmp)
                    }
                } catch (_: Throwable) {}
            }

            // 3. Fallback lightweight placeholder art
            val finalArt = ensureSoftwareBitmap(resolved) ?: generatePlaceholderArt(track.title)
            cachedArtTrackId = track.id
            cachedArtBitmap = finalArt
            finalArt
        } catch (_: Throwable) {
            null
        }
    }

    private fun downscaleIfLarge(source: Bitmap): Bitmap? {
        val softwareSource = ensureSoftwareBitmap(source) ?: return null
        if (softwareSource.width <= ART_MAX_SIZE_PX && softwareSource.height <= ART_MAX_SIZE_PX) {
            return softwareSource
        }
        val ratio = minOf(
            ART_MAX_SIZE_PX.toFloat() / softwareSource.width.coerceAtLeast(1),
            ART_MAX_SIZE_PX.toFloat() / softwareSource.height.coerceAtLeast(1)
        )
        val w = (softwareSource.width * ratio).toInt().coerceAtLeast(1)
        val h = (softwareSource.height * ratio).toInt().coerceAtLeast(1)
        return try {
            Bitmap.createScaledBitmap(softwareSource, w, h, true)
        } catch (t: Throwable) {
            Log.w(TAG, "downscaleIfLarge fallback: ${t.message}")
            softwareSource
        }
    }

    private fun generatePlaceholderArt(title: String): Bitmap {
        val size = ART_MAX_SIZE_PX
        val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.RGB_565)
        val canvas = Canvas(bitmap)

        val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.parseColor("#26262b")
        }
        canvas.drawRect(0f, 0f, size.toFloat(), size.toFloat(), paint)

        paint.color = android.graphics.Color.parseColor("#38bdf8")
        canvas.drawCircle(size / 2f, size / 2f, size * 0.28f, paint)

        paint.color = android.graphics.Color.WHITE
        paint.textSize = size * 0.22f
        paint.textAlign = android.graphics.Paint.Align.CENTER
        paint.typeface = android.graphics.Typeface.DEFAULT_BOLD
        val initial = title.firstOrNull()?.uppercase() ?: "♪"
        val yPos = (size / 2f) - ((paint.descent() + paint.ascent()) / 2)
        canvas.drawText(initial, size / 2f, yPos, paint)

        return bitmap
    }

    fun cancelNotification() {
        synchronized(notifyLock) {
            notifyJob?.cancel()
            notifyJob = null
        }
        cachedNotification = null
        try {
            notificationManager?.cancel(NOTIFICATION_ID)
        } catch (_: Throwable) {}

        if (MusicPlaybackService.isForegroundRunning) {
            try {
                appContext.stopService(Intent(appContext, MusicPlaybackService::class.java))
            } catch (_: Throwable) {}
        }
        try {
            SonanceMusicWidgetProvider.updateWidgets(
                appContext,
                PlaybackManager.peekInstance()?.currentTrack?.value?.title,
                PlaybackManager.peekInstance()?.currentTrack?.value?.artist,
                false
            )
        } catch (_: Throwable) {}
    }

    fun release() {
        cancelNotification()
        try {
            mediaSession?.isActive = false
            mediaSession?.release()
            mediaSession = null
        } catch (_: Throwable) {}
    }
}
