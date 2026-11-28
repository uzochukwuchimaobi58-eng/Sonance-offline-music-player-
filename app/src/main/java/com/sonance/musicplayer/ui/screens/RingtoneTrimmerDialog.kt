package com.sonance.musicplayer.ui.screens

import android.media.MediaPlayer
import android.net.Uri
import android.view.HapticFeedbackConstants
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Alarm
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.PhoneInTalk
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.TrendingDown
import androidx.compose.material.icons.filled.TrendingUp
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.sonance.musicplayer.data.MusicRepository
import com.sonance.musicplayer.model.ThemeConfig
import com.sonance.musicplayer.model.Track
import com.sonance.musicplayer.player.PlaybackManager
import com.sonance.musicplayer.ui.components.AdMobBanner
import com.sonance.musicplayer.util.AudioExportHelper
import com.sonance.musicplayer.util.AudioWaveformCache
import com.sonance.musicplayer.util.RingtoneHelper
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File
import java.util.Locale
import java.util.UUID
import kotlin.math.abs
import kotlin.math.roundToInt

private enum class TrimDurationChip(val label: String, val seconds: Int?) {
    SEC_15("15s", 15),
    SEC_30("30s", 30),
    SEC_40("40s", 40),
    CUSTOM("Custom", null)
}

private const val MIN_TRIM_DURATION_SEC = 1.0f
private const val FADE_WINDOW_SEC = 1.5f

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RingtoneTrimmerDialog(
    isOpen: Boolean,
    onClose: () -> Unit,
    track: Track?,
    theme: ThemeConfig,
    playbackManager: PlaybackManager? = null,
    repository: MusicRepository? = null,
    isPro: Boolean = false,
    admobEnabled: Boolean = true,
    onOpenProUpgrade: () -> Unit = {}
) {
    if (!isOpen || track == null) return

    val context = LocalContext.current
    val view = LocalView.current
    val coroutineScope = rememberCoroutineScope()

    val totalDurationSec = remember(track) {
        track.duration.toFloat().coerceAtLeast(10f)
    }

    var startTimeSec by remember(track) { mutableFloatStateOf(0f) }
    var endTimeSec by remember(track) {
        mutableFloatStateOf(totalDurationSec.coerceAtMost(30f))
    }
    var selectedChip by remember(track) {
        mutableStateOf(
            when {
                totalDurationSec >= 30f -> TrimDurationChip.SEC_30
                else -> TrimDurationChip.CUSTOM
            }
        )
    }
    var fadeInEnabled by remember(track) { mutableStateOf(false) }
    var fadeOutEnabled by remember(track) { mutableStateOf(false) }

    var isPreviewing by remember { mutableStateOf(false) }
    var previewPlayheadSec by remember(track) { mutableFloatStateOf(0f) }
    var isSavingFile by remember { mutableStateOf(false) }
    var isSettingRingtone by remember { mutableStateOf(false) }
    var isApplyingPostAction by remember { mutableStateOf(false) }
    var savedAudioFile by remember { mutableStateOf<File?>(null) }

    // Background waveform generation + LRU caching
    var waveformBars by remember(track) {
        mutableStateOf(AudioWaveformCache.getCached(track))
    }
    LaunchedEffect(track) {
        if (waveformBars == null) {
            waveformBars = AudioWaveformCache.getOrGenerateWaveform(context, track)
        }
    }

    val previewPlayer = remember(track) { MediaPlayer() }
    var isDisposed by remember(track) { mutableStateOf(false) }

    fun stopPreview() {
        try {
            if (previewPlayer.isPlaying) {
                previewPlayer.pause()
            }
        } catch (_: Throwable) {}
        isPreviewing = false
        previewPlayheadSec = startTimeSec
    }

    DisposableEffect(track) {
        isDisposed = false
        onDispose {
            isDisposed = true
            try {
                if (previewPlayer.isPlaying) {
                    previewPlayer.stop()
                }
            } catch (_: Throwable) {}
            try {
                previewPlayer.release()
            } catch (_: Throwable) {}
        }
    }

    // 30 fps playhead tracking & live fade-in / fade-out volume preview
    LaunchedEffect(isPreviewing, startTimeSec, endTimeSec, fadeInEnabled, fadeOutEnabled) {
        if (isPreviewing) {
            while (isPreviewing && !isDisposed) {
                try {
                    if (previewPlayer.isPlaying) {
                        val currentSec = previewPlayer.currentPosition / 1000f
                        if (currentSec >= endTimeSec || currentSec < startTimeSec - 0.35f) {
                            previewPlayer.seekTo((startTimeSec * 1000f).roundToInt())
                            previewPlayheadSec = startTimeSec
                        } else {
                            previewPlayheadSec = currentSec.coerceIn(startTimeSec, endTimeSec)
                        }

                        // Apply soft fade in / fade out envelope during preview
                        val clipLen = (endTimeSec - startTimeSec).coerceAtLeast(0.5f)
                        val effectiveFade = minOf(FADE_WINDOW_SEC, clipLen * 0.4f)
                        val elapsed = (previewPlayheadSec - startTimeSec).coerceAtLeast(0f)
                        val remaining = (endTimeSec - previewPlayheadSec).coerceAtLeast(0f)
                        val inGain = if (fadeInEnabled && elapsed < effectiveFade) {
                            (elapsed / effectiveFade).coerceIn(0.05f, 1f)
                        } else 1f
                        val outGain = if (fadeOutEnabled && remaining < effectiveFade) {
                            (remaining / effectiveFade).coerceIn(0.05f, 1f)
                        } else 1f
                        val gain = minOf(inGain, outGain)
                        previewPlayer.setVolume(gain, gain)
                    }
                } catch (_: Throwable) {}
                delay(33L)
            }
        } else {
            previewPlayheadSec = startTimeSec
        }
    }

    fun roundTenths(v: Float): Float = (v * 10f).roundToInt() / 10f

    fun adjustStartBy(delta: Float) {
        val next = roundTenths(startTimeSec + delta)
            .coerceIn(0f, (endTimeSec - MIN_TRIM_DURATION_SEC).coerceAtLeast(0f))
        if (next != startTimeSec) {
            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
            startTimeSec = next
            selectedChip = TrimDurationChip.CUSTOM
            if (isPreviewing) {
                try {
                    previewPlayer.seekTo((next * 1000f).roundToInt())
                } catch (_: Throwable) {}
            }
        }
    }

    fun adjustEndBy(delta: Float) {
        val next = roundTenths(endTimeSec + delta)
            .coerceIn((startTimeSec + MIN_TRIM_DURATION_SEC).coerceAtMost(totalDurationSec), totalDurationSec)
        if (next != endTimeSec) {
            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
            endTimeSec = next
            selectedChip = TrimDurationChip.CUSTOM
        }
    }

    fun applyDurationChip(chip: TrimDurationChip) {
        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
        selectedChip = chip
        val targetSec = chip.seconds?.toFloat() ?: return
        val cappedLen = targetSec.coerceAtMost(totalDurationSec)
        var newStart = startTimeSec
        var newEnd = roundTenths(newStart + cappedLen)
        if (newEnd > totalDurationSec) {
            newEnd = totalDurationSec
            newStart = roundTenths((totalDurationSec - cappedLen).coerceAtLeast(0f))
        }
        startTimeSec = newStart
        endTimeSec = newEnd
        if (isPreviewing) {
            try {
                previewPlayer.seekTo((newStart * 1000f).roundToInt())
            } catch (_: Throwable) {}
        }
    }

    fun startOrTogglePreview() {
        if (isPreviewing) {
            stopPreview()
            return
        }
        try {
            playbackManager?.pause()
            previewPlayer.reset()
            val uri: Uri? = when {
                track.contentUri.isNotBlank() -> Uri.parse(track.contentUri)
                track.url.isNotBlank() -> Uri.parse(track.url)
                else -> null
            }

            if (uri != null) {
                previewPlayer.setOnPreparedListener { mp ->
                    if (isDisposed) return@setOnPreparedListener
                    try {
                        mp.seekTo((startTimeSec * 1000f).roundToInt())
                        mp.start()
                        previewPlayheadSec = startTimeSec
                        isPreviewing = true
                    } catch (_: Throwable) {
                        playbackManager?.playTrack(track, startPositionMs = (startTimeSec * 1000L).toLong())
                        isPreviewing = true
                    }
                }
                previewPlayer.setOnErrorListener { _, _, _ ->
                    if (!isDisposed) {
                        playbackManager?.playTrack(track, startPositionMs = (startTimeSec * 1000L).toLong())
                        isPreviewing = true
                    }
                    true
                }
                previewPlayer.setDataSource(context, uri)
                previewPlayer.prepareAsync()
            } else {
                playbackManager?.playTrack(track, startPositionMs = (startTimeSec * 1000L).toLong())
                isPreviewing = true
            }
        } catch (_: Throwable) {
            playbackManager?.playTrack(track, startPositionMs = (startTimeSec * 1000L).toLong())
            isPreviewing = true
        }
    }

    // Visual tokens: Dark theme + brand green accent
    val greenAccent = Color(0xFF22C55E)
    val greenHighlight = Color(0xFF4ADE80)
    val sheetGradient = remember {
        Brush.verticalGradient(
            colors = listOf(
                Color(0xFF181D29),
                Color(0xFF11151F),
                Color(0xFF0B0E15)
            )
        )
    }
    val cardColor = Color(0xFF1D2432)

    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = {
            stopPreview()
            onClose()
        },
        sheetState = sheetState,
        containerColor = Color(0xFF151A26),
        dragHandle = null,
        modifier = Modifier.testTag("ringtone_trimmer_dialog")
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(sheetGradient)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 10.dp)
                ) {
                // Drag handle
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterHorizontally)
                        .width(40.dp)
                        .height(4.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(Color.White.copy(alpha = 0.24f))
                )

                Spacer(modifier = Modifier.height(8.dp))

                // Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(greenAccent.copy(alpha = 0.16f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.ContentCut,
                                contentDescription = null,
                                tint = greenHighlight,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = "Music Trim & Ringtone",
                            color = Color.White,
                            fontSize = 17.5.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                    }

                    IconButton(
                        onClick = {
                            stopPreview()
                            onClose()
                        },
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("btn_close_trimmer")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Close",
                            tint = Color.White.copy(alpha = 0.72f),
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                // Track Info Card with Album Art, Song Title, and Artist
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    color = cardColor,
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.08f))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(50.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(Color(0xFF0E131D))
                                .border(1.dp, greenAccent.copy(alpha = 0.30f), RoundedCornerShape(12.dp)),
                            contentAlignment = Alignment.Center
                        ) {
                            if (track.coverArt.isNotBlank()) {
                                AsyncImage(
                                    model = Uri.parse(track.coverArt),
                                    contentDescription = "Album Art",
                                    modifier = Modifier.fillMaxSize(),
                                    contentScale = ContentScale.Crop
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Default.MusicNote,
                                    contentDescription = null,
                                    tint = greenHighlight,
                                    modifier = Modifier.size(24.dp)
                                )
                            }
                        }

                        Spacer(modifier = Modifier.width(12.dp))

                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = track.title,
                                color = Color.White,
                                fontSize = 14.5.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = track.artist.ifBlank { "Unknown Artist" },
                                color = Color(0xFF94A3B8),
                                fontSize = 12.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = Color(0xFF0E131D),
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.08f))
                        ) {
                            Text(
                                text = formatWholeDuration(totalDurationSec),
                                color = Color(0xFFCBD5E1),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                // Start, Length, and End Readouts with -0.1s / +0.1s Fine-Tune Buttons
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    color = cardColor,
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.08f))
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.Top,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            // START column
                            Column(
                                modifier = Modifier.weight(1.15f),
                                horizontalAlignment = Alignment.Start
                            ) {
                                Text(
                                    text = "START",
                                    color = Color(0xFF94A3B8),
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 0.6.sp
                                )
                                Text(
                                    text = formatTrimTime(startTimeSec),
                                    color = Color.White,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.ExtraBold
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    FineTuneStepButton(
                                        label = "-0.1s",
                                        onClick = { adjustStartBy(-0.1f) },
                                        accentColor = greenAccent,
                                        modifier = Modifier.testTag("btn_start_minus")
                                    )
                                    FineTuneStepButton(
                                        label = "+0.1s",
                                        onClick = { adjustStartBy(0.1f) },
                                        accentColor = greenAccent,
                                        modifier = Modifier.testTag("btn_start_plus")
                                    )
                                }
                            }

                            // LENGTH column
                            val clipLen = (endTimeSec - startTimeSec).coerceAtLeast(0f)
                            Column(
                                modifier = Modifier.weight(0.8f),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(
                                    text = "LENGTH",
                                    color = Color(0xFF94A3B8),
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 0.6.sp
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = greenAccent.copy(alpha = 0.16f),
                                    border = BorderStroke(1.dp, greenAccent.copy(alpha = 0.45f))
                                ) {
                                    Text(
                                        text = "${String.format(Locale.US, "%.1f", clipLen)}s",
                                        color = greenHighlight,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                    )
                                }
                            }

                            // END column
                            Column(
                                modifier = Modifier.weight(1.15f),
                                horizontalAlignment = Alignment.End
                            ) {
                                Text(
                                    text = "END",
                                    color = Color(0xFF94A3B8),
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 0.6.sp
                                )
                                Text(
                                    text = formatTrimTime(endTimeSec),
                                    color = Color.White,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.ExtraBold
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    FineTuneStepButton(
                                        label = "-0.1s",
                                        onClick = { adjustEndBy(-0.1f) },
                                        accentColor = greenAccent,
                                        modifier = Modifier.testTag("btn_end_minus")
                                    )
                                    FineTuneStepButton(
                                        label = "+0.1s",
                                        onClick = { adjustEndBy(0.1f) },
                                        accentColor = greenAccent,
                                        modifier = Modifier.testTag("btn_end_plus")
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(14.dp))

                        // Audio Waveform with Single Range Selector & Moving Playhead
                        WaveformRangeSelector(
                            bars = waveformBars,
                            totalDurationSec = totalDurationSec,
                            startTimeSec = startTimeSec,
                            endTimeSec = endTimeSec,
                            playheadSec = previewPlayheadSec,
                            isPreviewing = isPreviewing,
                            fadeInEnabled = fadeInEnabled,
                            fadeOutEnabled = fadeOutEnabled,
                            greenAccent = greenAccent,
                            greenHighlight = greenHighlight,
                            onRangeChanged = { newStart, newEnd ->
                                startTimeSec = roundTenths(newStart)
                                endTimeSec = roundTenths(newEnd)
                                selectedChip = TrimDurationChip.CUSTOM
                            },
                            onStartDragSeek = { newStart ->
                                if (isPreviewing) {
                                    try {
                                        previewPlayer.seekTo((newStart * 1000f).roundToInt())
                                    } catch (_: Throwable) {}
                                }
                            },
                            modifier = Modifier.testTag("waveform_range_selector")
                        )
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                // Duration Preset Chips: 15s, 30s, 40s, Custom
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    TrimDurationChip.entries.forEach { chip ->
                        val isSelected = selectedChip == chip
                        Surface(
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 42.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { applyDurationChip(chip) }
                                .testTag("chip_trim_${chip.label.lowercase()}"),
                            shape = RoundedCornerShape(12.dp),
                            color = if (isSelected) greenAccent.copy(alpha = 0.20f) else cardColor,
                            border = BorderStroke(
                                width = if (isSelected) 1.4.dp else 1.dp,
                                color = if (isSelected) greenAccent else Color.White.copy(alpha = 0.11f)
                            )
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier.padding(vertical = 9.dp, horizontal = 4.dp)
                            ) {
                                Text(
                                    text = chip.label,
                                    color = if (isSelected) greenHighlight else Color(0xFFE2E8F0),
                                    fontSize = 12.sp,
                                    fontWeight = if (isSelected) FontWeight.ExtraBold else FontWeight.SemiBold,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                // Fade In / Fade Out Toggles
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    FadeTogglePill(
                        label = "Fade In",
                        icon = Icons.Default.TrendingUp,
                        checked = fadeInEnabled,
                        onToggle = {
                            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                            fadeInEnabled = !fadeInEnabled
                        },
                        accentColor = greenAccent,
                        highlightColor = greenHighlight,
                        cardColor = cardColor,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("toggle_fade_in")
                    )
                    FadeTogglePill(
                        label = "Fade Out",
                        icon = Icons.Default.TrendingDown,
                        checked = fadeOutEnabled,
                        onToggle = {
                            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                            fadeOutEnabled = !fadeOutEnabled
                        },
                        accentColor = greenAccent,
                        highlightColor = greenHighlight,
                        cardColor = cardColor,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("toggle_fade_out")
                    )
                }

                Spacer(modifier = Modifier.height(16.dp))

                // 1. Main Solid Green Button: Set as Ringtone
                Button(
                    onClick = {
                        if (isSettingRingtone) return@Button
                        stopPreview()
                        isSettingRingtone = true
                        coroutineScope.launch {
                            val durationSec = (endTimeSec - startTimeSec).toInt().coerceAtLeast(1)
                            val exported = AudioExportHelper.exportTrimmedAudio(
                                context = context,
                                track = track,
                                startSec = startTimeSec,
                                endSec = endTimeSec,
                                saveAsRingtone = true,
                                fadeIn = fadeInEnabled,
                                fadeOut = fadeOutEnabled
                            )
                            isSettingRingtone = false
                            if (exported != null) {
                                val success = RingtoneHelper.setFileAsRingtone(
                                    context = context,
                                    audioFile = exported,
                                    title = "${track.title} (Trimmed ${durationSec}s)"
                                )
                                if (success) onClose()
                            } else {
                                val success = RingtoneHelper.setAsRingtoneImmediatelySuspend(context, track)
                                if (success) onClose()
                            }
                        }
                    },
                    enabled = !isSettingRingtone && !isSavingFile,
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = greenAccent,
                        contentColor = Color(0xFF052E16)
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("btn_set_as_ringtone")
                ) {
                    Text(
                        text = if (isSettingRingtone) "Setting Ringtone..." else "Set as Ringtone",
                        color = Color(0xFF052E16),
                        fontSize = 15.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))

                // 2. Outlined Button with Play Icon: Preview
                OutlinedButton(
                    onClick = { startOrTogglePreview() },
                    shape = CircleShape,
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = if (isPreviewing) greenAccent.copy(alpha = 0.14f) else Color.Transparent
                    ),
                    border = BorderStroke(
                        width = 1.2.dp,
                        color = if (isPreviewing) greenAccent else Color.White.copy(alpha = 0.24f)
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("btn_preview_trim")
                ) {
                    Icon(
                        imageVector = if (isPreviewing) Icons.Default.Stop else Icons.Default.PlayArrow,
                        contentDescription = null,
                        tint = if (isPreviewing) greenHighlight else Color.White,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (isPreviewing) "Stop Preview" else "Preview",
                        color = if (isPreviewing) greenHighlight else Color.White,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                Spacer(modifier = Modifier.height(4.dp))

                // 3. Text Button: Save as audio file
                TextButton(
                    onClick = {
                        if (isSavingFile || isSettingRingtone) return@TextButton
                        stopPreview()
                        isSavingFile = true
                        coroutineScope.launch {
                            val exported = AudioExportHelper.exportTrimmedAudio(
                                context = context,
                                track = track,
                                startSec = startTimeSec,
                                endSec = endTimeSec,
                                saveAsRingtone = false,
                                fadeIn = fadeInEnabled,
                                fadeOut = fadeOutEnabled
                            )
                            isSavingFile = false
                            if (exported != null) {
                                savedAudioFile = exported
                            } else {
                                Toast.makeText(
                                    context,
                                    "Could not save trimmed audio file",
                                    Toast.LENGTH_SHORT
                                ).show()
                            }
                        }
                    },
                    enabled = !isSavingFile && !isSettingRingtone,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("btn_save_audio_file")
                ) {
                    Text(
                        text = if (isSavingFile) "Saving audio file..." else "Save as audio file",
                        color = greenHighlight,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
                }

                AdMobBanner(
                    isPro = isPro,
                    admobEnabled = admobEnabled,
                    onOpenProUpgrade = onOpenProUpgrade,
                    theme = theme
                )
            }
        }
    }

    // Post-Save Destination Chooser: Ringtone, Notification, Alarm, or Save to music
    savedAudioFile?.let { file ->
        val durationSec = (endTimeSec - startTimeSec).toInt().coerceAtLeast(1)
        val clipTitle = "${track.title} (${durationSec}s)"

        SavedAudioDestinationDialog(
            clipTitle = clipTitle,
            fileName = file.name,
            isProcessing = isApplyingPostAction,
            greenAccent = greenAccent,
            greenHighlight = greenHighlight,
            onDismiss = {
                if (!isApplyingPostAction) savedAudioFile = null
            },
            onSelectRingtone = {
                if (isApplyingPostAction) return@SavedAudioDestinationDialog
                isApplyingPostAction = true
                coroutineScope.launch {
                    val ok = RingtoneHelper.setFileAsSystemTone(
                        context = context,
                        audioFile = file,
                        title = clipTitle,
                        toneType = RingtoneHelper.AudioToneType.RINGTONE
                    )
                    isApplyingPostAction = false
                    savedAudioFile = null
                    if (ok) onClose()
                }
            },
            onSelectNotification = {
                if (isApplyingPostAction) return@SavedAudioDestinationDialog
                isApplyingPostAction = true
                coroutineScope.launch {
                    val ok = RingtoneHelper.setFileAsSystemTone(
                        context = context,
                        audioFile = file,
                        title = clipTitle,
                        toneType = RingtoneHelper.AudioToneType.NOTIFICATION
                    )
                    isApplyingPostAction = false
                    savedAudioFile = null
                    if (ok) onClose()
                }
            },
            onSelectAlarm = {
                if (isApplyingPostAction) return@SavedAudioDestinationDialog
                isApplyingPostAction = true
                coroutineScope.launch {
                    val ok = RingtoneHelper.setFileAsSystemTone(
                        context = context,
                        audioFile = file,
                        title = clipTitle,
                        toneType = RingtoneHelper.AudioToneType.ALARM
                    )
                    isApplyingPostAction = false
                    savedAudioFile = null
                    if (ok) onClose()
                }
            },
            onSelectSaveToMusic = {
                if (isApplyingPostAction) return@SavedAudioDestinationDialog
                isApplyingPostAction = true
                coroutineScope.launch {
                    RingtoneHelper.saveFileToMusicCollection(
                        context = context,
                        audioFile = file,
                        title = clipTitle,
                        artist = track.artist,
                        album = track.album
                    )
                    val trimmedTrack = track.copy(
                        id = "trim-${UUID.randomUUID()}",
                        title = clipTitle,
                        duration = durationSec.toLong(),
                        url = Uri.fromFile(file).toString(),
                        folder = file.parent ?: "Music",
                        dateAdded = System.currentTimeMillis()
                    )
                    repository?.addTrack(trimmedTrack)
                    isApplyingPostAction = false
                    savedAudioFile = null
                    onClose()
                }
            }
        )
    }
}

@Composable
private fun FineTuneStepButton(
    label: String,
    onClick: () -> Unit,
    accentColor: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .heightIn(min = 32.dp)
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(8.dp),
        color = Color(0xFF111622),
        border = BorderStroke(1.dp, accentColor.copy(alpha = 0.35f))
    ) {
        Text(
            text = label,
            color = Color(0xFFE2E8F0),
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
        )
    }
}

@Composable
private fun FadeTogglePill(
    label: String,
    icon: ImageVector,
    checked: Boolean,
    onToggle: () -> Unit,
    accentColor: Color,
    highlightColor: Color,
    cardColor: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onToggle),
        shape = RoundedCornerShape(12.dp),
        color = if (checked) accentColor.copy(alpha = 0.16f) else cardColor,
        border = BorderStroke(
            width = if (checked) 1.2.dp else 1.dp,
            color = if (checked) accentColor.copy(alpha = 0.70f) else Color.White.copy(alpha = 0.10f)
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = if (checked) highlightColor else Color(0xFF94A3B8),
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = label,
                    color = if (checked) Color.White else Color(0xFFCBD5E1),
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }

            Text(
                text = if (checked) "ON" else "OFF",
                color = if (checked) highlightColor else Color(0xFF64748B),
                fontSize = 11.sp,
                fontWeight = FontWeight.ExtraBold
            )
        }
    }
}

/**
 * Single Waveform Range Selector with Two Draggable Handles & Moving Playhead
 */
@Composable
private fun WaveformRangeSelector(
    bars: FloatArray?,
    totalDurationSec: Float,
    startTimeSec: Float,
    endTimeSec: Float,
    playheadSec: Float,
    isPreviewing: Boolean,
    fadeInEnabled: Boolean,
    fadeOutEnabled: Boolean,
    greenAccent: Color,
    greenHighlight: Color,
    onRangeChanged: (Float, Float) -> Unit,
    onStartDragSeek: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val view = LocalView.current
    val currentStart by rememberUpdatedState(startTimeSec)
    val currentEnd by rememberUpdatedState(endTimeSec)
    val currentTotal by rememberUpdatedState(totalDurationSec)
    val currentOnRangeChanged by rememberUpdatedState(onRangeChanged)
    val currentOnStartDragSeek by rememberUpdatedState(onStartDragSeek)

    val placeholderBars = remember {
        FloatArray(60) { i -> 0.25f + ((i * 17) % 10) * 0.04f }
    }
    val displayBars = bars ?: placeholderBars

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(92.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(Color(0xFF0C1018))
            .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(14.dp))
            .pointerInput(totalDurationSec) {
                awaitEachGesture {
                    val down = awaitFirstDown(pass = PointerEventPass.Main, requireUnconsumed = true)
                    down.consume()

                    val padPx = 14.dp.toPx()
                    val usableWidth = (size.width - padPx * 2).coerceAtLeast(1f)
                    val startX = padPx + (currentStart / currentTotal) * usableWidth
                    val endX = padPx + (currentEnd / currentTotal) * usableWidth

                    // Choose the closer handle; break exact ties by drag direction/side
                    val dragStartHandle = when {
                        abs(down.position.x - startX) < abs(down.position.x - endX) -> true
                        abs(down.position.x - startX) > abs(down.position.x - endX) -> false
                        else -> down.position.x <= startX
                    }

                    var lastHapticSec = if (dragStartHandle) currentStart.roundToInt() else currentEnd.roundToInt()

                    fun updateFromPointerX(x: Float) {
                        val frac = ((x - padPx) / usableWidth).coerceIn(0f, 1f)
                        val tappedSec = frac * currentTotal
                        val minGap = MIN_TRIM_DURATION_SEC.coerceAtMost(currentTotal)

                        if (dragStartHandle) {
                            val clampedStart = tappedSec.coerceIn(0f, (currentEnd - minGap).coerceAtLeast(0f))
                            currentOnRangeChanged(clampedStart, currentEnd)
                            currentOnStartDragSeek(clampedStart)
                            val bucket = (clampedStart * 2f).roundToInt()
                            if (bucket != lastHapticSec) {
                                lastHapticSec = bucket
                                view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                            }
                        } else {
                            val clampedEnd = tappedSec.coerceIn((currentStart + minGap).coerceAtMost(currentTotal), currentTotal)
                            currentOnRangeChanged(currentStart, clampedEnd)
                            val bucket = (clampedEnd * 2f).roundToInt()
                            if (bucket != lastHapticSec) {
                                lastHapticSec = bucket
                                view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                            }
                        }
                    }

                    updateFromPointerX(down.position.x)

                    while (true) {
                        val event = awaitPointerEvent(pass = PointerEventPass.Main)
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        if (!change.pressed) break
                        change.consume()
                        updateFromPointerX(change.position.x)
                    }
                }
            }
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .padding(vertical = 8.dp)
        ) {
            val padPx = 14.dp.toPx()
            val usableWidth = (size.width - padPx * 2).coerceAtLeast(1f)
            val h = size.height
            val centerY = h / 2f

            val startFrac = (startTimeSec / totalDurationSec).coerceIn(0f, 1f)
            val endFrac = (endTimeSec / totalDurationSec).coerceIn(startFrac, 1f)
            val startX = padPx + usableWidth * startFrac
            val endX = padPx + usableWidth * endFrac

            // 1. Selected range translucent green backdrop
            drawRect(
                color = greenAccent.copy(alpha = 0.14f),
                topLeft = Offset(startX, 0f),
                size = Size((endX - startX).coerceAtLeast(1f), h)
            )

            // 2. Waveform bars
            val count = displayBars.size
            val step = usableWidth / count
            val barWidth = (step * 0.54f).coerceAtLeast(2.dp.toPx())
            val corner = CornerRadius(barWidth / 2f)
            val clipSpan = (endTimeSec - startTimeSec).coerceAtLeast(0.5f)
            val fadeRatio = (FADE_WINDOW_SEC / clipSpan).coerceIn(0f, 0.35f)

            for (i in 0 until count) {
                val barCenterFrac = (i + 0.5f) / count
                val inSelection = barCenterFrac in startFrac..endFrac
                var amp = displayBars[i]

                // Visual fade-in / fade-out taper inside selection edges
                if (inSelection && clipSpan > 0.5f) {
                    val localFrac = ((barCenterFrac - startFrac) / (endFrac - startFrac).coerceAtLeast(0.001f))
                        .coerceIn(0f, 1f)
                    if (fadeInEnabled && fadeRatio > 0f && localFrac < fadeRatio) {
                        amp *= (0.25f + 0.75f * (localFrac / fadeRatio))
                    }
                    if (fadeOutEnabled && fadeRatio > 0f && localFrac > 1f - fadeRatio) {
                        amp *= (0.25f + 0.75f * ((1f - localFrac) / fadeRatio))
                    }
                }

                val barH = (h * 0.76f * amp).coerceAtLeast(4.dp.toPx())
                val x = padPx + i * step + (step - barWidth) / 2f
                drawRoundRect(
                    color = if (inSelection) greenHighlight else Color(0xFF475569).copy(alpha = 0.45f),
                    topLeft = Offset(x, centerY - barH / 2f),
                    size = Size(barWidth, barH),
                    cornerRadius = corner
                )
            }

            // 3. Top and Bottom range bracket rails
            val railStroke = 2.dp.toPx()
            drawLine(
                color = greenAccent,
                start = Offset(startX, 0f),
                end = Offset(endX, 0f),
                strokeWidth = railStroke
            )
            drawLine(
                color = greenAccent,
                start = Offset(startX, h),
                end = Offset(endX, h),
                strokeWidth = railStroke
            )

            // 4. Moving Playhead during Preview
            if (isPreviewing) {
                val playFrac = (playheadSec / totalDurationSec).coerceIn(startFrac, endFrac)
                val playX = padPx + usableWidth * playFrac
                drawLine(
                    color = greenAccent.copy(alpha = 0.45f),
                    start = Offset(playX, 0f),
                    end = Offset(playX, h),
                    strokeWidth = 5.dp.toPx()
                )
                drawLine(
                    color = Color.White,
                    start = Offset(playX, 0f),
                    end = Offset(playX, h),
                    strokeWidth = 2.dp.toPx()
                )
                drawCircle(
                    color = Color.White,
                    radius = 4.dp.toPx(),
                    center = Offset(playX, 4.dp.toPx())
                )
            }

            // 5. Left & Right Draggable Handles
            val handleLineWidth = 3.dp.toPx()
            val thumbRadius = 7.dp.toPx()

            // Start Handle
            drawLine(
                color = greenHighlight,
                start = Offset(startX, 0f),
                end = Offset(startX, h),
                strokeWidth = handleLineWidth
            )
            drawCircle(
                color = greenAccent,
                radius = thumbRadius,
                center = Offset(startX, centerY)
            )
            drawCircle(
                color = Color(0xFF052E16),
                radius = 2.5.dp.toPx(),
                center = Offset(startX, centerY)
            )

            // End Handle
            drawLine(
                color = greenHighlight,
                start = Offset(endX, 0f),
                end = Offset(endX, h),
                strokeWidth = handleLineWidth
            )
            drawCircle(
                color = greenAccent,
                radius = thumbRadius,
                center = Offset(endX, centerY)
            )
            drawCircle(
                color = Color(0xFF052E16),
                radius = 2.5.dp.toPx(),
                center = Offset(endX, centerY)
            )
        }
    }
}

@Composable
private fun SavedAudioDestinationDialog(
    clipTitle: String,
    fileName: String,
    isProcessing: Boolean,
    greenAccent: Color,
    greenHighlight: Color,
    onDismiss: () -> Unit,
    onSelectRingtone: () -> Unit,
    onSelectNotification: () -> Unit,
    onSelectAlarm: () -> Unit,
    onSelectSaveToMusic: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFF171C28),
        shape = RoundedCornerShape(22.dp),
        title = {
            Column {
                Text(
                    text = "Audio Saved",
                    color = Color.White,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.ExtraBold
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "Use \"$clipTitle\" as:",
                    color = Color(0xFF94A3B8),
                    fontSize = 12.5.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Saved to Downloads/$fileName",
                    color = greenHighlight,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                DestinationActionRow(
                    icon = Icons.Default.PhoneInTalk,
                    label = "Ringtone",
                    subtitle = "Set as default phone ringtone",
                    enabled = !isProcessing,
                    accentColor = greenAccent,
                    onClick = onSelectRingtone,
                    modifier = Modifier.testTag("btn_save_as_ringtone")
                )
                DestinationActionRow(
                    icon = Icons.Default.Notifications,
                    label = "Notification",
                    subtitle = "Set as default notification sound",
                    enabled = !isProcessing,
                    accentColor = greenAccent,
                    onClick = onSelectNotification,
                    modifier = Modifier.testTag("btn_save_as_notification")
                )
                DestinationActionRow(
                    icon = Icons.Default.Alarm,
                    label = "Alarm",
                    subtitle = "Set as default alarm tone",
                    enabled = !isProcessing,
                    accentColor = greenAccent,
                    onClick = onSelectAlarm,
                    modifier = Modifier.testTag("btn_save_as_alarm")
                )
                DestinationActionRow(
                    icon = Icons.Default.LibraryMusic,
                    label = "Save to music",
                    subtitle = "Add trimmed clip to your Music library",
                    enabled = !isProcessing,
                    accentColor = greenAccent,
                    onClick = onSelectSaveToMusic,
                    modifier = Modifier.testTag("btn_save_to_music")
                )
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                enabled = !isProcessing
            ) {
                Text("Done", color = Color(0xFF94A3B8), fontWeight = FontWeight.Bold)
            }
        }
    )
}

@Composable
private fun DestinationActionRow(
    icon: ImageVector,
    label: String,
    subtitle: String,
    enabled: Boolean,
    accentColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .clip(RoundedCornerShape(14.dp))
            .clickable(enabled = enabled, onClick = onClick),
        shape = RoundedCornerShape(14.dp),
        color = Color(0xFF1F2737),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.08f))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(accentColor.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = accentColor,
                    modifier = Modifier.size(19.dp)
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = label,
                    color = Color.White,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = subtitle,
                    color = Color(0xFF94A3B8),
                    fontSize = 11.sp
                )
            }
        }
    }
}

private fun formatTrimTime(totalSeconds: Float): String {
    val safe = totalSeconds.coerceAtLeast(0f)
    val tenthsTotal = (safe * 10f).roundToInt()
    val wholeSec = tenthsTotal / 10
    val tenths = tenthsTotal % 10
    val mins = wholeSec / 60
    val secs = wholeSec % 60
    return String.format(Locale.US, "%d:%02d.%d", mins, secs, tenths)
}

private fun formatWholeDuration(totalSeconds: Float): String {
    val whole = totalSeconds.roundToInt().coerceAtLeast(0)
    return String.format(Locale.US, "%d:%02d", whole / 60, whole % 60)
}
