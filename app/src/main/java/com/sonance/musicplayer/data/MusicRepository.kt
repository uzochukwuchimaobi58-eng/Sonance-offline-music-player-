package com.sonance.musicplayer.data

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.database.ContentObserver
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.media.MediaScannerConnection
import android.provider.MediaStore
import android.util.Log
import androidx.core.content.ContextCompat
import com.sonance.musicplayer.model.AppTheme
import com.sonance.musicplayer.model.EqPreset
import com.sonance.musicplayer.model.EqualizerSettings
import com.sonance.musicplayer.model.PlayerSettings
import com.sonance.musicplayer.model.PlayerTheme
import com.sonance.musicplayer.model.Playlist
import com.sonance.musicplayer.model.Track
import com.sonance.musicplayer.model.UserProfile
import com.sonance.musicplayer.util.SafeMediaRetriever
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import com.sonance.musicplayer.util.MusicFilter
import java.io.File
import java.util.UUID

internal object TimedUnlockPassPolicy {
    const val PASS_DURATION_MS: Long = 24L * 60L * 60L * 1000L
    const val KEY_KARAOKE_STUDIO = "karaoke_studio"

    fun wallpaperKey(theme: AppTheme): String = "wallpaper:${theme.idStr}"
    fun playerThemeKey(playerTheme: PlayerTheme): String = "player_theme:${playerTheme.idStr}"
    fun widgetKey(widgetId: String): String = "widget:$widgetId"

    fun pruneExpired(entries: Map<String, Long>, nowMs: Long): Map<String, Long> {
        return entries.filterValues { expiryMs -> expiryMs > nowMs }
    }

    fun grantPass(entries: Map<String, Long>, key: String, nowMs: Long): Map<String, Long> {
        return pruneExpired(entries, nowMs) + (key to (nowMs + PASS_DURATION_MS))
    }

    fun activeWallpaperIds(entries: Map<String, Long>, legacyUnlockedIds: Set<String>, nowMs: Long): Set<String> {
        val activeFromMap = pruneExpired(entries, nowMs)
            .keys
            .filter { it.startsWith("wallpaper:") }
            .map { it.removePrefix("wallpaper:") }
            .toSet()
        return activeFromMap + legacyUnlockedIds
    }

    fun activePlayerThemeIds(entries: Map<String, Long>, nowMs: Long): Set<String> {
        return pruneExpired(entries, nowMs)
            .keys
            .filter { it.startsWith("player_theme:") }
            .map { it.removePrefix("player_theme:") }
            .toSet()
    }

    fun activeWidgetIds(entries: Map<String, Long>, nowMs: Long): Set<String> {
        return pruneExpired(entries, nowMs)
            .keys
            .filter { it.startsWith("widget:") }
            .map { it.removePrefix("widget:") }
            .toSet()
    }

    fun activeKaraokeExpiry(entries: Map<String, Long>, nowMs: Long): Long {
        val expiry = entries[KEY_KARAOKE_STUDIO] ?: 0L
        return if (expiry > nowMs) expiry else 0L
    }
}

class MusicRepository(private val context: Context) {

    private val appContext = context.applicationContext

    private val prefs: SharedPreferences by lazy {
        appContext.getSharedPreferences("sonance_music_prefs", Context.MODE_PRIVATE)
    }

    private val playCountPrefs: SharedPreferences by lazy {
        appContext.getSharedPreferences("sonance_play_counts", Context.MODE_PRIVATE)
    }
    private val lastPlayedPrefs: SharedPreferences by lazy {
        appContext.getSharedPreferences("sonance_last_played", Context.MODE_PRIVATE)
    }
    private val favoritesPrefs: SharedPreferences by lazy {
        appContext.getSharedPreferences("sonance_favorites", Context.MODE_PRIVATE)
    }
    private val discoveryPrefs: SharedPreferences by lazy {
        appContext.getSharedPreferences("sonance_discovered", Context.MODE_PRIVATE)
    }
    private val deletedPrefs: SharedPreferences by lazy {
        appContext.getSharedPreferences("sonance_deleted_tracks", Context.MODE_PRIVATE)
    }
    private val playbackPrefs: SharedPreferences by lazy {
        appContext.getSharedPreferences("sonance_playback_state", Context.MODE_PRIVATE)
    }

    fun getNormTrackKey(title: String, artist: String): String {
        val t = title.trim().lowercase()
        val a = artist.trim().lowercase()
        return if (t.isNotBlank()) "$t|$a" else ""
    }

    private fun normalizeTimestampToMs(rawTs: Long, nowMs: Long): Long {
        if (rawTs <= 0L) return 0L
        var ms = when {
            rawTs < 10_000_000_000L -> rawTs * 1000L // Unix seconds -> ms
            rawTs > 4_102_444_800_000L -> rawTs / 1000L // Fix ms*1000 or us -> ms
            else -> rawTs
        }
        if (ms > 4_102_444_800_000L) ms /= 1000L
        return ms.coerceAtMost(nowMs)
    }

    /**
     * Cleans up common prefixes/suffixes from titles (like "01 - ", ".mp3", "(Official Audio)")
     * to accurately detect duplicate songs across different scan sources.
     */
    fun cleanSongTitle(raw: String): String {
        var t = raw.trim()
        t = t.replace(REGEX_AUDIO_EXT, "")
        t = t.replace(REGEX_TRACK_PREFIX, "")
        if (t.contains(" - ")) {
            val parts = t.split(" - ")
            if (parts.size == 2 && parts[1].isNotBlank()) {
                t = parts[1].trim()
            }
        }
        t = t.replace(REGEX_BRACKET_TAGS, "")
        t = t.replace(REGEX_PAREN_TAGS, "")
        return t.replace(REGEX_NON_ALNUM, " ")
            .replace(REGEX_WHITESPACE, " ")
            .trim()
            .lowercase()
    }

    fun cleanArtist(raw: String): String {
        val a = raw.trim().lowercase()
        if (a == "<unknown>" || a == "unknown artist" || a == "unknown" || a == "download") return ""
        return a.replace(REGEX_NON_ALNUM, " ")
            .replace(REGEX_WHITESPACE, " ")
            .trim()
    }

    fun hasValidArtwork(track: Track): Boolean {
        val art = track.coverArt.trim()
        return art.isNotEmpty() && art != "null"
    }

    fun isTrackDeleted(track: Track): Boolean {
        val deletedSet = deletedPrefs.getStringSet("deleted_keys_set", emptySet()) ?: emptySet()
        return isTrackDeleted(track, deletedSet)
    }

    private fun isTrackDeleted(track: Track, deletedSet: Set<String>): Boolean {
        if (deletedSet.isEmpty()) return false

        if (deletedSet.contains(track.id)) return true
        if (track.url.isNotBlank() && deletedSet.contains(track.url)) return true

        val filePath = if (track.url.startsWith("file://")) track.url.removePrefix("file://") else track.url
        if (filePath.isNotBlank() && deletedSet.contains(filePath)) return true

        val normKey = getNormTrackKey(track.title, track.artist)
        if (normKey.isNotBlank() && deletedSet.contains(normKey)) return true

        return false
    }

    fun markTrackAsDeleted(track: Track) {
        val currentSet = deletedPrefs.getStringSet("deleted_keys_set", emptySet())?.toMutableSet() ?: mutableSetOf()
        currentSet.add(track.id)
        if (track.url.isNotBlank()) currentSet.add(track.url)
        val filePath = if (track.url.startsWith("file://")) track.url.removePrefix("file://") else track.url
        if (filePath.isNotBlank()) currentSet.add(filePath)
        val normKey = getNormTrackKey(track.title, track.artist)
        if (normKey.isNotBlank()) currentSet.add(normKey)

        deletedPrefs.edit().putStringSet("deleted_keys_set", currentSet).apply()
    }

    fun areTracksDuplicate(t1: Track, t2: Track): Boolean {
        if (t1.id == t2.id) return true
        if (t1.url.isNotBlank() && t2.url.isNotBlank() && t1.url == t2.url) return true

        val p1 = if (t1.url.startsWith("file://")) t1.url.removePrefix("file://").lowercase() else t1.url.lowercase()
        val p2 = if (t2.url.startsWith("file://")) t2.url.removePrefix("file://").lowercase() else t2.url.lowercase()
        if (p1.isNotBlank() && p2.isNotBlank() && p1 == p2) return true

        val clean1 = cleanSongTitle(t1.title)
        val clean2 = cleanSongTitle(t2.title)

        if (clean1.isNotEmpty() && clean1 == clean2) {
            val a1 = cleanArtist(t1.artist)
            val a2 = cleanArtist(t2.artist)

            // If both have known artists
            if (a1.isNotEmpty() && a2.isNotEmpty()) {
                if (a1 == a2 || a1.contains(a2) || a2.contains(a1)) return true
            } else {
                // If one or both artists are unknown:
                if (t1.duration > 0L && t2.duration > 0L) {
                    if (Math.abs(t1.duration - t2.duration) <= 4L) return true
                } else {
                    // One has duration = 0 (Downloads or unindexed direct file)
                    if (clean1.length >= 3) return true
                }
            }
        }
        return false
    }

    /**
     * Resolves duplicates between tracks in O(N) time using HashMaps:
     * When two or more tracks are identified as the same song,
     * the one with artwork is strictly kept and the non-artwork duplicate is discarded.
     * All richer metadata (duration, real artist, lyrics, favorites, play count) is merged into the winner.
     */
    fun deduplicateTracks(rawTracks: List<Track>): List<Track> {
        if (rawTracks.isEmpty()) return emptyList()

        val deletedSet = deletedPrefs.getStringSet("deleted_keys_set", emptySet()) ?: emptySet()
        val result = ArrayList<Track>(rawTracks.size)
        val idToIndex = HashMap<String, Int>(rawTracks.size)
        val urlToIndex = HashMap<String, Int>(rawTracks.size)
        val keyToIndex = HashMap<String, Int>(rawTracks.size)

        for (incoming in rawTracks) {
            if (isTrackDeleted(incoming, deletedSet)) continue

            val normUrl = incoming.url.lowercase(java.util.Locale.ROOT).removePrefix("file://")
            val cleanT = cleanSongTitle(incoming.title)
            val cleanA = cleanArtist(incoming.artist)
            val songKey = if (cleanT.isNotEmpty() && cleanT.length >= 2) "$cleanT|$cleanA" else ""

            var matchIndex = idToIndex[incoming.id]
            if (matchIndex == null && normUrl.isNotEmpty()) {
                matchIndex = urlToIndex[normUrl]
            }
            if (matchIndex == null && songKey.isNotEmpty()) {
                val candidateIdx = keyToIndex[songKey]
                if (candidateIdx != null) {
                    val candidate = result[candidateIdx]
                    if (candidate.duration <= 0L || incoming.duration <= 0L || Math.abs(candidate.duration - incoming.duration) <= 5L) {
                        matchIndex = candidateIdx
                    }
                }
            }

            if (matchIndex == null) {
                val newIdx = result.size
                result.add(incoming)
                idToIndex[incoming.id] = newIdx
                if (normUrl.isNotEmpty()) urlToIndex[normUrl] = newIdx
                if (songKey.isNotEmpty()) keyToIndex[songKey] = newIdx
            } else {
                val existing = result[matchIndex]
                val existingHasArt = hasValidArtwork(existing)
                val incomingHasArt = hasValidArtwork(incoming)

                val winner: Track
                val loser: Track

                if (incomingHasArt && !existingHasArt) {
                    winner = incoming
                    loser = existing
                } else if (existingHasArt && !incomingHasArt) {
                    winner = existing
                    loser = incoming
                } else {
                    val existingIsMediaStore = existing.id.startsWith("local-") && !existing.id.startsWith("local-file-")
                    val incomingIsMediaStore = incoming.id.startsWith("local-") && !incoming.id.startsWith("local-file-")

                    if (incomingIsMediaStore && !existingIsMediaStore) {
                        winner = incoming
                        loser = existing
                    } else if (existingIsMediaStore && !incomingIsMediaStore) {
                        winner = existing
                        loser = incoming
                    } else if (incoming.duration > 0 && existing.duration <= 0) {
                        winner = incoming
                        loser = existing
                    } else {
                        winner = existing
                        loser = incoming
                    }
                }

                // Merge best metadata into winner from loser
                val mergedDuration = if (winner.duration > 0) winner.duration else loser.duration
                val mergedArtist = if (winner.artist.isNotBlank() && winner.artist != "Unknown Artist" && winner.artist != "<unknown>") {
                    winner.artist
                } else if (loser.artist.isNotBlank() && loser.artist != "Unknown Artist" && loser.artist != "<unknown>") {
                    loser.artist
                } else {
                    winner.artist
                }
                val mergedAlbum = if (winner.album.isNotBlank() && winner.album != "Music" && winner.album != "Download") {
                    winner.album
                } else if (loser.album.isNotBlank() && loser.album != "Music" && loser.album != "Download") {
                    loser.album
                } else {
                    winner.album
                }
                val mergedArt = if (hasValidArtwork(winner)) winner.coverArt else loser.coverArt
                val mergedGenre = winner.genre.ifBlank { loser.genre }
                val mergedLyrics = winner.lyrics.ifBlank { loser.lyrics }
                val mergedPlays = maxOf(winner.playCount, loser.playCount)
                val mergedFav = winner.isFavorite || loser.isFavorite
                val mergedLastPlayed = maxOf(winner.lastPlayed, loser.lastPlayed)
                val mergedDateAdded = maxOf(winner.dateAdded, loser.dateAdded)

                val finalWinner = winner.copy(
                    duration = mergedDuration,
                    artist = mergedArtist,
                    album = mergedAlbum,
                    genre = mergedGenre,
                    coverArt = mergedArt,
                    lyrics = mergedLyrics,
                    playCount = mergedPlays,
                    isFavorite = mergedFav,
                    lastPlayed = mergedLastPlayed,
                    dateAdded = mergedDateAdded
                )

                result[matchIndex] = finalWinner
            }
        }
        return result
    }

    fun extractEmbeddedArtwork(filePath: String, trackId: String): String {
        return SafeMediaRetriever.useRetriever { retriever ->
            if (!SafeMediaRetriever.setDataSourceSafely(retriever, context, filePath)) return@useRetriever ""
            val pic = retriever.embeddedPicture
            if (pic != null && pic.isNotEmpty()) {
                val cacheFolder = File(context.cacheDir, "albumart")
                if (!cacheFolder.exists()) cacheFolder.mkdirs()
                val artFile = File(cacheFolder, "art_${trackId.hashCode().toString().replace("-", "n")}.jpg")
                if (!artFile.exists() || artFile.length() == 0L) {
                    artFile.writeBytes(pic)
                }
                Uri.fromFile(artFile).toString()
            } else ""
        } ?: ""
    }

    private val json = Json { ignoreUnknownKeys = true; isLenient = true; encodeDefaults = true }

    private val _tracks = MutableStateFlow<List<Track>>(emptyList())
    val tracks: StateFlow<List<Track>> = _tracks.asStateFlow()

    private val _playlists = MutableStateFlow<List<Playlist>>(emptyList())
    val playlists: StateFlow<List<Playlist>> = _playlists.asStateFlow()

    private val _settings = MutableStateFlow(PlayerSettings())
    val settings: StateFlow<PlayerSettings> = _settings.asStateFlow()

    private val _currentTheme = MutableStateFlow(DEFAULT_APP_THEME)
    val currentTheme: StateFlow<AppTheme> = _currentTheme.asStateFlow()

    private val _playerTheme = MutableStateFlow(PlayerTheme.CLASSIC)
    val playerTheme: StateFlow<PlayerTheme> = _playerTheme.asStateFlow()

    private val _unlockedThemeIds = MutableStateFlow<Set<String>>(emptySet())
    val unlockedThemeIds: StateFlow<Set<String>> = _unlockedThemeIds.asStateFlow()

    private val _unlockedPlayerThemeIds = MutableStateFlow<Set<String>>(emptySet())
    val unlockedPlayerThemeIds: StateFlow<Set<String>> = _unlockedPlayerThemeIds.asStateFlow()

    private val _unlockedWidgetIds = MutableStateFlow<Set<String>>(emptySet())
    val unlockedWidgetIds: StateFlow<Set<String>> = _unlockedWidgetIds.asStateFlow()

    private val _karaokePassExpiryMs = MutableStateFlow(0L)
    val karaokePassExpiryMs: StateFlow<Long> = _karaokePassExpiryMs.asStateFlow()

    @Volatile
    private var timedPassExpiries: Map<String, Long> = emptyMap()

    private val _customWallpaperUri = MutableStateFlow<String?>(null)
    val customWallpaperUri: StateFlow<String?> = _customWallpaperUri.asStateFlow()

    private val _equalizerSettings = MutableStateFlow(EqualizerSettings())
    val equalizerSettings: StateFlow<EqualizerSettings> = _equalizerSettings.asStateFlow()

    private val scanMutex = Mutex()
    private var lastSuccessfulScanTime = 0L
    private val _isScanning = MutableStateFlow(false)
    val isScanning: StateFlow<Boolean> = _isScanning.asStateFlow()

    private val _scanStatus = MutableStateFlow("")
    val scanStatus: StateFlow<String> = _scanStatus.asStateFlow()

    val firebaseService = FirebaseBackendService(context)
    val billingManager = com.sonance.musicplayer.billing.GooglePlayBillingManager.getInstance(context)

    val remoteSettings: StateFlow<com.sonance.musicplayer.model.RemoteBackendSettings> =
        firebaseService.remoteSettings
    val userSubscription: StateFlow<com.sonance.musicplayer.model.UserSubscription> =
        firebaseService.userSubscription
    val userProfile: StateFlow<UserProfile> = firebaseService.userProfile

    init {
        billingManager.onPurchaseCompleted = { plan, price, orderId, purchaseToken ->
            val email = userProfile.value.email.ifBlank {
                userSubscription.value.userEmail.ifBlank { "subscriber@sonance.app" }
            }
            subscribePro(
                plan = plan,
                price = price,
                email = email,
                provider = "google_play",
                orderId = orderId,
                purchaseToken = purchaseToken
            )
        }

        billingManager.onNoPurchasesFound = {
            val current = userSubscription.value
            if (current.isPro && current.purchaseToken.isBlank()) {
                val freeSub = com.sonance.musicplayer.model.UserSubscription(
                    isPro = false,
                    plan = "free",
                    syncStatus = "Free Tier"
                )
                firebaseService.updateSubscriptionLocal(freeSub)
            }
        }
    }

    val tracksFlow: StateFlow<List<Track>> get() = tracks
    val playlistsFlow: StateFlow<List<Playlist>> get() = playlists
    val settingsFlow: StateFlow<PlayerSettings> get() = settings
    val themeFlow: StateFlow<AppTheme> get() = currentTheme
    val playerThemeFlow: StateFlow<PlayerTheme> get() = playerTheme
    val unlockedThemeIdsFlow: StateFlow<Set<String>> get() = unlockedThemeIds
    val unlockedPlayerThemeIdsFlow: StateFlow<Set<String>> get() = unlockedPlayerThemeIds
    val unlockedWidgetIdsFlow: StateFlow<Set<String>> get() = unlockedWidgetIds
    val karaokePassExpiryMsFlow: StateFlow<Long> get() = karaokePassExpiryMs
    val customWallpaperUriFlow: StateFlow<String?> get() = customWallpaperUri
    val equalizerFlow: StateFlow<EqualizerSettings> get() = equalizerSettings
    val remoteSettingsFlow: StateFlow<com.sonance.musicplayer.model.RemoteBackendSettings> get() = remoteSettings
    val userSubscriptionFlow: StateFlow<com.sonance.musicplayer.model.UserSubscription> get() = userSubscription
    val userProfileFlow: StateFlow<UserProfile> get() = userProfile

    fun saveTheme(theme: AppTheme) = setTheme(theme)
    fun setPlayerTheme(playerTheme: PlayerTheme) {
        _playerTheme.value = playerTheme
        prefs.edit().putString("player_theme", playerTheme.idStr).apply()
    }
    fun setCustomWallpaperUri(uri: String?) {
        _customWallpaperUri.value = uri
        prefs.edit().putString("custom_wallpaper_uri", uri).apply()
    }

    private fun refreshTimedUnlockFlows(nowMs: Long = System.currentTimeMillis()) {
        val pruned = TimedUnlockPassPolicy.pruneExpired(timedPassExpiries, nowMs)
        if (pruned.size != timedPassExpiries.size) {
            timedPassExpiries = pruned
            persistTimedPassMap(pruned)
        }
        val legacyUnlocked = prefs.getStringSet("unlocked_themes", emptySet()) ?: emptySet()
        _unlockedThemeIds.value = TimedUnlockPassPolicy.activeWallpaperIds(pruned, legacyUnlocked, nowMs)
        _unlockedPlayerThemeIds.value = TimedUnlockPassPolicy.activePlayerThemeIds(pruned, nowMs)
        _unlockedWidgetIds.value = TimedUnlockPassPolicy.activeWidgetIds(pruned, nowMs)
        _karaokePassExpiryMs.value = TimedUnlockPassPolicy.activeKaraokeExpiry(pruned, nowMs)
    }

    private fun persistTimedPassMap(map: Map<String, Long>) {
        try {
            prefs.edit().putString("timed_unlock_expiries", json.encodeToString(map)).apply()
        } catch (e: Exception) {
            Log.e("MusicRepository", "Failed saving timed unlock expiries", e)
        }
    }

    fun unlockThemeByAd(theme: AppTheme) {
        val now = System.currentTimeMillis()
        val updatedMap = TimedUnlockPassPolicy.grantPass(
            timedPassExpiries,
            TimedUnlockPassPolicy.wallpaperKey(theme),
            now
        )
        timedPassExpiries = updatedMap
        persistTimedPassMap(updatedMap)
        refreshTimedUnlockFlows(now)
    }

    fun unlockPlayerThemeByAd(playerTheme: PlayerTheme) {
        val now = System.currentTimeMillis()
        val updatedMap = TimedUnlockPassPolicy.grantPass(
            timedPassExpiries,
            TimedUnlockPassPolicy.playerThemeKey(playerTheme),
            now
        )
        timedPassExpiries = updatedMap
        persistTimedPassMap(updatedMap)
        refreshTimedUnlockFlows(now)
    }

    fun unlockWidgetByAd(widgetId: String) {
        val now = System.currentTimeMillis()
        val updatedMap = TimedUnlockPassPolicy.grantPass(
            timedPassExpiries,
            TimedUnlockPassPolicy.widgetKey(widgetId),
            now
        )
        timedPassExpiries = updatedMap
        persistTimedPassMap(updatedMap)
        refreshTimedUnlockFlows(now)
    }

    fun unlockKaraokeByAd() {
        val now = System.currentTimeMillis()
        val updatedMap = TimedUnlockPassPolicy.grantPass(
            timedPassExpiries,
            TimedUnlockPassPolicy.KEY_KARAOKE_STUDIO,
            now
        )
        timedPassExpiries = updatedMap
        persistTimedPassMap(updatedMap)
        refreshTimedUnlockFlows(now)
    }

    fun isThemeUnlocked(theme: AppTheme, isPro: Boolean): Boolean {
        return !theme.isProOnly || isPro || _unlockedThemeIds.value.contains(theme.idStr)
    }
    fun updateTrackDuration(trackId: String, durationSec: Long) {
        _tracks.update { current ->
            current.map {
                if (it.id == trackId && (it.duration <= 0L || it.duration != durationSec)) {
                    it.copy(duration = durationSec)
                } else it
            }.distinctBy { it.id }
        }
    }
    fun saveEqualizer(eq: EqualizerSettings) = updateEqualizerSettings(eq)
    fun saveSettings(settings: PlayerSettings) = updateSettings(settings)

    fun syncFirebaseSettings() {
        coroutineScope.launch {
            firebaseService.fetchSettingsFromCloud()
            val email = userProfile.value.email
            if (email.isNotBlank()) {
                firebaseService.fetchSubscriptionFromCloud(email)
                firebaseService.fetchUserProfileFromFirestore(email)
            }
        }
    }

    suspend fun updateFirebaseSettings(remote: com.sonance.musicplayer.model.RemoteBackendSettings) =
        firebaseService.pushSettingsToCloud(remote)

    fun signInWithEmail(email: String, password: String, onResult: (Result<UserProfile>) -> Unit) {
        coroutineScope.launch {
            val res = firebaseService.signInWithEmail(email, password)
            if (res.isSuccess) {
                val profile = res.getOrNull()!!
                if (profile.isPro) {
                    firebaseService.updateSubscriptionLocal(
                        userSubscription.value.copy(
                            isPro = true,
                            plan = profile.plan,
                            userEmail = profile.email,
                            userName = profile.displayName,
                            authProvider = "email"
                        )
                    )
                }
            }
            withContext(Dispatchers.Main) {
                onResult(res)
            }
        }
    }

    fun signUpWithEmail(email: String, password: String, displayName: String, onResult: (Result<UserProfile>) -> Unit) {
        coroutineScope.launch {
            val res = firebaseService.signUpWithEmail(email, password, displayName)
            withContext(Dispatchers.Main) {
                onResult(res)
            }
        }
    }

    fun signInWithGoogle(email: String, displayName: String = "", onResult: (Result<UserProfile>) -> Unit) {
        coroutineScope.launch {
            val res = firebaseService.signInWithGoogle(email, displayName)
            if (res.isSuccess) {
                val profile = res.getOrNull()!!
                if (profile.isPro) {
                    firebaseService.updateSubscriptionLocal(
                        userSubscription.value.copy(
                            isPro = true,
                            plan = profile.plan,
                            userEmail = profile.email,
                            userName = profile.displayName,
                            authProvider = "google"
                        )
                    )
                }
            }
            withContext(Dispatchers.Main) {
                onResult(res)
            }
        }
    }

    fun sendPasswordReset(email: String, onResult: (Result<Unit>) -> Unit) {
        coroutineScope.launch {
            val res = firebaseService.sendPasswordReset(email)
            withContext(Dispatchers.Main) {
                onResult(res)
            }
        }
    }

    fun syncUserProfileToFirebaseConsole(onResult: ((Result<UserProfile>) -> Unit)? = null) {
        coroutineScope.launch {
            val current = userProfile.value
            val playlistCount = _playlists.value.size
            val favoriteCount = _tracks.value.count { it.isFavorite }
            val res = firebaseService.pushUserProfileToFirestore(current, playlistCount, favoriteCount)
            withContext(Dispatchers.Main) {
                onResult?.invoke(res)
            }
        }
    }

    fun subscribePro(
        plan: String,
        price: String,
        email: String,
        provider: String = "google_play",
        orderId: String = "",
        purchaseToken: String = ""
    ) {
        coroutineScope.launch {
            val now = System.currentTimeMillis()
            val normalizedPlan = com.sonance.musicplayer.billing.GooglePlayBillingManager.normalizePlanName(plan)
            val expiry = com.sonance.musicplayer.billing.GooglePlayBillingManager.computeExpiryTimestamp(normalizedPlan, now)
            val resolvedProductId = com.sonance.musicplayer.billing.GooglePlayBillingManager.resolveProductIdForPlan(normalizedPlan)
            val resolvedPrice = price.ifBlank {
                com.sonance.musicplayer.billing.GooglePlayBillingManager.defaultFallbackPriceForPlan(normalizedPlan)
            }

            val sub = com.sonance.musicplayer.model.UserSubscription(
                isPro = true,
                plan = normalizedPlan,
                price = resolvedPrice,
                userEmail = email,
                userName = email.substringBefore("@").replaceFirstChar { it.uppercase() },
                authProvider = provider,
                purchaseTimestamp = now,
                expiryTimestamp = expiry,
                syncStatus = "Active Pro ($normalizedPlan)",
                orderId = orderId,
                purchaseToken = purchaseToken,
                productId = resolvedProductId
            )
            firebaseService.updateSubscriptionLocal(sub)
            firebaseService.pushSubscriptionToCloud(sub)

            // Also update user profile
            val currentProfile = userProfile.value
            if (currentProfile.isSignedIn) {
                val updatedProfile = currentProfile.copy(isPro = true, plan = normalizedPlan)
                firebaseService.updateProfileLocal(updatedProfile)
                firebaseService.pushUserProfileToFirestore(updatedProfile, _playlists.value.size, _tracks.value.count { it.isFavorite })
            }
        }
    }

    fun restorePurchases(onResult: (Boolean, String) -> Unit) {
        billingManager.queryExistingPurchases { success, message ->
            if (success) {
                val email = userProfile.value.email.ifBlank {
                    userSubscription.value.userEmail.ifBlank { "subscriber@sonance.app" }
                }
                val currentToken = userSubscription.value.purchaseToken
                if (currentToken.isBlank()) {
                    subscribePro(
                        plan = billingManager.activePlan.value ?: "yearly",
                        price = "",
                        email = email,
                        provider = "google_play",
                        purchaseToken = "restored_${System.currentTimeMillis()}"
                    )
                }
                onResult(true, message)
            } else {
                onResult(false, message.ifBlank { "No active Google Play subscription or lifetime purchase found." })
            }
        }
    }

    fun setDevProState(isPro: Boolean) {
        coroutineScope.launch {
            val current = userSubscription.value
            val updated = if (isPro) {
                current.copy(
                    isPro = true,
                    plan = if (current.plan == "free") "yearly" else current.plan,
                    price = if (current.price.isBlank()) "$1.99/yr" else current.price,
                    userEmail = if (current.userEmail.isBlank()) "subscriber@sonance.app" else current.userEmail,
                    syncStatus = "Music Player PRO (Active)"
                )
            } else {
                current.copy(
                    isPro = false,
                    plan = "free",
                    syncStatus = "Free Tier (Ads Active)"
                )
            }
            firebaseService.updateSubscriptionLocal(updated)
            firebaseService.pushSubscriptionToCloud(updated)

            val profile = userProfile.value
            if (profile.isSignedIn) {
                val updatedProf = profile.copy(isPro = isPro, plan = if (isPro) "yearly" else "free")
                firebaseService.updateProfileLocal(updatedProf)
                firebaseService.pushUserProfileToFirestore(updatedProf)
            }
        }
    }

    fun signInUser(email: String, name: String, provider: String = "google") {
        coroutineScope.launch {
            val current = userSubscription.value
            val updated = current.copy(
                userEmail = email,
                userName = name.ifBlank { email.substringBefore("@").replaceFirstChar { it.uppercase() } },
                authProvider = provider,
                syncStatus = "Signed in as $email"
            )
            firebaseService.updateSubscriptionLocal(updated)
            firebaseService.fetchSubscriptionFromCloud(email)
            firebaseService.signInWithGoogle(email, name)
        }
    }

    fun signOutUser() {
        coroutineScope.launch {
            firebaseService.signOutProfile()
        }
    }

    private val coroutineExceptionHandler = CoroutineExceptionHandler { _, throwable ->
        Log.e("MusicRepository", "Background coroutine error: ${throwable.message}", throwable)
    }
    private val coroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO + coroutineExceptionHandler)
    private var mediaObserver: ContentObserver? = null
    private var persistTracksJob: kotlinx.coroutines.Job? = null
    @Volatile
    private var dirtyTracksToPersist: List<Track>? = null
    private val initialLoadDeferred = CompletableDeferred<Unit>()

    init {
        loadPersistedData()
    }

    suspend fun awaitInitialLoad(timeoutMs: Long = 1500L) {
        if (!initialLoadDeferred.isCompleted) {
            withTimeoutOrNull(timeoutMs) {
                initialLoadDeferred.await()
            }
        }
    }

    private fun startMediaStoreObserver() {
        if (mediaObserver != null) return
        val handler = Handler(Looper.getMainLooper())
        mediaObserver = object : ContentObserver(handler) {
            private var lastScanTime = 0L
            override fun onChange(selfChange: Boolean, uri: Uri?) {
                super.onChange(selfChange, uri)
                val now = System.currentTimeMillis()
                if (now - lastScanTime > 400L) {
                    lastScanTime = now
                    coroutineScope.launch {
                        scanMediaStore(force = true)
                    }
                }
            }
        }
        try {
            context.contentResolver.registerContentObserver(
                MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                true,
                mediaObserver!!
            )
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                context.contentResolver.registerContentObserver(
                    MediaStore.Downloads.EXTERNAL_CONTENT_URI,
                    true,
                    mediaObserver!!
                )
            }
        } catch (e: Exception) {
            Log.e("MusicRepository", "Failed to register ContentObserver", e)
        }
    }

    private fun loadPersistedData() {
        coroutineScope.launch {
            try {
                // 1. Restore Theme & Custom Wallpaper first so UI paints cleanly
                val themeStr = prefs.getString("app_theme", DEFAULT_APP_THEME.idStr)
                val matchingTheme = if (themeStr == null) {
                    DEFAULT_APP_THEME
                } else {
                    AppTheme.entries.find { it.idStr == themeStr } ?: DEFAULT_APP_THEME
                }
                _currentTheme.value = matchingTheme
                val playerThemeStr = prefs.getString("player_theme", PlayerTheme.CLASSIC.idStr)
                _playerTheme.value = PlayerTheme.fromId(playerThemeStr)
                _customWallpaperUri.value = prefs.getString("custom_wallpaper_uri", null)

                // 2. Restore cached Tracks IMMEDIATELY so Home/Library/MiniPlayer show on frame 1
                val deletedSet = deletedPrefs.getStringSet("deleted_keys_set", emptySet()) ?: emptySet()
                val tracksJson = prefs.getString("tracks", null)
                val savedTracks: List<Track> = if (!tracksJson.isNullOrBlank()) {
                    try {
                        val loadNow = System.currentTimeMillis()
                        val parsed: List<Track> = json.decodeFromString(tracksJson)
                        parsed.asSequence()
                            .filter { tr ->
                                tr.sourceType == "local" &&
                                tr.url.isNotBlank() &&
                                !tr.url.startsWith("content://media/internal/") &&
                                !tr.url.contains("SoundHelix") &&
                                MusicFilter.isMusicTrack(tr) &&
                                !isTrackDeleted(tr, deletedSet)
                            }
                            .distinctBy { it.id }
                            .map { tr ->
                                val sanitizedDate = normalizeTimestampToMs(tr.dateAdded, loadNow)
                                if (sanitizedDate != tr.dateAdded) tr.copy(dateAdded = sanitizedDate) else tr
                            }
                            .toList()
                    } catch (e: Exception) {
                        Log.w("MusicRepository", "Failed to parse cached tracks: ${e.message}")
                        emptyList()
                    }
                } else {
                    emptyList()
                }
                _tracks.value = savedTracks

                // 3. Restore Playlists right alongside tracks so Home playlists count renders immediately
                val playlistsJson = prefs.getString("playlists", null)
                if (playlistsJson != null) {
                    try {
                        val loaded: List<Playlist> = json.decodeFromString(playlistsJson)
                        val cleaned = loaded.filterNot { it.id == "playlist-chill" && it.trackIds.isEmpty() }
                        _playlists.value = if (cleaned.isNotEmpty()) cleaned else DefaultTracks.initialPlaylists
                    } catch (e: Exception) {
                        Log.e("MusicRepository", "Failed to parse playlists", e)
                        _playlists.value = DefaultTracks.initialPlaylists
                    }
                } else {
                    _playlists.value = DefaultTracks.initialPlaylists
                }
            } catch (t: Throwable) {
                Log.e("MusicRepository", "Cold-start cache restore warning: ${t.message}")
            } finally {
                initialLoadDeferred.complete(Unit)
            }

            // 4. Restore remaining preferences & passes
            val settingsJson = prefs.getString("player_settings", null)
            if (settingsJson != null) {
                try {
                    _settings.value = json.decodeFromString(settingsJson)
                } catch (e: Exception) {
                    Log.e("MusicRepository", "Failed to parse settings", e)
                }
            }

            val savedTimedJson = prefs.getString("timed_unlock_expiries", null)
            if (!savedTimedJson.isNullOrBlank()) {
                try {
                    val parsed: Map<String, Long> = json.decodeFromString(savedTimedJson)
                    timedPassExpiries = TimedUnlockPassPolicy.pruneExpired(parsed, System.currentTimeMillis())
                } catch (e: Exception) {
                    Log.e("MusicRepository", "Failed to parse timed unlock expiries", e)
                }
            }
            refreshTimedUnlockFlows(System.currentTimeMillis())

            val eqJson = prefs.getString("equalizer_settings", null)
            if (eqJson != null) {
                try {
                    _equalizerSettings.value = json.decodeFromString(eqJson)
                } catch (e: Exception) {
                    Log.e("MusicRepository", "Failed to parse eq", e)
                    _equalizerSettings.value = EqualizerSettings(enabled = false)
                }
            } else {
                _equalizerSettings.value = EqualizerSettings(enabled = false)
            }

            val curSub = userSubscription.value
            if (curSub.isPro && curSub.purchaseToken.isBlank()) {
                firebaseService.updateSubscriptionLocal(com.sonance.musicplayer.model.UserSubscription())
            }

            startMediaStoreObserver()

            // Refresh library quietly in background without blocking initial UI display
            scanMediaStore(force = true)

            // Fetch latest backend settings from Firebase Console
            syncFirebaseSettings()
        }
    }

    suspend fun scanMediaStore(force: Boolean = false): Int = withContext(Dispatchers.IO) {
        val hasPermission = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(context, Manifest.permission.READ_MEDIA_AUDIO) == PackageManager.PERMISSION_GRANTED
        } else {
            ContextCompat.checkSelfPermission(context, Manifest.permission.READ_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED
        }
        if (!hasPermission) {
            Log.d("MusicRepository", "scanMediaStore skipped: Audio storage permission not granted yet")
            return@withContext _tracks.value.size
        }

        val currentTime = System.currentTimeMillis()
        if (!force && (currentTime - lastSuccessfulScanTime < 8_000L || _isScanning.value) && _tracks.value.isNotEmpty()) {
            return@withContext _tracks.value.size
        }

        scanMutex.withLock {
            _isScanning.value = true
            _scanStatus.value = "Scanning storage for music..."
            try {
                val deviceTracks = mutableListOf<Track>()
                val existingMediaIds = mutableSetOf<Long>()
                val existingUrls = mutableSetOf<String>()
                val existingFilePaths = mutableSetOf<String>()

                val scanNow = System.currentTimeMillis()
                val genreByMediaId = mutableMapOf<Long, String>()
                try {
                    context.contentResolver.query(
                        MediaStore.Audio.Genres.EXTERNAL_CONTENT_URI,
                        arrayOf(MediaStore.Audio.Genres._ID, MediaStore.Audio.Genres.NAME),
                        null,
                        null,
                        null
                    )?.use { gCursor ->
                        val gIdCol = gCursor.getColumnIndex(MediaStore.Audio.Genres._ID)
                        val gNameCol = gCursor.getColumnIndex(MediaStore.Audio.Genres.NAME)
                        if (gIdCol >= 0 && gNameCol >= 0) {
                            while (gCursor.moveToNext()) {
                                val gId = gCursor.getLong(gIdCol)
                                val gName = gCursor.getString(gNameCol)?.trim().orEmpty()
                                if (gName.isEmpty() || gName == "<unknown>") continue
                                try {
                                    val membersUri = MediaStore.Audio.Genres.Members.getContentUri("external", gId)
                                    context.contentResolver.query(
                                        membersUri,
                                        arrayOf(MediaStore.Audio.Genres.Members._ID),
                                        null,
                                        null,
                                        null
                                    )?.use { mCursor ->
                                        val mIdCol = mCursor.getColumnIndex(MediaStore.Audio.Genres.Members._ID)
                                        if (mIdCol >= 0) {
                                            while (mCursor.moveToNext()) {
                                                val audioId = mCursor.getLong(mIdCol)
                                                if (!genreByMediaId.containsKey(audioId)) {
                                                    genreByMediaId[audioId] = gName
                                                }
                                            }
                                        }
                                    }
                                } catch (_: Throwable) {
                                }
                            }
                        }
                    }
                } catch (e: Throwable) {
                    Log.w("MusicRepository", "Genres scan note: ${e.message}")
                }

                val standardProjection = buildList {
                    add(MediaStore.Audio.Media._ID)
                    add(MediaStore.Audio.Media.TITLE)
                    add(MediaStore.Audio.Media.ARTIST)
                    add(MediaStore.Audio.Media.ALBUM)
                    add(MediaStore.Audio.Media.DURATION)
                    add(MediaStore.Audio.Media.DATA)
                    add(MediaStore.Audio.Media.DATE_ADDED)
                    add(MediaStore.Audio.Media.DATE_MODIFIED)
                    add(MediaStore.Audio.Media.IS_RINGTONE)
                    add(MediaStore.Audio.Media.IS_ALARM)
                    add(MediaStore.Audio.Media.IS_NOTIFICATION)
                    add(MediaStore.Audio.Media.SIZE)
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                        add(MediaStore.Audio.Media.GENRE)
                    }
                }.toTypedArray()

                fun queryUri(contentUriBase: Uri, selection: String? = null) {
                    var cursor: android.database.Cursor? = null
                    try {
                        cursor = context.contentResolver.query(
                            contentUriBase,
                            standardProjection,
                            selection,
                            null,
                            "${MediaStore.Audio.Media.DATE_ADDED} DESC, ${MediaStore.Audio.Media._ID} DESC"
                        )
                    } catch (e: Exception) {
                        Log.w("MusicRepository", "MediaStore query note on $contentUriBase: ${e.message}, attempting safe fallback")
                        try {
                            val safeProjection = arrayOf(
                                MediaStore.Audio.Media._ID,
                                MediaStore.Audio.Media.TITLE,
                                MediaStore.Audio.Media.ARTIST,
                                MediaStore.Audio.Media.ALBUM,
                                MediaStore.Audio.Media.DURATION,
                                MediaStore.Audio.Media.DATE_ADDED,
                                MediaStore.Audio.Media.DATE_MODIFIED,
                                MediaStore.Audio.Media.IS_RINGTONE,
                                MediaStore.Audio.Media.IS_ALARM,
                                MediaStore.Audio.Media.IS_NOTIFICATION,
                                MediaStore.Audio.Media.SIZE
                            )
                            cursor = context.contentResolver.query(
                                contentUriBase,
                                safeProjection,
                                selection,
                                null,
                                null
                            )
                        } catch (e2: Exception) {
                            Log.e("MusicRepository", "Fallback query failed on $contentUriBase: ${e2.message}")
                        }
                    }

                    try {
                        cursor?.use {
                            val idCol = it.getColumnIndex(MediaStore.Audio.Media._ID)
                            if (idCol < 0) return@use
                            val titleCol = it.getColumnIndex(MediaStore.Audio.Media.TITLE)
                            val artistCol = it.getColumnIndex(MediaStore.Audio.Media.ARTIST)
                            val albumCol = it.getColumnIndex(MediaStore.Audio.Media.ALBUM)
                            val durationCol = it.getColumnIndex(MediaStore.Audio.Media.DURATION)
                            val dataCol = it.getColumnIndex(MediaStore.Audio.Media.DATA)
                            val dateAddedCol = it.getColumnIndex(MediaStore.Audio.Media.DATE_ADDED)
                            val dateModifiedCol = it.getColumnIndex(MediaStore.Audio.Media.DATE_MODIFIED)
                            val isRingtoneCol = it.getColumnIndex(MediaStore.Audio.Media.IS_RINGTONE)
                            val isAlarmCol = it.getColumnIndex(MediaStore.Audio.Media.IS_ALARM)
                            val isNotificationCol = it.getColumnIndex(MediaStore.Audio.Media.IS_NOTIFICATION)
                            val sizeCol = it.getColumnIndex(MediaStore.Audio.Media.SIZE)
                            val genreCol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                                it.getColumnIndex(MediaStore.Audio.Media.GENRE)
                            } else -1

                            while (it.moveToNext()) {
                                val mediaId = it.getLong(idCol)
                                if (existingMediaIds.contains(mediaId)) continue

                                val durationMs = if (durationCol >= 0) it.getLong(durationCol) else 0L

                                // Skip audio files shorter than 30 seconds in the library
                                if (durationMs in 1..29999L) {
                                    continue
                                }

                                val isRingtone = if (isRingtoneCol >= 0) it.getInt(isRingtoneCol) else 0
                                val isAlarm = if (isAlarmCol >= 0) it.getInt(isAlarmCol) else 0
                                val isNotification = if (isNotificationCol >= 0) it.getInt(isNotificationCol) else 0

                                // Only exclude ringtones, alarms, and notifications if short audio clip (< 30s)
                                if (durationMs in 1..29999L && (isRingtone != 0 || isAlarm != 0 || isNotification != 0)) {
                                    continue
                                }

                                val rawTitle = if (titleCol >= 0) it.getString(titleCol) else null
                                val rawArtist = if (artistCol >= 0) it.getString(artistCol) else null
                                val rawAlbum = if (albumCol >= 0) it.getString(albumCol) else null
                                val dataPath = if (dataCol >= 0) it.getString(dataCol) ?: "" else ""
                                val dateAddedRaw = if (dateAddedCol >= 0) it.getLong(dateAddedCol) else 0L
                                val dateModifiedRaw = if (dateModifiedCol >= 0) it.getLong(dateModifiedCol) else 0L
                                val sizeBytes = if (sizeCol >= 0) it.getLong(sizeCol) else 0L

                                val fileName = if (dataPath.isNotEmpty()) File(dataPath).name else ""
                                val lowerData = dataPath.lowercase(java.util.Locale.ROOT)
                                val lowerName = fileName.lowercase(java.util.Locale.ROOT)
                                val lowerTitle = (rawTitle ?: "").lowercase(java.util.Locale.ROOT)

                                // Filter out WhatsApp voice notes and phone call recordings if duration < 30 seconds
                                if (durationMs < 30000L && durationMs > 0L) {
                                    if (lowerData.contains("whatsapp voice notes") ||
                                        lowerData.contains("call recording") ||
                                        lowerData.contains("voice recorder")
                                    ) {
                                        continue
                                    }
                                }

                                if (lowerName.startsWith("ptt-") || lowerTitle.startsWith("ptt-") ||
                                    lowerName.startsWith("call@") || lowerTitle.startsWith("call@")
                                ) {
                                    continue
                                }

                                val title = rawTitle?.takeIf { t -> t.isNotBlank() }
                                    ?: fileName.substringBeforeLast('.').takeIf { d -> d.isNotBlank() }
                                    ?: "Track $mediaId"
                                val artist = rawArtist?.takeIf { a -> a.isNotBlank() && a != "<unknown>" } ?: "Unknown Artist"
                                val album = rawAlbum?.takeIf { al -> al.isNotBlank() } ?: "Music"

                                existingMediaIds.add(mediaId)
                                if (dataPath.isNotEmpty()) existingFilePaths.add(dataPath.lowercase(java.util.Locale.ROOT))

                                val contentUri = ContentUris.withAppendedId(contentUriBase, mediaId).toString()
                                existingUrls.add(contentUri)

                                val addedMs = normalizeTimestampToMs(dateAddedRaw, scanNow)
                                val modifiedMs = normalizeTimestampToMs(dateModifiedRaw, scanNow)
                                val fileModMs = if (addedMs <= 0L && modifiedMs <= 0L && dataPath.isNotEmpty()) {
                                    try {
                                        normalizeTimestampToMs(File(dataPath).lastModified(), scanNow)
                                    } catch (_: Exception) {
                                        0L
                                    }
                                } else 0L
                                val effectiveAdded = maxOf(addedMs, modifiedMs, fileModMs).let {
                                    if (it > 0L) it else scanNow
                                }

                                val folder = if (dataPath.isNotEmpty()) {
                                    try { File(dataPath).parent ?: "Phone Storage" } catch (_: Exception) { "Phone Storage" }
                                } else "Phone Storage"

                                val sizeMb = String.format(java.util.Locale.ROOT, "%.1f MB", sizeBytes / (1024.0 * 1024.0))
                                val albumArtUri = "content://media/external/audio/media/$mediaId/albumart"

                                val rawGenre = if (genreCol >= 0) it.getString(genreCol)?.trim().orEmpty() else ""
                                val resolvedGenre = when {
                                    rawGenre.isNotBlank() && rawGenre != "<unknown>" -> rawGenre
                                    else -> genreByMediaId[mediaId].orEmpty()
                                }
                                val track = Track(
                                    id = "local-$mediaId",
                                    title = title,
                                    artist = artist,
                                    album = album,
                                    genre = resolvedGenre,
                                    duration = durationMs / 1000L,
                                    url = contentUri,
                                    coverArt = albumArtUri,
                                    folder = folder,
                                    dateAdded = effectiveAdded,
                                    fileSize = sizeMb,
                                    sourceType = "local"
                                )
                                if (!isTrackDeleted(track)) {
                                    deviceTracks.add(track)
                                }
                            }
                        }
                    } catch (e: Exception) {
                        Log.w("MusicRepository", "MediaStore query processing error on $contentUriBase: ${e.message}")
                    }
                }

                // 1. Query Primary External Storage MediaStore (Where phone music is stored)
                queryUri(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI)

                // 2. Query any SD card / external storage volume names on Android 10+
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    try {
                        val volumeNames = MediaStore.getExternalVolumeNames(context)
                        for (vol in volumeNames) {
                            if (vol != MediaStore.VOLUME_EXTERNAL && vol != "external_primary") {
                                queryUri(MediaStore.Audio.Media.getContentUri(vol))
                            }
                        }
                    } catch (e: Exception) {
                        Log.w("MusicRepository", "Volume enumeration note: ${e.message}")
                    }
                }

                // 3. Fallback to VOLUME_EXTERNAL if primary returned 0 on Android 10+
                if (deviceTracks.isEmpty() && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    try {
                        queryUri(MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL))
                    } catch (e: Exception) {
                        Log.w("MusicRepository", "VOLUME_EXTERNAL note: ${e.message}")
                    }
                }

                // 4. Query MediaStore.Downloads on Android 10+ for freshly downloaded/received audio files
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    try {
                        val dlProjection = arrayOf(
                            MediaStore.Downloads._ID,
                            MediaStore.Downloads.DISPLAY_NAME,
                            MediaStore.Downloads.TITLE,
                            MediaStore.Downloads.DATE_ADDED,
                            MediaStore.Downloads.DATE_MODIFIED,
                            MediaStore.Downloads.SIZE,
                            MediaStore.Downloads.DATA
                        )
                        context.contentResolver.query(
                            MediaStore.Downloads.EXTERNAL_CONTENT_URI,
                            dlProjection,
                            "${MediaStore.Downloads.MIME_TYPE} LIKE 'audio/%'",
                            null,
                            "${MediaStore.Downloads.DATE_ADDED} DESC"
                        )?.use { cursor ->
                            val idCol = cursor.getColumnIndex(MediaStore.Downloads._ID)
                            val nameCol = cursor.getColumnIndex(MediaStore.Downloads.DISPLAY_NAME)
                            val titleCol = cursor.getColumnIndex(MediaStore.Downloads.TITLE)
                            val addedCol = cursor.getColumnIndex(MediaStore.Downloads.DATE_ADDED)
                            val modCol = cursor.getColumnIndex(MediaStore.Downloads.DATE_MODIFIED)
                            val sizeCol = cursor.getColumnIndex(MediaStore.Downloads.SIZE)
                            val dataCol = cursor.getColumnIndex(MediaStore.Downloads.DATA)

                            while (idCol >= 0 && cursor.moveToNext()) {
                                val dlId = cursor.getLong(idCol)
                                val dataPath = if (dataCol >= 0) cursor.getString(dataCol) ?: "" else ""
                                val lowerPath = dataPath.lowercase(java.util.Locale.ROOT)
                                if (lowerPath.isNotEmpty() && existingFilePaths.contains(lowerPath)) continue

                                val displayName = if (nameCol >= 0) cursor.getString(nameCol) ?: "" else ""
                                val rawTitle = if (titleCol >= 0) cursor.getString(titleCol) else null
                                val cleanTitle = rawTitle?.takeIf { it.isNotBlank() }
                                    ?: displayName.substringBeforeLast('.').takeIf { it.isNotBlank() }
                                    ?: "Download $dlId"
                                val sizeBytes = if (sizeCol >= 0) cursor.getLong(sizeCol) else 0L
                                if (sizeBytes in 1..262_144L) continue // Skip tiny audio clips (< 256 KB)

                                val addedMs = if (addedCol >= 0) normalizeTimestampToMs(cursor.getLong(addedCol), scanNow) else 0L
                                val modMs = if (modCol >= 0) normalizeTimestampToMs(cursor.getLong(modCol), scanNow) else 0L
                                val fileModMs = if (dataPath.isNotEmpty()) {
                                    try { normalizeTimestampToMs(File(dataPath).lastModified(), scanNow) } catch (_: Exception) { 0L }
                                } else 0L
                                val effectiveAdded = maxOf(addedMs, modMs, fileModMs).let { if (it > 0L) it else scanNow }
                                val dlUri = ContentUris.withAppendedId(MediaStore.Downloads.EXTERNAL_CONTENT_URI, dlId).toString()
                                val folder = if (dataPath.isNotEmpty()) {
                                    try { File(dataPath).parent ?: "Download" } catch (_: Exception) { "Download" }
                                } else "Download"

                                val dlTrack = Track(
                                    id = "download-$dlId",
                                    title = cleanTitle,
                                    artist = "Unknown Artist",
                                    album = "Downloads",
                                    duration = 0L,
                                    url = dlUri,
                                    coverArt = "",
                                    folder = folder,
                                    dateAdded = effectiveAdded,
                                    fileSize = String.format(java.util.Locale.ROOT, "%.1f MB", sizeBytes / (1024.0 * 1024.0)),
                                    sourceType = "local"
                                )
                                if (!isTrackDeleted(dlTrack) && MusicFilter.isMusicTrack(dlTrack)) {
                                    if (lowerPath.isNotEmpty()) existingFilePaths.add(lowerPath)
                                    deviceTracks.add(dlTrack)
                                }
                            }
                        }
                    } catch (e: Exception) {
                        Log.w("MusicRepository", "Downloads audio scan note: ${e.message}")
                    }
                }

                val existingTracks = _tracks.value
                val existingFavorites = existingTracks.filter { it.isFavorite }.map { it.id }.toSet()
                val existingLyrics = existingTracks.filter { it.lyrics.isNotBlank() }.associate { it.id to it.lyrics }

                val newTrackList = if (deviceTracks.isNotEmpty()) {
                    val deduplicated = deduplicateTracks(deviceTracks.filter { !isTrackDeleted(it) })
                    val baselineSeeded = discoveryPrefs.getBoolean("discovery_baseline_seeded_v2", false)
                    val discoveryEditor = discoveryPrefs.edit()
                    var discoveryDirty = false

                    // Identify newly discovered songs that did not exist in the previous baseline
                    val newBatchIds = if (baselineSeeded) {
                        deduplicated.filter { t ->
                            val nk = getNormTrackKey(t.title, t.artist)
                            !discoveryPrefs.contains(t.id) && (nk.isBlank() || !discoveryPrefs.contains("nk:$nk"))
                        }.sortedBy { it.dateAdded }.mapIndexed { idx, t -> t.id to idx }.toMap()
                    } else {
                        emptyMap()
                    }

                    val updatedDeviceTracks = deduplicated.map { t ->
                        val normKey = getNormTrackKey(t.title, t.artist)
                        val persistentPlayCount = maxOf(
                            playCountPrefs.getInt(t.id, 0),
                            if (normKey.isNotBlank()) playCountPrefs.getInt(normKey, 0) else 0,
                            t.playCount
                        )
                        val persistentLastPlayed = maxOf(
                            lastPlayedPrefs.getLong(t.id, 0L),
                            if (normKey.isNotBlank()) lastPlayedPrefs.getLong(normKey, 0L) else 0L,
                            t.lastPlayed
                        )
                        val isFav = existingFavorites.contains(t.id) ||
                                favoritesPrefs.getBoolean(t.id, false) ||
                                (normKey.isNotBlank() && favoritesPrefs.getBoolean(normKey, false)) ||
                                t.isFavorite

                        val effectiveDiscoveredAdded = if (!baselineSeeded) {
                            val baselineTs = t.dateAdded.takeIf { it > 0L } ?: scanNow
                            discoveryEditor.putLong(t.id, baselineTs)
                            if (normKey.isNotBlank()) discoveryEditor.putLong("nk:$normKey", baselineTs)
                            discoveryDirty = true
                            baselineTs
                        } else {
                            val newIdx = newBatchIds[t.id]
                            if (newIdx != null) {
                                // Newly downloaded/received track picked up by the app -> always surface first!
                                val newlyDiscoveredTs = (scanNow - (newBatchIds.size - 1 - newIdx)).coerceAtLeast(1L)
                                discoveryEditor.putLong(t.id, newlyDiscoveredTs)
                                if (normKey.isNotBlank()) discoveryEditor.putLong("nk:$normKey", newlyDiscoveredTs)
                                discoveryDirty = true
                                maxOf(t.dateAdded, newlyDiscoveredTs)
                            } else {
                                val knownTs = maxOf(
                                    discoveryPrefs.getLong(t.id, 0L),
                                    if (normKey.isNotBlank()) discoveryPrefs.getLong("nk:$normKey", 0L) else 0L
                                )
                                maxOf(t.dateAdded, knownTs)
                            }
                        }

                        t.copy(
                            isFavorite = isFav,
                            playCount = persistentPlayCount,
                            lastPlayed = persistentLastPlayed,
                            lyrics = existingLyrics[t.id] ?: t.lyrics,
                            dateAdded = effectiveDiscoveredAdded
                        )
                    }

                    if (!baselineSeeded) {
                        discoveryEditor.putBoolean("discovery_baseline_seeded_v2", true)
                        discoveryDirty = true
                    }
                    if (discoveryDirty) {
                        discoveryEditor.apply()
                    }

                    updatedDeviceTracks.sortedWith(com.sonance.musicplayer.util.TrackComparators.TitleComparator)
                } else {
                    val validExisting = existingTracks.filter { it.sourceType == "local" && MusicFilter.isMusicTrack(it) && !it.url.startsWith("content://media/internal/") && !isTrackDeleted(it) }
                    deduplicateTracks(validExisting)
                }

                _tracks.value = newTrackList
                persistTracks(newTrackList, immediate = true)
                _scanStatus.value = "Found ${newTrackList.size} songs"
                lastSuccessfulScanTime = System.currentTimeMillis()
                newTrackList.size
            } catch (e: Exception) {
                Log.e("MusicRepository", "Error scanning music library: ${e.message}", e)
                _tracks.value.size
            } finally {
                _isScanning.value = false
            }
        }
    }

    /**
     * Expose central isMusicTrack check for external consumers.
     */
    fun isMusicTrack(track: Track): Boolean = MusicFilter.isMusicTrack(track)

    fun toggleFavorite(trackId: String) {
        val target = _tracks.value.find { it.id == trackId }
        val newFav = !(target?.isFavorite ?: false)
        var latestList: List<Track> = emptyList()
        _tracks.update { current ->
            current.map {
                if (it.id == trackId) it.copy(isFavorite = newFav) else it
            }.distinctBy { it.id }.also { latestList = it }
        }
        coroutineScope.launch {
            favoritesPrefs.edit().putBoolean(trackId, newFav).apply()
            if (target != null) {
                val normKey = getNormTrackKey(target.title, target.artist)
                if (normKey.isNotBlank()) {
                    favoritesPrefs.edit().putBoolean(normKey, newFav).apply()
                }
            }
        }
        persistTracks(latestList)
    }

    fun recordRecentPlay(trackId: String, title: String = "", artist: String = "") {
        val now = System.currentTimeMillis()
        val targetTrack = _tracks.value.find { it.id == trackId }
        val effectiveTitle = title.ifBlank { targetTrack?.title ?: "" }
        val effectiveArtist = artist.ifBlank { targetTrack?.artist ?: "" }
        val normKey = getNormTrackKey(effectiveTitle, effectiveArtist)

        var latestList: List<Track> = emptyList()
        _tracks.update { current ->
            current.map {
                val matches = it.id == trackId || (normKey.isNotBlank() && getNormTrackKey(it.title, it.artist) == normKey)
                if (matches) {
                    it.copy(lastPlayed = now)
                } else it
            }.distinctBy { it.id }.also { latestList = it }
        }
        coroutineScope.launch {
            lastPlayedPrefs.edit().putLong(trackId, now).apply()
            if (normKey.isNotBlank()) {
                lastPlayedPrefs.edit().putLong(normKey, now).apply()
            }
        }
        persistTracks(latestList)
    }

    fun recordTrackPlayed(trackId: String, title: String = "", artist: String = "") {
        val now = System.currentTimeMillis()
        val targetTrack = _tracks.value.find { it.id == trackId }
        val effectiveTitle = title.ifBlank { targetTrack?.title ?: "" }
        val effectiveArtist = artist.ifBlank { targetTrack?.artist ?: "" }
        val normKey = getNormTrackKey(effectiveTitle, effectiveArtist)

        val currentCount = maxOf(
            playCountPrefs.getInt(trackId, 0),
            if (normKey.isNotBlank()) playCountPrefs.getInt(normKey, 0) else 0,
            targetTrack?.playCount ?: 0
        )
        val newCount = currentCount + 1

        var latestList: List<Track> = emptyList()
        _tracks.update { current ->
            current.map {
                val matches = it.id == trackId || (normKey.isNotBlank() && getNormTrackKey(it.title, it.artist) == normKey)
                if (matches) {
                    it.copy(
                        playCount = newCount,
                        lastPlayed = now
                    )
                } else it
            }.distinctBy { it.id }.also { latestList = it }
        }
        coroutineScope.launch {
            playCountPrefs.edit().apply {
                putInt(trackId, newCount)
                if (normKey.isNotBlank()) putInt(normKey, newCount)
                apply()
            }
            lastPlayedPrefs.edit().apply {
                putLong(trackId, now)
                if (normKey.isNotBlank()) putLong(normKey, now)
                apply()
            }
        }
        persistTracks(latestList)
        Log.i("MusicRepository", "Play recorded for '$effectiveTitle' (id=$trackId), new count=$newCount")
    }

    fun syncTrackPlayCount(trackId: String) {
        coroutineScope.launch {
            val targetTrack = _tracks.value.find { it.id == trackId }
            val normKey = if (targetTrack != null) getNormTrackKey(targetTrack.title, targetTrack.artist) else ""
            val count = maxOf(
                playCountPrefs.getInt(trackId, 0),
                if (normKey.isNotBlank()) playCountPrefs.getInt(normKey, 0) else 0,
                targetTrack?.playCount ?: 0
            )
            val now = maxOf(
                lastPlayedPrefs.getLong(trackId, 0L),
                if (normKey.isNotBlank()) lastPlayedPrefs.getLong(normKey, 0L) else 0L,
                targetTrack?.lastPlayed ?: 0L
            )
            val updated = _tracks.value.map {
                val matches = it.id == trackId || (normKey.isNotBlank() && getNormTrackKey(it.title, it.artist) == normKey)
                if (matches) {
                    it.copy(
                        playCount = count,
                        lastPlayed = if (now > 0L) now else it.lastPlayed
                    )
                } else it
            }
            _tracks.value = updated
            persistTracks(updated)
        }
    }

    fun incrementPlayCount(trackId: String, title: String = "", artist: String = "") {
        recordTrackPlayed(trackId, title, artist)
    }

    fun saveLastPlaybackState(trackId: String, positionMs: Long, queueIds: List<String>, queueIndex: Int) {
        try {
            // Keep stored queue snapshot compact so SharedPreferences stays fast on slow devices.
            val cappedIds = if (queueIds.size > 400) {
                val start = (queueIndex - 100).coerceAtLeast(0)
                val end = (start + 400).coerceAtMost(queueIds.size)
                queueIds.subList(start, end)
            } else {
                queueIds
            }
            playbackPrefs.edit()
                .putString("last_played_track_id", trackId)
                .putLong("last_played_position_ms", positionMs)
                .putString("last_queue_ids", cappedIds.joinToString(","))
                .putInt("last_queue_index", if (queueIds.size > 400) (queueIndex - (queueIndex - 100).coerceAtLeast(0)).coerceAtLeast(0) else queueIndex)
                .apply()
        } catch (_: Exception) {}
    }

    fun saveLastPlaybackPositionOnly(trackId: String, positionMs: Long, queueIndex: Int) {
        try {
            playbackPrefs.edit()
                .putString("last_played_track_id", trackId)
                .putLong("last_played_position_ms", positionMs)
                .putInt("last_queue_index", queueIndex)
                .apply()
        } catch (_: Exception) {}
    }

    fun getLastPlaybackTrackId(): String? =
        playbackPrefs.getString("last_played_track_id", null)
            ?: prefs.getString("last_played_track_id", null)

    fun getLastPlaybackPositionMs(): Long =
        if (playbackPrefs.contains("last_played_position_ms")) {
            playbackPrefs.getLong("last_played_position_ms", 0L)
        } else {
            prefs.getLong("last_played_position_ms", 0L)
        }

    fun getLastQueueIds(): List<String> {
        val str = playbackPrefs.getString("last_queue_ids", null)
            ?: prefs.getString("last_queue_ids", null)
            ?: return emptyList()
        return str.split(",").filter { it.isNotBlank() }
    }

    fun getLastQueueIndex(): Int =
        if (playbackPrefs.contains("last_queue_index")) {
            playbackPrefs.getInt("last_queue_index", 0)
        } else {
            prefs.getInt("last_queue_index", 0)
        }

    fun updateLyrics(trackId: String, lyrics: String) {
        // Lyrics are already persisted individually under filesDir/lyrics by LyricsRepository;
        // updating only in-memory _tracks prevents multi-MB SharedPreferences rewrites when data turns on.
        _tracks.update { current ->
            current.map {
                if (it.id == trackId) it.copy(lyrics = lyrics) else it
            }.distinctBy { it.id }
        }
    }

    fun addTrack(track: Track) {
        if (!MusicFilter.isMusicTrack(track)) return
        var latestList: List<Track> = emptyList()
        _tracks.update { current ->
            (listOf(track) + current.filter { it.id != track.id })
                .distinctBy { it.id }
                .also { latestList = it }
        }
        persistTracks(latestList)
    }

    fun deleteTrack(trackId: String) {
        deleteTracks(listOf(trackId))
    }

    fun deleteTracks(trackIds: Collection<String>) {
        if (trackIds.isEmpty()) return
        val idSet = trackIds.toSet()
        val targets = _tracks.value.filter { it.id in idSet }

        // Find all duplicate tracks in the library that match any of the targets
        val allDuplicatesToDelete = _tracks.value.filter { current ->
            current.id in idSet || targets.any { target -> areTracksDuplicate(current, target) }
        }

        val allIdsToDelete = (idSet + allDuplicatesToDelete.map { it.id }).toSet()

        // Mark all as deleted in persistent blacklist so scans never re-add them
        allDuplicatesToDelete.forEach { track ->
            markTrackAsDeleted(track)

            // Attempt physical file deletion across all supported URI and path formats
            try {
                if (track.url.startsWith("content://")) {
                    val uri = Uri.parse(track.url)
                    try {
                        context.contentResolver.delete(uri, null, null)
                    } catch (se: SecurityException) {
                        Log.w("MusicRepository", "Scoped storage delete restricted for ${track.url}: ${se.message}")
                    }

                    if (track.id.startsWith("local-")) {
                        val mid = track.id.removePrefix("local-").toLongOrNull()
                        if (mid != null) {
                            try {
                                context.contentResolver.delete(
                                    MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                                    "${MediaStore.Audio.Media._ID} = ?",
                                    arrayOf(mid.toString())
                                )
                            } catch (_: Exception) {}
                        }
                    } else if (track.id.startsWith("download-")) {
                        val did = track.id.removePrefix("download-").toLongOrNull()
                        if (did != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                            try {
                                context.contentResolver.delete(
                                    MediaStore.Downloads.EXTERNAL_CONTENT_URI,
                                    "${MediaStore.Downloads._ID} = ?",
                                    arrayOf(did.toString())
                                )
                            } catch (_: Exception) {}
                        }
                    }
                } else {
                    val path = if (track.url.startsWith("file://")) {
                        Uri.parse(track.url).path ?: track.url.removePrefix("file://")
                    } else {
                        track.url
                    }
                    if (path.isNotBlank()) {
                        val file = File(path)
                        if (file.exists()) {
                            file.delete()
                        }
                        try {
                            MediaScannerConnection.scanFile(context, arrayOf(path), null, null)
                        } catch (_: Exception) {}
                    }
                }
            } catch (e: Exception) {
                Log.w("MusicRepository", "Error attempting physical file deletion for '${track.title}': ${e.message}")
            }
        }

        val updated = _tracks.value.filter { it.id !in allIdsToDelete }
        _tracks.value = updated
        persistTracks(updated, immediate = true)

        // Remove from playlists
        val updatedPlaylists = _playlists.value.map { pl ->
            pl.copy(trackIds = pl.trackIds.filter { it !in allIdsToDelete })
        }
        _playlists.value = updatedPlaylists
        persistPlaylists(updatedPlaylists)
    }

    fun createPlaylist(name: String, color: String = "#38bdf8") {
        val newPl = Playlist(
            id = "pl-${UUID.randomUUID()}",
            name = name.trim().ifEmpty { "New Playlist" },
            color = color,
            trackIds = emptyList(),
            createdAt = System.currentTimeMillis()
        )
        val updated = _playlists.value + newPl
        _playlists.value = updated
        persistPlaylists(updated)
    }

    fun addTrackToPlaylist(trackId: String, playlistId: String) {
        addTracksToPlaylist(listOf(trackId), playlistId)
    }

    fun addTracksToPlaylist(trackIds: Collection<String>, playlistId: String) {
        if (trackIds.isEmpty()) return
        val insertTop = _settings.value.addMusicToPlaylistPosition == "Top"
        val updated = _playlists.value.map { pl ->
            if (pl.id == playlistId) {
                val existing = pl.trackIds.toSet()
                val toAdd = trackIds.filterNot { existing.contains(it) }
                val newTracks = if (insertTop) toAdd + pl.trackIds else pl.trackIds + toAdd
                pl.copy(trackIds = newTracks)
            } else pl
        }
        _playlists.value = updated
        persistPlaylists(updated)
    }

    fun addTracksToFavorites(trackIds: Collection<String>) {
        if (trackIds.isEmpty()) return
        val idSet = trackIds.toSet()
        val updated = _tracks.value.map {
            if (it.id in idSet) it.copy(isFavorite = true) else it
        }
        _tracks.value = updated
        persistTracks(updated)
    }

    fun removeTrackFromPlaylist(trackId: String, playlistId: String) {
        val updated = _playlists.value.map { pl ->
            if (pl.id == playlistId) {
                pl.copy(trackIds = pl.trackIds.filter { it != trackId })
            } else pl
        }
        _playlists.value = updated
        persistPlaylists(updated)
    }

    fun deletePlaylist(playlistId: String) {
        val updated = _playlists.value.filter { it.id != playlistId }
        _playlists.value = updated
        persistPlaylists(updated)
    }

    fun setTheme(theme: AppTheme) {
        _currentTheme.value = theme
        prefs.edit().putString("app_theme", theme.idStr).apply()
    }

    fun updateEqualizerSettings(eq: EqualizerSettings) {
        _equalizerSettings.value = eq
        coroutineScope.launch {
            try {
                prefs.edit().putString("equalizer_settings", json.encodeToString(eq)).apply()
            } catch (e: Exception) {
                Log.e("MusicRepository", "Failed saving eq settings", e)
            }
        }
    }

    fun updateSettings(settings: PlayerSettings) {
        _settings.value = settings
        coroutineScope.launch {
            try {
                prefs.edit().putString("player_settings", json.encodeToString(settings)).apply()
            } catch (e: Exception) {
                Log.e("MusicRepository", "Failed saving player settings", e)
            }
        }
    }

    private fun persistTracks(list: List<Track>, immediate: Boolean = false) {
        dirtyTracksToPersist = list
        persistTracksJob?.cancel()
        persistTracksJob = coroutineScope.launch {
            if (!immediate) {
                kotlinx.coroutines.delay(1200L)
            }
            try {
                prefs.edit().putString("tracks", json.encodeToString(list)).apply()
                dirtyTracksToPersist = null
            } catch (e: Exception) {
                Log.e("MusicRepository", "Failed to persist tracks", e)
            }
        }
    }

    fun flushPendingPersistence() {
        val pending = dirtyTracksToPersist ?: return
        dirtyTracksToPersist = null
        persistTracksJob?.cancel()
        coroutineScope.launch {
            try {
                prefs.edit().putString("tracks", json.encodeToString(pending)).apply()
            } catch (e: Exception) {
                Log.e("MusicRepository", "Failed flushing tracks", e)
            }
        }
    }

    private fun persistPlaylists(list: List<Playlist>) {
        coroutineScope.launch {
            try {
                prefs.edit().putString("playlists", json.encodeToString(list)).apply()
            } catch (e: Exception) {
                Log.e("MusicRepository", "Failed to persist playlists", e)
            }
        }
    }

    companion object {
        internal val DEFAULT_APP_THEME: AppTheme = AppTheme.DANDELION_SKY

        private val REGEX_AUDIO_EXT = Regex("\\.(mp3|m4a|flac|wav|aac|ogg|opus)$", RegexOption.IGNORE_CASE)
        private val REGEX_TRACK_PREFIX = Regex("^\\d{1,3}[\\s._-]+")
        private val REGEX_BRACKET_TAGS = Regex("\\[(Official.*|Audio|Video|Lyrics|HD|HQ)\\]", RegexOption.IGNORE_CASE)
        private val REGEX_PAREN_TAGS = Regex("\\((Official.*|Audio|Video|Lyrics|HD|HQ|Remastered.*?)\\)", RegexOption.IGNORE_CASE)
        private val REGEX_NON_ALNUM = Regex("[^a-zA-Z0-9\\s]")
        private val REGEX_WHITESPACE = Regex("\\s+")

        @Volatile
        private var instance: MusicRepository? = null

        fun getInstance(context: Context): MusicRepository {
            return instance ?: synchronized(this) {
                instance ?: MusicRepository(context.applicationContext).also { instance = it }
            }
        }
    }
}
