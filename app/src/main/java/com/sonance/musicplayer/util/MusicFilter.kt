package com.sonance.musicplayer.util

import com.sonance.musicplayer.model.Track
import java.io.File
import java.util.Locale

/**
 * Central audio and music track filtering utility.
 *
 * Enforces legitimate music discovery while filtering out:
 * - WhatsApp voice notes and voice recordings
 * - Device Voice Recorder recordings
 * - Sound Recorder recordings
 * - Phone Call recordings
 * - Non-music system sounds, ringtones, notifications, and app caches
 *
 * Allows legitimate music formats:
 * .mp3, .wav, .m4a, .aac, .flac, .ogg, .opus
 * Even when downloaded through Chrome without artist or album metadata.
 */
object MusicFilter {

    /**
     * Supported legitimate music extensions as specified:
     * .mp3, .wav, .m4a, .aac, .flac, .ogg, .opus
     */
    val SUPPORTED_EXTENSIONS = setOf(
        "mp3",
        "wav",
        "m4a",
        "aac",
        "flac",
        "ogg",
        "opus",
        "mp4",
        "wma",
        "alac",
        "aiff",
        "mid",
        "midi",
        "3gp",
        "amr"
    )

    val SUPPORTED_MIME_TYPES = setOf(
        "audio/mpeg",
        "audio/mp3",
        "audio/wav",
        "audio/x-wav",
        "audio/wave",
        "audio/mp4",
        "audio/m4a",
        "audio/x-m4a",
        "audio/aac",
        "audio/x-aac",
        "audio/flac",
        "audio/x-flac",
        "audio/ogg",
        "audio/opus",
        "audio/x-ogg",
        "audio/3gpp",
        "audio/amr",
        "audio/midi",
        "audio/x-midi",
        "application/ogg",
        "application/x-ogg"
    )

    /**
     * Obvious non-music recording folders and keywords:
     * - WhatsApp Voice Notes
     * - WhatsApp voice recordings
     * - Voice Recorder recordings
     * - Sound Recorder recordings
     * - Call recordings
     * - Other non-music recording folders
     */
    private val EXCLUDED_FOLDER_KEYWORDS = listOf(
        "whatsapp voice notes",
        "whatsapp voice",
        "voice recorder",
        "voicerecorder",
        "sound recorder",
        "sound_recorder",
        "soundrecorder",
        "call recording",
        "call_recording",
        "call recordings",
        "call_recordings",
        "callrecorder",
        "call record",
        "call_rec",
        "voice memos",
        "voicememo",
        "voicememos",
        "voice notes",
        "voicenote",
        "voicenotes",
        "audiorecorder",
        "audio recorder",
        "phone recorder",
        "smart recorder",
        "easy voice recorder",
        "recordings/call",
        "recordings/voice",
        "miui/sound_recorder"
    )

    /**
     * Non-music system sound folders (ringtones, notifications, alarms, internal app caches).
     */
    private val SYSTEM_SOUND_FOLDERS = listOf(
        "ringtones",
        "notifications",
        "alarms",
        ".cache",
        ".thumbnails"
    )

    /**
     * Core central filter method to determine whether an audio file is a legitimate music track.
     *
     * @param relativePath Relative storage path from MediaStore (e.g. "Download/", "Music/")
     * @param displayName Filename from MediaStore or File (e.g. "NewSong.mp3", "PTT-20231012-WA0001.opus")
     * @param mimeType Audio MIME type (e.g. "audio/mpeg")
     * @param isMusic Value of MediaStore.Audio.Media.IS_MUSIC (1 if flagged as music)
     * @param dataPath Absolute filesystem path (e.g. "/storage/emulated/0/Download/NewSong.mp3")
     * @param title Track title (optional)
     * @param artist Artist name (optional, may be null or unknown)
     * @param album Album name (optional, may be null or unknown)
     * @param durationMs Duration in milliseconds (optional, 0 if not yet extracted)
     * @param sizeBytes File size in bytes (optional)
     * @return true if the audio is a legitimate music track, false otherwise
     */
    fun isMusicTrack(
        relativePath: String? = null,
        displayName: String? = null,
        mimeType: String? = null,
        isMusic: Int? = null,
        dataPath: String? = null,
        title: String? = null,
        artist: String? = null,
        album: String? = null,
        durationMs: Long = 0L,
        sizeBytes: Long = 0L
    ): Boolean {
        val relPathNorm = (relativePath ?: "").lowercase(Locale.ROOT)
        val dataPathNorm = (dataPath ?: "").lowercase(Locale.ROOT)
        val nameNorm = (displayName ?: File(dataPath ?: "").name).lowercase(Locale.ROOT)
        val titleNorm = (title ?: "").lowercase(Locale.ROOT)

        // Skip audio files shorter than 30 seconds in the library.
        if (durationMs in 1..29999L) {
            return false
        }

        // 1. Folder checks: Exclude Voice Recorder, Call recordings, WhatsApp Voice Notes etc.
        // If track is 30s or longer, it is a legitimate music piece and should not be discarded
        if (durationMs < 30000L) {
            for (keyword in EXCLUDED_FOLDER_KEYWORDS) {
                if (relPathNorm.contains(keyword) || dataPathNorm.contains(keyword)) {
                    return false
                }
            }
        }

        // Check if path is standalone system /Recordings/ directory (call or voice recording)
        if (relPathNorm.startsWith("recordings/call") ||
            relPathNorm.startsWith("recordings/voice") ||
            dataPathNorm.contains("/recordings/call") ||
            dataPathNorm.contains("/recordings/voice")
        ) {
            return false
        }

        // Check system sound folders (ringtones, notifications, alarms)
        for (sysFolder in SYSTEM_SOUND_FOLDERS) {
            if (relPathNorm.contains(sysFolder) || dataPathNorm.contains(sysFolder)) {
                return false
            }
        }

        // 2. Filename checks: Exclude WhatsApp voice note and call recording patterns
        // e.g. PTT-20231012-WA0001.opus, AUD-20231012-WA0001.opus (in voice context)
        if (nameNorm.startsWith("ptt-") || titleNorm.startsWith("ptt-")) {
            return false
        }
        if ((nameNorm.startsWith("aud-") || titleNorm.startsWith("aud-")) &&
            (nameNorm.endsWith(".opus") || relPathNorm.contains("voice notes"))
        ) {
            return false
        }

        // Call recording file prefixes: Call@..., Call_..., call_recording_..., Call-1...
        if (nameNorm.startsWith("call@") ||
            nameNorm.startsWith("call_") ||
            nameNorm.startsWith("call-") ||
            nameNorm.startsWith("callrecording")
        ) {
            return false
        }

        // Voice recorder file prefixes if in a recording or generic folder:
        // Recording_..., Sound_Recorder...
        if (nameNorm.startsWith("recording_") || nameNorm.startsWith("sound_recorder")) {
            val hasMusicMeta = (artist != null && artist != "Unknown Artist" && artist.isNotBlank()) ||
                    (album != null && album != "Music" && album != "Download" && album.isNotBlank())
            if (!hasMusicMeta) return false
        }

        // 3. Supported audio format check
        val extension = when {
            nameNorm.contains(".") -> nameNorm.substringAfterLast(".", "")
            dataPathNorm.contains(".") -> dataPathNorm.substringAfterLast(".", "")
            else -> ""
        }

        val hasValidExtension = extension in SUPPORTED_EXTENSIONS
        val mimeNorm = (mimeType ?: "").lowercase(Locale.ROOT)
        val hasValidMime = mimeNorm in SUPPORTED_MIME_TYPES || mimeNorm.startsWith("audio/")
        val isExplicitMediaStoreMusic = (isMusic == 1) || (durationMs >= 3000L) || (title?.isNotBlank() == true)

        // If it has a known extension or audio MIME type, or is flagged as music by MediaStore
        if (!hasValidExtension && !hasValidMime && !isExplicitMediaStoreMusic && extension.isNotBlank()) {
            return false
        }

        // 4. Duration and Size checks
        // If duration is known and is under 3 seconds, it's typically a UI click sound / notification
        if (durationMs in 1..2999) {
            return false
        }

        // If file size is tiny (under 10KB), it's likely corrupt or an icon sound effect
        if (sizeBytes in 1..10240) {
            return false
        }

        // Legitimate music file (even without artist or album metadata) is approved
        return true
    }

    /**
     * Central isMusicTrack filter for Track model objects.
     * Used across Main Library, Recently Added, Search, Albums, and Artists.
     */
    fun isMusicTrack(track: Track): Boolean {
        // Built-in sample tracks are always valid music
        if (track.sourceType == "built-in") return true

        val folderNorm = track.folder.lowercase(Locale.ROOT)
        val titleNorm = track.title.lowercase(Locale.ROOT)
        val urlNorm = track.url.lowercase(Locale.ROOT)

        // Skip audio files shorter than 30 seconds in the library.
        if (track.duration in 1..29) {
            return false
        }

        // Folder check: Only filter out voice/system sound folders if the audio duration is under 30s
        if (track.duration in 0..29) {
            for (keyword in EXCLUDED_FOLDER_KEYWORDS) {
                if (folderNorm.contains(keyword) || urlNorm.contains(keyword)) {
                    return false
                }
            }
            if (folderNorm.startsWith("recordings/call") ||
                folderNorm.startsWith("recordings/voice") ||
                urlNorm.contains("/recordings/call") ||
                urlNorm.contains("/recordings/voice")
            ) {
                return false
            }
            for (sysFolder in SYSTEM_SOUND_FOLDERS) {
                if (folderNorm.contains(sysFolder) || urlNorm.contains(sysFolder)) {
                    return false
                }
            }
        }

        // Filename / title prefixes
        if (titleNorm.startsWith("ptt-") ||
            ((titleNorm.startsWith("aud-") || urlNorm.contains("/aud-")) && (urlNorm.contains("voice notes") || urlNorm.endsWith(".opus"))) ||
            titleNorm.startsWith("call@") ||
            titleNorm.startsWith("call_") ||
            titleNorm.startsWith("call-") ||
            titleNorm.startsWith("callrecording")
        ) {
            return false
        }

        // If duration is known and under 3s
        if (track.duration in 1..2) {
            return false
        }

        return true
    }

    enum class VoiceRecordCategory(val label: String) {
        WHATSAPP("WhatsApp"),
        CALL("Call Record"),
        VOICE("Voice Record"),
        OTHER("Other Record")
    }

    private val WHATSAPP_RECORD_KEYWORDS = listOf(
        "whatsapp voice notes",
        "whatsapp business voice notes",
        "whatsapp voice",
        "whatsapp audio",
        "whatsapp business audio",
        "com.whatsapp/whatsapp/media/whatsapp voice",
        "com.whatsapp.w4b/whatsapp business/media/whatsapp business voice"
    )

    private val CALL_RECORD_KEYWORDS = listOf(
        "call recording",
        "call_recording",
        "call recordings",
        "call_recordings",
        "callrecorder",
        "call record",
        "call_rec",
        "phone recorder",
        "recordings/call",
        "record/call",
        "sounds/callrecord",
        "callrecord"
    )

    private val VOICE_RECORD_KEYWORDS = listOf(
        "voice recorder",
        "voicerecorder",
        "sound recorder",
        "sound_recorder",
        "soundrecorder",
        "voice memos",
        "voicememo",
        "voicememos",
        "voice notes",
        "voicenote",
        "voicenotes",
        "audiorecorder",
        "audio recorder",
        "smart recorder",
        "easy voice recorder",
        "recordings/voice",
        "miui/sound_recorder",
        "voicerecords",
        "/recordings/",
        "/record/",
        "/sounds/"
    )

    /**
     * Strictly classifies whether an audio file is a user/app recording (WhatsApp voice/audio note,
     * phone call recording, voice/sound recorder file, or OS-flagged recording) rather than regular music.
     * Returns null for regular music tracks, ringtones, alarms, notifications, and app caches.
     */
    fun classifyRecording(
        relativePath: String? = null,
        dataPath: String? = null,
        displayName: String? = null,
        title: String? = null,
        isRecordingFlag: Int = 0,
        isRingtone: Int = 0,
        isAlarm: Int = 0,
        isNotification: Int = 0
    ): VoiceRecordCategory? {
        if (isRingtone != 0 || isAlarm != 0 || isNotification != 0) return null

        val relNorm = (relativePath ?: "").lowercase(Locale.ROOT)
        val dataNorm = (dataPath ?: "").lowercase(Locale.ROOT)
        val combinedPath = "$relNorm $dataNorm"
        val fileName = (displayName?.takeIf { it.isNotBlank() } ?: File(dataPath ?: "").name).lowercase(Locale.ROOT)
        val titleNorm = (title ?: "").lowercase(Locale.ROOT)
        val ext = when {
            fileName.contains(".") -> fileName.substringAfterLast(".", "")
            dataNorm.contains(".") -> dataNorm.substringAfterLast(".", "")
            else -> ""
        }

        // Ignore non-recording system folders
        for (sysFolder in SYSTEM_SOUND_FOLDERS) {
            if (combinedPath.contains(sysFolder)) return null
        }

        // 1. WhatsApp voice notes & WhatsApp audio records
        if (WHATSAPP_RECORD_KEYWORDS.any { combinedPath.contains(it) } ||
            fileName.startsWith("ptt-") || titleNorm.startsWith("ptt-") ||
            ((fileName.startsWith("aud-") || titleNorm.startsWith("aud-")) && fileName.contains("-wa"))
        ) {
            return VoiceRecordCategory.WHATSAPP
        }

        // 2. Phone / Call recordings
        if (CALL_RECORD_KEYWORDS.any { combinedPath.contains(it) } ||
            fileName.startsWith("call@") ||
            fileName.startsWith("call_") ||
            fileName.startsWith("call-") ||
            fileName.startsWith("callrec") ||
            fileName.startsWith("callrecording") ||
            titleNorm.startsWith("call@") ||
            titleNorm.startsWith("call_") ||
            titleNorm.startsWith("callrec") ||
            titleNorm.startsWith("call recording")
        ) {
            return VoiceRecordCategory.CALL
        }

        // 3. Phone Voice Recorder / Sound Recorder / Voice Memos
        if (VOICE_RECORD_KEYWORDS.any { combinedPath.contains(it) } ||
            fileName.startsWith("recording_") ||
            fileName.startsWith("recording-") ||
            fileName.startsWith("recording ") ||
            fileName.startsWith("voice_") ||
            fileName.startsWith("voice-") ||
            fileName.startsWith("voice ") ||
            fileName.startsWith("sound_recorder") ||
            fileName.startsWith("voicememo") ||
            fileName.startsWith("memo_") ||
            fileName.startsWith("rec_") ||
            fileName.startsWith("record_") ||
            titleNorm.startsWith("recording_") ||
            titleNorm.startsWith("voice_") ||
            titleNorm.startsWith("sound_recorder")
        ) {
            return VoiceRecordCategory.VOICE
        }

        // 4. OS-flagged recording (Android 12+ IS_RECORDING == 1) or typical recorder formats
        if (isRecordingFlag == 1) {
            return VoiceRecordCategory.VOICE
        }
        if (ext == "amr" || ext == "3gp" || ext == "3gpp") {
            return VoiceRecordCategory.OTHER
        }

        return null
    }
}

