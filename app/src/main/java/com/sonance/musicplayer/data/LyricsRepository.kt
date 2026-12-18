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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject
import java.io.File
import java.io.FileInputStream
import java.io.InputStream
import java.nio.charset.Charset
import java.nio.charset.StandardCharsets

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
 * Gets lyrics using offline sources first and then the 3 online providers:
 * Cache -> Track Saved -> Sidecar .lrc/.txt -> ID3v2 USLT/SYLT -> LRCLIB -> Lyrics.ovh -> Karalyr/Lyrist.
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
    }

    private val appCtx = ctx.applicationContext
    private val lrclibProvider by lazy { LrclibProvider() }
    private val lyricsOvhProvider by lazy { LyricsOvhProvider() }
    private val karalyrProvider by lazy { KaralyrProvider() }

    fun isNetworkAvailable(): Boolean {
        return try {
            val cm = ctx.applicationContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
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

    private fun cacheFileFor(track: Track): File {
        val safeId = track.id.replace(Regex("[^a-zA-Z0-9_]"), "_")
        return File(ctx.filesDir, "lyrics_${safeId}.json")
    }

    suspend fun saveCustomLyrics(
        track: Track,
        rawText: String,
        source: String = "Custom"
    ): LyricsState = withContext(Dispatchers.IO) {
        val trimmed = rawText.trim()
        if (trimmed.isBlank()) {
            return@withContext LyricsState.NotFound(isOffline = !isNetworkAvailable())
        }
        val parsedLrc = LyricsQueryCleaner.parseLrc(trimmed)
        val result = if (parsedLrc.isNotEmpty()) {
            LyricsProviderResult(lines = parsedLrc, isSynced = true, source = source)
        } else {
            val plain = LyricsQueryCleaner.parsePlainLines(trimmed)
            if (plain.isEmpty()) {
                return@withContext LyricsState.NotFound(isOffline = !isNetworkAvailable())
            }
            LyricsProviderResult(lines = plain, isSynced = false, source = source)
        }
        saveCache(cacheFileFor(track), result)
        LyricsState.Found(lines = result.lines, synced = result.isSynced, source = result.source)
    }

    suspend fun load(track: Track, forceNetworkRefresh: Boolean = false): LyricsState = withContext(Dispatchers.IO) {
        try {
            val cache = cacheFileFor(track)

            // 1. Check local phone cache
            if (!forceNetworkRefresh && cache.exists()) {
                try {
                    val cachedContent = cache.readText().trim()
                    if (cachedContent.isNotBlank()) {
                        val json = JSONObject(cachedContent)
                        val state = parse(json)
                        if (state is LyricsState.Found) return@withContext state
                    }
                } catch (ce: Exception) {
                    Log.w(TAG, "Cache parse error: ${ce.message}")
                }
            }

            // 2. If track model already has saved lyrics (either synced LRC or plain text)
            if (!forceNetworkRefresh && track.lyrics.isNotBlank()) {
                val syncedLines = LyricsQueryCleaner.parseLrc(track.lyrics)
                if (syncedLines.isNotEmpty()) {
                    return@withContext LyricsState.Found(syncedLines, true, "Saved LRC")
                }
                val plainLines = LyricsQueryCleaner.parsePlainLines(track.lyrics)
                if (plainLines.isNotEmpty()) {
                    return@withContext LyricsState.Found(plainLines, false, "Saved")
                }
            }

            // 3. Try scanning local .lrc or .txt file in the same directory on device storage
            val localLrc = findLocalLrcFile(track)
            if (!localLrc.isNullOrBlank()) {
                val synced = LyricsQueryCleaner.parseLrc(localLrc)
                if (synced.isNotEmpty()) {
                    return@withContext LyricsState.Found(synced, true, "Local File")
                }
                val plain = LyricsQueryCleaner.parsePlainLines(localLrc)
                if (plain.isNotEmpty()) {
                    return@withContext LyricsState.Found(plain, false, "Local File")
                }
            }

            // 4. Try extracting embedded ID3v2 USLT/SYLT lyrics from audio file
            val embedded = extractEmbeddedLyrics(track)
            if (!embedded.isNullOrBlank()) {
                val synced = LyricsQueryCleaner.parseLrc(embedded)
                if (synced.isNotEmpty()) {
                    return@withContext LyricsState.Found(synced, true, "ID3 Tag")
                }
                val plain = LyricsQueryCleaner.parsePlainLines(embedded)
                if (plain.isNotEmpty()) {
                    return@withContext LyricsState.Found(plain, false, "ID3 Tag")
                }
            }

            // 5. If device is offline, immediately surface offline NotFound state
            val online = isNetworkAvailable()
            if (!online) {
                return@withContext LyricsState.NotFound(isOffline = true)
            }

            // 6. Online 3-website lookup chain (LRCLIB first for synced, then Lyrics.ovh & Karalyr/Lyrist concurrently)
            val durationSec = if (track.duration > 0) track.duration else (track.durationMs / 1000L)
            val lrclibResult = withTimeoutOrNull(10_000L) {
                lrclibProvider.fetchLyrics(track.title, track.artist, durationSec)
            }
            if (lrclibResult != null && lrclibResult.lines.isNotEmpty()) {
                saveCache(cache, lrclibResult)
                return@withContext LyricsState.Found(lrclibResult.lines, lrclibResult.isSynced, lrclibResult.source)
            }

            val fallbackResult = withTimeoutOrNull(10_000L) {
                coroutineScope {
                    val ovhDeferred = async { lyricsOvhProvider.fetchLyrics(track.title, track.artist) }
                    val karalyrDeferred = async { karalyrProvider.fetchLyrics(track.title, track.artist) }
                    ovhDeferred.await()?.takeIf { it.lines.isNotEmpty() }
                        ?: karalyrDeferred.await()?.takeIf { it.lines.isNotEmpty() }
                }
            }
            if (fallbackResult != null) {
                saveCache(cache, fallbackResult)
                return@withContext LyricsState.Found(fallbackResult.lines, fallbackResult.isSynced, fallbackResult.source)
            }

            LyricsState.NotFound(isOffline = !isNetworkAvailable())
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            Log.e(TAG, "Failed loading lyrics for ${track.title}", t)
            LyricsState.NotFound(isOffline = !isNetworkAvailable())
        }
    }

    private fun saveCache(cacheFile: File, result: LyricsProviderResult) {
        try {
            val json = JSONObject().apply {
                put("source", result.source)
                put("isSynced", result.isSynced)
                if (result.isSynced) {
                    val lrcStr = result.lines.joinToString("\n") { line ->
                        val min = (line.timeMs / 1000) / 60
                        val sec = (line.timeMs / 1000) % 60
                        val frac = (line.timeMs % 1000) / 10
                        String.format(java.util.Locale.ROOT, "[%02d:%02d.%02d]%s", min, sec, frac, line.text)
                    }
                    put("syncedLyrics", lrcStr)
                } else {
                    val plainStr = result.lines.joinToString("\n") { it.text }
                    put("plainLyrics", plainStr)
                }
            }
            cacheFile.writeText(json.toString())
        } catch (e: Exception) {
            Log.w(TAG, "Failed caching lyrics: ${e.message}")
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
