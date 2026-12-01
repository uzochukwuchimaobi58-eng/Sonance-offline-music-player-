package com.sonance.musicplayer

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
    fun interstitialAdsAreDisabledForAllUsers() {
        assertFalse(InterstitialAdController.shouldTriggerInterstitial(isPro = false, admobEnabled = true))
        assertFalse(InterstitialAdController.shouldTriggerInterstitial(isPro = true, admobEnabled = true))
    }
}
