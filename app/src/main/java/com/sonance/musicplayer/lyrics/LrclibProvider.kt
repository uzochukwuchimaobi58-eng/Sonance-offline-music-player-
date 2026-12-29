package com.sonance.musicplayer.lyrics

import android.util.Log
import com.sonance.musicplayer.BuildConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

internal object LyricsHttpClient {
    private const val CLIENT_ID = "MusicPlayer/${BuildConfig.VERSION_NAME} (https://play.google.com/store/apps/details?id=com.sonance.musicplayer)"
    val shared: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(10, TimeUnit.SECONDS)
            .writeTimeout(10, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .followRedirects(true)
            .followSslRedirects(true)
            .addInterceptor { chain ->
                val request = chain.request().newBuilder()
                    .header("User-Agent", CLIENT_ID)
                    .header("X-User-Agent", CLIENT_ID)
                    .header("Lrclib-Client", CLIENT_ID)
                    .header("Accept", "application/json")
                    .build()
                chain.proceed(request)
            }
            .build()
    }
}

class LrclibProvider {

    companion object {
        private const val TAG = "LrclibProvider"
        private const val BASE_URL = "https://lrclib.net/"
    }

    private val client: OkHttpClient
        get() = LyricsHttpClient.shared

    suspend fun fetchLyrics(
        title: String,
        artist: String,
        durationSec: Long? = null
    ): LyricsProviderResult? = withContext(Dispatchers.IO) {
        try {
            val q = LyricsQueryCleaner.cleanQuery(title, artist)
            val coreTitle = q.coreTitle
            val cleanTitle = q.cleanTitle
            val primaryArtist = q.usablePrimaryArtist
            val cleanArtist = q.cleanArtist.takeIf { q.hasUsableArtist }.orEmpty()

            // Tier 1: Direct /api/get with coreTitle + primaryArtist
            if (coreTitle.isNotBlank() && primaryArtist.isNotBlank()) {
                if (durationSec != null && durationSec > 0) {
                    fetchAndParseJson(
                        "${BASE_URL}api/get?track_name=${enc(coreTitle)}&artist_name=${enc(primaryArtist)}&duration=$durationSec"
                    )?.let { return@withContext it }
                }
                fetchAndParseJson(
                    "${BASE_URL}api/get?track_name=${enc(coreTitle)}&artist_name=${enc(primaryArtist)}"
                )?.let { return@withContext it }
            }

            // Tier 2: Structured /api/search with track_name + artist_name (more forgiving than /api/get)
            if (coreTitle.isNotBlank() && primaryArtist.isNotBlank()) {
                fetchAndParseSearch(
                    "${BASE_URL}api/search?track_name=${enc(coreTitle)}&artist_name=${enc(primaryArtist)}",
                    expectedTitle = coreTitle,
                    expectedArtist = primaryArtist
                )?.let { return@withContext it }
            }

            // Tier 3: Combined query searches
            val searchQueries = buildList {
                if (primaryArtist.isNotBlank() && coreTitle.isNotBlank()) add("$primaryArtist $coreTitle")
                if (cleanArtist.isNotBlank() && cleanTitle.isNotBlank() && "$cleanArtist $cleanTitle" != "$primaryArtist $coreTitle") {
                    add("$cleanArtist $cleanTitle")
                }
                if (coreTitle.isNotBlank()) add(coreTitle)
                if (cleanTitle.isNotBlank() && !cleanTitle.equals(coreTitle, ignoreCase = true)) add(cleanTitle)
            }.distinct()

            for (query in searchQueries) {
                fetchAndParseSearch(
                    "${BASE_URL}api/search?q=${enc(query)}",
                    expectedTitle = coreTitle,
                    expectedArtist = primaryArtist
                )?.let { return@withContext it }
            }

            null
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            Log.w(TAG, "Safe catch in LrclibProvider.fetchLyrics: ${t.message}")
            null
        }
    }

    private fun fetchAndParseJson(url: String): LyricsProviderResult? {
        return try {
            val request = Request.Builder().url(url).build()
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return null
                val body = response.body?.string() ?: return null
                parseLyricsJson(body)
            }
        } catch (t: Throwable) {
            Log.d(TAG, "Request to $url failed: ${t.message}")
            null
        }
    }

    private fun fetchAndParseSearch(
        url: String,
        expectedTitle: String,
        expectedArtist: String
    ): LyricsProviderResult? {
        return try {
            val request = Request.Builder().url(url).build()
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return null
                val body = response.body?.string() ?: return null
                parseSearchArray(body, expectedTitle, expectedArtist)
            }
        } catch (t: Throwable) {
            Log.d(TAG, "Search request to $url failed: ${t.message}")
            null
        }
    }

    private fun parseLyricsJson(jsonStr: String): LyricsProviderResult? {
        return try {
            val obj = JSONObject(jsonStr)
            extractResultFromItem(obj)
        } catch (e: Exception) {
            Log.e(TAG, "Error parsing lyrics JSON", e)
            null
        }
    }

    private fun parseSearchArray(
        jsonStr: String,
        expectedTitle: String,
        expectedArtist: String
    ): LyricsProviderResult? {
        return try {
            val arr = JSONArray(jsonStr)
            var bestSynced: LyricsProviderResult? = null
            var bestSyncedScore = -1
            var bestPlain: LyricsProviderResult? = null
            var bestPlainScore = -1

            val titleNeedle = expectedTitle.lowercase()
            val artistNeedle = expectedArtist.lowercase()

            for (i in 0 until arr.length()) {
                val item = arr.getJSONObject(i)
                val parsed = extractResultFromItem(item) ?: continue
                val itemTitle = item.optString("trackName").lowercase()
                val itemArtist = item.optString("artistName").lowercase()

                var score = 0
                if (titleNeedle.isNotBlank() && (itemTitle.contains(titleNeedle) || titleNeedle.contains(itemTitle))) {
                    score += 3
                }
                if (artistNeedle.isNotBlank() && (itemArtist.contains(artistNeedle) || artistNeedle.contains(itemArtist))) {
                    score += 3
                }
                if (itemTitle == titleNeedle) score += 2
                if (itemArtist == artistNeedle) score += 2

                if (parsed.isSynced && score > bestSyncedScore) {
                    bestSynced = parsed
                    bestSyncedScore = score
                } else if (!parsed.isSynced && score > bestPlainScore) {
                    bestPlain = parsed
                    bestPlainScore = score
                }
            }
            bestSynced ?: bestPlain
        } catch (e: Exception) {
            Log.e(TAG, "Error parsing search array", e)
            null
        }
    }

    private fun extractResultFromItem(obj: JSONObject): LyricsProviderResult? {
        val synced = obj.optString("syncedLyrics").takeIf { it != "null" }.orEmpty().trim()
        if (synced.isNotBlank()) {
            val lines = LyricsQueryCleaner.parseLrc(synced)
            if (lines.isNotEmpty()) {
                return LyricsProviderResult(lines = lines, isSynced = true, source = "LRCLIB")
            }
        }

        val plain = obj.optString("plainLyrics").takeIf { it != "null" }.orEmpty().trim()
        if (plain.isNotBlank()) {
            val lines = LyricsQueryCleaner.parsePlainLines(plain)
            if (lines.isNotEmpty()) {
                return LyricsProviderResult(lines = lines, isSynced = false, source = "LRCLIB")
            }
        }
        return null
    }

    private fun enc(s: String): String {
        return try {
            URLEncoder.encode(s, "UTF-8")
        } catch (_: Exception) {
            s.replace(" ", "%20")
        }
    }
}
