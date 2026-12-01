package com.sonance.musicplayer.ui.screens

import android.content.Context
import android.media.AudioManager
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.sonance.musicplayer.data.LyricsState
import com.sonance.musicplayer.model.RepeatMode
import com.sonance.musicplayer.model.Track
import com.sonance.musicplayer.ui.components.ThemeLogoIcon
import com.sonance.musicplayer.ui.components.WallpaperLogoIcon
import java.util.Locale

data class PlayerThemeUiState(
    val track: Track,
    val isPlaying: Boolean,
    val currentPosMs: Long,
    val durationMs: Long,
    val repeatMode: RepeatMode,
    val isShuffle: Boolean,
    val lyricsState: LyricsState,
    val activeLineIndex: Int,
    val showLyricsInline: Boolean,
    val onToggleInlineLyrics: () -> Unit,
    val onClose: () -> Unit,
    val onTogglePlay: () -> Unit,
    val onPrev: () -> Unit,
    val onNext: () -> Unit,
    val onSeek: (Long) -> Unit,
    val onToggleRepeat: () -> Unit,
    val onToggleShuffle: () -> Unit,
    val onToggleFavorite: (String) -> Unit,
    val onOpenEqualizer: () -> Unit,
    val onOpenLyrics: () -> Unit,
    val onOpenQueue: () -> Unit,
    val onOpenMusicTrim: (Track) -> Unit,
    val onOpenPlayerThemes: () -> Unit,
    val onOpenWallpapers: () -> Unit,
    val onRetryLyrics: () -> Unit,
    val isLyricsTabSelected: Boolean = false,
    val onSelectSongTab: () -> Unit = {},
    val onSelectLyricsTab: () -> Unit = {}
)

fun cleanArtistName(artist: String): String {
    return if (artist.isBlank() || artist == "<unknown>") "Unknown Artist" else artist
}

fun cleanAlbumName(album: String): String {
    return if (album.isBlank() || album == "<unknown>") "Now Playing" else album
}

fun effectiveTrackDurationMs(state: PlayerThemeUiState): Long {
    return when {
        state.durationMs > 0L -> state.durationMs
        state.track.duration > 0L -> state.track.duration * 1000L
        else -> 1000L
    }
}

fun formatThemeTimestamp(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val h = totalSec / 3600L
    val m = (totalSec % 3600L) / 60L
    val s = totalSec % 60L
    return if (h > 0) String.format(Locale.US, "%d:%02d:%02d", h, m, s)
    else String.format(Locale.US, "%d:%02d", m, s)
}

fun formatRemainingTimestamp(currentMs: Long, totalMs: Long): String {
    val remMs = (totalMs - currentMs).coerceAtLeast(0L)
    return "-${formatThemeTimestamp(remMs)}"
}

fun currentLyricExcerpt(lyricsState: LyricsState, activeLineIndex: Int, track: Track): String {
    if (lyricsState is LyricsState.Found && lyricsState.lines.isNotEmpty()) {
        val idx = if (activeLineIndex in lyricsState.lines.indices) activeLineIndex else 0
        val line1 = lyricsState.lines[idx].text.trim()
        val line2 = lyricsState.lines.getOrNull(idx + 1)?.text?.trim().orEmpty()
        val combined = listOf(line1, line2).filter { it.isNotBlank() }.joinToString("\n")
        if (combined.isNotBlank()) return combined
    }
    return "${cleanArtistName(track.artist)} • ${cleanAlbumName(track.album)}"
}

@Composable
fun ThemeArtworkImage(
    track: Track,
    modifier: Modifier = Modifier,
    fallbackDrawableRes: Int? = null,
    grayscale: Boolean = false,
    accentFallback: Color = Color(0xFF22C55E),
    bgFallback: Color = Color(0xFF1E293B)
) {
    val bwFilter = remember(grayscale) {
        if (grayscale) {
            ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(0f) })
        } else null
    }
    Box(modifier = modifier.background(bgFallback), contentAlignment = Alignment.Center) {
        when {
            track.coverArt.isNotBlank() -> {
                AsyncImage(
                    model = track.coverArt,
                    contentDescription = track.title,
                    contentScale = ContentScale.Crop,
                    colorFilter = bwFilter,
                    modifier = Modifier.fillMaxSize()
                )
            }
            fallbackDrawableRes != null -> {
                Image(
                    painter = painterResource(id = fallbackDrawableRes),
                    contentDescription = track.title,
                    contentScale = ContentScale.Crop,
                    colorFilter = bwFilter,
                    modifier = Modifier.fillMaxSize()
                )
            }
            else -> {
                Icon(
                    imageVector = Icons.Default.MusicNote,
                    contentDescription = track.title,
                    tint = accentFallback,
                    modifier = Modifier.size(56.dp)
                )
            }
        }
    }
}

@Composable
fun ThemedTopHeaderWithWallpaper(
    state: PlayerThemeUiState,
    textColor: Color = Color.White,
    subtitleText: String? = null,
    accentTint: Color = Color(0xFF38BDF8),
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        IconButton(
            onClick = state.onClose,
            modifier = Modifier
                .size(48.dp)
                .testTag("btn_close_full_player")
        ) {
            Icon(
                imageVector = Icons.Default.KeyboardArrowDown,
                contentDescription = "Minimize player",
                tint = textColor,
                modifier = Modifier.size(28.dp)
            )
        }

        Box(
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = 4.dp),
            contentAlignment = Alignment.Center
        ) {
            SongLyricsTopToggle(
                isLyricsSelected = state.isLyricsTabSelected,
                onSelectSong = state.onSelectSongTab,
                onSelectLyrics = state.onSelectLyricsTab,
                textColor = textColor
            )
        }

        // Circled Position #1 on Now Playing: Wallpaper Logo Icon
        WallpaperLogoIcon(
            onClick = state.onOpenWallpapers,
            tint = textColor,
            accentTint = accentTint,
            containerBg = textColor.copy(alpha = 0.12f),
            borderColor = textColor.copy(alpha = 0.28f),
            tag = "btn_now_playing_wallpaper_logo"
        )
    }
}

@Composable
fun ThemeActionHeartAndThemePair(
    track: Track,
    onToggleFavorite: (String) -> Unit,
    onOpenPlayerThemes: () -> Unit,
    iconTint: Color = Color.White,
    themeAccentTint: Color = Color(0xFF22C55E),
    activeHeartTint: Color = Color(0xFFF43F5E),
    modifier: Modifier = Modifier
) {
    var isFavLocal by remember(track.id, track.isFavorite) { mutableStateOf(track.isFavorite) }
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Circled Position #2 on Now Playing: Theme Logo Icon right next to Favorite Heart
        ThemeLogoIcon(
            onClick = onOpenPlayerThemes,
            tint = iconTint,
            accentTint = themeAccentTint,
            containerBg = iconTint.copy(alpha = 0.10f),
            borderColor = iconTint.copy(alpha = 0.26f),
            tag = "btn_now_playing_theme_logo"
        )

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
                tint = if (isFavLocal) activeHeartTint else iconTint.copy(alpha = 0.85f),
                modifier = Modifier.size(25.dp)
            )
        }
    }
}

@Composable
fun ThinThemeSeekBar(
    currentPosMs: Long,
    durationMs: Long,
    onSeek: (Long) -> Unit,
    activeColor: Color = Color.White,
    inactiveColor: Color = Color.White.copy(alpha = 0.30f),
    thumbColor: Color = Color.White,
    thumbRadiusDp: Dp = 5.dp,
    trackHeightDp: Dp = 2.5.dp,
    modifier: Modifier = Modifier
) {
    val safeTotal = durationMs.coerceAtLeast(1000L)
    var isDragging by remember { mutableStateOf(false) }
    var dragFraction by remember { mutableFloatStateOf(0f) }
    val liveFraction = (currentPosMs.toFloat() / safeTotal.toFloat()).coerceIn(0f, 1f)
    val displayFraction = if (isDragging) dragFraction else liveFraction

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(28.dp)
            .pointerInput(safeTotal) {
                detectTapGestures { offset ->
                    val frac = (offset.x / size.width.toFloat()).coerceIn(0f, 1f)
                    onSeek((frac * safeTotal).toLong())
                }
            }
            .pointerInput(safeTotal) {
                detectHorizontalDragGestures(
                    onDragStart = { offset ->
                        isDragging = true
                        dragFraction = (offset.x / size.width.toFloat()).coerceIn(0f, 1f)
                    },
                    onHorizontalDrag = { change, _ ->
                        change.consume()
                        dragFraction = (change.position.x / size.width.toFloat()).coerceIn(0f, 1f)
                    },
                    onDragEnd = {
                        onSeek((dragFraction * safeTotal).toLong())
                        isDragging = false
                    },
                    onDragCancel = { isDragging = false }
                )
            }
            .testTag("full_player_slider"),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxWidth().height(16.dp)) {
            val cy = size.height / 2f
            val hPx = trackHeightDp.toPx()
            val radiusPx = thumbRadiusDp.toPx()
            val usableW = (size.width - radiusPx * 2f).coerceAtLeast(1f)
            val thumbX = radiusPx + displayFraction * usableW

            drawRoundRect(
                color = inactiveColor,
                topLeft = Offset(radiusPx, cy - hPx / 2f),
                size = Size(usableW, hPx),
                cornerRadius = CornerRadius(hPx / 2f, hPx / 2f)
            )
            drawRoundRect(
                color = activeColor,
                topLeft = Offset(radiusPx, cy - hPx / 2f),
                size = Size((thumbX - radiusPx).coerceAtLeast(0f), hPx),
                cornerRadius = CornerRadius(hPx / 2f, hPx / 2f)
            )
            drawCircle(
                color = thumbColor,
                radius = radiusPx,
                center = Offset(thumbX, cy)
            )
        }
    }
}

@Composable
fun PillTimestampSeekBar(
    currentPosMs: Long,
    durationMs: Long,
    onSeek: (Long) -> Unit,
    activeTrackColor: Color = Color.White,
    inactiveTrackColor: Color = Color.White.copy(alpha = 0.25f),
    pillColor: Color = Color.White,
    pillTextColor: Color = Color(0xFF1F2937),
    modifier: Modifier = Modifier
) {
    val safeTotal = durationMs.coerceAtLeast(1000L)
    var isDragging by remember { mutableStateOf(false) }
    var dragFraction by remember { mutableFloatStateOf(0f) }
    val liveFraction = (currentPosMs.toFloat() / safeTotal.toFloat()).coerceIn(0f, 1f)
    val displayFraction = if (isDragging) dragFraction else liveFraction
    val shownPosMs = if (isDragging) (dragFraction * safeTotal).toLong() else currentPosMs

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .height(34.dp)
            .pointerInput(safeTotal) {
                detectTapGestures { offset ->
                    val frac = (offset.x / size.width.toFloat()).coerceIn(0f, 1f)
                    onSeek((frac * safeTotal).toLong())
                }
            }
            .pointerInput(safeTotal) {
                detectHorizontalDragGestures(
                    onDragStart = { offset ->
                        isDragging = true
                        dragFraction = (offset.x / size.width.toFloat()).coerceIn(0f, 1f)
                    },
                    onHorizontalDrag = { change, _ ->
                        change.consume()
                        dragFraction = (change.position.x / size.width.toFloat()).coerceIn(0f, 1f)
                    },
                    onDragEnd = {
                        onSeek((dragFraction * safeTotal).toLong())
                        isDragging = false
                    },
                    onDragCancel = { isDragging = false }
                )
            }
            .testTag("full_player_slider"),
        contentAlignment = Alignment.CenterStart
    ) {
        val trackHeight = 3.dp
        val pillWidth = 86.dp
        val maxOffsetDp = (maxWidth - pillWidth).coerceAtLeast(0.dp)
        val pillOffsetX = maxOffsetDp * displayFraction

        // Track background + active track
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(trackHeight)
                .clip(CircleShape)
                .background(inactiveTrackColor)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(displayFraction.coerceIn(0.02f, 1f))
                    .fillMaxHeight()
                    .background(activeTrackColor)
            )
        }

        // Sliding white timestamp pill
        Surface(
            modifier = Modifier
                .offset(x = pillOffsetX)
                .width(pillWidth)
                .height(24.dp),
            shape = CircleShape,
            color = pillColor,
            shadowElevation = 4.dp
        ) {
            Box(contentAlignment = Alignment.Center) {
                Text(
                    text = "${formatThemeTimestamp(shownPosMs)} / ${formatThemeTimestamp(safeTotal)}",
                    color = pillTextColor,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
fun LiveSystemVolumeSlider(
    tintColor: Color = Color.White,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val audioManager = remember(context) {
        context.applicationContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    }
    val maxVol = remember(audioManager) {
        (audioManager?.getStreamMaxVolume(AudioManager.STREAM_MUSIC) ?: 15).coerceAtLeast(1)
    }
    var volLevel by remember {
        mutableFloatStateOf(
            (audioManager?.getStreamVolume(AudioManager.STREAM_MUSIC) ?: 8).toFloat() / maxVol.toFloat()
        )
    }

    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Icon(
            imageVector = Icons.Default.VolumeDown,
            contentDescription = "Volume down",
            tint = tintColor.copy(alpha = 0.85f),
            modifier = Modifier.size(18.dp)
        )
        Slider(
            value = volLevel,
            onValueChange = { frac ->
                volLevel = frac
                val targetVol = (frac * maxVol).toInt().coerceIn(0, maxVol)
                try {
                    audioManager?.setStreamVolume(AudioManager.STREAM_MUSIC, targetVol, 0)
                } catch (_: Throwable) {}
            },
            colors = SliderDefaults.colors(
                thumbColor = tintColor,
                activeTrackColor = tintColor,
                inactiveTrackColor = tintColor.copy(alpha = 0.28f)
            ),
            modifier = Modifier.weight(1f)
        )
        Icon(
            imageVector = Icons.Default.VolumeUp,
            contentDescription = "Volume up",
            tint = tintColor.copy(alpha = 0.85f),
            modifier = Modifier.size(18.dp)
        )
    }
}

@Composable
fun ThemeInlineLyricsCard(
    state: PlayerThemeUiState,
    accentColor: Color,
    textColor: Color = Color.White,
    cardBg: Color = Color.Black.copy(alpha = 0.45f),
    modifier: Modifier = Modifier
) {
    val listState = rememberLazyListState()
    LaunchedEffect(state.activeLineIndex) {
        if (state.activeLineIndex >= 0) {
            listState.animateScrollToItem((state.activeLineIndex - 2).coerceAtLeast(0))
        }
    }

    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(18.dp),
        color = cardBg,
        border = androidx.compose.foundation.BorderStroke(1.dp, Color.White.copy(alpha = 0.14f))
    ) {
        when (val ls = state.lyricsState) {
            is LyricsState.Loading, is LyricsState.None -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = accentColor, modifier = Modifier.size(28.dp))
                }
            }
            is LyricsState.NotFound -> {
                Column(
                    modifier = Modifier.fillMaxSize().padding(16.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text("Lyrics not available", color = textColor, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = state.onRetryLyrics) {
                            Text("Retry", color = accentColor, fontSize = 12.sp)
                        }
                        Button(
                            onClick = state.onOpenLyrics,
                            colors = ButtonDefaults.buttonColors(containerColor = accentColor)
                        ) {
                            Text("Full Mode", color = Color.Black, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
            is LyricsState.Found -> {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    itemsIndexed(ls.lines) { idx, line ->
                        val active = idx == state.activeLineIndex
                        Text(
                            text = line.text.ifBlank { "♪" },
                            color = if (active) accentColor else textColor.copy(alpha = 0.72f),
                            fontSize = if (active) 16.sp else 13.5.sp,
                            fontWeight = if (active) FontWeight.Bold else FontWeight.Normal,
                            textAlign = TextAlign.Center,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    if (ls.synced && line.timeMs >= 0) state.onSeek(line.timeMs)
                                }
                        )
                    }
                }
            }
        }
    }
}
