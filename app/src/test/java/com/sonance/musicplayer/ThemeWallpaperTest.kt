package com.sonance.musicplayer

import com.sonance.musicplayer.model.AppTheme
import com.sonance.musicplayer.model.ThemeRepository
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ThemeWallpaperTest {

    @Test
    fun allAppThemesHaveUniqueIdsAndValidConfigs() {
        val ids = AppTheme.entries.map { it.idStr }
        assertEquals("Theme idStr values must be unique", ids.size, ids.toSet().size)

        for (theme in AppTheme.entries) {
            val config = ThemeRepository.getTheme(theme)
            assertEquals(theme, config.theme)
        }
    }

    @Test
    fun newProAndFreeWallpapersHaveExpectedAccessTierAndArtwork() {
        val expectedProThemes = listOf(
            AppTheme.REEDS_TWILIGHT,
            AppTheme.OPEN_BOOK_PAGES,
            AppTheme.SUNLIT_EMBRACE,
            AppTheme.SUNLIT_WINDOW,
            AppTheme.ALPINE_CLOUD_DUSK,
            AppTheme.ALPINE_GOLDEN_DAWN,
            AppTheme.SPRING_BLOSSOMS,
            AppTheme.MORNING_KITCHEN
        )
        for (theme in expectedProThemes) {
            assertTrue("${theme.name} must be PRO-only", theme.isProOnly)
            assertNotNull("${theme.name} must have coverDrawableRes", ThemeRepository.getTheme(theme).coverDrawableRes)
        }

        val expectedFreeThemes = listOf(
            AppTheme.CRUISE_NIGHT,
            AppTheme.MOONLIT_BRIDGE,
            AppTheme.STADIUM_NIGHT,
            AppTheme.HARBOR_FIREWORKS,
            AppTheme.TWILIGHT_COAST,
            AppTheme.AQUEDUCT_AVENUES,
            AppTheme.CRIMSON_TOWER,
            AppTheme.GOLDEN_HARBOR_NIGHT,
            AppTheme.SUNSET_STAIRWAY,
            AppTheme.GALATA_EVENING,
            AppTheme.SUNSET_PROMENADE,
            AppTheme.PASTEL_FERRY,
            AppTheme.ROSE_SKYLINE_TRAM
        )
        for (theme in expectedFreeThemes) {
            assertFalse("${theme.name} must be FREE", theme.isProOnly)
            assertNotNull("${theme.name} must have coverDrawableRes", ThemeRepository.getTheme(theme).coverDrawableRes)
        }
    }

    @Test
    fun defaultAppWallpaper_isDandelionBlueSkyAndFree() {
        val defaultTheme = com.sonance.musicplayer.data.MusicRepository.DEFAULT_APP_THEME
        assertEquals(AppTheme.DANDELION_SKY, defaultTheme)
        assertFalse(defaultTheme.isProOnly)
        assertNotNull(ThemeRepository.getTheme(defaultTheme).coverDrawableRes)
    }
}
