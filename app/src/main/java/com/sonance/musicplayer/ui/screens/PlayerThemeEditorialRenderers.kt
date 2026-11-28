package com.sonance.musicplayer.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.sonance.musicplayer.R
import com.sonance.musicplayer.model.RepeatMode
import com.sonance.musicplayer.ui.components.ThemeLogoIcon
import com.sonance.musicplayer.ui.components.WallpaperLogoIcon
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

// 1. PALM DUSK (Free) - Teal atmospheric backdrop + frosted dark lower floating card
@Composable
fun PalmDuskPlayerLayout(state: PlayerThemeUiState) {
    val track = state.track
    val totalMs = effectiveTrackDurationMs(state)
    val artist = cleanArtistName(track.artist)
    val album = cleanAlbumName(track.album)

    Box(modifier = Modifier.fillMaxSize().background(Color(0xFF5D7B80))) {
        Image(
            painter = painterResource(id = R.drawable.img_theme_misty_lake),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize().alpha(0.60f)
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        listOf(
                            Color(0xFF6B8A8E).copy(alpha = 0.72f),
                            Color(0xFF42595C).copy(alpha = 0.58f),
                            Color(0xFF28383A).copy(alpha = 0.85f)
                        )
                    )
                )
        )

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
                subtitleText = album,
                accentTint = Color(0xFF86EFAC)
            )

            if (state.showLyricsInline) {
                ThemeInlineLyricsCard(
                    state = state,
                    accentColor = Color(0xFF86EFAC),
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .padding(vertical = 12.dp)
                )
            } else {
                Spacer(modifier = Modifier.weight(1f))
            }

            // Frosted dark translucent player card matching reference
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(22.dp),
                color = Color(0xFF333D3F).copy(alpha = 0.80f),
                border = BorderStroke(0.8.dp, Color.White.copy(alpha = 0.16f))
            ) {
                Column(modifier = Modifier.padding(18.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        ThemeArtworkImage(
                            track = track,
                            fallbackDrawableRes = R.drawable.img_theme_misty_lake,
                            modifier = Modifier
                                .size(62.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { state.onToggleInlineLyrics() }
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = track.title,
                                color = Color.White,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = artist,
                                color = Color.White.copy(alpha = 0.78f),
                                fontSize = 12.5.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        ThemeActionHeartAndThemePair(
                            track = track,
                            onToggleFavorite = state.onToggleFavorite,
                            onOpenPlayerThemes = state.onOpenPlayerThemes,
                            iconTint = Color.White,
                            themeAccentTint = Color(0xFF86EFAC)
                        )
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    ThinThemeSeekBar(
                        currentPosMs = state.currentPosMs,
                        durationMs = totalMs,
                        onSeek = state.onSeek,
                        activeColor = Color.White,
                        inactiveColor = Color.White.copy(alpha = 0.30f),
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
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(onClick = state.onToggleRepeat, modifier = Modifier.size(48.dp).testTag("btn_full_repeat")) {
                            Icon(
                                imageVector = if (state.repeatMode == RepeatMode.ONE) Icons.Default.RepeatOne else Icons.Default.Repeat,
                                contentDescription = "Repeat",
                                tint = if (state.repeatMode != RepeatMode.OFF) Color(0xFF86EFAC) else Color.White.copy(alpha = 0.82f),
                                modifier = Modifier.size(22.dp)
                            )
                        }
                        IconButton(onClick = state.onPrev, modifier = Modifier.size(48.dp).testTag("btn_full_prev")) {
                            Icon(Icons.Default.FastRewind, contentDescription = "Previous", tint = Color.White, modifier = Modifier.size(28.dp))
                        }
                        Box(
                            modifier = Modifier
                                .size(54.dp)
                                .clip(CircleShape)
                                .border(1.8.dp, Color.White, CircleShape)
                                .clickable(onClick = state.onTogglePlay)
                                .testTag("btn_full_play_pause"),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = if (state.isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                                contentDescription = if (state.isPlaying) "Pause" else "Play",
                                tint = Color.White,
                                modifier = Modifier.size(28.dp)
                            )
                        }
                        IconButton(onClick = state.onNext, modifier = Modifier.size(48.dp).testTag("btn_full_next")) {
                            Icon(Icons.Default.FastForward, contentDescription = "Next", tint = Color.White, modifier = Modifier.size(28.dp))
                        }
                        IconButton(onClick = state.onToggleShuffle, modifier = Modifier.size(48.dp).testTag("btn_full_shuffle")) {
                            Icon(
                                imageVector = Icons.Default.Shuffle,
                                contentDescription = "Shuffle",
                                tint = if (state.isShuffle) Color(0xFF86EFAC) else Color.White.copy(alpha = 0.82f),
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))
            Text(
                text = "${artist} • ${album}",
                color = Color.White.copy(alpha = 0.72f),
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(14.dp))
        }
    }
}

// 2. EMERALD ARC (Free) - Moody blurred portrait backdrop + U-arch art + glowing green curved arc slider
@Composable
fun EmeraldArcPlayerLayout(state: PlayerThemeUiState) {
    val track = state.track
    val totalMs = effectiveTrackDurationMs(state)
    val green = Color(0xFF22E575)
    val artist = cleanArtistName(track.artist)
    val album = cleanAlbumName(track.album)
    val frac = (state.currentPosMs.toFloat() / totalMs.toFloat()).coerceIn(0f, 1f)

    Box(modifier = Modifier.fillMaxSize().background(Color(0xFF101315))) {
        if (track.coverArt.isNotBlank()) {
            AsyncImage(
                model = track.coverArt,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize().blur(28.dp).alpha(0.45f)
            )
        } else {
            Image(
                painter = painterResource(id = R.drawable.img_theme_valley_river),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize().blur(22.dp).alpha(0.35f)
            )
        }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        listOf(
                            Color(0xFF0E1412).copy(alpha = 0.75f),
                            Color(0xFF0A1410).copy(alpha = 0.65f),
                            Color(0xFF0E0E10).copy(alpha = 0.88f)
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
                subtitleText = album,
                accentTint = green
            )

            Spacer(modifier = Modifier.height(6.dp))

            if (state.showLyricsInline) {
                ThemeInlineLyricsCard(
                    state = state,
                    accentColor = green,
                    modifier = Modifier.fillMaxWidth().height(290.dp)
                )
            } else {
                // U-Arch Artwork + Semi-Circular Curved Arc Seek Slider
                BoxWithConstraints(
                    modifier = Modifier.fillMaxWidth().height(295.dp),
                    contentAlignment = Alignment.TopCenter
                ) {
                    val artW = (maxWidth - 88.dp).coerceIn(190.dp, 240.dp)
                    val artH = 248.dp

                    ThemeArtworkImage(
                        track = track,
                        fallbackDrawableRes = R.drawable.img_theme_valley_river,
                        modifier = Modifier
                            .width(artW)
                            .height(artH)
                            .clip(RoundedCornerShape(bottomStart = artW / 2, bottomEnd = artW / 2))
                            .clickable { state.onToggleInlineLyrics() }
                    )

                    // Left / Right curved arc timestamps
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 6.dp, end = 6.dp, top = 112.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(formatThemeTimestamp(state.currentPosMs), color = Color.White.copy(alpha = 0.85f), fontSize = 11.5.sp)
                        Text(formatThemeTimestamp(totalMs), color = Color.White.copy(alpha = 0.85f), fontSize = 11.5.sp)
                    }

                    // Bottom Semicircle Arc Seekbar hugging the U-shaped art
                    val arcDiameter = artW + 34.dp
                    Canvas(
                        modifier = Modifier
                            .padding(top = artH - arcDiameter / 2f - 10.dp)
                            .size(arcDiameter)
                            .pointerInput(totalMs) {
                                detectTapGestures { pos ->
                                    val cx = size.width / 2f
                                    val cy = size.height / 2f
                                    val angleDeg = Math.toDegrees(atan2((pos.y - cy).toDouble(), (pos.x - cx).toDouble())).toFloat()
                                    val normDeg = if (angleDeg < 0f) angleDeg + 360f else angleDeg
                                    if (normDeg in 0f..180f) {
                                        val f = ((180f - normDeg) / 180f).coerceIn(0f, 1f)
                                        state.onSeek((f * totalMs).toLong())
                                    }
                                }
                            }
                            .pointerInput(totalMs) {
                                detectDragGestures { change, _ ->
                                    change.consume()
                                    val cx = size.width / 2f
                                    val cy = size.height / 2f
                                    val angleDeg = Math.toDegrees(atan2((change.position.y - cy).toDouble(), (change.position.x - cx).toDouble())).toFloat()
                                    val normDeg = if (angleDeg < 0f) angleDeg + 360f else angleDeg
                                    val clamped = normDeg.coerceIn(0f, 180f)
                                    val f = ((180f - clamped) / 180f).coerceIn(0f, 1f)
                                    state.onSeek((f * totalMs).toLong())
                                }
                            }
                            .testTag("full_player_slider")
                    ) {
                        val stroke = 3.5.dp.toPx()
                        val arcSize = Size(size.width - stroke, size.height - stroke)
                        val tl = Offset(stroke / 2f, stroke / 2f)

                        // Inactive light mint arc along bottom half (180 -> 0 clockwise = sweep -180 from 180)
                        drawArc(
                            color = Color(0xFFD1FAE5).copy(alpha = 0.72f),
                            startAngle = 180f,
                            sweepAngle = -180f,
                            useCenter = false,
                            topLeft = tl,
                            size = arcSize,
                            style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round)
                        )
                        // Active emerald green sweep from left (180 deg) downward-right
                        drawArc(
                            color = green,
                            startAngle = 180f,
                            sweepAngle = -180f * frac,
                            useCenter = false,
                            topLeft = tl,
                            size = arcSize,
                            style = Stroke(width = 4.5.dp.toPx(), cap = StrokeCap.Round)
                        )
                        // Glowing thumb ring
                        val thumbAngleRad = (180f - 180f * frac) * (PI / 180.0)
                        val r = arcSize.width / 2f
                        val cx = size.width / 2f + (r * cos(thumbAngleRad)).toFloat()
                        val cy = size.height / 2f + (r * sin(thumbAngleRad)).toFloat()
                        drawCircle(color = green, radius = 7.dp.toPx(), center = Offset(cx, cy))
                        drawCircle(color = Color(0xFF0A1410), radius = 3.dp.toPx(), center = Offset(cx, cy))
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Emerald title + crisp serif artist + ThemeLogoIcon next to Heart
            Text(
                text = track.title,
                color = green,
                fontSize = 21.sp,
                fontWeight = FontWeight.Medium,
                fontFamily = FontFamily.Serif,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = artist,
                color = Color.White,
                fontSize = 14.5.sp,
                fontFamily = FontFamily.Serif,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center
            )

            Spacer(modifier = Modifier.height(18.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                ThemeActionHeartAndThemePair(
                    track = track,
                    onToggleFavorite = state.onToggleFavorite,
                    onOpenPlayerThemes = state.onOpenPlayerThemes,
                    iconTint = Color.White,
                    themeAccentTint = green,
                    activeHeartTint = green
                )
                IconButton(onClick = state.onPrev, modifier = Modifier.size(48.dp).testTag("btn_full_prev")) {
                    Icon(Icons.Default.SkipPrevious, contentDescription = "Previous", tint = Color.White, modifier = Modifier.size(28.dp))
                }
                Box(
                    modifier = Modifier
                        .size(56.dp)
                        .clip(CircleShape)
                        .background(green)
                        .clickable(onClick = state.onTogglePlay)
                        .testTag("btn_full_play_pause"),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (state.isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                        contentDescription = if (state.isPlaying) "Pause" else "Play",
                        tint = Color.Black,
                        modifier = Modifier.size(30.dp)
                    )
                }
                IconButton(onClick = state.onNext, modifier = Modifier.size(48.dp).testTag("btn_full_next")) {
                    Icon(Icons.Default.SkipNext, contentDescription = "Next", tint = Color.White, modifier = Modifier.size(28.dp))
                }
                IconButton(onClick = state.onToggleShuffle, modifier = Modifier.size(48.dp).testTag("btn_full_shuffle")) {
                    Icon(
                        imageVector = Icons.Default.Shuffle,
                        contentDescription = "Shuffle",
                        tint = if (state.isShuffle) green else Color.White.copy(alpha = 0.8f),
                        modifier = Modifier.size(22.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(18.dp))
            Text(
                text = album,
                color = Color.White.copy(alpha = 0.72f),
                fontSize = 13.sp,
                fontFamily = FontFamily.Serif,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(10.dp))
        }
    }
}

// 3. STUDIO PIANO (PRO) - Studio piano background, centered title/artist + heart, outlined play, white bottom LYRICS sheet tab
@Composable
fun StudioPianoPlayerLayout(state: PlayerThemeUiState) {
    val track = state.track
    val totalMs = effectiveTrackDurationMs(state)
    val artist = cleanArtistName(track.artist)
    val album = cleanAlbumName(track.album)

    Box(modifier = Modifier.fillMaxSize().background(Color(0xFF1F2227))) {
        Image(
            painter = painterResource(id = R.drawable.img_theme_studio_piano),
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
                            Color.Black.copy(alpha = 0.35f),
                            Color.Black.copy(alpha = 0.45f),
                            Color.Black.copy(alpha = 0.65f)
                        )
                    )
                )
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .padding(horizontal = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            ThemedTopHeaderWithWallpaper(
                state = state,
                textColor = Color.White,
                subtitleText = album,
                accentTint = Color(0xFFEF4444)
            )

            if (state.showLyricsInline) {
                ThemeInlineLyricsCard(
                    state = state,
                    accentColor = Color(0xFFEF4444),
                    modifier = Modifier.fillMaxWidth().weight(1f).padding(vertical = 10.dp)
                )
            } else {
                Spacer(modifier = Modifier.weight(1f))
            }

            // Title & artist centered with Heart + ThemeLogoIcon on right
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Spacer(modifier = Modifier.width(48.dp))
                Column(
                    modifier = Modifier.weight(1f),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = track.title,
                        color = Color.White,
                        fontSize = 22.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = artist,
                        color = Color.White.copy(alpha = 0.88f),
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
                    themeAccentTint = Color(0xFFEF4444),
                    activeHeartTint = Color(0xFFEF4444)
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            ThinThemeSeekBar(
                currentPosMs = state.currentPosMs,
                durationMs = totalMs,
                onSeek = state.onSeek,
                activeColor = Color.White,
                inactiveColor = Color.White.copy(alpha = 0.40f),
                thumbColor = Color.White
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(formatThemeTimestamp(state.currentPosMs), color = Color.White.copy(alpha = 0.85f), fontSize = 11.sp)
                Text(formatRemainingTimestamp(state.currentPosMs, totalMs), color = Color.White.copy(alpha = 0.85f), fontSize = 11.sp)
            }

            Spacer(modifier = Modifier.height(12.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = state.onToggleShuffle, modifier = Modifier.size(48.dp).testTag("btn_full_shuffle")) {
                    Icon(Icons.Default.Shuffle, contentDescription = "Shuffle", tint = if (state.isShuffle) Color(0xFFEF4444) else Color.White, modifier = Modifier.size(22.dp))
                }
                IconButton(onClick = state.onPrev, modifier = Modifier.size(48.dp).testTag("btn_full_prev")) {
                    Icon(Icons.Default.SkipPrevious, contentDescription = "Previous", tint = Color.White, modifier = Modifier.size(30.dp))
                }
                Box(
                    modifier = Modifier
                        .size(62.dp)
                        .clip(CircleShape)
                        .border(2.dp, Color.White, CircleShape)
                        .clickable(onClick = state.onTogglePlay)
                        .testTag("btn_full_play_pause"),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (state.isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                        contentDescription = if (state.isPlaying) "Pause" else "Play",
                        tint = Color.White,
                        modifier = Modifier.size(32.dp)
                    )
                }
                IconButton(onClick = state.onNext, modifier = Modifier.size(48.dp).testTag("btn_full_next")) {
                    Icon(Icons.Default.SkipNext, contentDescription = "Next", tint = Color.White, modifier = Modifier.size(30.dp))
                }
                IconButton(onClick = state.onToggleRepeat, modifier = Modifier.size(48.dp).testTag("btn_full_repeat")) {
                    Icon(
                        imageVector = if (state.repeatMode == RepeatMode.ONE) Icons.Default.RepeatOne else Icons.Default.Repeat,
                        contentDescription = "Repeat",
                        tint = if (state.repeatMode != RepeatMode.OFF) Color(0xFFEF4444) else Color.White,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                IconButton(onClick = state.onOpenEqualizer, modifier = Modifier.size(48.dp)) {
                    Icon(Icons.Default.Tune, contentDescription = "Equalizer", tint = Color.White, modifier = Modifier.size(20.dp))
                }
                IconButton(onClick = state.onOpenQueue, modifier = Modifier.size(48.dp)) {
                    Icon(Icons.Default.QueueMusic, contentDescription = "Queue", tint = Color.White, modifier = Modifier.size(20.dp))
                }
            }

            // Signature white bottom LYRICS drawer tab
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { state.onToggleInlineLyrics() },
                shape = RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp),
                color = Color.White
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = if (state.showLyricsInline) "HIDE LYRICS" else "LYRICS",
                        color = Color(0xFF1F2937),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.8.sp
                    )
                    Icon(
                        imageVector = if (state.showLyricsInline) Icons.Default.KeyboardArrowDown else Icons.Default.KeyboardArrowUp,
                        contentDescription = "Toggle Lyrics",
                        tint = Color(0xFF1F2937),
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}

// 4. MONOCHROME FRAME (PRO) - Desaturated backdrop + tall sharp-bordered frosted frame + output footer
@Composable
fun MonochromeGlassPlayerLayout(state: PlayerThemeUiState) {
    val track = state.track
    val totalMs = effectiveTrackDurationMs(state)
    val artist = cleanArtistName(track.artist)
    val album = cleanAlbumName(track.album)
    val bwFilter = remember { ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(0f) }) }

    Box(modifier = Modifier.fillMaxSize().background(Color(0xFF262626))) {
        if (track.coverArt.isNotBlank()) {
            AsyncImage(
                model = track.coverArt,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                colorFilter = bwFilter,
                modifier = Modifier.fillMaxSize().blur(26.dp).alpha(0.55f)
            )
        } else {
            Image(
                painter = painterResource(id = R.drawable.img_theme_studio_piano),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                colorFilter = bwFilter,
                modifier = Modifier.fillMaxSize().blur(24.dp).alpha(0.45f)
            )
        }
        Box(modifier = Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.42f)))

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .padding(horizontal = 26.dp, vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(4.dp),
                color = Color(0xFF6B6B6B).copy(alpha = 0.36f),
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.55f))
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 14.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        IconButton(onClick = state.onClose, modifier = Modifier.size(48.dp).testTag("btn_close_full_player")) {
                            Icon(Icons.Default.KeyboardArrowDown, contentDescription = "Minimize", tint = Color.White)
                        }
                        Column(
                            modifier = Modifier.weight(1f),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = "PLAYING FROM PLAYLIST",
                                color = Color.White.copy(alpha = 0.78f),
                                fontSize = 9.5.sp,
                                letterSpacing = 1.sp
                            )
                            Text(
                                text = album,
                                color = Color.White,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        WallpaperLogoIcon(
                            onClick = state.onOpenWallpapers,
                            tint = Color.White,
                            accentTint = Color(0xFFD4D4D8),
                            tag = "btn_now_playing_wallpaper_logo"
                        )
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    if (state.showLyricsInline) {
                        ThemeInlineLyricsCard(
                            state = state,
                            accentColor = Color.White,
                            cardBg = Color.Black.copy(alpha = 0.45f),
                            modifier = Modifier.fillMaxWidth().aspectRatio(1f)
                        )
                    } else {
                        ThemeArtworkImage(
                            track = track,
                            fallbackDrawableRes = R.drawable.img_theme_studio_piano,
                            grayscale = true,
                            accentFallback = Color.White,
                            bgFallback = Color(0xFF1F1F1F),
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(1f)
                                .clickable { state.onToggleInlineLyrics() }
                        )
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = track.title,
                                color = Color.White,
                                fontSize = 15.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = artist,
                                color = Color.White.copy(alpha = 0.72f),
                                fontSize = 12.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        ThemeActionHeartAndThemePair(
                            track = track,
                            onToggleFavorite = state.onToggleFavorite,
                            onOpenPlayerThemes = state.onOpenPlayerThemes,
                            iconTint = Color.White,
                            themeAccentTint = Color(0xFFE4E4E7),
                            activeHeartTint = Color.White
                        )
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(formatThemeTimestamp(state.currentPosMs), color = Color.White.copy(alpha = 0.8f), fontSize = 11.sp)
                        Text(formatRemainingTimestamp(state.currentPosMs, totalMs), color = Color.White.copy(alpha = 0.8f), fontSize = 11.sp)
                    }
                    ThinThemeSeekBar(
                        currentPosMs = state.currentPosMs,
                        durationMs = totalMs,
                        onSeek = state.onSeek,
                        activeColor = Color.White,
                        inactiveColor = Color(0xFFE4E4E7).copy(alpha = 0.35f),
                        thumbColor = Color.White,
                        thumbRadiusDp = 4.dp
                    )

                    Spacer(modifier = Modifier.height(10.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(onClick = state.onToggleShuffle, modifier = Modifier.size(48.dp).testTag("btn_full_shuffle")) {
                            Icon(Icons.Default.Shuffle, contentDescription = "Shuffle", tint = if (state.isShuffle) Color.White else Color.White.copy(alpha = 0.6f), modifier = Modifier.size(20.dp))
                        }
                        IconButton(onClick = state.onPrev, modifier = Modifier.size(48.dp).testTag("btn_full_prev")) {
                            Icon(Icons.Default.SkipPrevious, contentDescription = "Previous", tint = Color.White, modifier = Modifier.size(28.dp))
                        }
                        Box(
                            modifier = Modifier
                                .size(56.dp)
                                .clip(CircleShape)
                                .border(1.8.dp, Color.White, CircleShape)
                                .clickable(onClick = state.onTogglePlay)
                                .testTag("btn_full_play_pause"),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = if (state.isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                                contentDescription = if (state.isPlaying) "Pause" else "Play",
                                tint = Color.White,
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
                                tint = if (state.repeatMode != RepeatMode.OFF) Color.White else Color.White.copy(alpha = 0.6f),
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { state.onOpenQueue() }
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Icon(Icons.Default.SpeakerGroup, contentDescription = null, tint = Color.White.copy(alpha = 0.75f), modifier = Modifier.size(15.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Queue • ${track.bitrate}", color = Color.White.copy(alpha = 0.75f), fontSize = 11.sp)
                    }
                }
            }
        }
    }
}

// 5. MOUNTAIN TAUPE (PRO) - Misty mountain blur + centered dark taupe card + live AudioManager volume bar
@Composable
fun MountainTaupePlayerLayout(state: PlayerThemeUiState) {
    val track = state.track
    val totalMs = effectiveTrackDurationMs(state)
    val artist = cleanArtistName(track.artist)

    Box(modifier = Modifier.fillMaxSize().background(Color(0xFF9E948C))) {
        Image(
            painter = painterResource(id = R.drawable.img_template_lofi_mountain),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize().blur(18.dp)
        )
        Box(modifier = Modifier.fillMaxSize().background(Color(0xFF3E3531).copy(alpha = 0.25f)))

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .padding(horizontal = 24.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            ThemedTopHeaderWithWallpaper(
                state = state,
                textColor = Color.White,
                accentTint = Color(0xFFD6CCC2)
            )

            Spacer(modifier = Modifier.weight(1f))

            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(24.dp),
                color = Color(0xFF4A403B).copy(alpha = 0.88f),
                shadowElevation = 10.dp
            ) {
                Column(modifier = Modifier.padding(20.dp)) {
                    if (state.showLyricsInline) {
                        ThemeInlineLyricsCard(
                            state = state,
                            accentColor = Color(0xFFFDE68A),
                            modifier = Modifier.fillMaxWidth().aspectRatio(1f)
                        )
                    } else {
                        ThemeArtworkImage(
                            track = track,
                            fallbackDrawableRes = R.drawable.img_template_lofi_mountain,
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(1f)
                                .clip(RoundedCornerShape(14.dp))
                                .clickable { state.onToggleInlineLyrics() }
                        )
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = track.title,
                                color = Color.White,
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = artist,
                                color = Color.White.copy(alpha = 0.78f),
                                fontSize = 13.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        ThemeActionHeartAndThemePair(
                            track = track,
                            onToggleFavorite = state.onToggleFavorite,
                            onOpenPlayerThemes = state.onOpenPlayerThemes,
                            iconTint = Color.White,
                            themeAccentTint = Color(0xFFFDE68A)
                        )
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    ThinThemeSeekBar(
                        currentPosMs = state.currentPosMs,
                        durationMs = totalMs,
                        onSeek = state.onSeek,
                        activeColor = Color.White,
                        inactiveColor = Color.White.copy(alpha = 0.30f),
                        thumbColor = Color.White
                    )

                    Spacer(modifier = Modifier.height(10.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(onClick = state.onPrev, modifier = Modifier.size(48.dp).testTag("btn_full_prev")) {
                            Icon(Icons.Default.SkipPrevious, contentDescription = "Previous", tint = Color.White, modifier = Modifier.size(30.dp))
                        }
                        IconButton(onClick = state.onTogglePlay, modifier = Modifier.size(56.dp).testTag("btn_full_play_pause")) {
                            Icon(
                                imageVector = if (state.isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                                contentDescription = if (state.isPlaying) "Pause" else "Play",
                                tint = Color.White,
                                modifier = Modifier.size(38.dp)
                            )
                        }
                        IconButton(onClick = state.onNext, modifier = Modifier.size(48.dp).testTag("btn_full_next")) {
                            Icon(Icons.Default.SkipNext, contentDescription = "Next", tint = Color.White, modifier = Modifier.size(30.dp))
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    // Live System Volume Bar matching reference screenshot
                    LiveSystemVolumeSlider(tintColor = Color.White)
                }
            }

            Spacer(modifier = Modifier.weight(1f))
        }
    }
}

// 6. COBALT BLOSSOM (PRO) - Deep royal cobalt blue gradient + soft blue card + bottom live lyric line
@Composable
fun CobaltBlossomPlayerLayout(state: PlayerThemeUiState) {
    val track = state.track
    val totalMs = effectiveTrackDurationMs(state)
    val artist = cleanArtistName(track.artist)
    val quoteText = currentLyricExcerpt(state.lyricsState, state.activeLineIndex, track)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(Color(0xFF1A4FC7), Color(0xFF143E9E), Color(0xFF0A2463))
                )
            )
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .padding(horizontal = 22.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            ThemedTopHeaderWithWallpaper(
                state = state,
                textColor = Color.White,
                accentTint = Color(0xFF93C5FD)
            )

            Spacer(modifier = Modifier.weight(1f))

            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(28.dp),
                color = Color(0xFF4C76CD),
                shadowElevation = 12.dp
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Icon(
                            imageVector = Icons.Default.MoreHoriz,
                            contentDescription = "Equalizer",
                            tint = Color.White,
                            modifier = Modifier
                                .size(28.dp)
                                .clickable { state.onOpenEqualizer() }
                        )
                        Text(
                            text = cleanAlbumName(track.album),
                            color = Color.White.copy(alpha = 0.8f),
                            fontSize = 11.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    if (state.showLyricsInline) {
                        ThemeInlineLyricsCard(
                            state = state,
                            accentColor = Color(0xFFBFDBFE),
                            cardBg = Color(0xFF284D9E),
                            modifier = Modifier.fillMaxWidth().aspectRatio(1f)
                        )
                    } else {
                        ThemeArtworkImage(
                            track = track,
                            fallbackDrawableRes = R.drawable.img_theme_daisy_turquoise,
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(1f)
                                .clip(RoundedCornerShape(16.dp))
                                .clickable { state.onToggleInlineLyrics() }
                        )
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = track.title,
                                color = Color.White,
                                fontSize = 19.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = artist,
                                color = Color.White.copy(alpha = 0.85f),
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
                            themeAccentTint = Color(0xFF93C5FD),
                            activeHeartTint = Color(0xFFEF4444)
                        )
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    ThinThemeSeekBar(
                        currentPosMs = state.currentPosMs,
                        durationMs = totalMs,
                        onSeek = state.onSeek,
                        activeColor = Color.White,
                        inactiveColor = Color.White.copy(alpha = 0.35f),
                        thumbColor = Color.White
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(onClick = state.onToggleShuffle, modifier = Modifier.size(48.dp).testTag("btn_full_shuffle")) {
                            Icon(Icons.Default.Shuffle, contentDescription = "Shuffle", tint = if (state.isShuffle) Color(0xFFBFDBFE) else Color.White, modifier = Modifier.size(22.dp))
                        }
                        IconButton(onClick = state.onPrev, modifier = Modifier.size(48.dp).testTag("btn_full_prev")) {
                            Icon(Icons.Default.FastRewind, contentDescription = "Previous", tint = Color.White, modifier = Modifier.size(26.dp))
                        }
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .background(Color.White)
                                .clickable(onClick = state.onTogglePlay)
                                .testTag("btn_full_play_pause"),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = if (state.isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                                contentDescription = if (state.isPlaying) "Pause" else "Play",
                                tint = Color(0xFF0A2463),
                                modifier = Modifier.size(28.dp)
                            )
                        }
                        IconButton(onClick = state.onNext, modifier = Modifier.size(48.dp).testTag("btn_full_next")) {
                            Icon(Icons.Default.FastForward, contentDescription = "Next", tint = Color.White, modifier = Modifier.size(26.dp))
                        }
                        IconButton(onClick = state.onToggleRepeat, modifier = Modifier.size(48.dp).testTag("btn_full_repeat")) {
                            Icon(
                                imageVector = if (state.repeatMode == RepeatMode.ONE) Icons.Default.RepeatOne else Icons.Default.Repeat,
                                contentDescription = "Repeat",
                                tint = if (state.repeatMode != RepeatMode.OFF) Color(0xFFBFDBFE) else Color.White,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))
                    HorizontalDivider(color = Color.White.copy(alpha = 0.55f), thickness = 1.dp)
                    Spacer(modifier = Modifier.height(14.dp))

                    Text(
                        text = quoteText.uppercase(),
                        color = Color.White,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        lineHeight = 16.sp
                    )
                }
            }

            Spacer(modifier = Modifier.weight(1f))
        }
    }
}

// 7. SUNSET PILL (PRO) - Twilight sunset gradient + big square art + sliding timestamp pill + 10s skip + bottom EQ/Lyrics/Queue
@Composable
fun SunsetPillPlayerLayout(state: PlayerThemeUiState) {
    val track = state.track
    val totalMs = effectiveTrackDurationMs(state)
    val artist = cleanArtistName(track.artist)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(Color(0xFF4C3C5E), Color(0xFF7D5346), Color(0xFF6B3E26))
                )
            )
    ) {
        Image(
            painter = painterResource(id = R.drawable.img_template_sunset_chill),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize().blur(26.dp).alpha(0.32f)
        )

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
                accentTint = Color(0xFFFDBA74)
            )

            Spacer(modifier = Modifier.height(8.dp))

            if (state.showLyricsInline) {
                ThemeInlineLyricsCard(
                    state = state,
                    accentColor = Color(0xFFFDBA74),
                    modifier = Modifier.fillMaxWidth().weight(1f)
                )
            } else {
                ThemeArtworkImage(
                    track = track,
                    fallbackDrawableRes = R.drawable.img_template_sunset_chill,
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .clip(RoundedCornerShape(16.dp))
                        .clickable { state.onToggleInlineLyrics() }
                )
            }

            Spacer(modifier = Modifier.height(18.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = track.title,
                        color = Color.White,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = artist,
                        color = Color.White.copy(alpha = 0.78f),
                        fontSize = 13.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                ThemeActionHeartAndThemePair(
                    track = track,
                    onToggleFavorite = state.onToggleFavorite,
                    onOpenPlayerThemes = state.onOpenPlayerThemes,
                    iconTint = Color.White,
                    themeAccentTint = Color(0xFFFDBA74)
                )
                IconButton(onClick = { state.onOpenMusicTrim(track) }, modifier = Modifier.size(48.dp)) {
                    Icon(Icons.Default.MoreHoriz, contentDescription = "Trim audio", tint = Color.White)
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // 10s Rewind | Sliding White Pill Timestamp Seekbar | 10s Forward
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                IconButton(
                    onClick = { state.onSeek((state.currentPosMs - 10_000L).coerceAtLeast(0L)) },
                    modifier = Modifier.size(48.dp).testTag("btn_full_rewind_10")
                ) {
                    Icon(Icons.Default.Replay10, contentDescription = "Rewind 10 seconds", tint = Color.White, modifier = Modifier.size(24.dp))
                }
                PillTimestampSeekBar(
                    currentPosMs = state.currentPosMs,
                    durationMs = totalMs,
                    onSeek = state.onSeek,
                    modifier = Modifier.weight(1f)
                )
                IconButton(
                    onClick = { state.onSeek((state.currentPosMs + 10_000L).coerceAtMost(totalMs)) },
                    modifier = Modifier.size(48.dp).testTag("btn_full_forward_10")
                ) {
                    Icon(Icons.Default.Forward10, contentDescription = "Forward 10 seconds", tint = Color.White, modifier = Modifier.size(24.dp))
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = state.onToggleShuffle, modifier = Modifier.size(48.dp).testTag("btn_full_shuffle")) {
                    Icon(Icons.Default.Shuffle, contentDescription = "Shuffle", tint = if (state.isShuffle) Color(0xFFFDBA74) else Color.White.copy(alpha = 0.72f))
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
                        tint = Color(0xFF4A2C22),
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
                        tint = if (state.repeatMode != RepeatMode.OFF) Color(0xFFFDBA74) else Color.White.copy(alpha = 0.72f)
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = state.onOpenEqualizer, modifier = Modifier.size(48.dp)) {
                    Icon(Icons.Default.Tune, contentDescription = "Equalizer", tint = Color.White.copy(alpha = 0.85f))
                }
                Row(
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { state.onToggleInlineLyrics() }
                        .padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Default.Subtitles, contentDescription = null, tint = Color.White.copy(alpha = 0.85f), modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Lyrics", color = Color.White.copy(alpha = 0.85f), fontSize = 13.sp, fontWeight = FontWeight.Medium)
                }
                IconButton(onClick = state.onOpenQueue, modifier = Modifier.size(48.dp)) {
                    Icon(Icons.Default.QueueMusic, contentDescription = "Queue", tint = Color.White.copy(alpha = 0.85f))
                }
            }
        }
    }
}
