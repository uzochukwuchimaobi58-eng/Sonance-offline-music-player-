package com.sonance.musicplayer.ui.theme

import android.graphics.Color as AndroidColor
import android.os.Build
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import com.sonance.musicplayer.model.AppTheme
import com.sonance.musicplayer.model.ThemeConfig
import com.sonance.musicplayer.model.ThemeRepository

@Composable
fun SonanceTheme(
    appTheme: AppTheme = AppTheme.DANDELION_SKY,
    hasDarkWallpaperOverlay: Boolean = false,
    content: @Composable (ThemeConfig) -> Unit
) {
    val config = ThemeRepository.getTheme(appTheme)
    val useDarkSystemBars = config.isDark || hasDarkWallpaperOverlay || config.coverDrawableRes != null
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val activity = view.context as? ComponentActivity ?: return@SideEffect
            val statusBarStyle = if (useDarkSystemBars) {
                SystemBarStyle.dark(AndroidColor.TRANSPARENT)
            } else {
                SystemBarStyle.light(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT)
            }
            val navigationBarStyle = if (useDarkSystemBars) {
                SystemBarStyle.dark(AndroidColor.TRANSPARENT)
            } else {
                SystemBarStyle.light(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT)
            }
            activity.enableEdgeToEdge(
                statusBarStyle = statusBarStyle,
                navigationBarStyle = navigationBarStyle
            )
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                activity.window.isNavigationBarContrastEnforced = false
            }
        }
    }

    val colorScheme = if (config.isDark) {
        darkColorScheme(
            primary = config.accentColor,
            background = config.bgCanvas,
            surface = config.headerBg,
            onPrimary = Color.Black,
            onBackground = config.textPrimary,
            onSurface = config.textPrimary
        )
    } else {
        lightColorScheme(
            primary = config.accentColor,
            background = config.bgCanvas,
            surface = config.headerBg,
            onPrimary = Color.White,
            onBackground = config.textPrimary,
            onSurface = config.textPrimary
        )
    }

    MaterialTheme(
        colorScheme = colorScheme
    ) {
        content(config)
    }
}
