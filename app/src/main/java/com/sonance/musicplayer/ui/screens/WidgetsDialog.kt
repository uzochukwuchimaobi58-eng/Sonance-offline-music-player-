package com.sonance.musicplayer.ui.screens

import android.app.Activity
import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.ContextWrapper
import android.os.Build
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import coil.compose.AsyncImage
import com.sonance.musicplayer.MusicApplication
import com.sonance.musicplayer.R
import com.sonance.musicplayer.model.RepeatMode
import com.sonance.musicplayer.model.ThemeConfig
import com.sonance.musicplayer.model.Track
import com.sonance.musicplayer.ui.components.PRODUCTION_REWARDED_UNIT_ID
import com.sonance.musicplayer.ui.components.RewardedAdController
import com.sonance.musicplayer.widget.SonanceMusicWidgetProvider
import com.sonance.musicplayer.widget.WidgetStyleId
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

@Composable
fun WidgetsDialog(
    isOpen: Boolean,
    onClose: () -> Unit,
    currentTrack: Track?,
    isPlaying: Boolean,
    currentPosMs: Long,
    durationMs: Long,
    isShuffle: Boolean,
    repeatMode: RepeatMode,
    onTogglePlay: () -> Unit,
    onPrev: () -> Unit,
    onNext: () -> Unit,
    onToggleFavorite: (String) -> Unit,
    onToggleShuffle: () -> Unit,
    onToggleRepeat: () -> Unit,
    onOpenEqualizer: () -> Unit,
    onOpenLyrics: () -> Unit,
    theme: ThemeConfig,
    customWallpaperUri: String? = null,
    isPro: Boolean = false,
    admobEnabled: Boolean = true,
    onOpenProUpgrade: () -> Unit = {},
    unlockedWidgetIds: Set<String> = emptySet(),
    onUnlockWidgetByAd: (WidgetStyleId) -> Unit = {},
    rewardedAdUnitId: String = PRODUCTION_REWARDED_UNIT_ID,
    monthlyPriceLabel: String = "$0.65"
) {
    if (!isOpen) return

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val lifecycleOwner = LocalLifecycleOwner.current
    val goldColor = Color(0xFFFFD700)

    var selectedFilter by remember { mutableStateOf("All") }
    var pinnedCounts by remember { mutableStateOf(SonanceMusicWidgetProvider.getPinnedCounts(context)) }
    var pendingUnlockWidget by remember { mutableStateOf<WidgetStyleId?>(null) }

    val isAdsReady by MusicApplication.isAdsInitialized.collectAsState()
    LaunchedEffect(isOpen, isPro, admobEnabled, isAdsReady) {
        if (isOpen && !isPro && admobEnabled && isAdsReady && !RewardedAdController.hasReachedSessionAdLimit()) {
            RewardedAdController.loadRewardedAd(context.applicationContext, rewardedAdUnitId)
        }
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                pinnedCounts = SonanceMusicWidgetProvider.getPinnedCounts(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val totalWidgetsCount = WidgetStyleId.entries.size
    val proWidgetsCount = WidgetStyleId.entries.count { it.isProOnly }
    val freeWidgetsCount = totalWidgetsCount - proWidgetsCount
    val totalPinned = pinnedCounts.values.sum()
    val displayedWidgets = remember(selectedFilter) {
        when (selectedFilter) {
            "PRO" -> WidgetStyleId.entries.filter { it.isProOnly }
            "4×2" -> WidgetStyleId.entries.filter { it.gridSize == "4×2" }
            "4×1" -> WidgetStyleId.entries.filter { it.gridSize == "4×1" }
            "2×2" -> WidgetStyleId.entries.filter { it.gridSize == "2×2" }
            else -> WidgetStyleId.entries
        }
    }

    fun pinWidgetToHome(style: WidgetStyleId) {
        val manager = AppWidgetManager.getInstance(context)
        val supported = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            manager.isRequestPinAppWidgetSupported
        val requested = if (supported) {
            SonanceMusicWidgetProvider.requestPinWidget(context, style)
        } else false

        if (requested) {
            Toast.makeText(
                context,
                "Confirm adding ${style.title} to your home screen",
                Toast.LENGTH_SHORT
            ).show()
            scope.launch {
                delay(1200)
                pinnedCounts = SonanceMusicWidgetProvider.getPinnedCounts(context)
            }
        } else {
            Toast.makeText(
                context,
                "Long-press Home screen → Widgets → Music Player → ${style.title}",
                Toast.LENGTH_LONG
            ).show()
        }
    }

    val safeDuration = durationMs.takeIf { it > 0L } ?: (currentTrack?.duration?.times(1000L) ?: 0L)
    val progressFrac = if (safeDuration > 0L) {
        (currentPosMs.toFloat() / safeDuration.toFloat()).coerceIn(0f, 1f)
    } else 0.35f

    Dialog(
        onDismissRequest = onClose,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xFF0A0C12))
        ) {
            if (customWallpaperUri != null) {
                AsyncImage(
                    model = customWallpaperUri,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.72f))
                )
            } else if (theme.coverDrawableRes != null) {
                Image(
                    painter = painterResource(id = theme.coverDrawableRes),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.72f))
                )
            }

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
            ) {
                // Header (weighted title so the trailing badge never crushes vertically)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        IconButton(
                            onClick = onClose,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("btn_widgets_back")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "Back",
                                tint = Color.White
                            )
                        }
                        Spacer(modifier = Modifier.width(2.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Home Screen Widgets",
                                color = Color.White,
                                fontSize = 18.sp,
                                fontWeight = FontWeight.ExtraBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = when {
                                    totalPinned > 0 -> "$totalPinned active • $freeWidgetsCount Free + $proWidgetsCount PRO"
                                    isPro -> "All $totalWidgetsCount studio widgets unlocked (PRO)"
                                    else -> "$freeWidgetsCount Free + $proWidgetsCount PRO • Watch ad 24h or Go PRO"
                                },
                                color = if (isPro) goldColor else Color(0xFF94A3B8),
                                fontSize = 11.5.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Spacer(modifier = Modifier.width(8.dp))

                    if (!isPro) {
                        Surface(
                            onClick = {
                                onClose()
                                onOpenProUpgrade()
                            },
                            shape = CircleShape,
                            color = goldColor.copy(alpha = 0.16f),
                            border = BorderStroke(1.dp, goldColor.copy(alpha = 0.7f)),
                            modifier = Modifier
                                .padding(end = 4.dp)
                                .heightIn(min = 36.dp)
                                .testTag("btn_widgets_go_pro")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.WorkspacePremium,
                                    contentDescription = "PRO",
                                    tint = goldColor,
                                    modifier = Modifier.size(14.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = "PRO",
                                    color = goldColor,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                    } else {
                        Surface(
                            shape = CircleShape,
                            color = goldColor.copy(alpha = 0.18f),
                            border = BorderStroke(1.dp, goldColor.copy(alpha = 0.55f)),
                            modifier = Modifier
                                .padding(end = 4.dp)
                                .widthIn(min = 74.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.WorkspacePremium,
                                    contentDescription = null,
                                    tint = goldColor,
                                    modifier = Modifier.size(14.dp)
                                )
                                Spacer(modifier = Modifier.width(5.dp))
                                Text(
                                    text = "$totalWidgetsCount PRO",
                                    color = goldColor,
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                    }
                }

                // Filter Chips
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(
                        "All" to "All ($totalWidgetsCount)",
                        "PRO" to "PRO ($proWidgetsCount)",
                        "4×2" to "4×2 Full",
                        "4×1" to "4×1 Bar",
                        "2×2" to "2×2 Compact"
                    ).forEach { (key, label) ->
                        val active = selectedFilter == key
                        val chipAccent = if (key == "PRO") goldColor else theme.accentColor
                        FilterChip(
                            selected = active,
                            onClick = { selectedFilter = key },
                            label = {
                                Text(
                                    text = label,
                                    fontSize = 12.sp,
                                    fontWeight = if (active) FontWeight.Bold else FontWeight.Medium
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = chipAccent.copy(alpha = 0.24f),
                                selectedLabelColor = Color.White,
                                containerColor = Color(0xFF151923),
                                labelColor = if (key == "PRO") goldColor else Color(0xFF94A3B8)
                            ),
                            border = FilterChipDefaults.filterChipBorder(
                                enabled = true,
                                selected = active,
                                borderColor = if (key == "PRO") goldColor.copy(alpha = 0.35f) else Color.White.copy(alpha = 0.12f),
                                selectedBorderColor = chipAccent
                            ),
                            modifier = Modifier.testTag("chip_widget_filter_$key")
                        )
                    }
                }

                // Scrollable List of 15 Widgets (10 Free + 5 PRO)
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 620.dp)
                        .align(Alignment.CenterHorizontally)
                        .weight(1f),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    items(displayedWidgets, key = { it.id }) { style ->
                        val activeCount = pinnedCounts[style] ?: 0
                        val isTrialUnlocked = style.isProOnly && !isPro && unlockedWidgetIds.contains(style.id)
                        val isLocked = style.isProOnly && !isPro && !isTrialUnlocked
                        WidgetGalleryCard(
                            style = style,
                            pinnedCount = activeCount,
                            isLocked = isLocked,
                            isTrialUnlocked = isTrialUnlocked,
                            track = currentTrack,
                            isPlaying = isPlaying,
                            progressFrac = progressFrac,
                            isShuffle = isShuffle,
                            repeatMode = repeatMode,
                            onTogglePlay = onTogglePlay,
                            onPrev = onPrev,
                            onNext = onNext,
                            onToggleFavorite = {
                                currentTrack?.id?.let { onToggleFavorite(it) }
                            },
                            onToggleShuffle = onToggleShuffle,
                            onToggleRepeat = onToggleRepeat,
                            onOpenEqualizer = {
                                onClose()
                                onOpenEqualizer()
                            },
                            onOpenLyrics = {
                                onClose()
                                onOpenLyrics()
                            },
                            onAddToHome = {
                                if (isLocked) {
                                    pendingUnlockWidget = style
                                } else {
                                    pinWidgetToHome(style)
                                }
                            }
                        )
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))
            }

            val targetStyle = pendingUnlockWidget
            if (targetStyle != null) {
                val targetAccent = Color(targetStyle.accentHex)
                AlertDialog(
                    onDismissRequest = { pendingUnlockWidget = null },
                    containerColor = Color(0xFF151923),
                    title = {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(targetAccent.copy(alpha = 0.16f))
                                    .border(1.dp, goldColor.copy(alpha = 0.7f), RoundedCornerShape(12.dp)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.WorkspacePremium,
                                    contentDescription = targetStyle.title,
                                    tint = goldColor,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                            Column {
                                Text(
                                    text = targetStyle.title,
                                    color = Color.White,
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "${targetStyle.gridSize} PRO Widget • Try 24h free or unlock forever",
                                    color = goldColor,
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
                                            Toast.makeText(
                                                context,
                                                RewardedAdController.unavailableMessage(),
                                                Toast.LENGTH_SHORT
                                            ).show()
                                            return@Button
                                        }
                                        RewardedAdController.showRewardedAd(
                                            activity = activity,
                                            adUnitId = rewardedAdUnitId,
                                            onUserEarnedReward = {
                                                onUnlockWidgetByAd(targetStyle)
                                                pendingUnlockWidget = null
                                                Toast.makeText(
                                                    context,
                                                    "${targetStyle.title} unlocked for 24 hours!",
                                                    Toast.LENGTH_SHORT
                                                ).show()
                                                pinWidgetToHome(targetStyle)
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
                                        .testTag("btn_watch_ad_widget_unlock"),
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
                                        text = "Watch Short Ad • Unlock 24h Free",
                                        color = Color.White,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 13.sp
                                    )
                                }
                            }

                            OutlinedButton(
                                onClick = {
                                    pendingUnlockWidget = null
                                    onClose()
                                    onOpenProUpgrade()
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .testTag("btn_pro_widget_upgrade_choice"),
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.2.dp, goldColor)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.WorkspacePremium,
                                    contentDescription = null,
                                    tint = goldColor,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "Go PRO Forever • From $monthlyPriceLabel/mo",
                                    color = goldColor,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.sp
                                )
                            }
                        }
                    },
                    confirmButton = {},
                    dismissButton = {
                        TextButton(onClick = { pendingUnlockWidget = null }) {
                            Text("Not Now", color = Color.White.copy(alpha = 0.7f))
                        }
                    }
                )
            }
        }
    }
}

@Composable
private fun WidgetGalleryCard(
    style: WidgetStyleId,
    pinnedCount: Int,
    isLocked: Boolean,
    isTrialUnlocked: Boolean,
    track: Track?,
    isPlaying: Boolean,
    progressFrac: Float,
    isShuffle: Boolean,
    repeatMode: RepeatMode,
    onTogglePlay: () -> Unit,
    onPrev: () -> Unit,
    onNext: () -> Unit,
    onToggleFavorite: () -> Unit,
    onToggleShuffle: () -> Unit,
    onToggleRepeat: () -> Unit,
    onOpenEqualizer: () -> Unit,
    onOpenLyrics: () -> Unit,
    onAddToHome: () -> Unit
) {
    val accent = Color(style.accentHex)
    val goldColor = Color(0xFFFFD700)

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = Color(0xFF131722).copy(alpha = 0.92f),
        border = BorderStroke(
            1.dp,
            when {
                pinnedCount > 0 -> accent.copy(alpha = 0.55f)
                style.isProOnly -> goldColor.copy(alpha = 0.35f)
                else -> Color.White.copy(alpha = 0.10f)
            }
        ),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("widget_card_${style.id}")
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = style.title,
                            color = Color.White,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = Color.White.copy(alpha = 0.08f)
                        ) {
                            Text(
                                text = style.gridSize,
                                color = Color(0xFFCBD5E1),
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                softWrap = false,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(6.dp))
                        if (style.isProOnly) {
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = if (isTrialUnlocked) {
                                    Color(0xFF22C55E).copy(alpha = 0.22f)
                                } else {
                                    goldColor.copy(alpha = 0.22f)
                                },
                                border = BorderStroke(
                                    0.8.dp,
                                    if (isTrialUnlocked) Color(0xFF4ADE80).copy(alpha = 0.55f) else goldColor.copy(alpha = 0.65f)
                                )
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                ) {
                                    if (!isTrialUnlocked) {
                                        Icon(
                                            imageVector = Icons.Default.WorkspacePremium,
                                            contentDescription = "PRO",
                                            tint = goldColor,
                                            modifier = Modifier.size(10.dp)
                                        )
                                        Spacer(modifier = Modifier.width(3.dp))
                                    }
                                    Text(
                                        text = if (isTrialUnlocked) "24H PASS" else "PRO",
                                        color = if (isTrialUnlocked) Color(0xFF4ADE80) else goldColor,
                                        fontSize = 9.5.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                }
                            }
                        } else {
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = Color(0xFF38BDF8).copy(alpha = 0.14f)
                            ) {
                                Text(
                                    text = "FREE",
                                    color = Color(0xFF7DD3FC),
                                    fontSize = 9.5.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    maxLines = 1,
                                    softWrap = false,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                        if (pinnedCount > 0) {
                            Spacer(modifier = Modifier.width(6.dp))
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = Color(0xFF22C55E).copy(alpha = 0.2f)
                            ) {
                                Text(
                                    text = "ACTIVE ($pinnedCount)",
                                    color = Color(0xFF4ADE80),
                                    fontSize = 9.5.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    maxLines = 1,
                                    softWrap = false,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = style.description,
                        color = Color(0xFF94A3B8),
                        fontSize = 11.5.sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Interactive Live Widget Preview
            Box(
                modifier = Modifier.fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                WidgetLivePreview(
                    style = style,
                    track = track,
                    isPlaying = isPlaying,
                    progressFrac = progressFrac,
                    isShuffle = isShuffle,
                    repeatMode = repeatMode,
                    onTogglePlay = onTogglePlay,
                    onPrev = onPrev,
                    onNext = onNext,
                    onToggleFavorite = onToggleFavorite,
                    onToggleShuffle = onToggleShuffle,
                    onToggleRepeat = onToggleRepeat,
                    onOpenEqualizer = onOpenEqualizer,
                    onOpenLyrics = onOpenLyrics
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            Button(
                onClick = onAddToHome,
                colors = ButtonDefaults.buttonColors(
                    containerColor = when {
                        isLocked -> goldColor
                        style == WidgetStyleId.MINIMAL_LIGHT -> Color(0xFF38BDF8)
                        else -> accent
                    },
                    contentColor = when {
                        isLocked -> Color(0xFF1F1606)
                        style.isDarkPlayIcon || style == WidgetStyleId.MINIMAL_LIGHT || style == WidgetStyleId.VINYL_TURNTABLE || style == WidgetStyleId.SQUARE_MINI || style == WidgetStyleId.ROYAL_RUBY_VINYL -> Color.Black
                        else -> Color.White
                    }
                ),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("btn_add_widget_${style.id}")
            ) {
                Icon(
                    imageVector = if (isLocked) Icons.Default.LockOpen else Icons.Default.AddToHomeScreen,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = when {
                        isLocked -> "Unlock PRO Widget (Ad or PRO)"
                        pinnedCount > 0 -> "Add Another to Home Screen"
                        else -> "Add to Home Screen"
                    },
                    fontSize = 13.sp,
                    fontWeight = FontWeight.ExtraBold
                )
            }
        }
    }
}

@Composable
private fun WidgetLivePreview(
    style: WidgetStyleId,
    track: Track?,
    isPlaying: Boolean,
    progressFrac: Float,
    isShuffle: Boolean,
    repeatMode: RepeatMode,
    onTogglePlay: () -> Unit,
    onPrev: () -> Unit,
    onNext: () -> Unit,
    onToggleFavorite: () -> Unit,
    onToggleShuffle: () -> Unit,
    onToggleRepeat: () -> Unit,
    onOpenEqualizer: () -> Unit,
    onOpenLyrics: () -> Unit
) {
    val songTitle = track?.title?.takeIf { it.isNotBlank() } ?: "Tap to play music"
    val songArtist = track?.artist?.takeIf { it.isNotBlank() && it != "<unknown>" } ?: "Offline Hi-Fi & Equalizer"
    val isFav = track?.isFavorite ?: false
    val accent = Color(style.accentHex)

    when (style) {
        WidgetStyleId.CLASSIC_PILL,
        WidgetStyleId.MINIMAL_LIGHT,
        WidgetStyleId.WAVEFORM_STRIP,
        WidgetStyleId.AURORA_GLASS_BAR -> {
            val bgBrush = when (style) {
                WidgetStyleId.MINIMAL_LIGHT -> Brush.linearGradient(listOf(Color(0xFFF8FAFC), Color(0xFFF1F5F9)))
                WidgetStyleId.WAVEFORM_STRIP -> Brush.horizontalGradient(listOf(Color(0xFF071A14), Color(0xFF0A0F14)))
                WidgetStyleId.AURORA_GLASS_BAR -> Brush.horizontalGradient(listOf(Color(0xFF081D24), Color(0xFF0D2238), Color(0xFF1B1436)))
                else -> Brush.linearGradient(listOf(Color(0xFF151924), Color(0xFF0C0E15)))
            }
            val borderColor = when (style) {
                WidgetStyleId.MINIMAL_LIGHT -> Color(0x330F172A)
                WidgetStyleId.WAVEFORM_STRIP -> Color(0x8010B981)
                WidgetStyleId.AURORA_GLASS_BAR -> Color(0x882DD4BF)
                else -> Color.White.copy(alpha = 0.18f)
            }
            val titleColor = if (style.isLightTheme) Color(0xFF0F172A) else Color.White
            val subColor = when (style) {
                WidgetStyleId.MINIMAL_LIGHT -> Color(0xFF475569)
                WidgetStyleId.WAVEFORM_STRIP -> Color(0xFFA7F3D0)
                WidgetStyleId.AURORA_GLASS_BAR -> Color(0xFF99F6E4)
                else -> Color(0xFF94A3B8)
            }
            val playBg = when (style) {
                WidgetStyleId.MINIMAL_LIGHT -> Color(0xFF0F172A)
                WidgetStyleId.WAVEFORM_STRIP -> Color(0xFF22C55E)
                WidgetStyleId.AURORA_GLASS_BAR -> Color(0xFF2DD4BF)
                else -> Color(0xFF00A3FF)
            }
            val playFg = if (style == WidgetStyleId.MINIMAL_LIGHT) Color.White else Color(0xFF09090B)
            val cornerShape = RoundedCornerShape(if (style == WidgetStyleId.AURORA_GLASS_BAR) 26.dp else 20.dp)

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(cornerShape)
                    .background(bgBrush)
                    .border(1.dp, borderColor, cornerShape)
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                PreviewAlbumArt(track = track, sizeDp = 46, isCircle = false)
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    if (style == WidgetStyleId.CLASSIC_PILL || style == WidgetStyleId.WAVEFORM_STRIP || style == WidgetStyleId.AURORA_GLASS_BAR) {
                        Text(
                            text = when (style) {
                                WidgetStyleId.WAVEFORM_STRIP -> "STUDIO EQ"
                                WidgetStyleId.AURORA_GLASS_BAR -> "AURORA PRO"
                                else -> "MUSIC PLAYER"
                            },
                            color = when (style) {
                                WidgetStyleId.WAVEFORM_STRIP -> Color(0xFF34D399)
                                WidgetStyleId.AURORA_GLASS_BAR -> Color(0xFF5EEAD4)
                                else -> Color(0xFF38BDF8)
                            },
                            fontSize = 8.5.sp,
                            fontWeight = FontWeight.ExtraBold,
                            letterSpacing = 1.sp
                        )
                    }
                    Text(
                        text = songTitle,
                        color = titleColor,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = songArtist,
                        color = subColor,
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (style.hasLyricsBtn) {
                    IconButton(onClick = onOpenLyrics, modifier = Modifier.size(34.dp)) {
                        Icon(Icons.Default.Subtitles, contentDescription = "Lyrics", tint = accent, modifier = Modifier.size(18.dp))
                    }
                }
                if (style.hasEqualizerBtn) {
                    IconButton(onClick = onOpenEqualizer, modifier = Modifier.size(34.dp)) {
                        Icon(Icons.Default.Tune, contentDescription = "Equalizer", tint = accent, modifier = Modifier.size(18.dp))
                    }
                }
                IconButton(onClick = onPrev, modifier = Modifier.size(36.dp)) {
                    Icon(Icons.Default.SkipPrevious, contentDescription = "Previous", tint = titleColor, modifier = Modifier.size(22.dp))
                }
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(playBg)
                        .clickable { onTogglePlay() },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                        contentDescription = "Play or Pause",
                        tint = playFg,
                        modifier = Modifier.size(22.dp)
                    )
                }
                IconButton(onClick = onNext, modifier = Modifier.size(36.dp)) {
                    Icon(Icons.Default.SkipNext, contentDescription = "Next", tint = titleColor, modifier = Modifier.size(22.dp))
                }
            }
        }

        WidgetStyleId.VINYL_TURNTABLE,
        WidgetStyleId.ROYAL_RUBY_VINYL -> {
            val isRuby = style == WidgetStyleId.ROYAL_RUBY_VINYL
            val bgBrush = if (isRuby) {
                Brush.linearGradient(listOf(Color(0xFF2E0D19), Color(0xFF1B0912), Color(0xFF0D050A)))
            } else {
                Brush.linearGradient(listOf(Color(0xFF191722), Color(0xFF0A0A0F)))
            }
            val outerBorder = if (isRuby) Color(0x88FB7185) else Color.White.copy(alpha = 0.22f)
            val discBg = if (isRuby) Color(0xFF240A13) else Color(0xFF121214)
            val discBorder = if (isRuby) Color(0x88FB7185) else Color.White.copy(alpha = 0.24f)
            val subColor = if (isRuby) Color(0xFFFDA4AF) else Color(0xFF94A3B8)

            Column(
                modifier = Modifier
                    .width(178.dp)
                    .clip(RoundedCornerShape(24.dp))
                    .background(bgBrush)
                    .border(1.2.dp, outerBorder, RoundedCornerShape(24.dp))
                    .padding(12.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    modifier = Modifier
                        .size(76.dp)
                        .clip(CircleShape)
                        .background(discBg)
                        .border(2.dp, discBorder, CircleShape)
                        .padding(10.dp),
                    contentAlignment = Alignment.Center
                ) {
                    PreviewAlbumArt(track = track, sizeDp = 56, isCircle = true)
                }
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = songTitle,
                    color = Color.White,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = songArtist,
                    color = subColor,
                    fontSize = 10.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    IconButton(onClick = onPrev, modifier = Modifier.size(32.dp)) {
                        Icon(Icons.Default.SkipPrevious, contentDescription = "Prev", tint = Color.White, modifier = Modifier.size(20.dp))
                    }
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(Color.White)
                            .clickable { onTogglePlay() },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                            contentDescription = "Play or Pause",
                            tint = Color.Black,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    IconButton(onClick = onNext, modifier = Modifier.size(32.dp)) {
                        Icon(Icons.Default.SkipNext, contentDescription = "Next", tint = Color.White, modifier = Modifier.size(20.dp))
                    }
                }
            }
        }

        WidgetStyleId.SQUARE_MINI -> {
            Box(
                modifier = Modifier
                    .size(176.dp)
                    .clip(RoundedCornerShape(24.dp))
                    .background(Color(0xFF0D111A))
                    .border(1.dp, Color.White.copy(alpha = 0.20f), RoundedCornerShape(24.dp))
            ) {
                PreviewAlbumArt(track = track, sizeDp = 176, isCircle = false)
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                listOf(Color.Transparent, Color(0x9905070C), Color(0xEB05070C))
                            )
                        )
                )
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(12.dp),
                    verticalArrangement = Arrangement.Bottom
                ) {
                    Text(
                        text = songTitle,
                        color = Color.White,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = songArtist,
                        color = Color(0xFFCBD5E1),
                        fontSize = 10.5.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(onClick = onPrev, modifier = Modifier.size(32.dp)) {
                            Icon(Icons.Default.SkipPrevious, contentDescription = "Prev", tint = Color.White, modifier = Modifier.size(20.dp))
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(Color.White)
                                .clickable { onTogglePlay() },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                                contentDescription = "Play or Pause",
                                tint = Color.Black,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        IconButton(onClick = onNext, modifier = Modifier.size(32.dp)) {
                            Icon(Icons.Default.SkipNext, contentDescription = "Next", tint = Color.White, modifier = Modifier.size(20.dp))
                        }
                    }
                }
            }
        }

        // 4x2 Full Cards: GLASS_DECK, NEON_CYAN, GOLD_LUXE, SUNSET_CARD, AMOLED_BLACK,
        // TITANIUM_PRO_DECK, CRYSTAL_LYRIC_CARD, STUDIO_PRO_MASTER
        else -> {
            val bgBrush = when (style) {
                WidgetStyleId.GLASS_DECK -> Brush.linearGradient(listOf(Color(0xFF241A47), Color(0xFF171B36), Color(0xFF0B1224)))
                WidgetStyleId.NEON_CYAN -> Brush.linearGradient(listOf(Color(0xFF061724), Color(0xFF040B14)))
                WidgetStyleId.GOLD_LUXE -> Brush.linearGradient(listOf(Color(0xFF1E180B), Color(0xFF120F0A), Color(0xFF090806)))
                WidgetStyleId.SUNSET_CARD -> Brush.linearGradient(listOf(Color(0xFF581C3E), Color(0xFF3E183A), Color(0xFF1D1128)))
                WidgetStyleId.TITANIUM_PRO_DECK -> Brush.linearGradient(listOf(Color(0xFF141E30), Color(0xFF0E1523), Color(0xFF080B12)))
                WidgetStyleId.CRYSTAL_LYRIC_CARD -> Brush.linearGradient(listOf(Color(0xFF24143C), Color(0xFF17112B), Color(0xFF0B0A18)))
                WidgetStyleId.STUDIO_PRO_MASTER -> Brush.linearGradient(listOf(Color(0xFF1E1812), Color(0xFF14110E), Color(0xFF090807)))
                else -> Brush.linearGradient(listOf(Color.Black, Color(0xFF050507)))
            }
            val badgeText = when (style) {
                WidgetStyleId.GLASS_DECK -> "GLASS DECK"
                WidgetStyleId.NEON_CYAN -> "NEON STUDIO • HI-FI"
                WidgetStyleId.GOLD_LUXE -> "24K GOLD LUXE"
                WidgetStyleId.SUNSET_CARD -> "SUNSET VIBES"
                WidgetStyleId.TITANIUM_PRO_DECK -> "TITANIUM PRO • HI-RES"
                WidgetStyleId.CRYSTAL_LYRIC_CARD -> "CRYSTAL LYRIC PRO"
                WidgetStyleId.STUDIO_PRO_MASTER -> "MASTER CONSOLE PRO"
                else -> "AMOLED OLED"
            }
            val playBg = when (style) {
                WidgetStyleId.GOLD_LUXE -> Color(0xFFF59E0B)
                WidgetStyleId.NEON_CYAN -> Color(0xFF06B6D4)
                WidgetStyleId.AMOLED_BLACK -> Color(0xFF22C55E)
                WidgetStyleId.TITANIUM_PRO_DECK -> Color(0xFF38BDF8)
                WidgetStyleId.CRYSTAL_LYRIC_CARD -> Color(0xFFC084FC)
                WidgetStyleId.STUDIO_PRO_MASTER -> Color(0xFFFBBF24)
                else -> Color.White
            }
            val lyricsBtnTint = if (style == WidgetStyleId.SUNSET_CARD) Color(0xFFFDA4AF) else accent

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(22.dp))
                    .background(bgBrush)
                    .border(1.2.dp, accent.copy(alpha = 0.55f), RoundedCornerShape(22.dp))
                    .padding(14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    PreviewAlbumArt(track = track, sizeDp = 52, isCircle = false)
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = badgeText,
                            color = accent,
                            fontSize = 9.sp,
                            fontWeight = FontWeight.ExtraBold,
                            letterSpacing = 1.sp
                        )
                        Text(
                            text = songTitle,
                            color = Color.White,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = songArtist,
                            color = Color(0xFFCBD5E1),
                            fontSize = 11.5.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (style.hasFavorite) {
                        IconButton(onClick = onToggleFavorite, modifier = Modifier.size(34.dp)) {
                            Icon(
                                imageVector = if (isFav) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                                contentDescription = "Favorite",
                                tint = if (isFav) Color(0xFFF43F5E) else Color(0xFFCBD5E1),
                                modifier = Modifier.size(19.dp)
                            )
                        }
                    }
                    if (style.hasLyricsBtn) {
                        IconButton(onClick = onOpenLyrics, modifier = Modifier.size(34.dp)) {
                            Icon(Icons.Default.Subtitles, contentDescription = "Lyrics", tint = lyricsBtnTint, modifier = Modifier.size(19.dp))
                        }
                    }
                    if (style.hasEqualizerBtn) {
                        IconButton(onClick = onOpenEqualizer, modifier = Modifier.size(34.dp)) {
                            Icon(Icons.Default.Tune, contentDescription = "Equalizer", tint = accent, modifier = Modifier.size(19.dp))
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                LinearProgressIndicator(
                    progress = { progressFrac },
                    color = accent,
                    trackColor = Color.White.copy(alpha = 0.16f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(4.dp)
                        .clip(CircleShape)
                )

                Spacer(modifier = Modifier.height(8.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onToggleShuffle, modifier = Modifier.size(36.dp)) {
                        Icon(
                            Icons.Default.Shuffle,
                            contentDescription = "Shuffle",
                            tint = if (isShuffle) accent else Color(0xFF94A3B8),
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    IconButton(onClick = onPrev, modifier = Modifier.size(38.dp)) {
                        Icon(Icons.Default.SkipPrevious, contentDescription = "Previous", tint = Color.White, modifier = Modifier.size(24.dp))
                    }
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(playBg)
                            .clickable { onTogglePlay() },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                            contentDescription = "Play or Pause",
                            tint = Color(0xFF09090B),
                            modifier = Modifier.size(24.dp)
                        )
                    }
                    IconButton(onClick = onNext, modifier = Modifier.size(38.dp)) {
                        Icon(Icons.Default.SkipNext, contentDescription = "Next", tint = Color.White, modifier = Modifier.size(24.dp))
                    }
                    IconButton(onClick = onToggleRepeat, modifier = Modifier.size(36.dp)) {
                        Icon(
                            imageVector = if (repeatMode == RepeatMode.ONE) Icons.Default.RepeatOne else Icons.Default.Repeat,
                            contentDescription = "Repeat",
                            tint = if (repeatMode != RepeatMode.OFF) accent else Color(0xFF94A3B8),
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PreviewAlbumArt(
    track: Track?,
    sizeDp: Int,
    isCircle: Boolean
) {
    val shape = if (isCircle) CircleShape else RoundedCornerShape(12.dp)
    val artUri = track?.coverArt?.trim()?.takeIf { it.isNotEmpty() && it != "null" }
    Box(
        modifier = Modifier
            .size(sizeDp.dp)
            .clip(shape)
            .background(Color(0xFF1E293B))
            .border(0.8.dp, Color.White.copy(alpha = 0.16f), shape),
        contentAlignment = Alignment.Center
    ) {
        if (artUri != null) {
            AsyncImage(
                model = artUri,
                contentDescription = track?.title ?: "Artwork",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Image(
                painter = painterResource(id = R.drawable.ic_app_music_note),
                contentDescription = "Music artwork",
                modifier = Modifier
                    .fillMaxSize()
                    .padding((sizeDp * 0.22f).dp)
            )
        }
    }
}
