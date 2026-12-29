package com.sonance.musicplayer.lyrics

import com.sonance.musicplayer.data.LyricLine

data class CleanedLyricsQuery(
    val rawTitle: String,
    val rawArtist: String,
    val cleanTitle: String,
    val coreTitle: String,
    val cleanArtist: String,
    val primaryArtist: String
) {
    val hasUsableArtist: Boolean
        get() = cleanArtist.isNotBlank() && !LyricsQueryCleaner.isUnknownArtist(cleanArtist)

    val usablePrimaryArtist: String
        get() = primaryArtist.ifBlank { cleanArtist }.takeIf { !LyricsQueryCleaner.isUnknownArtist(it) }.orEmpty()
}

object LyricsQueryCleaner {

    private val FILE_EXT_REGEX = Regex("""\.(mp3|m4a|flac|wav|aac|ogg|opus|wma|3gp|mp4)$""", RegexOption.IGNORE_CASE)
    private val LEADING_TRACK_NUM_REGEX = Regex("""^\s*\d{1,3}[\s._-]+""")
    private val SITE_SEPARATOR_TAIL_REGEX = Regex("""\s*(?:\|\||\|{1}|//|—)\s*.*$""")
    private val URL_OR_DOMAIN_REGEX = Regex(
        """(?:https?://[^\s\]\)\}]+|www\.[^\s\]\)\}]+|@[a-z0-9_.-]+|\b[a-z0-9-]+(?:\.[a-z0-9-]+)*\.(?:com|ng|net|org|co|io|info|biz|tv|me|fm|xyz|vip|music)\b)""",
        RegexOption.IGNORE_CASE
    )
    private val ARTIST_NOISE_TAIL_REGEX = Regex(
        """\s*[-–—]\s*(?:download|www\.|@|tunesloaded|naijaloaded|trendybeatz|flexymusic|justnaija|notjustok|tooxclusive|musicmbil|vistanaij|waploaded|xclusivepop).*$""",
        RegexOption.IGNORE_CASE
    )
    private val BRACKETS_REGEX = Regex("""\[[^\]]*]|\([^)]*\)|\{[^}]*}""")
    private val PROMO_WORDS_REGEX = Regex(
        """\b(?:official\s+music\s+video|official\s+video|official\s+audio|official\s+lyric\s+video|lyric\s+video|music\s+video|visualizer|lyrics|remastered|remaster|explicit|clean\s+version|sped\s+up|slowed\s*\+?\s*reverb|320\s*kbps|128\s*kbps|hd|hq|4k|audio|download)\b""",
        RegexOption.IGNORE_CASE
    )
    private val FEAT_TAIL_REGEX = Regex("""\s*(?:\bfeat\.?|\bft\.?|\bfeaturing|\bprod\.?\s*by)\b.*$""", RegexOption.IGNORE_CASE)
    private val MULTI_ARTIST_SPLIT_REGEX = Regex("""\s*(?:\bfeat\.?|\bft\.?|\bfeaturing|,|&|/|\bx\b)\s*""", RegexOption.IGNORE_CASE)
    private val STAMP_REGEX = Regex("""\[(\d{1,3}):(\d{2})(?:[.:](\d{1,3}))?]""")
    private val JUNK_ARTIST_KEYWORDS = listOf(
        "tunesloaded", "naijaloaded", "trendybeatz", "flexymusic", "justnaija",
        "notjustok", "tooxclusive", "musicmbil", "vistanaij", "waploaded",
        "whatsapp", "telegram", "download", "www.", "http", ".com", ".ng", ".net"
    )

    fun isUnknownArtist(raw: String): Boolean {
        val norm = raw.trim().lowercase()
        if (norm.isBlank() ||
            norm == "<unknown>" ||
            norm == "unknown" ||
            norm == "unknown artist" ||
            norm == "various artists" ||
            norm == "artist" ||
            norm.startsWith("@")
        ) {
            return true
        }
        return JUNK_ARTIST_KEYWORDS.any { norm.contains(it) }
    }

    fun cleanQuery(rawTitle: String, rawArtist: String): CleanedLyricsQuery {
        var workingTitle = stripNoise(rawTitle)
        var workingArtist = stripArtistNoise(rawArtist)
        if (isUnknownArtist(workingArtist)) {
            workingArtist = ""
        }

        // If artist metadata is missing/unknown and title contains "Artist - Title", split cleanly
        if (workingArtist.isBlank() && workingTitle.contains(" - ")) {
            val parts = workingTitle.split(" - ", limit = 2)
            if (parts.size == 2 && parts[0].isNotBlank() && parts[1].isNotBlank()) {
                val candidateArtist = stripArtistNoise(parts[0])
                if (!isUnknownArtist(candidateArtist)) {
                    workingArtist = candidateArtist
                    workingTitle = stripNoise(parts[1])
                } else {
                    workingTitle = stripNoise(parts[1])
                }
            }
        }

        val cleanTitle = workingTitle.trim().trim('-', '_', '|', '.', ' ')
        val coreTitle = cleanTitle
            .replace(FEAT_TAIL_REGEX, "")
            .replace(Regex("""\s+"""), " ")
            .trim()
            .trim('-', '_', '|', '.', ' ')
            .ifBlank { cleanTitle }

        val cleanArtist = workingArtist.trim().trim('-', '_', '|', '.', ' ')
        val primaryArtist = cleanArtist
            .split(MULTI_ARTIST_SPLIT_REGEX, limit = 2)
            .firstOrNull()
            ?.trim()
            ?.trim('-', '_', '|', '.', ' ')
            .orEmpty()
            .ifBlank { cleanArtist }

        return CleanedLyricsQuery(
            rawTitle = rawTitle,
            rawArtist = rawArtist,
            cleanTitle = cleanTitle,
            coreTitle = coreTitle,
            cleanArtist = cleanArtist,
            primaryArtist = primaryArtist
        )
    }

    fun stripNoise(raw: String): String {
        return raw.trim()
            .replace(FILE_EXT_REGEX, "")
            .replace(LEADING_TRACK_NUM_REGEX, "")
            .replace(SITE_SEPARATOR_TAIL_REGEX, "")
            .replace(BRACKETS_REGEX, " ")
            .replace(URL_OR_DOMAIN_REGEX, " ")
            .replace(PROMO_WORDS_REGEX, " ")
            .replace('_', ' ')
            .replace(Regex("""\s+"""), " ")
            .trim()
    }

    private fun stripArtistNoise(raw: String): String {
        return raw.trim()
            .replace(SITE_SEPARATOR_TAIL_REGEX, "")
            .replace(ARTIST_NOISE_TAIL_REGEX, "")
            .replace(URL_OR_DOMAIN_REGEX, " ")
            .replace(BRACKETS_REGEX, " ")
            .replace('_', ' ')
            .replace(Regex("""\s+"""), " ")
            .trim()
    }

    fun parseLrc(lrcContent: String): List<LyricLine> {
        val lines = mutableListOf<LyricLine>()
        for (rawLine in lrcContent.lines()) {
            val trimmed = rawLine.trim()
            if (trimmed.isBlank()) continue
            val matches = STAMP_REGEX.findAll(trimmed).toList()
            if (matches.isEmpty()) continue

            val text = trimmed.substring(matches.last().range.last + 1).trim()
            for (m in matches) {
                val min = m.groupValues[1].toLongOrNull() ?: continue
                val sec = m.groupValues[2].toLongOrNull() ?: continue
                val fracStr = m.groupValues[3]
                val frac = when (fracStr.length) {
                    1 -> (fracStr.toLongOrNull() ?: 0L) * 100L
                    2 -> (fracStr.toLongOrNull() ?: 0L) * 10L
                    3 -> fracStr.toLongOrNull() ?: 0L
                    else -> 0L
                }
                val timeMs = min * 60_000L + sec * 1_000L + frac
                lines.add(LyricLine(timeMs, text))
            }
        }
        return lines.sortedBy { it.timeMs }
    }

    fun parsePlainLines(plainText: String): List<LyricLine> {
        val cleaned = plainText
            .replace("\r\n", "\n")
            .replace("\r", "\n")
            .lines()
            .map { it.trim() }
            .dropWhile { it.isBlank() || it.startsWith("Paroles de la chanson ", ignoreCase = true) }
            .filter { it.isNotBlank() }
        return cleaned.map { LyricLine(-1L, it) }
    }
}
