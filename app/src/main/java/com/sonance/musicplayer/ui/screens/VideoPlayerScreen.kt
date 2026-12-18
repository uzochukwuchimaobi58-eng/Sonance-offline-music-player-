package com.sonance.musicplayer.ui.screens

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.util.Log
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.annotation.OptIn
import androidx.compose.animation.*
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.PlaylistPlay
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.sonance.musicplayer.model.ThemeConfig
import com.sonance.musicplayer.model.Track
import com.sonance.musicplayer.util.AudioExportHelper
import com.sonance.musicplayer.video.VideoItem
import com.sonance.musicplayer.video.VideoRepository
import com.sonance.musicplayer.video.VideoThumbnailCache
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private fun hasVideoAccessPermission(context: Context): Boolean {
    return when {
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE -> {
            ContextCompat.checkSelfPermission(context, Manifest.permission.READ_MEDIA_VIDEO) == PackageManager.PERMISSION_GRANTED ||
                ContextCompat.checkSelfPermission(context, Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED) == PackageManager.PERMISSION_GRANTED
        }
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU -> {
            ContextCompat.checkSelfPermission(context, Manifest.permission.READ_MEDIA_VIDEO) == PackageManager.PERMISSION_GRANTED
        }
        else -> {
            ContextCompat.checkSelfPermission(context, Manifest.permission.READ_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED
        }
    }
}

/**
 * Modern In-App Offline Video Player:
 * - Embedded responsive player in portrait with all videos showing right below
 * - Seamless playlist-driven ExoPlayer (Fixes next/prev video audio desync & surface freezing)
 * - Screen Size modes (Fit 16:9 / Zoom Fullscreen / Stretch Fill)
 * - True immersive Fullscreen with auto-rotate (Sensor / Landscape / Portrait)
 * - Every video has its own side 3-dot tools menu (Cutter, Loop, Speed, Details, Share)
 * - In-fullscreen video drawer to browse and switch all videos without exiting
 */
@OptIn(UnstableApi::class)
@Composable
fun VideoPlayerScreen(
    theme: ThemeConfig,
    onBack: () -> Unit,
    onPauseMusic: () -> Unit,
    isPro: Boolean = false,
    admobEnabled: Boolean = true,
    onOpenProUpgrade: () -> Unit = {},
    externalSearchQuery: String = "",
    onFullscreenChanged: (Boolean) -> Unit = {}
) {
    val context = LocalContext.current
    val view = LocalView.current
    val activity = context as? Activity
    val scope = rememberCoroutineScope()
    val videoRepo = remember { VideoRepository.getInstance(context) }
    val videos by videoRepo.videos.collectAsState()
    val isScanning by videoRepo.isScanning.collectAsState()
    val globalVideoManager = remember { com.sonance.musicplayer.video.GlobalVideoManager.getInstance(context) }
    val globalLooping by globalVideoManager.isLooping.collectAsState()

    var activeVideoIndex by remember { mutableIntStateOf(0) }
    var trimmingVideo by remember { mutableStateOf<VideoItem?>(null) }
    var detailsVideo by remember { mutableStateOf<VideoItem?>(null) }
    var isConverterOpen by remember { mutableStateOf(false) }
    var convertingVideo by remember { mutableStateOf<VideoItem?>(null) }
    var selectedFolder by remember { mutableStateOf<String?>(null) }
    var sortMode by remember { mutableStateOf("newest") }
    var showFolderMenu by remember { mutableStateOf(false) }
    var showSortMenu by remember { mutableStateOf(false) }
    var showHeaderToolsMenu by remember { mutableStateOf(false) }

    // Interstitial ads disabled per user preference
    fun runDirect(action: () -> Unit) {
        action()
    }

    // Playback and UI states
    var isPlaying by remember { mutableStateOf(false) }
    var currentPositionMs by remember { mutableLongStateOf(0L) }
    var durationMs by remember { mutableLongStateOf(0L) }
    var showControls by remember { mutableStateOf(true) }

    // Screen sizing: FIT (original 16:9), ZOOM (fill display without borders), FILL (stretch)
    var resizeMode by remember { mutableIntStateOf(AspectRatioFrameLayout.RESIZE_MODE_FIT) }
    var screenSizeLabel by remember { mutableStateOf("Fit (16:9)") }

    // Fullscreen & Auto-rotate states
    var isFullscreen by remember { mutableStateOf(false) }
    // 0 = Auto-Rotate Sensor (rotates with device tilt), 1 = System / User Preference
    var autoRotateMode by remember { mutableIntStateOf(0) }
    var showFullscreenQueue by remember { mutableStateOf(false) }

    var playbackSpeed by remember { mutableFloatStateOf(1.0f) }
    var isMuted by remember { mutableStateOf(false) }
    var isLooping by remember { mutableStateOf(false) }
    var bannerMessage by remember { mutableStateOf<String?>(null) }
    var showToolsMenu by remember { mutableStateOf(false) }

    fun showToastBadge(msg: String) {
        bannerMessage = msg
        scope.launch {
            delay(2200)
            if (bannerMessage == msg) bannerMessage = null
        }
    }

    var hasSelectedVideo by remember { mutableStateOf(false) }
    var pendingAutoPlayUri by remember { mutableStateOf<Uri?>(null) }
    val latestVideos by rememberUpdatedState(videos)

    // Single persistent ExoPlayer instance with proper audio attributes and focus handling
    val exoPlayer = remember {
        ExoPlayer.Builder(context).build().apply {
            playWhenReady = false
            setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(C.USAGE_MEDIA)
                    .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
                    .build(),
                true // handleAudioFocus = true pauses background music automatically
            )
        }
    }

    // Keep active video synchronized with playlist only when user has selected a video
    val activeVideo = remember(videos, activeVideoIndex, hasSelectedVideo) {
        if (hasSelectedVideo && videos.isNotEmpty() && activeVideoIndex in videos.indices) {
            videos[activeVideoIndex]
        } else null
    }

    // Switch video cleanly using native ExoPlayer seek
    fun playVideoAtIndex(index: Int) {
        val currentList = latestVideos
        if (currentList.isEmpty()) return
        val targetIdx = index.coerceIn(0, currentList.size - 1)
        activeVideoIndex = targetIdx
        hasSelectedVideo = true
        onPauseMusic()
        try {
            if (exoPlayer.mediaItemCount != currentList.size) {
                val mediaItems = currentList.map { v ->
                    MediaItem.Builder()
                        .setUri(v.uri)
                        .setMediaId("${v.id}_${v.uri}")
                        .build()
                }
                exoPlayer.setMediaItems(mediaItems, targetIdx, 0L)
                exoPlayer.prepare()
            } else {
                exoPlayer.seekTo(targetIdx, 0L)
            }
            exoPlayer.play()
        } catch (t: Throwable) {
            Log.w("VideoPlayerScreen", "Safe catch playing video index $targetIdx: ${t.message}")
            showToastBadge("Unable to play this video format")
        }
    }

    // Prepare playlist in ExoPlayer only when a video is actively playing or auto-playing after pick
    LaunchedEffect(videos, pendingAutoPlayUri, hasSelectedVideo) {
        if (videos.isNotEmpty() && (hasSelectedVideo || pendingAutoPlayUri != null)) {
            val pendingIdx = pendingAutoPlayUri?.let { targetUri ->
                videos.indexOfFirst { it.uri == targetUri }
            } ?: -1
            val validIndex = if (pendingIdx >= 0) pendingIdx else activeVideoIndex.coerceIn(0, videos.size - 1)
            val currentPos = if (pendingIdx >= 0) 0L else exoPlayer.currentPosition.coerceAtLeast(0L)
            val wasPlaying = exoPlayer.isPlaying

            try {
                val mediaItems = videos.map { v ->
                    MediaItem.Builder()
                        .setUri(v.uri)
                        .setMediaId("${v.id}_${v.uri}")
                        .build()
                }
                exoPlayer.setMediaItems(mediaItems, validIndex, currentPos)
                exoPlayer.prepare()
                if (pendingIdx >= 0) {
                    pendingAutoPlayUri = null
                    activeVideoIndex = validIndex
                    hasSelectedVideo = true
                    onPauseMusic()
                    exoPlayer.play()
                } else if (hasSelectedVideo && wasPlaying) {
                    exoPlayer.play()
                }
            } catch (t: Throwable) {
                Log.w("VideoPlayerScreen", "Safe catch preparing video playlist: ${t.message}")
            }
        }
    }

    fun playNextVideo() {
        val currentList = latestVideos
        if (currentList.isEmpty()) return
        val nextIdx = (activeVideoIndex + 1) % currentList.size
        playVideoAtIndex(nextIdx)
        showToastBadge("Next: ${currentList[nextIdx].title}")
    }

    fun playPreviousVideo() {
        val currentList = latestVideos
        if (currentList.isEmpty()) return
        if (exoPlayer.currentPosition > 3000L) {
            exoPlayer.seekTo(0L)
        } else {
            val prevIdx = if (activeVideoIndex > 0) activeVideoIndex - 1 else currentList.size - 1
            playVideoAtIndex(prevIdx)
            showToastBadge("Prev: ${currentList[prevIdx].title}")
        }
    }

    // Setup ExoPlayer lifecycle and listener
    DisposableEffect(exoPlayer) {
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
            }

            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                val currentIdx = exoPlayer.currentMediaItemIndex
                if (currentIdx in latestVideos.indices) {
                    activeVideoIndex = currentIdx
                }
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_READY) {
                    val d = exoPlayer.duration
                    if (d > 0) durationMs = d
                }
            }

            override fun onPlayerError(error: androidx.media3.common.PlaybackException) {
                Log.w("VideoPlayerScreen", "ExoPlayer playback notice: ${error.message}")
                showToastBadge("Could not play selected video")
            }
        }
        exoPlayer.addListener(listener)

        onDispose {
            onFullscreenChanged(false)
            exoPlayer.removeListener(listener)
            exoPlayer.stop()
            exoPlayer.release()
            activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            activity?.window?.let { window ->
                WindowCompat.getInsetsController(window, view).show(WindowInsetsCompat.Type.systemBars())
            }
        }
    }

    // Fullscreen Orientation & System Insets handling (no orientation restrictions for large screen / Android 16 compatibility)
    LaunchedEffect(isFullscreen, autoRotateMode) {
        onFullscreenChanged(isFullscreen)
        val window = activity?.window
        if (isFullscreen) {
            activity?.requestedOrientation = when (autoRotateMode) {
                0 -> ActivityInfo.SCREEN_ORIENTATION_SENSOR // Auto-rotate with phone sensor
                else -> ActivityInfo.SCREEN_ORIENTATION_FULL_USER // Respect user / system rotation
            }
            if (window != null) {
                val controller = WindowCompat.getInsetsController(window, view)
                controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                controller.hide(WindowInsetsCompat.Type.systemBars())
            }
        } else {
            activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            if (window != null) {
                WindowCompat.getInsetsController(window, view).show(WindowInsetsCompat.Type.systemBars())
            }
        }
    }

    // Ticking position updater
    LaunchedEffect(exoPlayer, isPlaying) {
        while (true) {
            if (exoPlayer.isPlaying) {
                currentPositionMs = exoPlayer.currentPosition
                val d = exoPlayer.duration
                if (d > 0) durationMs = d
            }
            delay(350)
        }
    }

    // Auto-hide controls timer
    LaunchedEffect(showControls, isPlaying) {
        if (showControls && isPlaying) {
            delay(3600)
            showControls = false
        }
    }

    // Google Play compliant zero-permission Android Video Picker
    val videoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia()
    ) { uris: List<Uri> ->
        if (uris.isNotEmpty()) {
            scope.launch {
                uris.forEach { uri ->
                    try {
                        context.contentResolver.takePersistableUriPermission(
                            uri,
                            Intent.FLAG_GRANT_READ_URI_PERMISSION
                        )
                    } catch (e: Exception) {
                        Log.w("VideoPlayerScreen", "Persistable permission notice", e)
                    }
                }
                pendingAutoPlayUri = uris.first()
                videoRepo.addCustomVideos(uris)
                showToastBadge("Added ${uris.size} video${if (uris.size > 1) "s" else ""}")
            }
        }
    }

    // SAF Document Video Picker (persistent across reboots for any local video folder/file)
    val videoDocumentPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris: List<Uri> ->
        if (uris.isNotEmpty()) {
            scope.launch {
                uris.forEach { uri ->
                    try {
                        context.contentResolver.takePersistableUriPermission(
                            uri,
                            Intent.FLAG_GRANT_READ_URI_PERMISSION
                        )
                    } catch (e: Exception) {
                        Log.w("VideoPlayerScreen", "Persistable document permission notice", e)
                    }
                }
                pendingAutoPlayUri = uris.first()
                videoRepo.addCustomVideos(uris)
                showToastBadge("Added ${uris.size} video${if (uris.size > 1) "s" else ""}")
            }
        }
    }

    // Google Play compliant SAF Video Folder linker (persistent read access for auto-listing)
    val videoFolderLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { treeUri: Uri? ->
        if (treeUri != null) {
            scope.launch {
                try {
                    context.contentResolver.takePersistableUriPermission(
                        treeUri,
                        Intent.FLAG_GRANT_READ_URI_PERMISSION
                    )
                } catch (e: Exception) {
                    Log.w("VideoPlayerScreen", "Persistable tree permission notice", e)
                }
                videoRepo.addVideoFolderTree(treeUri)
                showToastBadge("Video folder linked — videos load automatically")
            }
        }
    }

    val videoPermissionsToRequest = remember {
        when {
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE -> arrayOf(
                Manifest.permission.READ_MEDIA_VIDEO,
                Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED
            )
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU -> arrayOf(
                Manifest.permission.READ_MEDIA_VIDEO
            )
            else -> arrayOf(
                Manifest.permission.READ_EXTERNAL_STORAGE
            )
        }
    }

    var videoAccessGranted by remember { mutableStateOf(hasVideoAccessPermission(context)) }
    var videoPermissionPrompted by remember { mutableStateOf(false) }

    val videoPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { _ ->
        val grantedNow = hasVideoAccessPermission(context)
        videoAccessGranted = grantedNow
        if (grantedNow) {
            scope.launch {
                videoRepo.scanDeviceVideos()
            }
        }
    }

    fun requestVideoAccessOrOpenSettings() {
        if (hasVideoAccessPermission(context)) {
            videoAccessGranted = true
            scope.launch {
                videoRepo.scanDeviceVideos()
            }
            return
        }
        val canAskAgain = !videoPermissionPrompted || (activity != null && videoPermissionsToRequest.any {
            ActivityCompat.shouldShowRequestPermissionRationale(activity, it)
        })
        if (canAskAgain) {
            videoPermissionPrompted = true
            videoPermissionLauncher.launch(videoPermissionsToRequest)
        } else {
            Toast.makeText(
                context,
                "Enable Photos & Videos permission in Settings",
                Toast.LENGTH_LONG
            ).show()
            try {
                val settingsIntent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                    data = Uri.fromParts("package", context.packageName, null)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(settingsIntent)
            } catch (_: Throwable) {}
        }
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                val grantedNow = hasVideoAccessPermission(context)
                val hadAccess = videoAccessGranted
                videoAccessGranted = grantedNow
                if (grantedNow && (!hadAccess || videos.isEmpty())) {
                    scope.launch {
                        videoRepo.scanDeviceVideos()
                    }
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(Unit) {
        val grantedNow = hasVideoAccessPermission(context)
        videoAccessGranted = grantedNow
        if (grantedNow) {
            if (!isScanning) {
                videoRepo.scanDeviceVideos()
            }
        } else if (!videoPermissionPrompted) {
            videoPermissionPrompted = true
            videoPermissionLauncher.launch(videoPermissionsToRequest)
        }
    }

    // Hardware back press handler
    BackHandler {
        when {
            showFullscreenQueue -> showFullscreenQueue = false
            trimmingVideo != null -> trimmingVideo = null
            detailsVideo != null -> detailsVideo = null
            isFullscreen -> isFullscreen = false
            hasSelectedVideo -> {
                exoPlayer.pause()
                hasSelectedVideo = false
            }
            else -> onBack()
        }
    }


    val formatTime: (Long) -> String = { ms ->
        val totalSec = (ms / 1000).coerceAtLeast(0)
        val m = totalSec / 60
        val s = totalSec % 60
        String.format("%02d:%02d", m, s)
    }

    // Root Container (transparent in portrait so MainActivity wallpaper shows identically to Image 2)
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(if (isFullscreen) Color.Black else Color.Transparent)
    ) {
        if (isFullscreen) {
            // ================= FULLSCREEN THEATER MODE =================
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black)
                    .pointerInput(Unit) {
                        detectTapGestures(onTap = { showControls = !showControls })
                    }
                    .testTag("fullscreen_video_view")
            ) {
                // Video Surface
                AndroidView(
                    factory = { ctx ->
                        PlayerView(ctx).apply {
                            player = exoPlayer
                            useController = false
                            this.resizeMode = resizeMode
                            setShutterBackgroundColor(android.graphics.Color.TRANSPARENT)
                            layoutParams = FrameLayout.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.MATCH_PARENT
                            )
                        }
                    },
                    update = { view ->
                        if (view.player != exoPlayer) view.player = exoPlayer
                        view.resizeMode = resizeMode
                    },
                    modifier = Modifier.fillMaxSize()
                )

                // Temporary Banner message overlay
                bannerMessage?.let { msg ->
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .padding(top = 40.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(Color.Black.copy(alpha = 0.85f))
                            .border(1.dp, Color(0xFF22C55E), RoundedCornerShape(8.dp))
                            .padding(horizontal = 14.dp, vertical = 6.dp)
                    ) {
                        Text(text = msg, color = Color(0xFF22C55E), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }

                // Fullscreen Controls Overlay
                AnimatedVisibility(
                    visible = showControls,
                    enter = fadeIn(),
                    exit = fadeOut(),
                    modifier = Modifier.fillMaxSize()
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.Black.copy(alpha = 0.5f))
                    ) {
                        // Top Fullscreen Bar
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .align(Alignment.TopCenter)
                                .statusBarsPadding()
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(
                                onClick = { isFullscreen = false },
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(CircleShape)
                                    .background(Color.Black.copy(alpha = 0.6f))
                                    .testTag("btn_exit_fullscreen")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.FullscreenExit,
                                    contentDescription = "Exit Fullscreen",
                                    tint = Color.White
                                )
                            }

                            Spacer(modifier = Modifier.width(12.dp))

                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = activeVideo?.title ?: "Video",
                                    color = Color.White,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${activeVideo?.resolution ?: "HD"} • Screen: $screenSizeLabel",
                                    color = Color(0xFF22C55E),
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Medium
                                )
                            }

                            // Screen Size Mode Button
                            IconButton(
                                onClick = {
                                    when (resizeMode) {
                                        AspectRatioFrameLayout.RESIZE_MODE_FIT -> {
                                            resizeMode = AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                                            screenSizeLabel = "Zoom (Full)"
                                            showToastBadge("Screen Size: Zoom (Full)")
                                        }
                                        AspectRatioFrameLayout.RESIZE_MODE_ZOOM -> {
                                            resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FILL
                                            screenSizeLabel = "Stretch (Fill)"
                                            showToastBadge("Screen Size: Stretch (Fill)")
                                        }
                                        else -> {
                                            resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                                            screenSizeLabel = "Fit (16:9)"
                                            showToastBadge("Screen Size: Fit (16:9)")
                                        }
                                    }
                                },
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .background(Color.Black.copy(alpha = 0.6f))
                            ) {
                                Icon(
                                    imageVector = Icons.Default.AspectRatio,
                                    contentDescription = "Screen Size",
                                    tint = Color(0xFF22C55E),
                                    modifier = Modifier.size(19.dp)
                                )
                            }

                            Spacer(modifier = Modifier.width(6.dp))

                            // Auto Rotate Button
                            IconButton(
                                onClick = {
                                    autoRotateMode = (autoRotateMode + 1) % 2
                                    val modeText = if (autoRotateMode == 0) {
                                        "Auto-Rotate: Sensor (Dynamic)"
                                    } else {
                                        "Auto-Rotate: System Preference"
                                    }
                                    showToastBadge(modeText)
                                },
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .background(Color.Black.copy(alpha = 0.6f))
                            ) {
                                Icon(
                                    imageVector = Icons.Default.ScreenRotation,
                                    contentDescription = "Auto Rotate",
                                    tint = if (autoRotateMode == 0) Color(0xFF22C55E) else Color.White,
                                    modifier = Modifier.size(19.dp)
                                )
                            }

                            Spacer(modifier = Modifier.width(6.dp))

                            // "All Videos" Drawer Toggle Button
                            IconButton(
                                onClick = { showFullscreenQueue = !showFullscreenQueue },
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .background(Color.Black.copy(alpha = 0.6f))
                            ) {
                                Icon(
                                    imageVector = Icons.Default.VideoLibrary,
                                    contentDescription = "All Videos",
                                    tint = if (showFullscreenQueue) Color(0xFF22C55E) else Color.White,
                                    modifier = Modifier.size(19.dp)
                                )
                            }

                            Spacer(modifier = Modifier.width(6.dp))

                            // 3-Dot Tools Menu
                            Box {
                                IconButton(
                                    onClick = { showToolsMenu = true },
                                    modifier = Modifier
                                        .size(36.dp)
                                        .clip(CircleShape)
                                        .background(Color.Black.copy(alpha = 0.6f))
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.MoreVert,
                                        contentDescription = "Video tools",
                                        tint = Color.White,
                                        modifier = Modifier.size(19.dp)
                                    )
                                }

                                DropdownMenu(
                                    expanded = showToolsMenu,
                                    onDismissRequest = { showToolsMenu = false },
                                    modifier = Modifier.background(Color(0xFF161922))
                                ) {
                                    DropdownMenuItem(
                                        text = { Text("Video Cutter / Trim", color = Color.White) },
                                        leadingIcon = { Icon(Icons.Default.ContentCut, contentDescription = null, tint = Color(0xFF22C55E)) },
                                        onClick = {
                                            showToolsMenu = false
                                            trimmingVideo = activeVideo
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text(if (isLooping) "Disable Video Loop" else "Enable Video Loop", color = Color.White) },
                                        leadingIcon = {
                                            Icon(
                                                imageVector = Icons.Default.Repeat,
                                                contentDescription = null,
                                                tint = if (isLooping) Color(0xFF22C55E) else Color.White
                                            )
                                        },
                                        onClick = {
                                            showToolsMenu = false
                                            isLooping = !isLooping
                                            exoPlayer.repeatMode = if (isLooping) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_OFF
                                            showToastBadge(if (isLooping) "Video Loop: ON" else "Video Loop: OFF")
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Video Info & Details", color = Color.White) },
                                        leadingIcon = { Icon(Icons.Default.Info, contentDescription = null, tint = Color(0xFF38BDF8)) },
                                        onClick = {
                                            showToolsMenu = false
                                            detailsVideo = activeVideo
                                        }
                                    )
                                }
                            }
                        }

                        // Center Controls (Rewind 10s, Big Play/Pause, Forward 10s)
                        Row(
                            modifier = Modifier.align(Alignment.Center),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(36.dp)
                        ) {
                            IconButton(
                                onClick = {
                                    val newPos = (exoPlayer.currentPosition - 10000).coerceAtLeast(0)
                                    exoPlayer.seekTo(newPos)
                                    currentPositionMs = newPos
                                    showToastBadge("<< 10s")
                                },
                                modifier = Modifier
                                    .size(52.dp)
                                    .clip(CircleShape)
                                    .background(Color.Black.copy(alpha = 0.6f))
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Replay10,
                                    contentDescription = "Rewind 10s",
                                    tint = Color.White,
                                    modifier = Modifier.size(32.dp)
                                )
                            }

                            Box(
                                modifier = Modifier
                                    .size(72.dp)
                                    .clip(CircleShape)
                                    .background(Color(0xFF22C55E))
                                    .clickable {
                                        if (isPlaying) exoPlayer.pause() else exoPlayer.play()
                                    }
                                    .testTag("btn_fullscreen_play_pause"),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                                    contentDescription = if (isPlaying) "Pause" else "Play",
                                    tint = Color.Black,
                                    modifier = Modifier.size(42.dp)
                                )
                            }

                            IconButton(
                                onClick = {
                                    val newPos = (exoPlayer.currentPosition + 10000).coerceAtMost(durationMs)
                                    exoPlayer.seekTo(newPos)
                                    currentPositionMs = newPos
                                    showToastBadge("10s >>")
                                },
                                modifier = Modifier
                                    .size(52.dp)
                                    .clip(CircleShape)
                                    .background(Color.Black.copy(alpha = 0.6f))
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Forward10,
                                    contentDescription = "Forward 10s",
                                    tint = Color.White,
                                    modifier = Modifier.size(32.dp)
                                )
                            }
                        }

                        // Bottom Fullscreen Controls
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .align(Alignment.BottomCenter)
                                .navigationBarsPadding()
                                .padding(horizontal = 16.dp, vertical = 10.dp)
                        ) {
                            // Time Bar
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = formatTime(currentPositionMs),
                                    color = Color.White,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = formatTime(durationMs),
                                    color = Color(0xFFA1A1AA),
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }

                            Slider(
                                value = if (durationMs > 0L) {
                                    (currentPositionMs.toFloat() / durationMs.toFloat()).takeIf { it.isFinite() }?.coerceIn(0f, 1f) ?: 0f
                                } else 0f,
                                onValueChange = { frac ->
                                    val target = (frac.coerceIn(0f, 1f) * durationMs.coerceAtLeast(0L)).toLong()
                                    currentPositionMs = target
                                    exoPlayer.seekTo(target)
                                },
                                colors = SliderDefaults.colors(
                                    thumbColor = Color(0xFF22C55E),
                                    activeTrackColor = Color(0xFF22C55E),
                                    inactiveTrackColor = Color.White.copy(alpha = 0.25f)
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(26.dp)
                            )

                            // Action Row
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                // Previous / Next
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    IconButton(
                                        onClick = { playPreviousVideo() }
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.SkipPrevious,
                                            contentDescription = "Previous Video",
                                            tint = Color.White,
                                            modifier = Modifier.size(24.dp)
                                        )
                                    }

                                    IconButton(
                                        onClick = { playNextVideo() },
                                        modifier = Modifier.size(38.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.SkipNext,
                                            contentDescription = "Next Video",
                                            tint = Color.White,
                                            modifier = Modifier.size(24.dp)
                                        )
                                    }

                                    IconButton(
                                        onClick = {
                                            isLooping = !isLooping
                                            exoPlayer.repeatMode = if (isLooping) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_OFF
                                            showToastBadge(if (isLooping) "Loop: ON" else "Loop: OFF")
                                        },
                                        modifier = Modifier.size(38.dp)
                                    ) {
                                        Icon(
                                            imageVector = if (isLooping) Icons.Default.RepeatOne else Icons.Default.Repeat,
                                            contentDescription = "Loop Video",
                                            tint = if (isLooping) Color(0xFF22C55E) else Color.White,
                                            modifier = Modifier.size(22.dp)
                                        )
                                    }
                                }

                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    // Speed Chip
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(Color.Black.copy(alpha = 0.6f))
                                            .clickable {
                                                playbackSpeed = when (playbackSpeed) {
                                                    1.0f -> 1.25f
                                                    1.25f -> 1.5f
                                                    1.5f -> 2.0f
                                                    2.0f -> 0.5f
                                                    0.5f -> 0.75f
                                                    else -> 1.0f
                                                }
                                                exoPlayer.setPlaybackSpeed(playbackSpeed)
                                                showToastBadge("Speed: ${playbackSpeed}x")
                                            }
                                            .padding(horizontal = 8.dp, vertical = 6.dp)
                                    ) {
                                        Text(
                                            text = "${playbackSpeed}x",
                                            color = Color(0xFF22C55E),
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }

                                    IconButton(
                                        onClick = {
                                            isMuted = !isMuted
                                            exoPlayer.volume = if (isMuted) 0f else 1f
                                            showToastBadge(if (isMuted) "Muted" else "Unmuted")
                                        },
                                        modifier = Modifier.size(36.dp)
                                    ) {
                                        Icon(
                                            imageVector = if (isMuted) Icons.Default.VolumeOff else Icons.Default.VolumeUp,
                                            contentDescription = "Mute",
                                            tint = if (isMuted) Color(0xFFEF4444) else Color.White
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Quick In-Fullscreen Video Drawer / Carousel
                AnimatedVisibility(
                    visible = showFullscreenQueue,
                    enter = slideInVertically(initialOffsetY = { it }),
                    exit = slideOutVertically(targetOffsetY = { it }),
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                ) {
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding(),
                        color = Color(0xFF141720).copy(alpha = 0.95f),
                        shape = RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp)
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "All Videos (${videos.size})",
                                    color = Color.White,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                IconButton(
                                    onClick = { showFullscreenQueue = false }
                                ) {
                                    Icon(Icons.Default.Close, contentDescription = "Close", tint = Color.White)
                                }
                            }

                            Spacer(modifier = Modifier.height(10.dp))

                            LazyRow(
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                itemsIndexed(
                                    videos.distinctBy { "${it.id}_${it.uri}" },
                                    key = { _, v -> "${v.id}_${v.uri}" },
                                    contentType = { _, _ -> "video_queue_chip" }
                                ) { idx, v ->
                                    val isSelected = idx == activeVideoIndex
                                    Column(
                                        modifier = Modifier
                                            .width(130.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(if (isSelected) Color(0xFF22C55E).copy(alpha = 0.2f) else Color(0xFF1C202B))
                                            .border(
                                                width = if (isSelected) 1.5.dp else 1.dp,
                                                color = if (isSelected) Color(0xFF22C55E) else Color.White.copy(alpha = 0.1f),
                                                shape = RoundedCornerShape(10.dp)
                                            )
                                            .clickable {
                                                playVideoAtIndex(idx)
                                                showFullscreenQueue = false
                                            }
                                            .padding(6.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(72.dp)
                                                .clip(RoundedCornerShape(8.dp))
                                        ) {
                                            VideoThumbnailView(video = v, modifier = Modifier.fillMaxSize())
                                        }
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Text(
                                            text = v.title,
                                            color = Color.White,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = v.formattedDuration,
                                            color = if (isSelected) Color(0xFF22C55E) else Color(0xFF8E8E93),
                                            fontSize = 10.sp
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        } else {
            // ================= CLEAN PORTRAIT VIDEO LIST (Exact Image 2 Design) =================
            val folderNames = remember(videos) {
                videos.mapNotNull { v ->
                    val p = v.path
                    if (p.contains("/")) p.substringBeforeLast('/').substringAfterLast('/').takeIf { it.isNotBlank() }
                    else null
                }.distinct().sorted()
            }

            val filteredVideos = remember(videos, externalSearchQuery, selectedFolder, sortMode) {
                val q = externalSearchQuery.trim()
                val folderFiltered = videos.distinctBy { it.uri.toString() }.filter { v ->
                    val matchesSearch = q.isEmpty() || v.title.contains(q, ignoreCase = true)
                    val folder = v.path.substringBeforeLast('/', "").substringAfterLast('/', "")
                    val matchesFolder = selectedFolder == null || folder.equals(selectedFolder, ignoreCase = true)
                    matchesSearch && matchesFolder
                }
                when (sortMode) {
                    "title" -> folderFiltered.sortedBy { it.title.lowercase() }
                    "size" -> folderFiltered.sortedByDescending { it.sizeBytes }
                    "duration" -> folderFiltered.sortedByDescending { it.durationMs }
                    else -> folderFiltered
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .imePadding()
            ) {
                // Sub-Header Row: "275 Videos" on left + 4 clean action icons on right
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 8.dp, top = 4.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(
                            text = "${filteredVideos.size} Videos",
                            color = Color.White,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (selectedFolder != null) {
                            Spacer(modifier = Modifier.width(8.dp))
                            Surface(
                                onClick = { selectedFolder = null },
                                shape = RoundedCornerShape(10.dp),
                                color = Color.White.copy(alpha = 0.16f)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = selectedFolder!!,
                                        color = Color.White,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 1
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Icon(
                                        imageVector = Icons.Default.Close,
                                        contentDescription = "Clear folder filter",
                                        tint = Color.White,
                                        modifier = Modifier.size(12.dp)
                                    )
                                }
                            }
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        // 0. Quick Android Video Picker button (Always visible in portrait header)
                        IconButton(
                            onClick = {
                                videoPickerLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)
                                )
                            },
                            modifier = Modifier
                                .size(40.dp)
                                .testTag("btn_video_android_picker")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Add,
                                contentDescription = "Select videos using Android Picker",
                                tint = theme.accentColor,
                                modifier = Modifier.size(23.dp)
                            )
                        }

                        // 1. Floating / PiP Video Toggle or Video Import
                        IconButton(
                            onClick = {
                                val target = activeVideo ?: filteredVideos.firstOrNull()
                                if (globalLooping) {
                                    globalVideoManager.dismissFloating()
                                    showToastBadge("Floating video closed")
                                } else if (target != null) {
                                    onPauseMusic()
                                    globalVideoManager.startLoopingVideo(target)
                                    showToastBadge("Floating video: ${target.title}")
                                } else {
                                    videoPickerLauncher.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)
                                    )
                                }
                            },
                            modifier = Modifier
                                .size(40.dp)
                                .testTag("btn_video_pip_toggle")
                        ) {
                            Icon(
                                imageVector = Icons.Default.PictureInPictureAlt,
                                contentDescription = "Floating Video Mode",
                                tint = if (globalLooping) theme.accentColor else Color.White,
                                modifier = Modifier.size(21.dp)
                            )
                        }

                        // 2. Folder Filter Menu
                        Box {
                            IconButton(
                                onClick = { showFolderMenu = true },
                                modifier = Modifier
                                    .size(40.dp)
                                    .testTag("btn_video_folder_filter")
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Folder,
                                    contentDescription = "Filter by folder",
                                    tint = if (selectedFolder != null) theme.accentColor else Color.White,
                                    modifier = Modifier.size(21.dp)
                                )
                            }
                            DropdownMenu(
                                expanded = showFolderMenu,
                                onDismissRequest = { showFolderMenu = false },
                                modifier = Modifier.background(Color(0xFF161922))
                            ) {
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            "All Folders (${videos.size})",
                                            color = if (selectedFolder == null) theme.accentColor else Color.White
                                        )
                                    },
                                    onClick = {
                                        selectedFolder = null
                                        showFolderMenu = false
                                    }
                                )
                                folderNames.forEach { folderName ->
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                folderName,
                                                color = if (selectedFolder == folderName) theme.accentColor else Color.White
                                            )
                                        },
                                        onClick = {
                                            selectedFolder = folderName
                                            showFolderMenu = false
                                        }
                                    )
                                }
                            }
                        }

                        // 3. Sort Order Menu
                        Box {
                            IconButton(
                                onClick = { showSortMenu = true },
                                modifier = Modifier
                                    .size(40.dp)
                                    .testTag("btn_video_sort")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.SwapVert,
                                    contentDescription = "Sort videos",
                                    tint = if (sortMode != "newest") theme.accentColor else Color.White,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                            DropdownMenu(
                                expanded = showSortMenu,
                                onDismissRequest = { showSortMenu = false },
                                modifier = Modifier.background(Color(0xFF161922))
                            ) {
                                listOf(
                                    "newest" to "Newest First",
                                    "title" to "Title (A–Z)",
                                    "size" to "Largest Size",
                                    "duration" to "Longest Duration"
                                ).forEach { (key, label) ->
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                label,
                                                color = if (sortMode == key) theme.accentColor else Color.White
                                            )
                                        },
                                        onClick = {
                                            sortMode = key
                                            showSortMenu = false
                                        }
                                    )
                                }
                            }
                        }

                        // 4. Video Studio Tools & Scan Menu
                        Box {
                            IconButton(
                                onClick = { showHeaderToolsMenu = true },
                                modifier = Modifier
                                    .size(40.dp)
                                    .testTag("btn_video_tools_menu")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.PlaylistPlay,
                                    contentDescription = "Video Tools & Options",
                                    tint = Color.White,
                                    modifier = Modifier.size(24.dp)
                                )
                            }
                            DropdownMenu(
                                expanded = showHeaderToolsMenu,
                                onDismissRequest = { showHeaderToolsMenu = false },
                                modifier = Modifier.background(Color(0xFF161922))
                            ) {
                                DropdownMenuItem(
                                    text = { Text("Select Videos (Android Picker)", color = Color.White) },
                                    leadingIcon = { Icon(Icons.Default.VideoLibrary, contentDescription = null, tint = theme.accentColor) },
                                    onClick = {
                                        showHeaderToolsMenu = false
                                        videoPickerLauncher.launch(
                                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)
                                        )
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("Browse Video Files", color = Color.White) },
                                    leadingIcon = { Icon(Icons.Default.Add, contentDescription = null, tint = theme.accentColor) },
                                    onClick = {
                                        showHeaderToolsMenu = false
                                        videoDocumentPickerLauncher.launch(arrayOf("video/*"))
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("Allow Video Folder (Auto-List)", color = Color.White) },
                                    leadingIcon = { Icon(Icons.Default.CreateNewFolder, contentDescription = null, tint = theme.accentColor) },
                                    onClick = {
                                        showHeaderToolsMenu = false
                                        videoFolderLauncher.launch(null)
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("Rescan Device", color = Color.White) },
                                    leadingIcon = { Icon(Icons.Default.Refresh, contentDescription = null, tint = theme.accentColor) },
                                    onClick = {
                                        showHeaderToolsMenu = false
                                        if (!hasVideoAccessPermission(context)) {
                                            requestVideoAccessOrOpenSettings()
                                        } else {
                                            scope.launch {
                                                videoRepo.scanDeviceVideos()
                                                showToastBadge("Scanned device: ${videos.size} videos")
                                            }
                                        }
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("Video Cutter / Trim", color = Color.White) },
                                    leadingIcon = { Icon(Icons.Default.ContentCut, contentDescription = null, tint = Color(0xFF38BDF8)) },
                                    onClick = {
                                        showHeaderToolsMenu = false
                                        val target = activeVideo ?: filteredVideos.firstOrNull()
                                        if (target != null) runDirect { trimmingVideo = target }
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("Video Converter / to MP3", color = Color.White) },
                                    leadingIcon = { Icon(Icons.Default.Transform, contentDescription = null, tint = Color(0xFFA855F7)) },
                                    onClick = {
                                        showHeaderToolsMenu = false
                                        runDirect {
                                            convertingVideo = activeVideo ?: filteredVideos.firstOrNull()
                                            isConverterOpen = true
                                        }
                                    }
                                )
                            }
                        }
                    }
                }

                // Embedded Responsive Video Player (Only shows when user taps a video)
                if (hasSelectedVideo && activeVideo != null) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(220.dp)
                            .background(Color.Black)
                            .pointerInput(Unit) {
                                detectTapGestures(onTap = { showControls = !showControls })
                            }
                    ) {
                        AndroidView(
                            factory = { ctx ->
                                PlayerView(ctx).apply {
                                    player = exoPlayer
                                    useController = false
                                    this.resizeMode = resizeMode
                                    setShutterBackgroundColor(android.graphics.Color.TRANSPARENT)
                                    layoutParams = FrameLayout.LayoutParams(
                                        ViewGroup.LayoutParams.MATCH_PARENT,
                                        ViewGroup.LayoutParams.MATCH_PARENT
                                    )
                                }
                            },
                            update = { pv ->
                                if (pv.player != exoPlayer) pv.player = exoPlayer
                                pv.resizeMode = resizeMode
                            },
                            modifier = Modifier.fillMaxSize()
                        )

                        bannerMessage?.let { msg ->
                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopCenter)
                                    .padding(top = 10.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(Color.Black.copy(alpha = 0.85f))
                                    .border(1.dp, Color(0xFF22C55E), RoundedCornerShape(8.dp))
                                    .padding(horizontal = 12.dp, vertical = 4.dp)
                            ) {
                                Text(text = msg, color = Color(0xFF22C55E), fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                            }
                        }

                        androidx.compose.animation.AnimatedVisibility(
                            visible = showControls,
                            enter = fadeIn(),
                            exit = fadeOut(),
                            modifier = Modifier.fillMaxSize()
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(Color.Black.copy(alpha = 0.45f))
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .align(Alignment.TopCenter)
                                        .padding(8.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = activeVideo.title,
                                        color = Color.White,
                                        fontSize = 12.5.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier
                                            .weight(1f)
                                            .padding(end = 8.dp)
                                    )

                                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                        IconButton(
                                            onClick = {
                                                when (resizeMode) {
                                                    AspectRatioFrameLayout.RESIZE_MODE_FIT -> {
                                                        resizeMode = AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                                                        screenSizeLabel = "Zoom (Full)"
                                                    }
                                                    AspectRatioFrameLayout.RESIZE_MODE_ZOOM -> {
                                                        resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FILL
                                                        screenSizeLabel = "Stretch (Fill)"
                                                    }
                                                    else -> {
                                                        resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                                                        screenSizeLabel = "Fit (16:9)"
                                                    }
                                                }
                                            },
                                            modifier = Modifier
                                                .size(32.dp)
                                                .clip(CircleShape)
                                                .background(Color.Black.copy(alpha = 0.6f))
                                        ) {
                                            Icon(Icons.Default.AspectRatio, contentDescription = "Screen size", tint = Color(0xFF22C55E), modifier = Modifier.size(17.dp))
                                        }

                                        IconButton(
                                            onClick = { isFullscreen = true },
                                            modifier = Modifier
                                                .size(32.dp)
                                                .clip(CircleShape)
                                                .background(Color.Black.copy(alpha = 0.6f))
                                        ) {
                                            Icon(Icons.Default.Fullscreen, contentDescription = "Fullscreen", tint = Color.White, modifier = Modifier.size(18.dp))
                                        }

                                        IconButton(
                                            onClick = {
                                                exoPlayer.pause()
                                                hasSelectedVideo = false
                                            },
                                            modifier = Modifier
                                                .size(32.dp)
                                                .clip(CircleShape)
                                                .background(Color.Black.copy(alpha = 0.6f))
                                        ) {
                                            Icon(Icons.Default.Close, contentDescription = "Close player", tint = Color.White, modifier = Modifier.size(18.dp))
                                        }
                                    }
                                }

                                Row(
                                    modifier = Modifier.align(Alignment.Center),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(24.dp)
                                ) {
                                    IconButton(
                                        onClick = { playPreviousVideo() },
                                        modifier = Modifier
                                            .size(40.dp)
                                            .clip(CircleShape)
                                            .background(Color.Black.copy(alpha = 0.6f))
                                    ) {
                                        Icon(Icons.Default.SkipPrevious, contentDescription = "Prev", tint = Color.White, modifier = Modifier.size(24.dp))
                                    }

                                    Box(
                                        modifier = Modifier
                                            .size(54.dp)
                                            .clip(CircleShape)
                                            .background(Color(0xFF22C55E))
                                            .clickable {
                                                if (isPlaying) exoPlayer.pause() else exoPlayer.play()
                                            },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                                            contentDescription = if (isPlaying) "Pause" else "Play",
                                            tint = Color.Black,
                                            modifier = Modifier.size(32.dp)
                                        )
                                    }

                                    IconButton(
                                        onClick = { playNextVideo() }
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(40.dp)
                                                .clip(CircleShape)
                                                .background(Color.Black.copy(alpha = 0.6f)),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(Icons.Default.SkipNext, contentDescription = "Next", tint = Color.White, modifier = Modifier.size(24.dp))
                                        }
                                    }
                                }

                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .align(Alignment.BottomCenter)
                                        .padding(horizontal = 10.dp, vertical = 4.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(text = formatTime(currentPositionMs), color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                        Text(text = formatTime(durationMs), color = Color(0xFFA1A1AA), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                    }
                                    Slider(
                                        value = if (durationMs > 0L) {
                                            (currentPositionMs.toFloat() / durationMs.toFloat()).takeIf { it.isFinite() }?.coerceIn(0f, 1f) ?: 0f
                                        } else 0f,
                                        onValueChange = { frac ->
                                            val target = (frac.coerceIn(0f, 1f) * durationMs.coerceAtLeast(0L)).toLong()
                                            currentPositionMs = target
                                            exoPlayer.seekTo(target)
                                        },
                                        colors = SliderDefaults.colors(
                                            thumbColor = Color(0xFF22C55E),
                                            activeTrackColor = Color(0xFF22C55E)
                                        ),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(20.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                if (isScanning) {
                    LinearProgressIndicator(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 2.dp),
                        color = Color(0xFF22C55E),
                        trackColor = Color.White.copy(alpha = 0.12f)
                    )
                }

                // CLEAN VIDEO LIST (Image 2 Layout)
                if (filteredVideos.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .padding(20.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.VideoLibrary,
                                contentDescription = null,
                                tint = theme.accentColor,
                                modifier = Modifier.size(52.dp)
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            Text(
                                text = when {
                                    externalSearchQuery.isNotEmpty() -> "No matching videos"
                                    isScanning -> "Loading Device Videos..."
                                    !videoAccessGranted -> "Allow Video Access"
                                    else -> "No Device Videos Shown"
                                },
                                color = Color.White,
                                fontSize = 17.sp,
                                fontWeight = FontWeight.Bold,
                                textAlign = TextAlign.Center
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = when {
                                    externalSearchQuery.isNotEmpty() -> "No videos match '$externalSearchQuery'"
                                    isScanning -> "Scanning device storage for offline videos."
                                    !videoAccessGranted -> "Allow Sonance to access videos on your device so all videos display automatically."
                                    else -> "Tap Rescan Device to refresh, or choose a video folder / select videos directly."
                                },
                                color = Color.White.copy(alpha = 0.72f),
                                fontSize = 13.sp,
                                textAlign = TextAlign.Center
                            )
                            Spacer(modifier = Modifier.height(18.dp))
                            if (externalSearchQuery.isEmpty() && !isScanning) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                        Button(
                                            onClick = {
                                                if (!videoAccessGranted) {
                                                    requestVideoAccessOrOpenSettings()
                                                } else {
                                                    scope.launch {
                                                        videoRepo.scanDeviceVideos()
                                                    }
                                                }
                                            },
                                            colors = ButtonDefaults.buttonColors(containerColor = theme.accentColor),
                                            shape = RoundedCornerShape(12.dp),
                                            modifier = Modifier
                                                .heightIn(min = 48.dp)
                                                .testTag("btn_empty_rescan_videos")
                                        ) {
                                            Icon(
                                                imageVector = if (!videoAccessGranted) Icons.Default.VideoLibrary else Icons.Default.Refresh,
                                                contentDescription = null,
                                                tint = Color.Black,
                                                modifier = Modifier.size(18.dp)
                                            )
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text(
                                                text = if (!videoAccessGranted) "Allow Video Access" else "Rescan Device",
                                                color = Color.Black,
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 13.5.sp
                                            )
                                        }

                                        OutlinedButton(
                                            onClick = {
                                                videoPickerLauncher.launch(
                                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)
                                                )
                                            },
                                            shape = RoundedCornerShape(12.dp),
                                            border = androidx.compose.foundation.BorderStroke(1.dp, Color.White.copy(alpha = 0.5f)),
                                            colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
                                            modifier = Modifier
                                                .heightIn(min = 48.dp)
                                                .testTag("btn_empty_import_videos")
                                        ) {
                                            Icon(Icons.Default.VideoLibrary, contentDescription = null, modifier = Modifier.size(18.dp))
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text("Select Videos", fontWeight = FontWeight.Bold, fontSize = 13.5.sp)
                                        }
                                    }

                                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                        OutlinedButton(
                                            onClick = { videoDocumentPickerLauncher.launch(arrayOf("video/*")) },
                                            shape = RoundedCornerShape(12.dp),
                                            border = androidx.compose.foundation.BorderStroke(1.dp, Color.White.copy(alpha = 0.5f)),
                                            colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
                                            modifier = Modifier
                                                .heightIn(min = 48.dp)
                                                .testTag("btn_empty_browse_video_files")
                                        ) {
                                            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text("Browse Files", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                        }

                                        OutlinedButton(
                                            onClick = { videoFolderLauncher.launch(null) },
                                            shape = RoundedCornerShape(12.dp),
                                            border = androidx.compose.foundation.BorderStroke(1.dp, Color.White.copy(alpha = 0.5f)),
                                            colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
                                            modifier = Modifier
                                                .heightIn(min = 48.dp)
                                                .testTag("btn_empty_allow_video_folder")
                                        ) {
                                            Icon(Icons.Default.CreateNewFolder, contentDescription = null, modifier = Modifier.size(18.dp))
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text("Select Folder", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                        }
                                    }
                                }
                            }
                        }
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        contentPadding = PaddingValues(top = 2.dp, bottom = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        itemsIndexed(
                            filteredVideos.distinctBy { "${it.id}_${it.uri}" },
                            key = { _, v -> "${v.id}_${v.uri}" },
                            contentType = { _, _ -> "video_row" }
                        ) { _, itemVideo ->
                            val isCurrentlyPlaying = (hasSelectedVideo && itemVideo.id == activeVideo?.id)
                            VideoRowItem(
                                video = itemVideo,
                                isPlaying = isCurrentlyPlaying,
                                theme = theme,
                                onPlay = {
                                    val realIdx = videos.indexOfFirst { it.id == itemVideo.id }
                                    if (realIdx >= 0) playVideoAtIndex(realIdx)
                                },
                                onOpenTrim = { trimmingVideo = itemVideo },
                                onSetLoop = {
                                    globalVideoManager.startLoopingVideo(itemVideo)
                                    showToastBadge("Looping across app: ${itemVideo.title}")
                                },
                                onOpenConvert = {
                                    convertingVideo = itemVideo
                                    isConverterOpen = true
                                },
                                onDelete = {
                                    videoRepo.deleteVideo(itemVideo.id)
                                    showToastBadge("Video removed from library")
                                },
                                onShowDetails = { detailsVideo = itemVideo }
                            )
                        }
                    }
                }
            }
        }

        // Dedicated Video Cutter / Trimmer Dialog
        trimmingVideo?.let { targetVideo ->
            VideoTrimmerDialog(
                video = targetVideo,
                onClose = { trimmingVideo = null }
            )
        }

        // Dedicated Video Details Dialog
        detailsVideo?.let { targetVideo ->
            VideoDetailsDialog(
                video = targetVideo,
                onClose = { detailsVideo = null }
            )
        }

        // Dedicated Video Converter Dialog
        if (isConverterOpen) {
            VideoConverterDialog(
                initialVideo = convertingVideo ?: activeVideo ?: videos.firstOrNull(),
                allVideos = videos,
                onClose = {
                    isConverterOpen = false
                    convertingVideo = null
                },
                onConversionComplete = { _ ->
                    scope.launch {
                        videoRepo.scanDeviceVideos()
                    }
                }
            )
        }
    }
}

/**
 * Clean Borderless Video Row Item matching Image 2:
 * - Rounded 16:9 thumbnail with bottom-right duration pill only
 * - 2-line video title + formatted file size underneath
 * - Right-aligned 3-dot tools menu
 */
@Composable
private fun VideoRowItem(
    video: VideoItem,
    isPlaying: Boolean,
    theme: ThemeConfig,
    onPlay: () -> Unit,
    onOpenTrim: () -> Unit,
    onSetLoop: () -> Unit,
    onOpenConvert: () -> Unit,
    onDelete: () -> Unit,
    onShowDetails: () -> Unit
) {
    val context = LocalContext.current
    var showMenu by remember { mutableStateOf(false) }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(
                if (isPlaying) theme.accentColor.copy(alpha = 0.14f) else Color.Transparent
            )
            .clickable(onClick = onPlay)
            .padding(start = 16.dp, end = 6.dp, top = 7.dp, bottom = 7.dp)
            .testTag("video_row_${video.id}"),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Video Thumbnail Box (Rounded 16:9, duration pill bottom-right only)
        Box(
            modifier = Modifier
                .size(width = 114.dp, height = 68.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(Color(0xFF1A1E29))
        ) {
            VideoThumbnailView(video = video, modifier = Modifier.fillMaxSize())

            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(5.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(Color.Black.copy(alpha = 0.72f))
                    .padding(horizontal = 5.dp, vertical = 1.5.dp)
            ) {
                Text(
                    text = video.formattedDuration,
                    color = Color.White,
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.Medium
                )
            }
        }

        Spacer(modifier = Modifier.width(14.dp))

        // Title + Size Column
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = video.title,
                color = if (isPlaying) theme.accentColor else Color.White,
                fontSize = 15.sp,
                fontWeight = if (isPlaying) FontWeight.SemiBold else FontWeight.Normal,
                lineHeight = 19.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = video.formattedSize,
                color = Color.White.copy(alpha = 0.65f),
                fontSize = 12.5.sp,
                fontWeight = FontWeight.Normal,
                maxLines = 1
            )
        }

        // Side Three-Dot Menu
        Box {
            IconButton(
                onClick = { showMenu = true },
                modifier = Modifier.testTag("btn_video_menu_${video.id}")
            ) {
                Icon(
                    imageVector = Icons.Default.MoreVert,
                    contentDescription = "Video options",
                    tint = if (isPlaying) theme.accentColor else Color.White.copy(alpha = 0.72f),
                    modifier = Modifier.size(20.dp)
                )
            }

            DropdownMenu(
                expanded = showMenu,
                onDismissRequest = { showMenu = false },
                modifier = Modifier.background(Color(0xFF1A1D27))
            ) {
                DropdownMenuItem(
                    text = { Text("Play Video", color = Color.White, fontSize = 13.sp) },
                    leadingIcon = { Icon(Icons.Default.PlayArrow, contentDescription = null, tint = Color(0xFF22C55E)) },
                    onClick = {
                        showMenu = false
                        onPlay()
                    }
                )
                DropdownMenuItem(
                    text = { Text("Video Cutter / Trim", color = Color.White, fontSize = 13.sp) },
                    leadingIcon = { Icon(Icons.Default.ContentCut, contentDescription = null, tint = Color(0xFF22C55E)) },
                    onClick = {
                        showMenu = false
                        onOpenTrim()
                    }
                )
                DropdownMenuItem(
                    text = { Text("Loop Video (Across App & PiP)", color = Color.White, fontSize = 13.sp) },
                    leadingIcon = { Icon(Icons.Default.RepeatOne, contentDescription = null, tint = Color(0xFF22C55E)) },
                    onClick = {
                        showMenu = false
                        onSetLoop()
                    }
                )
                DropdownMenuItem(
                    text = { Text("Video Converter / Extract MP3", color = Color.White, fontSize = 13.sp) },
                    leadingIcon = { Icon(Icons.Default.Transform, contentDescription = null, tint = Color(0xFF22C55E)) },
                    onClick = {
                        showMenu = false
                        onOpenConvert()
                    }
                )
                DropdownMenuItem(
                    text = { Text("Delete / Remove Video", color = Color(0xFFEF4444), fontSize = 13.sp) },
                    leadingIcon = { Icon(Icons.Default.Delete, contentDescription = null, tint = Color(0xFFEF4444)) },
                    onClick = {
                        showMenu = false
                        onDelete()
                    }
                )
                DropdownMenuItem(
                    text = { Text("Video Info & Details", color = Color.White, fontSize = 13.sp) },
                    leadingIcon = { Icon(Icons.Default.Info, contentDescription = null, tint = Color(0xFF38BDF8)) },
                    onClick = {
                        showMenu = false
                        onShowDetails()
                    }
                )
                DropdownMenuItem(
                    text = { Text("Share Video", color = Color.White, fontSize = 13.sp) },
                    leadingIcon = { Icon(Icons.Default.Share, contentDescription = null, tint = Color.White) },
                    onClick = {
                        showMenu = false
                        try {
                            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                type = "video/*"
                                putExtra(Intent.EXTRA_STREAM, video.uri)
                                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                            }
                            context.startActivity(Intent.createChooser(shareIntent, "Share Video"))
                        } catch (e: Exception) {
                            Toast.makeText(context, "Cannot share: ${e.message}", Toast.LENGTH_SHORT).show()
                        }
                    }
                )
            }
        }
    }
}

/**
 * Video Thumbnail with asynchronous bitmap frame loading & LRU caching
 */
@Composable
private fun VideoThumbnailView(
    video: VideoItem,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var thumbnailBitmap by remember(video.id) {
        mutableStateOf(VideoThumbnailCache.get(video.id))
    }

    LaunchedEffect(video.id) {
        if (thumbnailBitmap == null) {
            val bmp = VideoThumbnailCache.loadThumbnail(context, video)
            thumbnailBitmap = bmp
        }
    }

    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        if (thumbnailBitmap != null) {
            Image(
                bitmap = thumbnailBitmap!!.asImageBitmap(),
                contentDescription = video.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.linearGradient(
                            listOf(Color(0xFF1E2330), Color(0xFF0F121A))
                        )
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.PlayCircle,
                    contentDescription = null,
                    tint = Color(0xFF22C55E).copy(alpha = 0.6f),
                    modifier = Modifier.size(28.dp)
                )
            }
        }
    }
}

/**
 * Dedicated Video Trimmer Dialog (Video Cutter)
 */
@Composable
private fun VideoTrimmerDialog(
    video: VideoItem,
    onClose: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val maxSec = (video.durationMs / 1000f).let { if (it.isFinite()) it else 30f }.coerceAtLeast(30f)
    var startSec by remember(maxSec) { mutableFloatStateOf(0f) }
    var endSec by remember(maxSec) { mutableFloatStateOf(maxSec.coerceAtMost(30f)) }
    val safeStartSec = startSec.coerceIn(0f, (endSec - 1f).coerceIn(0f, maxSec))
    val safeEndSec = endSec.coerceIn((safeStartSec + 1f).coerceAtMost(maxSec), maxSec)
    var isSaving by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onClose,
        containerColor = Color(0xFF161922),
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.ContentCut, contentDescription = null, tint = Color(0xFF22C55E))
                Spacer(modifier = Modifier.width(8.dp))
                Text("Video Cutter", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 17.sp)
            }
        },
        text = {
            Column(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = video.title,
                    color = Color.White,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(14.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Start: ${String.format("%02d:%02d", (safeStartSec / 60).toInt(), (safeStartSec % 60).toInt())}",
                        color = Color(0xFF22C55E),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "End: ${String.format("%02d:%02d", (safeEndSec / 60).toInt(), (safeEndSec % 60).toInt())}",
                        color = Color(0xFF22C55E),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))

                Text("Start Point (sec):", color = Color(0xFF8E8E93), fontSize = 11.sp)
                Slider(
                    value = safeStartSec,
                    onValueChange = { startSec = it.coerceIn(0f, (endSec - 1f).coerceAtLeast(0f)) },
                    valueRange = 0f..maxSec,
                    colors = SliderDefaults.colors(
                        thumbColor = Color(0xFF22C55E),
                        activeTrackColor = Color(0xFF22C55E)
                    )
                )

                Text("End Point (sec):", color = Color(0xFF8E8E93), fontSize = 11.sp)
                Slider(
                    value = safeEndSec,
                    onValueChange = { endSec = it.coerceIn((startSec + 1f).coerceAtMost(maxSec), maxSec) },
                    valueRange = 0f..maxSec,
                    colors = SliderDefaults.colors(
                        thumbColor = Color(0xFF22C55E),
                        activeTrackColor = Color(0xFF22C55E)
                    )
                )

                Text(
                    text = "Clip Duration: ${(endSec - startSec).toInt()} seconds",
                    color = Color.White,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    isSaving = true
                    scope.launch {
                        val mockTrack = Track(
                            id = video.id.toString(),
                            title = video.title,
                            artist = "Video Audio",
                            album = "Video Clips",
                            duration = (video.durationMs / 1000),
                            url = video.path,
                            coverArt = ""
                        )
                        AudioExportHelper.exportTrimmedAudio(
                            context = context,
                            track = mockTrack,
                            startSec = startSec,
                            endSec = endSec,
                            saveAsRingtone = true
                        )
                        isSaving = false
                        Toast.makeText(context, "Saved trimmed clip to Ringtones/Downloads!", Toast.LENGTH_LONG).show()
                        onClose()
                    }
                },
                enabled = !isSaving,
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF22C55E)),
                shape = RoundedCornerShape(10.dp)
            ) {
                Text(if (isSaving) "Saving..." else "Cut & Save Clip", color = Color.Black, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onClose) {
                Text("Cancel", color = Color(0xFF8E8E93))
            }
        }
    )
}

/**
 * Detailed Metadata Dialog for Video
 */
@Composable
private fun VideoDetailsDialog(
    video: VideoItem,
    onClose: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onClose,
        containerColor = Color(0xFF161922),
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Info, contentDescription = null, tint = Color(0xFF38BDF8))
                Spacer(modifier = Modifier.width(8.dp))
                Text("Video Details", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 17.sp)
            }
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                DetailItem("Title", video.title)
                DetailItem("Resolution", video.resolution)
                DetailItem("Duration", video.formattedDuration)
                DetailItem("File Size", video.formattedSize)
                DetailItem("Format", if (video.path.endsWith(".mp4", ignoreCase = true)) "MP4 Video" else "Local Media")
                DetailItem("Path", video.path)
            }
        },
        confirmButton = {
            Button(
                onClick = onClose,
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF22C55E)),
                shape = RoundedCornerShape(10.dp)
            ) {
                Text("Close", color = Color.Black, fontWeight = FontWeight.Bold)
            }
        }
    )
}

@Composable
private fun DetailItem(label: String, value: String) {
    Column {
        Text(text = label, color = Color(0xFF8E8E93), fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
        Text(text = value, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Medium)
    }
}
