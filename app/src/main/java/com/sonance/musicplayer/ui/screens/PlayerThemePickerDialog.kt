package com.sonance.musicplayer.ui.screens

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.sonance.musicplayer.model.PlayerTheme
import com.sonance.musicplayer.model.ThemeConfig
import com.sonance.musicplayer.ui.components.AdMobBanner

@Composable
fun PlayerThemePickerDialog(
    isOpen: Boolean,
    onClose: () -> Unit,
    currentPlayerTheme: PlayerTheme,
    onSelectPlayerTheme: (PlayerTheme) -> Unit,
    theme: ThemeConfig,
    isPro: Boolean = false,
    admobEnabled: Boolean = true,
    onOpenProUpgrade: () -> Unit = {}
) {
    if (!isOpen) return

    val context = LocalContext.current
    val goldColor = Color(0xFFFFD700)
    val allThemes = PlayerTheme.entries

    Dialog(
        onDismissRequest = onClose,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        Surface(
            modifier = Modifier
                .fillMaxSize()
                .testTag("player_theme_picker_dialog"),
            color = theme.bgCanvas
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
            ) {
                // Top Bar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = onClose,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("btn_close_player_theme_picker")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back",
                            tint = theme.textPrimary
                        )
                    }

                    Spacer(modifier = Modifier.width(6.dp))

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Now Playing Themes",
                            color = theme.textPrimary,
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = if (isPro) "All 15 player styles unlocked (PRO)" else "Switch between 3 free styles • Unlock 12 PRO themes",
                            color = if (isPro) goldColor else theme.textSecondary,
                            fontSize = 11.5.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    if (!isPro) {
                        Surface(
                            onClick = {
                                onClose()
                                onOpenProUpgrade()
                            },
                            shape = RoundedCornerShape(14.dp),
                            color = goldColor.copy(alpha = 0.16f),
                            border = BorderStroke(1.dp, goldColor.copy(alpha = 0.7f)),
                            modifier = Modifier
                                .padding(end = 8.dp)
                                .heightIn(min = 36.dp)
                                .testTag("btn_player_theme_go_pro")
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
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
                                    fontWeight = FontWeight.ExtraBold
                                )
                            }
                        }
                    }
                }

                // Grid of 15 Player Themes (3 Free + 12 PRO)
                LazyVerticalGrid(
                    columns = GridCells.Fixed(2),
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                    contentPadding = PaddingValues(top = 4.dp, bottom = 16.dp)
                ) {
                    item(span = { GridItemSpan(2) }) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = theme.accentColor.copy(alpha = 0.10f),
                            border = BorderStroke(1.dp, theme.accentColor.copy(alpha = 0.28f))
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.MusicNote,
                                    contentDescription = null,
                                    tint = theme.accentColor,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = "Player Themes transform your Now Playing screen & controls while keeping your song title, art, and lyrics live.",
                                    color = theme.textPrimary.copy(alpha = 0.88f),
                                    fontSize = 11.5.sp,
                                    lineHeight = 15.5.sp
                                )
                            }
                        }
                    }

                    items(allThemes, key = { it.idStr }) { playerTheme ->
                        val isSelected = currentPlayerTheme == playerTheme
                        val isLocked = playerTheme.isProOnly && !isPro

                        PlayerThemePreviewCard(
                            playerTheme = playerTheme,
                            isSelected = isSelected,
                            isLocked = isLocked,
                            accentColor = theme.accentColor,
                            onClick = {
                                if (isLocked) {
                                    Toast.makeText(
                                        context,
                                        "${playerTheme.displayName} is a PRO Player Theme",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                    onOpenProUpgrade()
                                } else {
                                    onSelectPlayerTheme(playerTheme)
                                    Toast.makeText(
                                        context,
                                        "${playerTheme.displayName} applied to Now Playing",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                    onClose()
                                }
                            }
                        )
                    }
                }

                // Banner Ad docked across Player Theme Picker
                AdMobBanner(
                    isPro = isPro,
                    admobEnabled = admobEnabled,
                    onOpenProUpgrade = onOpenProUpgrade,
                    theme = theme
                )
            }
        }
    }
}

@Composable
private fun PlayerThemePreviewCard(
    playerTheme: PlayerTheme,
    isSelected: Boolean,
    isLocked: Boolean,
    accentColor: Color,
    onClick: () -> Unit
) {
    val goldColor = Color(0xFFFFD700)
    val borderColor = when {
        isSelected -> Color(0xFF22C55E)
        isLocked -> goldColor.copy(alpha = 0.35f)
        else -> Color.White.copy(alpha = 0.16f)
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .height(215.dp)
            .clip(RoundedCornerShape(18.dp))
            .border(if (isSelected) 2.5.dp else 1.dp, borderColor, RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
            .testTag("player_theme_card_${playerTheme.idStr}"),
        shape = RoundedCornerShape(18.dp),
        color = Color(0xFF12161E)
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            // Gradient backdrop mimicking the theme palette
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                playerTheme.previewTopColor,
                                playerTheme.previewBottomColor
                            )
                        )
                    )
            )

            // Mini vector wireframe matching the exact layout silhouette of each player theme
            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 16.dp, vertical = 22.dp)
            ) {
                val cardBg = Color.Black.copy(alpha = 0.25f)
                val accent = playerTheme.previewAccentColor
                val cx = size.width / 2f

                when (playerTheme) {
                    PlayerTheme.EMERALD_ARC, PlayerTheme.SYNTHWAVE_RING, PlayerTheme.BLUSH_ARCH -> {
                        val r = size.width * 0.28f
                        drawCircle(color = Color.White.copy(alpha = 0.24f), radius = r, center = Offset(cx, size.height * 0.30f))
                        drawCircle(color = accent.copy(alpha = 0.78f), radius = r + 4.dp.toPx(), center = Offset(cx, size.height * 0.30f), style = androidx.compose.ui.graphics.drawscope.Stroke(width = 2.dp.toPx()))
                        drawRoundRect(color = Color.White.copy(alpha = 0.70f), topLeft = Offset(cx - 28.dp.toPx(), size.height * 0.57f), size = Size(56.dp.toPx(), 4.dp.toPx()), cornerRadius = CornerRadius(2.dp.toPx()))
                        drawRoundRect(color = accent, topLeft = Offset(12.dp.toPx(), size.height * 0.68f), size = Size(size.width - 24.dp.toPx(), 3.dp.toPx()), cornerRadius = CornerRadius(1.5.dp.toPx()))
                        drawCircle(color = accent, radius = 11.dp.toPx(), center = Offset(cx, size.height * 0.80f))
                    }
                    PlayerTheme.TAUPE_ASYMMETRIC, PlayerTheme.PAMPAS_CREAM, PlayerTheme.LIQUID_CHROME, PlayerTheme.COBALT_BLOSSOM -> {
                        drawRoundRect(color = Color.White.copy(alpha = 0.22f), topLeft = Offset(8.dp.toPx(), 10.dp.toPx()), size = Size(size.width - 16.dp.toPx(), size.height * 0.72f), cornerRadius = CornerRadius(12.dp.toPx()))
                        drawRoundRect(color = Color.White.copy(alpha = 0.35f), topLeft = Offset(16.dp.toPx(), 18.dp.toPx()), size = Size(size.width - 32.dp.toPx(), size.height * 0.36f), cornerRadius = CornerRadius(10.dp.toPx()))
                        drawRoundRect(color = accent, topLeft = Offset(18.dp.toPx(), size.height * 0.62f), size = Size(size.width - 36.dp.toPx(), 3.dp.toPx()), cornerRadius = CornerRadius(1.5.dp.toPx()))
                        drawCircle(color = accent, radius = 10.dp.toPx(), center = Offset(cx, size.height * 0.74f))
                    }
                    else -> {
                        drawRoundRect(color = cardBg, topLeft = Offset(6.dp.toPx(), size.height * 0.34f), size = Size(size.width - 12.dp.toPx(), size.height * 0.46f), cornerRadius = CornerRadius(12.dp.toPx()))
                        drawRoundRect(color = Color.White.copy(alpha = 0.75f), topLeft = Offset(16.dp.toPx(), size.height * 0.42f), size = Size(size.width * 0.45f, 4.dp.toPx()), cornerRadius = CornerRadius(2.dp.toPx()))
                        drawRoundRect(color = accent, topLeft = Offset(16.dp.toPx(), size.height * 0.56f), size = Size(size.width - 32.dp.toPx(), 3.dp.toPx()), cornerRadius = CornerRadius(1.5.dp.toPx()))
                        drawCircle(color = accent, radius = 10.dp.toPx(), center = Offset(cx, size.height * 0.69f))
                    }
                }
            }

            // Bottom info gradient & name
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.BottomCenter)
                    .background(
                        Brush.verticalGradient(
                            listOf(Color.Transparent, Color.Black.copy(alpha = 0.88f))
                        )
                    )
                    .padding(horizontal = 10.dp, vertical = 9.dp)
            ) {
                Column {
                    Text(
                        text = playerTheme.displayName,
                        color = Color.White,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = playerTheme.subtitle,
                        color = Color.White.copy(alpha = 0.76f),
                        fontSize = 10.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            // Top-left FREE / PRO badge
            Surface(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(8.dp),
                shape = RoundedCornerShape(8.dp),
                color = if (playerTheme.isProOnly) goldColor.copy(alpha = 0.92f) else Color(0xFF22C55E).copy(alpha = 0.92f)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.5.dp)
                ) {
                    if (playerTheme.isProOnly) {
                        Icon(
                            imageVector = Icons.Default.WorkspacePremium,
                            contentDescription = "PRO",
                            tint = Color(0xFF1F1606),
                            modifier = Modifier.size(11.dp)
                        )
                        Spacer(modifier = Modifier.width(3.dp))
                    }
                    Text(
                        text = if (playerTheme.isProOnly) "PRO" else "FREE",
                        color = Color.Black,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                }
            }

            // Top-right Selected or Lock badge
            if (isSelected) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(8.dp)
                        .size(24.dp)
                        .clip(CircleShape)
                        .background(Color(0xFF22C55E)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Check,
                        contentDescription = "Active",
                        tint = Color.Black,
                        modifier = Modifier.size(15.dp)
                    )
                }
            } else if (isLocked) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(8.dp)
                        .size(24.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.65f))
                        .border(1.dp, goldColor.copy(alpha = 0.75f), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Lock,
                        contentDescription = "Locked",
                        tint = goldColor,
                        modifier = Modifier.size(13.dp)
                    )
                }
            }
        }
    }
}
