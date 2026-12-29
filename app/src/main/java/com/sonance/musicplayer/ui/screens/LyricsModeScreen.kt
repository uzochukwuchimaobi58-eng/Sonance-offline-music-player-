package com.sonance.musicplayer.ui.screens

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.NoteAdd
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sonance.musicplayer.data.LyricsRepository
import com.sonance.musicplayer.data.LyricsState
import com.sonance.musicplayer.model.ThemeConfig
import com.sonance.musicplayer.model.Track
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

@Composable
fun LyricsModeScreen(
    track: Track?,
    currentPosMs: Long,
    onSeek: (Long) -> Unit,
    onClose: () -> Unit,
    theme: ThemeConfig,
    isPro: Boolean = false,
    hasKaraokeAccess: Boolean = isPro,
    admobEnabled: Boolean = false,
    onOpenProUpgrade: () -> Unit = {},
    onUpdateLyrics: ((String) -> Unit)? = null,
    isKaraokeMode: Boolean = false,
    onToggleKaraoke: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val listState = rememberLazyListState()
    val coroutineScope = rememberCoroutineScope()
    val lyricsRepo = remember(context) { LyricsRepository.getInstance(context) }

    var lyricsState by remember { mutableStateOf<LyricsState>(LyricsState.None) }
    var lyricsJob by remember { mutableStateOf<Job?>(null) }
    var showPasteLyricsDialog by remember { mutableStateOf(false) }

    fun loadLyricsForTrack(tr: Track?, forceRefresh: Boolean = false) {
        lyricsJob?.cancel()
        if (tr == null) {
            lyricsState = LyricsState.None
            return
        }
        lyricsJob = coroutineScope.launch {
            lyricsState = LyricsState.Loading
            val state = lyricsRepo.load(tr, forceNetworkRefresh = forceRefresh)
            lyricsState = state
            if (state is LyricsState.Found) {
                val reconstructedLrc = state.lines.joinToString("\n") { line ->
                    if (state.synced && line.timeMs >= 0) {
                        val min = (line.timeMs / 1000) / 60
                        val sec = (line.timeMs / 1000) % 60
                        val frac = (line.timeMs % 1000) / 10
                        String.format(java.util.Locale.ROOT, "[%02d:%02d.%02d]%s", min, sec, frac, line.text)
                    } else {
                        line.text
                    }
                }
                onUpdateLyrics?.invoke(reconstructedLrc)
            }
        }
    }

    fun applyCustomLyrics(rawText: String, sourceLabel: String) {
        val tr = track ?: return
        coroutineScope.launch {
            val savedState = lyricsRepo.saveCustomLyrics(tr, rawText, source = sourceLabel)
            lyricsState = savedState
            if (savedState is LyricsState.Found) {
                onUpdateLyrics?.invoke(rawText)
                Toast.makeText(context, "Lyrics saved to song!", Toast.LENGTH_SHORT).show()
            }
        }
    }

    val launchImportLyricsPicker = rememberLyricsFileImportLauncher { importedContent ->
        applyCustomLyrics(importedContent, sourceLabel = "Imported")
    }

    val isOnline by com.sonance.musicplayer.ui.components.PersistentBannerManager.isOnlineState

    LaunchedEffect(track?.id) {
        loadLyricsForTrack(track, forceRefresh = false)
    }

    LaunchedEffect(isOnline, track?.id) {
        val current = lyricsState
        if (isOnline && track != null && current is LyricsState.NotFound && current.isOffline) {
            loadLyricsForTrack(track, forceRefresh = true)
        }
    }

    val activeIndex = remember(currentPosMs, lyricsState) {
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

    LaunchedEffect(activeIndex) {
        if (activeIndex >= 0) {
            coroutineScope.launch {
                listState.animateScrollToItem((activeIndex - 2).coerceAtLeast(0))
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(theme.bgCanvas)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 20.dp, vertical = 12.dp)
            .testTag("lyrics_mode_screen")
    ) {
        // Top Header Row
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                Icon(
                    imageVector = Icons.Default.Subtitles,
                    contentDescription = null,
                    tint = theme.accentColor,
                    modifier = Modifier.size(24.dp)
                )
                Spacer(modifier = Modifier.width(10.dp))
                Column {
                    Text(
                        text = track?.title ?: "Lyrics",
                        color = theme.textPrimary,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1
                    )
                    Text(
                        text = when (lyricsState) {
                            is LyricsState.Loading -> "Fetching lyrics..."
                            is LyricsState.Found -> {
                                val s = lyricsState as LyricsState.Found
                                if (s.synced) "Synchronized • ${s.source}" else s.source
                            }
                            is LyricsState.NotFound -> "Lyrics not found"
                            else -> cleanArtistName(track?.artist.orEmpty())
                        },
                        color = if (lyricsState is LyricsState.Loading) theme.accentColor else theme.textSecondary,
                        fontSize = 12.sp,
                        maxLines = 1
                    )
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                if (onToggleKaraoke != null) {
                    val karaokeOnForUser = isKaraokeMode && hasKaraokeAccess
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = if (karaokeOnForUser) Color(0xFFFB7185) else theme.headerBg.copy(alpha = 0.8f),
                        border = androidx.compose.foundation.BorderStroke(
                            1.dp,
                            when {
                                karaokeOnForUser -> Color(0xFFFB7185)
                                !hasKaraokeAccess -> Color(0xFFFFD700).copy(alpha = 0.75f)
                                else -> theme.headerBorder
                            }
                        ),
                        modifier = Modifier
                            .clickable { onToggleKaraoke() }
                            .padding(end = 6.dp)
                            .testTag("chip_lyrics_karaoke")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Mic,
                                contentDescription = null,
                                tint = when {
                                    karaokeOnForUser -> Color.White
                                    !hasKaraokeAccess -> Color(0xFFFFD700)
                                    else -> theme.textSecondary
                                },
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = when {
                                    karaokeOnForUser -> "Karaoke ON"
                                    hasKaraokeAccess -> "Karaoke"
                                    else -> "Karaoke • 24h"
                                },
                                color = when {
                                    karaokeOnForUser -> Color.White
                                    !hasKaraokeAccess -> Color(0xFFFFD700)
                                    else -> theme.textPrimary
                                },
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }

                // Paste & Import quick icon buttons
                if (track != null) {
                    IconButton(
                        onClick = { showPasteLyricsDialog = true },
                        modifier = Modifier.size(34.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.ContentPaste,
                            contentDescription = "Paste lyrics",
                            tint = theme.textSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    IconButton(
                        onClick = launchImportLyricsPicker,
                        modifier = Modifier.size(34.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.NoteAdd,
                            contentDescription = "Import lyrics file",
                            tint = theme.textSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                // Refresh / Re-fetch Button
                IconButton(
                    onClick = { loadLyricsForTrack(track, forceRefresh = true) },
                    modifier = Modifier.size(34.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Refresh,
                        contentDescription = "Refresh Lyrics",
                        tint = theme.textSecondary,
                        modifier = Modifier.size(19.dp)
                    )
                }

                // Download Lyrics (.lrc to Downloads folder)
                IconButton(
                    onClick = {
                        val state = lyricsState
                        if (track != null && state is LyricsState.Found) {
                            val content = state.lines.joinToString("\n") { line ->
                                if (state.synced && line.timeMs >= 0) {
                                    val min = (line.timeMs / 1000) / 60
                                    val sec = (line.timeMs / 1000) % 60
                                    val frac = (line.timeMs % 1000) / 10
                                    String.format(java.util.Locale.ROOT, "[%02d:%02d.%02d]%s", min, sec, frac, line.text)
                                } else {
                                    line.text
                                }
                            }
                            coroutineScope.launch {
                                com.sonance.musicplayer.util.AudioExportHelper.exportLyrics(
                                    context = context,
                                    track = track,
                                    lyricsContent = content
                                )
                            }
                        } else {
                            Toast.makeText(context, "No lyrics available to download", Toast.LENGTH_SHORT).show()
                        }
                    },
                    modifier = Modifier.size(34.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Download,
                        contentDescription = "Download Lyrics",
                        tint = theme.textSecondary,
                        modifier = Modifier.size(19.dp)
                    )
                }

                Spacer(modifier = Modifier.width(4.dp))

                IconButton(
                    onClick = onClose,
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(theme.headerBg)
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Close Lyrics",
                        tint = theme.textPrimary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        when (val state = lyricsState) {
            is LyricsState.Loading, is LyricsState.None -> {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        CircularProgressIndicator(
                            color = theme.accentColor,
                            strokeWidth = 3.dp,
                            modifier = Modifier.size(38.dp)
                        )
                        Spacer(modifier = Modifier.height(16.dp))
                        Text(
                            text = "Fetching lyrics...",
                            color = theme.textPrimary,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }

            is LyricsState.NotFound -> {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentAlignment = Alignment.Center
                ) {
                    LyricsEmptyAndUploadSection(
                        isOffline = state.isOffline,
                        accentColor = theme.accentColor,
                        primaryTextColor = theme.textPrimary,
                        secondaryTextColor = theme.textSecondary,
                        onPasteClick = { showPasteLyricsDialog = true },
                        onImportClick = launchImportLyricsPicker,
                        onRetryOnline = { loadLyricsForTrack(track, forceRefresh = true) }
                    )
                }
            }

            is LyricsState.Found -> {
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                    contentPadding = PaddingValues(vertical = 32.dp, horizontal = 8.dp)
                ) {
                    itemsIndexed(state.lines) { index, line ->
                        val isActive = index == activeIndex

                        Text(
                            text = line.text,
                            color = if (isActive) theme.accentColor else theme.textSecondary.copy(alpha = if (state.synced) 0.5f else 0.85f),
                            fontSize = if (isActive) 23.sp else 18.sp,
                            fontWeight = if (isActive) FontWeight.Bold else FontWeight.Normal,
                            textAlign = TextAlign.Center,
                            lineHeight = if (isActive) 30.sp else 24.sp,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .clickable {
                                    if (state.synced && line.timeMs >= 0) {
                                        onSeek(line.timeMs)
                                    }
                                }
                                .padding(vertical = 6.dp, horizontal = 10.dp)
                        )
                    }
                }
            }
        }

        // AdMob banner on bottom of Lyrics Mode if enabled
        if (!isPro && admobEnabled) {
            com.sonance.musicplayer.ui.components.AdMobBanner(
                isPro = isPro,
                admobEnabled = admobEnabled,
                onOpenProUpgrade = onOpenProUpgrade,
                theme = theme
            )
        }
    }

    if (track != null) {
        val existingText = remember(lyricsState, showPasteLyricsDialog) {
            val s = lyricsState
            if (s is LyricsState.Found) {
                s.lines.joinToString("\n") { line ->
                    if (s.synced && line.timeMs >= 0L) {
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
            initialText = existingText,
            trackTitle = track.title,
            accentColor = theme.accentColor,
            containerColor = theme.sidebarBg,
            textColor = theme.textPrimary,
            onDismiss = { showPasteLyricsDialog = false },
            onSave = { pasted ->
                applyCustomLyrics(pasted, sourceLabel = "Custom")
            }
        )
    }
}
