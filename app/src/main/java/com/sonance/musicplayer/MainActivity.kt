package com.sonance.musicplayer

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.OpenableColumns
import android.provider.Settings
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import com.sonance.musicplayer.data.MusicRepository
import com.sonance.musicplayer.model.*
import com.sonance.musicplayer.player.PlaybackManager
import com.sonance.musicplayer.rating.InAppRatingManager
import com.sonance.musicplayer.ui.components.*
import com.sonance.musicplayer.ui.screens.*
import com.sonance.musicplayer.ui.theme.SonanceTheme
import com.sonance.musicplayer.util.MusicFilter
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {

    private lateinit var repository: MusicRepository
    private lateinit var playbackManager: PlaybackManager
    private var latestViewIntent by mutableStateOf<Intent?>(null)
    private var pendingWidgetSection by mutableStateOf<String?>(null)

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (intent.action == Intent.ACTION_VIEW && intent.data != null) {
            latestViewIntent = intent
        }
        intent.getStringExtra(com.sonance.musicplayer.widget.SonanceMusicWidgetProvider.EXTRA_WIDGET_SECTION)?.let { sec ->
            pendingWidgetSection = sec
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            window.isNavigationBarContrastEnforced = false
        }

        repository = MusicRepository.getInstance(applicationContext)
        playbackManager = PlaybackManager.getInstance(applicationContext, repository)
        InAppRatingManager.getInstance(applicationContext).preloadReviewInfo()

        if (intent?.action == Intent.ACTION_VIEW && intent?.data != null) {
            latestViewIntent = intent
        }
        intent?.getStringExtra(com.sonance.musicplayer.widget.SonanceMusicWidgetProvider.EXTRA_WIDGET_SECTION)?.let { sec ->
            pendingWidgetSection = sec
        }

        setContent {
            val scope = rememberCoroutineScope()

            // State from repository & playback manager
            val tracks by repository.tracksFlow.collectAsState()

            LaunchedEffect(tracks) {
                if (tracks.isNotEmpty()) {
                    playbackManager.restoreLastPlaybackState(tracks)
                }
            }
            val playlists by repository.playlistsFlow.collectAsState()
            val appTheme by repository.themeFlow.collectAsState()
            val playerTheme by repository.playerThemeFlow.collectAsState()
            val unlockedThemeIds by repository.unlockedThemeIdsFlow.collectAsState()
            val unlockedPlayerThemeIds by repository.unlockedPlayerThemeIdsFlow.collectAsState()
            val unlockedWidgetIds by repository.unlockedWidgetIdsFlow.collectAsState()
            val karaokePassExpiryMs by repository.karaokePassExpiryMsFlow.collectAsState()
            val customWallpaperUri by repository.customWallpaperUriFlow.collectAsState()
            val eqSettings by repository.equalizerFlow.collectAsState()
            val playerSettings by repository.settingsFlow.collectAsState()
            val remoteSettings by repository.remoteSettingsFlow.collectAsState()
            val userSubscription by repository.userSubscriptionFlow.collectAsState()
            val userProfile by repository.userProfileFlow.collectAsState()
            val isScanning by repository.isScanning.collectAsState()

            val currentTrack by playbackManager.currentTrack.collectAsState()
            val isPlaying by playbackManager.isPlaying.collectAsState()
            val currentPosMs by playbackManager.currentPositionMs.collectAsState()
            val durationMs by playbackManager.durationMs.collectAsState()
            val repeatMode by playbackManager.repeatMode.collectAsState()
            val isShuffle by playbackManager.isShuffle.collectAsState()
            val playbackSpeed by playbackManager.playbackSpeed.collectAsState()
            val audioEffect by playbackManager.activeEffect.collectAsState()
            val isKaraokeMode by playbackManager.isKaraokeMode.collectAsState()
            val musicBassSettings by playbackManager.musicBassSettings.collectAsState()
            val sleepTimerSec by playbackManager.sleepTimerSeconds.collectAsState()
            val playQueue by playbackManager.playQueue.collectAsState()

            // Navigation state
            var activeView by remember { mutableStateOf(ActiveView.HOME) }
            var activePlaylistId by remember { mutableStateOf<String?>(null) }
            val viewBackStack = remember { mutableStateListOf<ActiveView>() }
            val playlistIdBackStack = remember { mutableStateListOf<String?>() }

            var searchQuery by remember { mutableStateOf("") }
            var currentSortBy by remember { mutableStateOf("title") }

            val videoRepo = remember { com.sonance.musicplayer.video.VideoRepository.getInstance(applicationContext) }
            val videoList by videoRepo.videos.collectAsState()
            val globalVideoManager = remember { com.sonance.musicplayer.video.GlobalVideoManager.getInstance(applicationContext) }

            // Effective Pro check (strictly follows real verified subscription)
            val isProEffective = remember(userSubscription.isPro, remoteSettings.forceProOverride) {
                if (remoteSettings.forceProOverride == "force_false") {
                    false
                } else {
                    userSubscription.isPro
                }
            }
            val hasKaraokeAccess = remember(isProEffective, karaokePassExpiryMs) {
                isProEffective || karaokePassExpiryMs > System.currentTimeMillis()
            }

            LaunchedEffect(isProEffective, remoteSettings.admobEnabled) {
                if (isProEffective || !remoteSettings.admobEnabled) {
                    PersistentBannerManager.release()
                }
            }

            fun enterMusicSectionWithOnceRewarded(
                isMusicLibraryOrHome: Boolean = false,
                action: () -> Unit
            ) {
                if (RewardedAdController.shouldShowOncePerUserForMusicSection(
                        context = applicationContext,
                        isPro = isProEffective,
                        admobEnabled = remoteSettings.admobEnabled,
                        isMusicLibraryOrHome = isMusicLibraryOrHome
                    )
                ) {
                    RewardedAdController.showOncePerUserMutedRewardedAd(
                        activity = this@MainActivity,
                        adUnitId = remoteSettings.admobRewardedUnitId,
                        onComplete = action
                    )
                } else {
                    action()
                }
            }

            fun navigateTo(newView: ActiveView, newPlaylistId: String? = null) {
                if (activeView != newView || activePlaylistId != newPlaylistId || searchQuery.isNotEmpty()) {
                    val isLibraryOrHomeOrVideo = newView == ActiveView.HOME ||
                        newView == ActiveView.LIBRARY ||
                        newView == ActiveView.VIDEOS
                    val performNavigation = {
                        searchQuery = ""
                        if (activeView != newView || activePlaylistId != newPlaylistId) {
                            viewBackStack.add(activeView)
                            playlistIdBackStack.add(activePlaylistId)
                            activeView = newView
                            activePlaylistId = newPlaylistId
                            currentSortBy = when (newView) {
                                ActiveView.MOST_PLAY -> "plays"
                                ActiveView.RECENT_PLAY -> "recent"
                                ActiveView.RECENT_ADD -> "date_added"
                                else -> "title"
                            }
                            if (newView == ActiveView.RECENT_ADD || newView == ActiveView.LIBRARY) {
                                scope.launch(Dispatchers.IO) {
                                    repository.scanMediaStore(force = true)
                                }
                            }
                        }
                    }

                    InterstitialAdController.maybeShowOnNaturalTransition(
                        activity = this@MainActivity,
                        isPro = isProEffective,
                        admobEnabled = remoteSettings.admobEnabled,
                        isOnline = PersistentBannerManager.isOnlineState.value,
                        adUnitId = remoteSettings.admobInterstitialUnitId
                    ) {
                        enterMusicSectionWithOnceRewarded(isMusicLibraryOrHome = isLibraryOrHomeOrVideo) {
                            performNavigation()
                        }
                    }
                }
            }

            // Modals and dialogs
            var isSidebarOpen by remember { mutableStateOf(false) }
            var isFullPlayerOpen by remember { mutableStateOf(false) }
            var isQueueOpen by remember { mutableStateOf(false) }
            var isEqualizerOpen by remember { mutableStateOf(false) }
            var isSleepTimerOpen by remember { mutableStateOf(false) }
            var isThemePickerOpen by remember { mutableStateOf(false) }
            var isPlayerThemePickerOpen by remember { mutableStateOf(false) }
            var isSettingsOpen by remember { mutableStateOf(false) }
            var isWidgetsOpen by remember { mutableStateOf(false) }
            var isCreatePlaylistOpen by remember { mutableStateOf(false) }
            var isDriveModeOpen by remember { mutableStateOf(false) }
            var isLyricsModeOpen by remember { mutableStateOf(false) }
            var isProUpgradeOpen by remember { mutableStateOf(false) }
            var trimmingTrack by remember { mutableStateOf<Track?>(null) }
            var isKaraokeStudioOpen by remember { mutableStateOf(false) }
            var isMusicBassOpen by remember { mutableStateOf(false) }
            var isRatingDialogOpen by remember { mutableStateOf(false) }
            var isVideoFullscreen by remember { mutableStateOf(false) }
            var isVideoSearchOpen by remember { mutableStateOf(false) }
            var isVideoMoreSheetOpen by remember { mutableStateOf(false) }
            var isScreenSaverOpen by remember { mutableStateOf(false) }
            var isVoiceRecordingsOpen by remember { mutableStateOf(false) }

            LaunchedEffect(activeView) {
                if (activeView != ActiveView.VIDEOS) {
                    isVideoFullscreen = false
                    isVideoSearchOpen = false
                }
            }

            val triggerStudioToolExitRating: () -> Unit = {
                val shouldShow = InAppRatingManager.getInstance(applicationContext).onStudioToolExited()
                if (shouldShow) {
                    isRatingDialogOpen = true
                }
            }

            // Double tap back to exit on Home screen
            var lastBackPressTime by remember { mutableLongStateOf(0L) }

            val handleBack: () -> Unit = {
                when {
                    isScreenSaverOpen -> isScreenSaverOpen = false
                    isProUpgradeOpen -> isProUpgradeOpen = false
                    trimmingTrack != null -> {
                        trimmingTrack = null
                        triggerStudioToolExitRating()
                    }
                    isKaraokeStudioOpen -> {
                        isKaraokeStudioOpen = false
                        triggerStudioToolExitRating()
                    }
                    isMusicBassOpen -> {
                        isMusicBassOpen = false
                        triggerStudioToolExitRating()
                    }
                    isEqualizerOpen -> {
                        isEqualizerOpen = false
                        triggerStudioToolExitRating()
                    }
                    isSettingsOpen -> isSettingsOpen = false
                    isPlayerThemePickerOpen -> isPlayerThemePickerOpen = false
                    isThemePickerOpen -> isThemePickerOpen = false
                    isSleepTimerOpen -> isSleepTimerOpen = false
                    isWidgetsOpen -> isWidgetsOpen = false
                    isCreatePlaylistOpen -> isCreatePlaylistOpen = false
                    isDriveModeOpen -> isDriveModeOpen = false
                    isLyricsModeOpen -> isLyricsModeOpen = false
                    isVoiceRecordingsOpen -> isVoiceRecordingsOpen = false
                    isQueueOpen -> isQueueOpen = false
                    isFullPlayerOpen -> isFullPlayerOpen = false
                    isSidebarOpen -> isSidebarOpen = false
                    isVideoMoreSheetOpen -> isVideoMoreSheetOpen = false
                    isVideoSearchOpen -> {
                        isVideoSearchOpen = false
                        searchQuery = ""
                    }
                    searchQuery.isNotEmpty() -> searchQuery = ""
                    viewBackStack.isNotEmpty() -> {
                        val prevView = viewBackStack.removeAt(viewBackStack.size - 1)
                        val prevPlId = playlistIdBackStack.removeAt(playlistIdBackStack.size - 1)
                        activeView = prevView
                        activePlaylistId = prevPlId
                        currentSortBy = when (prevView) {
                            ActiveView.MOST_PLAY -> "plays"
                            ActiveView.RECENT_PLAY -> "recent"
                            ActiveView.RECENT_ADD -> "date_added"
                            else -> "title"
                        }
                    }
                    activeView != ActiveView.HOME -> {
                        activeView = ActiveView.HOME
                        activePlaylistId = null
                        currentSortBy = "title"
                    }
                    else -> {
                        val now = System.currentTimeMillis()
                        if (now - lastBackPressTime < 2000L) {
                            (this@MainActivity as Activity).finish()
                        } else {
                            lastBackPressTime = now
                            android.widget.Toast.makeText(this@MainActivity, "Click back again to exit", android.widget.Toast.LENGTH_SHORT).show()
                        }
                    }
                }
            }

            BackHandler(enabled = true) {
                handleBack()
            }

            // Ensure Karaoke stays OFF when neither PRO nor an active 24h Karaoke pass is present
            LaunchedEffect(hasKaraokeAccess, isKaraokeMode) {
                if (!hasKaraokeAccess && isKaraokeMode) {
                    playbackManager.setKaraokeMode(false)
                }
            }

            val isAdsInitialized by MusicApplication.isAdsInitialized.collectAsState()
            val isOnlineForAds by PersistentBannerManager.isOnlineState

            // Never preload Rewarded ads on app open; preload 1 muted Rewarded ad only after the user plays music while online
            LaunchedEffect(
                isPlaying,
                currentTrack?.id,
                isOnlineForAds,
                isProEffective,
                remoteSettings.admobEnabled,
                isAdsInitialized
            ) {
                val activeTrack = currentTrack
                if (isPlaying && activeTrack != null) {
                    RewardedAdController.markMusicPlayed(applicationContext)
                    if (isAdsInitialized &&
                        RewardedAdController.shouldPreloadOnMusicPlayback(
                            isPlaying = true,
                            hasTrack = true,
                            isOnline = isOnlineForAds,
                            isPro = isProEffective,
                            admobEnabled = remoteSettings.admobEnabled
                        )
                    ) {
                        kotlinx.coroutines.delay(2_500L)
                        if (playbackManager.isPlaying.value &&
                            playbackManager.currentTrack.value != null &&
                            !RewardedAdController.hasReachedSessionAdLimit() &&
                            PersistentBannerManager.isOnlineState.value &&
                            PersistentBannerManager.isForegroundState.value
                        ) {
                            RewardedAdController.loadRewardedAd(
                                this@MainActivity,
                                remoteSettings.admobRewardedUnitId
                            )
                        }
                    }
                }
            }

            // Keep screen on setting
            LaunchedEffect(playerSettings.keepScreenOn) {
                if (playerSettings.keepScreenOn) {
                    window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                } else {
                    window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                }
            }

            // Helper function to check if audio permission is currently granted
            fun checkAudioPermission(): Boolean {
                return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    ContextCompat.checkSelfPermission(this@MainActivity, Manifest.permission.READ_MEDIA_AUDIO) == PackageManager.PERMISSION_GRANTED
                } else {
                    ContextCompat.checkSelfPermission(this@MainActivity, Manifest.permission.READ_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED
                }
            }

            // Accurate permission for this Android OS version
            fun checkNotificationPermission(): Boolean {
                return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    ContextCompat.checkSelfPermission(this@MainActivity, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
                } else {
                    true
                }
            }

            val audioPermissionName = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                Manifest.permission.READ_MEDIA_AUDIO
            } else {
                Manifest.permission.READ_EXTERNAL_STORAGE
            }

            var hasAudioPermission by remember {
                mutableStateOf(checkAudioPermission())
            }
            var permissionPromptRequested by remember { mutableStateOf(false) }

            val notifPrefs = remember {
                applicationContext.getSharedPreferences("sonance_ui_prefs", Context.MODE_PRIVATE)
            }
            var homeWallpaperLogoBounds by remember { mutableStateOf<androidx.compose.ui.geometry.Rect?>(null) }
            var seenWallpaperPrompt by remember {
                mutableStateOf(notifPrefs.getBoolean("seen_onboarding_wallpaper_prompt_v1", false))
            }
            var seenThemePrompt by remember {
                mutableStateOf(notifPrefs.getBoolean("seen_onboarding_theme_prompt_v1", false))
            }
            var lastReviewCountedTrackId by remember { mutableStateOf<String?>(null) }

            val anyStudioOrOverlayModalOpen = isEqualizerOpen ||
                isMusicBassOpen ||
                isKaraokeStudioOpen ||
                isProUpgradeOpen ||
                trimmingTrack != null
            LaunchedEffect(anyStudioOrOverlayModalOpen) {
                playbackManager.setStudioModalOpen(anyStudioOrOverlayModalOpen)
            }
            LaunchedEffect(isThemePickerOpen) {
                if (isThemePickerOpen && !seenWallpaperPrompt) {
                    seenWallpaperPrompt = true
                    notifPrefs.edit().putBoolean("seen_onboarding_wallpaper_prompt_v1", true).apply()
                }
            }
            LaunchedEffect(isPlayerThemePickerOpen) {
                if (isPlayerThemePickerOpen && !seenThemePrompt) {
                    seenThemePrompt = true
                    notifPrefs.edit().putBoolean("seen_onboarding_theme_prompt_v1", true).apply()
                }
            }
            LaunchedEffect(currentTrack?.id, isPlaying, isFullPlayerOpen, seenThemePrompt) {
                val activeTrack = currentTrack
                if (isPlaying && activeTrack != null && activeTrack.id != lastReviewCountedTrackId) {
                    kotlinx.coroutines.delay(2200L)
                    if (playbackManager.isPlaying.value && (!isFullPlayerOpen || seenThemePrompt)) {
                        lastReviewCountedTrackId = activeTrack.id
                        InAppRatingManager.getInstance(applicationContext).onMusicTrackPlayedForReview(this@MainActivity)
                    }
                }
            }

            val notificationPermissionLauncher = rememberLauncherForActivityResult(
                ActivityResultContracts.RequestPermission()
            ) { _ ->
                playbackManager.updateNotificationImmediate()
            }

            val permissionLauncher = rememberLauncherForActivityResult(
                ActivityResultContracts.RequestPermission()
            ) { granted ->
                val audioGranted = granted || checkAudioPermission()
                hasAudioPermission = audioGranted
                scope.launch {
                    repository.scanMediaStore()
                    videoRepo.scanDeviceVideos()
                }
                playbackManager.updateNotificationImmediate()
            }

            fun requestAudioAccessOrOpenSettings() {
                if (checkAudioPermission()) {
                    hasAudioPermission = true
                    scope.launch(Dispatchers.IO) {
                        repository.scanMediaStore(force = true)
                        videoRepo.scanDeviceVideos()
                    }
                    return
                }
                val canAskAgain = !permissionPromptRequested ||
                    ActivityCompat.shouldShowRequestPermissionRationale(this@MainActivity, audioPermissionName)
                if (canAskAgain) {
                    permissionPromptRequested = true
                    permissionLauncher.launch(audioPermissionName)
                } else {
                    android.widget.Toast.makeText(
                        this@MainActivity,
                        "Enable Music & Audio permission in Settings",
                        android.widget.Toast.LENGTH_LONG
                    ).show()
                    val settingsIntent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                        data = Uri.fromParts("package", packageName, null)
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    startActivity(settingsIntent)
                }
            }

            suspend fun openExternalMediaUri(uri: Uri, explicitMime: String?) {
                val uriStr = uri.toString()
                val resolvedMime = (explicitMime ?: contentResolver.getType(uri) ?: "").lowercase()
                val lowerPath = uriStr.lowercase()
                val isVideo = resolvedMime.startsWith("video/") ||
                    lowerPath.endsWith(".mp4") || lowerPath.endsWith(".mkv") ||
                    lowerPath.endsWith(".webm") || lowerPath.endsWith(".mov") ||
                    lowerPath.endsWith(".3gp") || lowerPath.endsWith(".avi") ||
                    lowerPath.endsWith(".m4v")

                if (isVideo) {
                    val vMeta = withContext(Dispatchers.IO) {
                        var fileName = uri.lastPathSegment ?: "Video"
                        try {
                            contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                                if (c.moveToFirst()) {
                                    val idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                                    if (idx >= 0) fileName = c.getString(idx) ?: fileName
                                }
                            }
                        } catch (_: Throwable) {}
                        var durationMs = 0L
                        var width = 1280
                        var height = 720
                        com.sonance.musicplayer.util.SafeMediaRetriever.useRetriever { retriever ->
                            if (com.sonance.musicplayer.util.SafeMediaRetriever.setDataSourceSafely(retriever, this@MainActivity, uri)) {
                                durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
                                width = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 1280
                                height = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 720
                            }
                        }
                        com.sonance.musicplayer.video.VideoItem(
                            id = uriStr.hashCode().toLong(),
                            title = fileName.substringBeforeLast('.').ifBlank { fileName },
                            path = uriStr,
                            uri = uri,
                            durationMs = durationMs,
                            sizeBytes = 0L,
                            width = width,
                            height = height,
                            dateAdded = System.currentTimeMillis()
                        )
                    }
                    playbackManager.pause()
                    navigateTo(ActiveView.VIDEOS)
                    globalVideoManager.playVideo(vMeta, loop = false, showFloating = false)
                } else {
                    val track = withContext(Dispatchers.IO) {
                        val existing = repository.tracks.value.find { it.url == uriStr }
                        if (existing != null) return@withContext existing

                        var fileName = uri.lastPathSegment ?: "Audio Track"
                        try {
                            contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                                if (c.moveToFirst()) {
                                    val idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                                    if (idx >= 0) fileName = c.getString(idx) ?: fileName
                                }
                            }
                        } catch (_: Throwable) {}

                        var metaTitle: String? = null
                        var metaArtist: String? = null
                        var metaAlbum: String? = null
                        var durationSec = 0L
                        com.sonance.musicplayer.util.SafeMediaRetriever.useRetriever { retriever ->
                            if (com.sonance.musicplayer.util.SafeMediaRetriever.setDataSourceSafely(retriever, this@MainActivity, uri)) {
                                metaTitle = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE)
                                metaArtist = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST)
                                metaAlbum = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUM)
                                val durMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
                                durationSec = durMs / 1000L
                            }
                        }

                        Track(
                            id = "ext-${uriStr.hashCode()}",
                            title = metaTitle?.takeIf { it.isNotBlank() } ?: fileName.substringBeforeLast('.').ifBlank { "Audio Track" },
                            artist = metaArtist?.takeIf { it.isNotBlank() } ?: "Unknown Artist",
                            album = metaAlbum?.takeIf { it.isNotBlank() } ?: "External Audio",
                            duration = durationSec,
                            url = uriStr,
                            folder = "Opened Files",
                            dateAdded = System.currentTimeMillis(),
                            sourceType = "external"
                        )
                    }
                    RewardedAdController.markMusicPlayed(applicationContext)
                    playbackManager.playTrack(track)
                    isFullPlayerOpen = true
                }
            }

            val audioFilePickerLauncher = rememberLauncherForActivityResult(
                ActivityResultContracts.OpenDocument()
            ) { uri ->
                if (uri != null) {
                    try {
                        contentResolver.takePersistableUriPermission(
                            uri,
                            Intent.FLAG_GRANT_READ_URI_PERMISSION
                        )
                    } catch (_: Throwable) {}
                    scope.launch {
                        openExternalMediaUri(uri, contentResolver.getType(uri))
                    }
                }
            }

            LaunchedEffect(latestViewIntent) {
                val viewIntent = latestViewIntent ?: return@LaunchedEffect
                val dataUri = viewIntent.data
                latestViewIntent = null
                if (dataUri != null) {
                    openExternalMediaUri(dataUri, viewIntent.type)
                }
            }

            LaunchedEffect(pendingWidgetSection) {
                val section = pendingWidgetSection ?: return@LaunchedEffect
                pendingWidgetSection = null
                when (section) {
                    com.sonance.musicplayer.widget.SonanceMusicWidgetProvider.SECTION_PLAYER -> {
                        if (currentTrack != null) isFullPlayerOpen = true
                    }
                    com.sonance.musicplayer.widget.SonanceMusicWidgetProvider.SECTION_EQUALIZER -> {
                        isEqualizerOpen = true
                    }
                    com.sonance.musicplayer.widget.SonanceMusicWidgetProvider.SECTION_LYRICS -> {
                        isLyricsModeOpen = true
                    }
                }
            }

            val lifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
            DisposableEffect(lifecycleOwner) {
                val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
                    when (event) {
                        androidx.lifecycle.Lifecycle.Event.ON_RESUME -> {
                            playbackManager.setAppForeground(true)
                            val granted = checkAudioPermission()
                            if (granted != hasAudioPermission) {
                                hasAudioPermission = granted
                                if (granted) {
                                    scope.launch(Dispatchers.IO) {
                                        repository.scanMediaStore(force = true)
                                        videoRepo.scanDeviceVideos()
                                    }
                                }
                            }
                        }
                        androidx.lifecycle.Lifecycle.Event.ON_PAUSE -> {
                            playbackManager.setAppForeground(false)
                            repository.flushPendingPersistence()
                        }
                        else -> Unit
                    }
                }
                lifecycleOwner.lifecycle.addObserver(observer)
                onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
            }

            // Accumulate active foreground in-app time (NOT daily wall-clock time) for 45-min interstitial cadence
            LaunchedEffect(isProEffective, remoteSettings.admobEnabled, isOnlineForAds, isAdsInitialized) {
                if (!isProEffective && remoteSettings.admobEnabled && isOnlineForAds && isAdsInitialized) {
                    var lastTickMs = android.os.SystemClock.elapsedRealtime()
                    while (kotlinx.coroutines.currentCoroutineContext()[kotlinx.coroutines.Job]?.isActive == true) {
                        kotlinx.coroutines.delay(15_000L)
                        val now = android.os.SystemClock.elapsedRealtime()
                        val delta = now - lastTickMs
                        lastTickMs = now
                        if (lifecycleOwner.lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.RESUMED)) {
                            InterstitialAdController.accumulateActiveTime(applicationContext, delta)
                            InterstitialAdController.loadInterstitialIfEligible(
                                context = applicationContext,
                                isPro = isProEffective,
                                admobEnabled = remoteSettings.admobEnabled,
                                isOnline = isOnlineForAds,
                                adUnitId = remoteSettings.admobInterstitialUnitId
                            )
                        }
                    }
                }
            }

            LaunchedEffect(Unit) {
                PersistentBannerManager.ensureNetworkMonitor(applicationContext)
                val hasPerm = checkAudioPermission()
                hasAudioPermission = hasPerm

                if (!hasPerm) {
                    permissionPromptRequested = true
                    permissionLauncher.launch(audioPermissionName)
                } else {
                    scope.launch(Dispatchers.IO) {
                        repository.scanMediaStore(force = false)
                        videoRepo.scanDeviceVideos(force = false)
                    }
                }
            }

            LaunchedEffect(playerSettings) {
                playbackManager.updateSettings(playerSettings)
            }

            SonanceTheme(
                appTheme = appTheme,
                hasDarkWallpaperOverlay = customWallpaperUri != null
            ) { theme ->
                CompositionLocalProvider(
                    LocalWallpaperLogoBoundsCallback provides { rect ->
                        if (!rect.isEmpty) {
                            homeWallpaperLogoBounds = rect
                        }
                    }
                ) {
                val activeViewTitle: String = remember(activeView, activePlaylistId, playlists) {
                    when (activeView) {
                        ActiveView.HOME -> "Music Player"
                        ActiveView.LIBRARY -> "MUSIC LIBRARY"
                        ActiveView.FOLDER -> "Folder View"
                        ActiveView.FAVORITE -> "Favorite Tracks"
                        ActiveView.RECENT_PLAY -> "Recent Play"
                        ActiveView.RECENT_ADD -> "Recent Add"
                        ActiveView.MOST_PLAY -> "Most Played"
                        ActiveView.DRIVE_MODE -> "Drive Mode"
                        ActiveView.LYRICS_MODE -> "Lyrics"
                        ActiveView.VIDEOS -> "Video"
                        ActiveView.PLAYLIST_DETAIL -> {
                            val pl = playlists.find { it.id == activePlaylistId }
                            pl?.name ?: "Playlist"
                        }
                    }
                }

                // Validated device music tracks
                val musicOnlyTracks: List<Track> = remember(tracks) {
                    val filtered = tracks.filter { MusicFilter.isMusicTrack(it) }.distinctBy { it.id }
                    if (filtered.isEmpty() && tracks.isNotEmpty()) tracks.distinctBy { it.id } else filtered
                }

                val recentTrackIds by playbackManager.store.recentFlow.collectAsState()

                // Compute recent play tracks ordered strictly by newest play music (most recent first)
                val recentPlayTracks: List<Track> = remember(musicOnlyTracks, recentTrackIds) {
                    val trackMap = musicOnlyTracks.associateBy { it.id }
                    val withLastPlayed = musicOnlyTracks
                        .filter { it.lastPlayed > 0L }
                        .sortedByDescending { it.lastPlayed }
                    val fromRecentStore = recentTrackIds
                        .mapNotNull { trackMap[it] }
                        .filter { it.lastPlayed == 0L }
                    val combined = (withLastPlayed + fromRecentStore).distinctBy { it.id }
                    if (combined.isNotEmpty()) combined
                    else musicOnlyTracks.filter { it.playCount > 0 }.sortedByDescending { it.playCount }
                }

                // Filtered tracks for current view & search query
                val viewTracks: List<Track> = remember(musicOnlyTracks, recentPlayTracks, activeView, activePlaylistId, playlists, searchQuery, playerSettings.smartPlaylistTrackLimit) {
                    val cutoffTime = when (playerSettings.smartPlaylistTrackLimit) {
                        "Past month" -> System.currentTimeMillis() - 30L * 24 * 60 * 60 * 1000
                        "Past 3 months" -> System.currentTimeMillis() - 90L * 24 * 60 * 60 * 1000
                        "Past 6 months" -> System.currentTimeMillis() - 180L * 24 * 60 * 60 * 1000
                        "Past year" -> System.currentTimeMillis() - 365L * 24 * 60 * 60 * 1000
                        else -> 0L
                    }

                    val base: List<Track> = when (activeView) {
                        ActiveView.HOME -> musicOnlyTracks
                        ActiveView.LIBRARY -> musicOnlyTracks.sortedWith(com.sonance.musicplayer.util.TrackComparators.TitleComparator)
                        ActiveView.FOLDER -> musicOnlyTracks
                        ActiveView.DRIVE_MODE -> musicOnlyTracks
                        ActiveView.LYRICS_MODE -> musicOnlyTracks
                        ActiveView.VIDEOS -> emptyList()
                        ActiveView.FAVORITE -> musicOnlyTracks.filter { it.isFavorite }
                        ActiveView.RECENT_PLAY -> recentPlayTracks
                        ActiveView.RECENT_ADD -> {
                            // Show newly downloaded/added/received tracks first
                            musicOnlyTracks.sortedWith(
                                compareByDescending<Track> { it.dateAdded }
                                    .thenByDescending { it.id.removePrefix("local-").removePrefix("download-").toLongOrNull() ?: 0L }
                            )
                        }
                        ActiveView.MOST_PLAY -> {
                            // Order strictly by play count descending (top played numbers first), then last played
                            musicOnlyTracks.sortedWith(
                                compareByDescending<Track> { it.playCount }
                                    .thenByDescending { it.lastPlayed }
                                    .thenBy { it.title.lowercase() }
                            )
                        }
                        ActiveView.PLAYLIST_DETAIL -> {
                            val pl = playlists.find { it.id == activePlaylistId }
                            if (pl != null) {
                                musicOnlyTracks.filter { pl.trackIds.contains(it.id) }
                            } else emptyList()
                        }
                    }

                    if (searchQuery.isBlank()) {
                        base
                    } else {
                        val q = searchQuery.trim()
                        base.filter {
                            it.title.contains(q, ignoreCase = true) ||
                                it.artist.contains(q, ignoreCase = true) ||
                                it.album.contains(q, ignoreCase = true)
                        }
                    }
                }

                var showSplashScreen by remember { mutableStateOf(intent?.action != Intent.ACTION_VIEW) }

                LaunchedEffect(Unit) {
                    if (showSplashScreen) {
                        kotlinx.coroutines.coroutineScope {
                            launch { kotlinx.coroutines.delay(450L) }
                            launch { repository.awaitInitialLoad(1500L) }
                            launch { videoRepo.awaitInitialLoad(1000L) }
                        }
                        showSplashScreen = false
                    }
                }

                // Only request notification permission once the user is actively playing audio, never on app entry
                LaunchedEffect(isPlaying, currentTrack?.id, hasAudioPermission, showSplashScreen) {
                    if (
                        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                        !showSplashScreen &&
                        hasAudioPermission &&
                        isPlaying &&
                        currentTrack != null &&
                        !checkNotificationPermission() &&
                        !notifPrefs.getBoolean("asked_post_notifications_once", false)
                    ) {
                        kotlinx.coroutines.delay(1200L)
                        if (playbackManager.isPlaying.value && !checkNotificationPermission()) {
                            notifPrefs.edit().putBoolean("asked_post_notifications_once", true).apply()
                            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        }
                    }
                }

                // Drive mode screen replaces the normal UI
                if (showSplashScreen) {
                    SplashScreen()
                } else if (isDriveModeOpen) {
                    DriveModeScreen(
                        track = currentTrack,
                        isPlaying = isPlaying,
                        onTogglePlay = { playbackManager.togglePlayPause() },
                        onPrev = { playbackManager.skipToPrevious() },
                        onNext = { playbackManager.skipToNext() },
                        onExit = { isDriveModeOpen = false },
                        theme = theme,
                        isPro = isProEffective,
                        admobEnabled = remoteSettings.admobEnabled,
                        onOpenProUpgrade = { isProUpgradeOpen = true }
                    )
                } else if (isScreenSaverOpen) {
                    MusicScreenSaverScreen(
                        track = currentTrack,
                        isPlaying = isPlaying,
                        currentPosMs = currentPosMs,
                        onTogglePlay = { playbackManager.togglePlayPause() },
                        onPrev = { playbackManager.skipToPrevious() },
                        onNext = { playbackManager.skipToNext() },
                        onSeek = { playbackManager.seekTo(it) },
                        onExit = { isScreenSaverOpen = false },
                        timeFormatPreference = playerSettings.lockScreenTimeFormat,
                        theme = theme
                    )
                } else if (isLyricsModeOpen) {
                    LyricsModeScreen(
                        track = currentTrack,
                        currentPosMs = currentPosMs,
                        onSeek = { playbackManager.seekTo(it) },
                        onClose = { isLyricsModeOpen = false },
                        theme = theme,
                        isPro = isProEffective,
                        hasKaraokeAccess = hasKaraokeAccess,
                        admobEnabled = remoteSettings.admobEnabled,
                        onOpenProUpgrade = { isProUpgradeOpen = true },
                        onUpdateLyrics = { lyrics ->
                            currentTrack?.let { repository.updateLyrics(it.id, lyrics) }
                        },
                        isKaraokeMode = isKaraokeMode,
                        onToggleKaraoke = {
                            if (!hasKaraokeAccess) {
                                isKaraokeStudioOpen = true
                            } else {
                                playbackManager.toggleKaraokeMode()
                                val isNowActive = playbackManager.isKaraokeMode.value
                                android.widget.Toast.makeText(
                                    applicationContext,
                                    if (isNowActive) "🎤 Karaoke Mode ON: Center vocals attenuated" else "Karaoke Mode turned OFF",
                                    android.widget.Toast.LENGTH_SHORT
                                ).show()
                            }
                        }
                    )
                } else if (isVoiceRecordingsOpen) {
                    VoiceRecordingsScreen(
                        theme = theme,
                        currentTrackId = currentTrack?.id,
                        isPlaying = isPlaying,
                        hasAudioPermission = hasAudioPermission,
                        onRequestAudioPermission = { requestAudioAccessOrOpenSettings() },
                        onPlayRecording = { recTrack, recList ->
                            if (currentTrack?.id == recTrack.id) {
                                playbackManager.togglePlayPause()
                            } else {
                                val idx = recList.indexOfFirst { it.id == recTrack.id }.coerceAtLeast(0)
                                playbackManager.setQueue(recList, idx)
                            }
                        },
                        onDeletedRecordingIds = { deletedIds ->
                            playbackManager.removeTracksFromQueue(deletedIds)
                        },
                        onBack = { isVoiceRecordingsOpen = false }
                    )
                } else {
                    Box(modifier = Modifier.fillMaxSize().background(theme.bgCanvas)) {
                        // Live Wallpaper Background: Custom User Photo OR Template Picture
                        if (customWallpaperUri != null) {
                            coil.compose.AsyncImage(
                                model = customWallpaperUri,
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                            Box(modifier = Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.42f)))
                        } else if (theme.coverDrawableRes != null) {
                            androidx.compose.foundation.Image(
                                painter = androidx.compose.ui.res.painterResource(id = theme.coverDrawableRes),
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize().scale(1.06f)
                            )
                            Box(modifier = Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.28f)))
                        }

                        Scaffold(
                            topBar = {
                                if (activeView == ActiveView.VIDEOS) {
                                    if (!isVideoFullscreen) {
                                        VideoTopHeaderBar(
                                            isSearchOpen = isVideoSearchOpen,
                                            searchQuery = searchQuery,
                                            onSearchQueryChange = { searchQuery = it },
                                            onToggleSearch = { open ->
                                                isVideoSearchOpen = open
                                                if (!open) searchQuery = ""
                                            },
                                            onOpenSidebar = { isSidebarOpen = true },
                                            isPro = isProEffective,
                                            onOpenPro = { isProUpgradeOpen = true },
                                            theme = theme
                                        )
                                    }
                                } else {
                                    HeaderBar(
                                        title = activeViewTitle,
                                        isHome = activeView == ActiveView.HOME,
                                        onOpenSidebar = { isSidebarOpen = true },
                                        onBack = {
                                            handleBack()
                                        },
                                        searchQuery = searchQuery,
                                        onSearchChange = { searchQuery = it },
                                        isPro = isProEffective,
                                        onOpenPro = { isProUpgradeOpen = true },
                                        onOpenEqualizer = { enterMusicSectionWithOnceRewarded { isEqualizerOpen = true } },
                                        onOpenSettings = { isSettingsOpen = true },
                                        onSortSelected = { sortKey -> currentSortBy = sortKey },
                                        onPlayAll = {
                                            if (viewTracks.isNotEmpty()) {
                                                playbackManager.setQueue(viewTracks, 0)
                                            }
                                        },
                                        onShuffleAll = {
                                            if (viewTracks.isNotEmpty()) {
                                                playbackManager.setQueue(viewTracks.shuffled(), 0)
                                            }
                                        },
                                        repeatMode = repeatMode,
                                        onToggleRepeat = { playbackManager.cycleRepeatMode() },
                                        theme = theme
                                    )
                                }
                            },
                            bottomBar = {
                                if (activeView == ActiveView.VIDEOS) {
                                    if (!isVideoFullscreen) {
                                        Column(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .background(
                                                    Brush.verticalGradient(
                                                        listOf(
                                                            Color.Transparent,
                                                            Color.Black.copy(alpha = 0.65f),
                                                            Color.Black.copy(alpha = 0.90f)
                                                        )
                                                    )
                                                )
                                                .navigationBarsPadding()
                                        ) {
                                            // Floating Pill Mini Music Player (Image 2 style)
                                            if (currentTrack != null) {
                                                VideoPillMiniPlayer(
                                                    track = currentTrack,
                                                    isPlaying = isPlaying,
                                                    onTogglePlay = { playbackManager.togglePlayPause() },
                                                    onOpenQueue = { isQueueOpen = true },
                                                    onOpenFullPlayer = { isFullPlayerOpen = true },
                                                    theme = theme
                                                )
                                            }

                                            // 3-Tab Bottom Navigation Bar (Music | Video | More)
                                            VideoBottomNavigationBar(
                                                onSelectMusic = {
                                                    isVideoSearchOpen = false
                                                    searchQuery = ""
                                                    activeView = ActiveView.HOME
                                                    activePlaylistId = null
                                                    viewBackStack.clear()
                                                    playlistIdBackStack.clear()
                                                },
                                                onSelectVideo = {},
                                                onOpenMore = { isVideoMoreSheetOpen = true }
                                            )

                                            // Single persistent AdMob Banner anchored to MainActivity
                                            AdMobBanner(
                                                isPro = isProEffective,
                                                admobEnabled = remoteSettings.admobEnabled,
                                                onOpenProUpgrade = { isProUpgradeOpen = true },
                                                theme = theme
                                            )
                                        }
                                    }
                                } else {
                                    // Show current music playing bar across all music views including Home
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .background(theme.miniPlayerBg.copy(alpha = 0.92f))
                                            .navigationBarsPadding()
                                    ) {
                                        // Mini Player (Lifted on top of AdMobBanner without Scaffold innerPadding relayout churn)
                                        if (currentTrack != null) {
                                            MiniPlayerBar(
                                                track = currentTrack,
                                                isPlaying = isPlaying,
                                                currentPosMs = currentPosMs,
                                                durationMs = durationMs,
                                                onTogglePlay = { playbackManager.togglePlayPause() },
                                                onNext = { playbackManager.skipToNext() },
                                                onOpenQueue = { isQueueOpen = true },
                                                onOpenFullPlayer = { isFullPlayerOpen = true },
                                                theme = theme
                                            )
                                        }

                                        // Single persistent AdMob Banner anchored to MainActivity
                                        AdMobBanner(
                                            isPro = isProEffective,
                                            admobEnabled = remoteSettings.admobEnabled,
                                            onOpenProUpgrade = { isProUpgradeOpen = true },
                                            theme = theme
                                        )
                                    }
                                }
                            },
                            containerColor = Color.Transparent
                        ) { innerPadding ->
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(innerPadding)
                                    .consumeWindowInsets(innerPadding)
                                    .imePadding()
                            ) {
                                if (activeView == ActiveView.HOME && searchQuery.isEmpty()) {
                                HomeScreen(
                                    tracks = musicOnlyTracks,
                                    playlists = playlists,
                                    theme = theme,
                                    showShuffleButton = playerSettings.showShuffleButton,
                                    remoteSettings = remoteSettings,
                                    currentTrack = currentTrack,
                                    isPlaying = isPlaying,
                                    isScanning = isScanning,
                                    isKaraokeActive = isKaraokeMode,
                                    isPro = isProEffective,
                                    musicBassSettings = musicBassSettings,
                                    eqSettings = eqSettings,
                                    activeAudioEffect = audioEffect,
                                    recentPlayCount = recentTrackIds.size.coerceAtLeast(musicOnlyTracks.count { it.lastPlayed > 0L || it.playCount > 0 }),
                                    mostPlayCount = musicOnlyTracks.count { it.playCount > 0 },
                                    onSelectView = { selected ->
                                        navigateTo(selected)
                                    },
                                    onSelectPlaylist = { plId ->
                                        navigateTo(ActiveView.PLAYLIST_DETAIL, plId)
                                    },
                                    onOpenCreatePlaylist = { isCreatePlaylistOpen = true },
                                    onShuffleAll = {
                                        if (musicOnlyTracks.isNotEmpty()) {
                                            RewardedAdController.markMusicPlayed(applicationContext)
                                            playbackManager.setQueue(musicOnlyTracks.shuffled(), 0)
                                        }
                                    },
                                    onOpenMusicTrim = {
                                        enterMusicSectionWithOnceRewarded {
                                            trimmingTrack = currentTrack ?: tracks.firstOrNull()
                                        }
                                    },
                                    onOpenKaraoke = {
                                        enterMusicSectionWithOnceRewarded {
                                            isKaraokeStudioOpen = true
                                        }
                                    },
                                    onOpenMusicBass = {
                                        enterMusicSectionWithOnceRewarded {
                                            isMusicBassOpen = true
                                        }
                                    },
                                    onOpenEqualizer = {
                                        enterMusicSectionWithOnceRewarded {
                                            isEqualizerOpen = true
                                        }
                                    },
                                    recentTracks = recentPlayTracks,
                                    onPlayTrack = { tr, list ->
                                        if (playbackManager.isCallInProgress()) {
                                            playbackManager.playTrack(tr, list)
                                        } else {
                                            RewardedAdController.markMusicPlayed(applicationContext)
                                            playbackManager.store.addRecent(tr.id)
                                            val idx = list.indexOfFirst { it.id == tr.id }.coerceAtLeast(0)
                                            playbackManager.setQueue(list, idx)
                                            isFullPlayerOpen = true
                                        }
                                    },
                                    onToggleFavorite = { trId ->
                                        playbackManager.toggleFavorite(trId)
                                    },
                                    onTogglePlay = { playbackManager.togglePlayPause() },
                                    onNextTrack = { playbackManager.skipToNext() },
                                    onOpenFullPlayer = { isFullPlayerOpen = true },
                                    videosCount = videoList.size,
                                    hasAudioPermission = hasAudioPermission,
                                    onRequestAudioPermission = { requestAudioAccessOrOpenSettings() },
                                    onRescanMusic = {
                                        scope.launch(Dispatchers.IO) {
                                            repository.scanMediaStore(force = true)
                                            videoRepo.scanDeviceVideos()
                                        }
                                    },
                                    onPickAudioFile = {
                                        audioFilePickerLauncher.launch(arrayOf("audio/*"))
                                    },
                                    onOpenPlayerThemes = { isPlayerThemePickerOpen = true },
                                    onOpenWallpapers = { isThemePickerOpen = true },
                                    onOpenVoiceRecords = { isVoiceRecordingsOpen = true }
                                )
                            } else if (activeView == ActiveView.VIDEOS) {
                                VideoPlayerScreen(
                                    theme = theme,
                                    onBack = { handleBack() },
                                    onPauseMusic = {
                                        playbackManager.pause()
                                    },
                                    isPro = isProEffective,
                                    admobEnabled = remoteSettings.admobEnabled,
                                    onOpenProUpgrade = { isProUpgradeOpen = true },
                                    externalSearchQuery = searchQuery,
                                    onFullscreenChanged = { isVideoFullscreen = it }
                                )
                            } else {
                                TrackListScreen(
                                    view = activeView,
                                    title = activeViewTitle,
                                    tracks = viewTracks,
                                    allPlaylists = playlists,
                                    currentTrackId = currentTrack?.id,
                                    isPlaying = isPlaying,
                                    theme = theme,
                                    showShuffleButton = playerSettings.showShuffleButton,
                                    repeatMode = repeatMode,
                                    onToggleRepeat = { playbackManager.cycleRepeatMode() },
                                    isShuffle = isShuffle,
                                    onToggleShuffle = { playbackManager.toggleShuffle() },
                                    isPro = isProEffective,
                                    admobEnabled = remoteSettings.admobEnabled,
                                    onOpenProUpgrade = { isProUpgradeOpen = true },
                                    onPlayTrack = { track, list ->
                                        if (playbackManager.isCallInProgress()) {
                                            playbackManager.playTrack(track, list)
                                        } else {
                                            RewardedAdController.markMusicPlayed(applicationContext)
                                            playbackManager.store.addRecent(track.id)
                                            if (currentTrack?.id == track.id) {
                                                // Tapping currently playing music brings up the full player interface directly
                                                isFullPlayerOpen = true
                                            } else {
                                                if (searchQuery.isNotBlank()) {
                                                    when (playerSettings.queueAfterSearching) {
                                                        "Play immediately & replace queue" -> playbackManager.setQueue(listOf(track), 0)
                                                        "Add to current queue" -> playbackManager.addToQueue(track)
                                                        "Play next" -> playbackManager.playNext(track)
                                                        else -> {
                                                            val idx = list.indexOfFirst { it.id == track.id }.coerceAtLeast(0)
                                                            playbackManager.setQueue(list, idx)
                                                        }
                                                    }
                                                } else if (playerSettings.clickTracksAddToCurrentQueue) {
                                                    playbackManager.addToQueue(track)
                                                } else {
                                                    val idx = list.indexOfFirst { it.id == track.id }.coerceAtLeast(0)
                                                    playbackManager.setQueue(list, idx)
                                                }
                                                // Open the full player interface directly
                                                isFullPlayerOpen = true
                                            }
                                        }
                                    },
                                    onToggleFavorite = { trId ->
                                        playbackManager.toggleFavorite(trId)
                                    },
                                    onAddToPlaylist = { trId, plId ->
                                        repository.addTrackToPlaylist(trId, plId)
                                    },
                                    onDeleteTrack = { trId ->
                                        val tr = repository.tracks.value.find { it.id == trId }
                                        val duplicateIds = repository.tracks.value.filter { tr != null && repository.areTracksDuplicate(it, tr) }.map { it.id }
                                        val allIds = (setOf(trId) + duplicateIds).toSet()
                                        playbackManager.removeTracksFromQueue(allIds)
                                        repository.deleteTrack(trId)
                                        android.widget.Toast.makeText(applicationContext, "Music deleted permanently from device", android.widget.Toast.LENGTH_SHORT).show()
                                    },
                                    onPlayTracks = { selTracks ->
                                        if (selTracks.isNotEmpty()) {
                                            RewardedAdController.markMusicPlayed(applicationContext)
                                            if (playbackManager.isCallInProgress()) {
                                                playbackManager.setQueue(selTracks, 0)
                                            } else {
                                                playbackManager.setQueue(selTracks, 0)
                                                isFullPlayerOpen = true
                                            }
                                        }
                                    },
                                    onAddTracksToPlaylist = { trackIds, plId ->
                                        repository.addTracksToPlaylist(trackIds, plId)
                                    },
                                    onAddTracksToFavorites = { trackIds ->
                                        repository.addTracksToFavorites(trackIds)
                                    },
                                    onDeleteTracks = { trackIds ->
                                        val idSet = trackIds.toSet()
                                        val targets = repository.tracks.value.filter { it.id in idSet }
                                        val allMatchingIds = repository.tracks.value.filter { tr ->
                                            tr.id in idSet || targets.any { target -> repository.areTracksDuplicate(tr, target) }
                                        }.map { it.id }.toSet()
                                        playbackManager.removeTracksFromQueue(allMatchingIds)
                                        repository.deleteTracks(trackIds)
                                        android.widget.Toast.makeText(applicationContext, "${trackIds.size} songs deleted permanently from device", android.widget.Toast.LENGTH_SHORT).show()
                                    },
                                    onEnqueueTracks = { selTracks ->
                                        playbackManager.addTracksToQueue(selTracks)
                                        android.widget.Toast.makeText(applicationContext, "Added ${selTracks.size} songs to queue", android.widget.Toast.LENGTH_SHORT).show()
                                    },
                                    onOpenMusicTrim = { tr ->
                                        enterMusicSectionWithOnceRewarded {
                                            trimmingTrack = tr
                                        }
                                    },
                                    onOpenLyrics = { _ ->
                                        enterMusicSectionWithOnceRewarded {
                                            isLyricsModeOpen = true
                                        }
                                    },
                                    onShuffleAll = { list ->
                                        if (list.isNotEmpty()) {
                                            RewardedAdController.markMusicPlayed(applicationContext)
                                            playbackManager.setQueue(list.shuffled(), 0)
                                            isFullPlayerOpen = true
                                        }
                                    },
                                    onSelectView = { targetView ->
                                        navigateTo(targetView, null)
                                    },
                                    onPlayNext = { tr -> playbackManager.playNext(tr) },
                                    activeSortBy = currentSortBy,
                                    onOpenScan = {
                                        scope.launch(Dispatchers.IO) {
                                            repository.scanMediaStore(force = true)
                                            videoRepo.scanDeviceVideos()
                                        }
                                    },
                                    hasAudioPermission = hasAudioPermission,
                                    onRequestAudioPermission = { requestAudioAccessOrOpenSettings() },
                                    onPickAudioFile = {
                                        audioFilePickerLauncher.launch(arrayOf("audio/*"))
                                    },
                                    onOpenCreatePlaylist = { isCreatePlaylistOpen = true }
                                )
                            }

                            // Persistent Floating Video Overlay across all views
                            if (activeView != ActiveView.VIDEOS) {
                                FloatingVideoOverlay(
                                    videoManager = globalVideoManager,
                                    onExpand = { navigateTo(ActiveView.VIDEOS) }
                                )
                            }
                        }
                    }
                        val showWallpaperSpotlight = !showSplashScreen &&
                            hasAudioPermission &&
                            !seenWallpaperPrompt &&
                            activeView == ActiveView.HOME &&
                            !isFullPlayerOpen &&
                            !isSidebarOpen &&
                            !isThemePickerOpen &&
                            !isPlayerThemePickerOpen &&
                            !isProUpgradeOpen &&
                            !isSettingsOpen &&
                            !isWidgetsOpen &&
                            !isEqualizerOpen &&
                            !isMusicBassOpen &&
                            !isKaraokeStudioOpen &&
                            !isDriveModeOpen &&
                            !isLyricsModeOpen &&
                            homeWallpaperLogoBounds != null
                        OnboardingSpotlightOverlay(
                            visible = showWallpaperSpotlight,
                            type = OnboardingSpotlightType.WALLPAPER,
                            targetBounds = homeWallpaperLogoBounds,
                            accentColor = theme.accentColor,
                            onActionClick = {
                                seenWallpaperPrompt = true
                                notifPrefs.edit().putBoolean("seen_onboarding_wallpaper_prompt_v1", true).apply()
                                isThemePickerOpen = true
                            },
                            onDismiss = {
                                seenWallpaperPrompt = true
                                notifPrefs.edit().putBoolean("seen_onboarding_wallpaper_prompt_v1", true).apply()
                            }
                        )
                    }
                }

                // Sidebar Navigation Drawer
                SidebarDrawer(
                    isOpen = isSidebarOpen,
                    onClose = { isSidebarOpen = false },
                    playlists = playlists,
                    repeatMode = repeatMode,
                    sleepTimerSec = sleepTimerSec,
                    onSelectPlaylist = { plId ->
                        navigateTo(ActiveView.PLAYLIST_DETAIL, plId)
                    },
                    onOpenCreatePlaylist = { isCreatePlaylistOpen = true },
                    onOpenEqualizer = {
                        enterMusicSectionWithOnceRewarded { isEqualizerOpen = true }
                    },
                    onToggleRepeat = { playbackManager.cycleRepeatMode() },
                    onOpenThemes = { isThemePickerOpen = true },
                    onOpenPlayerThemes = { isPlayerThemePickerOpen = true },
                    playerThemeName = playerTheme.displayName,
                    onOpenSleepTimer = { isSleepTimerOpen = true },
                    onEnterDriveMode = {
                        enterMusicSectionWithOnceRewarded { isDriveModeOpen = true }
                    },
                    onEnterLyricsMode = {
                        enterMusicSectionWithOnceRewarded { isLyricsModeOpen = true }
                    },
                    onOpenWidgets = { isWidgetsOpen = true },
                    onOpenSettings = { isSettingsOpen = true },
                    isPro = isProEffective,
                    onOpenPro = { isProUpgradeOpen = true },
                    customWallpaperUri = customWallpaperUri,
                    theme = theme,
                    onOpenVideos = {
                        playbackManager.pause()
                        navigateTo(ActiveView.VIDEOS)
                    },
                    onOpenFavorites = {
                        navigateTo(ActiveView.FAVORITE)
                    }
                )

                // Full Screen Player Sheet
                FullPlayerSheet(
                    isOpen = isFullPlayerOpen,
                    onClose = { isFullPlayerOpen = false },
                    track = currentTrack,
                    isPlaying = isPlaying,
                    currentPosMs = currentPosMs,
                    durationMs = durationMs,
                    repeatMode = repeatMode,
                    isShuffle = isShuffle,
                    playbackSpeed = playbackSpeed,
                    activeEffect = audioEffect,
                    isKaraokeMode = isKaraokeMode,
                    theme = theme,
                    showForwardBackward = playerSettings.forwardAndBackward,
                    customWallpaperUri = customWallpaperUri,
                    onTogglePlay = { playbackManager.togglePlayPause() },
                    onPrev = { playbackManager.skipToPrevious() },
                    onNext = { playbackManager.skipToNext() },
                    onSeek = { playbackManager.seekTo(it) },
                    onToggleRepeat = { playbackManager.cycleRepeatMode() },
                    onToggleShuffle = { playbackManager.toggleShuffle() },
                    onToggleFavorite = { trId -> playbackManager.toggleFavorite(trId) },
                    onSetSpeed = { playbackManager.setSpeed(it) },
                    onSetAudioEffect = { playbackManager.setAudioEffect(it) },
                    onToggleKaraoke = {
                        if (!hasKaraokeAccess) {
                            isKaraokeStudioOpen = true
                        } else {
                            playbackManager.toggleKaraokeMode()
                            val isNowActive = playbackManager.isKaraokeMode.value
                            android.widget.Toast.makeText(
                                applicationContext,
                                if (isNowActive) "🎤 Karaoke Mode ON: Center vocals attenuated" else "Karaoke Mode turned OFF",
                                android.widget.Toast.LENGTH_SHORT
                            ).show()
                        }
                    },
                    onOpenEqualizer = {
                        enterMusicSectionWithOnceRewarded { isEqualizerOpen = true }
                    },
                    onOpenSleepTimer = { isSleepTimerOpen = true },
                    onOpenLyrics = {
                        enterMusicSectionWithOnceRewarded {
                            isFullPlayerOpen = false
                            isLyricsModeOpen = true
                        }
                    },
                    onOpenQueue = { isQueueOpen = true },
                    onOpenMusicTrim = { tr ->
                        enterMusicSectionWithOnceRewarded { trimmingTrack = tr }
                    },
                    isPro = isProEffective,
                    hasKaraokeAccess = hasKaraokeAccess,
                    admobEnabled = remoteSettings.admobEnabled,
                    playerTheme = playerTheme,
                    onOpenPlayerThemes = { isPlayerThemePickerOpen = true },
                    onOpenWallpapers = { isThemePickerOpen = true },
                    onOpenProUpgrade = { isProUpgradeOpen = true },
                    onUpdateLyrics = { trId, lyrics -> repository.updateLyrics(trId, lyrics) },
                    onOpenScreenSaver = {
                        isFullPlayerOpen = false
                        isScreenSaverOpen = true
                    },
                    showThemeSpotlight = !showSplashScreen &&
                        hasAudioPermission &&
                        !seenThemePrompt &&
                        isFullPlayerOpen &&
                        currentTrack != null &&
                        !isPlayerThemePickerOpen &&
                        !isThemePickerOpen &&
                        !isProUpgradeOpen &&
                        !isEqualizerOpen &&
                        !isSleepTimerOpen &&
                        !isQueueOpen &&
                        !isDriveModeOpen &&
                        !isLyricsModeOpen,
                    onDismissThemeSpotlight = {
                        seenThemePrompt = true
                        notifPrefs.edit().putBoolean("seen_onboarding_theme_prompt_v1", true).apply()
                    }
                )

                // Queue Sheet
                QueueBottomSheet(
                    isOpen = isQueueOpen,
                    onDismiss = { isQueueOpen = false },
                    queue = playQueue,
                    currentTrackId = currentTrack?.id,
                    onSelectTrack = { tr ->
                        val idx = playQueue.indexOfFirst { it.id == tr.id }.coerceAtLeast(0)
                        playbackManager.setQueue(playQueue, idx)
                    },
                    theme = theme,
                    isPro = isProEffective,
                    admobEnabled = remoteSettings.admobEnabled,
                    onOpenProUpgrade = { isProUpgradeOpen = true }
                )

                // Equalizer Dialog
                EqualizerDialog(
                    isOpen = isEqualizerOpen,
                    onClose = {
                        isEqualizerOpen = false
                        triggerStudioToolExitRating()
                    },
                    settings = eqSettings,
                    onApplySettings = { newSettings ->
                        playbackManager.notifyStudioModalOpened()
                        repository.saveEqualizer(newSettings)
                        playbackManager.applyEqualizerSettings(newSettings)
                    },
                    theme = theme,
                    track = currentTrack,
                    isPro = isProEffective,
                    admobEnabled = remoteSettings.admobEnabled,
                    onOpenProUpgrade = { isProUpgradeOpen = true }
                )

                // Ringtone Trimmer Dialog
                RingtoneTrimmerDialog(
                    isOpen = trimmingTrack != null,
                    onClose = {
                        trimmingTrack = null
                        triggerStudioToolExitRating()
                    },
                    track = trimmingTrack,
                    theme = theme,
                    playbackManager = playbackManager,
                    repository = repository,
                    isPro = isProEffective,
                    admobEnabled = remoteSettings.admobEnabled,
                    onOpenProUpgrade = { isProUpgradeOpen = true }
                )

                // Music Bass Dialog
                MusicBassDialog(
                    isOpen = isMusicBassOpen,
                    onClose = {
                        isMusicBassOpen = false
                        triggerStudioToolExitRating()
                    },
                    track = currentTrack,
                    theme = theme,
                    playbackManager = playbackManager,
                    repository = repository,
                    isPro = isProEffective,
                    admobEnabled = remoteSettings.admobEnabled,
                    rewardedAdUnitId = remoteSettings.admobRewardedUnitId,
                    onOpenProUpgrade = { isProUpgradeOpen = true }
                )

                // Sleep Timer Dialog
                SleepTimerDialog(
                    isOpen = isSleepTimerOpen,
                    onClose = { isSleepTimerOpen = false },
                    sleepTimerSec = sleepTimerSec,
                    onSetTimerMinutes = { minutes ->
                        playbackManager.setSleepTimer(minutes)
                    },
                    theme = theme,
                    isPro = isProEffective,
                    admobEnabled = remoteSettings.admobEnabled,
                    onOpenProUpgrade = { isProUpgradeOpen = true }
                )

                // App Wallpaper Dialog
                ThemeDialog(
                    isOpen = isThemePickerOpen,
                    onClose = { isThemePickerOpen = false },
                    currentTheme = appTheme,
                    onSelectTheme = { repository.saveTheme(it) },
                    theme = theme,
                    isPro = isProEffective,
                    admobEnabled = remoteSettings.admobEnabled,
                    onOpenProUpgrade = { isProUpgradeOpen = true },
                    unlockedThemeIds = unlockedThemeIds,
                    onUnlockThemeByAd = { repository.unlockThemeByAd(it) },
                    customWallpaperUri = customWallpaperUri,
                    onSetCustomWallpaperUri = { repository.setCustomWallpaperUri(it) },
                    rewardedAdUnitId = remoteSettings.admobRewardedUnitId,
                    monthlyPriceLabel = remoteSettings.proMonthlyPrice.ifBlank { "$0.65" }
                )

                // Now Playing Player Theme Picker Dialog (5 free, 12 PRO)
                PlayerThemePickerDialog(
                    isOpen = isPlayerThemePickerOpen,
                    onClose = { isPlayerThemePickerOpen = false },
                    currentPlayerTheme = playerTheme,
                    onSelectPlayerTheme = { repository.setPlayerTheme(it) },
                    theme = theme,
                    isPro = isProEffective,
                    admobEnabled = remoteSettings.admobEnabled,
                    onOpenProUpgrade = { isProUpgradeOpen = true },
                    unlockedPlayerThemeIds = unlockedPlayerThemeIds,
                    onUnlockPlayerThemeByAd = { repository.unlockPlayerThemeByAd(it) },
                    rewardedAdUnitId = remoteSettings.admobRewardedUnitId,
                    monthlyPriceLabel = remoteSettings.proMonthlyPrice.ifBlank { "$0.65" }
                )

                // Settings Dialog
                SettingsDialog(
                    isOpen = isSettingsOpen,
                    onClose = { isSettingsOpen = false },
                    settings = playerSettings,
                    onUpdateSettings = {
                        repository.saveSettings(it)
                        playbackManager.updateSettings(it)
                    },
                    tracks = tracks,
                    onSelectTheme = { repository.saveTheme(it) },
                    onDeleteDuplicateTrack = { trId -> repository.deleteTrack(trId) },
                    remoteSettings = remoteSettings,
                    onSyncFirebase = { repository.syncFirebaseSettings() },
                    onUpdateFirebaseSettings = { updated ->
                        scope.launch {
                            repository.updateFirebaseSettings(updated)
                        }
                    },
                    userSubscription = userSubscription.copy(isPro = isProEffective),
                    onOpenProUpgrade = { isProUpgradeOpen = true },
                    onSetDevProState = { isPro -> repository.setDevProState(isPro) },
                    onOpenThemes = { isThemePickerOpen = true },
                    onOpenScreenSaver = {
                        isSettingsOpen = false
                        isScreenSaverOpen = true
                    },
                    theme = theme,
                    customWallpaperUri = customWallpaperUri,
                    admobEnabled = remoteSettings.admobEnabled
                )

                // Home Screen Widgets Gallery (10 Free + 5 PRO Widgets)
                WidgetsDialog(
                    isOpen = isWidgetsOpen,
                    onClose = { isWidgetsOpen = false },
                    currentTrack = currentTrack,
                    isPlaying = isPlaying,
                    currentPosMs = currentPosMs,
                    durationMs = durationMs,
                    isShuffle = isShuffle,
                    repeatMode = repeatMode,
                    onTogglePlay = { playbackManager.togglePlayPause() },
                    onPrev = { playbackManager.skipToPrevious() },
                    onNext = { playbackManager.skipToNext() },
                    onToggleFavorite = { trId -> playbackManager.toggleFavorite(trId) },
                    onToggleShuffle = { playbackManager.toggleShuffle() },
                    onToggleRepeat = { playbackManager.cycleRepeatMode() },
                    onOpenEqualizer = { isEqualizerOpen = true },
                    onOpenLyrics = { isLyricsModeOpen = true },
                    theme = theme,
                    customWallpaperUri = customWallpaperUri,
                    isPro = isProEffective,
                    admobEnabled = remoteSettings.admobEnabled,
                    onOpenProUpgrade = { isProUpgradeOpen = true },
                    unlockedWidgetIds = unlockedWidgetIds,
                    onUnlockWidgetByAd = { style -> repository.unlockWidgetByAd(style.id) },
                    rewardedAdUnitId = remoteSettings.admobRewardedUnitId,
                    monthlyPriceLabel = remoteSettings.proMonthlyPrice.ifBlank { "$0.65" }
                )

                // Create Playlist Dialog
                CreatePlaylistDialog(
                    isOpen = isCreatePlaylistOpen,
                    onClose = { isCreatePlaylistOpen = false },
                    onCreate = { name -> repository.createPlaylist(name) },
                    theme = theme
                )

                if (isVideoMoreSheetOpen) {
                    VideoMoreOptionsSheet(
                        onDismiss = { isVideoMoreSheetOpen = false },
                        onOpenEqualizer = {
                            isVideoMoreSheetOpen = false
                            isEqualizerOpen = true
                        },
                        onOpenThemes = {
                            isVideoMoreSheetOpen = false
                            isThemePickerOpen = true
                        },
                        onOpenSettings = {
                            isVideoMoreSheetOpen = false
                            isSettingsOpen = true
                        },
                        onScanMedia = {
                            isVideoMoreSheetOpen = false
                            scope.launch(Dispatchers.IO) {
                                repository.scanMediaStore(force = true)
                                videoRepo.scanDeviceVideos()
                            }
                        },
                        onOpenPro = {
                            isVideoMoreSheetOpen = false
                            isProUpgradeOpen = true
                        },
                        theme = theme
                    )
                }

                // Karaoke Studio Dialog (outside main view switch so Lyrics/Drive mode can open it cleanly)
                KaraokeStudioDialog(
                    isOpen = isKaraokeStudioOpen,
                    onClose = {
                        isKaraokeStudioOpen = false
                        triggerStudioToolExitRating()
                    },
                    track = currentTrack,
                    isKaraokeActive = isKaraokeMode,
                    onToggleKaraoke = {
                        playbackManager.toggleKaraokeMode()
                        val isNowActive = playbackManager.isKaraokeMode.value
                        android.widget.Toast.makeText(
                            applicationContext,
                            if (isNowActive) "🎤 Karaoke Mode ON: Center vocals attenuated" else "Karaoke Mode turned OFF",
                            android.widget.Toast.LENGTH_SHORT
                        ).show()
                    },
                    theme = theme,
                    playbackManager = playbackManager,
                    allTracks = musicOnlyTracks.ifEmpty { tracks },
                    isPlaying = isPlaying,
                    onPlayTrack = { tr ->
                        val list = musicOnlyTracks.ifEmpty { tracks }
                        playbackManager.setQueue(list, list.indexOf(tr).coerceAtLeast(0))
                    },
                    onOpenLyrics = {
                        isLyricsModeOpen = true
                    },
                    isPro = isProEffective,
                    hasKaraokeAccess = hasKaraokeAccess,
                    admobEnabled = remoteSettings.admobEnabled,
                    onOpenProUpgrade = { isProUpgradeOpen = true },
                    onUnlockKaraokeByAd = { repository.unlockKaraokeByAd() },
                    rewardedAdUnitId = remoteSettings.admobRewardedUnitId,
                    monthlyPriceLabel = remoteSettings.proMonthlyPrice.ifBlank { "$0.65" }
                )

                // Pro Upgrade & Subscription Dialog (outside main view switch so Drive/Lyrics/Karaoke can open it)
                ProUpgradeDialog(
                    isOpen = isProUpgradeOpen,
                    onClose = { isProUpgradeOpen = false },
                    subscription = userSubscription,
                    onSubscribe = { plan, price, email, provider ->
                        repository.subscribePro(plan, price, email, provider)
                    },
                    onRestorePurchases = { onRes ->
                        repository.restorePurchases(onRes)
                    },
                    theme = theme,
                    defaultMonthlyPrice = remoteSettings.proMonthlyPrice.ifBlank { "$0.65" },
                    defaultYearlyPrice = remoteSettings.proYearlyPrice.ifBlank { "$1.99" },
                    defaultOneTimePrice = remoteSettings.proLifetimePrice.ifBlank { "$4.99" }
                )

                // Rating Dialog (triggered on Studio Tool exit or Settings)
                RatingDialog(
                    isOpen = isRatingDialogOpen,
                    onClose = { isRatingDialogOpen = false },
                    theme = theme,
                    source = "studio_tool"
                )
                }
            }
        }
    }

    private var lastResumeScanTime = System.currentTimeMillis()

    override fun onResume() {
        super.onResume()
        playbackManager.setAppForeground(true)
        PersistentBannerManager.onResume()
        val now = System.currentTimeMillis()
        if (now - lastResumeScanTime > 15_000L) {
            lastResumeScanTime = now
            lifecycleScope.launch(Dispatchers.IO) {
                repository.scanMediaStore(force = true)
                com.sonance.musicplayer.video.VideoRepository.getInstance(applicationContext).scanDeviceVideos()
            }
        }
    }

    override fun onPause() {
        playbackManager.setAppForeground(false)
        PersistentBannerManager.onPause()
        super.onPause()
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        try {
            com.sonance.musicplayer.video.GlobalVideoManager.peekInstance()?.enterPictureInPictureIfActive(this)
        } catch (e: Exception) {
            android.util.Log.e("MainActivity", "Error entering PiP on user leave", e)
        }
    }

    private fun isRunningOnEmulator(): Boolean {
        val finger = android.os.Build.FINGERPRINT.lowercase()
        val model = android.os.Build.MODEL.lowercase()
        val brand = android.os.Build.BRAND.lowercase()
        val device = android.os.Build.DEVICE.lowercase()
        val product = android.os.Build.PRODUCT.lowercase()
        val hardware = android.os.Build.HARDWARE.lowercase()
        return finger.startsWith("generic")
            || finger.startsWith("unknown")
            || model.contains("google_sdk")
            || model.contains("emulator")
            || model.contains("android sdk built for x86")
            || hardware.contains("goldfish")
            || hardware.contains("ranchu")
            || product.contains("sdk_gphone")
            || product.contains("google_sdk")
            || product.contains("sdk")
            || product.contains("vbox86p")
            || (brand.startsWith("generic") && device.startsWith("generic"))
    }

    override fun onDestroy() {
        PersistentBannerManager.destroyForActivity(this)
        super.onDestroy()
        // Do NOT stop or release playback on config changes or while audio is active in background!
        if (!isChangingConfigurations && isFinishing && !playbackManager.isPlaying.value) {
            playbackManager.release()
        }
    }
}

@Composable
private fun VideoTopHeaderBar(
    isSearchOpen: Boolean,
    searchQuery: String,
    onSearchQueryChange: (String) -> Unit,
    onToggleSearch: (Boolean) -> Unit,
    onOpenSidebar: () -> Unit,
    isPro: Boolean,
    onOpenPro: () -> Unit,
    theme: ThemeConfig
) {
    val goldColor = Color(0xFFF59E0B)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .height(56.dp)
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        IconButton(
            onClick = onOpenSidebar,
            modifier = Modifier.testTag("btn_video_sidebar_toggle")
        ) {
            Icon(
                imageVector = Icons.Default.Menu,
                contentDescription = "Open navigation menu",
                tint = Color.White
            )
        }

        if (isSearchOpen) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 8.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color.Black.copy(alpha = 0.55f))
                    .border(1.dp, Color.White.copy(alpha = 0.2f), RoundedCornerShape(12.dp))
                    .padding(horizontal = 12.dp, vertical = 8.dp)
            ) {
                BasicTextField(
                    value = searchQuery,
                    onValueChange = onSearchQueryChange,
                    singleLine = true,
                    textStyle = TextStyle(color = Color.White, fontSize = 14.sp),
                    cursorBrush = SolidColor(theme.accentColor),
                    modifier = Modifier.weight(1f),
                    decorationBox = { inner ->
                        if (searchQuery.isEmpty()) {
                            Text("Search videos...", color = Color.White.copy(alpha = 0.55f), fontSize = 13.5.sp)
                        }
                        inner()
                    }
                )
                Icon(
                    imageVector = Icons.Default.Close,
                    contentDescription = "Close search",
                    tint = Color.White.copy(alpha = 0.8f),
                    modifier = Modifier
                        .size(20.dp)
                        .clickable { onToggleSearch(false) }
                )
            }
        } else {
            Spacer(modifier = Modifier.weight(1f))
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            if (!isSearchOpen) {
                IconButton(
                    onClick = { onToggleSearch(true) },
                    modifier = Modifier.testTag("btn_video_header_search")
                ) {
                    Icon(
                        imageVector = Icons.Default.Search,
                        contentDescription = "Search videos",
                        tint = Color.White,
                        modifier = Modifier.size(24.dp)
                    )
                }
            }

            IconButton(
                onClick = onOpenPro,
                modifier = Modifier.testTag("btn_video_header_crown")
            ) {
                Icon(
                    imageVector = Icons.Default.WorkspacePremium,
                    contentDescription = if (isPro) "PRO Active" else "Upgrade to PRO",
                    tint = goldColor,
                    modifier = Modifier.size(24.dp)
                )
            }
        }
    }
}

@Composable
private fun VideoPillMiniPlayer(
    track: Track?,
    isPlaying: Boolean,
    onTogglePlay: () -> Unit,
    onOpenQueue: () -> Unit,
    onOpenFullPlayer: () -> Unit,
    theme: ThemeConfig
) {
    if (track == null) return
    val pillBrush = Brush.horizontalGradient(
        colors = listOf(
            Color(0xFF1F3B3A).copy(alpha = 0.88f),
            Color(0xFF119956).copy(alpha = 0.86f)
        )
    )
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 4.dp)
            .clip(RoundedCornerShape(30.dp))
            .background(pillBrush)
            .border(0.8.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(30.dp))
            .clickable(onClick = onOpenFullPlayer)
            .padding(start = 6.dp, end = 8.dp, top = 5.dp, bottom = 5.dp)
            .testTag("video_pill_mini_player"),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .background(Color(0xFF334155))
                .border(1.dp, Color.White.copy(alpha = 0.3f), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            if (track.coverArt.isNotEmpty()) {
                coil.compose.AsyncImage(
                    model = track.coverArt,
                    contentDescription = track.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Icon(
                    imageVector = Icons.Default.MusicNote,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(20.dp)
                )
            }
        }

        Spacer(modifier = Modifier.width(10.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = track.title,
                color = Color.White,
                fontSize = 13.5.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = if (track.artist == "<unknown>" || track.artist.isBlank()) "Unknown" else track.artist,
                color = Color.White.copy(alpha = 0.72f),
                fontSize = 11.5.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        IconButton(
            onClick = onTogglePlay,
            modifier = Modifier.size(40.dp)
        ) {
            Icon(
                imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                contentDescription = if (isPlaying) "Pause" else "Play",
                tint = Color.White,
                modifier = Modifier.size(26.dp)
            )
        }

        IconButton(
            onClick = onOpenQueue,
            modifier = Modifier.size(40.dp)
        ) {
            Icon(
                imageVector = Icons.Default.QueueMusic,
                contentDescription = "Queue",
                tint = Color.White,
                modifier = Modifier.size(22.dp)
            )
        }
    }
}

@Composable
private fun VideoBottomNavigationBar(
    onSelectMusic: () -> Unit,
    onSelectVideo: () -> Unit,
    onOpenMore: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp, horizontal = 12.dp),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically
    ) {
        VideoBottomNavItem(
            icon = Icons.Default.MusicNote,
            label = "Music",
            selected = false,
            onClick = onSelectMusic,
            modifier = Modifier
                .weight(1f)
                .testTag("nav_tab_music")
        )
        VideoBottomNavItem(
            icon = Icons.Default.OndemandVideo,
            label = "Video",
            selected = true,
            onClick = onSelectVideo,
            modifier = Modifier
                .weight(1f)
                .testTag("nav_tab_video")
        )
        VideoBottomNavItem(
            icon = Icons.Default.MoreHoriz,
            label = "More",
            selected = false,
            onClick = onOpenMore,
            modifier = Modifier
                .weight(1f)
                .testTag("nav_tab_more")
        )
    }
}

@Composable
private fun VideoBottomNavItem(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val contentColor = if (selected) Color.White else Color.White.copy(alpha = 0.52f)
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = contentColor,
            modifier = Modifier.size(22.dp)
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = label,
            color = contentColor,
            fontSize = 11.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun VideoMoreOptionsSheet(
    onDismiss: () -> Unit,
    onOpenEqualizer: () -> Unit,
    onOpenThemes: () -> Unit,
    onOpenSettings: () -> Unit,
    onScanMedia: () -> Unit,
    onOpenPro: () -> Unit,
    theme: ThemeConfig
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFF111622)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = "More Options",
                color = Color.White,
                fontSize = 17.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(bottom = 8.dp)
            )
            VideoMoreRow(Icons.Default.Tune, "Equalizer", theme.accentColor, onOpenEqualizer)
            VideoMoreRow(Icons.Default.ColorLens, "App Wallpapers", Color(0xFF38BDF8), onOpenThemes, iconRes = R.drawable.ic_theme_shirt)
            VideoMoreRow(Icons.Default.Refresh, "Rescan Videos & Music", Color(0xFF10B981), onScanMedia)
            VideoMoreRow(Icons.Default.WorkspacePremium, "Upgrade to PRO", Color(0xFFF59E0B), onOpenPro)
            VideoMoreRow(Icons.Default.Settings, "Settings", Color(0xFFCBD5E1), onOpenSettings)
            Spacer(modifier = Modifier.height(8.dp))
        }
    }
}

@Composable
private fun VideoMoreRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    tint: Color,
    onClick: () -> Unit,
    iconRes: Int? = null
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (iconRes != null) {
            Icon(painter = painterResource(id = iconRes), contentDescription = null, tint = tint, modifier = Modifier.size(22.dp))
        } else {
            Icon(imageVector = icon, contentDescription = null, tint = tint, modifier = Modifier.size(22.dp))
        }
        Spacer(modifier = Modifier.width(14.dp))
        Text(text = label, color = Color.White, fontSize = 14.5.sp, fontWeight = FontWeight.Medium)
    }
}
