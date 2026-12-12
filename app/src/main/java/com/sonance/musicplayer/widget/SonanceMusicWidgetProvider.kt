package com.sonance.musicplayer.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.drawable.BitmapDrawable
import android.net.Uri
import android.os.Build
import android.util.Size
import android.view.View
import android.widget.RemoteViews
import coil.imageLoader
import coil.request.ImageRequest
import coil.request.SuccessResult
import com.sonance.musicplayer.MainActivity
import com.sonance.musicplayer.R
import com.sonance.musicplayer.model.RepeatMode
import com.sonance.musicplayer.model.Track
import com.sonance.musicplayer.player.MediaNotificationReceiver
import com.sonance.musicplayer.player.PlaybackManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

enum class WidgetStyleId(
    val id: String,
    val title: String,
    val gridSize: String,
    val description: String,
    val layoutRes: Int,
    val providerClass: Class<out AppWidgetProvider>,
    val isLightTheme: Boolean = false,
    val isDarkPlayIcon: Boolean = true,
    val isCircularArt: Boolean = false,
    val hasProgressBar: Boolean = false,
    val hasFavorite: Boolean = false,
    val hasShuffleRepeat: Boolean = false,
    val hasEqualizerBtn: Boolean = false,
    val hasLyricsBtn: Boolean = false,
    val accentHex: Long,
    val isProOnly: Boolean = false
) {
    CLASSIC_PILL(
        id = "classic_pill",
        title = "Classic Pill",
        gridSize = "4×1",
        description = "Frosted dark capsule bar with album art & instant controls",
        layoutRes = R.layout.widget_sonance_player,
        providerClass = SonanceMusicWidgetProvider::class.java,
        isLightTheme = false,
        isDarkPlayIcon = true,
        isCircularArt = false,
        accentHex = 0xFF00A3FF
    ),
    GLASS_DECK(
        id = "glass_deck",
        title = "Vibrant Glass Deck",
        gridSize = "4×2",
        description = "Indigo glass card with progress bar, favorite, shuffle & repeat",
        layoutRes = R.layout.widget_glass_deck,
        providerClass = WidgetGlassDeckProvider::class.java,
        isLightTheme = false,
        isDarkPlayIcon = true,
        isCircularArt = false,
        hasProgressBar = true,
        hasFavorite = true,
        hasShuffleRepeat = true,
        accentHex = 0xFFA855F7
    ),
    VINYL_TURNTABLE(
        id = "vinyl_turntable",
        title = "Vinyl Turntable",
        gridSize = "2×2",
        description = "Spinning vinyl disc frame with circular artwork & transport",
        layoutRes = R.layout.widget_vinyl_turntable,
        providerClass = WidgetVinylProvider::class.java,
        isLightTheme = false,
        isDarkPlayIcon = true,
        isCircularArt = true,
        accentHex = 0xFFE2E8F0
    ),
    NEON_CYAN(
        id = "neon_cyan",
        title = "Neon Cyan Studio",
        gridSize = "4×2",
        description = "High-contrast studio deck with Equalizer shortcut & progress",
        layoutRes = R.layout.widget_neon_cyan,
        providerClass = WidgetNeonCyanProvider::class.java,
        isLightTheme = false,
        isDarkPlayIcon = true,
        isCircularArt = false,
        hasProgressBar = true,
        hasShuffleRepeat = true,
        hasEqualizerBtn = true,
        accentHex = 0xFF06B6D4
    ),
    MINIMAL_LIGHT(
        id = "minimal_light",
        title = "Minimal White",
        gridSize = "4×1",
        description = "Crisp editorial white bar tailored for light home screens",
        layoutRes = R.layout.widget_minimal_light,
        providerClass = WidgetMinimalLightProvider::class.java,
        isLightTheme = true,
        isDarkPlayIcon = false,
        isCircularArt = false,
        accentHex = 0xFF0F172A
    ),
    GOLD_LUXE(
        id = "gold_luxe",
        title = "24K Gold Luxe",
        gridSize = "4×2",
        description = "Obsidian & gold flagship card with full transport & EQ link",
        layoutRes = R.layout.widget_gold_luxe,
        providerClass = WidgetGoldLuxeProvider::class.java,
        isLightTheme = false,
        isDarkPlayIcon = true,
        isCircularArt = false,
        hasProgressBar = true,
        hasFavorite = true,
        hasShuffleRepeat = true,
        hasEqualizerBtn = true,
        accentHex = 0xFFF59E0B
    ),
    SQUARE_MINI(
        id = "square_mini",
        title = "Square Album Cover",
        gridSize = "2×2",
        description = "Full-bleed artwork tile with bottom gradient playback overlay",
        layoutRes = R.layout.widget_square_mini,
        providerClass = WidgetSquareMiniProvider::class.java,
        isLightTheme = false,
        isDarkPlayIcon = true,
        isCircularArt = false,
        accentHex = 0xFFFFFFFF
    ),
    WAVEFORM_STRIP(
        id = "waveform_strip",
        title = "Emerald Studio Bar",
        gridSize = "4×1",
        description = "Compact emerald strip with quick Equalizer access",
        layoutRes = R.layout.widget_waveform_strip,
        providerClass = WidgetWaveformProvider::class.java,
        isLightTheme = false,
        isDarkPlayIcon = true,
        isCircularArt = false,
        hasEqualizerBtn = true,
        accentHex = 0xFF10B981
    ),
    SUNSET_CARD(
        id = "sunset_card",
        title = "Sunset Coral Vibes",
        gridSize = "4×2",
        description = "Warm sunset coral gradient card with favorite & Lyrics link",
        layoutRes = R.layout.widget_sunset_card,
        providerClass = WidgetSunsetCardProvider::class.java,
        isLightTheme = false,
        isDarkPlayIcon = true,
        isCircularArt = false,
        hasProgressBar = true,
        hasFavorite = true,
        hasShuffleRepeat = true,
        hasLyricsBtn = true,
        accentHex = 0xFFFB7185
    ),
    AMOLED_BLACK(
        id = "amoled_black",
        title = "AMOLED Pure Black",
        gridSize = "4×2",
        description = "True OLED black player with emerald glow & full controls",
        layoutRes = R.layout.widget_amoled_black,
        providerClass = WidgetAmoledBlackProvider::class.java,
        isLightTheme = false,
        isDarkPlayIcon = true,
        isCircularArt = false,
        hasProgressBar = true,
        hasFavorite = true,
        hasShuffleRepeat = true,
        accentHex = 0xFF22C55E
    ),
    TITANIUM_PRO_DECK(
        id = "titanium_pro_deck",
        title = "Titanium Pro Deck",
        gridSize = "4×2",
        description = "Brushed obsidian-sapphire flagship deck with EQ shortcut & progress",
        layoutRes = R.layout.widget_titanium_pro_deck,
        providerClass = WidgetTitaniumProProvider::class.java,
        isLightTheme = false,
        isDarkPlayIcon = true,
        isCircularArt = false,
        hasProgressBar = true,
        hasFavorite = true,
        hasShuffleRepeat = true,
        hasEqualizerBtn = true,
        accentHex = 0xFF38BDF8,
        isProOnly = true
    ),
    AURORA_GLASS_BAR(
        id = "aurora_glass_bar",
        title = "Aurora Glass Capsule",
        gridSize = "4×1",
        description = "Iridescent northern-lights glass bar with Lyrics & EQ shortcuts",
        layoutRes = R.layout.widget_aurora_glass_bar,
        providerClass = WidgetAuroraGlassProvider::class.java,
        isLightTheme = false,
        isDarkPlayIcon = true,
        isCircularArt = false,
        hasEqualizerBtn = true,
        hasLyricsBtn = true,
        accentHex = 0xFF2DD4BF,
        isProOnly = true
    ),
    CRYSTAL_LYRIC_CARD(
        id = "crystal_lyric_card",
        title = "Crystal Lyric Studio",
        gridSize = "4×2",
        description = "Frosted amethyst card with direct Lyrics launcher & full transport",
        layoutRes = R.layout.widget_crystal_lyric_card,
        providerClass = WidgetCrystalLyricProvider::class.java,
        isLightTheme = false,
        isDarkPlayIcon = true,
        isCircularArt = false,
        hasProgressBar = true,
        hasFavorite = true,
        hasShuffleRepeat = true,
        hasLyricsBtn = true,
        accentHex = 0xFFC084FC,
        isProOnly = true
    ),
    ROYAL_RUBY_VINYL(
        id = "royal_ruby_vinyl",
        title = "Royal Ruby Vinyl",
        gridSize = "2×2",
        description = "Velvet crimson studio turntable with circular art & ruby rim",
        layoutRes = R.layout.widget_royal_ruby_vinyl,
        providerClass = WidgetRoyalRubyProvider::class.java,
        isLightTheme = false,
        isDarkPlayIcon = true,
        isCircularArt = true,
        accentHex = 0xFFFB7185,
        isProOnly = true
    ),
    STUDIO_PRO_MASTER(
        id = "studio_pro_master",
        title = "Studio Master Console",
        gridSize = "4×2",
        description = "Champagne-bronze console with EQ, Lyrics, Favorite & full controls",
        layoutRes = R.layout.widget_studio_pro_master,
        providerClass = WidgetStudioMasterProvider::class.java,
        isLightTheme = false,
        isDarkPlayIcon = true,
        isCircularArt = false,
        hasProgressBar = true,
        hasFavorite = true,
        hasShuffleRepeat = true,
        hasEqualizerBtn = true,
        hasLyricsBtn = true,
        accentHex = 0xFFFBBF24,
        isProOnly = true
    )
}

class SonanceMusicWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        updateProviderWidgets(context, appWidgetManager, appWidgetIds, WidgetStyleId.CLASSIC_PILL)
    }

    companion object {
        private const val PREFS_NAME = "sonance_widget_state"
        private const val KEY_TITLE = "title"
        private const val KEY_ARTIST = "artist"
        private const val KEY_FAVORITE = "favorite"
        private const val KEY_SHUFFLE = "shuffle"
        private const val KEY_REPEAT = "repeat"
        private const val KEY_PROGRESS = "progress"
        const val EXTRA_WIDGET_SECTION = "extra_widget_section"
        const val SECTION_PLAYER = "player"
        const val SECTION_EQUALIZER = "equalizer"
        const val SECTION_LYRICS = "lyrics"

        private val widgetScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

        @Volatile
        private var cachedArtKey: String? = null
        @Volatile
        private var cachedSquareBitmap: Bitmap? = null
        @Volatile
        private var cachedCircleBitmap: Bitmap? = null

        fun hasAnyPinnedWidgets(context: Context): Boolean {
            return try {
                val appContext = context.applicationContext
                val manager = AppWidgetManager.getInstance(appContext)
                WidgetStyleId.entries.any { style ->
                    manager.getAppWidgetIds(ComponentName(appContext, style.providerClass)).isNotEmpty()
                }
            } catch (_: Throwable) {
                false
            }
        }

        fun getPinnedCounts(context: Context): Map<WidgetStyleId, Int> {
            return try {
                val appContext = context.applicationContext
                val manager = AppWidgetManager.getInstance(appContext)
                WidgetStyleId.entries.associateWith { style ->
                    manager.getAppWidgetIds(ComponentName(appContext, style.providerClass)).size
                }
            } catch (_: Throwable) {
                emptyMap()
            }
        }

        fun requestPinWidget(context: Context, style: WidgetStyleId): Boolean {
            return try {
                val appContext = context.applicationContext
                val manager = AppWidgetManager.getInstance(appContext)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && manager.isRequestPinAppWidgetSupported) {
                    val component = ComponentName(appContext, style.providerClass)
                    manager.requestPinAppWidget(component, null, null)
                } else {
                    false
                }
            } catch (_: Throwable) {
                false
            }
        }

        fun updateFromPlaybackManager(context: Context, pm: PlaybackManager) {
            val track = pm.currentTrack.value
            val dur = pm.durationMs.value.takeIf { it > 0L } ?: (track?.duration?.times(1000L) ?: 0L)
            val pos = pm.currentPositionMs.value
            val progressPct = if (dur > 0L) ((pos * 100L) / dur).toInt().coerceIn(0, 100) else 0
            updateWidgets(
                context = context,
                title = track?.title,
                artist = track?.artist,
                isPlaying = pm.isPlaying.value,
                isFavorite = track?.isFavorite ?: false,
                isShuffle = pm.isShuffle.value,
                repeatMode = pm.repeatMode.value,
                progressPercent = progressPct,
                track = track
            )
        }

        fun updateProviderWidgets(
            context: Context,
            appWidgetManager: AppWidgetManager,
            appWidgetIds: IntArray,
            style: WidgetStyleId
        ) {
            val appContext = context.applicationContext
            val pm = PlaybackManager.peekInstance()
            val track = pm?.currentTrack?.value
            val isPlaying = pm?.isPlaying?.value ?: false
            val isShuffle = pm?.isShuffle?.value ?: false
            val repeatMode = pm?.repeatMode?.value ?: RepeatMode.OFF

            val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val title = track?.title?.takeIf { it.isNotBlank() }
                ?: prefs.getString(KEY_TITLE, null)
                ?: "Tap to play music"
            val artist = track?.artist?.takeIf { it.isNotBlank() && it != "<unknown>" }
                ?: prefs.getString(KEY_ARTIST, null)
                ?: "Offline Hi-Fi & Equalizer"
            val isFavorite = track?.isFavorite ?: prefs.getBoolean(KEY_FAVORITE, false)
            val progressPct = if (pm != null && track != null) {
                val dur = pm.durationMs.value.takeIf { it > 0L } ?: (track.duration * 1000L)
                if (dur > 0L) ((pm.currentPositionMs.value * 100L) / dur).toInt().coerceIn(0, 100) else 0
            } else {
                prefs.getInt(KEY_PROGRESS, 0)
            }

            val artKey = track?.let { "${it.id}_${it.coverArt}" }
            val squareArt = if (artKey != null && artKey == cachedArtKey) cachedSquareBitmap?.takeIf { !it.isRecycled } else null
            val circleArt = if (artKey != null && artKey == cachedArtKey) cachedCircleBitmap?.takeIf { !it.isRecycled } else null

            for (appWidgetId in appWidgetIds) {
                try {
                    updateSingleWidget(
                        context = appContext,
                        manager = appWidgetManager,
                        appWidgetId = appWidgetId,
                        style = style,
                        title = title,
                        artist = artist,
                        isPlaying = isPlaying,
                        isFavorite = isFavorite,
                        isShuffle = isShuffle,
                        repeatMode = repeatMode,
                        progressPercent = progressPct,
                        squareArt = squareArt,
                        circleArt = circleArt
                    )
                } catch (_: Throwable) {}
            }

            if (track != null && artKey != cachedArtKey) {
                widgetScope.launch {
                    try {
                        loadAndCacheArt(appContext, track)
                        updateWidgets(
                            context = appContext,
                            title = track.title,
                            artist = track.artist,
                            isPlaying = pm?.isPlaying?.value ?: isPlaying,
                            isFavorite = track.isFavorite,
                            isShuffle = pm?.isShuffle?.value ?: isShuffle,
                            repeatMode = pm?.repeatMode?.value ?: repeatMode,
                            progressPercent = progressPct,
                            track = track
                        )
                    } catch (_: Throwable) {}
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
            } catch (_: Throwable) {
                null
            }
        }

        fun updateWidgets(
            context: Context,
            title: String?,
            artist: String?,
            isPlaying: Boolean,
            isFavorite: Boolean = PlaybackManager.peekInstance()?.currentTrack?.value?.isFavorite ?: false,
            isShuffle: Boolean = PlaybackManager.peekInstance()?.isShuffle?.value ?: false,
            repeatMode: RepeatMode = PlaybackManager.peekInstance()?.repeatMode?.value ?: RepeatMode.OFF,
            progressPercent: Int = computeCurrentProgress(),
            artBitmap: Bitmap? = null,
            track: Track? = PlaybackManager.peekInstance()?.currentTrack?.value
        ) {
            try {
                val appContext = context.applicationContext
                val cleanTitle = title?.takeIf { it.isNotBlank() } ?: "Tap to play music"
                val cleanArtist = artist?.takeIf { it.isNotBlank() && it != "<unknown>" }
                    ?: "Offline Hi-Fi & Equalizer"

                if (!title.isNullOrBlank()) {
                    appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                        .edit()
                        .putString(KEY_TITLE, cleanTitle)
                        .putString(KEY_ARTIST, cleanArtist)
                        .putBoolean(KEY_FAVORITE, isFavorite)
                        .putBoolean(KEY_SHUFFLE, isShuffle)
                        .putString(KEY_REPEAT, repeatMode.name)
                        .putInt(KEY_PROGRESS, progressPercent)
                        .apply()
                }

                if (!hasAnyPinnedWidgets(appContext)) return

                val safeArt = ensureSoftwareBitmap(artBitmap)
                if (safeArt != null && track != null) {
                    val key = "${track.id}_${track.coverArt}"
                    if (cachedArtKey != key) {
                        cachedArtKey = key
                        cachedSquareBitmap = createRoundedBitmap(safeArt, 144, 22f)
                        cachedCircleBitmap = createCircularBitmap(safeArt, 144)
                    }
                } else if (track != null) {
                    val key = "${track.id}_${track.coverArt}"
                    if (cachedArtKey != key) {
                        widgetScope.launch {
                            try {
                                if (loadAndCacheArt(appContext, track)) {
                                    pushToAllPinnedWidgets(
                                        appContext,
                                        cleanTitle,
                                        cleanArtist,
                                        isPlaying,
                                        isFavorite,
                                        isShuffle,
                                        repeatMode,
                                        progressPercent
                                    )
                                }
                            } catch (_: Throwable) {}
                        }
                    }
                }

                pushToAllPinnedWidgets(
                    appContext,
                    cleanTitle,
                    cleanArtist,
                    isPlaying,
                    isFavorite,
                    isShuffle,
                    repeatMode,
                    progressPercent
                )
            } catch (_: Throwable) {}
        }

        private fun computeCurrentProgress(): Int {
            val pm = PlaybackManager.peekInstance() ?: return 0
            val track = pm.currentTrack.value ?: return 0
            val dur = pm.durationMs.value.takeIf { it > 0L } ?: (track.duration * 1000L)
            if (dur <= 0L) return 0
            return ((pm.currentPositionMs.value * 100L) / dur).toInt().coerceIn(0, 100)
        }

        private fun pushToAllPinnedWidgets(
            appContext: Context,
            title: String,
            artist: String,
            isPlaying: Boolean,
            isFavorite: Boolean,
            isShuffle: Boolean,
            repeatMode: RepeatMode,
            progressPercent: Int
        ) {
            try {
                val manager = AppWidgetManager.getInstance(appContext)
                for (style in WidgetStyleId.entries) {
                    val component = ComponentName(appContext, style.providerClass)
                    val ids = manager.getAppWidgetIds(component)
                    if (ids.isEmpty()) continue
                    for (id in ids) {
                        try {
                            updateSingleWidget(
                                context = appContext,
                                manager = manager,
                                appWidgetId = id,
                                style = style,
                                title = title,
                                artist = artist,
                                isPlaying = isPlaying,
                                isFavorite = isFavorite,
                                isShuffle = isShuffle,
                                repeatMode = repeatMode,
                                progressPercent = progressPercent,
                                squareArt = cachedSquareBitmap?.takeIf { !it.isRecycled },
                                circleArt = cachedCircleBitmap?.takeIf { !it.isRecycled }
                            )
                        } catch (_: Throwable) {}
                    }
                }
            } catch (_: Throwable) {}
        }

        private suspend fun loadAndCacheArt(appContext: Context, track: Track): Boolean {
            val key = "${track.id}_${track.coverArt}"
            if (cachedArtKey == key && cachedSquareBitmap?.isRecycled == false) return false
            return try {
                var resolved: Bitmap? = null
                if (track.url.startsWith("content://") && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    try {
                        resolved = ensureSoftwareBitmap(
                            appContext.contentResolver.loadThumbnail(
                                Uri.parse(track.url),
                                Size(160, 160),
                                null
                            )
                        )
                    } catch (_: Throwable) {}
                }
                val artUri = track.coverArt.trim()
                if (resolved == null && artUri.isNotEmpty() && artUri != "null") {
                    try {
                        val request = ImageRequest.Builder(appContext)
                            .data(artUri)
                            .size(160, 160)
                            .allowHardware(false)
                            .build()
                        val result = appContext.imageLoader.execute(request)
                        val bmp = ((result as? SuccessResult)?.drawable as? BitmapDrawable)?.bitmap
                        resolved = ensureSoftwareBitmap(bmp)
                    } catch (_: Throwable) {}
                }
                cachedArtKey = key
                val safeResolved = ensureSoftwareBitmap(resolved)
                if (safeResolved != null) {
                    cachedSquareBitmap = createRoundedBitmap(safeResolved, 144, 22f)
                    cachedCircleBitmap = createCircularBitmap(safeResolved, 144)
                    cachedSquareBitmap != null || cachedCircleBitmap != null
                } else {
                    cachedSquareBitmap = null
                    cachedCircleBitmap = null
                    false
                }
            } catch (_: Throwable) {
                false
            }
        }

        private fun createRoundedBitmap(src: Bitmap, targetPx: Int, radiusPx: Float): Bitmap? {
            return try {
                val safeSrc = ensureSoftwareBitmap(src) ?: return null
                val out = Bitmap.createBitmap(targetPx, targetPx, Bitmap.Config.ARGB_8888)
                val canvas = Canvas(out)
                val scaled = Bitmap.createScaledBitmap(safeSrc, targetPx, targetPx, true)
                val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    shader = BitmapShader(scaled, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
                }
                canvas.drawRoundRect(RectF(0f, 0f, targetPx.toFloat(), targetPx.toFloat()), radiusPx, radiusPx, paint)
                out
            } catch (_: Throwable) {
                null
            }
        }

        private fun createCircularBitmap(src: Bitmap, targetPx: Int): Bitmap? {
            return try {
                val safeSrc = ensureSoftwareBitmap(src) ?: return null
                val out = Bitmap.createBitmap(targetPx, targetPx, Bitmap.Config.ARGB_8888)
                val canvas = Canvas(out)
                val scaled = Bitmap.createScaledBitmap(safeSrc, targetPx, targetPx, true)
                val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    shader = BitmapShader(scaled, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
                }
                val r = targetPx / 2f
                canvas.drawCircle(r, r, r, paint)
                out
            } catch (_: Throwable) {
                null
            }
        }

        private fun updateSingleWidget(
            context: Context,
            manager: AppWidgetManager,
            appWidgetId: Int,
            style: WidgetStyleId,
            title: String,
            artist: String,
            isPlaying: Boolean,
            isFavorite: Boolean,
            isShuffle: Boolean,
            repeatMode: RepeatMode,
            progressPercent: Int,
            squareArt: Bitmap?,
            circleArt: Bitmap?
        ) {
            val views = RemoteViews(context.packageName, style.layoutRes)
            views.setTextViewText(R.id.widget_track_title, title)
            views.setTextViewText(R.id.widget_track_artist, artist)

            // Artwork
            val chosenArt = if (style.isCircularArt) circleArt else squareArt
            if (chosenArt != null && !chosenArt.isRecycled) {
                if (style == WidgetStyleId.CLASSIC_PILL) {
                    views.setViewPadding(R.id.widget_album_art, 0, 0, 0, 0)
                }
                views.setImageViewBitmap(R.id.widget_album_art, chosenArt)
            } else {
                if (style == WidgetStyleId.CLASSIC_PILL) {
                    val pad = (10 * context.resources.displayMetrics.density).toInt()
                    views.setViewPadding(R.id.widget_album_art, pad, pad, pad, pad)
                }
                views.setImageViewResource(R.id.widget_album_art, R.drawable.ic_app_music_note)
            }

            // Play / Pause icon & tint
            views.setImageViewResource(
                R.id.widget_btn_play_pause,
                if (isPlaying) R.drawable.ic_notification_pause else R.drawable.ic_notification_play
            )
            views.setInt(
                R.id.widget_btn_play_pause,
                "setColorFilter",
                if (style.isDarkPlayIcon) Color.parseColor("#FF09090B") else Color.WHITE
            )

            // Prev & Next icon tint
            val controlTint = if (style.isLightTheme) Color.parseColor("#FF1E293B") else Color.parseColor("#FFE2E8F0")
            views.setInt(R.id.widget_btn_prev, "setColorFilter", controlTint)
            views.setInt(R.id.widget_btn_next, "setColorFilter", controlTint)

            val accentColorInt = style.accentHex.toInt()
            val dimTint = Color.parseColor("#FF94A3B8")

            // Optional ProgressBar
            if (style.hasProgressBar) {
                views.setProgressBar(R.id.widget_progress, 100, progressPercent, false)
            }

            // Optional Favorite heart
            if (style.hasFavorite) {
                views.setImageViewResource(
                    R.id.widget_btn_favorite,
                    if (isFavorite) R.drawable.ic_notification_heart else R.drawable.ic_notification_heart_outline
                )
                views.setInt(
                    R.id.widget_btn_favorite,
                    "setColorFilter",
                    if (isFavorite) Color.parseColor("#FFF43F5E") else Color.parseColor("#FFCBD5E1")
                )
                views.setOnClickPendingIntent(
                    R.id.widget_btn_favorite,
                    buildBroadcastPendingIntent(context, 104, MediaNotificationReceiver.ACTION_FAVORITE)
                )
            }

            // Optional Shuffle & Repeat
            if (style.hasShuffleRepeat) {
                views.setInt(
                    R.id.widget_btn_shuffle,
                    "setColorFilter",
                    if (isShuffle) accentColorInt else dimTint
                )
                views.setImageViewResource(
                    R.id.widget_btn_repeat,
                    if (repeatMode == RepeatMode.ONE) R.drawable.ic_widget_repeat_one else R.drawable.ic_widget_repeat
                )
                views.setInt(
                    R.id.widget_btn_repeat,
                    "setColorFilter",
                    if (repeatMode != RepeatMode.OFF) accentColorInt else dimTint
                )
                views.setOnClickPendingIntent(
                    R.id.widget_btn_shuffle,
                    buildBroadcastPendingIntent(context, 105, MediaNotificationReceiver.ACTION_TOGGLE_SHUFFLE)
                )
                views.setOnClickPendingIntent(
                    R.id.widget_btn_repeat,
                    buildBroadcastPendingIntent(context, 106, MediaNotificationReceiver.ACTION_CYCLE_REPEAT)
                )
            }

            // Optional Equalizer & Lyrics icon links
            if (style.hasEqualizerBtn) {
                views.setInt(R.id.widget_btn_equalizer, "setColorFilter", accentColorInt)
                views.setOnClickPendingIntent(
                    R.id.widget_btn_equalizer,
                    buildActivityPendingIntent(context, 200 + style.ordinal * 10 + 1, SECTION_EQUALIZER)
                )
            }
            if (style.hasLyricsBtn) {
                val lyricsTint = if (style == WidgetStyleId.SUNSET_CARD) {
                    Color.parseColor("#FFFDA4AF")
                } else {
                    accentColorInt
                }
                views.setInt(R.id.widget_btn_lyrics, "setColorFilter", lyricsTint)
                views.setOnClickPendingIntent(
                    R.id.widget_btn_lyrics,
                    buildActivityPendingIntent(context, 200 + style.ordinal * 10 + 2, SECTION_LYRICS)
                )
            }

            // Open App / Player PendingIntent
            val openPlayerPi = buildActivityPendingIntent(context, 100 + style.ordinal * 10, SECTION_PLAYER)
            views.setOnClickPendingIntent(R.id.widget_open_area_art, openPlayerPi)
            views.setOnClickPendingIntent(R.id.widget_open_area_text, openPlayerPi)

            // Playback controls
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

        private fun buildActivityPendingIntent(
            context: Context,
            requestCode: Int,
            section: String
        ): PendingIntent {
            val intent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra(EXTRA_WIDGET_SECTION, section)
            }
            return PendingIntent.getActivity(
                context,
                requestCode,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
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
