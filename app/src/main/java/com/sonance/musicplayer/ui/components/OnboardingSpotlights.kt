package com.sonance.musicplayer.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Wallpaper
import androidx.compose.ui.res.painterResource
import com.sonance.musicplayer.R
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

enum class OnboardingSpotlightType {
    WALLPAPER,
    PLAYER_THEME
}

/**
 * High-contrast onboarding directional spotlight overlay pointing directly from the
 * circled Wallpaper or Music Theme icon to the prompt card, complete with an Exit (X) button.
 */
@Composable
fun OnboardingSpotlightOverlay(
    visible: Boolean,
    type: OnboardingSpotlightType,
    targetBounds: Rect?,
    accentColor: Color,
    onActionClick: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    AnimatedVisibility(
        visible = visible && targetBounds != null && !targetBounds.isEmpty,
        enter = fadeIn(tween(240)),
        exit = fadeOut(tween(180)),
        modifier = modifier
    ) {
        val bounds = targetBounds ?: return@AnimatedVisibility
        BackHandler(onBack = onDismiss)

        val density = LocalDensity.current
        val infiniteTransition = rememberInfiniteTransition(label = "spotlight_pulse")
        val pulse by infiniteTransition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(1150, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "spotlight_ring"
        )

        var cardWidthPx by remember { mutableIntStateOf(0) }
        var cardHeightPx by remember { mutableIntStateOf(0) }

        val title = when (type) {
            OnboardingSpotlightType.WALLPAPER -> "Choose App Wallpaper"
            OnboardingSpotlightType.PLAYER_THEME -> "Select Music Theme"
        }
        val subtitle = when (type) {
            OnboardingSpotlightType.WALLPAPER ->
                "Tap the Wallpaper logo highlighted here to personalize your Music Player background."
            OnboardingSpotlightType.PLAYER_THEME ->
                "Tap the Theme icon highlighted here to style your Now Playing player screen."
        }
        val ctaLabel = when (type) {
            OnboardingSpotlightType.WALLPAPER -> "Select Wallpaper"
            OnboardingSpotlightType.PLAYER_THEME -> "Choose Music Theme"
        }
        val cardIcon = when (type) {
            OnboardingSpotlightType.WALLPAPER -> Icons.Default.Wallpaper
            OnboardingSpotlightType.PLAYER_THEME -> Icons.Default.Palette
        }
        val exitTag = when (type) {
            OnboardingSpotlightType.WALLPAPER -> "btn_exit_wallpaper_prompt"
            OnboardingSpotlightType.PLAYER_THEME -> "btn_exit_theme_prompt"
        }
        val ctaTag = when (type) {
            OnboardingSpotlightType.WALLPAPER -> "btn_prompt_select_wallpaper"
            OnboardingSpotlightType.PLAYER_THEME -> "btn_prompt_select_theme"
        }

        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onDismiss
                )
                .testTag(
                    if (type == OnboardingSpotlightType.WALLPAPER) "overlay_wallpaper_prompt"
                    else "overlay_theme_prompt"
                )
        ) {
            val rootWidthPx = with(density) { maxWidth.toPx() }
            val rootHeightPx = with(density) { maxHeight.toPx() }
            val sideMarginPx = with(density) { 18.dp.toPx() }
            val topMarginPx = with(density) { 76.dp.toPx() }
            val bottomMarginPx = with(density) { 88.dp.toPx() }
            val gapPx = with(density) { 64.dp.toPx() }

            val targetCenter = bounds.center
            val placeBelow = targetCenter.y < rootHeightPx * 0.56f

            val estCardH = if (cardHeightPx > 0) cardHeightPx.toFloat() else with(density) { 188.dp.toPx() }
            val estCardW = if (cardWidthPx > 0) cardWidthPx.toFloat() else (rootWidthPx - sideMarginPx * 2f).coerceAtMost(with(density) { 360.dp.toPx() })

            val rawCardTop = if (placeBelow) {
                (bounds.bottom + gapPx).coerceAtMost(rootHeightPx - estCardH - bottomMarginPx)
            } else {
                (bounds.top - gapPx - estCardH).coerceAtLeast(topMarginPx)
            }
            val cardLeft = ((rootWidthPx - estCardW) / 2f)
                .coerceIn(sideMarginPx, (rootWidthPx - estCardW - sideMarginPx).coerceAtLeast(sideMarginPx))

            val cardCenterX = cardLeft + estCardW / 2f
            val cardAnchorY = if (placeBelow) rawCardTop else rawCardTop + estCardH

            // Scrim with cutout hole around the target Wallpaper/Theme icon + directional arrow
            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
            ) {
                drawRect(color = Color.Black.copy(alpha = 0.72f))

                val baseRadius = (maxOf(bounds.width, bounds.height) / 2f) + 6.dp.toPx()
                // Punch clear spotlight window on the icon
                drawCircle(
                    color = Color.Transparent,
                    radius = baseRadius,
                    center = targetCenter,
                    blendMode = BlendMode.Clear
                )

                // Outer pulsing halo ring
                val ringRadius = baseRadius + 4.dp.toPx() + (pulse * 6.dp.toPx())
                drawCircle(
                    color = accentColor.copy(alpha = 0.85f - pulse * 0.35f),
                    radius = ringRadius,
                    center = targetCenter,
                    style = Stroke(width = 2.5.dp.toPx())
                )
                drawCircle(
                    color = Color.White.copy(alpha = 0.9f),
                    radius = baseRadius + 1.dp.toPx(),
                    center = targetCenter,
                    style = Stroke(width = 1.6.dp.toPx())
                )

                // Curved directional arrow FROM the logo edge TO the prompt card
                val dirY = if (placeBelow) 1f else -1f
                val startOffset = Offset(
                    x = targetCenter.x,
                    y = targetCenter.y + dirY * (baseRadius + 10.dp.toPx())
                )
                val endOffset = Offset(
                    x = cardCenterX.coerceIn(cardLeft + 36.dp.toPx(), cardLeft + estCardW - 36.dp.toPx()),
                    y = cardAnchorY - dirY * 8.dp.toPx()
                )
                val controlOffset = Offset(
                    x = (startOffset.x + endOffset.x) / 2f +
                        if (startOffset.x > cardCenterX) 32.dp.toPx() else -32.dp.toPx(),
                    y = (startOffset.y + endOffset.y) / 2f
                )

                val arrowPath = Path().apply {
                    moveTo(startOffset.x, startOffset.y)
                    quadraticBezierTo(controlOffset.x, controlOffset.y, endOffset.x, endOffset.y)
                }
                drawPath(
                    path = arrowPath,
                    color = accentColor,
                    style = Stroke(
                        width = 3.2.dp.toPx(),
                        cap = StrokeCap.Round,
                        join = StrokeJoin.Round,
                        pathEffect = PathEffect.dashPathEffect(
                            floatArrayOf(10.dp.toPx(), 6.dp.toPx()),
                            phase = -pulse * 16.dp.toPx()
                        )
                    )
                )

                // Arrowhead pointing from the Wallpaper / Theme logo onto the card (direction from icon)
                val tangentX = endOffset.x - controlOffset.x
                val tangentY = endOffset.y - controlOffset.y
                val angle = atan2(tangentY.toDouble(), tangentX.toDouble())
                val headLen = 11.dp.toPx()
                val spread = Math.toRadians(28.0)
                val wing1 = Offset(
                    x = endOffset.x - (headLen * cos(angle - spread)).toFloat(),
                    y = endOffset.y - (headLen * sin(angle - spread)).toFloat()
                )
                val wing2 = Offset(
                    x = endOffset.x - (headLen * cos(angle + spread)).toFloat(),
                    y = endOffset.y - (headLen * sin(angle + spread)).toFloat()
                )
                val headPath = Path().apply {
                    moveTo(wing1.x, wing1.y)
                    lineTo(endOffset.x, endOffset.y)
                    lineTo(wing2.x, wing2.y)
                }
                drawPath(
                    path = headPath,
                    color = accentColor,
                    style = Stroke(
                        width = 3.2.dp.toPx(),
                        cap = StrokeCap.Round,
                        join = StrokeJoin.Round
                    )
                )

                // Origin dot right beside the Wallpaper/Theme logo
                drawCircle(
                    color = accentColor,
                    radius = 4.5.dp.toPx(),
                    center = startOffset
                )
            }

            // Direct clickable hotspot over the illuminated Wallpaper / Theme icon
            val hotspotSizePx = maxOf(bounds.width, bounds.height) + with(density) { 16.dp.toPx() }
            val hotspotSizeDp = with(density) { hotspotSizePx.toDp() }
            Box(
                modifier = Modifier
                    .offset {
                        IntOffset(
                            (targetCenter.x - hotspotSizePx / 2f).roundToInt(),
                            (targetCenter.y - hotspotSizePx / 2f).roundToInt()
                        )
                    }
                    .size(hotspotSizeDp)
                    .clip(CircleShape)
                    .clickable(onClick = onActionClick)
            )

            // Prompt Card with Exit ('X') button and primary Select CTA
            Surface(
                modifier = Modifier
                    .offset {
                        IntOffset(cardLeft.roundToInt(), rawCardTop.roundToInt())
                    }
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .widthIn(max = 360.dp)
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp)
                    .onSizeChanged { sz ->
                        cardWidthPx = sz.width
                        cardHeightPx = sz.height
                    }
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {}
                    ),
                shape = RoundedCornerShape(22.dp),
                color = Color(0xFF121724),
                border = BorderStroke(1.5.dp, accentColor.copy(alpha = 0.85f)),
                shadowElevation = 18.dp
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 18.dp, end = 10.dp, top = 12.dp, bottom = 16.dp)
                ) {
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
                                    .size(34.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(accentColor.copy(alpha = 0.18f)),
                                contentAlignment = Alignment.Center
                            ) {
                                if (type == OnboardingSpotlightType.PLAYER_THEME) {
                                    Icon(
                                        painter = painterResource(id = R.drawable.ic_theme_shirt),
                                        contentDescription = null,
                                        tint = accentColor,
                                        modifier = Modifier.size(19.dp)
                                    )
                                } else {
                                    Icon(
                                        imageVector = cardIcon,
                                        contentDescription = null,
                                        tint = accentColor,
                                        modifier = Modifier.size(19.dp)
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = title,
                                color = Color.White,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                        }

                        // Exit Button (48.dp touch target)
                        IconButton(
                            onClick = onDismiss,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .size(48.dp)
                                .testTag(exitTag)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Exit prompt",
                                tint = Color.White.copy(alpha = 0.85f),
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(6.dp))

                    Text(
                        text = subtitle,
                        color = Color(0xFFCBD5E1),
                        fontSize = 13.sp,
                        lineHeight = 18.sp,
                        modifier = Modifier.padding(end = 8.dp)
                    )

                    Spacer(modifier = Modifier.height(14.dp))

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(end = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Button(
                            onClick = onActionClick,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = accentColor,
                                contentColor = Color.Black
                            ),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag(ctaTag)
                        ) {
                            Text(
                                text = ctaLabel,
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                        }
                    }
                }
            }
        }
    }
}
