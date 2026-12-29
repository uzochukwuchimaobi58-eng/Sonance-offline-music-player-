package com.sonance.musicplayer.ui.screens

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.sonance.musicplayer.data.LyricsRepository
import com.sonance.musicplayer.data.LyricsState
import com.sonance.musicplayer.model.PlayerTheme
import com.sonance.musicplayer.model.RepeatMode
import com.sonance.musicplayer.model.ThemeConfig
import com.sonance.musicplayer.model.Track
import com.sonance.musicplayer.model.TrendingAudioEffect
import com.sonance.musicplayer.ui.components.AdMobBanner
import com.sonance.musicplayer.ui.components.LocalThemeLogoBoundsCallback
import com.sonance.musicplayer.ui.components.OnboardingSpotlightOverlay
import com.sonance.musicplayer.ui.components.OnboardingSpotlightType
import com.sonance.musicplayer.ui.components.ThemeLogoIcon
import com.sonance.musicplayer.ui.components.VisualizerWaveform
import com.sonance.musicplayer.ui.components.WallpaperLogoIcon
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FullPlayerSheet(
    isOpen: Boolean,
    onClose: () -> Unit,
    track: Track?,
    isPlaying: Boolean,
    currentPosMs: Long,
    durationMs: Long,
    repeatMode: RepeatMode,
    isShuffle: Boolean,
    playbackSpeed: Float,
    activeEffect: TrendingAudioEffect,
    isKaraokeMode: Boolean,
    theme: ThemeConfig,
    showForwardBackward: Boolean = true,
    customWallpaperUri: String? = null,
    onTogglePlay: () -> Unit,
    onPrev: () -> Unit,
    onNext: () -> Unit,
    onSeek: (Long) -> Unit,
    onToggleRepeat: () -> Unit,
    onToggleShuffle: () -> Unit,
    onToggleFavorite: (String) -> Unit,
    onSetSpeed: (Float) -> Unit,
    onSetAudioEffect: (TrendingAudioEffect) -> Unit,
    onToggleKaraoke: () -> Unit,
    onOpenEqualizer: () -> Unit,
    onOpenSleepTimer: () -> Unit,
    onOpenLyrics: () -> Unit,
    onOpenQueue: () -> Unit,
    onOpenMusicTrim: (Track) -> Unit,
    isPro: Boolean = false,
    hasKaraokeAccess: Boolean = isPro,
    admobEnabled: Boolean = true,
    playerTheme: PlayerTheme = PlayerTheme.CLASSIC,
    onOpenPlayerThemes: () -> Unit = {},
    onOpenWallpapers: () -> Unit = {},
    onOpenProUpgrade: (() -> Unit)? = null,
    onUpdateLyrics: ((String, String) -> Unit)? = null,
    onOpenScreenSaver: () -> Unit = {},
    showThemeSpotlight: Boolean = false,
    onDismissThemeSpotlight: () -> Unit = {}
) {
    if (!isOpen || track == null) return

    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val lyricsRepo = remember(context) { LyricsRepository.getInstance(context) }
    var lyricsState by remember { mutableStateOf<LyricsState>(LyricsState.None) }
    val lyricsListState = rememberLazyListState()
    var lyricsFetchJob by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }

    var isLyricsTabSelected by remember { mutableStateOf(false) }
    var classicShowVisualizer by remember { mutableStateOf(false) }
    var showPasteLyricsDialog by remember { mutableStateOf(false) }

    fun fetchLyricsForCurrentTrack(forceRefresh: Boolean = false) {
        val targetTrack = track
        lyricsFetchJob?.cancel()
        lyricsFetchJob = coroutineScope.launch {
            try {
                lyricsState = LyricsState.Loading
                val loaded = lyricsRepo.load(targetTrack, forceNetworkRefresh = forceRefresh)
                lyricsState = loaded
                if (loaded is LyricsState.Found) {
                    val serialized = LyricsRepository.serializeLyrics(loaded)
                    try {
                        onUpdateLyrics?.invoke(targetTrack.id, serialized)
                    } catch (_: Throwable) {}
                }
            } catch (ce: kotlinx.coroutines.CancellationException) {
                throw ce
            } catch (_: Throwable) {
                lyricsState = LyricsState.NotFound(isOffline = !lyricsRepo.isNetworkAvailable())
            }
        }
    }

    fun applyCustomLyrics(rawText: String, sourceLabel: String) {
        val targetTrack = track
        coroutineScope.launch {
            try {
                val savedState = lyricsRepo.saveCustomLyrics(targetTrack, rawText, source = sourceLabel)
                lyricsState = savedState
                if (savedState is LyricsState.Found) {
                    onUpdateLyrics?.invoke(targetTrack.id, rawText)
                    Toast.makeText(context, "Lyrics saved to song!", Toast.LENGTH_SHORT).show()
                }
            } catch (_: Throwable) {}
        }
    }

    val launchImportLyricsPicker = rememberLyricsFileImportLauncher { importedContent ->
        applyCustomLyrics(importedContent, sourceLabel = "Imported")
    }

    val isOnline by com.sonance.musicplayer.ui.components.PersistentBannerManager.isOnlineState

    LaunchedEffect(track.id) {
        fetchLyricsForCurrentTrack(forceRefresh = false)
    }

    LaunchedEffect(isOnline, isLyricsTabSelected, track.id) {
        val current = lyricsState
        val shouldAutoRetry = (isOnline && current is LyricsState.NotFound && current.isOffline) ||
            (isLyricsTabSelected && (current is LyricsState.None || (isOnline && current is LyricsState.NotFound && current.isOffline)))
        if (shouldAutoRetry) {
            fetchLyricsForCurrentTrack(forceRefresh = isOnline)
        }
    }

    val activeLineIndex = remember(currentPosMs, lyricsState) {
        when (val state = lyricsState) {
            is LyricsState.Found -> {
                if (state.synced && state.lines.isNotEmpty()) {
                    var found = -1
                    for (i in state.lines.indices) {
                        if (currentPosMs >= state.lines[i].timeMs) {
                            found = i
                        } else {
                            break
                        }
                    }
                    found
                } else -1
            }
            else -> -1
        }
    }

    LaunchedEffect(activeLineIndex) {
        if (activeLineIndex >= 0) {
            lyricsListState.animateScrollToItem((activeLineIndex - 2).coerceAtLeast(0))
        }
    }

    var showSpeedDialog by remember { mutableStateOf(false) }
    var showEffectDialog by remember { mutableStateOf(false) }

    val sheetState = rememberModalBottomSheetState(
        skipPartiallyExpanded = true
    )

    ModalBottomSheet(
        onDismissRequest = onClose,
        sheetState = sheetState,
        containerColor = theme.bgCanvas,
        dragHandle = null,
        modifier = Modifier
            .fillMaxSize()
            .testTag("full_player_sheet")
    ) {
        val uiState = PlayerThemeUiState(
            track = track,
            isPlaying = isPlaying,
            currentPosMs = currentPosMs,
            durationMs = durationMs,
            repeatMode = repeatMode,
            isShuffle = isShuffle,
            lyricsState = lyricsState,
            activeLineIndex = activeLineIndex,
            showLyricsInline = false,
            onToggleInlineLyrics = { isLyricsTabSelected = !isLyricsTabSelected },
            onClose = onClose,
            onTogglePlay = onTogglePlay,
            onPrev = onPrev,
            onNext = onNext,
            onSeek = onSeek,
            onToggleRepeat = onToggleRepeat,
            onToggleShuffle = onToggleShuffle,
            onToggleFavorite = onToggleFavorite,
            onOpenEqualizer = onOpenEqualizer,
            onOpenLyrics = { isLyricsTabSelected = true },
            onOpenQueue = onOpenQueue,
            onOpenMusicTrim = onOpenMusicTrim,
            onOpenPlayerThemes = onOpenPlayerThemes,
            onOpenWallpapers = onOpenWallpapers,
            onRetryLyrics = { fetchLyricsForCurrentTrack(forceRefresh = true) },
            isLyricsTabSelected = isLyricsTabSelected,
            onSelectSongTab = { isLyricsTabSelected = false },
            onSelectLyricsTab = { isLyricsTabSelected = true }
        )

        var playerThemeLogoBounds by remember { mutableStateOf<androidx.compose.ui.geometry.Rect?>(null) }
        CompositionLocalProvider(
            LocalThemeLogoBoundsCallback provides { rect ->
                if (!rect.isEmpty) {
                    playerThemeLogoBounds = rect
                }
            }
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                Column(modifier = Modifier.fillMaxSize()) {
                    Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                        if (isLyricsTabSelected) {
                            UnifiedFullPlayerLyricsTabContent(
                                track = track,
                                isPlaying = isPlaying,
                                currentPosMs = currentPosMs,
                                durationMs = durationMs,
                                lyricsState = lyricsState,
                                activeLineIndex = activeLineIndex,
                                lyricsListState = lyricsListState,
                                theme = theme,
                                customWallpaperUri = customWallpaperUri,
                                onClose = onClose,
                                onSelectSongTab = { isLyricsTabSelected = false },
                                onSelectLyricsTab = { isLyricsTabSelected = true },
                                onTogglePlay = onTogglePlay,
                                onSeek = onSeek,
                                onOpenWallpapers = onOpenWallpapers,
                                onPasteClick = { showPasteLyricsDialog = true },
                                onImportClick = launchImportLyricsPicker,
                                onRetryOnline = { fetchLyricsForCurrentTrack(forceRefresh = true) }
                            )
                        } else if (playerTheme != PlayerTheme.CLASSIC) {
                            when (playerTheme) {
                                PlayerTheme.PALM_DUSK -> PalmDuskPlayerLayout(uiState)
                                PlayerTheme.EMERALD_ARC -> EmeraldArcPlayerLayout(uiState)
                                PlayerTheme.STUDIO_PIANO -> StudioPianoPlayerLayout(uiState)
                                PlayerTheme.MONOCHROME_GLASS -> MonochromeGlassPlayerLayout(uiState)
                                PlayerTheme.MOUNTAIN_TAUPE -> MountainTaupePlayerLayout(uiState)
                                PlayerTheme.COBALT_BLOSSOM -> CobaltBlossomPlayerLayout(uiState)
                                PlayerTheme.SUNSET_PILL -> SunsetPillPlayerLayout(uiState)
                                PlayerTheme.AUTUMN_GLASS -> AutumnGlassPlayerLayout(uiState)
                                PlayerTheme.ALPINE_OLIVE -> AlpineOlivePlayerLayout(uiState)
                                PlayerTheme.TAUPE_ASYMMETRIC -> TaupeAsymmetricPlayerLayout(uiState)
                                PlayerTheme.LIQUID_CHROME -> LiquidChromePlayerLayout(uiState)
                                PlayerTheme.BLUSH_ARCH -> BlushArchPlayerLayout(uiState)
                                PlayerTheme.SYNTHWAVE_RING -> SynthwaveRingPlayerLayout(uiState)
                                PlayerTheme.PAMPAS_CREAM -> PampasCreamPlayerLayout(uiState)
                                PlayerTheme.VIOLET_PULSE -> VioletPulsePlayerLayout(uiState)
                                PlayerTheme.GOLD_LUXE -> GoldLuxePlayerLayout(uiState)
                                PlayerTheme.CLASSIC -> {}
                            }
                        } else {
                            ClassicPlayerLayoutContent(
                                track = track,
                                isPlaying = isPlaying,
                                currentPosMs = currentPosMs,
                                durationMs = durationMs,
                                repeatMode = repeatMode,
                                isShuffle = isShuffle,
                                showForwardBackward = showForwardBackward,
                                customWallpaperUri = customWallpaperUri,
                                theme = theme,
                                isPro = isPro,
                                showVisualizer = classicShowVisualizer,
                                onToggleVisualizer = { classicShowVisualizer = !classicShowVisualizer },
                                onClose = onClose,
                                onSelectSongTab = { isLyricsTabSelected = false },
                                onSelectLyricsTab = { isLyricsTabSelected = true },
                                onTogglePlay = onTogglePlay,
                                onPrev = onPrev,
                                onNext = onNext,
                                onSeek = onSeek,
                                onToggleRepeat = onToggleRepeat,
                                onToggleShuffle = onToggleShuffle,
                                onToggleFavorite = onToggleFavorite,
                                onOpenMusicTrim = onOpenMusicTrim,
                                onOpenPlayerThemes = onOpenPlayerThemes,
                                onOpenWallpapers = onOpenWallpapers,
                                onOpenProUpgrade = onOpenProUpgrade
                            )
                        }
                    }

                    // Unified Image-1 Quick Actions Bar on EVERY theme (when on Song tab)
                    if (!isLyricsTabSelected) {
                        UnifiedPlayerQuickActionsBar(
                            playbackSpeed = playbackSpeed,
                            activeEffect = activeEffect,
                            isKaraokeMode = isKaraokeMode,
                            hasKaraokeAccess = hasKaraokeAccess,
                            isLyricsActive = false,
                            theme = theme,
                            useDarkContrastCapsule = playerTheme != PlayerTheme.CLASSIC,
                            onOpenSpeed = { showSpeedDialog = true },
                            onToggleKaraoke = {
                                onToggleKaraoke()
                            },
                            onOpenEffect = { showEffectDialog = true },
                            onOpenEqualizer = onOpenEqualizer,
                            onOpenSleepTimer = onOpenSleepTimer,
                            onOpenLyricsTab = { isLyricsTabSelected = true },
                            onOpenQueue = onOpenQueue,
                            onOpenScreenSaver = onOpenScreenSaver
                        )
                    }

                    Spacer(modifier = Modifier.navigationBarsPadding().height(8.dp))
                }

                OnboardingSpotlightOverlay(
                    visible = showThemeSpotlight && !showSpeedDialog && !showEffectDialog && !isLyricsTabSelected,
                    type = OnboardingSpotlightType.PLAYER_THEME,
                    targetBounds = playerThemeLogoBounds,
                    accentColor = theme.accentColor,
                    onActionClick = {
                        onDismissThemeSpotlight()
                        onOpenPlayerThemes()
                    },
                    onDismiss = onDismissThemeSpotlight
                )
            }
        }
    }

    val existingPlainLyrics = remember(lyricsState, showPasteLyricsDialog) {
        val state = lyricsState
        if (state is LyricsState.Found) {
            state.lines.joinToString("\n") { line ->
                if (state.synced && line.timeMs >= 0L) {
                    val min = (line.timeMs / 1000L) / 60L
                    val sec = (line.timeMs / 1000L) % 60L
                    val frac = (line.timeMs % 1000L) / 10L
                    String.format(java.util.Locale.ROOT, "[%02d:%02d.%02d]%s", min, sec, frac, line.text)
                } else {
                    line.text
                }
            }
        } else {
            track.lyrics
        }
    }

    PasteLyricsDialog(
        isOpen = showPasteLyricsDialog,
        initialText = existingPlainLyrics,
        trackTitle = track.title,
        accentColor = theme.accentColor,
        containerColor = theme.sidebarBg,
        textColor = theme.textPrimary,
        onDismiss = { showPasteLyricsDialog = false },
        onSave = { pasted ->
            applyCustomLyrics(pasted, sourceLabel = "Custom")
        }
    )

    // Speed Dialog
    if (showSpeedDialog) {
        AlertDialog(
            onDismissRequest = { showSpeedDialog = false },
            containerColor = theme.sidebarBg,
            title = { Text("Playback Speed", color = theme.textPrimary, fontWeight = FontWeight.Bold) },
            text = {
                Column {
                    listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 2.0f).forEach { speed ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .clickable {
                                    onSetSpeed(speed)
                                    showSpeedDialog = false
                                }
                                .padding(vertical = 10.dp, horizontal = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "${speed}x ${if (speed == 1.0f) "(Normal)" else ""}",
                                color = theme.textPrimary,
                                fontSize = 14.sp
                            )
                            if (playbackSpeed == speed) {
                                Icon(
                                    imageVector = Icons.Default.Check,
                                    contentDescription = null,
                                    tint = theme.accentColor
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showSpeedDialog = false }) {
                    Text("Close", color = theme.accentColor)
                }
            }
        )
    }

    // Audio Effect Dialog
    if (showEffectDialog) {
        AlertDialog(
            onDismissRequest = { showEffectDialog = false },
            containerColor = theme.sidebarBg,
            title = { Text("Sound Engine FX", color = theme.textPrimary, fontWeight = FontWeight.Bold) },
            text = {
                Column {
                    TrendingAudioEffect.entries.forEach { effect ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .clickable {
                                    onSetAudioEffect(effect)
                                    showEffectDialog = false
                                }
                                .padding(vertical = 10.dp, horizontal = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = effect.label,
                                color = theme.textPrimary,
                                fontSize = 14.sp
                            )
                            if (activeEffect == effect) {
                                Icon(
                                    imageVector = Icons.Default.Check,
                                    contentDescription = null,
                                    tint = theme.accentColor
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showEffectDialog = false }) {
                    Text("Close", color = theme.accentColor)
                }
            }
        )
    }
}

@Composable
private fun ClassicPlayerLayoutContent(
    track: Track,
    isPlaying: Boolean,
    currentPosMs: Long,
    durationMs: Long,
    repeatMode: RepeatMode,
    isShuffle: Boolean,
    showForwardBackward: Boolean,
    customWallpaperUri: String?,
    theme: ThemeConfig,
    isPro: Boolean,
    showVisualizer: Boolean,
    onToggleVisualizer: () -> Unit,
    onClose: () -> Unit,
    onSelectSongTab: () -> Unit,
    onSelectLyricsTab: () -> Unit,
    onTogglePlay: () -> Unit,
    onPrev: () -> Unit,
    onNext: () -> Unit,
    onSeek: (Long) -> Unit,
    onToggleRepeat: () -> Unit,
    onToggleShuffle: () -> Unit,
    onToggleFavorite: (String) -> Unit,
    onOpenMusicTrim: (Track) -> Unit,
    onOpenPlayerThemes: () -> Unit,
    onOpenWallpapers: () -> Unit,
    onOpenProUpgrade: (() -> Unit)?
) {
    val context = LocalContext.current
    Box(modifier = Modifier.fillMaxSize()) {
        if (customWallpaperUri != null) {
            AsyncImage(
                model = customWallpaperUri,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .alpha(0.20f)
            )
        } else if (theme.coverDrawableRes != null) {
            androidx.compose.foundation.Image(
                painter = androidx.compose.ui.res.painterResource(id = theme.coverDrawableRes),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .alpha(0.18f)
            )
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // Top Bar: Minimize | Song | Lyrics | BUY + Wallpaper
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                IconButton(
                    onClick = onClose,
                    modifier = Modifier.testTag("btn_close_full_player")
                ) {
                    Icon(
                        imageVector = Icons.Default.KeyboardArrowDown,
                        contentDescription = "Minimize player",
                        tint = theme.textPrimary,
                        modifier = Modifier.size(32.dp)
                    )
                }

                Box(
                    modifier = Modifier.weight(1f),
                    contentAlignment = Alignment.Center
                ) {
                    SongLyricsTopToggle(
                        isLyricsSelected = false,
                        onSelectSong = onSelectSongTab,
                        onSelectLyrics = onSelectLyricsTab,
                        textColor = theme.textPrimary
                    )
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (onOpenProUpgrade != null) {
                        Surface(
                            onClick = onOpenProUpgrade,
                            shape = RoundedCornerShape(12.dp),
                            color = if (isPro) Color(0xFFF3C78B).copy(alpha = 0.20f) else Color(0xFFF3C78B),
                            border = BorderStroke(1.dp, Color(0xFFF3C78B)),
                            modifier = Modifier
                                .padding(end = 6.dp)
                                .testTag("btn_now_playing_premium")
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Diamond,
                                    contentDescription = "Premium",
                                    tint = if (isPro) Color(0xFFF3C78B) else Color(0xFF201607),
                                    modifier = Modifier.size(13.dp)
                                )
                                Spacer(modifier = Modifier.width(3.dp))
                                Text(
                                    text = if (isPro) "PRO" else "BUY",
                                    color = if (isPro) Color(0xFFF3C78B) else Color(0xFF201607),
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.ExtraBold
                                )
                            }
                        }
                    }

                    WallpaperLogoIcon(
                        onClick = onOpenWallpapers,
                        tint = theme.textPrimary,
                        accentTint = theme.accentColor,
                        containerBg = theme.textPrimary.copy(alpha = 0.08f),
                        borderColor = theme.textPrimary.copy(alpha = 0.24f),
                        tag = "btn_now_playing_wallpaper_logo"
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Main Artwork / Visualizer Box
            Box(
                modifier = Modifier
                    .fillMaxWidth(0.84f)
                    .aspectRatio(1f)
                    .clip(RoundedCornerShape(24.dp))
                    .background(Color(0xFF1E1E24))
                    .clickable { onToggleVisualizer() },
                contentAlignment = Alignment.Center
            ) {
                if (!showVisualizer) {
                    if (track.coverArt.isNotEmpty()) {
                        AsyncImage(
                            model = track.coverArt,
                            contentDescription = track.title,
                            modifier = Modifier.fillMaxSize(),
                            contentScale = ContentScale.Crop
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(theme.headerBg),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.MusicNote,
                                contentDescription = null,
                                tint = theme.accentColor,
                                modifier = Modifier.size(72.dp)
                            )
                        }
                    }
                } else {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(20.dp),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        VisualizerWaveform(
                            isPlaying = isPlaying,
                            accentColor = theme.accentColor
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Song Info + Ringtone / Trim / Theme Logo / Favorite
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = track.title,
                        color = theme.textPrimary,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = cleanArtistName(track.artist),
                        color = theme.textSecondary,
                        fontSize = 14.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = {
                            com.sonance.musicplayer.util.RingtoneHelper.setAsRingtoneImmediately(context, track)
                        },
                        modifier = Modifier.size(40.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.NotificationsActive,
                            contentDescription = "Set as Ringtone",
                            tint = theme.accentColor,
                            modifier = Modifier.size(19.dp)
                        )
                    }

                    IconButton(
                        onClick = { onOpenMusicTrim(track) },
                        modifier = Modifier.size(40.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.ContentCut,
                            contentDescription = "Trim audio",
                            tint = theme.textPrimary,
                            modifier = Modifier.size(19.dp)
                        )
                    }

                    ThemeLogoIcon(
                        onClick = onOpenPlayerThemes,
                        tint = theme.textPrimary,
                        accentTint = theme.accentColor,
                        containerBg = theme.textPrimary.copy(alpha = 0.08f),
                        borderColor = theme.textPrimary.copy(alpha = 0.24f),
                        tag = "btn_now_playing_theme_logo"
                    )

                    var isFavLocal by remember(track.id, track.isFavorite) { mutableStateOf(track.isFavorite) }
                    IconButton(
                        onClick = {
                            isFavLocal = !isFavLocal
                            onToggleFavorite(track.id)
                        },
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("btn_full_favorite")
                    ) {
                        Icon(
                            imageVector = if (isFavLocal) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                            contentDescription = "Favorite",
                            tint = if (isFavLocal) Color(0xFFF43F5E) else theme.textSecondary,
                            modifier = Modifier.size(26.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Progress Slider
            val effectiveDurationMs = when {
                durationMs > 0L -> durationMs
                track.duration > 0L -> track.duration * 1000L
                else -> 0L
            }

            var isDragging by remember { mutableStateOf(false) }
            var dragPositionMs by remember { mutableFloatStateOf(0f) }

            val maxDuration = effectiveDurationMs.coerceAtLeast(1000L).toFloat()
            val currentPos = if (isDragging) dragPositionMs else currentPosMs.toFloat()
            val safeCurrentPos = (if (currentPos.isFinite()) currentPos else 0f).coerceIn(0f, maxDuration)

            Column(modifier = Modifier.fillMaxWidth()) {
                Slider(
                    value = safeCurrentPos,
                    onValueChange = {
                        isDragging = true
                        dragPositionMs = it
                    },
                    onValueChangeFinished = {
                        isDragging = false
                        onSeek(dragPositionMs.toLong())
                    },
                    valueRange = 0f..maxDuration,
                    colors = SliderDefaults.colors(
                        thumbColor = theme.accentColor,
                        activeTrackColor = theme.accentColor,
                        inactiveTrackColor = theme.textSecondary.copy(alpha = 0.25f)
                    ),
                    modifier = Modifier.testTag("full_player_slider")
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    val curSec = (if (isDragging) dragPositionMs.toLong() else currentPosMs) / 1000L
                    val durSec = effectiveDurationMs / 1000L
                    Text(
                        text = if (curSec >= 3600) String.format("%d:%02d:%02d", curSec / 3600, (curSec % 3600) / 60, curSec % 60) else String.format("%d:%02d", curSec / 60, curSec % 60),
                        color = theme.textSecondary,
                        fontSize = 12.sp
                    )
                    Text(
                        text = if (durSec >= 3600) String.format("%d:%02d:%02d", durSec / 3600, (durSec % 3600) / 60, durSec % 60) else String.format("%d:%02d", durSec / 60, durSec % 60),
                        color = theme.textSecondary,
                        fontSize = 12.sp
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Playback Controls Row (Shuffle, Prev, Play/Pause, Next, Repeat)
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp)
            ) {
                val availableWidth = maxWidth
                val isCompact = availableWidth < 350.dp
                val isMedium = availableWidth in 350.dp..390.dp

                val playSize = if (isCompact) 56.dp else if (isMedium) 62.dp else 68.dp
                val playIconSize = if (isCompact) 30.dp else if (isMedium) 34.dp else 38.dp
                val circleBtnSize = if (isCompact) 38.dp else if (isMedium) 42.dp else 44.dp
                val circleIconSize = if (isCompact) 20.dp else if (isMedium) 24.dp else 26.dp
                val skipBtnSize = if (isCompact) 28.dp else if (isMedium) 32.dp else 36.dp
                val skipIconSize = if (isCompact) 18.dp else if (isMedium) 22.dp else 24.dp
                val navIconSize = if (isCompact) 26.dp else if (isMedium) 30.dp else 34.dp

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Surface(
                        shape = CircleShape,
                        color = if (isShuffle) theme.accentColor.copy(alpha = 0.22f) else theme.headerBg.copy(alpha = 0.85f),
                        border = BorderStroke(
                            width = if (isShuffle) 1.5.dp else 1.dp,
                            color = if (isShuffle) theme.accentColor else theme.textSecondary.copy(alpha = 0.35f)
                        ),
                        modifier = Modifier.size(circleBtnSize)
                    ) {
                        IconButton(
                            onClick = onToggleShuffle,
                            modifier = Modifier
                                .fillMaxSize()
                                .testTag("btn_full_shuffle")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Shuffle,
                                contentDescription = "Shuffle",
                                tint = if (isShuffle) theme.accentColor else theme.textSecondary,
                                modifier = Modifier.size(circleIconSize)
                            )
                        }
                    }

                    IconButton(
                        onClick = onPrev,
                        modifier = Modifier
                            .size(if (isCompact) 36.dp else 44.dp)
                            .testTag("btn_full_prev")
                    ) {
                        Icon(
                            imageVector = Icons.Default.SkipPrevious,
                            contentDescription = "Previous",
                            tint = theme.textPrimary,
                            modifier = Modifier.size(navIconSize)
                        )
                    }

                    if (showForwardBackward) {
                        IconButton(
                            onClick = { onSeek((currentPosMs - 10000L).coerceAtLeast(0L)) },
                            modifier = Modifier
                                .size(skipBtnSize)
                                .testTag("btn_full_rewind_10")
                        ) {
                            Icon(
                                imageVector = Icons.Default.FastRewind,
                                contentDescription = "Rewind 10 seconds",
                                tint = theme.textSecondary,
                                modifier = Modifier.size(skipIconSize)
                            )
                        }
                    }

                    Box(
                        modifier = Modifier
                            .size(playSize)
                            .clip(CircleShape)
                            .background(theme.accentColor)
                            .clickable(onClick = onTogglePlay)
                            .testTag("btn_full_play_pause"),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                            contentDescription = if (isPlaying) "Pause" else "Play",
                            tint = Color.Black,
                            modifier = Modifier.size(playIconSize)
                        )
                    }

                    if (showForwardBackward) {
                        IconButton(
                            onClick = { onSeek((currentPosMs + 10000L).coerceAtMost(durationMs)) },
                            modifier = Modifier
                                .size(skipBtnSize)
                                .testTag("btn_full_forward_10")
                        ) {
                            Icon(
                                imageVector = Icons.Default.FastForward,
                                contentDescription = "Forward 10 seconds",
                                tint = theme.textSecondary,
                                modifier = Modifier.size(skipIconSize)
                            )
                        }
                    }

                    IconButton(
                        onClick = onNext,
                        modifier = Modifier
                            .size(if (isCompact) 36.dp else 44.dp)
                            .testTag("btn_full_next")
                    ) {
                        Icon(
                            imageVector = Icons.Default.SkipNext,
                            contentDescription = "Next",
                            tint = theme.textPrimary,
                            modifier = Modifier.size(navIconSize)
                        )
                    }

                    Surface(
                        shape = CircleShape,
                        color = if (repeatMode != RepeatMode.OFF) theme.accentColor.copy(alpha = 0.22f) else theme.headerBg.copy(alpha = 0.85f),
                        border = BorderStroke(
                            width = if (repeatMode != RepeatMode.OFF) 1.5.dp else 1.dp,
                            color = if (repeatMode != RepeatMode.OFF) theme.accentColor else theme.textSecondary.copy(alpha = 0.35f)
                        ),
                        modifier = Modifier.size(circleBtnSize)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .clickable(onClick = onToggleRepeat)
                                .testTag("btn_full_repeat"),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = when (repeatMode) {
                                    RepeatMode.ONE -> Icons.Default.RepeatOne
                                    RepeatMode.ALL -> Icons.Default.Repeat
                                    RepeatMode.OFF -> Icons.Default.Repeat
                                },
                                contentDescription = "Repeat",
                                tint = if (repeatMode != RepeatMode.OFF) theme.accentColor else theme.textSecondary,
                                modifier = Modifier.size(circleIconSize)
                            )
                            if (repeatMode != RepeatMode.OFF) {
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.BottomCenter)
                                        .padding(bottom = 2.dp)
                                        .size(4.dp)
                                        .clip(CircleShape)
                                        .background(theme.accentColor)
                                )
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))
        }
    }
}

@Composable
private fun UnifiedFullPlayerLyricsTabContent(
    track: Track,
    isPlaying: Boolean,
    currentPosMs: Long,
    durationMs: Long,
    lyricsState: LyricsState,
    activeLineIndex: Int,
    lyricsListState: androidx.compose.foundation.lazy.LazyListState,
    theme: ThemeConfig,
    customWallpaperUri: String?,
    onClose: () -> Unit,
    onSelectSongTab: () -> Unit,
    onSelectLyricsTab: () -> Unit,
    onTogglePlay: () -> Unit,
    onSeek: (Long) -> Unit,
    onOpenWallpapers: () -> Unit,
    onPasteClick: () -> Unit,
    onImportClick: () -> Unit,
    onRetryOnline: () -> Unit
) {
    val effectiveDurationMs = when {
        durationMs > 0L -> durationMs
        track.duration > 0L -> track.duration * 1000L
        else -> 1000L
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF3E180B))
    ) {
        // Subtle blurred cover art / theme backdrop matching Image 2 warm rich aesthetics
        if (track.coverArt.isNotBlank()) {
            AsyncImage(
                model = track.coverArt,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .blur(32.dp)
                    .alpha(0.35f)
            )
        } else if (customWallpaperUri != null) {
            AsyncImage(
                model = customWallpaperUri,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .blur(26.dp)
                    .alpha(0.32f)
            )
        }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        listOf(
                            theme.accentColor.copy(alpha = 0.22f),
                            Color(0xFF4B190C).copy(alpha = 0.84f),
                            Color(0xFF280D06).copy(alpha = 0.94f)
                        )
                    )
                )
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .padding(horizontal = 16.dp, vertical = 10.dp)
        ) {
            // Top bar: v  |  Song | Lyrics  |  Wallpaper
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                IconButton(
                    onClick = onClose,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("btn_close_full_player")
                ) {
                    Icon(
                        imageVector = Icons.Default.KeyboardArrowDown,
                        contentDescription = "Minimize player",
                        tint = Color.White,
                        modifier = Modifier.size(30.dp)
                    )
                }

                Box(
                    modifier = Modifier.weight(1f),
                    contentAlignment = Alignment.Center
                ) {
                    SongLyricsTopToggle(
                        isLyricsSelected = true,
                        onSelectSong = onSelectSongTab,
                        onSelectLyrics = onSelectLyricsTab,
                        textColor = Color.White
                    )
                }

                WallpaperLogoIcon(
                    onClick = onOpenWallpapers,
                    tint = Color.White,
                    accentTint = theme.accentColor,
                    containerBg = Color.White.copy(alpha = 0.12f),
                    borderColor = Color.White.copy(alpha = 0.28f),
                    tag = "btn_now_playing_wallpaper_logo"
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Track mini header row matching Image 2 (Art + Title + Artist + optional quick Paste/Import actions)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color.White.copy(alpha = 0.12f)),
                    contentAlignment = Alignment.Center
                ) {
                    if (track.coverArt.isNotBlank()) {
                        AsyncImage(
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
                            modifier = Modifier.size(24.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.width(12.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = track.title,
                        color = Color.White,
                        fontSize = 15.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = cleanArtistName(track.artist),
                        color = Color.White.copy(alpha = 0.72f),
                        fontSize = 13.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                if (lyricsState is LyricsState.Found) {
                    IconButton(onClick = onPasteClick, modifier = Modifier.size(40.dp)) {
                        Icon(
                            imageVector = Icons.Default.ContentPaste,
                            contentDescription = "Paste lyrics",
                            tint = Color.White.copy(alpha = 0.85f),
                            modifier = Modifier.size(19.dp)
                        )
                    }
                    IconButton(onClick = onImportClick, modifier = Modifier.size(40.dp)) {
                        Icon(
                            imageVector = Icons.Default.NoteAdd,
                            contentDescription = "Import lyrics",
                            tint = Color.White.copy(alpha = 0.85f),
                            modifier = Modifier.size(19.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Main Lyrics Area
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentAlignment = Alignment.Center
            ) {
                when (lyricsState) {
                    is LyricsState.Loading, is LyricsState.None -> {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            CircularProgressIndicator(color = Color.White, modifier = Modifier.size(36.dp))
                            Spacer(modifier = Modifier.height(12.dp))
                            Text(
                                text = "Searching lyrics...",
                                color = Color.White.copy(alpha = 0.82f),
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }

                    is LyricsState.NotFound -> {
                        LyricsEmptyAndUploadSection(
                            isOffline = lyricsState.isOffline,
                            accentColor = theme.accentColor,
                            primaryTextColor = Color.White,
                            secondaryTextColor = Color.White.copy(alpha = 0.75f),
                            onPasteClick = onPasteClick,
                            onImportClick = onImportClick,
                            onRetryOnline = onRetryOnline
                        )
                    }

                    is LyricsState.Found -> {
                        Column(modifier = Modifier.fillMaxSize()) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 6.dp, vertical = 4.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = if (lyricsState.synced) "Synced • ${lyricsState.source}" else lyricsState.source,
                                    color = Color.White.copy(alpha = 0.65f),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                                TextButton(
                                    onClick = onRetryOnline,
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                    modifier = Modifier.height(28.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Refresh,
                                        contentDescription = "Refresh lyrics",
                                        tint = Color.White.copy(alpha = 0.85f),
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        text = "Refresh",
                                        color = Color.White.copy(alpha = 0.85f),
                                        fontSize = 11.sp
                                    )
                                }
                            }

                            LazyColumn(
                                state = lyricsListState,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .weight(1f),
                                contentPadding = PaddingValues(vertical = 20.dp, horizontal = 10.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                itemsIndexed(lyricsState.lines) { idx, line ->
                                    val isActive = idx == activeLineIndex
                                    Text(
                                        text = line.text.ifBlank { "♪" },
                                        fontSize = if (isActive) 21.sp else 16.5.sp,
                                        fontWeight = if (isActive) FontWeight.Bold else FontWeight.Medium,
                                        color = if (isActive) Color.White else Color.White.copy(alpha = if (lyricsState.synced) 0.52f else 0.86f),
                                        textAlign = TextAlign.Center,
                                        lineHeight = if (isActive) 28.sp else 23.sp,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(8.dp))
                                            .clickable {
                                                if (lyricsState.synced && line.timeMs >= 0L) {
                                                    onSeek(line.timeMs)
                                                }
                                            }
                                            .padding(vertical = 4.dp, horizontal = 6.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Compact Bottom Playback Strip matching Image 2 (Play/Pause button + timestamp + slider + duration)
            var isDragging by remember { mutableStateOf(false) }
            var dragPos by remember { mutableFloatStateOf(0f) }
            val maxDurFloat = effectiveDurationMs.coerceAtLeast(1000L).toFloat()
            val shownMs = if (isDragging) dragPos.toLong() else currentPosMs
            val rawSliderVal = if (isDragging) dragPos else currentPosMs.toFloat()
            val sliderVal = (if (rawSliderVal.isFinite()) rawSliderVal else 0f).coerceIn(0f, maxDurFloat)

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(46.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.92f))
                        .clickable(onClick = onTogglePlay)
                        .testTag("btn_lyrics_play_pause"),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                        contentDescription = if (isPlaying) "Pause" else "Play",
                        tint = Color(0xFF3E180B),
                        modifier = Modifier.size(26.dp)
                    )
                }

                Spacer(modifier = Modifier.width(12.dp))

                Text(
                    text = formatThemeTimestamp(shownMs),
                    color = Color.White.copy(alpha = 0.78f),
                    fontSize = 12.sp
                )

                Slider(
                    value = sliderVal,
                    onValueChange = {
                        isDragging = true
                        dragPos = it
                    },
                    onValueChangeFinished = {
                        isDragging = false
                        onSeek(dragPos.toLong())
                    },
                    valueRange = 0f..maxDurFloat,
                    colors = SliderDefaults.colors(
                        thumbColor = Color.White,
                        activeTrackColor = Color.White,
                        inactiveTrackColor = Color.White.copy(alpha = 0.25f)
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 8.dp)
                )

                Text(
                    text = formatThemeTimestamp(effectiveDurationMs),
                    color = Color.White.copy(alpha = 0.78f),
                    fontSize = 12.sp
                )
            }
        }
    }
}

@Composable
private fun UnifiedPlayerQuickActionsBar(
    playbackSpeed: Float,
    activeEffect: TrendingAudioEffect,
    isKaraokeMode: Boolean,
    hasKaraokeAccess: Boolean,
    isLyricsActive: Boolean,
    theme: ThemeConfig,
    useDarkContrastCapsule: Boolean,
    onOpenSpeed: () -> Unit,
    onToggleKaraoke: () -> Unit,
    onOpenEffect: () -> Unit,
    onOpenEqualizer: () -> Unit,
    onOpenSleepTimer: () -> Unit,
    onOpenLyricsTab: () -> Unit,
    onOpenQueue: () -> Unit,
    onOpenScreenSaver: () -> Unit
) {
    val barBg = if (useDarkContrastCapsule) Color(0xFF0D1117).copy(alpha = 0.88f) else Color.Transparent
    val iconTint = if (useDarkContrastCapsule) Color.White else theme.textPrimary
    val chipBg = if (useDarkContrastCapsule) Color.White.copy(alpha = 0.12f) else theme.headerBg
    val chipBorder = if (useDarkContrastCapsule) Color.White.copy(alpha = 0.20f) else theme.headerBorder

    Surface(
        color = barBg,
        shape = if (useDarkContrastCapsule) RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp) else RoundedCornerShape(0.dp),
        border = if (useDarkContrastCapsule) BorderStroke(0.7.dp, Color.White.copy(alpha = 0.12f)) else null,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("unified_quick_actions_bar")
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 4.dp)
        ) {
            Row(
                modifier = Modifier
                    .widthIn(min = maxWidth)
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                PlayerPillChip(
                    label = "${playbackSpeed}x",
                    isActive = playbackSpeed != 1.0f,
                    onClick = onOpenSpeed,
                    accentColor = theme.accentColor,
                    defaultBg = chipBg,
                    defaultBorder = chipBorder,
                    defaultText = iconTint,
                    tag = "quick_action_speed"
                )

                Spacer(modifier = Modifier.width(6.dp))

                PlayerPillChip(
                    label = if (isKaraokeMode && hasKaraokeAccess) "🎤 Karaoke ON" else if (hasKaraokeAccess) "Karaoke" else "Karaoke • 24h / PRO",
                    isActive = isKaraokeMode && hasKaraokeAccess,
                    onClick = onToggleKaraoke,
                    accentColor = theme.accentColor,
                    defaultBg = chipBg,
                    defaultBorder = chipBorder,
                    defaultText = iconTint,
                    tag = "quick_action_karaoke"
                )

                Spacer(modifier = Modifier.width(6.dp))

                PlayerPillChip(
                    label = activeEffect.label,
                    isActive = activeEffect != TrendingAudioEffect.OFF,
                    onClick = onOpenEffect,
                    accentColor = theme.accentColor,
                    defaultBg = chipBg,
                    defaultBorder = chipBorder,
                    defaultText = iconTint,
                    tag = "quick_action_fx"
                )

                IconButton(
                    onClick = onOpenEqualizer,
                    modifier = Modifier
                        .size(44.dp)
                        .testTag("quick_action_equalizer")
                ) {
                    Icon(
                        imageVector = Icons.Default.Tune,
                        contentDescription = "Equalizer",
                        tint = iconTint,
                        modifier = Modifier.size(21.dp)
                    )
                }

                IconButton(
                    onClick = onOpenSleepTimer,
                    modifier = Modifier
                        .size(44.dp)
                        .testTag("quick_action_sleep_timer")
                ) {
                    Icon(
                        imageVector = Icons.Default.AccessTime,
                        contentDescription = "Sleep timer",
                        tint = iconTint,
                        modifier = Modifier.size(21.dp)
                    )
                }

                IconButton(
                    onClick = onOpenLyricsTab,
                    modifier = Modifier
                        .size(44.dp)
                        .testTag("quick_action_lyrics")
                ) {
                    Icon(
                        imageVector = Icons.Default.Subtitles,
                        contentDescription = "Lyrics",
                        tint = if (isLyricsActive) theme.accentColor else iconTint,
                        modifier = Modifier.size(21.dp)
                    )
                }

                IconButton(
                    onClick = onOpenQueue,
                    modifier = Modifier
                        .size(44.dp)
                        .testTag("quick_action_queue")
                ) {
                    Icon(
                        imageVector = Icons.Default.QueueMusic,
                        contentDescription = "Queue",
                        tint = iconTint,
                        modifier = Modifier.size(21.dp)
                    )
                }

                Spacer(modifier = Modifier.width(6.dp))

                PlayerPillChip(
                    label = "Screen Saver",
                    isActive = false,
                    onClick = onOpenScreenSaver,
                    accentColor = theme.accentColor,
                    defaultBg = chipBg,
                    defaultBorder = chipBorder,
                    defaultText = iconTint,
                    tag = "quick_action_screen_saver"
                )
            }
        }
    }
}

@Composable
private fun PlayerPillChip(
    label: String,
    isActive: Boolean,
    onClick: () -> Unit,
    accentColor: Color,
    defaultBg: Color,
    defaultBorder: Color,
    defaultText: Color,
    tag: String
) {
    Box(
        modifier = Modifier
            .defaultMinSize(minHeight = 34.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(if (isActive) accentColor else defaultBg)
            .border(
                1.dp,
                if (isActive) accentColor else defaultBorder,
                RoundedCornerShape(16.dp)
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp)
            .testTag(tag),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = if (isActive) Color.Black else defaultText,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1
        )
    }
}
