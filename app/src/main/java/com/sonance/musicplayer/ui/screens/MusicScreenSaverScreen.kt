package com.sonance.musicplayer.ui.screens

import android.os.Build
import android.text.format.DateFormat
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.sonance.musicplayer.R
import com.sonance.musicplayer.data.LyricsRepository
import com.sonance.musicplayer.data.LyricsState
import com.sonance.musicplayer.lyrics.LyricsQueryCleaner
import com.sonance.musicplayer.model.ThemeConfig
import com.sonance.musicplayer.model.Track
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Ambient OLED Music Screen Saver displaying live clock, album glow, quick playback controls,
 * and saved synced/plain lyrics loaded automatically from internal storage.
 */
@Composable
fun MusicScreenSaverScreen(
    track: Track?,
    isPlaying: Boolean,
    currentPosMs: Long,
    onTogglePlay: () -> Unit,
    onPrev: () -> Unit,
    onNext: () -> Unit,
    onSeek: (Long) -> Unit,
    onExit: () -> Unit,
    timeFormatPreference: String = "Auto",
    theme: ThemeConfig
) {
    BackHandler { onExit() }

    val context = LocalContext.current
    val lyricsRepo = remember(context) { LyricsRepository.getInstance(context) }

    var savedLyrics by remember(track?.id) {
        val t = track
        mutableStateOf<LyricsState.Found?>(
            if (t != null) {
                (lyricsRepo.peekCachedLyrics(t.id) as? LyricsState.Found)?.takeIf { it.lines.isNotEmpty() }
                    ?: if (t.lyrics.isNotBlank()) {
                        val synced = LyricsQueryCleaner.parseLrc(t.lyrics)
                        if (synced.isNotEmpty()) LyricsState.Found(synced, true, "Saved LRC")
                        else LyricsQueryCleaner.parsePlainLines(t.lyrics).takeIf { it.isNotEmpty() }
                            ?.let { LyricsState.Found(it, false, "Saved") }
                    } else null
            } else null
        )
    }

    LaunchedEffect(track?.id) {
        val t = track ?: return@LaunchedEffect
        val internal = lyricsRepo.loadSavedFromInternalStorage(t)
        if (internal != null && internal.lines.isNotEmpty()) {
            savedLyrics = internal
        }
        lyricsRepo.observeLyricsForTrack(t.id).collect { state ->
            if (state is LyricsState.Found && state.lines.isNotEmpty()) {
                savedLyrics = state
            }
        }
    }

    val listState = rememberLazyListState()
    val activeLineIndex = remember(currentPosMs, savedLyrics) {
        val ls = savedLyrics
        if (ls != null && ls.synced && ls.lines.isNotEmpty()) {
            var found = -1
            for (i in ls.lines.indices) {
                if (currentPosMs >= ls.lines[i].timeMs) found = i else break
            }
            found
        } else -1
    }

    LaunchedEffect(activeLineIndex) {
        if (activeLineIndex >= 0) {
            try {
                listState.animateScrollToItem((activeLineIndex - 2).coerceAtLeast(0))
            } catch (_: Throwable) {}
        }
    }

    // Gentle OLED anti-burn-in ambient drift
    var clockTickMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var burnInPhase by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) {
        while (isActive) {
            clockTickMs = System.currentTimeMillis()
            burnInPhase = (burnInPhase + 1) % 4
            delay(15_000L)
        }
    }
    val driftX by animateDpAsState(
        targetValue = when (burnInPhase) {
            1 -> 5.dp
            2 -> 5.dp
            3 -> (-5).dp
            else -> (-5).dp
        },
        animationSpec = tween(2500),
        label = "saver_drift_x"
    )
    val driftY by animateDpAsState(
        targetValue = when (burnInPhase) {
            1 -> (-4).dp
            2 -> 4.dp
            3 -> 4.dp
            else -> (-4).dp
        },
        animationSpec = tween(2500),
        label = "saver_drift_y"
    )

    val is24Hour = remember(timeFormatPreference) {
        when (timeFormatPreference) {
            "24-hour" -> true
            "12-hour" -> false
            else -> DateFormat.is24HourFormat(context)
        }
    }
    val timeText = remember(clockTickMs, is24Hour) {
        SimpleDateFormat(if (is24Hour) "HH:mm" else "h:mm a", Locale.getDefault()).format(Date(clockTickMs))
    }
    val dateText = remember(clockTickMs) {
        SimpleDateFormat("EEE, MMM d", Locale.getDefault()).format(Date(clockTickMs))
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF040507))
            .testTag("music_screen_saver_root")
    ) {
        val bgModifier = Modifier
            .fillMaxSize()
            .let { if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) it.blur(30.dp) else it }

        if (track != null && track.coverArt.isNotBlank()) {
            AsyncImage(
                model = track.coverArt,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = bgModifier
            )
        } else {
            Image(
                painter = painterResource(id = R.drawable.img_theme_dark_amoled),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = bgModifier
            )
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        listOf(
                            Color.Black.copy(alpha = 0.72f),
                            Color.Black.copy(alpha = 0.58f),
                            Color.Black.copy(alpha = 0.88f)
                        )
                    )
                )
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .widthIn(max = 580.dp)
                .align(Alignment.Center)
                .offset(x = driftX, y = driftY)
                .padding(horizontal = 24.dp, vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = CircleShape,
                    color = Color.White.copy(alpha = 0.08f),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.14f))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.MusicNote,
                            contentDescription = null,
                            tint = theme.accentColor,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "MUSIC SCREEN SAVER",
                            color = Color.White.copy(alpha = 0.85f),
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.9.sp
                        )
                    }
                }

                IconButton(
                    onClick = onExit,
                    modifier = Modifier.testTag("btn_exit_screen_saver")
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Exit Screen Saver",
                        tint = Color.White.copy(alpha = 0.88f),
                        modifier = Modifier.size(22.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            Text(
                text = timeText,
                color = Color.White,
                fontSize = 52.sp,
                fontWeight = FontWeight.ExtraLight,
                letterSpacing = 1.5.sp
            )
            Text(
                text = dateText,
                color = Color.White.copy(alpha = 0.72f),
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium
            )

            Spacer(modifier = Modifier.height(14.dp))

            // Track banner inside screen saver
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                Surface(
                    modifier = Modifier.size(44.dp),
                    shape = RoundedCornerShape(10.dp),
                    color = Color(0xFF141822)
                ) {
                    if (track != null && track.coverArt.isNotBlank()) {
                        AsyncImage(
                            model = track.coverArt,
                            contentDescription = track.title,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Default.MusicNote,
                                contentDescription = null,
                                tint = theme.accentColor,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f, fill = false)) {
                    Text(
                        text = track?.title ?: "No Music Playing",
                        color = Color.White,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = track?.artist?.takeIf { it.isNotBlank() && it != "<unknown>" } ?: "Unknown Artist",
                        color = Color.White.copy(alpha = 0.72f),
                        fontSize = 13.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Saved lyrics viewport from internal storage
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .testTag("screen_saver_lyrics_card"),
                shape = RoundedCornerShape(24.dp),
                color = Color.White.copy(alpha = 0.06f),
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.12f))
            ) {
                val ls = savedLyrics
                if (ls != null && ls.lines.isNotEmpty()) {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 20.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        itemsIndexed(ls.lines) { idx, line ->
                            val active = idx == activeLineIndex
                            Text(
                                text = line.text.ifBlank { "♪" },
                                color = when {
                                    active -> theme.accentColor
                                    ls.synced -> Color.White.copy(alpha = 0.54f)
                                    else -> Color.White.copy(alpha = 0.88f)
                                },
                                fontSize = if (active) 21.sp else 16.sp,
                                fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                textAlign = TextAlign.Center,
                                lineHeight = if (active) 27.sp else 22.sp,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable {
                                        if (ls.synced && line.timeMs >= 0L) onSeek(line.timeMs)
                                    }
                                    .padding(vertical = 3.dp, horizontal = 6.dp)
                            )
                        }
                    }
                } else {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(
                                imageVector = Icons.Default.MusicNote,
                                contentDescription = null,
                                tint = theme.accentColor.copy(alpha = 0.7f),
                                modifier = Modifier.size(40.dp)
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            Text(
                                text = if (track == null) "Play a song to view lyrics" else "Lyrics not found",
                                color = Color.White.copy(alpha = 0.85f),
                                fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Quick ambient transport controls
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onPrev) {
                    Icon(
                        imageVector = Icons.Default.SkipPrevious,
                        contentDescription = "Previous",
                        tint = Color.White,
                        modifier = Modifier.size(30.dp)
                    )
                }
                Box(
                    modifier = Modifier
                        .size(56.dp)
                        .clip(CircleShape)
                        .background(theme.accentColor)
                        .clickable(onClick = onTogglePlay),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                        contentDescription = if (isPlaying) "Pause" else "Play",
                        tint = Color.Black,
                        modifier = Modifier.size(30.dp)
                    )
                }
                IconButton(onClick = onNext) {
                    Icon(
                        imageVector = Icons.Default.SkipNext,
                        contentDescription = "Next",
                        tint = Color.White,
                        modifier = Modifier.size(30.dp)
                    )
                }
            }
        }
    }
}
