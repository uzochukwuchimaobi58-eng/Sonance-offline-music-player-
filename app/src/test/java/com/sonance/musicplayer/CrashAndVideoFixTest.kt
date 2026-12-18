package com.sonance.musicplayer

import com.sonance.musicplayer.model.Track
import com.sonance.musicplayer.ui.components.PersistentBannerManager
import com.sonance.musicplayer.ui.components.getTrackIndexKey
import com.sonance.musicplayer.ui.screens.formatTrackDuration
import com.sonance.musicplayer.util.MusicFilter
import com.sonance.musicplayer.util.SafeMediaRetriever
import com.sonance.musicplayer.video.VideoRepository
import com.sonance.musicplayer.lyrics.LyricsQueryCleaner
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CrashAndVideoFixTest {

    @Test
    fun videoRepositoryIdOffsets_areStrictlyDisjointAcrossSources() {
        val rawIds = listOf(1L, 2L, 7L, 42L, 999L)
        val generated = mutableSetOf<Long>()

        for (rawId in rawIds) {
            val videoId = rawId
            val downloadId = VideoRepository.DOWNLOAD_ID_OFFSET + rawId
            val filesId = VideoRepository.FILES_ID_OFFSET + rawId
            val volumeId = VideoRepository.VOLUME_ID_OFFSET + rawId
            val directFileId = VideoRepository.DIRECT_FILE_ID_OFFSET + rawId
            val customUriId = VideoRepository.CUSTOM_URI_ID_OFFSET + rawId
            val safId = VideoRepository.SAF_URI_ID_OFFSET + rawId

            val perSource = listOf(videoId, downloadId, filesId, volumeId, directFileId, customUriId, safId)
            assertEquals("All source namespaces for rawId=$rawId must produce distinct IDs", perSource.size, perSource.toSet().size)
            generated.addAll(perSource)
        }

        assertEquals(rawIds.size * 7, generated.size)
    }

    @Test
    fun trackDeduplicationAndSearchFiltering_neverLeavesDuplicateIds() {
        val t1 = Track(
            id = "local-101",
            title = "Midnight Groove",
            artist = "Afro Beat",
            album = "Downloads",
            duration = 210L,
            url = "content://media/external/audio/media/101",
            folder = "/storage/emulated/0/Music",
            dateAdded = 1_700_000_000L,
            sourceType = "local"
        )
        val duplicateSameId = t1.copy(lastPlayed = 1_700_000_500L)
        val t2 = Track(
            id = "local-102",
            title = "Morning Dew",
            artist = "Zoro",
            album = "Singles",
            duration = 185L,
            url = "content://media/external/audio/media/102",
            folder = "/storage/emulated/0/Download",
            dateAdded = 1_700_000_100L,
            sourceType = "local"
        )

        val deduped = listOf(t1, duplicateSameId, t2)
            .filter { MusicFilter.isMusicTrack(it) }
            .distinctBy { it.id }

        assertEquals(2, deduped.size)
        assertNotEquals(deduped[0].id, deduped[1].id)

        val query = "zoro"
        val searchMatches = deduped.filter {
            it.title.contains(query, ignoreCase = true) ||
                it.artist.contains(query, ignoreCase = true) ||
                it.album.contains(query, ignoreCase = true)
        }
        assertEquals(1, searchMatches.size)
        assertEquals("local-102", searchMatches.first().id)
    }

    @Test
    fun persistentBannerManager_maintainsSingleActiveSlotStackCleanly() {
        PersistentBannerManager.release()
        assertNull(PersistentBannerManager.topSlotId.value)

        val mainSlot = PersistentBannerManager.allocateSlotId()
        PersistentBannerManager.registerSlot(mainSlot)
        assertEquals(mainSlot, PersistentBannerManager.topSlotId.value)

        // Second slot (e.g. DriveModeScreen) stacks cleanly and restores mainSlot on dispose
        val driveSlot = PersistentBannerManager.allocateSlotId()
        PersistentBannerManager.registerSlot(driveSlot)
        assertEquals(driveSlot, PersistentBannerManager.topSlotId.value)

        PersistentBannerManager.unregisterSlot(driveSlot)
        assertEquals(mainSlot, PersistentBannerManager.topSlotId.value)

        PersistentBannerManager.unregisterSlot(mainSlot)
        assertNull(PersistentBannerManager.topSlotId.value)
        assertTrue(true)
    }

    @Test
    fun persistentBannerManager_neverStartsLoadWhenOfflineOrBackgrounded() {
        PersistentBannerManager.release()
        PersistentBannerManager.setForeground(false)
        PersistentBannerManager.ensureLoadedIfNeeded(
            unitId = "test-unit",
            isAdsReady = true,
            isOnline = true
        )
        assertEquals(false, PersistentBannerManager.isBannerLoading())
        assertEquals(false, PersistentBannerManager.hasCachedAdView())

        PersistentBannerManager.setForeground(true)
        PersistentBannerManager.ensureLoadedIfNeeded(
            unitId = "test-unit",
            isAdsReady = true,
            isOnline = false
        )
        assertEquals(false, PersistentBannerManager.isBannerLoading())
        assertEquals(false, PersistentBannerManager.hasCachedAdView())
    }

    @Test
    fun formatTrackDuration_handlesZeroNegativeAndLongDurationsWithoutAllocErrors() {
        assertEquals("0:00", formatTrackDuration(-10L))
        assertEquals("0:00", formatTrackDuration(0L))
        assertEquals("0:07", formatTrackDuration(7L))
        assertEquals("3:05", formatTrackDuration(185L))
        assertEquals("62:09", formatTrackDuration(3729L))
    }

    @Test
    fun getTrackIndexKey_groupsNonAlphaIntoHashAndLettersCorrectly() {
        assertEquals("#", getTrackIndexKey(""))
        assertEquals("#", getTrackIndexKey("042 || Mix"))
        assertEquals("Z", getTrackIndexKey("  zoro - song"))
        assertEquals("A", getTrackIndexKey("Afrobeats"))
    }

    @Test
    fun safeMediaRetriever_closeQuietlyHandlesNullSafely() {
        SafeMediaRetriever.closeQuietly(null)
        assertTrue(true)
    }

    @Test
    fun persistentBannerManager_isAdActiveInForegroundIsFalseWithoutCachedBanner() {
        PersistentBannerManager.release()
        PersistentBannerManager.setForeground(false)
        assertFalse(PersistentBannerManager.isAdActiveInForeground())

        PersistentBannerManager.setForeground(true)
        assertFalse(PersistentBannerManager.isAdActiveInForeground())
    }

    @Test
    fun lyricsQueryCleaner_handlesEmptyMalformedAndNonAsciiTitlesSafely() {
        val empty = LyricsQueryCleaner.cleanQuery("", "<unknown>")
        assertEquals("", empty.cleanTitle)
        assertFalse(empty.hasUsableArtist)

        val noisy = LyricsQueryCleaner.cleanQuery(
            "01_Artist_Name_-_Song_Title_[Official_Music_Video](320kbps).mp3 || HighlifeNg.com",
            "Unknown Artist"
        )
        assertTrue(noisy.cleanTitle.isNotBlank())

        val unicode = LyricsQueryCleaner.cleanQuery("Café & Nuit (Remastered) — 2026", "Élodie feat. DJ")
        assertTrue(unicode.cleanTitle.contains("Café"))
        assertEquals("Élodie", unicode.usablePrimaryArtist)
    }
}
