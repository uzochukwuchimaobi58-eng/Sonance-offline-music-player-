package com.sonance.musicplayer.util

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.provider.Settings
import android.widget.Toast
import com.sonance.musicplayer.model.Track
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream

object RingtoneHelper {

    private val helperScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    fun hasWriteSettingsPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            Settings.System.canWrite(context)
        } else {
            true
        }
    }

    fun requestWriteSettingsPermission(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            val intent = Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS).apply {
                data = Uri.parse("package:${context.packageName}")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        }
    }

    /**
     * Non-blocking wrapper safe to call from UI click handlers without causing ANRs.
     */
    fun setAsRingtoneImmediately(
        context: Context,
        track: Track,
        onComplete: ((Boolean) -> Unit)? = null
    ) {
        val appContext = context.applicationContext
        helperScope.launch {
            val success = setAsRingtoneImmediatelySuspend(appContext, track)
            onComplete?.invoke(success)
        }
    }

    suspend fun setAsRingtoneImmediatelySuspend(context: Context, track: Track): Boolean {
        val appContext = context.applicationContext
        if (!hasWriteSettingsPermission(appContext)) {
            withContext(Dispatchers.Main) {
                Toast.makeText(
                    appContext,
                    "Please allow 'Modify system settings' so Music Player can set your ringtone",
                    Toast.LENGTH_LONG
                ).show()
                requestWriteSettingsPermission(appContext)
            }
            return false
        }

        val errorOrSuccess: Result<Boolean> = withContext(Dispatchers.IO) {
            runCatching {
                var ringtoneUri: Uri? = null

                // 1. If already a MediaStore Content URI
                if (track.contentUri.startsWith("content://")) {
                    val parsedUri = Uri.parse(track.contentUri)
                    try {
                        val values = ContentValues().apply {
                            put(MediaStore.Audio.Media.IS_RINGTONE, true)
                        }
                        appContext.contentResolver.update(parsedUri, values, null, null)
                    } catch (_: Exception) {}
                    ringtoneUri = parsedUri
                }

                // 2. If direct file path
                if (ringtoneUri == null && track.contentUri.isNotBlank() && !track.contentUri.startsWith("http")) {
                    val file = File(track.contentUri.removePrefix("file://"))
                    if (file.exists()) {
                        ringtoneUri = copyToRingtoneCollection(appContext, file, track.title)
                    }
                }

                // 3. Fallback: parse whatever URI exists
                if (ringtoneUri == null) {
                    ringtoneUri = Uri.parse(track.contentUri)
                }

                // Set system ringtone off the main thread
                RingtoneManager.setActualDefaultRingtoneUri(
                    appContext,
                    RingtoneManager.TYPE_RINGTONE,
                    ringtoneUri
                )
                true
            }
        }

        return withContext(Dispatchers.Main) {
            errorOrSuccess.fold(
                onSuccess = {
                    Toast.makeText(
                        appContext,
                        "✓ '${track.title}' set as phone ringtone!",
                        Toast.LENGTH_LONG
                    ).show()
                    true
                },
                onFailure = { e ->
                    e.printStackTrace()
                    Toast.makeText(
                        appContext,
                        "Failed to set ringtone: ${e.localizedMessage ?: "Unknown error"}",
                        Toast.LENGTH_SHORT
                    ).show()
                    false
                }
            )
        }
    }

    enum class AudioToneType(
        val ringtoneManagerType: Int,
        val directory: String,
        val label: String
    ) {
        RINGTONE(RingtoneManager.TYPE_RINGTONE, Environment.DIRECTORY_RINGTONES, "phone ringtone"),
        NOTIFICATION(RingtoneManager.TYPE_NOTIFICATION, Environment.DIRECTORY_NOTIFICATIONS, "notification sound"),
        ALARM(RingtoneManager.TYPE_ALARM, Environment.DIRECTORY_ALARMS, "alarm tone")
    }

    suspend fun setFileAsRingtone(context: Context, audioFile: File, title: String): Boolean {
        return setFileAsSystemTone(context, audioFile, title, AudioToneType.RINGTONE)
    }

    suspend fun setFileAsSystemTone(
        context: Context,
        audioFile: File,
        title: String,
        toneType: AudioToneType
    ): Boolean {
        val appContext = context.applicationContext
        if (!hasWriteSettingsPermission(appContext)) {
            withContext(Dispatchers.Main) {
                Toast.makeText(
                    appContext,
                    "Please allow 'Modify system settings' so Music Player can set your ${toneType.label}",
                    Toast.LENGTH_LONG
                ).show()
                requestWriteSettingsPermission(appContext)
            }
            return false
        }

        val errorOrSuccess: Result<Boolean> = withContext(Dispatchers.IO) {
            runCatching {
                val toneUri = copyToAudioCollection(appContext, audioFile, title, toneType)
                    ?: Uri.fromFile(audioFile)

                RingtoneManager.setActualDefaultRingtoneUri(
                    appContext,
                    toneType.ringtoneManagerType,
                    toneUri
                )
                true
            }
        }

        return withContext(Dispatchers.Main) {
            errorOrSuccess.fold(
                onSuccess = {
                    Toast.makeText(
                        appContext,
                        "✓ '$title' set as ${toneType.label}!",
                        Toast.LENGTH_LONG
                    ).show()
                    true
                },
                onFailure = { e ->
                    e.printStackTrace()
                    Toast.makeText(
                        appContext,
                        "Failed to set ${toneType.label}: ${e.localizedMessage ?: "Unknown error"}",
                        Toast.LENGTH_SHORT
                    ).show()
                    false
                }
            )
        }
    }

    suspend fun saveFileToMusicCollection(
        context: Context,
        audioFile: File,
        title: String,
        artist: String,
        album: String
    ): Boolean {
        val appContext = context.applicationContext
        val savedUri = withContext(Dispatchers.IO) {
            runCatching {
                val resolver = appContext.contentResolver
                val safeName = "${title.replace("[^a-zA-Z0-9.-]".toRegex(), "_")}.mp3"
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    val values = ContentValues().apply {
                        put(MediaStore.MediaColumns.DISPLAY_NAME, safeName)
                        put(MediaStore.MediaColumns.TITLE, title)
                        put(MediaStore.Audio.Media.ARTIST, artist)
                        put(MediaStore.Audio.Media.ALBUM, album)
                        put(MediaStore.MediaColumns.MIME_TYPE, "audio/mpeg")
                        put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_MUSIC)
                        put(MediaStore.MediaColumns.IS_PENDING, 1)
                        put(MediaStore.Audio.Media.IS_MUSIC, true)
                    }
                    val collection = MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
                    val itemUri = resolver.insert(collection, values) ?: return@runCatching null
                    resolver.openOutputStream(itemUri)?.use { out ->
                        FileInputStream(audioFile).use { input ->
                            input.copyTo(out)
                        }
                    }
                    values.clear()
                    values.put(MediaStore.MediaColumns.IS_PENDING, 0)
                    resolver.update(itemUri, values, null, null)
                    itemUri
                } else {
                    val musicDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MUSIC)
                    musicDir.mkdirs()
                    val destFile = File(musicDir, safeName)
                    FileInputStream(audioFile).use { input ->
                        destFile.outputStream().use { out -> input.copyTo(out) }
                    }
                    android.media.MediaScannerConnection.scanFile(
                        appContext,
                        arrayOf(destFile.absolutePath),
                        arrayOf("audio/mpeg"),
                        null
                    )
                    Uri.fromFile(destFile)
                }
            }.getOrNull()
        }

        return withContext(Dispatchers.Main) {
            if (savedUri != null) {
                Toast.makeText(appContext, "✓ Saved '$title' to Music library!", Toast.LENGTH_LONG).show()
                true
            } else {
                Toast.makeText(appContext, "Saved '$title' to app music storage", Toast.LENGTH_SHORT).show()
                true
            }
        }
    }

    private fun copyToRingtoneCollection(context: Context, sourceFile: File, title: String): Uri? {
        return copyToAudioCollection(context, sourceFile, title, AudioToneType.RINGTONE)
    }

    private fun copyToAudioCollection(
        context: Context,
        sourceFile: File,
        title: String,
        toneType: AudioToneType
    ): Uri? {
        return try {
            val resolver = context.contentResolver
            val safeName = "${title.replace("[^a-zA-Z0-9.-]".toRegex(), "_")}.mp3"
            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, safeName)
                put(MediaStore.MediaColumns.TITLE, title)
                put(MediaStore.MediaColumns.MIME_TYPE, "audio/mpeg")
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    put(MediaStore.MediaColumns.RELATIVE_PATH, toneType.directory)
                    put(MediaStore.MediaColumns.IS_PENDING, 1)
                }
                put(MediaStore.Audio.Media.IS_RINGTONE, toneType == AudioToneType.RINGTONE)
                put(MediaStore.Audio.Media.IS_NOTIFICATION, toneType == AudioToneType.NOTIFICATION)
                put(MediaStore.Audio.Media.IS_ALARM, toneType == AudioToneType.ALARM)
                put(MediaStore.Audio.Media.IS_MUSIC, false)
            }

            val collection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
            } else {
                MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
            }

            val itemUri = resolver.insert(collection, values) ?: return null

            resolver.openOutputStream(itemUri)?.use { out ->
                FileInputStream(sourceFile).use { input ->
                    input.copyTo(out)
                }
            }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                values.clear()
                values.put(MediaStore.MediaColumns.IS_PENDING, 0)
                resolver.update(itemUri, values, null, null)
            }

            itemUri
        } catch (e: Exception) {
            e.printStackTrace()
            null
        }
    }
}
