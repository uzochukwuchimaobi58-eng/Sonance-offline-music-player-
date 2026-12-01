package com.sonance.musicplayer.ui.screens

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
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
                            text = if (isPro) "All 17 player styles unlocked (PRO)" else "Switch between 5 free styles • Unlock 12 PRO themes",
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
                                    fontWeight = FontWeight.ExtraBold,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                    }
                }

                // Grid of 17 Player Themes (5 Free + 12 PRO)
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(minSize = 136.dp),
                    modifier = Modifier
                        .weight(1f)
                        .widthIn(max = 840.dp)
                        .align(Alignment.CenterHorizontally)
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                    contentPadding = PaddingValues(top = 4.dp, bottom = 16.dp)
                ) {
                    item(span = { GridItemSpan(maxLineSpan) }) {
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
            .aspectRatio(0.68f)
            .clip(RoundedCornerShape(18.dp))
            .border(if (isSelected) 2.5.dp else 1.dp, borderColor, RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
            .testTag("player_theme_card_${playerTheme.idStr}"),
        shape = RoundedCornerShape(18.dp),
        color = Color(0xFF12161E)
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            // Exact theme reference preview image so users see everything before selecting
            Image(
                painter = painterResource(id = playerTheme.previewDrawableRes),
                contentDescription = playerTheme.displayName,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )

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
                        fontWeight = FontWeight.ExtraBold,
                        maxLines = 1,
                        softWrap = false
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
