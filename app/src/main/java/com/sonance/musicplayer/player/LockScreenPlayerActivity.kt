package com.sonance.musicplayer.player

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.os.Bundle
import android.text.format.DateFormat
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.RepeatOne
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import coil.compose.AsyncImage
import com.sonance.musicplayer.R
import com.sonance.musicplayer.data.LyricsRepository
import com.sonance.musicplayer.data.LyricsState
import com.sonance.musicplayer.lyrics.LyricsQueryCleaner
import com.sonance.musicplayer.model.PlayerSettings
import com.sonance.musicplayer.model.RepeatMode
import com.sonance.musicplayer.ui.theme.SonanceTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

class LockScreenPlayerActivity : ComponentActivity() {

    private var unlockReceiver: BroadcastReceiver? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(false)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED)
        }

        val pm = PlaybackManager.peekInstance()
        if (pm == null || pm.currentTrack.value == null) {
            finish()
            return
        }

        unlockReceiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) {
                if (intent?.action == Intent.ACTION_USER_PRESENT) {
                    finish()
                }
            }
        }
        try {
            ContextCompat.registerReceiver(
                this,
                unlockReceiver,
                IntentFilter(Intent.ACTION_USER_PRESENT),
                ContextCompat.RECEIVER_NOT_EXPORTED
            )
        } catch (_: Throwable) {}

        setContent {
            SonanceTheme {
                LockScreenPlayerScreen(
                    playbackManager = pm,
                    onDismiss = { finish() }
                )
            }
        }
    }

    override fun onDestroy() {
        try {
            unlockReceiver?.let { unregisterReceiver(it) }
        } catch (_: Throwable) {}
        unlockReceiver = null
        super.onDestroy()
    }
}

@Composable
private fun LockScreenPlayerScreen(
    playbackManager: PlaybackManager,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current

    val currentTrack by playbackManager.currentTrack.collectAsState()
    val isPlaying by playbackManager.isPlaying.collectAsState()
    val currentPosMs by playbackManager.currentPositionMs.collectAsState()
    val durationMs by playbackManager.durationMs.collectAsState()
    val repeatMode by playbackManager.repeatMode.collectAsState()
    val isShuffle by playbackManager.isShuffle.collectAsState()
    val settings: PlayerSettings = remember(currentTrack?.id) { playbackManager.getPlayerSettings() }

    val track = currentTrack
    if (track == null) {
        LaunchedEffect(Unit) { onDismiss() }
        return
    }

    val lyricsRepo = remember(context) { LyricsRepository.getInstance(context) }
    var savedLyrics by remember(track.id) {
        mutableStateOf<LyricsState.Found?>(
            (lyricsRepo.peekCachedLyrics(track.id) as? LyricsState.Found)?.takeIf { it.lines.isNotEmpty() }
                ?: if (track.lyrics.isNotBlank()) {
                    val synced = LyricsQueryCleaner.parseLrc(track.lyrics)
                    if (synced.isNotEmpty()) LyricsState.Found(synced, true, "Saved LRC")
                    else LyricsQueryCleaner.parsePlainLines(track.lyrics).takeIf { it.isNotEmpty() }
                        ?.let { LyricsState.Found(it, false, "Saved") }
                } else null
        )
    }
    var showLyricsOnCard by remember(track.id) { mutableStateOf(true) }
    val lyricsListState = rememberLazyListState()

    LaunchedEffect(track.id) {
        val loadedSaved = lyricsRepo.loadSavedFromInternalStorage(track)
        if (loadedSaved != null && loadedSaved.lines.isNotEmpty()) {
            savedLyrics = loadedSaved
        }
        lyricsRepo.observeLyricsForTrack(track.id).collect { state ->
            if (state is LyricsState.Found && state.lines.isNotEmpty()) {
                savedLyrics = state
            }
        }
    }

    val activeLyricIndex = remember(currentPosMs, savedLyrics) {
        val ls = savedLyrics
        if (ls != null && ls.synced && ls.lines.isNotEmpty()) {
            var found = -1
            for (i in ls.lines.indices) {
                if (currentPosMs >= ls.lines[i].timeMs) found = i else break
            }
            found
        } else -1
    }

    LaunchedEffect(activeLyricIndex, showLyricsOnCard) {
        if (showLyricsOnCard && activeLyricIndex >= 0) {
            try {
                lyricsListState.animateScrollToItem((activeLyricIndex - 2).coerceAtLeast(0))
            } catch (_: Throwable) {}
        }
    }

    var clockTickMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (isActive) {
            clockTickMs = System.currentTimeMillis()
            delay(15_000L)
        }
    }

    val is24Hour = remember(settings.lockScreenTimeFormat) {
        when (settings.lockScreenTimeFormat) {
            "24-hour" -> true
            "12-hour" -> false
            else -> DateFormat.is24HourFormat(context)
        }
    }
    val timeText = remember(clockTickMs, is24Hour) {
        val pattern = if (is24Hour) "HH:mm" else "h:mm a"
        SimpleDateFormat(pattern, Locale.getDefault()).format(Date(clockTickMs))
    }
    val dateText = remember(clockTickMs) {
        SimpleDateFormat("EEE, MMM d", Locale.getDefault()).format(Date(clockTickMs))
    }

    val offsetX = remember { Animatable(0f) }
    val offsetY = remember { Animatable(0f) }
    val dismissThresholdPx = with(density) { 110.dp.toPx() }
    val dragAlpha = remember(offsetX.value, offsetY.value) {
        val progress = maxOf(abs(offsetX.value), abs(offsetY.value)) / (dismissThresholdPx * 2.2f)
        (1f - progress).coerceIn(0.25f, 1f)
    }

    val effectiveDuration = durationMs.coerceAtLeast(
        if (track.duration > 0L) track.duration * 1000L else 1000L
    )
    val accentGreen = Color(0xFF22C55E)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF07090D))
            .offset { IntOffset(offsetX.value.roundToInt(), offsetY.value.roundToInt()) }
            .alpha(dragAlpha)
            .pointerInput(Unit) {
                detectDragGestures(
                    onDragEnd = {
                        scope.launch {
                            if (abs(offsetX.value) >= dismissThresholdPx || offsetY.value <= -dismissThresholdPx) {
                                onDismiss()
                            } else {
                                launch { offsetX.animateTo(0f, tween(200)) }
                                launch { offsetY.animateTo(0f, tween(200)) }
                            }
                        }
                    },
                    onDragCancel = {
                        scope.launch {
                            launch { offsetX.animateTo(0f, tween(200)) }
                            launch { offsetY.animateTo(0f, tween(200)) }
                        }
                    }
                ) { change, dragAmount ->
                    change.consume()
                    scope.launch {
                        offsetX.snapTo(offsetX.value + dragAmount.x)
                        val nextY = (offsetY.value + dragAmount.y).coerceAtMost(0f)
                        offsetY.snapTo(nextY)
                    }
                }
            }
            .testTag("lock_screen_player_root")
    ) {
        // Full-bleed blurred album artwork screen saver background
        val bgModifier = Modifier
            .fillMaxSize()
            .let { if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) it.blur(26.dp) else it }

        if (track.coverArt.isNotBlank()) {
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

        // Rich atmospheric dark overlay for readable clock, lyrics & controls
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            Color.Black.copy(alpha = 0.56f),
                            Color.Black.copy(alpha = 0.38f),
                            Color.Black.copy(alpha = 0.78f),
                            Color.Black.copy(alpha = 0.92f)
                        )
                    )
                )
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .widthIn(max = 560.dp)
                .align(Alignment.Center)
                .padding(horizontal = 24.dp, vertical = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // Top Lockscreen Clock & Date
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.padding(top = 8.dp)
            ) {
                Text(
                    text = timeText,
                    color = Color.White,
                    fontSize = 48.sp,
                    fontWeight = FontWeight.Light,
                    letterSpacing = 1.sp
                )
                Text(
                    text = dateText,
                    color = Color.White.copy(alpha = 0.78f),
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium
                )
            }

            // Centerpiece: Automatically show saved lyrics from internal storage when available, or Album Artwork
            val currentSavedLyrics = savedLyrics
            if (currentSavedLyrics != null && showLyricsOnCard) {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth(0.92f)
                        .weight(1f)
                        .padding(vertical = 12.dp)
                        .testTag("lock_screen_lyrics_card"),
                    shape = RoundedCornerShape(24.dp),
                    color = Color(0xFF0B0F17).copy(alpha = 0.78f),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.16f)),
                    shadowElevation = 18.dp
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 16.dp, vertical = 12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Surface(
                                    modifier = Modifier.size(28.dp),
                                    shape = RoundedCornerShape(7.dp),
                                    color = Color(0xFF1B2434)
                                ) {
                                    if (track.coverArt.isNotBlank()) {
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
                                                tint = accentGreen,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
                                    }
                                }
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = if (currentSavedLyrics.synced) "SYNCED LYRICS" else "SAVED LYRICS",
                                    color = accentGreen,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 0.8.sp
                                )
                            }

                            Surface(
                                onClick = { showLyricsOnCard = false },
                                shape = RoundedCornerShape(14.dp),
                                color = Color.White.copy(alpha = 0.12f),
                                modifier = Modifier.testTag("lock_btn_show_cover")
                            ) {
                                Text(
                                    text = "Cover",
                                    color = Color.White.copy(alpha = 0.9f),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        LazyColumn(
                            state = lyricsListState,
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            itemsIndexed(currentSavedLyrics.lines) { idx, line ->
                                val isActive = idx == activeLyricIndex
                                Text(
                                    text = line.text.ifBlank { "♪" },
                                    color = when {
                                        isActive -> accentGreen
                                        currentSavedLyrics.synced -> Color.White.copy(alpha = 0.56f)
                                        else -> Color.White.copy(alpha = 0.88f)
                                    },
                                    fontSize = if (isActive) 19.sp else 15.sp,
                                    fontWeight = if (isActive) FontWeight.Bold else FontWeight.Medium,
                                    textAlign = TextAlign.Center,
                                    lineHeight = if (isActive) 25.sp else 21.sp,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            if (currentSavedLyrics.synced && line.timeMs >= 0L) {
                                                playbackManager.seekTo(line.timeMs)
                                            }
                                        }
                                        .padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }
                }
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(0.78f)
                        .aspectRatio(1f),
                    contentAlignment = Alignment.TopEnd
                ) {
                    Surface(
                        modifier = Modifier.fillMaxSize(),
                        shape = RoundedCornerShape(24.dp),
                        color = Color(0xFF141822),
                        shadowElevation = 18.dp
                    ) {
                        if (track.coverArt.isNotBlank()) {
                            AsyncImage(
                                model = track.coverArt,
                                contentDescription = track.title,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(
                                        Brush.linearGradient(
                                            listOf(Color(0xFF1B2434), Color(0xFF0E141E))
                                        )
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.MusicNote,
                                    contentDescription = track.title,
                                    tint = accentGreen,
                                    modifier = Modifier.size(84.dp)
                                )
                            }
                        }
                    }

                    if (currentSavedLyrics != null) {
                        Surface(
                            onClick = { showLyricsOnCard = true },
                            shape = RoundedCornerShape(14.dp),
                            color = Color.Black.copy(alpha = 0.72f),
                            border = BorderStroke(1.dp, accentGreen.copy(alpha = 0.65f)),
                            modifier = Modifier
                                .padding(12.dp)
                                .testTag("lock_btn_show_lyrics")
                        ) {
                            Text(
                                text = "Lyrics",
                                color = accentGreen,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                            )
                        }
                    }
                }
            }

            // Bottom Track Info, Progress, Playback Controls & Swipe-to-Unlock Pill
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = track.title,
                    color = Color.White,
                    fontSize = 21.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = if (track.artist.isBlank() || track.artist == "<unknown>") "Unknown Artist" else track.artist,
                    color = Color.White.copy(alpha = 0.76f),
                    fontSize = 14.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center
                )

                Spacer(modifier = Modifier.height(14.dp))

                Slider(
                    value = (currentPosMs.toFloat() / effectiveDuration.toFloat()).coerceIn(0f, 1f),
                    onValueChange = { frac ->
                        playbackManager.seekTo((frac * effectiveDuration).toLong())
                    },
                    colors = SliderDefaults.colors(
                        thumbColor = accentGreen,
                        activeTrackColor = accentGreen,
                        inactiveTrackColor = Color.White.copy(alpha = 0.28f)
                    ),
                    modifier = Modifier.fillMaxWidth()
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = formatLockTime(currentPosMs),
                        color = Color.White.copy(alpha = 0.72f),
                        fontSize = 11.sp
                    )
                    Text(
                        text = formatLockTime(effectiveDuration),
                        color = Color.White.copy(alpha = 0.72f),
                        fontSize = 11.sp
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = { playbackManager.toggleShuffle() },
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("lock_btn_shuffle")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Shuffle,
                            contentDescription = "Shuffle",
                            tint = if (isShuffle) accentGreen else Color.White.copy(alpha = 0.75f),
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    IconButton(
                        onClick = { playbackManager.skipToPrevious() },
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("lock_btn_prev")
                    ) {
                        Icon(
                            imageVector = Icons.Default.SkipPrevious,
                            contentDescription = "Previous",
                            tint = Color.White,
                            modifier = Modifier.size(32.dp)
                        )
                    }
                    Box(
                        modifier = Modifier
                            .size(62.dp)
                            .clip(CircleShape)
                            .background(accentGreen)
                            .clickable { playbackManager.togglePlayPause() }
                            .testTag("lock_btn_play_pause"),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                            contentDescription = if (isPlaying) "Pause" else "Play",
                            tint = Color.Black,
                            modifier = Modifier.size(34.dp)
                        )
                    }
                    IconButton(
                        onClick = { playbackManager.skipToNext() },
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("lock_btn_next")
                    ) {
                        Icon(
                            imageVector = Icons.Default.SkipNext,
                            contentDescription = "Next",
                            tint = Color.White,
                            modifier = Modifier.size(32.dp)
                        )
                    }
                    IconButton(
                        onClick = { playbackManager.cycleRepeatMode() },
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("lock_btn_repeat")
                    ) {
                        Icon(
                            imageVector = if (repeatMode == RepeatMode.ONE) Icons.Default.RepeatOne else Icons.Default.Repeat,
                            contentDescription = "Repeat",
                            tint = if (repeatMode != RepeatMode.OFF) accentGreen else Color.White.copy(alpha = 0.75f),
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(18.dp))

                // Swipe-to-unlock hint pill (also clickable to dismiss)
                Surface(
                    onClick = onDismiss,
                    shape = CircleShape,
                    color = Color.White.copy(alpha = 0.14f),
                    modifier = Modifier
                        .border(1.dp, Color.White.copy(alpha = 0.24f), CircleShape)
                        .testTag("lock_btn_swipe_unlock")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.LockOpen,
                            contentDescription = "Swipe to unlock",
                            tint = Color.White.copy(alpha = 0.9f),
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Swipe away to unlock",
                            color = Color.White.copy(alpha = 0.9f),
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                            contentDescription = null,
                            tint = Color.White.copy(alpha = 0.75f),
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }
}

private fun formatLockTime(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val m = totalSec / 60L
    val s = totalSec % 60L
    return String.format(Locale.US, "%d:%02d", m, s)
}
