package com.sonance.musicplayer.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sonance.musicplayer.model.ActiveView
import com.sonance.musicplayer.model.EqualizerSettings
import com.sonance.musicplayer.model.MusicBassSettings
import com.sonance.musicplayer.model.Playlist
import com.sonance.musicplayer.model.RemoteBackendSettings
import com.sonance.musicplayer.model.ThemeConfig
import com.sonance.musicplayer.model.Track
import com.sonance.musicplayer.model.TrendingAudioEffect
import com.sonance.musicplayer.ui.components.ThemeLogoIcon
import com.sonance.musicplayer.ui.components.WallpaperLogoIcon
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun HomeScreen(
    tracks: List<Track>,
    playlists: List<Playlist>,
    theme: ThemeConfig,
    showShuffleButton: Boolean = true,
    remoteSettings: RemoteBackendSettings? = null,
    currentTrack: Track? = null,
    isPlaying: Boolean = false,
    isScanning: Boolean = false,
    isKaraokeActive: Boolean = false,
    isPro: Boolean = false,
    musicBassSettings: MusicBassSettings = MusicBassSettings(),
    eqSettings: EqualizerSettings = EqualizerSettings(),
    activeAudioEffect: TrendingAudioEffect = TrendingAudioEffect.OFF,
    onSelectView: (ActiveView) -> Unit,
    onSelectPlaylist: (String) -> Unit,
    onOpenCreatePlaylist: () -> Unit,
    onShuffleAll: () -> Unit,
    onOpenMusicTrim: () -> Unit,
    onOpenKaraoke: () -> Unit,
    onOpenMusicBass: () -> Unit,
    onOpenEqualizer: () -> Unit,
    onPlayTrack: ((Track, List<Track>) -> Unit)? = null,
    onToggleFavorite: ((String) -> Unit)? = null,
    recentPlayCount: Int? = null,
    mostPlayCount: Int? = null,
    recentTracks: List<Track> = emptyList(),
    videosCount: Int = 0,
    onTogglePlay: (() -> Unit)? = null,
    onNextTrack: (() -> Unit)? = null,
    onOpenFullPlayer: (() -> Unit)? = null,
    hasAudioPermission: Boolean = true,
    onRequestAudioPermission: (() -> Unit)? = null,
    onRescanMusic: (() -> Unit)? = null,
    onPickAudioFile: (() -> Unit)? = null,
    onOpenPlayerThemes: (() -> Unit)? = null,
    onOpenWallpapers: (() -> Unit)? = null,
    onOpenVoiceRecords: () -> Unit = {}
) {
    val context = LocalContext.current
    var isAnnouncementDismissed by remember { mutableStateOf(false) }

    val musicCount = tracks.size
    val videoCount = videosCount
    val favoriteCount = remember(tracks) { tracks.count { it.isFavorite } }
    val folderCount = remember(tracks) {
        tracks.mapNotNull { if (it.folder.isNotBlank()) it.folder else null }.distinct().size.coerceAtLeast(if (tracks.isNotEmpty()) 1 else 0)
    }
    val recentAddCount = remember(tracks) {
        val count = tracks.count { it.dateAdded > 0 }
        if (count > 0) count.coerceAtMost(tracks.size) else tracks.size.coerceAtMost(30)
    }
    val effectiveMostPlayCount = mostPlayCount ?: remember(tracks) { tracks.count { it.playCount > 0 } }

    BoxWithConstraints(
        modifier = Modifier.fillMaxSize()
    ) {
        val isCompactScreen = maxWidth < 360.dp
        val scrollState = rememberScrollState()
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 700.dp)
                .align(Alignment.TopCenter)
                .verticalScroll(scrollState)
                .padding(horizontal = if (isCompactScreen) 10.dp else 14.dp, vertical = 4.dp)
        ) {
            // Cloud Broadcast Announcement (if active)
            if (remoteSettings != null && remoteSettings.announcementEnabled && !isAnnouncementDismissed) {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 12.dp)
                        .border(1.dp, Color(0xFF22C55E).copy(alpha = 0.5f), RoundedCornerShape(14.dp))
                        .testTag("backend_announcement_banner"),
                    shape = RoundedCornerShape(14.dp),
                    color = Color(0xFF14161C)
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(32.dp)
                                    .clip(CircleShape)
                                    .background(Color(0xFF22C55E).copy(alpha = 0.2f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Campaign,
                                    contentDescription = "Announcement",
                                    tint = Color(0xFF22C55E),
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "MUSIC PLAYER",
                                    color = Color(0xFF22C55E),
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 1.sp
                                )
                                Text(
                                    text = remoteSettings.announcementTitle,
                                    color = Color.White,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            IconButton(
                                onClick = { isAnnouncementDismissed = true }
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = "Dismiss",
                                    tint = Color(0xFF8E8E93),
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }

            // Background MediaStore scanning handles offline music discovery without cluttering Home.

            // ==========================================
            // 6 FACETED GEM BUTTONS WITH COUNT BADGES
            // ROW 1: [LIBRARY] [VIDEO PLAYER] [FAVORITE]
            // ROW 2: [FOLDER] [RECENT ADD] [MOST PLAY]
            // ==========================================
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // 1. LIBRARY (Royal Sapphire Gem)
                BeveledGemCard(
                    title = "MUSIC LIBRARY",
                    count = musicCount,
                    icon = Icons.Default.MusicNote,
                    primaryColor = Color(0xFF2555B4),
                    highlightColor = Color(0xFF4C82F7),
                    deepColor = Color(0xFF153375),
                    modifier = Modifier.weight(1f),
                    tag = "card_library",
                    onClick = { onSelectView(ActiveView.LIBRARY) }
                )

                // 2. VIDEO (Terracotta / Warm Amber Gem)
                BeveledGemCard(
                    title = "VIDEO",
                    count = videoCount,
                    icon = Icons.Default.VideoLibrary,
                    primaryColor = Color(0xFFBF5B3A),
                    highlightColor = Color(0xFFDE7C5B),
                    deepColor = Color(0xFF8C381E),
                    modifier = Modifier.weight(1f),
                    tag = "card_video_player",
                    onClick = { onSelectView(ActiveView.VIDEOS) }
                )

                // 3. RECENT PLAY (Emerald Hi-Fi Gem)
                val totalRecentPlay = recentPlayCount ?: remember(tracks) { tracks.count { it.lastPlayed > 0L || it.playCount > 0 } }
                BeveledGemCard(
                    title = "RECENT PLAY",
                    count = totalRecentPlay,
                    icon = Icons.Default.History,
                    primaryColor = Color(0xFF1E7E50),
                    highlightColor = Color(0xFF22C55E),
                    deepColor = Color(0xFF10462B),
                    modifier = Modifier.weight(1f),
                    tag = "card_recent_play",
                    onClick = { onSelectView(ActiveView.RECENT_PLAY) }
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // 4. FOLDER (Jade Emerald Gem)
                BeveledGemCard(
                    title = "FOLDER",
                    count = folderCount,
                    icon = Icons.Default.Folder,
                    primaryColor = Color(0xFF2E7D5B),
                    highlightColor = Color(0xFF4FA87F),
                    deepColor = Color(0xFF1B4E38),
                    modifier = Modifier.weight(1f),
                    tag = "card_folder",
                    onClick = { onSelectView(ActiveView.FOLDER) }
                )

                // 5. RECENT ADD (Deep Cyan / Teal Gem)
                BeveledGemCard(
                    title = "RECENT ADD",
                    count = recentAddCount,
                    icon = Icons.Default.PlaylistAddCheck,
                    primaryColor = Color(0xFF1A6B73),
                    highlightColor = Color(0xFF33959F),
                    deepColor = Color(0xFF104348),
                    modifier = Modifier.weight(1f),
                    tag = "card_recent_add",
                    onClick = { onSelectView(ActiveView.RECENT_ADD) }
                )

                // 6. MOST PLAY (Amethyst Purple Gem)
                BeveledGemCard(
                    title = "MOST PLAY",
                    count = effectiveMostPlayCount,
                    icon = Icons.Default.Equalizer,
                    primaryColor = Color(0xFF6B3A82),
                    highlightColor = Color(0xFF9857B8),
                    deepColor = Color(0xFF421C55),
                    modifier = Modifier.weight(1f),
                    tag = "card_most_play",
                    onClick = { onSelectView(ActiveView.MOST_PLAY) }
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            // ==========================================
            // VOICE RECORD SECTION (replaces STUDIO TOOLS)
            // ==========================================
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 2.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Surface(
                    onClick = onOpenVoiceRecords,
                    shape = RoundedCornerShape(14.dp),
                    color = Color.Black.copy(alpha = 0.28f),
                    border = BorderStroke(1.dp, Color(0xFFF87171).copy(alpha = 0.45f)),
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .heightIn(min = 48.dp)
                        .testTag("btn_home_voice_records")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .clip(CircleShape)
                                .background(Color(0xFFEF4444).copy(alpha = 0.22f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Mic,
                                contentDescription = "Voice Record",
                                tint = Color(0xFFF87171),
                                modifier = Modifier.size(16.dp)
                            )
                        }
                        Text(
                            text = "VOICE RECORD",
                            color = Color.White,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.ExtraBold,
                            letterSpacing = 0.9.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Icon(
                            imageVector = Icons.Default.ChevronRight,
                            contentDescription = null,
                            tint = Color.White.copy(alpha = 0.72f),
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {

                    // Exclusive Circled Placement #1 & #2 on Home: Player Theme Logo + Wallpaper Logo
                    ThemeLogoIcon(
                        onClick = { onOpenPlayerThemes?.invoke() },
                        tint = Color.White,
                        accentTint = theme.accentColor,
                        containerBg = Color.White.copy(alpha = 0.08f),
                        borderColor = Color.White.copy(alpha = 0.22f),
                        tag = "btn_home_theme_logo"
                    )
                    WallpaperLogoIcon(
                        onClick = { onOpenWallpapers?.invoke() },
                        tint = Color.White,
                        accentTint = Color(0xFF38BDF8),
                        containerBg = Color.White.copy(alpha = 0.08f),
                        borderColor = Color.White.copy(alpha = 0.22f),
                        tag = "btn_home_wallpaper_logo"
                    )
                }
            }

            // Studio Tools Grid - Fixed card height eliminates double IntrinsicSize.Max measurement passes during scroll
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // Top Row: Music Trim & Karaoke Mode with spacing
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(94.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                        StudioMusicTrimModule(
                            activeAudioEffect = activeAudioEffect,
                            isCompact = isCompactScreen,
                            onClick = onOpenMusicTrim
                        )
                    }
                    Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                        StudioKaraokeModule(
                            isActive = isKaraokeActive,
                            isPro = isPro,
                            isCompact = isCompactScreen,
                            onClick = onOpenKaraoke
                        )
                    }
                }

                // Bottom Row: Music Bass & Sound Equalizer with spacing
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(94.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                        StudioMusicBassModule(
                            settings = musicBassSettings,
                            isCompact = isCompactScreen,
                            onClick = onOpenMusicBass
                        )
                    }
                    Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                        StudioSoundEqualizerModule(
                            eqSettings = eqSettings,
                            isCompact = isCompactScreen,
                            onClick = onOpenEqualizer
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // ==========================================
            // PLAYLISTS SECTION (compact for small Android screens)
            // ==========================================
            val trackMapById = remember(tracks) { tracks.associateBy { it.id } }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 2.dp, bottom = 4.dp)
            ) {
                Row(
                    modifier = Modifier.align(Alignment.CenterStart),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(3.5.dp, 13.dp)
                            .clip(RoundedCornerShape(2.dp))
                            .background(theme.accentColor)
                    )
                    Text(
                        text = "PLAYLISTS",
                        color = Color.White,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = 0.8.sp
                    )
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(theme.accentColor.copy(alpha = 0.22f))
                            .padding(horizontal = 6.dp, vertical = 1.dp)
                    ) {
                        Text(
                            text = "${playlists.size}",
                            color = theme.accentColor,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(14.dp))
                        .background(theme.accentColor.copy(alpha = 0.22f))
                        .border(1.dp, theme.accentColor.copy(alpha = 0.6f), RoundedCornerShape(14.dp))
                        .clickable(onClick = onOpenCreatePlaylist)
                        .padding(horizontal = 12.dp, vertical = 5.dp)
                        .testTag("btn_home_create_playlist"),
                    contentAlignment = Alignment.Center
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Add,
                            contentDescription = "Create playlist",
                            tint = theme.accentColor,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = "New",
                            color = Color.White,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            if (playlists.isEmpty()) {
                Surface(
                    onClick = onOpenCreatePlaylist,
                    shape = RoundedCornerShape(12.dp),
                    color = Color.Black.copy(alpha = 0.24f),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.16f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("card_home_empty_playlists")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(30.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(theme.accentColor.copy(alpha = 0.18f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.QueueMusic,
                                contentDescription = null,
                                tint = theme.accentColor,
                                modifier = Modifier.size(17.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "No playlists yet",
                                color = Color.White,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "Tap to create your first playlist",
                                color = Color.White.copy(alpha = 0.68f),
                                fontSize = 10.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Icon(
                            imageVector = Icons.Default.AddCircleOutline,
                            contentDescription = null,
                            tint = theme.accentColor,
                            modifier = Modifier.size(17.dp)
                        )
                    }
                }
            } else {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    playlists.forEach { pl ->
                        val count = pl.trackIds.count { trackMapById.containsKey(it) }
                        val coverArt = pl.trackIds.firstNotNullOfOrNull { id ->
                            trackMapById[id]?.coverArt?.takeIf { it.isNotBlank() }
                        }
                        Surface(
                            onClick = { onSelectPlaylist(pl.id) },
                            shape = RoundedCornerShape(12.dp),
                            color = Color.Black.copy(alpha = 0.24f),
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.16f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("home_playlist_${pl.id}")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 10.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(32.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(theme.accentColor.copy(alpha = 0.18f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (!coverArt.isNullOrBlank()) {
                                        coil.compose.AsyncImage(
                                            model = coverArt,
                                            contentDescription = pl.name,
                                            contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                    } else {
                                        Icon(
                                            imageVector = Icons.Default.QueueMusic,
                                            contentDescription = null,
                                            tint = theme.accentColor,
                                            modifier = Modifier.size(17.dp)
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = pl.name,
                                        color = Color.White,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "$count ${if (count == 1) "song" else "songs"}",
                                        color = Color.White.copy(alpha = 0.68f),
                                        fontSize = 10.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Icon(
                                    imageVector = Icons.Default.ChevronRight,
                                    contentDescription = null,
                                    tint = Color.White.copy(alpha = 0.7f),
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }

            // Bottom clearance for Floating Action Button and bottom mini player button
            Spacer(modifier = Modifier.height(84.dp))
        }

        // Vibrant Green Shuffle All Floating Action Button (Matching the picture)
        if (showShuffleButton) {
            FloatingActionButton(
                onClick = onShuffleAll,
                containerColor = Color(0xFF22C55E),
                contentColor = Color.Black,
                shape = CircleShape,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(bottom = 14.dp, end = 14.dp)
                    .size(52.dp)
                    .testTag("btn_fab_shuffle_all")
            ) {
                Icon(
                    imageVector = Icons.Default.Shuffle,
                    contentDescription = "Shuffle playback",
                    tint = Color.White,
                    modifier = Modifier.size(24.dp)
                )
            }
        }
    }
}

/**
 * Clean Frosted Music Section Card with subtle colored glass tint and translucent count pill
 */
@Composable
private fun BeveledGemCard(
    title: String,
    count: Int? = null,
    icon: ImageVector,
    primaryColor: Color,
    highlightColor: Color,
    deepColor: Color,
    modifier: Modifier = Modifier,
    tag: String,
    onClick: () -> Unit
) {
    Surface(
        modifier = modifier
            .heightIn(min = 72.dp)
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .testTag(tag),
        shape = RoundedCornerShape(16.dp),
        color = primaryColor.copy(alpha = 0.24f),
        border = BorderStroke(1.dp, highlightColor.copy(alpha = 0.55f))
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            highlightColor.copy(alpha = 0.22f),
                            deepColor.copy(alpha = 0.20f)
                        )
                    )
                )
        ) {
            // Top-right soft translucent count badge
            count?.let { cnt ->
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(top = 6.dp, end = 6.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(highlightColor.copy(alpha = 0.24f))
                        .border(0.8.dp, highlightColor.copy(alpha = 0.55f), RoundedCornerShape(8.dp))
                        .padding(horizontal = 6.dp, vertical = 1.5.dp)
                ) {
                    Text(
                        text = "$cnt",
                        color = Color.White,
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = 0.4.sp
                    )
                }
            }

            // Center-aligned icon and uppercase section label
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.Center)
                    .padding(start = 5.dp, end = 5.dp, top = 14.dp, bottom = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = title,
                    tint = Color.White,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.height(3.dp))
                Text(
                    text = title,
                    color = Color.White,
                    fontSize = if (title.length > 11) 9.sp else 10.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = if (title.length > 11) 0.1.sp else 0.3.sp,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

/**
 * Compact live ON / OFF pill shown directly on Studio Tool modules
 */
@Composable
private fun StudioStatusPill(
    isActive: Boolean,
    activeLabel: String = "ON",
    inactiveLabel: String = "OFF",
    activeAccent: Color,
    tag: String
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(
                if (isActive) activeAccent.copy(alpha = 0.25f) else Color.Black.copy(alpha = 0.42f)
            )
            .border(
                width = 1.dp,
                color = if (isActive) activeAccent.copy(alpha = 0.85f) else Color.White.copy(alpha = 0.16f),
                shape = RoundedCornerShape(10.dp)
            )
            .padding(horizontal = 6.dp, vertical = 2.dp)
            .testTag(tag)
    ) {
        Box(
            modifier = Modifier
                .size(5.5.dp)
                .clip(CircleShape)
                .background(if (isActive) Color(0xFF22C55E) else Color(0xFF64748B))
        )
        Text(
            text = if (isActive) activeLabel else inactiveLabel,
            color = if (isActive) Color.White else Color(0xFF94A3B8),
            fontSize = 8.sp,
            fontWeight = FontWeight.Black,
            letterSpacing = 0.5.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/**
 * Studio Tool 1: "Music Trim" (Matching Picture Top-Left)
 */
@Composable
private fun StudioMusicTrimModule(
    activeAudioEffect: TrendingAudioEffect = TrendingAudioEffect.OFF,
    isCompact: Boolean = false,
    onClick: () -> Unit
) {
    val isFxActive = activeAudioEffect != TrendingAudioEffect.OFF
    val accent = Color(0xFF22C55E)
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .fillMaxHeight()
            .heightIn(min = 88.dp)
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .border(
                width = if (isFxActive) 1.5.dp else 1.dp,
                color = if (isFxActive) accent.copy(alpha = 0.85f) else Color.White.copy(alpha = 0.22f),
                shape = RoundedCornerShape(14.dp)
            )
            .testTag("card_music_trim"),
        color = if (isFxActive) accent.copy(alpha = 0.14f) else Color.Black.copy(alpha = 0.22f),
        shape = RoundedCornerShape(14.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(if (isCompact) 8.dp else 10.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Scissor Icon Badge in Green
                Box(
                    modifier = Modifier
                        .size(26.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(accent.copy(alpha = 0.25f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.ContentCut,
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(15.dp)
                    )
                }

                Spacer(modifier = Modifier.width(6.dp))

                // Recessed Audio Waveform LCD Display with Trimmer Handles & Time
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(38.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(Color.Black.copy(alpha = 0.35f))
                        .border(1.dp, Color.White.copy(alpha = 0.15f), RoundedCornerShape(6.dp))
                ) {
                    // Audio waveform & trim sliders
                    val heights = remember {
                        floatArrayOf(
                            0.2f, 0.4f, 0.7f, 0.5f, 0.9f, 0.6f, 0.8f, 0.95f, 0.75f, 0.85f,
                            0.6f, 0.9f, 0.4f, 0.7f, 0.85f, 0.6f, 0.5f, 0.75f, 0.9f, 0.4f,
                            0.6f, 0.8f, 0.5f, 0.3f, 0.7f, 0.5f, 0.4f, 0.2f
                        )
                    }
                    val waveColor = remember(accent) { accent.copy(alpha = 0.85f) }
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val w = size.width
                        val h = size.height
                        val centerY = h / 2f

                        // Green audio waveform peaks
                        val barCount = heights.size
                        val barWidth = (w - 20.dp.toPx()) / barCount

                        for (i in 0 until barCount) {
                            val factor = heights[i]
                            val barH = (h * 0.75f) * factor
                            val x = 10.dp.toPx() + i * barWidth
                            drawLine(
                                color = waveColor,
                                start = Offset(x, centerY - barH / 2),
                                end = Offset(x, centerY + barH / 2),
                                strokeWidth = 1.8.dp.toPx()
                            )
                        }

                        // Left trimmer bracket/handle
                        val leftX = 14.dp.toPx()
                        drawLine(
                            color = Color.White,
                            start = Offset(leftX, 3.dp.toPx()),
                            end = Offset(leftX, h - 3.dp.toPx()),
                            strokeWidth = 2.dp.toPx()
                        )
                        drawRoundRect(
                            color = Color(0xFFE2E8F0),
                            topLeft = Offset(leftX - 3.dp.toPx(), h / 2f - 4.dp.toPx()),
                            size = Size(6.dp.toPx(), 8.dp.toPx()),
                            cornerRadius = CornerRadius(2.dp.toPx())
                        )

                        // Right trimmer bracket/handle
                        val rightX = w - 14.dp.toPx()
                        drawLine(
                            color = Color.White,
                            start = Offset(rightX, 3.dp.toPx()),
                            end = Offset(rightX, h - 3.dp.toPx()),
                            strokeWidth = 2.dp.toPx()
                        )
                        drawRoundRect(
                            color = Color(0xFFE2E8F0),
                            topLeft = Offset(rightX - 3.dp.toPx(), h / 2f - 4.dp.toPx()),
                            size = Size(6.dp.toPx(), 8.dp.toPx()),
                            cornerRadius = CornerRadius(2.dp.toPx())
                        )
                    }

                    // Digital time badge in bottom right of waveform LCD
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(bottom = 2.dp, end = 4.dp)
                            .clip(RoundedCornerShape(3.dp))
                            .background(Color.Black.copy(alpha = 0.65f))
                            .padding(horizontal = 4.dp, vertical = 1.dp)
                    ) {
                        Text(
                            text = "00:02:05",
                            color = Color(0xFFA7F3D0),
                            fontSize = 8.sp,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            // Title below + active FX badge if an audio effect is running
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Music Trim",
                    color = Color.White,
                    fontSize = if (isCompact) 11.5.sp else 12.5.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                if (isFxActive) {
                    Spacer(modifier = Modifier.width(4.dp))
                    StudioStatusPill(
                        isActive = true,
                        activeLabel = "ON",
                        activeAccent = accent,
                        tag = "badge_trim_fx_status"
                    )
                }
            }
        }
    }
}

/**
 * Studio Tool 2: "Karaoke Mode" (Matching Picture Top-Right)
 */
@Composable
private fun StudioKaraokeModule(
    isActive: Boolean = false,
    isPro: Boolean = false,
    isCompact: Boolean = false,
    onClick: () -> Unit
) {
    val accent = Color(0xFFFB7185)
    val goldColor = Color(0xFFFFD700)
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .fillMaxHeight()
            .heightIn(min = 88.dp)
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .border(
                width = if (isActive && isPro) 1.5.dp else 1.dp,
                color = if (isActive && isPro) accent.copy(alpha = 0.9f) else Color.White.copy(alpha = 0.22f),
                shape = RoundedCornerShape(14.dp)
            )
            .testTag("card_karaoke_studio"),
        color = if (isActive && isPro) Color(0xFFE11D48).copy(alpha = 0.22f) else Color.Black.copy(alpha = 0.22f),
        shape = RoundedCornerShape(14.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(if (isCompact) 8.dp else 10.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Microphone Icon Badge in Coral/Red
                Box(
                    modifier = Modifier
                        .size(26.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(
                            if (isActive && isPro) Color(0xFFE11D48).copy(alpha = 0.45f) else Color(0xFFE11D48).copy(alpha = 0.22f)
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Mic,
                        contentDescription = null,
                        tint = if (isActive && isPro) Color.White else accent,
                        modifier = Modifier.size(15.dp)
                    )
                }

                if (!isPro) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp),
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(goldColor.copy(alpha = 0.18f))
                            .border(1.dp, goldColor.copy(alpha = 0.85f), RoundedCornerShape(10.dp))
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                            .testTag("badge_karaoke_pro")
                    ) {
                        Icon(
                            imageVector = Icons.Default.WorkspacePremium,
                            contentDescription = "PRO",
                            tint = goldColor,
                            modifier = Modifier.size(10.dp)
                        )
                        Text(
                            text = "PRO",
                            color = goldColor,
                            fontSize = 8.sp,
                            fontWeight = FontWeight.Black,
                            letterSpacing = 0.5.sp
                        )
                    }
                } else {
                    // Live ON / OFF Status Badge
                    StudioStatusPill(
                        isActive = isActive,
                        activeLabel = "ON",
                        inactiveLabel = "OFF",
                        activeAccent = accent,
                        tag = "badge_karaoke_status"
                    )
                }
            }

            Column {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Karaoke Mode",
                        color = Color.White,
                        fontSize = if (isCompact) 11.5.sp else 12.5.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = if (isActive) "Active" else "AI Vocal",
                        color = if (isActive) Color(0xFFFDA4AF) else Color(0xFF94A3B8),
                        fontSize = 9.sp,
                        fontWeight = if (isActive) FontWeight.Bold else FontWeight.Normal,
                        maxLines = 1,
                        softWrap = false
                    )
                }

                Spacer(modifier = Modifier.height(4.dp))

                // Hardware VU-Meter / Gradient LED Level Bar with Brushed Slider Knob
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(14.dp)
                        .clip(RoundedCornerShape(7.dp))
                        .background(Color.Black.copy(alpha = 0.35f))
                        .border(1.dp, Color.White.copy(alpha = 0.15f), RoundedCornerShape(7.dp))
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val w = size.width
                        val h = size.height

                        val levelFrac = if (isActive) 0.78f else 0.25f
                        drawRoundRect(
                            brush = Brush.horizontalGradient(
                                colors = if (isActive) {
                                    listOf(
                                        Color(0xFF22C55E),
                                        Color(0xFFFACC15),
                                        Color(0xFFFB923C),
                                        Color(0xFFEF4444)
                                    )
                                } else {
                                    listOf(
                                        Color(0xFF475569),
                                        Color(0xFF64748B)
                                    )
                                }
                            ),
                            size = Size(w * levelFrac, h),
                            cornerRadius = CornerRadius(7.dp.toPx())
                        )

                        // Brushed Silver Fader Knob
                        val knobX = (w * levelFrac).coerceIn(5.dp.toPx(), w - 5.dp.toPx())
                        drawRoundRect(
                            color = Color(0xFFE2E8F0),
                            topLeft = Offset(knobX - 4.dp.toPx(), 1.dp.toPx()),
                            size = Size(8.dp.toPx(), h - 2.dp.toPx()),
                            cornerRadius = CornerRadius(3.dp.toPx())
                        )
                        drawLine(
                            color = Color(0xFF475569),
                            start = Offset(knobX, 3.dp.toPx()),
                            end = Offset(knobX, h - 3.dp.toPx()),
                            strokeWidth = 1.dp.toPx()
                        )
                    }
                }
            }
        }
    }
}

/**
 * Studio Tool 3: "Music Bass" (Matching Picture Bottom-Left)
 */
@Composable
private fun StudioMusicBassModule(
    settings: MusicBassSettings = MusicBassSettings(),
    isCompact: Boolean = false,
    onClick: () -> Unit
) {
    val isActive = settings.enabled || settings.virtualizerEnabled || settings.soundBalanceEnabled
    val accent = Color(0xFFF59E0B)
    val dialFraction = when {
        settings.enabled -> (settings.bassBoost / 100f).coerceIn(0f, 1f)
        settings.virtualizerEnabled -> (settings.virtualizerStrength / 100f).coerceIn(0f, 1f)
        settings.soundBalanceEnabled -> 0.5f
        else -> 0f
    }
    val centerValueText = when {
        settings.enabled -> "${settings.bassBoost}%"
        settings.virtualizerEnabled -> "${settings.virtualizerStrength}%"
        settings.soundBalanceEnabled -> "BAL"
        else -> "OFF"
    }
    val centerSubText = when {
        settings.enabled -> "Bass"
        settings.virtualizerEnabled -> "3D"
        settings.soundBalanceEnabled -> "L/R"
        else -> "Muted"
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .fillMaxHeight()
            .heightIn(min = 88.dp)
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .border(
                width = if (isActive) 1.5.dp else 1.dp,
                color = if (isActive) accent.copy(alpha = 0.9f) else Color.White.copy(alpha = 0.22f),
                shape = RoundedCornerShape(14.dp)
            )
            .testTag("card_music_bass"),
        color = if (isActive) accent.copy(alpha = 0.16f) else Color.Black.copy(alpha = 0.22f),
        shape = RoundedCornerShape(14.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(if (isCompact) 8.dp else 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight(),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    // Amber Sound Waves Icon Badge
                    Box(
                        modifier = Modifier
                            .size(26.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(if (isActive) accent.copy(alpha = 0.4f) else accent.copy(alpha = 0.22f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.GraphicEq,
                            contentDescription = null,
                            tint = if (isActive) Color.White else Color(0xFFFBBF24),
                            modifier = Modifier.size(15.dp)
                        )
                    }

                    StudioStatusPill(
                        isActive = isActive,
                        activeLabel = "ON",
                        inactiveLabel = "OFF",
                        activeAccent = accent,
                        tag = "badge_music_bass_status"
                    )
                }

                Spacer(modifier = Modifier.height(6.dp))

                Column {
                    Text(
                        text = "Music Bass",
                        color = Color.White,
                        fontSize = if (isCompact) 11.5.sp else 12.5.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (isActive) {
                        Text(
                            text = settings.presetName,
                            color = Color(0xFFFDE68A),
                            fontSize = 9.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.width(4.dp))

            // Realistic Rotary Audio Potentiometer Dial Knob (adapts cleanly on compact screens so title has room)
            Box(
                modifier = Modifier
                    .size(if (isCompact) 54.dp else 62.dp),
                contentAlignment = Alignment.Center
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val center = Offset(size.width / 2f, size.height / 2f)
                    val outerRadius = size.width / 2f - 2.dp.toPx()
                    val knobRadius = outerRadius * 0.68f

                    // Outer Scale Tick Marks
                    val totalTicks = 24
                    val startAngle = 135f
                    val sweepAngle = 270f
                    val activeTicks = if (isActive) (dialFraction * totalTicks).toInt() else -1
                    for (i in 0..totalTicks) {
                        val angleDeg = startAngle + (i.toFloat() / totalTicks) * sweepAngle
                        val angleRad = Math.toRadians(angleDeg.toDouble())
                        val r1 = outerRadius - 3.dp.toPx()
                        val r2 = outerRadius
                        val p1 = Offset(
                            (center.x + r1 * cos(angleRad)).toFloat(),
                            (center.y + r1 * sin(angleRad)).toFloat()
                        )
                        val p2 = Offset(
                            (center.x + r2 * cos(angleRad)).toFloat(),
                            (center.y + r2 * sin(angleRad)).toFloat()
                        )
                        drawLine(
                            color = if (i <= activeTicks) accent else Color(0xFF64748B),
                            start = p1,
                            end = p2,
                            strokeWidth = 1.2.dp.toPx()
                        )
                    }

                    // Rotary Knob Body (Translucent Metallic with border)
                    drawCircle(
                        color = Color.Black.copy(alpha = 0.45f),
                        radius = knobRadius + 2.dp.toPx(),
                        center = center
                    )
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(Color.White.copy(alpha = 0.25f), Color.Black.copy(alpha = 0.50f)),
                            center = center,
                            radius = knobRadius
                        ),
                        radius = knobRadius,
                        center = center
                    )
                    drawCircle(
                        color = if (isActive) accent.copy(alpha = 0.7f) else Color.White.copy(alpha = 0.20f),
                        radius = knobRadius,
                        center = center,
                        style = Stroke(width = 1.dp.toPx())
                    )

                    // Indicator Notch Line matching active percentage
                    val indicatorAngleDeg = startAngle + dialFraction * sweepAngle
                    val indicatorRad = Math.toRadians(indicatorAngleDeg.toDouble())
                    val notchInner = Offset(
                        (center.x + (knobRadius * 0.45f) * cos(indicatorRad)).toFloat(),
                        (center.y + (knobRadius * 0.45f) * sin(indicatorRad)).toFloat()
                    )
                    val notchOuter = Offset(
                        (center.x + (knobRadius * 0.9f) * cos(indicatorRad)).toFloat(),
                        (center.y + (knobRadius * 0.9f) * sin(indicatorRad)).toFloat()
                    )
                    drawLine(
                        color = if (isActive) accent else Color(0xFF94A3B8),
                        start = notchInner,
                        end = notchOuter,
                        strokeWidth = 2.dp.toPx(),
                        cap = StrokeCap.Round
                    )
                }

                // Digital center readout
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Text(
                        text = centerValueText,
                        color = if (isActive) Color.White else Color(0xFF94A3B8),
                        fontSize = 8.5.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                    Text(
                        text = centerSubText,
                        color = if (isActive) Color(0xFFFDE68A) else Color(0xFF64748B),
                        fontSize = 6.5.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

/**
 * Studio Tool 4: "Sound Equalizer" (Matching Picture Bottom-Right)
 */
@Composable
private fun StudioSoundEqualizerModule(
    eqSettings: EqualizerSettings = EqualizerSettings(),
    isCompact: Boolean = false,
    onClick: () -> Unit
) {
    val isActive = eqSettings.enabled
    val accent = Color(0xFFA855F7)
    val bandValues = remember(eqSettings.bands) {
        val sortedKeys = eqSettings.bands.keys.sorted()
        if (sortedKeys.isEmpty()) listOf(0.5f, 0.5f, 0.5f, 0.5f, 0.5f, 0.5f, 0.5f)
        else sortedKeys.take(7).map { k ->
            val v = eqSettings.bands[k] ?: 0
            ((v + 12f) / 24f).coerceIn(0.08f, 0.92f)
        }
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .fillMaxHeight()
            .heightIn(min = 88.dp)
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .border(
                width = if (isActive) 1.5.dp else 1.dp,
                color = if (isActive) accent.copy(alpha = 0.9f) else Color.White.copy(alpha = 0.22f),
                shape = RoundedCornerShape(14.dp)
            )
            .testTag("card_sound_equalizer"),
        color = if (isActive) accent.copy(alpha = 0.16f) else Color.Black.copy(alpha = 0.22f),
        shape = RoundedCornerShape(14.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(if (isCompact) 8.dp else 10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Purple Tune Icon Badge
                Box(
                    modifier = Modifier
                        .size(26.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(if (isActive) accent.copy(alpha = 0.42f) else accent.copy(alpha = 0.22f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Tune,
                        contentDescription = null,
                        tint = if (isActive) Color.White else Color(0xFFC084FC),
                        modifier = Modifier.size(15.dp)
                    )
                }

                // Live ON / OFF Status Pill
                StudioStatusPill(
                    isActive = isActive,
                    activeLabel = "ON",
                    inactiveLabel = "OFF",
                    activeAccent = accent,
                    tag = "badge_equalizer_status"
                )
            }

            // Hardware Graphic Equalizer Faders Display
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(28.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(Color.Black.copy(alpha = 0.35f))
                    .border(1.dp, Color.White.copy(alpha = 0.15f), RoundedCornerShape(6.dp))
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val w = size.width
                    val h = size.height
                    val sliderCount = bandValues.size.coerceAtLeast(1)
                    val spacing = w / (sliderCount + 1)

                    for (i in 0 until sliderCount) {
                        val x = spacing * (i + 1)
                        val pos = if (isActive) bandValues[i] else 0.5f
                        val knobY = 4.dp.toPx() + (h - 8.dp.toPx()) * (1f - pos)

                        // Vertical Groove Track
                        drawLine(
                            color = Color.White.copy(alpha = 0.20f),
                            start = Offset(x, 4.dp.toPx()),
                            end = Offset(x, h - 4.dp.toPx()),
                            strokeWidth = 2.dp.toPx(),
                            cap = StrokeCap.Round
                        )

                        if (isActive) {
                            drawLine(
                                color = Color(0xFFC084FC),
                                start = Offset(x, h - 4.dp.toPx()),
                                end = Offset(x, knobY),
                                strokeWidth = 2.dp.toPx(),
                                cap = StrokeCap.Round
                            )
                        }

                        // Brushed Silver Fader Cap
                        drawRoundRect(
                            color = if (isActive) Color(0xFFE9D5FF) else Color(0xFF94A3B8),
                            topLeft = Offset(x - 4.5.dp.toPx(), knobY - 2.5.dp.toPx()),
                            size = Size(9.dp.toPx(), 5.dp.toPx()),
                            cornerRadius = CornerRadius(1.5.dp.toPx())
                        )
                        drawLine(
                            color = Color(0xFF334155),
                            start = Offset(x - 3.dp.toPx(), knobY),
                            end = Offset(x + 3.dp.toPx(), knobY),
                            strokeWidth = 1.dp.toPx()
                        )
                    }
                }
            }

            // Title + active preset below (weighted so Sound Equalizer never clips vertically or horizontally)
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Sound Equalizer",
                    color = Color.White,
                    fontSize = if (isCompact) 11.5.sp else 12.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                if (isActive) {
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = eqSettings.preset.displayName,
                        color = Color(0xFFE9D5FF),
                        fontSize = 8.5.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}
