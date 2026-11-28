package com.sonance.musicplayer.ui.screens

import android.app.Activity
import android.content.Context
import android.view.HapticFeedbackConstants
import android.widget.Toast
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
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
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.WorkspacePremium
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
import com.sonance.musicplayer.data.MusicRepository
import com.sonance.musicplayer.model.MusicBassSettings
import com.sonance.musicplayer.model.ThemeConfig
import com.sonance.musicplayer.model.Track
import com.sonance.musicplayer.player.PlaybackManager
import com.sonance.musicplayer.ui.components.AdMobBanner
import com.sonance.musicplayer.ui.components.PRODUCTION_REWARDED_UNIT_ID
import com.sonance.musicplayer.ui.components.RewardedAdController
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin

private const val VIP_BASS_PREFS = "sonance_music_prefs"
private const val KEY_VIP_BASS_UNTIL = "vip_bass_unlocked_until_ms"
private const val FREE_BASS_LIMIT = 50
private const val VIP_AD_DURATION_MS = 24L * 60L * 60L * 1000L

private enum class BassPresetOption(
    val label: String,
    val bass: Int,
    val virtEnabled: Boolean,
    val virt: Int,
    val isProOnly: Boolean
) {
    NORMAL("Normal", 30, false, 0, false),
    DEEP("Deep", 50, false, 0, false),
    EXTREME("Extreme", 88, false, 0, true),
    CLUB("Club", 100, true, 75, true)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MusicBassDialog(
    isOpen: Boolean,
    onClose: () -> Unit,
    track: Track?,
    theme: ThemeConfig,
    playbackManager: PlaybackManager? = null,
    repository: MusicRepository? = null,
    isPro: Boolean = false,
    admobEnabled: Boolean = true,
    rewardedAdUnitId: String = PRODUCTION_REWARDED_UNIT_ID,
    onOpenProUpgrade: () -> Unit = {},
    onConversionFinished: () -> Unit = {}
) {
    if (!isOpen) return

    val context = LocalContext.current
    val view = LocalView.current
    val activity = context as? Activity

    val vipPrefs = remember(context) {
        context.applicationContext.getSharedPreferences(VIP_BASS_PREFS, Context.MODE_PRIVATE)
    }
    var vipAdUnlockedUntil by remember {
        mutableLongStateOf(vipPrefs.getLong(KEY_VIP_BASS_UNTIL, 0L))
    }
    val isTempVipUnlocked = System.currentTimeMillis() < vipAdUnlockedUntil
    val hasFullVipAccess = isPro || isTempVipUnlocked

    LaunchedEffect(isOpen, hasFullVipAccess) {
        if (!hasFullVipAccess && admobEnabled) {
            RewardedAdController.loadRewardedAd(context, rewardedAdUnitId)
        }
    }

    val currentBassSettings by playbackManager?.musicBassSettings?.collectAsState()
        ?: remember { mutableStateOf(MusicBassSettings()) }
    val isPlaying by playbackManager?.isPlaying?.collectAsState()
        ?: remember { mutableStateOf(false) }
    val visualizerBytes by playbackManager?.visualizerFft?.collectAsState()
        ?: remember { mutableStateOf(ByteArray(64)) }

    var isBassEnabled by remember(currentBassSettings.enabled) { mutableStateOf(currentBassSettings.enabled) }
    var bassBoostVal by remember(currentBassSettings.bassBoost, hasFullVipAccess) {
        val raw = currentBassSettings.bassBoost.coerceIn(0, 100)
        mutableFloatStateOf((if (!hasFullVipAccess) raw.coerceAtMost(FREE_BASS_LIMIT) else raw).toFloat())
    }
    var activePresetName by remember(currentBassSettings.presetName) {
        mutableStateOf(currentBassSettings.presetName)
    }

    var isVirtEnabled by remember(currentBassSettings.virtualizerEnabled, hasFullVipAccess) {
        mutableStateOf(currentBassSettings.virtualizerEnabled && hasFullVipAccess)
    }
    var virtVal by remember(currentBassSettings.virtualizerStrength) {
        mutableFloatStateOf(currentBassSettings.virtualizerStrength.coerceIn(0, 100).toFloat())
    }

    var isBalanceEnabled by remember(currentBassSettings.soundBalanceEnabled) {
        mutableStateOf(currentBassSettings.soundBalanceEnabled)
    }
    // Single balance slider in [-100f..100f]: -100 = Full Left, 0 = Center, +100 = Full Right
    var balancePan by remember(
        currentBassSettings.soundBalanceLeft,
        currentBassSettings.soundBalanceRight
    ) {
        val initialPan = (currentBassSettings.soundBalanceLeft - currentBassSettings.soundBalanceRight)
            .let { diff ->
                when {
                    abs(diff) < 1f -> 0f
                    currentBassSettings.soundBalanceLeft >= currentBassSettings.soundBalanceRight ->
                        -(100f - currentBassSettings.soundBalanceRight).coerceIn(0f, 100f)
                    else ->
                        (100f - currentBassSettings.soundBalanceLeft).coerceIn(0f, 100f)
                }
            }
        mutableFloatStateOf(initialPan)
    }

    val computedLeftBalance = if (balancePan <= 0f) 100f else (100f - balancePan).coerceIn(0f, 100f)
    val computedRightBalance = if (balancePan >= 0f) 100f else (100f + balancePan).coerceIn(0f, 100f)

    var showVipUnlockDialog by remember { mutableStateOf<String?>(null) }

    // Live real-time audio effects application
    LaunchedEffect(
        isBassEnabled,
        bassBoostVal,
        isVirtEnabled,
        virtVal,
        isBalanceEnabled,
        computedLeftBalance,
        computedRightBalance,
        activePresetName
    ) {
        playbackManager?.applyMusicBass(
            MusicBassSettings(
                enabled = isBassEnabled,
                bassBoost = bassBoostVal.toInt().coerceIn(0, 100),
                presetName = activePresetName,
                virtualizerEnabled = isVirtEnabled,
                virtualizerStrength = virtVal.toInt().coerceIn(0, 100),
                soundBalanceEnabled = isBalanceEnabled,
                soundBalanceLeft = computedLeftBalance,
                soundBalanceRight = computedRightBalance
            )
        )
    }

    // Visual palette (Deep Gradient Slate + Brand Green + Neon Purple + PRO Gold)
    val bassGreen = Color(0xFF22C55E)
    val bassGreenGlow = Color(0xFF4ADE80)
    val virtPurple = Color(0xFFA855F7)
    val virtPurpleGlow = Color(0xFFD8B4FE)
    val proGold = Color(0xFFFFD700)
    val proAmber = Color(0xFFF59E0B)
    val balanceCyan = Color(0xFF38BDF8)

    val sheetGradient = Brush.verticalGradient(
        colors = listOf(
            Color(0xFF1B202C),
            Color(0xFF141822),
            Color(0xFF0E1119)
        )
    )

    fun unlock24HoursViaAd(featureLabel: String) {
        if (activity == null || !admobEnabled) {
            Toast.makeText(context, "Upgrade to PRO to unlock $featureLabel", Toast.LENGTH_SHORT).show()
            onOpenProUpgrade()
            return
        }
        RewardedAdController.showRewardedAd(
            activity = activity,
            adUnitId = rewardedAdUnitId,
            onUserEarnedReward = {
                val expiresAt = System.currentTimeMillis() + VIP_AD_DURATION_MS
                vipPrefs.edit().putLong(KEY_VIP_BASS_UNTIL, expiresAt).apply()
                vipAdUnlockedUntil = expiresAt
                view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                Toast.makeText(
                    context,
                    "Full Bass & Virtualizer unlocked for 24 hours!",
                    Toast.LENGTH_LONG
                ).show()
            },
            onAdUnavailable = {
                Toast.makeText(
                    context,
                    "Rewarded ad is loading. Try again in a moment or Go PRO.",
                    Toast.LENGTH_LONG
                ).show()
            }
        )
    }

    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onClose,
        sheetState = sheetState,
        containerColor = Color(0xFF171B26),
        dragHandle = null,
        modifier = Modifier.testTag("music_bass_dialog")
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
                BoxWithConstraints(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false)
                ) {
                    val knobSize = if (maxWidth < 360.dp) 114.dp else 128.dp

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 18.dp, vertical = 10.dp)
                    ) {
                    // Drag handle pill
                    Box(
                        modifier = Modifier
                            .align(Alignment.CenterHorizontally)
                            .width(40.dp)
                            .height(4.dp)
                            .clip(RoundedCornerShape(2.dp))
                            .background(Color.White.copy(alpha = 0.24f))
                    )

                    Spacer(modifier = Modifier.height(10.dp))

                    // Header Row with VIP status pill & Close
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = "Bass & Sound Balance",
                                    color = Color.White,
                                    fontSize = 17.5.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    letterSpacing = 0.3.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (hasFullVipAccess) {
                                    ProBadgePill(
                                        label = if (isPro) "PRO" else "24H VIP",
                                        goldColor = proGold
                                    )
                                }
                            }
                            if (track != null) {
                                Text(
                                    text = track.title,
                                    color = Color(0xFF94A3B8),
                                    fontSize = 11.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        IconButton(
                            onClick = onClose,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("btn_close_music_bass")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Close",
                                tint = Color.White.copy(alpha = 0.72f),
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(6.dp))

                    // ==========================================
                    // LIVE REACTIVE AUDIO VISUALIZER BAR
                    // ==========================================
                    LiveBassVisualizerBar(
                        visualizerBytes = visualizerBytes,
                        isPlaying = isPlaying,
                        isBassEnabled = isBassEnabled,
                        bassLevel = bassBoostVal.toInt(),
                        isVirtEnabled = isVirtEnabled,
                        bassColor = bassGreen,
                        virtColor = virtPurple
                    )

                    Spacer(modifier = Modifier.height(14.dp))

                    // ==========================================
                    // SECTION 1: BASS BOOST & VIRTUALIZER KNOBS
                    // ==========================================
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        // Card 1: Bass Boost (Green Accent + 0-50% Free, 50-100% Gold PRO Zone)
                        Surface(
                            modifier = Modifier
                                .weight(1f)
                                .shadow(
                                    elevation = if (isBassEnabled) 12.dp else 4.dp,
                                    shape = RoundedCornerShape(20.dp),
                                    ambientColor = if (isBassEnabled) bassGreen else Color.Black,
                                    spotColor = if (isBassEnabled) bassGreen else Color.Black
                                ),
                            shape = RoundedCornerShape(20.dp),
                            color = Color(0xFF1F2636).copy(alpha = 0.85f),
                            border = BorderStroke(
                                width = if (isBassEnabled) 1.3.dp else 1.dp,
                                color = if (isBassEnabled) bassGreen.copy(alpha = 0.6f) else Color.White.copy(alpha = 0.10f)
                            )
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 12.dp, horizontal = 8.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                // Label + PRO/Crown indicator + Switch ABOVE knob
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.Center
                                ) {
                                    Text(
                                        text = "BASS BOOST",
                                        color = if (isBassEnabled) Color.White else Color(0xFF94A3B8),
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Black,
                                        letterSpacing = 0.8.sp
                                    )
                                    if (!hasFullVipAccess) {
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Icon(
                                            imageVector = Icons.Default.WorkspacePremium,
                                            contentDescription = "PRO Boost Zone",
                                            tint = proGold,
                                            modifier = Modifier.size(13.dp)
                                        )
                                    }
                                }

                                Spacer(modifier = Modifier.height(6.dp))

                                StudioHardwareToggle(
                                    checked = isBassEnabled,
                                    onCheckedChange = { checked ->
                                        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                        isBassEnabled = checked
                                        if (checked && bassBoostVal == 0f) {
                                            bassBoostVal = 40f
                                        }
                                    },
                                    activeColor = bassGreen,
                                    activeDeepColor = Color(0xFF15803D),
                                    modifier = Modifier.testTag("switch_bass_boost")
                                )

                                Spacer(modifier = Modifier.height(10.dp))

                                StudioRotaryKnob(
                                    value = if (isBassEnabled) bassBoostVal.toInt() else 0,
                                    knobSize = knobSize,
                                    isOn = isBassEnabled,
                                    activeColor = bassGreen,
                                    activeGlowColor = bassGreenGlow,
                                    proGoldColor = proGold,
                                    freeLimitPercent = if (hasFullVipAccess) null else FREE_BASS_LIMIT,
                                    onTurnOn = {
                                        isBassEnabled = true
                                        if (bassBoostVal == 0f) bassBoostVal = 35f
                                    },
                                    onValueChange = { newVal ->
                                        isBassEnabled = true
                                        if (!hasFullVipAccess && newVal > FREE_BASS_LIMIT) {
                                            bassBoostVal = FREE_BASS_LIMIT.toFloat()
                                            activePresetName = "Deep"
                                            if (showVipUnlockDialog == null) {
                                                view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                                                showVipUnlockDialog = "Extreme Bass (50%–100%)"
                                            }
                                        } else {
                                            bassBoostVal = newVal.toFloat()
                                            activePresetName = "Custom"
                                        }
                                    },
                                    onLockedZoneTapped = {
                                        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                        showVipUnlockDialog = "Extreme Bass (50%–100%)"
                                    },
                                    modifier = Modifier.testTag("knob_bass_boost")
                                )
                            }
                        }

                        // Card 2: Virtualizer (Purple Accent + Gold Crown PRO badge)
                        Surface(
                            modifier = Modifier
                                .weight(1f)
                                .shadow(
                                    elevation = if (isVirtEnabled) 12.dp else 4.dp,
                                    shape = RoundedCornerShape(20.dp),
                                    ambientColor = if (isVirtEnabled) virtPurple else Color.Black,
                                    spotColor = if (isVirtEnabled) virtPurple else Color.Black
                                ),
                            shape = RoundedCornerShape(20.dp),
                            color = Color(0xFF1F2636).copy(alpha = 0.85f),
                            border = BorderStroke(
                                width = if (isVirtEnabled) 1.3.dp else 1.dp,
                                color = when {
                                    isVirtEnabled -> virtPurple.copy(alpha = 0.65f)
                                    !hasFullVipAccess -> proGold.copy(alpha = 0.28f)
                                    else -> Color.White.copy(alpha = 0.10f)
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
                                    horizontalArrangement = Arrangement.Center
                                ) {
                                    Text(
                                        text = "VIRTUALIZER",
                                        color = if (isVirtEnabled) Color.White else Color(0xFF94A3B8),
                                        fontSize = 10.5.sp,
                                        fontWeight = FontWeight.Black,
                                        letterSpacing = 0.7.sp
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    ProBadgePill(
                                        label = "PRO",
                                        goldColor = proGold,
                                        compact = true
                                    )
                                }

                                Spacer(modifier = Modifier.height(6.dp))

                                StudioHardwareToggle(
                                    checked = isVirtEnabled,
                                    onCheckedChange = { checked ->
                                        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                        if (!hasFullVipAccess) {
                                            showVipUnlockDialog = "3D Virtualizer"
                                        } else {
                                            isVirtEnabled = checked
                                            if (checked && virtVal == 0f) {
                                                virtVal = 55f
                                            }
                                        }
                                    },
                                    activeColor = virtPurple,
                                    activeDeepColor = Color(0xFF6B21A8),
                                    modifier = Modifier.testTag("switch_virtualizer")
                                )

                                Spacer(modifier = Modifier.height(10.dp))

                                StudioRotaryKnob(
                                    value = if (isVirtEnabled) virtVal.toInt() else 0,
                                    knobSize = knobSize,
                                    isOn = isVirtEnabled,
                                    activeColor = virtPurple,
                                    activeGlowColor = virtPurpleGlow,
                                    proGoldColor = proGold,
                                    isWholeKnobLocked = !hasFullVipAccess,
                                    onTurnOn = {
                                        if (hasFullVipAccess) {
                                            isVirtEnabled = true
                                            if (virtVal == 0f) virtVal = 55f
                                        }
                                    },
                                    onValueChange = { newVal ->
                                        if (!hasFullVipAccess) {
                                            if (showVipUnlockDialog == null) {
                                                showVipUnlockDialog = "3D Virtualizer"
                                            }
                                        } else {
                                            isVirtEnabled = true
                                            virtVal = newVal.toFloat()
                                        }
                                    },
                                    onLockedZoneTapped = {
                                        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                        showVipUnlockDialog = "3D Virtualizer"
                                    },
                                    modifier = Modifier.testTag("knob_virtualizer")
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    // ==========================================
                    // SECTION 1B: BASS PRESET CHIPS
                    // Normal • Deep • Extreme (PRO) • Club (PRO)
                    // ==========================================
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        BassPresetOption.entries.forEach { preset ->
                            val isSelected = isBassEnabled &&
                                activePresetName.equals(preset.label, ignoreCase = true)
                            val isLocked = preset.isProOnly && !hasFullVipAccess
                            val chipBg = when {
                                isSelected && preset.isProOnly -> proAmber.copy(alpha = 0.22f)
                                isSelected -> bassGreen.copy(alpha = 0.20f)
                                isLocked -> Color(0xFF1F2433)
                                else -> Color(0xFF1F2636)
                            }
                            val chipBorder = when {
                                isSelected && preset.isProOnly -> proGold
                                isSelected -> bassGreen
                                isLocked -> proGold.copy(alpha = 0.42f)
                                else -> Color.White.copy(alpha = 0.14f)
                            }

                            Surface(
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 40.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable {
                                        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                        if (isLocked) {
                                            showVipUnlockDialog = "${preset.label} Bass Preset"
                                        } else {
                                            isBassEnabled = true
                                            bassBoostVal = preset.bass.toFloat()
                                            activePresetName = preset.label
                                            if (preset.virtEnabled) {
                                                isVirtEnabled = true
                                                virtVal = preset.virt.toFloat()
                                            } else if (preset == BassPresetOption.NORMAL) {
                                                isVirtEnabled = false
                                            }
                                        }
                                    }
                                    .testTag("chip_bass_preset_${preset.label.lowercase()}"),
                                shape = RoundedCornerShape(12.dp),
                                color = chipBg,
                                border = BorderStroke(if (isSelected) 1.4.dp else 1.dp, chipBorder)
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 4.dp, vertical = 8.dp),
                                    horizontalArrangement = Arrangement.Center,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    if (preset.isProOnly) {
                                        Icon(
                                            imageVector = if (isLocked) Icons.Default.Lock else Icons.Default.WorkspacePremium,
                                            contentDescription = "PRO Preset",
                                            tint = proGold,
                                            modifier = Modifier.size(11.dp)
                                        )
                                        Spacer(modifier = Modifier.width(3.dp))
                                    }
                                    Text(
                                        text = preset.label,
                                        color = when {
                                            isSelected && preset.isProOnly -> proGold
                                            isSelected -> bassGreenGlow
                                            isLocked -> Color(0xFFFDE68A)
                                            else -> Color(0xFFE2E8F0)
                                        },
                                        fontSize = 11.sp,
                                        fontWeight = if (isSelected) FontWeight.ExtraBold else FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    // ==========================================
                    // SECTION 2: HORIZONTAL SOUND BALANCE SLIDER
                    // L ◄──●──► R with marked center
                    // ==========================================
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(18.dp),
                        color = Color(0xFF1F2636).copy(alpha = 0.85f),
                        border = BorderStroke(
                            1.dp,
                            if (isBalanceEnabled) balanceCyan.copy(alpha = 0.50f) else Color.White.copy(alpha = 0.10f)
                        )
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = "SOUND BALANCE",
                                        color = Color.White,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Black,
                                        letterSpacing = 0.9.sp
                                    )
                                    val balanceLabel = when {
                                        !isBalanceEnabled -> "Centered"
                                        abs(balancePan) < 3f -> "Center"
                                        balancePan < 0f -> "Left ${abs(balancePan).roundToInt()}%"
                                        else -> "Right ${balancePan.roundToInt()}%"
                                    }
                                    Text(
                                        text = balanceLabel,
                                        color = if (isBalanceEnabled) balanceCyan else Color(0xFF64748B),
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }

                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    if (isBalanceEnabled && abs(balancePan) >= 3f) {
                                        Text(
                                            text = "Reset",
                                            color = balanceCyan,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold,
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(8.dp))
                                                .clickable {
                                                    view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                                    balancePan = 0f
                                                }
                                                .padding(horizontal = 6.dp, vertical = 3.dp)
                                        )
                                    }
                                    StudioHardwareToggle(
                                        checked = isBalanceEnabled,
                                        onCheckedChange = { checked ->
                                            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                            isBalanceEnabled = checked
                                            if (!checked) {
                                                balancePan = 0f
                                            }
                                        },
                                        activeColor = balanceCyan,
                                        activeDeepColor = Color(0xFF0369A1),
                                        modifier = Modifier.testTag("switch_sound_balance")
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(10.dp))

                            // L ◄──●──► R Horizontal Balance Bar with Center Marker
                            HorizontalBalanceSlider(
                                pan = if (isBalanceEnabled) balancePan else 0f,
                                isOn = isBalanceEnabled,
                                activeColor = balanceCyan,
                                onPanChange = { newPan ->
                                    if (!isBalanceEnabled) isBalanceEnabled = true
                                    val prevBucket = (balancePan / 10f).roundToInt()
                                    val newBucket = (newPan / 10f).roundToInt()
                                    if (prevBucket != newBucket || (abs(newPan) < 1f && abs(balancePan) >= 1f)) {
                                        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                    }
                                    balancePan = newPan
                                },
                                modifier = Modifier.testTag("slider_sound_balance")
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    // Muted Tip Line
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.Headphones,
                            contentDescription = null,
                            tint = Color(0xFF64748B),
                            modifier = Modifier.size(13.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Use headphones for best bass & 3D spatial clarity",
                            color = Color(0xFF64748B),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    // Primary Brand Green Fully Rounded Done Button
                    Button(
                        onClick = onClose,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = bassGreen,
                            contentColor = Color.Black
                        ),
                        elevation = ButtonDefaults.buttonElevation(
                            defaultElevation = 6.dp,
                            pressedElevation = 2.dp
                        ),
                        shape = CircleShape,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .shadow(10.dp, CircleShape, ambientColor = bassGreen, spotColor = bassGreen)
                            .testTag("btn_done_music_bass")
                    ) {
                        Text(
                            text = "Done",
                            color = Color(0xFF052E16),
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 15.sp,
                            letterSpacing = 0.4.sp
                        )
                    }

                    Spacer(modifier = Modifier.height(6.dp))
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

    // VIP Unlock Dialog (Rewarded Ad for 24h OR Go PRO)
    showVipUnlockDialog?.let { featureName ->
        VipBassUnlockDialog(
            featureName = featureName,
            goldColor = proGold,
            greenColor = bassGreen,
            onDismiss = { showVipUnlockDialog = null },
            onWatchAdUnlock24h = {
                showVipUnlockDialog = null
                unlock24HoursViaAd(featureName)
            },
            onUpgradePro = {
                showVipUnlockDialog = null
                onClose()
                onOpenProUpgrade()
            }
        )
    }
}

@Composable
private fun ProBadgePill(
    label: String,
    goldColor: Color,
    compact: Boolean = false
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(goldColor.copy(alpha = 0.16f))
            .border(0.9.dp, goldColor.copy(alpha = 0.75f), RoundedCornerShape(6.dp))
            .padding(horizontal = if (compact) 4.dp else 6.dp, vertical = if (compact) 1.5.dp else 2.dp)
    ) {
        Icon(
            imageVector = Icons.Default.WorkspacePremium,
            contentDescription = null,
            tint = goldColor,
            modifier = Modifier.size(if (compact) 9.dp else 11.dp)
        )
        Spacer(modifier = Modifier.width(2.dp))
        Text(
            text = label,
            color = goldColor,
            fontSize = if (compact) 8.5.sp else 9.5.sp,
            fontWeight = FontWeight.ExtraBold,
            letterSpacing = 0.4.sp
        )
    }
}

/**
 * Tiny animated spectrum/bass waveform at the top of the panel
 */
@Composable
private fun LiveBassVisualizerBar(
    visualizerBytes: ByteArray,
    isPlaying: Boolean,
    isBassEnabled: Boolean,
    bassLevel: Int,
    isVirtEnabled: Boolean,
    bassColor: Color,
    virtColor: Color
) {
    val infiniteTransition = rememberInfiniteTransition(label = "bass_vis")
    val phase by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = (2f * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "bass_vis_phase"
    )

    val isEffectActive = isBassEnabled || isVirtEnabled
    val barCount = 28

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .height(34.dp),
        shape = RoundedCornerShape(10.dp),
        color = Color(0xFF0E121B),
        border = BorderStroke(
            1.dp,
            if (isEffectActive) bassColor.copy(alpha = 0.30f) else Color.White.copy(alpha = 0.08f)
        )
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 10.dp, vertical = 6.dp)
        ) {
            val w = size.width
            val h = size.height
            val centerY = h / 2f
            val step = w / barCount
            val barWidth = (step * 0.56f).coerceAtLeast(2.dp.toPx())

            val bassIntensity = if (isBassEnabled) (0.35f + (bassLevel / 100f) * 0.65f) else 0.16f

            for (i in 0 until barCount) {
                val sampleIdx = (i * visualizerBytes.size) / barCount
                val rawSample = visualizerBytes.getOrNull(sampleIdx)?.toInt() ?: 0
                val realAmp = (abs(rawSample) / 128f).coerceIn(0f, 1f)

                val synthWave = if (isPlaying) {
                    val bassFocusWeight = 1f - (i.toFloat() / barCount) * 0.35f
                    (0.28f + 0.52f * abs(sin(phase * (1.2f + (i % 4) * 0.25f) + i * 0.45f))) * bassIntensity * bassFocusWeight
                } else {
                    0.12f
                }

                val combined = (if (realAmp > 0.04f) (realAmp * 0.65f + synthWave * 0.35f) else synthWave)
                    .coerceIn(0.08f, 1f)

                val barH = (h * combined).coerceAtLeast(3.dp.toPx())
                val x = i * step + (step - barWidth) / 2f

                val barColor = when {
                    !isPlaying && !isEffectActive -> Color(0xFF334155)
                    isVirtEnabled && !isBassEnabled -> virtColor.copy(alpha = 0.45f + 0.55f * combined)
                    isVirtEnabled && i > barCount / 2 -> virtColor.copy(alpha = 0.5f + 0.5f * combined)
                    isBassEnabled -> bassColor.copy(alpha = 0.45f + 0.55f * combined)
                    else -> Color(0xFF475569)
                }

                drawRoundRect(
                    color = barColor,
                    topLeft = Offset(x, centerY - barH / 2f),
                    size = Size(barWidth, barH),
                    cornerRadius = CornerRadius(barWidth / 2f)
                )
            }
        }
    }
}

/**
 * Horizontal L ◄──●──► R Sound Balance Slider with marked center detent & haptic feedback
 */
@Composable
private fun HorizontalBalanceSlider(
    pan: Float, // -100f (Left) .. 0f (Center) .. +100f (Right)
    isOn: Boolean,
    activeColor: Color,
    onPanChange: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val currentOnPanChange by rememberUpdatedState(onPanChange)

    Column(modifier = modifier.fillMaxWidth()) {
        // L ◄──●──► R label guide row
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "L",
                color = if (isOn && pan < -3f) activeColor else Color(0xFF94A3B8),
                fontSize = 12.sp,
                fontWeight = FontWeight.Black
            )
            Text(
                text = "◄──●──►",
                color = if (isOn && abs(pan) < 3f) activeColor else Color(0xFF64748B),
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.sp
            )
            Text(
                text = "R",
                color = if (isOn && pan > 3f) activeColor else Color(0xFF94A3B8),
                fontSize = 12.sp,
                fontWeight = FontWeight.Black
            )
        }

        Spacer(modifier = Modifier.height(4.dp))

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .pointerInput(Unit) {
                    awaitEachGesture {
                        val down = awaitFirstDown(pass = PointerEventPass.Main)
                        down.consume()
                        val trackPad = 14.dp.toPx()
                        fun updateFromX(x: Float) {
                            val usable = (size.width - trackPad * 2).coerceAtLeast(1f)
                            val frac = ((x - trackPad) / usable).coerceIn(0f, 1f)
                            val rawPan = (frac * 200f) - 100f
                            // Subtle magnetic detent near center
                            val snapped = if (abs(rawPan) < 4.5f) 0f else rawPan
                            currentOnPanChange(snapped)
                        }
                        updateFromX(down.position.x)
                        while (true) {
                            val event = awaitPointerEvent(pass = PointerEventPass.Main)
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            if (!change.pressed) break
                            change.consume()
                            updateFromX(change.position.x)
                        }
                    }
                },
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val trackPad = 14.dp.toPx()
                val centerX = size.width / 2f
                val centerY = size.height / 2f
                val trackStart = trackPad
                val trackEnd = size.width - trackPad
                val usableWidth = (trackEnd - trackStart).coerceAtLeast(1f)
                val fraction = ((pan + 100f) / 200f).coerceIn(0f, 1f)
                val thumbX = trackStart + usableWidth * fraction

                // Recessed groove track
                drawLine(
                    color = Color(0xFF0B0E16),
                    start = Offset(trackStart, centerY),
                    end = Offset(trackEnd, centerY),
                    strokeWidth = 7.dp.toPx(),
                    cap = StrokeCap.Round
                )

                // Center detent tick marker
                drawLine(
                    color = if (isOn && abs(pan) < 3f) activeColor else Color.White.copy(alpha = 0.45f),
                    start = Offset(centerX, centerY - 9.dp.toPx()),
                    end = Offset(centerX, centerY + 9.dp.toPx()),
                    strokeWidth = 2.dp.toPx(),
                    cap = StrokeCap.Round
                )

                // Active glow fill from center toward L or R thumb
                if (isOn && abs(thumbX - centerX) > 2f) {
                    val fillStart = minOf(centerX, thumbX)
                    val fillEnd = maxOf(centerX, thumbX)
                    drawLine(
                        color = activeColor.copy(alpha = 0.35f),
                        start = Offset(fillStart, centerY),
                        end = Offset(fillEnd, centerY),
                        strokeWidth = 9.dp.toPx(),
                        cap = StrokeCap.Round
                    )
                    drawLine(
                        color = activeColor,
                        start = Offset(fillStart, centerY),
                        end = Offset(fillEnd, centerY),
                        strokeWidth = 4.5.dp.toPx(),
                        cap = StrokeCap.Round
                    )
                }

                // Thumb glow + metallic knob cap
                val thumbRadius = 11.dp.toPx()
                if (isOn) {
                    drawCircle(
                        color = activeColor.copy(alpha = 0.32f),
                        radius = thumbRadius + 5.dp.toPx(),
                        center = Offset(thumbX, centerY)
                    )
                }
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(Color(0xFFE2E8F0), Color(0xFF475569)),
                        center = Offset(thumbX, centerY),
                        radius = thumbRadius
                    ),
                    radius = thumbRadius,
                    center = Offset(thumbX, centerY)
                )
                drawCircle(
                    color = if (isOn) activeColor else Color(0xFF64748B),
                    radius = thumbRadius * 0.48f,
                    center = Offset(thumbX, centerY)
                )
            }
        }
    }
}

/**
 * Sleek Studio Hardware Toggle Switch
 */
@Composable
private fun StudioHardwareToggle(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    activeColor: Color,
    activeDeepColor: Color,
    modifier: Modifier = Modifier
) {
    val thumbOffset by animateFloatAsState(
        targetValue = if (checked) 20f else 0f,
        animationSpec = tween(durationMillis = 200, easing = FastOutSlowInEasing),
        label = "switch_thumb_anim"
    )

    Box(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .width(46.dp)
            .height(24.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(if (checked) activeColor.copy(alpha = 0.32f) else Color(0xFF0E121B))
            .border(1.3.dp, if (checked) activeColor else Color(0xFF334155), RoundedCornerShape(12.dp))
            .clickable { onCheckedChange(!checked) }
            .padding(horizontal = 3.dp),
        contentAlignment = Alignment.CenterStart
    ) {
        Box(
            modifier = Modifier
                .offset(x = thumbOffset.dp)
                .size(18.dp)
                .clip(CircleShape)
                .background(
                    Brush.radialGradient(
                        listOf(
                            if (checked) activeColor else Color(0xFF94A3B8),
                            if (checked) activeDeepColor else Color(0xFF475569)
                        )
                    )
                )
                .border(1.dp, Color.White.copy(alpha = 0.4f), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .size(4.5.dp)
                    .clip(CircleShape)
                    .background(Color.White)
            )
        }
    }
}

/**
 * Pro Metallic Rotary Knob with:
 * - Glowing gradient arc when ON, dim grey when OFF
 * - Thin glowing border on active knob body
 * - Percentage value displayed right in the center cap (e.g. "65%", "0%")
 * - Optional locked Gold Zone from freeLimitPercent..100%
 * - Hardware clock-tick haptic feedback on each step
 */
@Composable
private fun StudioRotaryKnob(
    value: Int,
    knobSize: Dp,
    isOn: Boolean,
    activeColor: Color,
    activeGlowColor: Color,
    proGoldColor: Color,
    freeLimitPercent: Int? = null,
    isWholeKnobLocked: Boolean = false,
    onTurnOn: (() -> Unit)? = null,
    onValueChange: (Int) -> Unit,
    onLockedZoneTapped: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val view = LocalView.current
    val currentValue by rememberUpdatedState(value)
    val currentOnValueChange by rememberUpdatedState(onValueChange)
    val currentOnTurnOn by rememberUpdatedState(onTurnOn)
    val currentOnLockedZoneTapped by rememberUpdatedState(onLockedZoneTapped)

    Box(
        modifier = modifier
            .size(knobSize)
            .pointerInput(isWholeKnobLocked, freeLimitPercent) {
                awaitEachGesture {
                    val down = awaitFirstDown(pass = PointerEventPass.Main, requireUnconsumed = true)
                    val activePointerId = down.id
                    down.consume()

                    val centerX = size.width / 2f
                    val centerY = size.height / 2f
                    val rxDown = down.position.x - centerX
                    val ryDown = down.position.y - centerY
                    val outerRingHitDist = size.width * 0.34f

                    // Check if user tapped directly on the locked 50-100% right/bottom-right gold arc
                    if (isWholeKnobLocked) {
                        currentOnLockedZoneTapped?.invoke()
                        return@awaitEachGesture
                    }
                    if (freeLimitPercent != null && hypot(rxDown, ryDown) >= outerRingHitDist) {
                        var deg = Math.toDegrees(kotlin.math.atan2(ryDown.toDouble(), rxDown.toDouble())).toFloat()
                        if (deg < 135f) deg += 360f
                        val tappedFrac = ((deg - 135f) / 270f).coerceIn(0f, 1f)
                        if (tappedFrac * 100f > freeLimitPercent && deg <= 415f) {
                            currentOnLockedZoneTapped?.invoke()
                            return@awaitEachGesture
                        }
                    }

                    currentOnTurnOn?.invoke()
                    val knobRadiusPx = (size.width / 2f - 5.dp.toPx()) * 0.72f
                    var lastPos = down.position
                    var accum = currentValue.toFloat()
                    var lastHapticStep = (currentValue / 5)

                    try {
                        while (true) {
                            val event = awaitPointerEvent(pass = PointerEventPass.Main)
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
                            val circularDelta = (tangentialDelta / (2 * Math.PI.toFloat() * dist.coerceAtLeast(knobRadiusPx * 0.5f))) * (360f / 270f) * 100f * 1.5f
                            val verticalScrollDelta = (-dy / (size.height * 1.4f)) * 100f

                            val delta = if (abs(dy) > abs(dx) * 1.25f && abs(dy) >= 1.5f) {
                                verticalScrollDelta
                            } else if (abs(circularDelta) >= 0.15f) {
                                circularDelta
                            } else {
                                verticalScrollDelta
                            }

                            accum = (accum + delta).coerceIn(0f, 100f)
                            val rounded = accum.roundToInt()

                            val stepBucket = rounded / 5
                            if (stepBucket != lastHapticStep) {
                                lastHapticStep = stepBucket
                                view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                            }

                            if (freeLimitPercent != null && rounded > freeLimitPercent) {
                                accum = freeLimitPercent.toFloat()
                                currentOnValueChange(rounded)
                                break
                            } else {
                                currentOnValueChange(rounded)
                            }
                            lastPos = currPos
                        }
                    } catch (_: Throwable) {}
                }
            },
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val center = Offset(size.width / 2f, size.height / 2f)
            val outerRadius = size.width / 2f - 5.dp.toPx()
            val knobRadius = outerRadius * 0.72f
            val startAngle = 135f
            val sweepAngle = 270f
            val currentFraction = (currentValue / 100f).coerceIn(0f, 1f)

            // 1. Background Inactive Arc Track (Dim Grey)
            drawArc(
                color = Color(0xFF334155).copy(alpha = 0.55f),
                startAngle = startAngle,
                sweepAngle = sweepAngle,
                useCenter = false,
                topLeft = Offset(center.x - outerRadius, center.y - outerRadius),
                size = Size(outerRadius * 2, outerRadius * 2),
                style = Stroke(width = 4.5.dp.toPx(), cap = StrokeCap.Round)
            )

            // 1B. Locked Gold PRO Zone on Arc (e.g. 50%..100%)
            if (freeLimitPercent != null && freeLimitPercent < 100) {
                val freeFrac = freeLimitPercent / 100f
                val lockStart = startAngle + sweepAngle * freeFrac
                val lockSweep = sweepAngle * (1f - freeFrac)
                drawArc(
                    color = proGoldColor.copy(alpha = 0.16f),
                    startAngle = lockStart,
                    sweepAngle = lockSweep,
                    useCenter = false,
                    topLeft = Offset(center.x - outerRadius, center.y - outerRadius),
                    size = Size(outerRadius * 2, outerRadius * 2),
                    style = Stroke(width = 8.dp.toPx(), cap = StrokeCap.Round)
                )
                drawArc(
                    color = proGoldColor.copy(alpha = 0.65f),
                    startAngle = lockStart,
                    sweepAngle = lockSweep,
                    useCenter = false,
                    topLeft = Offset(center.x - outerRadius, center.y - outerRadius),
                    size = Size(outerRadius * 2, outerRadius * 2),
                    style = Stroke(width = 3.5.dp.toPx(), cap = StrokeCap.Round)
                )
            }

            // 2. Active Glowing Gradient Arc when ON
            if (currentFraction > 0.005f && isOn) {
                drawArc(
                    color = activeColor.copy(alpha = 0.34f),
                    startAngle = startAngle,
                    sweepAngle = sweepAngle * currentFraction,
                    useCenter = false,
                    topLeft = Offset(center.x - outerRadius, center.y - outerRadius),
                    size = Size(outerRadius * 2, outerRadius * 2),
                    style = Stroke(width = 10.dp.toPx(), cap = StrokeCap.Round)
                )
                drawArc(
                    brush = Brush.sweepGradient(
                        colorStops = arrayOf(
                            0.0f to activeColor,
                            0.45f to activeGlowColor,
                            0.85f to activeColor,
                            1.0f to activeGlowColor
                        ),
                        center = center
                    ),
                    startAngle = startAngle,
                    sweepAngle = sweepAngle * currentFraction,
                    useCenter = false,
                    topLeft = Offset(center.x - outerRadius, center.y - outerRadius),
                    size = Size(outerRadius * 2, outerRadius * 2),
                    style = Stroke(width = 5.dp.toPx(), cap = StrokeCap.Round)
                )
            }

            // 3. Tick Marks Around Perimeter
            val tickCount = 20
            for (i in 0..tickCount) {
                val frac = i.toFloat() / tickCount
                val tAngle = startAngle + frac * sweepAngle
                val tRad = Math.toRadians(tAngle.toDouble())
                val r1 = outerRadius + 1.5.dp.toPx()
                val r2 = outerRadius + 4.5.dp.toPx()
                val p1 = Offset((center.x + r1 * cos(tRad)).toFloat(), (center.y + r1 * sin(tRad)).toFloat())
                val p2 = Offset((center.x + r2 * cos(tRad)).toFloat(), (center.y + r2 * sin(tRad)).toFloat())
                val isPastActive = frac <= currentFraction && isOn
                val isGoldZone = freeLimitPercent != null && frac > (freeLimitPercent / 100f)
                drawLine(
                    color = when {
                        isPastActive -> activeGlowColor.copy(alpha = 0.9f)
                        isGoldZone -> proGoldColor.copy(alpha = 0.55f)
                        else -> Color(0xFF475569).copy(alpha = 0.55f)
                    },
                    start = p1,
                    end = p2,
                    strokeWidth = 1.3.dp.toPx()
                )
            }

            // 4. Metallic Dial Body with Thin Glowing Border when Active
            if (isOn) {
                drawCircle(
                    color = activeColor.copy(alpha = 0.22f),
                    radius = knobRadius + 5.dp.toPx(),
                    center = center
                )
            }
            drawCircle(
                color = Color.Black.copy(alpha = 0.65f),
                radius = knobRadius + 2.dp.toPx(),
                center = center
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        Color(0xFF475569),
                        Color(0xFF1E293B),
                        Color(0xFF0F172A)
                    ),
                    center = center,
                    radius = knobRadius
                ),
                radius = knobRadius,
                center = center
            )

            // Active thin glowing rim border (or dim grey when OFF)
            drawCircle(
                color = when {
                    isOn -> activeGlowColor.copy(alpha = 0.85f)
                    isWholeKnobLocked -> proGoldColor.copy(alpha = 0.35f)
                    else -> Color(0xFF475569).copy(alpha = 0.65f)
                },
                radius = knobRadius,
                center = center,
                style = Stroke(width = if (isOn) 1.8.dp.toPx() else 1.3.dp.toPx())
            )

            // 5. Radial Pointer Notch along outer face (starts outside center readout cap)
            val pointerAngleDeg = startAngle + sweepAngle * currentFraction
            val pointerRad = Math.toRadians(pointerAngleDeg.toDouble())
            val n1 = knobRadius * 0.58f
            val n2 = knobRadius * 0.90f
            val notchStart = Offset((center.x + n1 * cos(pointerRad)).toFloat(), (center.y + n1 * sin(pointerRad)).toFloat())
            val notchEnd = Offset((center.x + n2 * cos(pointerRad)).toFloat(), (center.y + n2 * sin(pointerRad)).toFloat())

            if (isOn) {
                drawLine(
                    color = activeColor.copy(alpha = 0.55f),
                    start = notchStart,
                    end = notchEnd,
                    strokeWidth = 5.dp.toPx(),
                    cap = StrokeCap.Round
                )
            }
            drawLine(
                color = if (isOn) Color.White else Color(0xFF64748B),
                start = notchStart,
                end = notchEnd,
                strokeWidth = 2.6.dp.toPx(),
                cap = StrokeCap.Round
            )

            // 6. Center Readout Medallion Cap
            val capRadius = knobRadius * 0.50f
            drawCircle(
                color = Color(0xFF0B0F19),
                radius = capRadius,
                center = center
            )
            drawCircle(
                color = when {
                    isOn -> activeColor.copy(alpha = 0.65f)
                    isWholeKnobLocked -> proGoldColor.copy(alpha = 0.40f)
                    else -> Color(0xFF334155)
                },
                radius = capRadius,
                center = center,
                style = Stroke(width = 1.dp.toPx())
            )
        }

        // Center Percentage Text (right in the middle of the knob)
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            if (isWholeKnobLocked) {
                Icon(
                    imageVector = Icons.Default.Lock,
                    contentDescription = "PRO Locked",
                    tint = proGoldColor,
                    modifier = Modifier.size(13.dp)
                )
            }
            Text(
                text = if (!isOn) "0%" else if (value >= 100) "100%" else "$value%",
                color = when {
                    isOn -> activeGlowColor
                    isWholeKnobLocked -> proGoldColor.copy(alpha = 0.85f)
                    else -> Color(0xFF64748B)
                },
                fontSize = 12.sp,
                fontWeight = FontWeight.ExtraBold,
                textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
private fun VipBassUnlockDialog(
    featureName: String,
    goldColor: Color,
    greenColor: Color,
    onDismiss: () -> Unit,
    onWatchAdUnlock24h: () -> Unit,
    onUpgradePro: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFF171C28),
        shape = RoundedCornerShape(22.dp),
        icon = {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(goldColor.copy(alpha = 0.16f))
                    .border(1.2.dp, goldColor.copy(alpha = 0.65f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.WorkspacePremium,
                    contentDescription = null,
                    tint = goldColor,
                    modifier = Modifier.size(26.dp)
                )
            }
        },
        title = {
            Text(
                text = "Unlock $featureName",
                color = Color.White,
                fontSize = 17.sp,
                fontWeight = FontWeight.ExtraBold,
                textAlign = TextAlign.Center
            )
        },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = "Watch a short video ad to unlock Full Bass (50%–100%), Virtualizer, and Club presets for 24 hours—or go PRO forever.",
                    color = Color(0xFFCBD5E1),
                    fontSize = 12.5.sp,
                    textAlign = TextAlign.Center,
                    lineHeight = 18.sp
                )

                Button(
                    onClick = onWatchAdUnlock24h,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = greenColor,
                        contentColor = Color.Black
                    ),
                    shape = CircleShape,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("btn_watch_ad_unlock_bass")
                ) {
                    Icon(
                        imageVector = Icons.Default.PlayCircle,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Watch Ad • Free 24h",
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 13.sp
                    )
                }

                OutlinedButton(
                    onClick = onUpgradePro,
                    border = BorderStroke(1.2.dp, goldColor),
                    shape = CircleShape,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("btn_go_pro_from_bass")
                ) {
                    Icon(
                        imageVector = Icons.Default.WorkspacePremium,
                        contentDescription = null,
                        tint = goldColor,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "GO PRO • Forever",
                        color = goldColor,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 13.sp
                    )
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Keep 50% Free", color = Color(0xFF94A3B8), fontSize = 12.sp)
            }
        }
    )
}

/**
 * Backward compatibility alias so callers can reference BeatInstrumentalDialog
 */
@Composable
fun BeatInstrumentalDialog(
    isOpen: Boolean,
    onClose: () -> Unit,
    track: Track?,
    theme: ThemeConfig,
    playbackManager: PlaybackManager? = null,
    repository: MusicRepository? = null,
    isPro: Boolean = false,
    admobEnabled: Boolean = true,
    rewardedAdUnitId: String = PRODUCTION_REWARDED_UNIT_ID,
    onOpenProUpgrade: () -> Unit = {},
    onConversionFinished: () -> Unit = {}
) {
    MusicBassDialog(
        isOpen = isOpen,
        onClose = onClose,
        track = track,
        theme = theme,
        playbackManager = playbackManager,
        repository = repository,
        isPro = isPro,
        admobEnabled = admobEnabled,
        rewardedAdUnitId = rewardedAdUnitId,
        onOpenProUpgrade = onOpenProUpgrade,
        onConversionFinished = onConversionFinished
    )
}
