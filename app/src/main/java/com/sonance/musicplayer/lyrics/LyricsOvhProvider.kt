package com.sonance.musicplayer.lyrics

import android.util.Log
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder

class LyricsOvhProvider {

    companion object {
        private const val TAG = "LyricsOvhProvider"
        private const val BASE_URL = "https://api.lyrics.ovh/"
    }

    private val client: OkHttpClient
        get() = LyricsHttpClient.shared

    suspend fun fetchLyrics(
        title: String,
        artist: String
    ): LyricsProviderResult? = withContext(Dispatchers.IO) {
        try {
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
            // (works even when the track has no usable artist tag)
            val suggestQuery = listOf(primaryArtist, coreTitle).filter { it.isNotBlank() }.joinToString(" ")
            if (suggestQuery.isNotBlank()) {
                for (candidate in suggestCandidates(suggestQuery)) {
                    fetchDirect(candidate.first, candidate.second)?.let { return@withContext it }
                }
            }

            null
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            Log.w(TAG, "Safe catch in LyricsOvhProvider.fetchLyrics: ${t.message}")
            null
        }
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
        } catch (t: Throwable) {
            Log.d(TAG, "Lyrics.ovh request failed for '$title' by '$artist': ${t.message}")
            null
        }
    }

    private fun suggestCandidates(query: String): List<Pair<String, String>> {
        return try {
            val url = "${BASE_URL}suggest/${encPath(query)}"
            val request = Request.Builder().url(url).build()
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return emptyList()
                val body = response.body?.string() ?: return emptyList()
                val root = JSONObject(body)
                val data: JSONArray = root.optJSONArray("data") ?: return emptyList()
                val candidates = mutableListOf<Pair<String, String>>()
                val seen = HashSet<String>()
                val limit = minOf(data.length(), 4)
                for (i in 0 until limit) {
                    val item = data.optJSONObject(i) ?: continue
                    val songTitle = item.optString("title").trim()
                    val artistName = item.optJSONObject("artist")?.optString("name")?.trim().orEmpty()
                    if (songTitle.isNotBlank() && artistName.isNotBlank()) {
                        val key = "${artistName.lowercase()}|${songTitle.lowercase()}"
                        if (seen.add(key)) {
                            candidates.add(Pair(artistName, songTitle))
                        }
                    }
                    if (candidates.size >= 3) break
                }
                candidates
            }
        } catch (t: Throwable) {
            Log.d(TAG, "Lyrics.ovh suggest failed for '$query': ${t.message}")
            emptyList()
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
