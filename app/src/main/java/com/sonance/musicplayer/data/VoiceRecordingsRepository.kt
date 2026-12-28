package com.sonance.musicplayer.data

import android.content.ContentUris
import android.content.Context
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.util.Log
import com.sonance.musicplayer.model.Track
import com.sonance.musicplayer.util.MusicFilter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale

data class VoiceRecordingItem(
    val id: String,
    val title: String,
    val fileName: String,
    val path: String,
    val uri: String,
    val folderName: String,
    val category: MusicFilter.VoiceRecordCategory,
    val durationSec: Long,
    val sizeBytes: Long,
    val dateModifiedMs: Long
) {
    fun toTrack(): Track = Track(
        id = id,
        title = title,
        artist = category.label,
        album = folderName.ifBlank { "Recordings" },
        duration = durationSec,
        url = uri,
        folder = folderName.ifBlank { "Recordings" },
        dateAdded = dateModifiedMs,
        fileSize = formatSize(sizeBytes),
        sourceType = "recording"
    )

    companion object {
        fun formatSize(bytes: Long): String {
            if (bytes <= 0L) return ""
            return when {
                bytes >= 1024L * 1024L -> String.format(Locale.ROOT, "%.1f MB", bytes / (1024.0 * 1024.0))
                bytes >= 1024L -> String.format(Locale.ROOT, "%d KB", bytes / 1024L)
                else -> "$bytes B"
            }
        }
    }
}

object VoiceRecordingsRepository {

    private val AUDIO_EXTS = setOf("mp3", "m4a", "aac", "ogg", "opus", "wav", "amr", "3gp", "3gpp", "flac")

    suspend fun scanRecordings(context: Context): List<VoiceRecordingItem> = withContext(Dispatchers.IO) {
        val results = LinkedHashMap<String, VoiceRecordingItem>()
        val seenPaths = HashSet<String>()
        val nowMs = System.currentTimeMillis()

        fun normalizeMs(raw: Long): Long {
            if (raw <= 0L) return 0L
            return if (raw < 10_000_000_000L) raw * 1000L else raw
        }

        fun scanMediaStoreUri(baseUri: Uri) {
            val projection = buildList {
                add(MediaStore.Audio.Media._ID)
                add(MediaStore.Audio.Media.TITLE)
                add(MediaStore.Audio.Media.DISPLAY_NAME)
                add(MediaStore.Audio.Media.DURATION)
                add(MediaStore.Audio.Media.SIZE)
                add(MediaStore.Audio.Media.DATA)
                add(MediaStore.Audio.Media.DATE_MODIFIED)
                add(MediaStore.Audio.Media.DATE_ADDED)
                add(MediaStore.Audio.Media.IS_RINGTONE)
                add(MediaStore.Audio.Media.IS_ALARM)
                add(MediaStore.Audio.Media.IS_NOTIFICATION)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    add(MediaStore.Audio.Media.RELATIVE_PATH)
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    add(MediaStore.Audio.Media.IS_RECORDING)
                }
            }.toTypedArray()

            try {
                context.contentResolver.query(
                    baseUri,
                    projection,
                    null,
                    null,
                    "${MediaStore.Audio.Media.DATE_MODIFIED} DESC"
                )?.use { cursor ->
                    val idCol = cursor.getColumnIndex(MediaStore.Audio.Media._ID)
                    if (idCol < 0) return@use
                    val titleCol = cursor.getColumnIndex(MediaStore.Audio.Media.TITLE)
                    val nameCol = cursor.getColumnIndex(MediaStore.Audio.Media.DISPLAY_NAME)
                    val durCol = cursor.getColumnIndex(MediaStore.Audio.Media.DURATION)
                    val sizeCol = cursor.getColumnIndex(MediaStore.Audio.Media.SIZE)
                    val dataCol = cursor.getColumnIndex(MediaStore.Audio.Media.DATA)
                    val modCol = cursor.getColumnIndex(MediaStore.Audio.Media.DATE_MODIFIED)
                    val addCol = cursor.getColumnIndex(MediaStore.Audio.Media.DATE_ADDED)
                    val ringCol = cursor.getColumnIndex(MediaStore.Audio.Media.IS_RINGTONE)
                    val alarmCol = cursor.getColumnIndex(MediaStore.Audio.Media.IS_ALARM)
                    val notifCol = cursor.getColumnIndex(MediaStore.Audio.Media.IS_NOTIFICATION)
                    val relCol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        cursor.getColumnIndex(MediaStore.Audio.Media.RELATIVE_PATH)
                    } else -1
                    val recCol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        cursor.getColumnIndex(MediaStore.Audio.Media.IS_RECORDING)
                    } else -1

                    while (cursor.moveToNext()) {
                        val mediaId = cursor.getLong(idCol)
                        val dataPath = if (dataCol >= 0) cursor.getString(dataCol).orEmpty() else ""
                        val relPath = if (relCol >= 0) cursor.getString(relCol).orEmpty() else ""
                        val displayName = if (nameCol >= 0) cursor.getString(nameCol).orEmpty() else ""
                        val rawTitle = if (titleCol >= 0) cursor.getString(titleCol).orEmpty() else ""
                        val isRing = if (ringCol >= 0) cursor.getInt(ringCol) else 0
                        val isAlarm = if (alarmCol >= 0) cursor.getInt(alarmCol) else 0
                        val isNotif = if (notifCol >= 0) cursor.getInt(notifCol) else 0
                        val isRec = if (recCol >= 0) cursor.getInt(recCol) else 0

                        val category = MusicFilter.classifyRecording(
                            relativePath = relPath,
                            dataPath = dataPath,
                            displayName = displayName,
                            title = rawTitle,
                            isRecordingFlag = isRec,
                            isRingtone = isRing,
                            isAlarm = isAlarm,
                            isNotification = isNotif
                        ) ?: continue

                        val sizeBytes = if (sizeCol >= 0) cursor.getLong(sizeCol) else 0L
                        val durationMs = if (durCol >= 0) cursor.getLong(durCol) else 0L
                        val dateMod = if (modCol >= 0) normalizeMs(cursor.getLong(modCol)) else 0L
                        val dateAdd = if (addCol >= 0) normalizeMs(cursor.getLong(addCol)) else 0L
                        val contentUri = ContentUris.withAppendedId(baseUri, mediaId).toString()

                        val keyPath = dataPath.lowercase(Locale.ROOT)
                        if (keyPath.isNotBlank() && !seenPaths.add(keyPath)) continue

                        val fallbackName = displayName.ifBlank { File(dataPath).name.ifBlank { "Recording $mediaId" } }
                        val cleanTitle = rawTitle.takeIf { it.isNotBlank() }
                            ?: fallbackName.substringBeforeLast('.').ifBlank { fallbackName }
                        val folder = when {
                            dataPath.isNotBlank() -> File(dataPath).parentFile?.name.orEmpty()
                            relPath.isNotBlank() -> relPath.trimEnd('/').substringAfterLast('/')
                            else -> category.label
                        }

                        val item = VoiceRecordingItem(
                            id = "rec-$mediaId",
                            title = cleanTitle,
                            fileName = fallbackName,
                            path = dataPath,
                            uri = contentUri,
                            folderName = folder.ifBlank { category.label },
                            category = category,
                            durationSec = (durationMs / 1000L).coerceAtLeast(0L),
                            sizeBytes = sizeBytes,
                            dateModifiedMs = maxOf(dateMod, dateAdd).let { if (it > 0L) it else nowMs }
                        )
                        results[item.id] = item
                    }
                }
            } catch (e: Throwable) {
                Log.w("VoiceRecordingsRepo", "MediaStore scan error on $baseUri: ${e.message}")
            }
        }

        // 1. Scan MediaStore audio volumes
        scanMediaStoreUri(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            try {
                for (vol in MediaStore.getExternalVolumeNames(context)) {
                    if (vol != MediaStore.VOLUME_EXTERNAL && vol != "external_primary") {
                        scanMediaStoreUri(MediaStore.Audio.Media.getContentUri(vol))
                    }
                }
            } catch (_: Throwable) {
            }
        }

        // 2. Scan standard readable recording & WhatsApp directories directly (catches .opus files excluded from MediaStore)
        val rootDirs = listOf(
            "/storage/emulated/0/Recordings",
            "/storage/emulated/0/Music/Recordings",
            "/storage/emulated/0/CallRecordings",
            "/storage/emulated/0/Sounds",
            "/storage/emulated/0/Voice Recorder",
            "/storage/emulated/0/MIUI/sound_recorder",
            "/storage/emulated/0/Android/media/com.whatsapp/WhatsApp/Media/WhatsApp Voice Notes",
            "/storage/emulated/0/Android/media/com.whatsapp/WhatsApp/Media/WhatsApp Audio",
            "/storage/emulated/0/Android/media/com.whatsapp.w4b/WhatsApp Business/Media/WhatsApp Business Voice Notes",
            "/storage/emulated/0/Android/media/com.whatsapp.w4b/WhatsApp Business/Media/WhatsApp Business Audio",
            "/storage/emulated/0/WhatsApp/Media/WhatsApp Voice Notes",
            "/storage/emulated/0/WhatsApp/Media/WhatsApp Audio"
        )

        var fileCount = 0
        val maxDirectFiles = 800
        fun walkDir(dir: File, depth: Int) {
            if (depth > 3 || fileCount >= maxDirectFiles) return
            val children = try {
                dir.listFiles()
            } catch (_: Throwable) {
                null
            } ?: return
            for (child in children) {
                if (fileCount >= maxDirectFiles) return
                if (child.isDirectory) {
                    if (!child.name.startsWith(".")) {
                        walkDir(child, depth + 1)
                    }
                } else if (child.isFile) {
                    val ext = child.extension.lowercase(Locale.ROOT)
                    if (ext !in AUDIO_EXTS) continue
                    val abs = child.absolutePath
                    val norm = abs.lowercase(Locale.ROOT)
                    if (seenPaths.contains(norm)) continue
                    val category = MusicFilter.classifyRecording(
                        dataPath = abs,
                        displayName = child.name,
                        title = child.nameWithoutExtension
                    ) ?: continue
                    seenPaths.add(norm)
                    fileCount++
                    val item = VoiceRecordingItem(
                        id = "rec-file-${abs.hashCode()}",
                        title = child.nameWithoutExtension.ifBlank { child.name },
                        fileName = child.name,
                        path = abs,
                        uri = Uri.fromFile(child).toString(),
                        folderName = child.parentFile?.name.orEmpty().ifBlank { category.label },
                        category = category,
                        durationSec = 0L,
                        sizeBytes = child.length(),
                        dateModifiedMs = child.lastModified().let { if (it > 0L) it else nowMs }
                    )
                    results[item.id] = item
                }
            }
        }

        for (path in rootDirs) {
            val dir = File(path)
            if (dir.exists() && dir.canRead()) {
                walkDir(dir, 0)
            }
        }

        results.values.sortedByDescending { it.dateModifiedMs }
    }

    fun deleteRecording(context: Context, item: VoiceRecordingItem): Boolean {
        return try {
            var deleted = false
            if (item.uri.startsWith("content://")) {
                deleted = context.contentResolver.delete(Uri.parse(item.uri), null, null) > 0
            }
            if (!deleted && item.path.isNotBlank()) {
                val file = File(item.path)
                if (file.exists()) {
                    deleted = file.delete()
                }
            }
            deleted
        } catch (e: Throwable) {
            Log.w("VoiceRecordingsRepo", "Delete recording error: ${e.message}")
            false
        }
    }
}
