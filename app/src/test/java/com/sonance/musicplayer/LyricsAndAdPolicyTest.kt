package com.sonance.musicplayer

import com.sonance.musicplayer.data.LyricLine
import com.sonance.musicplayer.data.LyricsRepository
import com.sonance.musicplayer.data.LyricsState
import com.sonance.musicplayer.lyrics.LyricsQueryCleaner
import com.sonance.musicplayer.ui.components.InterstitialAdController
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LyricsAndAdPolicyTest {

    @Test
    fun cleanQuery_stripsSiteTagAndFeaturingArtist() {
        val cleaned = LyricsQueryCleaner.cleanQuery(
            rawTitle = "Hell Ft. Evado || www.remiplay.com.ng",
            rawArtist = "Zyno TopBoy"
        )
        assertEquals("Hell Ft. Evado", cleaned.cleanTitle)
        assertEquals("Hell", cleaned.coreTitle)
        assertEquals("Zyno TopBoy", cleaned.cleanArtist)
        assertEquals("Zyno TopBoy", cleaned.usablePrimaryArtist)
        assertTrue(cleaned.hasUsableArtist)
    }

    @Test
    fun cleanQuery_splitsArtistAndTitleWhenArtistIsUnknown() {
        val cleaned = LyricsQueryCleaner.cleanQuery(
            rawTitle = "04. Burna Boy - City Boys (Official Video) [www.naija.com].mp3",
            rawArtist = "<unknown>"
        )
        assertEquals("Burna Boy", cleaned.cleanArtist)
        assertEquals("City Boys", cleaned.coreTitle)
        assertTrue(cleaned.hasUsableArtist)
    }

    @Test
    fun parseLrc_parsesMultipleTimestampsAndFractions() {
        val lrc = """
            [00:12.50]First line
            [01:05.5][01:25.250]Chorus line
        """.trimIndent()
        val parsed = LyricsQueryCleaner.parseLrc(lrc)
        assertEquals(3, parsed.size)
        assertEquals(12_500L, parsed[0].timeMs)
        assertEquals("First line", parsed[0].text)
        assertEquals(65_500L, parsed[1].timeMs)
        assertEquals("Chorus line", parsed[1].text)
        assertEquals(85_250L, parsed[2].timeMs)
    }

    @Test
    fun parsePlainLines_ignoresLeadingAttributionAndBlankLines() {
        val plain = """
            Paroles de la chanson Hell par Zyno TopBoy
            
            Verse 1 line
            
            Verse 2 line
        """.trimIndent()
        val parsed = LyricsQueryCleaner.parsePlainLines(plain)
        assertEquals(2, parsed.size)
        assertEquals(-1L, parsed[0].timeMs)
        assertEquals("Verse 1 line", parsed[0].text)
        assertEquals("Verse 2 line", parsed[1].text)
    }

    @Test
    fun interstitialAdsRequireRewardedAdAndActiveInAppUsage() {
        val thresholdMs = InterstitialAdController.DEFAULT_ACTIVE_INTERVAL_MS
        assertTrue(thresholdMs in InterstitialAdController.MIN_ACTIVE_INTERVAL_MS..InterstitialAdController.MAX_ACTIVE_INTERVAL_MS)

        // Never on app launch or before rewarded ad has shown
        assertFalse(
            InterstitialAdController.shouldTriggerInterstitial(
                isPro = false,
                admobEnabled = true,
                isOnline = true,
                hasShownRewardedAd = false,
                accumulatedActiveInAppMs = thresholdMs + 60_000L
            )
        )

        // Blocked before 40-60 min active in-app usage
        assertFalse(
            InterstitialAdController.shouldTriggerInterstitial(
                isPro = false,
                admobEnabled = true,
                isOnline = true,
                hasShownRewardedAd = true,
                accumulatedActiveInAppMs = 39L * 60L * 1000L
            )
        )

        // Blocked for PRO or offline
        assertFalse(
            InterstitialAdController.shouldTriggerInterstitial(
                isPro = true,
                admobEnabled = true,
                isOnline = true,
                hasShownRewardedAd = true,
                accumulatedActiveInAppMs = thresholdMs
            )
        )
        assertFalse(
            InterstitialAdController.shouldTriggerInterstitial(
                isPro = false,
                admobEnabled = true,
                isOnline = false,
                hasShownRewardedAd = true,
                accumulatedActiveInAppMs = thresholdMs
            )
        )

        // Allowed once rewarded ad shown + >= 45m active app time while online & free
        assertTrue(
            InterstitialAdController.shouldTriggerInterstitial(
                isPro = false,
                admobEnabled = true,
                isOnline = true,
                hasShownRewardedAd = true,
                accumulatedActiveInAppMs = thresholdMs
            )
        )
    }

    @Test
    fun interstitialPreload_waitsUntilRewardedShownAndNearActiveThreshold() {
        assertFalse(
            InterstitialAdController.shouldPreloadInterstitial(
                isPro = false,
                admobEnabled = true,
                isOnline = true,
                hasShownRewardedAd = true,
                accumulatedActiveInAppMs = 10L * 60L * 1000L
            )
        )
        assertTrue(
            InterstitialAdController.shouldPreloadInterstitial(
                isPro = false,
                admobEnabled = true,
                isOnline = true,
                hasShownRewardedAd = true,
                accumulatedActiveInAppMs = InterstitialAdController.DEFAULT_ACTIVE_INTERVAL_MS - 60_000L
            )
        )
    }

    @Test
    fun serializeLyrics_preservesSyncedTimestampsAndPlainText() {
        val synced = LyricsState.Found(
            lines = listOf(LyricLine(12_340L, "Hello world"), LyricLine(65_000L, "Chorus")),
            synced = true,
            source = "LRCLIB"
        )
        assertEquals("[00:12.34]Hello world\n[01:05.00]Chorus", LyricsRepository.serializeLyrics(synced))

        val plain = LyricsState.Found(
            lines = listOf(LyricLine(-1L, "Line A"), LyricLine(-1L, "Line B")),
            synced = false,
            source = "Lyrics.ovh"
        )
        assertEquals("Line A\nLine B", LyricsRepository.serializeLyrics(plain))
    }
}
