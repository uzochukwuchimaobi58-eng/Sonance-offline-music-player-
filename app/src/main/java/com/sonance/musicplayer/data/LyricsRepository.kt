package com.sonance.musicplayer.data

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.util.Log
import com.sonance.musicplayer.lyrics.KaralyrProvider
import com.sonance.musicplayer.lyrics.LrclibProvider
import com.sonance.musicplayer.lyrics.LyricsOvhProvider
import com.sonance.musicplayer.lyrics.LyricsProviderResult
import com.sonance.musicplayer.lyrics.LyricsQueryCleaner
import com.sonance.musicplayer.model.Track
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject
import java.io.File
import java.io.FileInputStream
import java.io.InputStream
import java.nio.charset.Charset
import java.nio.charset.StandardCharsets
import java.util.concurrent.ConcurrentHashMap

typealias Song = Track

data class LyricLine(val timeMs: Long, val text: String)

sealed interface LyricsState {
    object None : LyricsState
    object Loading : LyricsState
    data class NotFound(val isOffline: Boolean = false) : LyricsState
    data class Found(
        val lines: List<LyricLine>,
        val synced: Boolean,
        val source: String = "Online"
    ) : LyricsState
}

/**
 * Gets lyrics using offline internal-storage sources first and then the 3 online websites:
 * Internal Storage (filesDir/lyrics) -> Track Saved -> Sidecar .lrc/.txt -> ID3v2 USLT/SYLT -> LRCLIB -> Lyrics.ovh -> Karalyr/Lyrist.
 * All found lyrics are persisted to internal storage so Lock Screen and Music Screen Saver display them automatically.
 */
class LyricsRepository(private val ctx: Context) {

    companion object {
        private const val TAG = "LyricsRepository"

        @Volatile
        private var instance: LyricsRepository? = null

        fun getInstance(ctx: Context): LyricsRepository {
            return instance ?: synchronized(this) {
                instance ?: LyricsRepository(ctx.applicationContext).also { instance = it }
            }
        }

        fun serializeLyrics(state: LyricsState.Found): String {
            return state.lines.joinToString("\n") { line ->
                if (state.synced && line.timeMs >= 0L) {
                    val min = (line.timeMs / 1000L) / 60L
                    val sec = (line.timeMs / 1000L) % 60L
                    val frac = (line.timeMs % 1000L) / 10L
                    String.format(java.util.Locale.ROOT, "[%02d:%02d.%02d]%s", min, sec, frac, line.text)
                } else {
                    line.text
                }
            }
        }
    }

    private val appCtx = ctx.applicationContext
    private val lrclibProvider by lazy { LrclibProvider() }
    private val lyricsOvhProvider by lazy { LyricsOvhProvider() }
    private val karalyrProvider by lazy { KaralyrProvider() }

    private val lyricsDir: File by lazy {
        File(appCtx.filesDir, "lyrics").apply {
            try { mkdirs() } catch (_: Throwable) {}
        }
    }

    private val repoScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val inMemoryCache = ConcurrentHashMap<String, LyricsState>()
    private val inFlightLoads = ConcurrentHashMap<String, Deferred<LyricsState>>()
    private val _lyricsUpdates = MutableStateFlow<Pair<String, LyricsState>?>(null)

    fun observeLyricsForTrack(trackId: String): Flow<LyricsState?> {
        return _lyricsUpdates
            .map { pair -> if (pair != null && pair.first == trackId) pair.second else inMemoryCache[trackId] }
            .onStart { emit(inMemoryCache[trackId]) }
            .distinctUntilChanged()
    }

    fun peekCachedLyrics(trackId: String): LyricsState? = inMemoryCache[trackId]

    private fun publishState(trackId: String, state: LyricsState) {
        inMemoryCache[trackId] = state
        _lyricsUpdates.value = trackId to state
    }

    fun isNetworkAvailable(): Boolean {
        return try {
            val cm = appCtx.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
                ?: return false
            val net = cm.activeNetwork ?: return false
            val caps = cm.getNetworkCapabilities(net) ?: return false
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
                (caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
                    caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) ||
                    caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) ||
                    caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN))
        } catch (_: Throwable) {
            false
        }
    }

    private fun safeTrackKey(track: Track): String =
        track.id.replace(Regex("[^a-zA-Z0-9_]"), "_").ifBlank { track.title.hashCode().toString() }

    private fun normalizedSongKey(track: Track): String {
        val cleaned = LyricsQueryCleaner.cleanQuery(track.title, track.artist)
        val raw = "${cleaned.coreTitle.lowercase()}|${cleaned.usablePrimaryArtist.lowercase()}"
        return "norm_" + raw.hashCode().toUInt().toString(16)
    }

    private fun cacheFileFor(track: Track): File =
        File(lyricsDir, "lyrics_${safeTrackKey(track)}.json")

    private fun legacyCacheFileFor(track: Track): File =
        File(appCtx.filesDir, "lyrics_${safeTrackKey(track)}.json")

    private fun normalizedCacheFileFor(track: Track): File =
        File(lyricsDir, "${normalizedSongKey(track)}.json")

    private fun rawReadableLyricsFileFor(track: Track, isSynced: Boolean): File =
        File(lyricsDir, "lyrics_${safeTrackKey(track)}${if (isSynced) ".lrc" else ".txt"}")

    suspend fun saveCustomLyrics(
        track: Track,
        rawText: String,
        source: String = "Custom"
    ): LyricsState = withContext(Dispatchers.IO) {
        val trimmed = rawText.trim()
        if (trimmed.isBlank()) {
            return@withContext LyricsState.NotFound(isOffline = !isNetworkAvailable()).also {
                publishState(track.id, it)
            }
        }
        val parsedLrc = LyricsQueryCleaner.parseLrc(trimmed)
        val result = if (parsedLrc.isNotEmpty()) {
            LyricsProviderResult(lines = parsedLrc, isSynced = true, source = source)
        } else {
            val plain = LyricsQueryCleaner.parsePlainLines(trimmed)
            if (plain.isEmpty()) {
                return@withContext LyricsState.NotFound(isOffline = !isNetworkAvailable()).also {
                    publishState(track.id, it)
                }
            }
            LyricsProviderResult(lines = plain, isSynced = false, source = source)
        }
        saveToInternalStorage(track, result)
        LyricsState.Found(lines = result.lines, synced = result.isSynced, source = result.source).also {
            publishState(track.id, it)
        }
    }

    /**
     * Reads saved lyrics strictly from internal storage (cache JSON, .lrc/.txt, saved track metadata,
     * local sidecar file, or embedded ID3 tags) without hitting the network. Used by Lock Screen and Screen Saver.
     */
    suspend fun loadSavedFromInternalStorage(track: Track): LyricsState.Found? = withContext(Dispatchers.IO) {
        try {
            val cachedInMem = inMemoryCache[track.id]
            if (cachedInMem is LyricsState.Found && cachedInMem.lines.isNotEmpty()) {
                return@withContext cachedInMem
            }

            // Check internal storage JSON files (primary ID, normalized song key, legacy path)
            val candidateFiles = listOf(
                cacheFileFor(track),
                normalizedCacheFileFor(track),
                legacyCacheFileFor(track)
            )
            for (file in candidateFiles) {
                if (file.exists()) {
                    try {
                        val content = file.readText().trim()
                        if (content.isNotBlank()) {
                            val parsed = parse(JSONObject(content))
                            if (parsed is LyricsState.Found && parsed.lines.isNotEmpty()) {
                                publishState(track.id, parsed)
                                return@withContext parsed
                            }
                        }
                    } catch (e: Exception) {
                        Log.w(TAG, "Internal storage lyrics read error: ${e.message}")
                    }
                }
            }

            // Check internal .lrc / .txt raw saved files
            for (syncedFlag in listOf(true, false)) {
                val rawFile = rawReadableLyricsFileFor(track, syncedFlag)
                if (rawFile.exists()) {
                    val rawText = rawFile.readText().trim()
                    if (rawText.isNotBlank()) {
                        val lrcLines = LyricsQueryCleaner.parseLrc(rawText)
                        if (lrcLines.isNotEmpty()) {
                            return@withContext LyricsState.Found(lrcLines, true, "Saved LRC").also {
                                publishState(track.id, it)
                            }
                        }
                        val plainLines = LyricsQueryCleaner.parsePlainLines(rawText)
                        if (plainLines.isNotEmpty()) {
                            return@withContext LyricsState.Found(plainLines, false, "Saved").also {
                                publishState(track.id, it)
                            }
                        }
                    }
                }
            }

            // Check track model saved lyrics
            if (track.lyrics.isNotBlank()) {
                val syncedLines = LyricsQueryCleaner.parseLrc(track.lyrics)
                if (syncedLines.isNotEmpty()) {
                    return@withContext LyricsState.Found(syncedLines, true, "Saved LRC").also {
                        publishState(track.id, it)
                    }
                }
                val plainLines = LyricsQueryCleaner.parsePlainLines(track.lyrics)
                if (plainLines.isNotEmpty()) {
                    return@withContext LyricsState.Found(plainLines, false, "Saved").also {
                        publishState(track.id, it)
                    }
                }
            }

            // Check sidecar .lrc/.txt next to audio file
            val localLrc = findLocalLrcFile(track)
            if (!localLrc.isNullOrBlank()) {
                val synced = LyricsQueryCleaner.parseLrc(localLrc)
                if (synced.isNotEmpty()) {
                    return@withContext LyricsState.Found(synced, true, "Local File").also {
                        publishState(track.id, it)
                    }
                }
                val plain = LyricsQueryCleaner.parsePlainLines(localLrc)
                if (plain.isNotEmpty()) {
                    return@withContext LyricsState.Found(plain, false, "Local File").also {
                        publishState(track.id, it)
                    }
                }
            }

            // Check ID3v2 embedded lyrics
            val embedded = extractEmbeddedLyrics(track)
            if (!embedded.isNullOrBlank()) {
                val synced = LyricsQueryCleaner.parseLrc(embedded)
                if (synced.isNotEmpty()) {
                    return@withContext LyricsState.Found(synced, true, "ID3 Tag").also {
                        publishState(track.id, it)
                    }
                }
                val plain = LyricsQueryCleaner.parsePlainLines(embedded)
                if (plain.isNotEmpty()) {
                    return@withContext LyricsState.Found(plain, false, "ID3 Tag").also {
                        publishState(track.id, it)
                    }
                }
            }

            null
        } catch (_: Throwable) {
            null
        }
    }

    suspend fun load(track: Track, forceNetworkRefresh: Boolean = false): LyricsState {
        if (!forceNetworkRefresh) {
            val saved = loadSavedFromInternalStorage(track)
            if (saved != null) return saved

            inFlightLoads[track.id]?.let { existingJob ->
                return try {
                    existingJob.await()
                } catch (_: CancellationException) {
                    LyricsState.NotFound(isOffline = !isNetworkAvailable())
                }
            }
        }

        val deferred = CompletableDeferred<LyricsState>()
        if (!forceNetworkRefresh) {
            val raced = inFlightLoads.putIfAbsent(track.id, deferred)
            if (raced != null) {
                return try {
                    raced.await()
                } catch (_: CancellationException) {
                    LyricsState.NotFound(isOffline = !isNetworkAvailable())
                }
            }
        }

        // Launch the actual network lookup on repoScope so cancelling a background prefetch job
        // on track skip never cancels an open Lyrics UI request.
        repoScope.launch {
            try {
                if (!forceNetworkRefresh) {
                    val doubleCheckSaved = loadSavedFromInternalStorage(track)
                    if (doubleCheckSaved != null) {
                        deferred.complete(doubleCheckSaved)
                        return@launch
                    }
                }

                val online = isNetworkAvailable()
                if (!online) {
                    val offlineState = LyricsState.NotFound(isOffline = true)
                    publishState(track.id, offlineState)
                    deferred.complete(offlineState)
                    return@launch
                }

                val durationSec = if (track.duration > 0) track.duration else (track.durationMs / 1000L)
                val bestResult = fetchFromAllThreeWebsitesParallel(track.title, track.artist, durationSec)

                if (bestResult != null && bestResult.lines.isNotEmpty()) {
                    saveToInternalStorage(track, bestResult)
                    val found = LyricsState.Found(bestResult.lines, bestResult.isSynced, bestResult.source)
                    publishState(track.id, found)
                    deferred.complete(found)
                } else {
                    val notFound = LyricsState.NotFound(isOffline = !isNetworkAvailable())
                    publishState(track.id, notFound)
                    deferred.complete(notFound)
                }
            } catch (t: Throwable) {
                Log.e(TAG, "Failed loading lyrics for ${track.title}", t)
                val fallbackNotFound = LyricsState.NotFound(isOffline = !isNetworkAvailable())
                publishState(track.id, fallbackNotFound)
                deferred.complete(fallbackNotFound)
            } finally {
                inFlightLoads.remove(track.id, deferred)
            }
        }

        return deferred.await()
    }

    /**
     * Queries all 3 websites (LRCLIB, Lyrics.ovh, Karalyr/Lyrist) concurrently.
     * Immediately returns the first synced result. If a plain result arrives first, waits briefly
     * (up to 2.5s) for a synced result to finish before returning the plain lyrics.
     */
    private suspend fun fetchFromAllThreeWebsitesParallel(
        title: String,
        artist: String,
        durationSec: Long?
    ): LyricsProviderResult? = withTimeoutOrNull(18_000L) {
        coroutineScope {
            val channel = Channel<LyricsProviderResult?>(capacity = 3)
            val jobs = listOf(
                launch {
                    val res = try {
                        lrclibProvider.fetchLyrics(title, artist, durationSec)
                    } catch (_: Throwable) {
                        null
                    }
                    channel.trySend(res)
                },
                launch {
                    val res = try {
                        lyricsOvhProvider.fetchLyrics(title, artist)
                    } catch (_: Throwable) {
                        null
                    }
                    channel.trySend(res)
                },
                launch {
                    val res = try {
                        karalyrProvider.fetchLyrics(title, artist, durationSec)
                    } catch (_: Throwable) {
                        null
                    }
                    channel.trySend(res)
                }
            )

            var received = 0
            var bestPlain: LyricsProviderResult? = null
            var chosen: LyricsProviderResult? = null

            while (received < jobs.size) {
                val next = if (bestPlain != null) {
                    withTimeoutOrNull(2_500L) { channel.receive() }
                } else {
                    channel.receive()
                }

                if (next == null && bestPlain != null) {
                    // Grace window expired with no synced hit arriving — use best plain lyrics now
                    chosen = bestPlain
                    break
                }

                received++
                if (next != null && next.lines.isNotEmpty()) {
                    if (next.isSynced) {
                        chosen = next
                        break
                    } else if (bestPlain == null) {
                        bestPlain = next
                    }
                }
            }

            jobs.forEach { it.cancel() }
            chosen ?: bestPlain
        }
    }

    private fun saveToInternalStorage(track: Track, result: LyricsProviderResult) {
        try {
            val lrcOrPlain = if (result.isSynced) {
                result.lines.joinToString("\n") { line ->
                    val min = (line.timeMs / 1000) / 60
                    val sec = (line.timeMs / 1000) % 60
                    val frac = (line.timeMs % 1000) / 10
                    String.format(java.util.Locale.ROOT, "[%02d:%02d.%02d]%s", min, sec, frac, line.text)
                }
            } else {
                result.lines.joinToString("\n") { it.text }
            }

            val json = JSONObject().apply {
                put("title", track.title)
                put("artist", track.artist)
                put("source", result.source)
                put("isSynced", result.isSynced)
                if (result.isSynced) {
                    put("syncedLyrics", lrcOrPlain)
                } else {
                    put("plainLyrics", lrcOrPlain)
                }
            }
            val payload = json.toString()
            cacheFileFor(track).writeText(payload)
            normalizedCacheFileFor(track).writeText(payload)
            rawReadableLyricsFileFor(track, result.isSynced).writeText(lrcOrPlain)
        } catch (e: Exception) {
            Log.w(TAG, "Failed saving lyrics to internal storage: ${e.message}")
        }
    }

    fun parse(o: JSONObject): LyricsState {
        val source = o.optString("source").ifBlank { "Online" }
        val synced = o.optString("syncedLyrics")
        if (synced.isNotBlank()) {
            val lines = LyricsQueryCleaner.parseLrc(synced)
            if (lines.isNotEmpty()) return LyricsState.Found(lines, true, source)
        }
        val plain = o.optString("plainLyrics")
        if (plain.isNotBlank()) {
            val lines = LyricsQueryCleaner.parsePlainLines(plain)
            if (lines.isNotEmpty()) return LyricsState.Found(lines, false, source)
        }
        return LyricsState.NotFound(isOffline = !isNetworkAvailable())
    }

    fun parseLrc(text: String): List<LyricLine> = LyricsQueryCleaner.parseLrc(text)

    private fun findLocalLrcFile(track: Track): String? {
        return try {
            val path = if (track.url.startsWith("file://")) track.url.removePrefix("file://") else track.url
            if (path.isNotBlank() && !path.startsWith("content://") && !path.startsWith("http")) {
                val audioFile = File(path)
                val base = audioFile.parentFile ?: return null
                val nameWithoutExt = audioFile.nameWithoutExtension
                val lrcFile = File(base, "$nameWithoutExt.lrc")
                if (lrcFile.exists()) return lrcFile.readLines().joinToString("\n")
                val txtFile = File(base, "$nameWithoutExt.txt")
                if (txtFile.exists()) return txtFile.readLines().joinToString("\n")
            }
            null
        } catch (_: Exception) {
            null
        }
    }

    private fun extractEmbeddedLyrics(track: Track): String? {
        return try {
            val stream: InputStream? = when {
                track.url.startsWith("content://") -> ctx.contentResolver.openInputStream(Uri.parse(track.url))
                track.url.isNotBlank() && !track.url.startsWith("http") -> {
                    val f = File(track.url.removePrefix("file://"))
                    if (f.exists() && f.canRead()) FileInputStream(f) else null
                }
                else -> null
            }
            stream?.use { parseId3v2UnsyncedLyrics(it) }
        } catch (_: Exception) {
            null
        }
    }

    /**
     * Parses ID3v2.3 / ID3v2.4 USLT (Unsynchronised lyrics) frames directly from the audio header.
     */
    private fun parseId3v2UnsyncedLyrics(input: InputStream): String? {
        val header = ByteArray(10)
        if (input.read(header) != 10) return null
        if (header[0].toInt() != 'I'.code || header[1].toInt() != 'D'.code || header[2].toInt() != '3'.code) {
            return null
        }
        val majorVersion = header[3].toInt() and 0xFF
        val flags = header[5].toInt() and 0xFF
        val tagSize = ((header[6].toInt() and 0x7F) shl 21) or
            ((header[7].toInt() and 0x7F) shl 14) or
            ((header[8].toInt() and 0x7F) shl 7) or
            (header[9].toInt() and 0x7F)

        val bytesToRead = tagSize.coerceIn(0, 512 * 1024)
        if (bytesToRead <= 10) return null

        val tagBytes = ByteArray(bytesToRead)
        var offset = 0
        while (offset < bytesToRead) {
            val read = input.read(tagBytes, offset, bytesToRead - offset)
            if (read <= 0) break
            offset += read
        }

        var pos = 0
        // Skip ID3v2 extended header if flag bit 6 is set
        if ((flags and 0x40) != 0 && offset >= 4) {
            val extSize = if (majorVersion >= 4) {
                ((tagBytes[0].toInt() and 0x7F) shl 21) or
                    ((tagBytes[1].toInt() and 0x7F) shl 14) or
                    ((tagBytes[2].toInt() and 0x7F) shl 7) or
                    (tagBytes[3].toInt() and 0x7F)
            } else {
                ((tagBytes[0].toInt() and 0xFF) shl 24) or
                    ((tagBytes[1].toInt() and 0xFF) shl 16) or
                    ((tagBytes[2].toInt() and 0xFF) shl 8) or
                    (tagBytes[3].toInt() and 0xFF) + 4
            }
            pos = extSize.coerceAtLeast(0)
        }

        while (pos + 10 <= offset) {
            if (tagBytes[pos] == 0.toByte()) break
            val frameId = String(tagBytes, pos, 4, StandardCharsets.ISO_8859_1)
            val frameSize = if (majorVersion >= 4) {
                ((tagBytes[pos + 4].toInt() and 0x7F) shl 21) or
                    ((tagBytes[pos + 5].toInt() and 0x7F) shl 14) or
                    ((tagBytes[pos + 6].toInt() and 0x7F) shl 7) or
                    (tagBytes[pos + 7].toInt() and 0x7F)
            } else {
                ((tagBytes[pos + 4].toInt() and 0xFF) shl 24) or
                    ((tagBytes[pos + 5].toInt() and 0xFF) shl 16) or
                    ((tagBytes[pos + 6].toInt() and 0xFF) shl 8) or
                    (tagBytes[pos + 7].toInt() and 0xFF)
            }
            pos += 10
            if (frameSize <= 0 || pos + frameSize > offset) break

            if (frameId == "USLT" && frameSize > 4) {
                val encoding = tagBytes[pos].toInt() and 0xFF
                // Skip encoding (1 byte) + language (3 bytes) + content descriptor (null-terminated)
                var textStart = pos + 4
                val charset: Charset = when (encoding) {
                    1 -> StandardCharsets.UTF_16
                    2 -> StandardCharsets.UTF_16BE
                    3 -> StandardCharsets.UTF_8
                    else -> StandardCharsets.ISO_8859_1
                }
                if (encoding == 1 || encoding == 2) {
                    while (textStart + 1 < pos + frameSize) {
                        if (tagBytes[textStart] == 0.toByte() && tagBytes[textStart + 1] == 0.toByte()) {
                            textStart += 2
                            break
                        }
                        textStart += 2
                    }
                } else {
                    while (textStart < pos + frameSize) {
                        if (tagBytes[textStart] == 0.toByte()) {
                            textStart += 1
                            break
                        }
                        textStart += 1
                    }
                }
                val len = (pos + frameSize) - textStart
                if (len > 0) {
                    val decoded = String(tagBytes, textStart, len, charset)
                        .trim('\u0000', '\uFEFF', ' ', '\r', '\n')
                    if (decoded.isNotBlank()) return decoded
                }
            }
            pos += frameSize
        }
        return null
    }
}
