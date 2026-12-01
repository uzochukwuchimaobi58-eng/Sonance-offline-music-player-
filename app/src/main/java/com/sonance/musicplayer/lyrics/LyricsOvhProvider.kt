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

class LyricsOvhProvider {

    companion object {
        private const val TAG = "LyricsOvhProvider"
        private const val BASE_URL = "https://api.lyrics.ovh/"
    }

    private val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(6, TimeUnit.SECONDS)
            .readTimeout(6, TimeUnit.SECONDS)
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

        // 1. Direct lookup with primaryArtist + coreTitle
        if (coreTitle.isNotBlank() && primaryArtist.isNotBlank()) {
            fetchDirect(primaryArtist, coreTitle)?.let { return@withContext it }
            if (!q.cleanTitle.equals(coreTitle, ignoreCase = true) || !q.cleanArtist.equals(primaryArtist, ignoreCase = true)) {
                fetchDirect(q.cleanArtist, q.cleanTitle)?.let { return@withContext it }
            }
        }

        // 2. Use lyrics.ovh suggest endpoint to resolve exact canonical artist & song title
        val suggestQuery = listOf(primaryArtist, coreTitle).filter { it.isNotBlank() }.joinToString(" ")
        if (suggestQuery.isNotBlank()) {
            val resolved = suggestArtistAndTitle(suggestQuery)
            if (resolved != null) {
                fetchDirect(resolved.first, resolved.second)?.let { return@withContext it }
            }
        }

        null
    }

    private fun fetchDirect(artist: String, title: String): LyricsProviderResult? {
        if (artist.isBlank() || title.isBlank()) return null
        return try {
            val url = "${BASE_URL}v1/${encPath(artist)}/${encPath(title)}"
            val request = Request.Builder().url(url).build()
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return null
                val body = response.body?.string() ?: return null
                val json = JSONObject(body)
                val lyricsText = json.optString("lyrics").takeIf { it != "null" }.orEmpty().trim()
                if (lyricsText.isNotBlank()) {
                    val lines = LyricsQueryCleaner.parsePlainLines(lyricsText)
                    if (lines.isNotEmpty()) {
                        return LyricsProviderResult(
                            lines = lines,
                            isSynced = false,
                            source = "Lyrics.ovh"
                        )
                    }
                }
                null
            }
        } catch (e: Exception) {
            Log.d(TAG, "Lyrics.ovh request failed for '$title' by '$artist': ${e.message}")
            null
        }
    }

    private fun suggestArtistAndTitle(query: String): Pair<String, String>? {
        return try {
            val url = "${BASE_URL}suggest/${encPath(query)}"
            val request = Request.Builder().url(url).build()
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return null
                val body = response.body?.string() ?: return null
                val root = JSONObject(body)
                val data: JSONArray = root.optJSONArray("data") ?: return null
                if (data.length() == 0) return null
                val first = data.optJSONObject(0) ?: return null
                val songTitle = first.optString("title").trim()
                val artistName = first.optJSONObject("artist")?.optString("name")?.trim().orEmpty()
                if (songTitle.isNotBlank() && artistName.isNotBlank()) {
                    Pair(artistName, songTitle)
                } else {
                    null
                }
            }
        } catch (e: Exception) {
            Log.d(TAG, "Lyrics.ovh suggest failed for '$query': ${e.message}")
            null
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
