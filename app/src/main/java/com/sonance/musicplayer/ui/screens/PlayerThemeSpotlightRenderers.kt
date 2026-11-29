package com.sonance.musicplayer.ui.screens

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode as AnimRepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.sonance.musicplayer.R
import com.sonance.musicplayer.model.RepeatMode
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

// 15. VIOLET PULSE (Free - Image 11): Neon purple halo ring, arc seekbar, floating notes, dot-matrix EQ, aurora waves
@Composable
fun VioletPulsePlayerLayout(state: PlayerThemeUiState) {
    val track = state.track
    val totalMs = effectiveTrackDurationMs(state)
    val artist = cleanArtistName(track.artist)
    val violetBright = Color(0xFFA855F7)
    val violetNeon = Color(0xFFC084FC)
    val violetDeep = Color(0xFF130824)
    val frac = (state.currentPosMs.toFloat() / totalMs.toFloat()).coerceIn(0f, 1f)

    val waveAnim = rememberInfiniteTransition(label = "violet_pulse")
    val phase by waveAnim.animateFloat(
        initialValue = 0f,
        targetValue = (2f * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2200, easing = LinearEasing),
            repeatMode = AnimRepeatMode.Restart
        ),
        label = "violet_phase"
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(Color(0xFF2D1252), Color(0xFF1A0B33), violetDeep, Color(0xFF0A0514))
                )
            )
    ) {
        if (track.coverArt.isNotBlank()) {
            AsyncImage(
                model = track.coverArt,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize().blur(30.dp).alpha(0.22f)
            )
        }

        // Ambient violet aura + bottom glowing aurora waves
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            drawCircle(
                brush = Brush.radialGradient(
                    listOf(violetBright.copy(alpha = 0.28f), Color.Transparent),
                    center = Offset(w * 0.5f, h * 0.30f),
                    radius = w * 0.65f
                ),
                radius = w * 0.65f,
                center = Offset(w * 0.5f, h * 0.30f)
            )

            // Floating translucent purple music notes flanking the center artwork
            drawFloatingMusicNote(Offset(w * 0.14f, h * 0.16f), 11.dp.toPx(), violetNeon.copy(alpha = 0.52f))
            drawFloatingMusicNote(Offset(w * 0.85f, h * 0.20f), 12.dp.toPx(), violetNeon.copy(alpha = 0.55f))
            drawFloatingMusicNote(Offset(w * 0.08f, h * 0.34f), 9.dp.toPx(), violetBright.copy(alpha = 0.45f))
            drawFloatingMusicNote(Offset(w * 0.89f, h * 0.35f), 10.dp.toPx(), violetBright.copy(alpha = 0.45f))

            // Smooth bottom aurora ribbon waves
            for (layer in 0..2) {
                val path = Path()
                val baseY = h * (0.88f + layer * 0.03f)
                val amp = (14f - layer * 2.5f).dp.toPx()
                path.moveTo(0f, baseY)
                var x = 0f
                val step = w / 28f
                while (x <= w + step) {
                    val norm = x / w
                    val y = baseY + sin(norm * 2.2f * PI.toFloat() + phase + layer * 1.1f) * amp
                    path.lineTo(x, y)
                    x += step
                }
                path.lineTo(w, h)
                path.lineTo(0f, h)
                path.close()
                drawPath(
                    path = path,
                    brush = Brush.verticalGradient(
                        listOf(
                            violetBright.copy(alpha = 0.22f - layer * 0.05f),
                            Color(0xFF4C1D95).copy(alpha = 0.12f)
                        )
                    )
                )
            }
        }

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
                accentTint = violetNeon
            )

            Spacer(modifier = Modifier.height(6.dp))

            if (state.showLyricsInline) {
                ThemeInlineLyricsCard(
                    state = state,
                    accentColor = violetNeon,
                    cardBg = Color(0xFF1F0D3B).copy(alpha = 0.78f),
                    modifier = Modifier.fillMaxWidth().height(270.dp)
                )
            } else {
                // Circular glowing purple portrait + curved arc seekbar around artwork
                BoxWithConstraints(
                    modifier = Modifier.fillMaxWidth().height(280.dp),
                    contentAlignment = Alignment.TopCenter
                ) {
                    val artDiam = (maxWidth - 110.dp).coerceIn(195.dp, 232.dp)
                    val arcDiam = artDiam + 42.dp

                    Box(
                        modifier = Modifier
                            .padding(top = 20.dp)
                            .size(artDiam)
                            .clip(CircleShape)
                            .border(3.dp, Brush.sweepGradient(listOf(violetNeon, violetBright, Color(0xFF7E22CE), violetNeon)), CircleShape)
                            .padding(6.dp)
                    ) {
                        ThemeArtworkImage(
                            track = track,
                            fallbackDrawableRes = R.drawable.preview_theme_violet_pulse,
                            accentFallback = violetNeon,
                            bgFallback = Color(0xFF230E3F),
                            modifier = Modifier
                                .fillMaxSize()
                                .clip(CircleShape)
                                .clickable { state.onToggleInlineLyrics() }
                        )
                    }

                    // Left / Right curved seekbar timestamps
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 128.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(formatThemeTimestamp(state.currentPosMs), color = Color.White.copy(alpha = 0.85f), fontSize = 11.5.sp)
                        Text(formatThemeTimestamp(totalMs), color = Color.White.copy(alpha = 0.85f), fontSize = 11.5.sp)
                    }

                    // Lower semicircle purple progress arc scrubber
                    Canvas(
                        modifier = Modifier
                            .padding(top = 0.dp)
                            .size(arcDiam)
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

                        drawArc(
                            color = violetNeon.copy(alpha = 0.25f),
                            startAngle = 180f,
                            sweepAngle = -180f,
                            useCenter = false,
                            topLeft = tl,
                            size = arcSize,
                            style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round)
                        )
                        drawArc(
                            color = violetBright,
                            startAngle = 180f,
                            sweepAngle = -180f * frac,
                            useCenter = false,
                            topLeft = tl,
                            size = arcSize,
                            style = Stroke(width = 4.dp.toPx(), cap = StrokeCap.Round)
                        )
                        val thumbRad = (180f - 180f * frac) * (PI / 180.0)
                        val r = arcSize.width / 2f
                        val tx = size.width / 2f + (r * cos(thumbRad)).toFloat()
                        val ty = size.height / 2f + (r * sin(thumbRad)).toFloat()
                        drawCircle(color = violetNeon.copy(alpha = 0.35f), radius = 10.dp.toPx(), center = Offset(tx, ty))
                        drawCircle(color = Color.White, radius = 5.5.dp.toPx(), center = Offset(tx, ty))
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            // Reactive purple dot-matrix visualizer strip
            DotMatrixSpectrumRow(
                isPlaying = state.isPlaying,
                phase = phase,
                dotColor = violetNeon,
                glowColor = violetBright,
                modifier = Modifier.fillMaxWidth(0.76f).height(46.dp)
            )

            Spacer(modifier = Modifier.height(10.dp))

            // Track Title & Purple Artist
            Text(
                text = track.title,
                color = Color.White,
                fontSize = 21.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(3.dp))
            Text(
                text = artist,
                color = violetNeon,
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center
            )

            Spacer(modifier = Modifier.height(12.dp))

            // Center Theme & Heart pair with crisp purple divider lines
            Row(
                modifier = Modifier.fillMaxWidth(0.84f),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(modifier = Modifier.weight(1f).height(1.dp).background(violetNeon.copy(alpha = 0.25f)))
                Spacer(modifier = Modifier.width(8.dp))
                ThemeActionHeartAndThemePair(
                    track = track,
                    onToggleFavorite = state.onToggleFavorite,
                    onOpenPlayerThemes = state.onOpenPlayerThemes,
                    iconTint = Color.White,
                    themeAccentTint = violetNeon,
                    activeHeartTint = violetBright
                )
                Spacer(modifier = Modifier.width(8.dp))
                Box(modifier = Modifier.weight(1f).height(1.dp).background(violetNeon.copy(alpha = 0.25f)))
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Transport Controls: Shuffle | Prev | Glowing Purple Play/Pause | Next | Repeat
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = state.onToggleShuffle, modifier = Modifier.size(48.dp).testTag("btn_full_shuffle")) {
                    Icon(
                        imageVector = Icons.Default.Shuffle,
                        contentDescription = "Shuffle",
                        tint = if (state.isShuffle) violetNeon else Color.White.copy(alpha = 0.78f),
                        modifier = Modifier.size(22.dp)
                    )
                }
                IconButton(onClick = state.onPrev, modifier = Modifier.size(48.dp).testTag("btn_full_prev")) {
                    Icon(Icons.Default.SkipPrevious, contentDescription = "Previous", tint = Color.White, modifier = Modifier.size(30.dp))
                }
                Box(
                    modifier = Modifier
                        .size(64.dp)
                        .clip(CircleShape)
                        .background(Brush.radialGradient(listOf(violetNeon, Color(0xFF7E22CE))))
                        .border(2.dp, Color.White.copy(alpha = 0.45f), CircleShape)
                        .clickable(onClick = state.onTogglePlay)
                        .testTag("btn_full_play_pause"),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (state.isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                        contentDescription = if (state.isPlaying) "Pause" else "Play",
                        tint = Color.White,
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
                        tint = if (state.repeatMode != RepeatMode.OFF) violetNeon else Color.White.copy(alpha = 0.78f),
                        modifier = Modifier.size(22.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))
        }
    }
}

// 16. GOLD NOIR LUXE (PRO - Image 12): Black & molten gold wave backdrop, floating gold headphones, double golden halo, gold dot-matrix EQ
@Composable
fun GoldLuxePlayerLayout(state: PlayerThemeUiState) {
    val track = state.track
    val totalMs = effectiveTrackDurationMs(state)
    val artist = cleanArtistName(track.artist)
    val gold = Color(0xFFF59E0B)
    val goldBright = Color(0xFFFDE68A)
    val goldDark = Color(0xFF78350F)

    val waveAnim = rememberInfiniteTransition(label = "gold_luxe")
    val phase by waveAnim.animateFloat(
        initialValue = 0f,
        targetValue = (2f * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2400, easing = LinearEasing),
            repeatMode = AnimRepeatMode.Restart
        ),
        label = "gold_phase"
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF070606))
    ) {
        if (track.coverArt.isNotBlank()) {
            AsyncImage(
                model = track.coverArt,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize().blur(30.dp).alpha(0.18f)
            )
        }

        // Black & gold silk ribbons, top-left luxury headphones graphic & floating gold music notes
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height

            // Warm gold radial spotlight behind portrait
            drawCircle(
                brush = Brush.radialGradient(
                    listOf(gold.copy(alpha = 0.24f), Color.Transparent),
                    center = Offset(w * 0.5f, h * 0.30f),
                    radius = w * 0.62f
                ),
                radius = w * 0.62f,
                center = Offset(w * 0.5f, h * 0.30f)
            )

            // Molten gold flowing silk waves at top-right and bottom
            for (i in 0..3) {
                val p = Path()
                val baseY = h * (0.14f + i * 0.025f)
                p.moveTo(0f, baseY + 18.dp.toPx())
                p.cubicTo(
                    w * 0.35f, baseY - 22.dp.toPx(),
                    w * 0.68f, baseY + 28.dp.toPx(),
                    w, baseY - 14.dp.toPx()
                )
                drawPath(
                    path = p,
                    color = goldBright.copy(alpha = 0.22f - i * 0.04f),
                    style = Stroke(width = (2.2f - i * 0.4f).dp.toPx())
                )
            }

            // Decorative top-left black & gold studio headphones matching Image 12
            rotate(degrees = -18f, pivot = Offset(w * 0.16f, h * 0.16f)) {
                val hx = w * 0.16f
                val hy = h * 0.16f
                val bandR = 26.dp.toPx()
                drawArc(
                    brush = Brush.linearGradient(listOf(goldBright, gold, goldDark)),
                    startAngle = 190f,
                    sweepAngle = 160f,
                    useCenter = false,
                    topLeft = Offset(hx - bandR, hy - bandR),
                    size = Size(bandR * 2f, bandR * 2f),
                    style = Stroke(width = 6.dp.toPx(), cap = StrokeCap.Round)
                )
                // Left earcup
                drawCircle(color = Color(0xFF141210), radius = 12.dp.toPx(), center = Offset(hx - bandR + 2.dp.toPx(), hy + 4.dp.toPx()))
                drawCircle(color = goldBright, radius = 12.dp.toPx(), center = Offset(hx - bandR + 2.dp.toPx(), hy + 4.dp.toPx()), style = Stroke(width = 2.2.dp.toPx()))
                // Right earcup
                drawCircle(color = Color(0xFF141210), radius = 12.dp.toPx(), center = Offset(hx + bandR - 2.dp.toPx(), hy + 4.dp.toPx()))
                drawCircle(color = goldBright, radius = 12.dp.toPx(), center = Offset(hx + bandR - 2.dp.toPx(), hy + 4.dp.toPx()), style = Stroke(width = 2.2.dp.toPx()))
            }

            // Floating gold notes
            drawFloatingMusicNote(Offset(w * 0.86f, h * 0.20f), 11.dp.toPx(), goldBright.copy(alpha = 0.65f))
            drawFloatingMusicNote(Offset(w * 0.12f, h * 0.36f), 9.dp.toPx(), gold.copy(alpha = 0.55f))
            drawFloatingMusicNote(Offset(w * 0.88f, h * 0.42f), 10.dp.toPx(), gold.copy(alpha = 0.55f))

            // Bottom obsidian & gold satin wave ribbons
            for (layer in 0..2) {
                val path = Path()
                val baseY = h * (0.90f + layer * 0.03f)
                val amp = (12f - layer * 2f).dp.toPx()
                path.moveTo(0f, baseY)
                var x = 0f
                val step = w / 28f
                while (x <= w + step) {
                    val norm = x / w
                    val y = baseY + cos(norm * 2.1f * PI.toFloat() + phase + layer) * amp
                    path.lineTo(x, y)
                    x += step
                }
                path.lineTo(w, h)
                path.lineTo(0f, h)
                path.close()
                drawPath(
                    path = path,
                    brush = Brush.verticalGradient(
                        listOf(
                            gold.copy(alpha = 0.26f - layer * 0.06f),
                            goldDark.copy(alpha = 0.15f)
                        )
                    )
                )
            }
        }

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
                accentTint = goldBright
            )

            Spacer(modifier = Modifier.height(8.dp))

            if (state.showLyricsInline) {
                ThemeInlineLyricsCard(
                    state = state,
                    accentColor = goldBright,
                    cardBg = Color(0xFF17120A).copy(alpha = 0.84f),
                    modifier = Modifier.fillMaxWidth().height(250.dp)
                )
            } else {
                // Double molten-gold ring portrait frame
                Box(
                    modifier = Modifier
                        .size(236.dp)
                        .clip(CircleShape)
                        .border(2.8.dp, Brush.sweepGradient(listOf(goldBright, gold, goldDark, goldBright)), CircleShape)
                        .padding(7.dp)
                        .border(1.4.dp, goldBright.copy(alpha = 0.55f), CircleShape)
                        .padding(5.dp)
                ) {
                    ThemeArtworkImage(
                        track = track,
                        fallbackDrawableRes = R.drawable.preview_theme_gold_luxe,
                        accentFallback = goldBright,
                        bgFallback = Color(0xFF161108),
                        modifier = Modifier
                            .fillMaxSize()
                            .clip(CircleShape)
                            .clickable { state.onToggleInlineLyrics() }
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Reactive gold dot-matrix EQ spectrum strip
            DotMatrixSpectrumRow(
                isPlaying = state.isPlaying,
                phase = phase,
                dotColor = goldBright,
                glowColor = gold,
                modifier = Modifier.fillMaxWidth(0.76f).height(46.dp)
            )

            Spacer(modifier = Modifier.height(10.dp))

            ThinThemeSeekBar(
                currentPosMs = state.currentPosMs,
                durationMs = totalMs,
                onSeek = state.onSeek,
                activeColor = gold,
                inactiveColor = Color.White.copy(alpha = 0.24f),
                thumbColor = goldBright,
                thumbRadiusDp = 5.5.dp,
                trackHeightDp = 3.dp
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(formatThemeTimestamp(state.currentPosMs), color = goldBright.copy(alpha = 0.88f), fontSize = 11.5.sp)
                Text(formatThemeTimestamp(totalMs), color = goldBright.copy(alpha = 0.88f), fontSize = 11.5.sp)
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Song Title & Gold Artist + Heart/Theme Logo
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
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = artist,
                        color = goldBright,
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center
                    )
                }
                ThemeActionHeartAndThemePair(
                    track = track,
                    onToggleFavorite = state.onToggleFavorite,
                    onOpenPlayerThemes = state.onOpenPlayerThemes,
                    iconTint = goldBright,
                    themeAccentTint = gold,
                    activeHeartTint = goldBright
                )
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Gold-rimmed Transport Controls: Shuffle | Prev | Play/Pause | Next | Repeat
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = state.onToggleShuffle, modifier = Modifier.size(48.dp).testTag("btn_full_shuffle")) {
                    Icon(
                        imageVector = Icons.Default.Shuffle,
                        contentDescription = "Shuffle",
                        tint = if (state.isShuffle) goldBright else Color.White.copy(alpha = 0.72f),
                        modifier = Modifier.size(22.dp)
                    )
                }
                IconButton(onClick = state.onPrev, modifier = Modifier.size(48.dp).testTag("btn_full_prev")) {
                    Icon(Icons.Default.SkipPrevious, contentDescription = "Previous", tint = goldBright, modifier = Modifier.size(30.dp))
                }
                Box(
                    modifier = Modifier
                        .size(64.dp)
                        .clip(CircleShape)
                        .background(Brush.radialGradient(listOf(Color(0xFF2D2310), Color(0xFF140F07))))
                        .border(2.2.dp, Brush.linearGradient(listOf(goldBright, gold)), CircleShape)
                        .clickable(onClick = state.onTogglePlay)
                        .testTag("btn_full_play_pause"),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (state.isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                        contentDescription = if (state.isPlaying) "Pause" else "Play",
                        tint = goldBright,
                        modifier = Modifier.size(34.dp)
                    )
                }
                IconButton(onClick = state.onNext, modifier = Modifier.size(48.dp).testTag("btn_full_next")) {
                    Icon(Icons.Default.SkipNext, contentDescription = "Next", tint = goldBright, modifier = Modifier.size(30.dp))
                }
                IconButton(onClick = state.onToggleRepeat, modifier = Modifier.size(48.dp).testTag("btn_full_repeat")) {
                    Icon(
                        imageVector = if (state.repeatMode == RepeatMode.ONE) Icons.Default.RepeatOne else Icons.Default.Repeat,
                        contentDescription = "Repeat",
                        tint = if (state.repeatMode != RepeatMode.OFF) goldBright else Color.White.copy(alpha = 0.72f),
                        modifier = Modifier.size(22.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))
        }
    }
}

@Composable
private fun DotMatrixSpectrumRow(
    isPlaying: Boolean,
    phase: Float,
    dotColor: Color,
    glowColor: Color,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val cols = 21
        val rows = 6
        val colStep = size.width / cols
        val rowStep = size.height / rows
        val dotRadius = 2.dp.toPx()

        for (c in 0 until cols) {
            val amp = if (isPlaying) {
                0.28f + 0.72f * abs(sin(phase * 1.4f + c * 0.55f))
            } else {
                val arch = 1f - abs(c - cols / 2f) / (cols / 2f)
                0.25f + 0.50f * arch
            }
            val litDots = (amp * rows).toInt().coerceIn(1, rows)
            val x = c * colStep + colStep / 2f
            for (r in 0 until rows) {
                val fromBottom = rows - 1 - r
                if (fromBottom < litDots) {
                    val y = r * rowStep + rowStep / 2f
                    val color = if (fromBottom >= rows - 2) glowColor else dotColor
                    drawCircle(
                        color = color.copy(alpha = 0.35f + 0.60f * (fromBottom.toFloat() / rows)),
                        radius = dotRadius,
                        center = Offset(x, y)
                    )
                }
            }
        }
    }
}

private fun DrawScope.drawFloatingMusicNote(origin: Offset, scalePx: Float, color: Color) {
    val headCenter = Offset(origin.x, origin.y + scalePx * 0.85f)
    drawCircle(color = color, radius = scalePx * 0.32f, center = headCenter)
    drawLine(
        color = color,
        start = Offset(headCenter.x + scalePx * 0.25f, headCenter.y),
        end = Offset(headCenter.x + scalePx * 0.25f, origin.y),
        strokeWidth = 2.dp.toPx(),
        cap = StrokeCap.Round
    )
    drawLine(
        color = color,
        start = Offset(headCenter.x + scalePx * 0.25f, origin.y),
        end = Offset(headCenter.x + scalePx * 0.80f, origin.y + scalePx * 0.28f),
        strokeWidth = 2.dp.toPx(),
        cap = StrokeCap.Round
    )
}
