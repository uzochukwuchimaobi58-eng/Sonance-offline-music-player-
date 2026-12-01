package com.sonance.musicplayer.lyrics

import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

class KaralyrProvider {

    companion object {
        private const val TAG = "KaralyrProvider"
        private const val BASE_URL = "https://karalyr.com/"
        private const val LYRIST_BASE_URL = "https://lyrist.vercel.app/api/"
    }

    private val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(5, TimeUnit.SECONDS)
            .readTimeout(5, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
            .addInterceptor { chain ->
                val request = chain.request().newBuilder()
                    .header("User-Agent", "MusicPlayer/2.2.5 (Android)")
                    .header("Accept", "application/json")
                    .build()
                chain.proceed(request)
            }
            .build()
    }

    suspend fun fetchLyrics(
        title: String,
        artist: String
    ): LyricsProviderResult? = withContext(Dispatchers.IO) {
        val q = LyricsQueryCleaner.cleanQuery(title, artist)
        val coreTitle = q.coreTitle
        val primaryArtist = q.usablePrimaryArtist
        if (coreTitle.isBlank()) return@withContext null

        // 1. Try Lyrist public JSON lyrics API (fast, clean REST fallback)
        if (primaryArtist.isNotBlank()) {
            fetchLyrist("${LYRIST_BASE_URL}${encPath(coreTitle)}/${encPath(primaryArtist)}")?.let { return@withContext it }
        }
        fetchLyrist("${LYRIST_BASE_URL}${encPath(coreTitle)}")?.let { return@withContext it }

        // 2. Try Karalyr direct get endpoint
        if (primaryArtist.isNotBlank()) {
            val getUrl = "${BASE_URL}api/get?track_name=${enc(coreTitle)}&artist_name=${enc(primaryArtist)}"
            fetchAndParse(getUrl)?.let { return@withContext it }
        }

        // 3. Try Karalyr search endpoint
        val query = if (primaryArtist.isNotBlank()) "$primaryArtist $coreTitle" else coreTitle
        val searchUrl = "${BASE_URL}api/search?q=${enc(query)}"
        fetchAndParseSearch(searchUrl)?.let { return@withContext it }

        null
    }

    private fun fetchLyrist(url: String): LyricsProviderResult? {
        return try {
            val request = Request.Builder().url(url).build()
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return null
                val body = response.body?.string() ?: return null
                val obj = JSONObject(body)
                val lyrics = obj.optString("lyrics").takeIf { it != "null" }.orEmpty().trim()
                if (lyrics.isNotBlank()) {
                    val lines = LyricsQueryCleaner.parsePlainLines(lyrics)
                    if (lines.isNotEmpty()) {
                        return LyricsProviderResult(lines = lines, isSynced = false, source = "Lyrist")
                    }
                }
                null
            }
        } catch (e: Exception) {
            Log.d(TAG, "Lyrist request failed: ${e.message}")
            null
        }
    }

    private fun fetchAndParse(url: String): LyricsProviderResult? {
        return try {
            val request = Request.Builder().url(url).build()
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return null
                val body = response.body?.string() ?: return null
                parseKaralyrResponse(body)
            }
        } catch (e: Exception) {
            Log.d(TAG, "Karalyr get failed: ${e.message}")
            null
        }
    }

    private fun fetchAndParseSearch(url: String): LyricsProviderResult? {
        return try {
            val request = Request.Builder().url(url).build()
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return null
                val body = response.body?.string() ?: return null
                parseKaralyrSearchResponse(body)
            }
        } catch (e: Exception) {
            Log.d(TAG, "Karalyr search failed: ${e.message}")
            null
        }
    }

    private fun parseKaralyrResponse(jsonStr: String): LyricsProviderResult? {
        return try {
            val obj = JSONObject(jsonStr)
            val timedLyrics = obj.optString("syncedLyrics").ifBlank {
                obj.optString("timedLyrics").ifBlank { obj.optString("lrc") }
            }.takeIf { it != "null" }.orEmpty()
            if (timedLyrics.isNotBlank()) {
                val lines = LyricsQueryCleaner.parseLrc(timedLyrics)
                if (lines.isNotEmpty()) {
                    return LyricsProviderResult(lines, isSynced = true, source = "Karalyr")
                }
            }

            val plainLyrics = obj.optString("plainLyrics").ifBlank {
                obj.optString("lyrics")
            }.takeIf { it != "null" }.orEmpty()
            if (plainLyrics.isNotBlank()) {
                val lines = LyricsQueryCleaner.parsePlainLines(plainLyrics)
                if (lines.isNotEmpty()) {
                    return LyricsProviderResult(lines, isSynced = false, source = "Karalyr")
                }
            }
            null
        } catch (_: Exception) {
            null
        }
    }

    private fun parseKaralyrSearchResponse(jsonStr: String): LyricsProviderResult? {
        return try {
            val arr = JSONArray(jsonStr)
            var plainFallback: LyricsProviderResult? = null

            for (i in 0 until arr.length()) {
                val item = arr.getJSONObject(i)
                val timed = item.optString("syncedLyrics").ifBlank {
                    item.optString("timedLyrics").ifBlank { item.optString("lrc") }
                }.takeIf { it != "null" }.orEmpty()
                if (timed.isNotBlank()) {
                    val lines = LyricsQueryCleaner.parseLrc(timed)
                    if (lines.isNotEmpty()) {
                        return LyricsProviderResult(lines, isSynced = true, source = "Karalyr")
                    }
                }
                if (plainFallback == null) {
                    val plain = item.optString("plainLyrics").ifBlank {
                        item.optString("lyrics")
                    }.takeIf { it != "null" }.orEmpty()
                    if (plain.isNotBlank()) {
                        val lines = LyricsQueryCleaner.parsePlainLines(plain)
                        if (lines.isNotEmpty()) {
                            plainFallback = LyricsProviderResult(lines, isSynced = false, source = "Karalyr")
                        }
                    }
                }
            }
            plainFallback
        } catch (_: Exception) {
            null
        }
    }

    private fun enc(s: String): String {
        return try {
            URLEncoder.encode(s, "UTF-8")
        } catch (_: Exception) {
            s.replace(" ", "%20")
        }
    }

    private fun encPath(s: String): String {
        return try {
            URLEncoder.encode(s, "UTF-8").replace("+", "%20")
        } catch (_: Exception) {
            s.replace(" ", "%20").replace("/", "%2F")
        }
    }
}
