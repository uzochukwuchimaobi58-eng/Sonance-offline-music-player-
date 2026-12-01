package com.sonance.musicplayer.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

val LocalWallpaperLogoBoundsCallback = staticCompositionLocalOf<((Rect) -> Unit)?> { null }
val LocalThemeLogoBoundsCallback = staticCompositionLocalOf<((Rect) -> Unit)?> { null }

/**
 * Exclusive Player Theme logo icon (distinct layered player card + music note glyph).
 * Displayed ONLY at the circled theme-picker positions on Home and Now Playing.
 */
@Composable
fun ThemeLogoIcon(
    onClick: () -> Unit,
    tint: Color = Color.White,
    accentTint: Color = Color(0xFF22C55E),
    containerBg: Color = Color.Black.copy(alpha = 0.28f),
    borderColor: Color = Color.White.copy(alpha = 0.22f),
    size: Dp = 36.dp,
    tag: String = "btn_player_theme_logo",
    modifier: Modifier = Modifier
) {
    val themeBoundsCallback = LocalThemeLogoBoundsCallback.current
    Box(
        modifier = modifier
            .onGloballyPositioned { coords ->
                if (tag == "btn_now_playing_theme_logo") {
                    themeBoundsCallback?.invoke(coords.boundsInRoot())
                }
            }
            .minimumInteractiveComponentSize()
            .size(48.dp)
            .clip(CircleShape)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = "Now Playing Player Themes" }
            .testTag(tag),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(size)
                .clip(CircleShape)
                .background(containerBg)
                .border(1.dp, borderColor, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.size(size * 0.58f)) {
                val w = this.size.width
                val h = this.size.height
                val stroke = Stroke(width = w * 0.11f, cap = StrokeCap.Round, join = StrokeJoin.Round)

                // Back rotated-look stacked card edge (top-right offset)
                drawRoundRect(
                    color = accentTint,
                    topLeft = Offset(w * 0.24f, h * 0.05f),
                    size = Size(w * 0.70f, h * 0.76f),
                    cornerRadius = CornerRadius(w * 0.16f, w * 0.16f),
                    style = Stroke(width = w * 0.10f)
                )

                // Front player frame card
                drawRoundRect(
                    color = tint,
                    topLeft = Offset(w * 0.06f, h * 0.20f),
                    size = Size(w * 0.70f, h * 0.76f),
                    cornerRadius = CornerRadius(w * 0.16f, w * 0.16f),
                    style = stroke
                )

                // Play triangle inside front card
                val playPath = Path().apply {
                    moveTo(w * 0.33f, h * 0.43f)
                    lineTo(w * 0.56f, h * 0.58f)
                    lineTo(w * 0.33f, h * 0.73f)
                    close()
                }
                drawPath(path = playPath, color = accentTint)
            }
        }
    }
}

/**
 * Exclusive App Wallpaper logo icon (distinct framed mountain horizon + sun glyph).
 * Displayed ONLY at the circled wallpaper-picker positions on Home and Now Playing.
 */
@Composable
fun WallpaperLogoIcon(
    onClick: () -> Unit,
    tint: Color = Color.White,
    accentTint: Color = Color(0xFF38BDF8),
    containerBg: Color = Color.Black.copy(alpha = 0.28f),
    borderColor: Color = Color.White.copy(alpha = 0.22f),
    size: Dp = 36.dp,
    tag: String = "btn_wallpaper_logo",
    modifier: Modifier = Modifier
) {
    val wallpaperBoundsCallback = LocalWallpaperLogoBoundsCallback.current
    Box(
        modifier = modifier
            .onGloballyPositioned { coords ->
                if (tag == "btn_home_wallpaper_logo") {
                    wallpaperBoundsCallback?.invoke(coords.boundsInRoot())
                }
            }
            .minimumInteractiveComponentSize()
            .size(48.dp)
            .clip(CircleShape)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = "App Wallpapers" }
            .testTag(tag),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(size)
                .clip(CircleShape)
                .background(containerBg)
                .border(1.dp, borderColor, CircleShape)
                .padding(2.dp),
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.size(size * 0.56f)) {
                val w = this.size.width
                val h = this.size.height
                val stroke = Stroke(width = w * 0.11f, cap = StrokeCap.Round, join = StrokeJoin.Round)

                // Outer landscape wallpaper frame
                drawRoundRect(
                    color = tint,
                    topLeft = Offset(w * 0.06f, h * 0.12f),
                    size = Size(w * 0.88f, h * 0.76f),
                    cornerRadius = CornerRadius(w * 0.16f, w * 0.16f),
                    style = stroke
                )

                // Sun dot at top-left inside frame
                drawCircle(
                    color = accentTint,
                    radius = w * 0.10f,
                    center = Offset(w * 0.30f, h * 0.36f)
                )

                // Twin mountain peaks along the bottom of the frame
                val mountains = Path().apply {
                    moveTo(w * 0.14f, h * 0.78f)
                    lineTo(w * 0.40f, h * 0.50f)
                    lineTo(w * 0.56f, h * 0.66f)
                    lineTo(w * 0.72f, h * 0.42f)
                    lineTo(w * 0.88f, h * 0.78f)
                }
                drawPath(path = mountains, color = accentTint, style = stroke)
            }
        }
    }
}
