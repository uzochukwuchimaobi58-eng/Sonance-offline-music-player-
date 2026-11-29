package com.sonance.musicplayer.ui.screens

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode as AnimRepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.sonance.musicplayer.R
import com.sonance.musicplayer.model.RepeatMode

// 8. AUTUMN FROSTED (PRO) - Amber leaves backdrop, italic cursive top/bottom, white-bordered frosted lyrics card
@Composable
fun AutumnGlassPlayerLayout(state: PlayerThemeUiState) {
    val track = state.track
    val totalMs = effectiveTrackDurationMs(state)
    val artist = cleanArtistName(track.artist)

    Box(modifier = Modifier.fillMaxSize().background(Color(0xFF2B1B0C))) {
        Image(
            painter = painterResource(id = R.drawable.img_theme_autumn_leaves),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        listOf(
                            Color(0xFF3E2209).copy(alpha = 0.25f),
                            Color(0xFF281606).copy(alpha = 0.40f),
                            Color(0xFF1A0F05).copy(alpha = 0.72f)
                        )
                    )
                )
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            ThemedTopHeaderWithWallpaper(
                state = state,
                textColor = Color(0xFFFEF3C7),
                subtitleText = null,
                accentTint = Color(0xFFFBBF24)
            )

            Spacer(modifier = Modifier.weight(0.45f, fill = false))
            Spacer(modifier = Modifier.height(20.dp))

            if (state.showLyricsInline) {
                ThemeInlineLyricsCard(
                    state = state,
                    accentColor = Color(0xFFFBBF24),
                    cardBg = Color(0xFF3A1F0A).copy(alpha = 0.72f),
                    modifier = Modifier.fillMaxWidth().height(290.dp)
                )
                Spacer(modifier = Modifier.height(14.dp))
            }

            // Signature white-outlined frosted amber glass card
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(32.dp),
                color = Color(0xFF422209).copy(alpha = 0.54f),
                border = BorderStroke(1.2.dp, Color.White.copy(alpha = 0.78f))
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 22.dp, vertical = 22.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = track.title,
                                color = Color(0xFFFFFBEB),
                                fontSize = 20.sp,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = artist,
                                color = Color(0xFFFDE68A).copy(alpha = 0.90f),
                                fontSize = 13.5.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        ThemeActionHeartAndThemePair(
                            track = track,
                            onToggleFavorite = state.onToggleFavorite,
                            onOpenPlayerThemes = state.onOpenPlayerThemes,
                            iconTint = Color.White,
                            themeAccentTint = Color(0xFFFBBF24),
                            activeHeartTint = Color(0xFFFBBF24)
                        )
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    ThinThemeSeekBar(
                        currentPosMs = state.currentPosMs,
                        durationMs = totalMs,
                        onSeek = state.onSeek,
                        activeColor = Color(0xFFFFFBEB),
                        inactiveColor = Color.White.copy(alpha = 0.34f),
                        thumbColor = Color(0xFFFFFBEB)
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(formatThemeTimestamp(state.currentPosMs), color = Color(0xFFFEF3C7).copy(alpha = 0.78f), fontSize = 10.5.sp)
                        Text(formatThemeTimestamp(totalMs), color = Color(0xFFFEF3C7).copy(alpha = 0.78f), fontSize = 10.5.sp)
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(onClick = state.onToggleShuffle, modifier = Modifier.size(48.dp).testTag("btn_full_shuffle")) {
                            Icon(
                                imageVector = Icons.Default.Shuffle,
                                contentDescription = "Shuffle",
                                tint = if (state.isShuffle) Color(0xFFFBBF24) else Color.White.copy(alpha = 0.85f),
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        IconButton(onClick = state.onPrev, modifier = Modifier.size(48.dp).testTag("btn_full_prev")) {
                            Icon(Icons.Default.SkipPrevious, contentDescription = "Previous", tint = Color.White, modifier = Modifier.size(26.dp))
                        }
                        IconButton(
                            onClick = state.onTogglePlay,
                            modifier = Modifier.size(48.dp).testTag("btn_full_play_pause")
                        ) {
                            Icon(
                                imageVector = if (state.isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                                contentDescription = if (state.isPlaying) "Pause" else "Play",
                                tint = Color(0xFFFFFBEB),
                                modifier = Modifier.size(34.dp)
                            )
                        }
                        IconButton(onClick = state.onNext, modifier = Modifier.size(48.dp).testTag("btn_full_next")) {
                            Icon(Icons.Default.SkipNext, contentDescription = "Next", tint = Color.White, modifier = Modifier.size(26.dp))
                        }
                        IconButton(onClick = state.onToggleRepeat, modifier = Modifier.size(48.dp).testTag("btn_full_repeat")) {
                            Icon(
                                imageVector = if (state.repeatMode == RepeatMode.ONE) Icons.Default.RepeatOne else Icons.Default.Repeat,
                                contentDescription = "Repeat",
                                tint = if (state.repeatMode != RepeatMode.OFF) Color(0xFFFBBF24) else Color.White.copy(alpha = 0.85f),
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }

                }
            }

            Spacer(modifier = Modifier.height(24.dp))
        }
    }
}

// 9. ALPINE OLIVE (PRO) - Top scenic mountain/cover fading seamlessly into moss olive #293018
@Composable
fun AlpineOlivePlayerLayout(state: PlayerThemeUiState) {
    val track = state.track
    val totalMs = effectiveTrackDurationMs(state)
    val artist = cleanArtistName(track.artist)
    val oliveBg = Color(0xFF293018)
    val mossAccent = Color(0xFFA3E635)

    Box(modifier = Modifier.fillMaxSize().background(oliveBg)) {
        // Top half full-bleed cover/alpine art fading cleanly into moss olive
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.56f)
        ) {
            ThemeArtworkImage(
                track = track,
                fallbackDrawableRes = R.drawable.img_theme_valley_river,
                accentFallback = mossAccent,
                bgFallback = Color(0xFF1F2B24),
                modifier = Modifier
                    .fillMaxSize()
                    .clickable { state.onToggleInlineLyrics() }
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            0.0f to Color.Black.copy(alpha = 0.28f),
                            0.55f to Color.Transparent,
                            0.85f to oliveBg.copy(alpha = 0.72f),
                            1.0f to oliveBg
                        )
                    )
            )
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .padding(horizontal = 20.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            ThemedTopHeaderWithWallpaper(
                state = state,
                textColor = Color.White,
                subtitleText = null,
                accentTint = mossAccent
            )

            if (state.showLyricsInline) {
                ThemeInlineLyricsCard(
                    state = state,
                    accentColor = mossAccent,
                    cardBg = Color(0xFF1A200F).copy(alpha = 0.85f),
                    modifier = Modifier.fillMaxWidth().weight(1f).padding(vertical = 8.dp)
                )
            } else {
                Spacer(modifier = Modifier.weight(1f))
            }

            // Song title/artist + Heart & ThemeLogoIcon + Trim
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = track.title,
                        color = Color.White,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = artist,
                        color = Color.White.copy(alpha = 0.78f),
                        fontSize = 13.5.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    ThemeActionHeartAndThemePair(
                        track = track,
                        onToggleFavorite = state.onToggleFavorite,
                        onOpenPlayerThemes = state.onOpenPlayerThemes,
                        iconTint = Color.White,
                        themeAccentTint = mossAccent,
                        activeHeartTint = mossAccent
                    )
                    IconButton(
                        onClick = { state.onOpenMusicTrim(track) },
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.MoreHoriz,
                            contentDescription = "Trim audio",
                            tint = Color.White,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // 10s Skip + PillTimestampSeekBar + 10s Skip
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                IconButton(
                    onClick = { state.onSeek((state.currentPosMs - 10000L).coerceAtLeast(0L)) },
                    modifier = Modifier.size(48.dp).testTag("btn_full_rewind_10")
                ) {
                    Icon(Icons.Default.Replay10, contentDescription = "Rewind 10s", tint = Color.White, modifier = Modifier.size(22.dp))
                }
                PillTimestampSeekBar(
                    currentPosMs = state.currentPosMs,
                    durationMs = totalMs,
                    onSeek = state.onSeek,
                    activeTrackColor = Color.White,
                    inactiveTrackColor = Color.White.copy(alpha = 0.25f),
                    pillColor = Color.White,
                    pillTextColor = Color(0xFF1F2912),
                    modifier = Modifier.weight(1f)
                )
                IconButton(
                    onClick = { state.onSeek((state.currentPosMs + 10000L).coerceAtMost(totalMs)) },
                    modifier = Modifier.size(48.dp).testTag("btn_full_forward_10")
                ) {
                    Icon(Icons.Default.Forward10, contentDescription = "Forward 10s", tint = Color.White, modifier = Modifier.size(22.dp))
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = state.onToggleShuffle, modifier = Modifier.size(48.dp).testTag("btn_full_shuffle")) {
                    Icon(Icons.Default.Shuffle, contentDescription = "Shuffle", tint = if (state.isShuffle) mossAccent else Color.White.copy(alpha = 0.65f), modifier = Modifier.size(22.dp))
                }
                IconButton(onClick = state.onPrev, modifier = Modifier.size(48.dp).testTag("btn_full_prev")) {
                    Icon(Icons.Default.SkipPrevious, contentDescription = "Previous", tint = Color.White, modifier = Modifier.size(30.dp))
                }
                Box(
                    modifier = Modifier
                        .size(64.dp)
                        .clip(CircleShape)
                        .background(Color.White)
                        .clickable(onClick = state.onTogglePlay)
                        .testTag("btn_full_play_pause"),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (state.isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                        contentDescription = if (state.isPlaying) "Pause" else "Play",
                        tint = oliveBg,
                        modifier = Modifier.size(34.dp)
                    )
                }
                IconButton(onClick = state.onNext, modifier = Modifier.size(48.dp).testTag("btn_full_next")) {
                    Icon(Icons.Default.SkipNext, contentDescription = "Next", tint = Color.White, modifier = Modifier.size(30.dp))
                }
                IconButton(onClick = state.onToggleRepeat, modifier = Modifier.size(48.dp).testTag("btn_full_repeat")) {
                    Icon(
                        imageVector = if (state.repeatMode == RepeatMode.ONE) Icons.Default.RepeatOne else Icons.Default.Repeat,
                        contentDescription = "Repeat",
                        tint = if (state.repeatMode != RepeatMode.OFF) mossAccent else Color.White.copy(alpha = 0.85f),
                        modifier = Modifier.size(22.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Bottom [EQ] [Lyrics] [Queue]
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = state.onOpenEqualizer, modifier = Modifier.size(48.dp)) {
                    Icon(Icons.Default.Tune, contentDescription = "Equalizer", tint = Color.White.copy(alpha = 0.85f), modifier = Modifier.size(21.dp))
                }
                IconButton(
                    onClick = state.onOpenLyrics,
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(Icons.Default.Subtitles, contentDescription = "Lyrics", tint = Color.White.copy(alpha = 0.85f), modifier = Modifier.size(21.dp))
                }
                IconButton(onClick = state.onOpenQueue, modifier = Modifier.size(48.dp)) {
                    Icon(Icons.Default.QueueMusic, contentDescription = "Queue", tint = Color.White.copy(alpha = 0.85f), modifier = Modifier.size(21.dp))
                }
            }
        }
    }
}

// 10. TAUPE ASYMMETRIC (PRO) - Warm boho blur, diagonal curved art inside #B5A9A6 card, espresso controls
@Composable
fun TaupeAsymmetricPlayerLayout(state: PlayerThemeUiState) {
    val track = state.track
    val totalMs = effectiveTrackDurationMs(state)
    val artist = cleanArtistName(track.artist)
    val espresso = Color(0xFF3A261E)
    val cardTaupe = Color(0xFFB5A9A6).copy(alpha = 0.90f)

    Box(modifier = Modifier.fillMaxSize().background(Color(0xFFD6CCC2))) {
        Image(
            painter = painterResource(id = R.drawable.img_theme_beige_boho),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize().blur(18.dp)
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xFFC9BEB7).copy(alpha = 0.35f))
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            ThemedTopHeaderWithWallpaper(
                state = state,
                textColor = espresso,
                subtitleText = null,
                accentTint = espresso
            )

            Spacer(modifier = Modifier.height(16.dp))

            // Asymmetric Taupe Card
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(22.dp),
                color = cardTaupe,
                shadowElevation = 10.dp
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    if (state.showLyricsInline) {
                        ThemeInlineLyricsCard(
                            state = state,
                            accentColor = espresso,
                            textColor = espresso,
                            cardBg = Color.White.copy(alpha = 0.45f),
                            modifier = Modifier.fillMaxWidth().height(230.dp)
                        )
                    } else {
                        ThemeArtworkImage(
                            track = track,
                            fallbackDrawableRes = R.drawable.img_theme_beige_boho,
                            accentFallback = espresso,
                            bgFallback = Color(0xFF9C8E89),
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(1f)
                                .clip(RoundedCornerShape(topEnd = 52.dp, bottomStart = 52.dp))
                                .clickable { state.onToggleInlineLyrics() }
                        )
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = track.title,
                                color = espresso,
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = artist,
                                color = espresso.copy(alpha = 0.78f),
                                fontSize = 13.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        ThemeActionHeartAndThemePair(
                            track = track,
                            onToggleFavorite = state.onToggleFavorite,
                            onOpenPlayerThemes = state.onOpenPlayerThemes,
                            iconTint = espresso,
                            themeAccentTint = espresso,
                            activeHeartTint = Color(0xFF991B1B)
                        )
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    ThinThemeSeekBar(
                        currentPosMs = state.currentPosMs,
                        durationMs = totalMs,
                        onSeek = state.onSeek,
                        activeColor = espresso,
                        inactiveColor = espresso.copy(alpha = 0.30f),
                        thumbColor = espresso
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(formatThemeTimestamp(state.currentPosMs), color = espresso.copy(alpha = 0.75f), fontSize = 10.5.sp)
                        Text(formatThemeTimestamp(totalMs), color = espresso.copy(alpha = 0.75f), fontSize = 10.5.sp)
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(onClick = state.onToggleShuffle, modifier = Modifier.size(48.dp).testTag("btn_full_shuffle")) {
                            Icon(
                                imageVector = Icons.Default.Shuffle,
                                contentDescription = "Shuffle",
                                tint = if (state.isShuffle) espresso else espresso.copy(alpha = 0.6f),
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        IconButton(onClick = state.onPrev, modifier = Modifier.size(48.dp).testTag("btn_full_prev")) {
                            Icon(Icons.Default.SkipPrevious, contentDescription = "Previous", tint = espresso, modifier = Modifier.size(28.dp))
                        }
                        Box(
                            modifier = Modifier
                                .size(50.dp)
                                .clip(CircleShape)
                                .background(espresso)
                                .clickable(onClick = state.onTogglePlay)
                                .testTag("btn_full_play_pause"),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = if (state.isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                                contentDescription = if (state.isPlaying) "Pause" else "Play",
                                tint = Color(0xFFF3ECE8),
                                modifier = Modifier.size(26.dp)
                            )
                        }
                        IconButton(onClick = state.onNext, modifier = Modifier.size(48.dp).testTag("btn_full_next")) {
                            Icon(Icons.Default.SkipNext, contentDescription = "Next", tint = espresso, modifier = Modifier.size(28.dp))
                        }
                        IconButton(onClick = state.onToggleRepeat, modifier = Modifier.size(48.dp).testTag("btn_full_repeat")) {
                            Icon(
                                imageVector = if (state.repeatMode == RepeatMode.ONE) Icons.Default.RepeatOne else Icons.Default.Repeat,
                                contentDescription = "Repeat",
                                tint = if (state.repeatMode != RepeatMode.OFF) espresso else espresso.copy(alpha = 0.6f),
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(18.dp))
        }
    }
}

// 11. LIQUID CHROME (PRO) - Iridescent pink/periwinkle foil backdrop + crisp milky white floating card
@Composable
fun LiquidChromePlayerLayout(state: PlayerThemeUiState) {
    val track = state.track
    val totalMs = effectiveTrackDurationMs(state)
    val artist = cleanArtistName(track.artist)
    val inkBlack = Color(0xFF111827)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.linearGradient(
                    colors = listOf(
                        Color(0xFFF4A7C6),
                        Color(0xFFD6B4E8),
                        Color(0xFFA6B8F5),
                        Color(0xFF5D70B8),
                        Color(0xFF1F2747)
                    ),
                    start = Offset(0f, 0f),
                    end = Offset(1000f, 1800f)
                )
            )
    ) {
        // Metallic wave highlights
        Canvas(modifier = Modifier.fillMaxSize()) {
            drawCircle(
                brush = Brush.radialGradient(
                    listOf(Color.White.copy(alpha = 0.45f), Color.Transparent)
                ),
                radius = size.width * 0.6f,
                center = Offset(size.width * 0.2f, size.height * 0.25f)
            )
            drawCircle(
                brush = Brush.radialGradient(
                    listOf(Color(0xFFF9A8D4).copy(alpha = 0.50f), Color.Transparent)
                ),
                radius = size.width * 0.55f,
                center = Offset(size.width * 0.85f, size.height * 0.72f)
            )
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            ThemedTopHeaderWithWallpaper(
                state = state,
                textColor = Color.White,
                subtitleText = null,
                accentTint = Color(0xFFF4A7C6)
            )

            Spacer(modifier = Modifier.weight(0.5f, fill = false))
            Spacer(modifier = Modifier.height(20.dp))

            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(22.dp),
                color = Color.White.copy(alpha = 0.88f),
                shadowElevation = 14.dp
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(22.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    if (state.showLyricsInline) {
                        ThemeInlineLyricsCard(
                            state = state,
                            accentColor = Color(0xFF5D70B8),
                            textColor = inkBlack,
                            cardBg = Color(0xFFF1F5F9),
                            modifier = Modifier.fillMaxWidth().height(230.dp)
                        )
                    } else {
                        ThemeArtworkImage(
                            track = track,
                            fallbackDrawableRes = R.drawable.img_theme_studio_piano,
                            accentFallback = Color(0xFF5D70B8),
                            bgFallback = Color(0xFFE2E8F0),
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(1.18f)
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { state.onToggleInlineLyrics() }
                        )
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    ThinThemeSeekBar(
                        currentPosMs = state.currentPosMs,
                        durationMs = totalMs,
                        onSeek = state.onSeek,
                        activeColor = inkBlack,
                        inactiveColor = Color(0xFFCBD5E1),
                        thumbColor = inkBlack,
                        thumbRadiusDp = 5.5.dp,
                        trackHeightDp = 3.dp
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    // Bold high-contrast playback controls with Shuffle & Repeat
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(onClick = state.onToggleShuffle, modifier = Modifier.size(48.dp).testTag("btn_full_shuffle")) {
                            Icon(
                                imageVector = Icons.Default.Shuffle,
                                contentDescription = "Shuffle",
                                tint = if (state.isShuffle) Color(0xFF5D70B8) else inkBlack.copy(alpha = 0.55f),
                                modifier = Modifier.size(21.dp)
                            )
                        }
                        IconButton(onClick = state.onPrev, modifier = Modifier.size(48.dp).testTag("btn_full_prev")) {
                            Icon(Icons.Default.FastRewind, contentDescription = "Previous", tint = inkBlack, modifier = Modifier.size(34.dp))
                        }
                        IconButton(
                            onClick = state.onTogglePlay,
                            modifier = Modifier.size(56.dp).testTag("btn_full_play_pause")
                        ) {
                            Icon(
                                imageVector = if (state.isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                                contentDescription = if (state.isPlaying) "Pause" else "Play",
                                tint = inkBlack,
                                modifier = Modifier.size(38.dp)
                            )
                        }
                        IconButton(onClick = state.onNext, modifier = Modifier.size(48.dp).testTag("btn_full_next")) {
                            Icon(Icons.Default.FastForward, contentDescription = "Next", tint = inkBlack, modifier = Modifier.size(34.dp))
                        }
                        IconButton(onClick = state.onToggleRepeat, modifier = Modifier.size(48.dp).testTag("btn_full_repeat")) {
                            Icon(
                                imageVector = if (state.repeatMode == RepeatMode.ONE) Icons.Default.RepeatOne else Icons.Default.Repeat,
                                contentDescription = "Repeat",
                                tint = if (state.repeatMode != RepeatMode.OFF) Color(0xFF5D70B8) else inkBlack.copy(alpha = 0.55f),
                                modifier = Modifier.size(21.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    Text(
                        text = track.title,
                        color = inkBlack,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.ExtraBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = artist,
                        color = Color(0xFF475569),
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Light,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center
                    )

                    Spacer(modifier = Modifier.height(8.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(formatThemeTimestamp(state.currentPosMs), color = Color(0xFF64748B), fontSize = 11.sp)
                        ThemeActionHeartAndThemePair(
                            track = track,
                            onToggleFavorite = state.onToggleFavorite,
                            onOpenPlayerThemes = state.onOpenPlayerThemes,
                            iconTint = inkBlack,
                            themeAccentTint = Color(0xFF5D70B8),
                            activeHeartTint = Color(0xFFEC4899)
                        )
                        Text(formatThemeTimestamp(totalMs), color = Color(0xFF64748B), fontSize = 11.sp)
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))
        }
    }
}

// 12. BLUSH ARCH (PRO) - Soft pastel rose pink card with circular top arch crest & crisp white icons
@Composable
fun BlushArchPlayerLayout(state: PlayerThemeUiState) {
    val track = state.track
    val totalMs = effectiveTrackDurationMs(state)
    val artist = cleanArtistName(track.artist)
    val blushCardColor = Color(0xFFD4A7AC)
    val blushBg = Color(0xFFF9D5DB)
    val darkRoseInk = Color(0xFF6B3A42)

    Box(modifier = Modifier.fillMaxSize().background(blushBg)) {
        Image(
            painter = painterResource(id = R.drawable.img_theme_pink_roses),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.45f)
                .alpha(0.32f)
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            ThemedTopHeaderWithWallpaper(
                state = state,
                textColor = darkRoseInk,
                subtitleText = null,
                accentTint = Color(0xFFBE185D)
            )

            Spacer(modifier = Modifier.weight(0.4f, fill = false))
            Spacer(modifier = Modifier.height(14.dp))

            // Signature overlapping circular crest + dusty rose card
            Box(
                modifier = Modifier.fillMaxWidth(),
                contentAlignment = Alignment.TopCenter
            ) {
                // Card body shifted downward so circular cover crests above top edge
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 74.dp),
                    shape = RoundedCornerShape(24.dp),
                    color = blushCardColor,
                    shadowElevation = 6.dp
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 128.dp, start = 22.dp, end = 22.dp, bottom = 22.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        if (state.showLyricsInline) {
                            ThemeInlineLyricsCard(
                                state = state,
                                accentColor = Color.White,
                                textColor = Color.White,
                                cardBg = Color(0xFF9F6B72).copy(alpha = 0.6f),
                                modifier = Modifier.fillMaxWidth().height(170.dp)
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                        }

                        Text(
                            text = track.title,
                            color = Color.White,
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(3.dp))
                        Text(
                            text = artist,
                            color = Color.White.copy(alpha = 0.90f),
                            fontSize = 13.5.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = TextAlign.Center
                        )

                        Spacer(modifier = Modifier.height(16.dp))

                        ThinThemeSeekBar(
                            currentPosMs = state.currentPosMs,
                            durationMs = totalMs,
                            onSeek = state.onSeek,
                            activeColor = Color.White,
                            inactiveColor = Color.White.copy(alpha = 0.35f),
                            thumbColor = Color.White
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(formatThemeTimestamp(state.currentPosMs), color = Color.White.copy(alpha = 0.85f), fontSize = 11.sp)
                            Text(formatThemeTimestamp(totalMs), color = Color.White.copy(alpha = 0.85f), fontSize = 11.sp)
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceEvenly,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(onClick = state.onToggleShuffle, modifier = Modifier.size(48.dp).testTag("btn_full_shuffle")) {
                                Icon(
                                    imageVector = Icons.Default.Shuffle,
                                    contentDescription = "Shuffle",
                                    tint = if (state.isShuffle) darkRoseInk else Color.White.copy(alpha = 0.85f),
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            IconButton(onClick = state.onPrev, modifier = Modifier.size(48.dp).testTag("btn_full_prev")) {
                                Icon(Icons.Default.SkipPrevious, contentDescription = "Previous", tint = Color.White, modifier = Modifier.size(28.dp))
                            }
                            Box(
                                modifier = Modifier
                                    .size(54.dp)
                                    .clip(CircleShape)
                                    .background(Color.White)
                                    .clickable(onClick = state.onTogglePlay)
                                    .testTag("btn_full_play_pause"),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = if (state.isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                                    contentDescription = if (state.isPlaying) "Pause" else "Play",
                                    tint = blushCardColor,
                                    modifier = Modifier.size(28.dp)
                                )
                            }
                            IconButton(onClick = state.onNext, modifier = Modifier.size(48.dp).testTag("btn_full_next")) {
                                Icon(Icons.Default.SkipNext, contentDescription = "Next", tint = Color.White, modifier = Modifier.size(28.dp))
                            }
                            IconButton(onClick = state.onToggleRepeat, modifier = Modifier.size(48.dp).testTag("btn_full_repeat")) {
                                Icon(
                                    imageVector = if (state.repeatMode == RepeatMode.ONE) Icons.Default.RepeatOne else Icons.Default.Repeat,
                                    contentDescription = "Repeat",
                                    tint = if (state.repeatMode != RepeatMode.OFF) darkRoseInk else Color.White.copy(alpha = 0.85f),
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(6.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            ThemeActionHeartAndThemePair(
                                track = track,
                                onToggleFavorite = state.onToggleFavorite,
                                onOpenPlayerThemes = state.onOpenPlayerThemes,
                                iconTint = Color.White,
                                themeAccentTint = darkRoseInk,
                                activeHeartTint = Color(0xFF9F1239)
                            )
                        }
                    }
                }

                // Circular artwork framed by matching dusty rose arch crest
                Box(
                    modifier = Modifier
                        .size(190.dp)
                        .clip(CircleShape)
                        .background(blushCardColor)
                        .padding(8.dp)
                ) {
                    ThemeArtworkImage(
                        track = track,
                        fallbackDrawableRes = R.drawable.img_theme_pink_pastel,
                        accentFallback = darkRoseInk,
                        bgFallback = Color(0xFFFDF2F4),
                        modifier = Modifier
                            .fillMaxSize()
                            .clip(CircleShape)
                            .clickable { state.onToggleInlineLyrics() }
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))
        }
    }
}

// 13. SYNTHWAVE RING (PRO) - Grainy purple/sunset synthwave backdrop, glowing pink-purple vinyl halo + side spectrum bars
@Composable
fun SynthwaveRingPlayerLayout(state: PlayerThemeUiState) {
    val track = state.track
    val totalMs = effectiveTrackDurationMs(state)
    val artist = cleanArtistName(track.artist)
    val synthPink = Color(0xFFF43F5E)
    val synthOrange = Color(0xFFFB7185)
    val synthPurple = Color(0xFFA855F7)

    val pulseTransition = rememberInfiniteTransition(label = "synth_wave")
    val phase by pulseTransition.animateFloat(
        initialValue = 0f,
        targetValue = 6.283f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1600, easing = LinearEasing),
            repeatMode = AnimRepeatMode.Restart
        ),
        label = "phase"
    )

    Box(modifier = Modifier.fillMaxSize().background(Color(0xFF1F0C30))) {
        Image(
            painter = painterResource(id = R.drawable.img_template_synthwave),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        listOf(
                            Color(0xFF1C0B2B).copy(alpha = 0.55f),
                            Color(0xFF280F3A).copy(alpha = 0.45f),
                            Color(0xFF130720).copy(alpha = 0.78f)
                        )
                    )
                )
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            ThemedTopHeaderWithWallpaper(
                state = state,
                textColor = Color.White,
                subtitleText = null,
                accentTint = synthPink
            )

            Spacer(modifier = Modifier.height(6.dp))

            Text(
                text = artist.uppercase(),
                color = Color.White.copy(alpha = 0.85f),
                fontSize = 12.sp,
                letterSpacing = 3.5.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = track.title.uppercase(),
                color = Color.White,
                fontSize = 25.sp,
                fontWeight = FontWeight.ExtraBold,
                lineHeight = 30.sp,
                letterSpacing = 1.2.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 12.dp)
            )

            Spacer(modifier = Modifier.height(16.dp))

            if (state.showLyricsInline) {
                ThemeInlineLyricsCard(
                    state = state,
                    accentColor = synthPink,
                    cardBg = Color(0xFF1D0A2B).copy(alpha = 0.80f),
                    modifier = Modifier.fillMaxWidth().height(235.dp)
                )
            } else {
                // Signature neon double gradient halo + symmetric animated spectrum bars on left & right
                Box(
                    modifier = Modifier.fillMaxWidth().height(235.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Canvas(modifier = Modifier.fillMaxWidth().height(170.dp)) {
                        val barCount = 12
                        val centerGap = 112.dp.toPx()
                        val barAreaW = ((size.width - centerGap * 2f) / 2f).coerceAtLeast(24f)
                        val barStep = barAreaW / barCount
                        val barW = (barStep * 0.50f).coerceAtLeast(2.dp.toPx())
                        val midY = size.height / 2f

                        for (i in 0 until barCount) {
                            val amp = if (state.isPlaying) {
                                0.25f + 0.75f * kotlin.math.abs(kotlin.math.sin(phase + i * 0.62f))
                            } else {
                                0.28f + 0.35f * ((i % 4) / 3f)
                            }
                            val halfH = (size.height * 0.42f * amp).coerceAtLeast(6.dp.toPx())

                            // Left mirror bars
                            val leftX = i * barStep
                            drawRoundRect(
                                color = synthPink.copy(alpha = 0.80f),
                                topLeft = Offset(leftX, midY - halfH),
                                size = Size(barW, halfH * 2f),
                                cornerRadius = CornerRadius(barW / 2f, barW / 2f)
                            )
                            // Right mirror bars
                            val rightX = size.width - leftX - barW
                            drawRoundRect(
                                color = synthPink.copy(alpha = 0.80f),
                                topLeft = Offset(rightX, midY - halfH),
                                size = Size(barW, halfH * 2f),
                                cornerRadius = CornerRadius(barW / 2f, barW / 2f)
                            )
                        }
                    }

                    // Double gradient ring around circular artwork
                    Box(
                        modifier = Modifier
                            .size(218.dp)
                            .clip(CircleShape)
                            .border(
                                4.dp,
                                Brush.sweepGradient(listOf(synthPink, synthPurple, synthOrange, synthPink)),
                                CircleShape
                            )
                            .padding(10.dp)
                            .border(
                                2.5.dp,
                                Brush.sweepGradient(listOf(synthPurple, synthPink, synthOrange, synthPurple)),
                                CircleShape
                            )
                            .padding(6.dp)
                    ) {
                        ThemeArtworkImage(
                            track = track,
                            fallbackDrawableRes = R.drawable.img_template_synthwave,
                            accentFallback = synthPink,
                            bgFallback = Color(0xFF280F3A),
                            modifier = Modifier
                                .fillMaxSize()
                                .clip(CircleShape)
                                .clickable { state.onToggleInlineLyrics() }
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(formatThemeTimestamp(state.currentPosMs), color = Color.White.copy(alpha = 0.9f), fontSize = 11.5.sp)
                Text(formatThemeTimestamp(totalMs), color = Color.White.copy(alpha = 0.9f), fontSize = 11.5.sp)
            }

            Spacer(modifier = Modifier.height(6.dp))

            ThinThemeSeekBar(
                currentPosMs = state.currentPosMs,
                durationMs = totalMs,
                onSeek = state.onSeek,
                activeColor = synthPink,
                inactiveColor = synthPurple.copy(alpha = 0.42f),
                thumbColor = synthOrange,
                thumbRadiusDp = 5.5.dp,
                trackHeightDp = 4.dp
            )

            Spacer(modifier = Modifier.height(12.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = state.onToggleShuffle, modifier = Modifier.size(48.dp).testTag("btn_full_shuffle")) {
                    Icon(Icons.Default.Shuffle, contentDescription = "Shuffle", tint = if (state.isShuffle) synthPink else Color.White.copy(alpha = 0.78f), modifier = Modifier.size(21.dp))
                }
                IconButton(onClick = state.onPrev, modifier = Modifier.size(48.dp).testTag("btn_full_prev")) {
                    Icon(Icons.Default.SkipPrevious, contentDescription = "Previous", tint = Color.White, modifier = Modifier.size(30.dp))
                }
                Box(
                    modifier = Modifier
                        .size(54.dp)
                        .clip(CircleShape)
                        .background(Color.White)
                        .clickable(onClick = state.onTogglePlay)
                        .testTag("btn_full_play_pause"),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (state.isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                        contentDescription = if (state.isPlaying) "Pause" else "Play",
                        tint = Color(0xFF1F0C30),
                        modifier = Modifier.size(30.dp)
                    )
                }
                IconButton(onClick = state.onNext, modifier = Modifier.size(48.dp).testTag("btn_full_next")) {
                    Icon(Icons.Default.SkipNext, contentDescription = "Next", tint = Color.White, modifier = Modifier.size(30.dp))
                }
                IconButton(onClick = state.onToggleRepeat, modifier = Modifier.size(48.dp).testTag("btn_full_repeat")) {
                    Icon(
                        imageVector = if (state.repeatMode == RepeatMode.ONE) Icons.Default.RepeatOne else Icons.Default.Repeat,
                        contentDescription = "Repeat",
                        tint = if (state.repeatMode != RepeatMode.OFF) synthPink else Color.White.copy(alpha = 0.78f),
                        modifier = Modifier.size(21.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                ThemeActionHeartAndThemePair(
                    track = track,
                    onToggleFavorite = state.onToggleFavorite,
                    onOpenPlayerThemes = state.onOpenPlayerThemes,
                    iconTint = Color.White,
                    themeAccentTint = synthPink,
                    activeHeartTint = synthPink
                )
            }

            Spacer(modifier = Modifier.height(12.dp))
        }
    }
}

// 14. PAMPAS CREAM (PRO) - Sunlit cream linen card, diagonal-curved art with thin golden-brown border, serif text
@Composable
fun PampasCreamPlayerLayout(state: PlayerThemeUiState) {
    val track = state.track
    val totalMs = effectiveTrackDurationMs(state)
    val artist = cleanArtistName(track.artist)
    val warmBrown = Color(0xFF8B5E2B)
    val creamCard = Color(0xFFF5ECD7).copy(alpha = 0.88f)

    Box(modifier = Modifier.fillMaxSize().background(Color(0xFFE7D8BC))) {
        Image(
            painter = painterResource(id = R.drawable.img_theme_wheat_cyan),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xFFF5ECD7).copy(alpha = 0.25f))
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            ThemedTopHeaderWithWallpaper(
                state = state,
                textColor = warmBrown,
                subtitleText = null,
                accentTint = warmBrown
            )

            Spacer(modifier = Modifier.weight(0.45f, fill = false))
            Spacer(modifier = Modifier.height(18.dp))

            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                color = creamCard,
                shadowElevation = 10.dp
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(22.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    if (state.showLyricsInline) {
                        ThemeInlineLyricsCard(
                            state = state,
                            accentColor = warmBrown,
                            textColor = warmBrown,
                            cardBg = Color(0xFFFAF6EC),
                            modifier = Modifier.fillMaxWidth().height(235.dp)
                        )
                    } else {
                        val artShape = RoundedCornerShape(topEnd = 56.dp, bottomStart = 56.dp)
                        ThemeArtworkImage(
                            track = track,
                            fallbackDrawableRes = R.drawable.img_theme_wheat_cyan,
                            accentFallback = warmBrown,
                            bgFallback = Color(0xFFE8DEC9),
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(1.02f)
                                .clip(artShape)
                                .border(1.2.dp, warmBrown.copy(alpha = 0.72f), artShape)
                                .clickable { state.onToggleInlineLyrics() }
                        )
                    }

                    Spacer(modifier = Modifier.height(18.dp))

                    Text(
                        text = track.title,
                        color = warmBrown,
                        fontSize = 20.sp,
                        fontFamily = FontFamily.Serif,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = artist,
                        color = warmBrown.copy(alpha = 0.85f),
                        fontSize = 13.5.sp,
                        fontFamily = FontFamily.Serif,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center
                    )

                    Spacer(modifier = Modifier.height(14.dp))

                    ThinThemeSeekBar(
                        currentPosMs = state.currentPosMs,
                        durationMs = totalMs,
                        onSeek = state.onSeek,
                        activeColor = warmBrown,
                        inactiveColor = warmBrown.copy(alpha = 0.28f),
                        thumbColor = warmBrown
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(formatThemeTimestamp(state.currentPosMs), color = warmBrown.copy(alpha = 0.72f), fontSize = 10.5.sp)
                        Text(formatThemeTimestamp(totalMs), color = warmBrown.copy(alpha = 0.72f), fontSize = 10.5.sp)
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(onClick = state.onToggleShuffle, modifier = Modifier.size(48.dp).testTag("btn_full_shuffle")) {
                            Icon(
                                imageVector = Icons.Default.Shuffle,
                                contentDescription = "Shuffle",
                                tint = if (state.isShuffle) Color(0xFFB45309) else warmBrown.copy(alpha = 0.65f),
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        IconButton(onClick = state.onPrev, modifier = Modifier.size(48.dp).testTag("btn_full_prev")) {
                            Icon(Icons.Default.SkipPrevious, contentDescription = "Previous", tint = warmBrown, modifier = Modifier.size(28.dp))
                        }
                        Box(
                            modifier = Modifier
                                .size(50.dp)
                                .clip(CircleShape)
                                .background(warmBrown)
                                .clickable(onClick = state.onTogglePlay)
                                .testTag("btn_full_play_pause"),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = if (state.isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                                contentDescription = if (state.isPlaying) "Pause" else "Play",
                                tint = Color(0xFFFAF6EC),
                                modifier = Modifier.size(26.dp)
                            )
                        }
                        IconButton(onClick = state.onNext, modifier = Modifier.size(48.dp).testTag("btn_full_next")) {
                            Icon(Icons.Default.SkipNext, contentDescription = "Next", tint = warmBrown, modifier = Modifier.size(28.dp))
                        }
                        IconButton(onClick = state.onToggleRepeat, modifier = Modifier.size(48.dp).testTag("btn_full_repeat")) {
                            Icon(
                                imageVector = if (state.repeatMode == RepeatMode.ONE) Icons.Default.RepeatOne else Icons.Default.Repeat,
                                contentDescription = "Repeat",
                                tint = if (state.repeatMode != RepeatMode.OFF) Color(0xFFB45309) else warmBrown.copy(alpha = 0.65f),
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(4.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        ThemeActionHeartAndThemePair(
                            track = track,
                            onToggleFavorite = state.onToggleFavorite,
                            onOpenPlayerThemes = state.onOpenPlayerThemes,
                            iconTint = warmBrown,
                            themeAccentTint = warmBrown,
                            activeHeartTint = Color(0xFFB45309)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))
        }
    }
}
