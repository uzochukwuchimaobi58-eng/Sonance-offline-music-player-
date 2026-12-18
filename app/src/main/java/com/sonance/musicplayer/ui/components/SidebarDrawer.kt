package com.sonance.musicplayer.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Image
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sonance.musicplayer.R
import com.sonance.musicplayer.model.Playlist
import com.sonance.musicplayer.model.RepeatMode
import com.sonance.musicplayer.model.ThemeConfig

@Composable
fun SidebarDrawer(
    isOpen: Boolean,
    onClose: () -> Unit,
    playlists: List<Playlist>,
    repeatMode: RepeatMode,
    sleepTimerSec: Int?,
    onSelectPlaylist: (String) -> Unit,
    onOpenCreatePlaylist: () -> Unit,
    onOpenScanModal: (() -> Unit) = {},
    onOpenEqualizer: () -> Unit,
    onToggleRepeat: () -> Unit,
    onOpenThemes: () -> Unit,
    onOpenSleepTimer: () -> Unit,
    onEnterDriveMode: () -> Unit,
    onEnterLyricsMode: () -> Unit,
    onOpenWidgets: () -> Unit = {},
    onOpenSettings: () -> Unit,
    isPro: Boolean = false,
    onOpenPro: () -> Unit = {},
    customWallpaperUri: String? = null,
    theme: ThemeConfig,
    onOpenVideos: () -> Unit = {},
    onOpenFavorites: () -> Unit = {}
) {
    if (!isOpen) return

    ModalNavigationDrawer(
        drawerState = rememberDrawerState(initialValue = DrawerValue.Open, confirmStateChange = {
            if (it == DrawerValue.Closed) onClose()
            true
        }),
        drawerContent = {
            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                val screenHeight = maxHeight
                val drawerWidth = (maxWidth * 0.84f).coerceIn(260.dp, 316.dp)
                val isCompactHeight = screenHeight < 740.dp
                val isMediumHeight = screenHeight in 740.dp..830.dp

                val headerPadV = when {
                    isCompactHeight -> 10.dp
                    isMediumHeight -> 13.dp
                    else -> 16.dp
                }
                val itemPadV = when {
                    isCompactHeight -> 6.dp
                    isMediumHeight -> 7.5.dp
                    else -> 9.5.dp
                }
                val iconSize = if (isCompactHeight) 19.dp else 21.dp
                val itemFontSp = if (isCompactHeight) 13.sp else 13.5.sp
                val proCardPadV = if (isCompactHeight) 8.dp else 10.dp

                // Keep playlists expanded automatically only when tall enough to still show every menu item at once
                var isPlaylistsExpanded by remember(screenHeight >= 820.dp && playlists.size <= 3) {
                    mutableStateOf(screenHeight >= 820.dp && playlists.size <= 3)
                }

                ModalDrawerSheet(
                    drawerContainerColor = Color.Transparent,
                    drawerContentColor = theme.textPrimary,
                    modifier = Modifier
                        .width(drawerWidth)
                        .fillMaxHeight()
                        .testTag("sidebar_drawer_content")
                ) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        // Wallpaper background for side menu
                        if (customWallpaperUri != null) {
                            coil.compose.AsyncImage(
                                model = customWallpaperUri,
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                            Box(modifier = Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.65f)))
                        } else if (theme.coverDrawableRes != null) {
                            Image(
                                painter = painterResource(id = theme.coverDrawableRes),
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                            Box(modifier = Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.65f)))
                        } else {
                            Box(modifier = Modifier.fillMaxSize().background(theme.sidebarBg))
                        }

                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .navigationBarsPadding()
                        ) {
                            // Header brand
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .statusBarsPadding()
                                    .padding(horizontal = 16.dp, vertical = headerPadV),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(if (isCompactHeight) 38.dp else 44.dp)
                                        .clip(RoundedCornerShape(11.dp))
                                        .border(1.dp, Color(0xFFF9BE39).copy(alpha = 0.5f), RoundedCornerShape(11.dp)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Image(
                                        painter = painterResource(id = R.drawable.playstore_icon),
                                        contentDescription = "Music Player",
                                        modifier = Modifier.fillMaxSize(),
                                        contentScale = ContentScale.Crop
                                    )
                                }

                                Spacer(modifier = Modifier.width(12.dp))

                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Music Player",
                                        color = theme.textPrimary,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = if (isCompactHeight) 16.sp else 17.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = if (isPro) "PRO VIP Active • Ad-Free" else "Lossless Audio Player",
                                        color = if (isPro) Color(0xFFFFD700) else theme.textSecondary,
                                        fontSize = 11.5.sp,
                                        fontWeight = if (isPro) FontWeight.Bold else FontWeight.Normal,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }

                            HorizontalDivider(color = theme.headerBorder)

                            // Menu items (fits all items in a single view on small/standard devices, still scrollable for huge font scales)
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .weight(1f)
                                    .verticalScroll(rememberScrollState())
                                    .padding(vertical = 4.dp, horizontal = 10.dp)
                            ) {
                                // PRO Banner in Sidebar
                                Surface(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 4.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .clickable {
                                            onClose()
                                            onOpenPro()
                                        }
                                        .border(
                                            1.dp,
                                            if (isPro) Color(0xFFFFD700).copy(alpha = 0.6f) else Color(0xFFFFD700).copy(alpha = 0.3f),
                                            RoundedCornerShape(12.dp)
                                        )
                                        .testTag("sidebar_pro_card"),
                                    color = if (isPro) Color(0xFFFFD700).copy(alpha = 0.15f) else Color(0xFF1E293B)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = proCardPadV),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(if (isCompactHeight) 32.dp else 36.dp)
                                                .clip(CircleShape)
                                                .background(Color(0xFFFFD700).copy(alpha = 0.25f)),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.WorkspacePremium,
                                                contentDescription = null,
                                                tint = Color(0xFFFFD700),
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }

                                        Spacer(modifier = Modifier.width(10.dp))

                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = if (isPro) "Music Player PRO Member" else "Upgrade to PRO",
                                                color = Color(0xFFFFD700),
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 12.5.sp,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = if (isPro) "Ad-free listening enabled" else "Remove all ads • From $0.65/mo",
                                                color = theme.textSecondary,
                                                fontSize = 10.5.sp,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }

                                // Favorite Songs
                                SidebarItem(
                                    icon = Icons.Default.Favorite,
                                    title = "Favorite Songs",
                                    iconColor = Color(0xFFF43F5E),
                                    onClick = { onClose(); onOpenFavorites() },
                                    tag = "menu_favorite_songs",
                                    theme = theme,
                                    verticalPadding = itemPadV,
                                    iconSize = iconSize,
                                    fontSizeSp = itemFontSp.value
                                )

                                // Video
                                SidebarItem(
                                    icon = Icons.Default.VideoLibrary,
                                    title = "Video",
                                    iconColor = Color(0xFF22C55E),
                                    onClick = { onClose(); onOpenVideos() },
                                    tag = "menu_video_player",
                                    theme = theme,
                                    verticalPadding = itemPadV,
                                    iconSize = iconSize,
                                    fontSizeSp = itemFontSp.value
                                )

                                // Home Screen Widgets (10 working widget styles)
                                SidebarItem(
                                    icon = Icons.Default.Widgets,
                                    title = "Widgets",
                                    badge = "10",
                                    iconColor = Color(0xFF38BDF8),
                                    onClick = { onClose(); onOpenWidgets() },
                                    tag = "menu_widgets",
                                    theme = theme,
                                    verticalPadding = itemPadV,
                                    iconSize = iconSize,
                                    fontSizeSp = itemFontSp.value
                                )

                                // Playlists Section (compact collapsible header so rest of menu fits on first screen)
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 2.dp)
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 8.dp, vertical = 2.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            modifier = Modifier
                                                .weight(1f)
                                                .clip(RoundedCornerShape(8.dp))
                                                .clickable { isPlaylistsExpanded = !isPlaylistsExpanded }
                                                .padding(horizontal = 4.dp, vertical = 4.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.QueueMusic,
                                                contentDescription = null,
                                                tint = theme.accentColor,
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text(
                                                text = "PLAYLISTS (${playlists.size})",
                                                color = theme.accentColor,
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Bold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Icon(
                                                imageVector = if (isPlaylistsExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                                                contentDescription = if (isPlaylistsExpanded) "Collapse playlists" else "Expand playlists",
                                                tint = theme.accentColor,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }

                                        IconButton(
                                            onClick = { onClose(); onOpenCreatePlaylist() },
                                            modifier = Modifier
                                                .size(32.dp)
                                                .testTag("btn_sidebar_create_playlist")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Add,
                                                contentDescription = "Create Playlist",
                                                tint = theme.accentColor,
                                                modifier = Modifier.size(19.dp)
                                            )
                                        }
                                    }

                                    AnimatedVisibility(visible = isPlaylistsExpanded) {
                                        Column(modifier = Modifier.fillMaxWidth()) {
                                            if (playlists.isEmpty()) {
                                                Text(
                                                    text = "+ Create your first playlist",
                                                    color = theme.textSecondary,
                                                    fontSize = 12.sp,
                                                    modifier = Modifier
                                                        .padding(horizontal = 16.dp, vertical = 6.dp)
                                                        .clickable { onClose(); onOpenCreatePlaylist() }
                                                )
                                            } else {
                                                playlists.forEach { pl ->
                                                    Row(
                                                        modifier = Modifier
                                                            .fillMaxWidth()
                                                            .clip(RoundedCornerShape(8.dp))
                                                            .clickable {
                                                                onClose()
                                                                onSelectPlaylist(pl.id)
                                                            }
                                                            .padding(horizontal = 12.dp, vertical = 7.dp)
                                                            .testTag("menu_playlist_${pl.id}"),
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        horizontalArrangement = Arrangement.SpaceBetween
                                                    ) {
                                                        Row(
                                                            verticalAlignment = Alignment.CenterVertically,
                                                            modifier = Modifier.weight(1f)
                                                        ) {
                                                            Box(
                                                                modifier = Modifier
                                                                    .size(20.dp)
                                                                    .clip(CircleShape)
                                                                    .background(theme.accentColor.copy(alpha = 0.2f)),
                                                                contentAlignment = Alignment.Center
                                                            ) {
                                                                Icon(
                                                                    imageVector = Icons.Default.MusicNote,
                                                                    contentDescription = null,
                                                                    tint = theme.accentColor,
                                                                    modifier = Modifier.size(12.dp)
                                                                )
                                                            }
                                                            Spacer(modifier = Modifier.width(10.dp))
                                                            Text(
                                                                text = pl.name,
                                                                color = theme.textPrimary,
                                                                fontSize = 12.5.sp,
                                                                maxLines = 1,
                                                                overflow = TextOverflow.Ellipsis
                                                            )
                                                        }
                                                        Text(
                                                            text = "${pl.trackIds.size}",
                                                            color = theme.textSecondary,
                                                            fontSize = 11.sp
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }

                                HorizontalDivider(
                                    color = theme.headerBorder.copy(alpha = 0.5f),
                                    modifier = Modifier.padding(vertical = 2.dp)
                                )

                                // Equalizer
                                SidebarItem(
                                    icon = Icons.Default.Tune,
                                    title = "Equalizer",
                                    onClick = { onClose(); onOpenEqualizer() },
                                    tag = "menu_equalizer",
                                    theme = theme,
                                    verticalPadding = itemPadV,
                                    iconSize = iconSize,
                                    fontSizeSp = itemFontSp.value
                                )

                                // Repeat Mode
                                SidebarItem(
                                    icon = when (repeatMode) {
                                        RepeatMode.ONE -> Icons.Default.RepeatOne
                                        RepeatMode.ALL -> Icons.Default.Repeat
                                        RepeatMode.OFF -> Icons.Default.Repeat
                                    },
                                    title = when (repeatMode) {
                                        RepeatMode.ONE -> "Repeat Track (One)"
                                        RepeatMode.ALL -> "Repeat All Tracks"
                                        RepeatMode.OFF -> "Repeat (Off)"
                                    },
                                    badge = when (repeatMode) {
                                        RepeatMode.ONE -> "ONE"
                                        RepeatMode.ALL -> "ALL"
                                        RepeatMode.OFF -> null
                                    },
                                    iconColor = if (repeatMode != RepeatMode.OFF) theme.accentColor else theme.textSecondary,
                                    onClick = onToggleRepeat,
                                    tag = "menu_repeat_current",
                                    theme = theme,
                                    verticalPadding = itemPadV,
                                    iconSize = iconSize,
                                    fontSizeSp = itemFontSp.value
                                )

                                // Themes / App Wallpapers
                                SidebarItem(
                                    icon = Icons.Default.ColorLens,
                                    iconRes = R.drawable.ic_theme_shirt,
                                    title = "App Wallpapers",
                                    badge = theme.theme.displayName,
                                    onClick = { onClose(); onOpenThemes() },
                                    tag = "menu_themes",
                                    theme = theme,
                                    verticalPadding = itemPadV,
                                    iconSize = iconSize,
                                    fontSizeSp = itemFontSp.value
                                )

                                // Sleep Timer
                                val timerLabel = if (sleepTimerSec != null && sleepTimerSec > 0) {
                                    val m = sleepTimerSec / 60
                                    val s = sleepTimerSec % 60
                                    String.format("%d:%02d", m, s)
                                } else null

                                SidebarItem(
                                    icon = Icons.Default.AccessTime,
                                    title = "Sleep timer",
                                    badge = timerLabel,
                                    onClick = { onClose(); onOpenSleepTimer() },
                                    tag = "menu_sleep_timer",
                                    theme = theme,
                                    verticalPadding = itemPadV,
                                    iconSize = iconSize,
                                    fontSizeSp = itemFontSp.value
                                )

                                // Drive mode
                                SidebarItem(
                                    icon = Icons.Default.DirectionsCar,
                                    title = "Drive mode",
                                    onClick = { onClose(); onEnterDriveMode() },
                                    tag = "menu_drive_mode",
                                    theme = theme,
                                    verticalPadding = itemPadV,
                                    iconSize = iconSize,
                                    fontSizeSp = itemFontSp.value
                                )

                                // Lyrics mode
                                SidebarItem(
                                    icon = Icons.Default.Subtitles,
                                    title = "Lyrics mode",
                                    iconColor = theme.accentColor,
                                    onClick = { onClose(); onEnterLyricsMode() },
                                    tag = "menu_lyrics_mode",
                                    theme = theme,
                                    verticalPadding = itemPadV,
                                    iconSize = iconSize,
                                    fontSizeSp = itemFontSp.value
                                )

                                // Settings
                                SidebarItem(
                                    icon = Icons.Default.Settings,
                                    title = "Settings",
                                    onClick = { onClose(); onOpenSettings() },
                                    tag = "menu_settings",
                                    theme = theme,
                                    verticalPadding = itemPadV,
                                    iconSize = iconSize,
                                    fontSizeSp = itemFontSp.value
                                )

                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = "Music Player v${com.sonance.musicplayer.BuildConfig.VERSION_NAME} • ${theme.theme.displayName}",
                                    color = theme.textSecondary.copy(alpha = 0.6f),
                                    fontSize = 10.5.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }
                }
            }
        },
        content = {}
    )
}

@Composable
private fun SidebarItem(
    icon: ImageVector,
    title: String,
    badge: String? = null,
    iconColor: Color? = null,
    iconRes: Int? = null,
    onClick: () -> Unit,
    tag: String,
    theme: ThemeConfig,
    verticalPadding: Dp = 7.5.dp,
    iconSize: Dp = 21.dp,
    fontSizeSp: Float = 13.5f
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = verticalPadding)
            .testTag(tag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.weight(1f)
        ) {
            if (iconRes != null) {
                Icon(
                    painter = painterResource(id = iconRes),
                    contentDescription = null,
                    tint = iconColor ?: theme.textSecondary,
                    modifier = Modifier.size(iconSize)
                )
            } else {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = iconColor ?: theme.textSecondary,
                    modifier = Modifier.size(iconSize)
                )
            }
            Spacer(modifier = Modifier.width(14.dp))
            Text(
                text = title,
                color = theme.textPrimary,
                fontSize = fontSizeSp.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        if (badge != null) {
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = badge,
                color = theme.accentColor,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
