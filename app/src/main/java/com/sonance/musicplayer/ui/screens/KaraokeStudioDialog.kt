package com.sonance.musicplayer.ui.screens

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.view.HapticFeedbackConstants
import android.widget.Toast
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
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
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.WorkspacePremium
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
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sonance.musicplayer.MusicApplication
import com.sonance.musicplayer.model.ThemeConfig
import com.sonance.musicplayer.model.Track
import com.sonance.musicplayer.player.PlaybackManager
import com.sonance.musicplayer.ui.components.AdMobBanner
import com.sonance.musicplayer.ui.components.PRODUCTION_REWARDED_UNIT_ID
import com.sonance.musicplayer.ui.components.RewardedAdController
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin

private enum class KaraokePreset(
    val label: String,
    val vocalReduction: Int,
    val musicVolume: Int
) {
    LIGHT("Light", 40, 80),
    MEDIUM("Medium", 70, 75),
    FULL("Full", 95, 85)
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun KaraokeStudioDialog(
    isOpen: Boolean,
    onClose: () -> Unit,
    track: Track?,
    isKaraokeActive: Boolean,
    onToggleKaraoke: () -> Unit,
    theme: ThemeConfig,
    playbackManager: PlaybackManager? = null,
    allTracks: List<Track> = emptyList(),
    isPlaying: Boolean = false,
    onPlayTrack: ((Track) -> Unit)? = null,
    onOpenLyrics: (() -> Unit)? = null,
    isPro: Boolean = false,
    hasKaraokeAccess: Boolean = isPro,
    admobEnabled: Boolean = true,
    onOpenProUpgrade: () -> Unit = {},
    onUnlockKaraokeByAd: () -> Unit = {},
    rewardedAdUnitId: String = PRODUCTION_REWARDED_UNIT_ID,
    monthlyPriceLabel: String = "$0.65"
) {
    if (!isOpen) return

    val context = LocalContext.current
    val view = LocalView.current
    val isLocked = !hasKaraokeAccess
    val isTrialPassActive = !isPro && hasKaraokeAccess
    val proGold = Color(0xFFFFD700)
    var showUnlockChoiceDialog by remember { mutableStateOf(false) }

    val isAdsReady by MusicApplication.isAdsInitialized.collectAsState()
    LaunchedEffect(isOpen, isLocked, admobEnabled, isAdsReady) {
        if (isOpen) {
            playbackManager?.notifyStudioModalOpened()
            if (isLocked && admobEnabled && isAdsReady && !RewardedAdController.hasReachedSessionAdLimit()) {
                RewardedAdController.loadRewardedAd(context.applicationContext, rewardedAdUnitId)
            }
        }
    }

    var localIsKaraokeActive by remember(isKaraokeActive, hasKaraokeAccess) {
        mutableStateOf(hasKaraokeAccess && isKaraokeActive)
    }
    var lastToastMs by remember { mutableLongStateOf(0L) }
    fun showTurnOnKaraokeToast() {
        val now = System.currentTimeMillis()
        if (now - lastToastMs > 1200L) {
            lastToastMs = now
            Toast.makeText(context, "Turn ON AI Vocal Remover switch first", Toast.LENGTH_SHORT).show()
        }
    }
    fun promptProUnlock() {
        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
        showUnlockChoiceDialog = true
    }
    var vocalReduction by remember(isOpen) {
        mutableFloatStateOf(
            (playbackManager?.getKaraokeVocalReduction() ?: 70f).coerceIn(0f, 100f)
        )
    }
    var musicVolume by remember(isOpen) {
        mutableFloatStateOf(
            (playbackManager?.getKaraokeMusicVolume() ?: 75f).coerceIn(0f, 100f)
        )
    }

    val visualizerBytes by playbackManager?.visualizerFft?.collectAsState()
        ?: remember { mutableStateOf(ByteArray(64)) }

    // Apply real-time DSP changes only for unlocked users when active parameters actually differ
    LaunchedEffect(localIsKaraokeActive, vocalReduction, musicVolume, hasKaraokeAccess) {
        if (!hasKaraokeAccess) return@LaunchedEffect
        val pm = playbackManager ?: return@LaunchedEffect
        if (localIsKaraokeActive) {
            val alreadyMatches = pm.isKaraokeMode.value &&
                abs(pm.getKaraokeVocalReduction() - vocalReduction) < 0.5f &&
                abs(pm.getKaraokeMusicVolume() - musicVolume) < 0.5f
            if (!alreadyMatches) {
                pm.notifyStudioModalOpened()
                pm.setKaraokeMode(true, vocalReduction, musicVolume)
            }
        }
    }

    val cyanAccent = Color(0xFF00E5FF)
    val cyanGlow = Color(0xFF67E8F9)
    val cyanDeep = Color(0xFF0891B2)
    val sheetBgBrush = remember {
        Brush.verticalGradient(
            colors = listOf(
                Color(0xFF191F2D),
                Color(0xFF121722),
                Color(0xFF0B0E16)
            )
        )
    }
    val cardColor = Color(0xFF1E2534).copy(alpha = 0.88f)

    val activePreset = KaraokePreset.entries.firstOrNull {
        abs(vocalReduction.roundToInt() - it.vocalReduction) <= 1 &&
            abs(musicVolume.roundToInt() - it.musicVolume) <= 1
    }

    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onClose,
        sheetState = sheetState,
        containerColor = Color(0xFF151A26),
        dragHandle = null,
        modifier = Modifier.testTag("karaoke_studio_dialog")
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(sheetBgBrush)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
            ) {
                BoxWithConstraints(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false)
                ) {
                    val knobSize = if (maxWidth < 360.dp) 110.dp else 124.dp

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 18.dp, vertical = 10.dp)
                    ) {
                    // Drag pill
                    Box(
                        modifier = Modifier
                            .align(Alignment.CenterHorizontally)
                            .width(40.dp)
                            .height(4.dp)
                            .clip(RoundedCornerShape(2.dp))
                            .background(Color.White.copy(alpha = 0.24f))
                    )

                    Spacer(modifier = Modifier.height(10.dp))

                    // HEADER: Karaoke Studio / AI Vocal Remover
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = "Karaoke Studio",
                                    color = Color.White,
                                    fontSize = 18.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    letterSpacing = 0.2.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (isLocked) {
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = proGold.copy(alpha = 0.16f),
                                        border = BorderStroke(1.dp, proGold.copy(alpha = 0.7f)),
                                        modifier = Modifier
                                            .clickable { promptProUnlock() }
                                            .testTag("badge_karaoke_locked")
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Lock,
                                                contentDescription = "PRO feature locked",
                                                tint = proGold,
                                                modifier = Modifier.size(11.dp)
                                            )
                                            Text(
                                                text = "PRO",
                                                color = proGold,
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.Black,
                                                letterSpacing = 0.6.sp
                                            )
                                        }
                                    }
                                }
                            }
                            Text(
                                text = when {
                                    isLocked -> "Try free 24h with 1 short ad or Go PRO ($monthlyPriceLabel/mo)"
                                    isTrialPassActive -> "AI Vocal Remover • 24h Free Pass Active"
                                    else -> "AI Vocal Remover"
                                },
                                color = when {
                                    isLocked -> proGold.copy(alpha = 0.85f)
                                    isTrialPassActive -> Color(0xFF4ADE80)
                                    localIsKaraokeActive -> cyanGlow
                                    else -> Color(0xFF94A3B8)
                                },
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                letterSpacing = 0.4.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        IconButton(
                            onClick = onClose,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("btn_close_karaoke_studio")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Close Karaoke Studio",
                                tint = Color.White.copy(alpha = 0.72f),
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    // LIVE AUDIO WAVEFORM / LEVEL METER (Capped at 30 fps)
                    KaraokeWaveformMeter30Fps(
                        visualizerBytes = visualizerBytes,
                        isPlaying = isPlaying,
                        isKaraokeActive = localIsKaraokeActive,
                        isLocked = isLocked,
                        vocalReduction = vocalReduction,
                        musicVolume = musicVolume,
                        cyanAccent = cyanAccent,
                        cyanGlow = cyanGlow,
                        proGold = proGold
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    // SINGLE CLEAR ON/OFF TOGGLE FOR VOCAL REMOVER
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .clickable {
                                if (isLocked) {
                                    promptProUnlock()
                                    return@clickable
                                }
                                view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                val newState = !localIsKaraokeActive
                                localIsKaraokeActive = newState
                                playbackManager?.notifyStudioModalOpened()
                                playbackManager?.setKaraokeMode(newState, vocalReduction, musicVolume)
                                Toast.makeText(
                                    context,
                                    if (newState) "AI Vocal Remover ON" else "AI Vocal Remover OFF",
                                    Toast.LENGTH_SHORT
                                ).show()
                            }
                            .testTag("toggle_vocal_remover"),
                        shape = RoundedCornerShape(16.dp),
                        color = cardColor,
                        border = BorderStroke(
                            width = if (localIsKaraokeActive) 1.2.dp else 1.dp,
                            color = when {
                                isLocked -> proGold.copy(alpha = 0.36f)
                                localIsKaraokeActive -> cyanAccent.copy(alpha = 0.55f)
                                else -> Color.White.copy(alpha = 0.09f)
                            }
                        )
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = "AI Vocal Remover",
                                        color = Color.White,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                    if (isLocked) {
                                        Icon(
                                            imageVector = Icons.Default.Lock,
                                            contentDescription = "Locked",
                                            tint = proGold,
                                            modifier = Modifier.size(14.dp)
                                        )
                                    }
                                }
                                Text(
                                    text = when {
                                        isLocked -> "PRO Locked • Tap to unlock Karaoke"
                                        localIsKaraokeActive -> "ON • Vocals isolated & reduced"
                                        else -> "OFF • Original stereo audio"
                                    },
                                    color = when {
                                        isLocked -> proGold.copy(alpha = 0.85f)
                                        localIsKaraokeActive -> cyanGlow
                                        else -> Color(0xFF94A3B8)
                                    },
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Medium
                                )
                            }

                            KaraokeOnOffSwitch(
                                checked = localIsKaraokeActive,
                                isLocked = isLocked,
                                proGold = proGold,
                                onCheckedChange = { checked ->
                                    if (isLocked) {
                                        promptProUnlock()
                                        return@KaraokeOnOffSwitch
                                    }
                                    view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                    localIsKaraokeActive = checked
                                    playbackManager?.notifyStudioModalOpened()
                                    playbackManager?.setKaraokeMode(checked, vocalReduction, musicVolume)
                                    Toast.makeText(
                                        context,
                                        if (checked) "AI Vocal Remover ON" else "AI Vocal Remover OFF",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                },
                                activeColor = cyanAccent,
                                activeDeepColor = cyanDeep,
                                modifier = Modifier.testTag("switch_vocal_remover")
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    // TWO KNOBS: VOCAL REDUCTION & MUSIC VOLUME (Locked when non-PRO)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        // Knob 1: Vocal Reduction
                        KaraokeKnobCard(
                            title = "Vocal Reduction",
                            value = vocalReduction.roundToInt(),
                            knobSize = knobSize,
                            isActive = localIsKaraokeActive,
                            isLocked = isLocked,
                            accentColor = cyanAccent,
                            glowColor = cyanGlow,
                            proGold = proGold,
                            cardColor = cardColor,
                            onDisabledInteract = {
                                if (isLocked) promptProUnlock() else showTurnOnKaraokeToast()
                            },
                            onValueChange = { newVal ->
                                if (!isLocked) {
                                    vocalReduction = newVal.toFloat()
                                }
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("knob_vocal_reduction")
                        )

                        // Knob 2: Music Volume
                        KaraokeKnobCard(
                            title = "Music Volume",
                            value = musicVolume.roundToInt(),
                            knobSize = knobSize,
                            isActive = localIsKaraokeActive,
                            isLocked = isLocked,
                            accentColor = cyanAccent,
                            glowColor = cyanGlow,
                            proGold = proGold,
                            cardColor = cardColor,
                            onDisabledInteract = {
                                if (isLocked) promptProUnlock() else showTurnOnKaraokeToast()
                            },
                            onValueChange = { newVal ->
                                if (!isLocked) {
                                    musicVolume = newVal.toFloat()
                                }
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("knob_music_volume")
                        )
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    // PRESET CHIPS: Light, Medium, Full (Locked when non-PRO)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        KaraokePreset.entries.forEach { preset ->
                            val isSelected = !isLocked && localIsKaraokeActive && activePreset == preset
                            Surface(
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable {
                                        if (isLocked) {
                                            promptProUnlock()
                                            return@clickable
                                        }
                                        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                        if (!localIsKaraokeActive) {
                                            showTurnOnKaraokeToast()
                                        } else {
                                            playbackManager?.notifyStudioModalOpened()
                                            vocalReduction = preset.vocalReduction.toFloat()
                                            musicVolume = preset.musicVolume.toFloat()
                                            playbackManager?.setKaraokeMode(
                                                true,
                                                preset.vocalReduction.toFloat(),
                                                preset.musicVolume.toFloat()
                                            )
                                        }
                                    }
                                    .testTag("chip_karaoke_preset_${preset.label.lowercase()}"),
                                shape = RoundedCornerShape(12.dp),
                                color = if (isSelected) cyanAccent.copy(alpha = 0.18f) else cardColor,
                                border = BorderStroke(
                                    width = if (isSelected) 1.4.dp else 1.dp,
                                    color = when {
                                        isLocked -> proGold.copy(alpha = 0.30f)
                                        isSelected -> cyanAccent
                                        else -> Color.White.copy(alpha = 0.12f)
                                    }
                                )
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.Center,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp)
                                ) {
                                    if (isLocked) {
                                        Icon(
                                            imageVector = Icons.Default.Lock,
                                            contentDescription = "Locked",
                                            tint = proGold,
                                            modifier = Modifier.size(13.dp)
                                        )
                                        Spacer(modifier = Modifier.width(4.dp))
                                    }
                                    Text(
                                        text = preset.label,
                                        color = when {
                                            isLocked -> Color(0xFF94A3B8)
                                            isSelected -> cyanGlow
                                            else -> Color(0xFFE2E8F0)
                                        },
                                        fontSize = 12.5.sp,
                                        fontWeight = if (isSelected) FontWeight.ExtraBold else FontWeight.SemiBold,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    // NOW PLAYING & PROMINENT SING WITH SYNCED LYRICS CTA
                    val activeSong = track ?: allTracks.firstOrNull()
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(18.dp),
                        color = cardColor,
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.09f))
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(38.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(cyanAccent.copy(alpha = 0.14f))
                                            .border(1.dp, cyanAccent.copy(alpha = 0.30f), RoundedCornerShape(10.dp)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = if (isPlaying) Icons.Default.GraphicEq else Icons.Default.MusicNote,
                                            contentDescription = null,
                                            tint = cyanGlow,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }

                                    Spacer(modifier = Modifier.width(10.dp))

                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = activeSong?.title ?: "No Song Selected",
                                            color = Color.White,
                                            fontSize = 13.5.sp,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = if (isPlaying) {
                                                "Playing • Ready for vocals"
                                            } else {
                                                "Paused • Tap play to preview"
                                            },
                                            color = Color(0xFF94A3B8),
                                            fontSize = 11.sp,
                                            maxLines = 1
                                        )
                                    }
                                }

                                IconButton(
                                    onClick = {
                                        if (isLocked) {
                                            promptProUnlock()
                                            return@IconButton
                                        }
                                        if (track != null) {
                                            if (isPlaying) playbackManager?.pause() else playbackManager?.resume()
                                        } else if (activeSong != null) {
                                            onPlayTrack?.invoke(activeSong)
                                        }
                                    },
                                    modifier = Modifier
                                        .size(48.dp)
                                        .testTag("btn_karaoke_play_pause")
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(38.dp)
                                            .clip(CircleShape)
                                            .background(if (isLocked) proGold.copy(alpha = 0.2f) else cyanDeep)
                                            .then(
                                                if (isLocked) Modifier.border(1.dp, proGold.copy(alpha = 0.7f), CircleShape) else Modifier
                                            ),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = if (isLocked) Icons.Default.Lock else if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                                            contentDescription = if (isLocked) "Unlock PRO to control Karaoke playback" else if (isPlaying) "Pause" else "Play",
                                            tint = if (isLocked) proGold else Color.White,
                                            modifier = Modifier.size(19.dp)
                                        )
                                    }
                                }
                            }

                            if (onOpenLyrics != null && activeSong != null) {
                                Spacer(modifier = Modifier.height(10.dp))
                                Button(
                                    onClick = {
                                        if (isLocked) {
                                            promptProUnlock()
                                            return@Button
                                        }
                                        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                        if (!isPlaying) {
                                            if (track != null) playbackManager?.resume()
                                            else onPlayTrack?.invoke(activeSong)
                                        }
                                        onClose()
                                        onOpenLyrics()
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(50.dp)
                                        .testTag("btn_sing_synced_lyrics"),
                                    shape = CircleShape,
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = if (isLocked) Color(0xFF282012) else cyanAccent,
                                        contentColor = if (isLocked) proGold else Color(0xFF04222A)
                                    ),
                                    border = if (isLocked) BorderStroke(1.2.dp, proGold.copy(alpha = 0.75f)) else null
                                ) {
                                    Icon(
                                        imageVector = if (isLocked) Icons.Default.Lock else Icons.Default.Mic,
                                        contentDescription = null,
                                        tint = if (isLocked) proGold else Color(0xFF04222A),
                                        modifier = Modifier.size(19.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = if (isLocked) "Unlock PRO to Sing with Lyrics" else "Sing with Synced Lyrics",
                                        color = if (isLocked) proGold else Color(0xFF04222A),
                                        fontSize = 14.5.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        letterSpacing = 0.2.sp
                                    )
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(6.dp))
                }
            }

            Spacer(modifier = Modifier.height(8.dp))
            }
        }
    }

    if (showUnlockChoiceDialog) {
        AlertDialog(
            onDismissRequest = { showUnlockChoiceDialog = false },
            containerColor = Color(0xFF151923),
            title = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(proGold.copy(alpha = 0.16f))
                            .border(1.dp, proGold.copy(alpha = 0.7f), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Mic,
                            contentDescription = null,
                            tint = proGold,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Column {
                        Text(
                            text = "Unlock Karaoke Studio",
                            color = Color.White,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Sing with AI Vocal Remover & Live Lyrics",
                            color = proGold,
                            fontSize = 12.sp
                        )
                    }
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (admobEnabled) {
                        Button(
                            onClick = {
                                val activity = context.findActivity()
                                if (activity == null || activity.isFinishing || activity.isDestroyed) {
                                    Toast.makeText(context, RewardedAdController.unavailableMessage(), Toast.LENGTH_SHORT).show()
                                    return@Button
                                }
                                RewardedAdController.showRewardedAd(
                                    activity = activity,
                                    adUnitId = rewardedAdUnitId,
                                    onUserEarnedReward = {
                                        onUnlockKaraokeByAd()
                                        showUnlockChoiceDialog = false
                                        localIsKaraokeActive = true
                                        playbackManager?.notifyStudioModalOpened()
                                        playbackManager?.setKaraokeMode(true, vocalReduction, musicVolume)
                                        Toast.makeText(
                                            context,
                                            "Karaoke Studio unlocked for 24 hours!",
                                            Toast.LENGTH_SHORT
                                        ).show()
                                    },
                                    onAdUnavailable = {
                                        Toast.makeText(
                                            context,
                                            RewardedAdController.unavailableMessage(),
                                            Toast.LENGTH_SHORT
                                        ).show()
                                    }
                                )
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("btn_watch_ad_karaoke_unlock"),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF10B981))
                        ) {
                            Icon(
                                imageVector = Icons.Default.PlayCircle,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Watch Short Ad • Free 24h Pass",
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp
                            )
                        }
                    }

                    OutlinedButton(
                        onClick = {
                            showUnlockChoiceDialog = false
                            onOpenProUpgrade()
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("btn_pro_karaoke_upgrade_choice"),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.2.dp, proGold)
                    ) {
                        Icon(
                            imageVector = Icons.Default.WorkspacePremium,
                            contentDescription = null,
                            tint = proGold,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Go PRO Forever • From $monthlyPriceLabel/mo",
                            color = proGold,
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp
                        )
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { showUnlockChoiceDialog = false }) {
                    Text("Not Now", color = Color.White.copy(alpha = 0.7f))
                }
            }
        )
    }
}

/**
 * Lightweight Live Audio Waveform & Level Meter capped strictly at 30 fps (~33ms/frame).
 * Avoids per-frame allocations and stops ticking when audio is idle for low-end device smoothness.
 */
@Composable
private fun KaraokeWaveformMeter30Fps(
    visualizerBytes: ByteArray,
    isPlaying: Boolean,
    isKaraokeActive: Boolean,
    isLocked: Boolean,
    vocalReduction: Float,
    musicVolume: Float,
    cyanAccent: Color,
    cyanGlow: Color,
    proGold: Color
) {
    val barCount = 24
    val barLevels = remember { FloatArray(barCount) { 0.14f } }
    var frameTick by remember { mutableIntStateOf(0) }
    val latestBytes by rememberUpdatedState(visualizerBytes)
    val latestKaraokeActive by rememberUpdatedState(isKaraokeActive)
    val latestVocalReduction by rememberUpdatedState(vocalReduction)
    val latestMusicVolume by rememberUpdatedState(musicVolume)

    LaunchedEffect(isPlaying) {
        var phase = 0f
        if (!isPlaying) {
            // Smoothly settle bars down once, then stop timer completely to save CPU/battery
            for (step in 0 until 8) {
                var maxDiff = 0f
                for (i in 0 until barCount) {
                    val target = 0.14f
                    barLevels[i] = barLevels[i] + (target - barLevels[i]) * 0.35f
                    maxDiff = maxOf(maxDiff, abs(barLevels[i] - target))
                }
                frameTick++
                if (maxDiff < 0.01f) break
                delay(33L)
            }
            return@LaunchedEffect
        }

        while (isActive) {
            phase += 0.24f
            if (phase > (2f * PI).toFloat()) phase -= (2f * PI).toFloat()

            val bytes = latestBytes
            val karaokeOn = latestKaraokeActive
            val drive = (0.42f + (latestMusicVolume / 100f) * 0.45f) *
                (if (karaokeOn) 1.0f else 0.72f)
            val vocalDip = if (karaokeOn) (latestVocalReduction / 100f) * 0.22f else 0f

            for (i in 0 until barCount) {
                val sampleIdx = (i * bytes.size) / barCount
                val rawSample = bytes.getOrNull(sampleIdx)?.toInt() ?: 0
                val realAmp = (abs(rawSample) / 128f).coerceIn(0f, 1f)

                // Center bands represent vocal frequencies slightly attenuated when vocal remover is active
                val centerProximity = 1f - abs((i - barCount / 2f) / (barCount / 2f))
                val synth = (0.22f + 0.56f * abs(sin(phase * (1f + (i % 5) * 0.18f) + i * 0.42f))) *
                    drive * (1f - vocalDip * centerProximity)

                val target = (if (realAmp > 0.04f) (realAmp * 0.65f + synth * 0.35f) else synth)
                    .coerceIn(0.10f, 1.0f)

                // Smooth exponential damping for fluid 30 fps motion
                barLevels[i] = barLevels[i] + (target - barLevels[i]) * 0.42f
            }

            frameTick++
            delay(33L) // ~30 fps cap
        }
    }

    // Compute quick average meter level for header badge
    val avgLevel = remember(frameTick) {
        var sum = 0f
        for (i in 0 until barCount) sum += barLevels[i]
        ((sum / barCount) * 100f).roundToInt().coerceIn(0, 100)
    }

    val activeBrush = remember(cyanAccent, cyanGlow) {
        Brush.verticalGradient(listOf(cyanGlow, cyanAccent))
    }
    val inactiveBrush = remember {
        Brush.verticalGradient(listOf(Color(0xFF475569), Color(0xFF334155)))
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .height(68.dp),
        shape = RoundedCornerShape(14.dp),
        color = Color(0xFF0C1018),
        border = BorderStroke(
            width = 1.dp,
            color = if (isKaraokeActive) cyanAccent.copy(alpha = 0.34f) else Color.White.copy(alpha = 0.08f)
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(
                                when {
                                    isPlaying && isKaraokeActive -> cyanAccent
                                    isPlaying -> Color(0xFF94A3B8)
                                    else -> Color(0xFF475569)
                                }
                            )
                    )
                    Text(
                        text = when {
                            isLocked -> "PRO LOCKED • PREVIEW"
                            isPlaying && isKaraokeActive -> "LIVE • VOCALS REDUCED"
                            isPlaying -> "LIVE • ORIGINAL AUDIO"
                            isKaraokeActive -> "ARMED • READY TO SING"
                            else -> "STANDBY"
                        },
                        color = when {
                            isLocked -> proGold
                            isKaraokeActive -> cyanGlow
                            else -> Color(0xFF94A3B8)
                        },
                        fontSize = 9.5.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.8.sp
                    )
                }

                Text(
                    text = if (isLocked) "LOCKED" else if (isPlaying) "$avgLevel%" else "0%",
                    color = if (isLocked) proGold else if (isKaraokeActive && isPlaying) cyanGlow else Color(0xFF64748B),
                    fontSize = 10.sp,
                    fontWeight = FontWeight.ExtraBold
                )
            }

            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(34.dp)
            ) {
                // Read frameTick inside Canvas draw scope to trigger invalidation only at 30 fps
                @Suppress("UNUSED_VARIABLE")
                val tick = frameTick
                val w = size.width
                val h = size.height
                val centerY = h / 2f
                val step = w / barCount
                val barWidth = (step * 0.56f).coerceAtLeast(2.5.dp.toPx())
                val corner = CornerRadius(barWidth / 2f)
                val barBrush = if (isKaraokeActive) activeBrush else inactiveBrush

                for (i in 0 until barCount) {
                    val level = barLevels[i]
                    val barH = (h * level).coerceAtLeast(3.dp.toPx())
                    val x = i * step + (step - barWidth) / 2f
                    drawRoundRect(
                        brush = barBrush,
                        topLeft = Offset(x, centerY - barH / 2f),
                        size = Size(barWidth, barH),
                        cornerRadius = corner,
                        alpha = if (isKaraokeActive) (0.55f + 0.45f * level) else 0.45f
                    )
                }
            }
        }
    }
}

@Composable
private fun KaraokeKnobCard(
    title: String,
    value: Int,
    knobSize: Dp,
    isActive: Boolean,
    isLocked: Boolean,
    accentColor: Color,
    glowColor: Color,
    proGold: Color,
    cardColor: Color,
    onDisabledInteract: () -> Unit,
    onValueChange: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(20.dp),
        color = cardColor,
        border = BorderStroke(
            width = if (isActive && !isLocked) 1.2.dp else 1.dp,
            color = when {
                isLocked -> proGold.copy(alpha = 0.34f)
                isActive -> accentColor.copy(alpha = 0.52f)
                else -> Color.White.copy(alpha = 0.09f)
            }
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 12.dp, horizontal = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = title,
                    color = if (isActive && !isLocked) Color.White else Color(0xFF94A3B8),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (isLocked) {
                    Icon(
                        imageVector = Icons.Default.Lock,
                        contentDescription = "Locked",
                        tint = proGold,
                        modifier = Modifier.size(12.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            KaraokeRotaryKnob(
                value = value,
                knobSize = knobSize,
                isActive = isActive,
                isLocked = isLocked,
                accentColor = accentColor,
                glowColor = glowColor,
                proGold = proGold,
                onDisabledInteract = onDisabledInteract,
                onValueChange = onValueChange
            )
        }
    }
}

@Composable
private fun KaraokeRotaryKnob(
    value: Int,
    knobSize: Dp,
    isActive: Boolean,
    isLocked: Boolean,
    accentColor: Color,
    glowColor: Color,
    proGold: Color,
    onDisabledInteract: () -> Unit,
    onValueChange: (Int) -> Unit
) {
    val view = LocalView.current
    val currentValue by rememberUpdatedState(value)
    val currentIsActive by rememberUpdatedState(isActive)
    val currentIsLocked by rememberUpdatedState(isLocked)
    val currentOnDisabledInteract by rememberUpdatedState(onDisabledInteract)
    val currentOnValueChange by rememberUpdatedState(onValueChange)

    val dialBrush = remember {
        Brush.radialGradient(
            colors = listOf(
                Color(0xFF3B475C),
                Color(0xFF1E2636),
                Color(0xFF101521)
            )
        )
    }

    Box(
        modifier = Modifier
            .size(knobSize)
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(pass = PointerEventPass.Initial, requireUnconsumed = false)
                    val activePointerId = down.id
                    down.consume()
                    if (currentIsLocked || !currentIsActive) {
                        currentOnDisabledInteract()
                        return@awaitEachGesture
                    }

                    val centerX = size.width / 2f
                    val centerY = size.height / 2f
                    val knobRadiusPx = (size.width / 2f - 5.dp.toPx()) * 0.74f
                    var lastPos = down.position
                    var accum = currentValue.toFloat()
                    var lastHapticStep = currentValue / 5

                    // Allow direct tap around outer ring to jump smoothly or drag cleanly
                    val rxDown = down.position.x - centerX
                    val ryDown = down.position.y - centerY
                    if (hypot(rxDown, ryDown) >= size.width * 0.36f) {
                        var deg = Math.toDegrees(atan2(ryDown.toDouble(), rxDown.toDouble())).toFloat()
                        if (deg < 135f) deg += 360f
                        if (deg <= 405f) {
                            val tappedVal = (((deg - 135f) / 270f) * 100f).roundToInt().coerceIn(0, 100)
                            accum = tappedVal.toFloat()
                            currentOnValueChange(tappedVal)
                            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                            lastHapticStep = tappedVal / 5
                        }
                    }

                    while (true) {
                        val event = awaitPointerEvent(pass = PointerEventPass.Initial)
                        val change = event.changes.firstOrNull { it.id == activePointerId } ?: break
                        if (!change.pressed) break
                        change.consume()

                        val currPos = change.position
                        val dy = currPos.y - lastPos.y
                        val dx = currPos.x - lastPos.x
                        val rx = currPos.x - centerX
                        val ry = currPos.y - centerY
                        val dist = hypot(rx, ry)

                        val tangentialDelta = if (dist > 6f) {
                            (dx * (-ry / dist) + dy * (rx / dist))
                        } else 0f
                        val circularDelta = (tangentialDelta / (2f * PI.toFloat() * dist.coerceAtLeast(knobRadiusPx * 0.5f))) * (360f / 270f) * 100f * 1.4f
                        val verticalDelta = (-dy / (size.height * 1.35f)) * 100f

                        val delta = if (abs(dy) > abs(dx) * 1.25f && abs(dy) >= 1.5f) {
                            verticalDelta
                        } else if (abs(circularDelta) >= 0.15f) {
                            circularDelta
                        } else {
                            verticalDelta
                        }

                        accum = (accum + delta).coerceIn(0f, 100f)
                        val rounded = accum.roundToInt()

                        val stepBucket = rounded / 5
                        if (stepBucket != lastHapticStep) {
                            lastHapticStep = stepBucket
                            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                        }

                        currentOnValueChange(rounded)
                        lastPos = currPos
                    }
                }
            },
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val center = Offset(size.width / 2f, size.height / 2f)
            val outerRadius = size.width / 2f - 5.dp.toPx()
            val knobRadius = outerRadius * 0.74f
            val startAngle = 135f
            val sweepAngle = 270f
            val fraction = (currentValue / 100f).coerceIn(0f, 1f)

            // 1. Inactive Background Arc
            drawArc(
                color = Color(0xFF334155).copy(alpha = 0.55f),
                startAngle = startAngle,
                sweepAngle = sweepAngle,
                useCenter = false,
                topLeft = Offset(center.x - outerRadius, center.y - outerRadius),
                size = Size(outerRadius * 2, outerRadius * 2),
                style = Stroke(width = 4.5.dp.toPx(), cap = StrokeCap.Round)
            )

            // 2. Active Cyan Glow Arc
            if (isActive && fraction > 0.005f) {
                drawArc(
                    color = accentColor.copy(alpha = 0.28f),
                    startAngle = startAngle,
                    sweepAngle = sweepAngle * fraction,
                    useCenter = false,
                    topLeft = Offset(center.x - outerRadius, center.y - outerRadius),
                    size = Size(outerRadius * 2, outerRadius * 2),
                    style = Stroke(width = 9.5.dp.toPx(), cap = StrokeCap.Round)
                )
                drawArc(
                    color = accentColor,
                    startAngle = startAngle,
                    sweepAngle = sweepAngle * fraction,
                    useCenter = false,
                    topLeft = Offset(center.x - outerRadius, center.y - outerRadius),
                    size = Size(outerRadius * 2, outerRadius * 2),
                    style = Stroke(width = 4.5.dp.toPx(), cap = StrokeCap.Round)
                )
            }

            // 3. Dark Studio Dial Body
            if (isActive) {
                drawCircle(
                    color = accentColor.copy(alpha = 0.16f),
                    radius = knobRadius + 4.dp.toPx(),
                    center = center
                )
            }
            drawCircle(
                brush = dialBrush,
                radius = knobRadius,
                center = center
            )
            drawCircle(
                color = if (isActive) glowColor.copy(alpha = 0.85f) else Color(0xFF475569).copy(alpha = 0.65f),
                radius = knobRadius,
                center = center,
                style = Stroke(width = if (isActive) 1.6.dp.toPx() else 1.2.dp.toPx())
            )

            // 4. Outer Rim Pointer Notch
            val pointerAngle = startAngle + sweepAngle * fraction
            val pointerRad = Math.toRadians(pointerAngle.toDouble())
            val n1 = knobRadius * 0.62f
            val n2 = knobRadius * 0.90f
            val notchStart = Offset((center.x + n1 * cos(pointerRad)).toFloat(), (center.y + n1 * sin(pointerRad)).toFloat())
            val notchEnd = Offset((center.x + n2 * cos(pointerRad)).toFloat(), (center.y + n2 * sin(pointerRad)).toFloat())

            drawLine(
                color = if (isActive) Color.White else Color(0xFF64748B),
                start = notchStart,
                end = notchEnd,
                strokeWidth = 2.5.dp.toPx(),
                cap = StrokeCap.Round
            )

            // 5. Center Percentage Medallion
            val capRadius = knobRadius * 0.52f
            drawCircle(
                color = Color(0xFF0C1018),
                radius = capRadius,
                center = center
            )
            drawCircle(
                color = if (isActive) accentColor.copy(alpha = 0.55f) else Color(0xFF334155),
                radius = capRadius,
                center = center,
                style = Stroke(width = 1.dp.toPx())
            )
        }

        // Single clean center medallion (Lock icon + percentage when PRO-locked)
        if (isLocked) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Lock,
                    contentDescription = "Locked",
                    tint = proGold,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = "PRO",
                    color = proGold,
                    fontSize = 9.5.sp,
                    fontWeight = FontWeight.Black,
                    textAlign = TextAlign.Center
                )
            }
        } else {
            Text(
                text = "${value}%",
                color = if (isActive) glowColor else Color(0xFF64748B),
                fontSize = 14.sp,
                fontWeight = FontWeight.ExtraBold,
                textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
private fun KaraokeOnOffSwitch(
    checked: Boolean,
    isLocked: Boolean = false,
    proGold: Color = Color(0xFFFFD700),
    onCheckedChange: (Boolean) -> Unit,
    activeColor: Color,
    activeDeepColor: Color,
    modifier: Modifier = Modifier
) {
    val thumbOffset by animateFloatAsState(
        targetValue = if (checked && !isLocked) 22f else 0f,
        animationSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing),
        label = "karaoke_switch_thumb"
    )

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = modifier
            .minimumInteractiveComponentSize()
            .clickable { onCheckedChange(!checked) }
    ) {
        Text(
            text = if (isLocked) "PRO" else if (checked) "ON" else "OFF",
            color = if (isLocked) proGold else if (checked) activeColor else Color(0xFF64748B),
            fontSize = 11.5.sp,
            fontWeight = FontWeight.ExtraBold,
            letterSpacing = 0.6.sp
        )

        Box(
            modifier = Modifier
                .width(48.dp)
                .height(26.dp)
                .clip(RoundedCornerShape(13.dp))
                .background(
                    when {
                        isLocked -> Color(0xFF1F1A10)
                        checked -> activeColor.copy(alpha = 0.28f)
                        else -> Color(0xFF0D111A)
                    }
                )
                .border(
                    1.3.dp,
                    when {
                        isLocked -> proGold.copy(alpha = 0.65f)
                        checked -> activeColor
                        else -> Color(0xFF334155)
                    },
                    RoundedCornerShape(13.dp)
                )
                .padding(horizontal = 3.dp),
            contentAlignment = Alignment.CenterStart
        ) {
            Box(
                modifier = Modifier
                    .offset(x = thumbOffset.dp)
                    .size(20.dp)
                    .clip(CircleShape)
                    .background(
                        when {
                            isLocked -> proGold.copy(alpha = 0.78f)
                            checked -> activeColor
                            else -> Color(0xFF64748B)
                        }
                    )
                    .border(1.dp, Color.White.copy(alpha = 0.45f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                if (isLocked) {
                    Icon(
                        imageVector = Icons.Default.Lock,
                        contentDescription = null,
                        tint = Color.Black,
                        modifier = Modifier.size(11.dp)
                    )
                }
            }
        }
    }
}
