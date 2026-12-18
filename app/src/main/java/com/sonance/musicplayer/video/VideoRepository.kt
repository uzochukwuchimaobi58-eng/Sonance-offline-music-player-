package com.sonance.musicplayer.video

import android.content.ContentUris
import android.content.Context
import android.content.SharedPreferences
import android.database.ContentObserver
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.DocumentsContract
import android.provider.MediaStore
import android.provider.OpenableColumns
import android.util.Log
import com.sonance.musicplayer.util.SafeMediaRetriever
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import android.media.MediaScannerConnection
import android.os.Environment
import com.sonance.musicplayer.R
import java.io.File
import java.io.FileOutputStream
import org.json.JSONArray
import org.json.JSONObject

class VideoRepository(private val context: Context) {

    private val prefs: SharedPreferences by lazy {
        context.applicationContext.getSharedPreferences("sonance_video_prefs", Context.MODE_PRIVATE)
    }

    private val coroutineScope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private val scanMutex = Mutex()

    private val _videos = MutableStateFlow<List<VideoItem>>(emptyList())
    val videos: StateFlow<List<VideoItem>> = _videos.asStateFlow()

    private val _isScanning = MutableStateFlow(false)
    val isScanning: StateFlow<Boolean> = _isScanning.asStateFlow()

    private var videoContentObserver: ContentObserver? = null
    private val initialLoadDeferred = CompletableDeferred<Unit>()
    @Volatile
    private var lastSuccessfulScanTimeMs: Long = 0L

    init {
        coroutineScope.launch {
            try {
                purgeDemoVideos()
                restoreCachedAndCustomVideos()
            } catch (t: Throwable) {
                Log.w("VideoRepository", "Initial video cache restore warning: ${t.message}")
            } finally {
                initialLoadDeferred.complete(Unit)
            }

            try {
                videoContentObserver = object : ContentObserver(Handler(Looper.getMainLooper())) {
                    override fun onChange(selfChange: Boolean, uri: Uri?) {
                        super.onChange(selfChange, uri)
                        coroutineScope.launch {
                            scanDeviceVideos(force = true)
                        }
                    }
                }
                context.contentResolver.registerContentObserver(
                    MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
                    true,
                    videoContentObserver!!
                )
            } catch (e: Exception) {
                Log.w("VideoRepository", "Could not register video content observer", e)
            }

            scanDeviceVideos(force = true)
        }
    }

    suspend fun awaitInitialLoad(timeoutMs: Long = 1000L) {
        if (!initialLoadDeferred.isCompleted) {
            withTimeoutOrNull(timeoutMs) {
                initialLoadDeferred.await()
            }
        }
    }

    private fun getDeletedVideoIds(): Set<String> {
        return prefs.getStringSet("deleted_video_ids", emptySet()) ?: emptySet()
    }

    fun deleteVideo(id: Long) {
        val currentDeleted = getDeletedVideoIds().toMutableSet()
        currentDeleted.add(id.toString())
        prefs.edit().putStringSet("deleted_video_ids", currentDeleted).apply()

        // Also remove from custom videos if present
        removeCustomVideo(id)

        _videos.value = _videos.value.filter { it.id != id }
    }

    private fun isSystemOnlyVideo(path: String): Boolean {
        val p = path.lowercase()
        return p.startsWith("/system/") || p.startsWith("/vendor/") ||
            p.startsWith("/product/") || p.startsWith("/apex/") ||
            p.startsWith("/system_ext/")
    }

    private fun extractVideoMetadata(
        uri: Uri,
        customTitle: String = "",
        directFile: File? = null,
        skipHeavyRetriever: Boolean = false
    ): VideoItem {
        val file = directFile ?: if (uri.scheme == "file") File(uri.path ?: "") else null
        var title = if (customTitle.isNotBlank()) customTitle else file?.nameWithoutExtension ?: "User Video"
        var duration = 0L
        var size = file?.length() ?: 0L
        var width = 1280
        var height = 720
        val dateAdded = if (file != null && file.lastModified() > 0) file.lastModified() / 1000 else System.currentTimeMillis() / 1000

        if (file == null || size <= 0L) {
            try {
                context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                    val nameCol = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    val sizeCol = cursor.getColumnIndex(OpenableColumns.SIZE)
                    if (cursor.moveToFirst()) {
                        if (nameCol != -1) {
                            val n = cursor.getString(nameCol)
                            if (!n.isNullOrBlank() && customTitle.isBlank()) {
                                title = n.substringBeforeLast(".")
                            }
                        }
                        if (sizeCol != -1) {
                            val s = cursor.getLong(sizeCol)
                            if (s > 0) size = s
                        }
                    }
                }
            } catch (e: Exception) {
                Log.w("VideoRepository", "Could not query OpenableColumns", e)
            }
        }

        if (!skipHeavyRetriever) {
            SafeMediaRetriever.useRetriever { retriever ->
                val ok = if (file != null && file.exists()) {
                    SafeMediaRetriever.setDataSourceSafely(retriever, context, file.absolutePath)
                } else {
                    SafeMediaRetriever.setDataSourceSafely(retriever, context, uri)
                }
                if (!ok) return@useRetriever
                val d = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                if (d != null) duration = d.toLongOrNull() ?: 0L
                val w = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)
                if (w != null) width = w.toIntOrNull() ?: 1280
                val h = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)
                if (h != null) height = h.toIntOrNull() ?: 720
                val t = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE)
                if (!t.isNullOrBlank() && customTitle.isBlank()) title = t
            }
        }

        val stableId = if (file != null) {
            kotlin.math.abs(file.absolutePath.hashCode().toLong()) + DIRECT_FILE_ID_OFFSET
        } else {
            kotlin.math.abs(uri.toString().hashCode().toLong()) + CUSTOM_URI_ID_OFFSET
        }

        return VideoItem(
            id = stableId,
            title = title,
            path = file?.absolutePath ?: uri.toString(),
            uri = uri,
            durationMs = duration,
            sizeBytes = size,
            width = width,
            height = height,
            dateAdded = dateAdded
        )
    }

    suspend fun scanDeviceVideos(force: Boolean = true) = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        if (!force && (now - lastSuccessfulScanTimeMs < 6_000L || _isScanning.value) && _videos.value.isNotEmpty()) {
            return@withContext
        }
        scanMutex.withLock {
            _isScanning.value = true
            try {
                val deletedIds = getDeletedVideoIds()
                val mediaStoreVideos = mutableListOf<VideoItem>()

                val projection = arrayOf(
                    MediaStore.Video.Media._ID,
                    MediaStore.Video.Media.TITLE,
                    MediaStore.Video.Media.DISPLAY_NAME,
                    MediaStore.Video.Media.DATA,
                    MediaStore.Video.Media.DURATION,
                    MediaStore.Video.Media.SIZE,
                    MediaStore.Video.Media.DATE_ADDED,
                    MediaStore.Video.Media.WIDTH,
                    MediaStore.Video.Media.HEIGHT
                )

                fun queryVideoCollection(collectionUri: Uri, idOffset: Long = 0L) {
                    try {
                        context.contentResolver.query(
                            collectionUri,
                            projection,
                            null,
                            null,
                            "${MediaStore.Video.Media.DATE_ADDED} DESC"
                        )?.use { cursor ->
                            val idCol = cursor.getColumnIndex(MediaStore.Video.Media._ID)
                            val titleCol = cursor.getColumnIndex(MediaStore.Video.Media.TITLE)
                            val nameCol = cursor.getColumnIndex(MediaStore.Video.Media.DISPLAY_NAME)
                            val dataCol = cursor.getColumnIndex(MediaStore.Video.Media.DATA)
                            val durationCol = cursor.getColumnIndex(MediaStore.Video.Media.DURATION)
                            val sizeCol = cursor.getColumnIndex(MediaStore.Video.Media.SIZE)
                            val dateAddedCol = cursor.getColumnIndex(MediaStore.Video.Media.DATE_ADDED)
                            val widthCol = cursor.getColumnIndex(MediaStore.Video.Media.WIDTH)
                            val heightCol = cursor.getColumnIndex(MediaStore.Video.Media.HEIGHT)

                            while (cursor.moveToNext()) {
                                try {
                                    val rawId = if (idCol != -1) cursor.getLong(idCol) else continue
                                    val contentUri = ContentUris.withAppendedId(collectionUri, rawId)
                                    val uniqueId = if (idOffset == 0L) {
                                        rawId
                                    } else {
                                        idOffset + kotlin.math.abs(contentUri.toString().hashCode().toLong())
                                    }
                                    if (deletedIds.contains(rawId.toString()) || deletedIds.contains(uniqueId.toString())) continue

                                    val path = if (dataCol != -1) cursor.getString(dataCol) ?: "" else ""
                                    val name = if (nameCol != -1) cursor.getString(nameCol) ?: "" else ""
                                    var title = if (titleCol != -1) cursor.getString(titleCol) ?: "" else ""

                                    if (title.isBlank() && name.isNotBlank()) {
                                        title = name.substringBeforeLast(".")
                                    }
                                    if (title.isBlank() && path.isNotBlank()) {
                                        title = path.substringAfterLast("/").substringBeforeLast(".")
                                    }
                                    if (title.isBlank()) title = "Video_$rawId"

                                    if (isSystemOnlyVideo(path)) continue

                                    val durationMs = if (durationCol != -1) cursor.getLong(durationCol).coerceAtLeast(0L) else 0L
                                    val sizeBytes = if (sizeCol != -1) cursor.getLong(sizeCol).coerceAtLeast(0L) else 0L
                                    val dateAdded = if (dateAddedCol != -1) cursor.getLong(dateAddedCol) else System.currentTimeMillis() / 1000
                                    val width = if (widthCol != -1) cursor.getInt(widthCol).coerceAtLeast(0) else 1920
                                    val height = if (heightCol != -1) cursor.getInt(heightCol).coerceAtLeast(0) else 1080

                                    mediaStoreVideos.add(
                                        VideoItem(
                                            id = uniqueId,
                                            title = title,
                                            path = path.ifBlank { contentUri.toString() },
                                            uri = contentUri,
                                            durationMs = durationMs,
                                            sizeBytes = sizeBytes,
                                            width = if (width > 0) width else 1920,
                                            height = if (height > 0) height else 1080,
                                            dateAdded = dateAdded
                                        )
                                    )
                                } catch (_: Throwable) {}
                            }
                        }
                    } catch (e: SecurityException) {
                        Log.w("VideoRepository", "Permission not granted to query video collection $collectionUri", e)
                    } catch (e: Exception) {
                        Log.e("VideoRepository", "Failed querying MediaStore videos at $collectionUri", e)
                    }
                }

                // Primary external video storage
                queryVideoCollection(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, idOffset = 0L)

                // On Android Q+, also check external volumes, MediaStore.Downloads, and MediaStore.Files video entries
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    try {
                        val volumes = MediaStore.getExternalVolumeNames(context)
                        for (vol in volumes) {
                            if (vol != MediaStore.VOLUME_EXTERNAL_PRIMARY) {
                                queryVideoCollection(MediaStore.Video.Media.getContentUri(vol), idOffset = VOLUME_ID_OFFSET)
                            }
                        }
                    } catch (e: Exception) {
                        Log.w("VideoRepository", "Failed scanning external volumes for videos", e)
                    }

                    // Query MediaStore.Downloads for video files accessible to the app
                    try {
                        val dlProjection = arrayOf(
                            MediaStore.Downloads._ID,
                            MediaStore.Downloads.TITLE,
                            MediaStore.Downloads.DISPLAY_NAME,
                            MediaStore.Downloads.DATA,
                            MediaStore.Downloads.SIZE,
                            MediaStore.Downloads.DATE_ADDED
                        )
                        context.contentResolver.query(
                            MediaStore.Downloads.EXTERNAL_CONTENT_URI,
                            dlProjection,
                            "${MediaStore.MediaColumns.MIME_TYPE} LIKE ?",
                            arrayOf("video/%"),
                            "${MediaStore.Downloads.DATE_ADDED} DESC"
                        )?.use { cursor ->
                            val idCol = cursor.getColumnIndex(MediaStore.Downloads._ID)
                            val titleCol = cursor.getColumnIndex(MediaStore.Downloads.TITLE)
                            val nameCol = cursor.getColumnIndex(MediaStore.Downloads.DISPLAY_NAME)
                            val dataCol = cursor.getColumnIndex(MediaStore.Downloads.DATA)
                            val sizeCol = cursor.getColumnIndex(MediaStore.Downloads.SIZE)
                            val dateAddedCol = cursor.getColumnIndex(MediaStore.Downloads.DATE_ADDED)
                            while (cursor.moveToNext()) {
                                try {
                                    val rawId = if (idCol != -1) cursor.getLong(idCol) else continue
                                    val uniqueId = DOWNLOAD_ID_OFFSET + rawId
                                    if (deletedIds.contains(rawId.toString()) || deletedIds.contains(uniqueId.toString())) continue
                                    val path = if (dataCol != -1) cursor.getString(dataCol) ?: "" else ""
                                    if (isSystemOnlyVideo(path)) continue
                                    val name = if (nameCol != -1) cursor.getString(nameCol) ?: "" else ""
                                    var title = if (titleCol != -1) cursor.getString(titleCol) ?: "" else ""
                                    if (title.isBlank() && name.isNotBlank()) title = name.substringBeforeLast(".")
                                    if (title.isBlank()) title = "Video_$rawId"
                                    val sizeBytes = if (sizeCol != -1) cursor.getLong(sizeCol).coerceAtLeast(0L) else 0L
                                    val dateAdded = if (dateAddedCol != -1) cursor.getLong(dateAddedCol) else System.currentTimeMillis() / 1000
                                    val contentUri = ContentUris.withAppendedId(MediaStore.Downloads.EXTERNAL_CONTENT_URI, rawId)
                                    mediaStoreVideos.add(
                                        VideoItem(
                                            id = uniqueId,
                                            title = title,
                                            path = path.ifBlank { contentUri.toString() },
                                            uri = contentUri,
                                            durationMs = 0L,
                                            sizeBytes = sizeBytes,
                                            width = 1920,
                                            height = 1080,
                                            dateAdded = dateAdded
                                        )
                                    )
                                } catch (_: Throwable) {}
                            }
                        }
                    } catch (e: SecurityException) {
                        Log.w("VideoRepository", "Permission notice querying Downloads videos", e)
                    } catch (e: Exception) {
                        Log.w("VideoRepository", "Failed querying Downloads videos", e)
                    }
                }

                // Query MediaStore.Files for video entries accessible via media_type = MEDIA_TYPE_VIDEO
                try {
                    val filesUri = MediaStore.Files.getContentUri("external")
                    val filesProjection = arrayOf(
                        MediaStore.Files.FileColumns._ID,
                        MediaStore.Files.FileColumns.TITLE,
                        MediaStore.Files.FileColumns.DISPLAY_NAME,
                        MediaStore.Files.FileColumns.DATA,
                        MediaStore.Files.FileColumns.SIZE,
                        MediaStore.Files.FileColumns.DATE_ADDED
                    )
                    context.contentResolver.query(
                        filesUri,
                        filesProjection,
                        "${MediaStore.Files.FileColumns.MEDIA_TYPE} = ?",
                        arrayOf(MediaStore.Files.FileColumns.MEDIA_TYPE_VIDEO.toString()),
                        "${MediaStore.Files.FileColumns.DATE_ADDED} DESC"
                    )?.use { cursor ->
                        val idCol = cursor.getColumnIndex(MediaStore.Files.FileColumns._ID)
                        val titleCol = cursor.getColumnIndex(MediaStore.Files.FileColumns.TITLE)
                        val nameCol = cursor.getColumnIndex(MediaStore.Files.FileColumns.DISPLAY_NAME)
                        val dataCol = cursor.getColumnIndex(MediaStore.Files.FileColumns.DATA)
                        val sizeCol = cursor.getColumnIndex(MediaStore.Files.FileColumns.SIZE)
                        val dateAddedCol = cursor.getColumnIndex(MediaStore.Files.FileColumns.DATE_ADDED)
                        while (cursor.moveToNext()) {
                            try {
                                val rawId = if (idCol != -1) cursor.getLong(idCol) else continue
                                val uniqueId = FILES_ID_OFFSET + rawId
                                if (deletedIds.contains(rawId.toString()) || deletedIds.contains(uniqueId.toString())) continue
                                val path = if (dataCol != -1) cursor.getString(dataCol) ?: "" else ""
                                if (isSystemOnlyVideo(path)) continue
                                val name = if (nameCol != -1) cursor.getString(nameCol) ?: "" else ""
                                var title = if (titleCol != -1) cursor.getString(titleCol) ?: "" else ""
                                if (title.isBlank() && name.isNotBlank()) title = name.substringBeforeLast(".")
                                if (title.isBlank() && path.isNotBlank()) title = path.substringAfterLast("/").substringBeforeLast(".")
                                if (title.isBlank()) title = "Video_$rawId"
                                val sizeBytes = if (sizeCol != -1) cursor.getLong(sizeCol).coerceAtLeast(0L) else 0L
                                val dateAdded = if (dateAddedCol != -1) cursor.getLong(dateAddedCol) else System.currentTimeMillis() / 1000
                                val contentUri = ContentUris.withAppendedId(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, rawId)
                                mediaStoreVideos.add(
                                    VideoItem(
                                        id = uniqueId,
                                        title = title,
                                        path = path.ifBlank { contentUri.toString() },
                                        uri = contentUri,
                                        durationMs = 0L,
                                        sizeBytes = sizeBytes,
                                        width = 1920,
                                        height = 1080,
                                        dateAdded = dateAdded
                                    )
                                )
                            } catch (_: Throwable) {}
                        }
                    }
                } catch (e: SecurityException) {
                    Log.w("VideoRepository", "Permission notice querying Files videos", e)
                } catch (e: Exception) {
                    Log.w("VideoRepository", "Failed querying Files videos", e)
                }

                // Combine with user custom/picked videos (skip only deleted or file:// missing entries)
                val customVideos = loadSavedCustomVideos().filter { item ->
                    !deletedIds.contains(item.id.toString()) &&
                        (item.uri.scheme != "file" || isVideoUriReadable(item.uri))
                }
                val allMap = linkedMapOf<String, VideoItem>()
                val seenPaths = mutableSetOf<String>()

                // Put custom videos first
                customVideos.forEach {
                    allMap[it.uri.toString()] = it
                    if (it.path.isNotBlank()) seenPaths.add(it.path)
                }
                // Then merge MediaStore videos (avoiding duplicate path or URI)
                mediaStoreVideos.forEach {
                    val uriKey = it.uri.toString()
                    if (!allMap.containsKey(uriKey) && (it.path.isBlank() || !seenPaths.contains(it.path))) {
                        allMap[uriKey] = it
                        if (it.path.isNotBlank()) seenPaths.add(it.path)
                    }
                }

                // Scan any SAF video folders previously authorized by the user (auto-discovers new videos on Android 13+)
                for (treeUriStr in getPersistedTreeUris()) {
                    runCatching {
                        scanSafTreeVideos(Uri.parse(treeUriStr), deletedIds, allMap)
                    }.onFailure {
                        Log.w("VideoRepository", "SAF folder scan skipped for $treeUriStr: ${it.message}")
                    }
                }

                // Direct storage folder scanning (bounded recursive) for accessible offline videos in subfolders
                val directDirs = listOfNotNull(
                    context.getExternalFilesDir(Environment.DIRECTORY_MOVIES),
                    File(context.filesDir, "videos"),
                    Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MOVIES),
                    Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS),
                    Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DCIM),
                    Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES),
                    File("/sdcard/Movies"),
                    File("/sdcard/Download"),
                    File("/sdcard/DCIM"),
                    File("/sdcard/Pictures"),
                    File("/sdcard/Videos"),
                    File("/sdcard/Video"),
                    File("/sdcard/WhatsApp/Media/WhatsApp Video"),
                    File("/sdcard/Android/media/com.whatsapp/WhatsApp/Media/WhatsApp Video"),
                    File("/storage/emulated/0/Movies"),
                    File("/storage/emulated/0/Download"),
                    File("/storage/emulated/0/DCIM"),
                    File("/storage/emulated/0/Pictures"),
                    File("/storage/emulated/0/Videos"),
                    File("/storage/emulated/0/Video"),
                    File("/storage/emulated/0/WhatsApp/Media/WhatsApp Video"),
                    File("/storage/emulated/0/Android/media/com.whatsapp/WhatsApp/Media/WhatsApp Video")
                ).distinctBy { runCatching { it.canonicalPath }.getOrDefault(it.absolutePath) }

                val visitedDirs = mutableSetOf<String>()
                fun scanDirectoryRecursive(dir: File, depth: Int) {
                    if (depth > 4) return
                    try {
                        if (!dir.exists() || !dir.isDirectory) return
                        val dirName = dir.name
                        if (dirName.startsWith(".")) return
                        if (depth > 0 && (dirName.equals("data", ignoreCase = true) || dirName.equals("obb", ignoreCase = true))) return
                        val canonical = runCatching { dir.canonicalPath }.getOrDefault(dir.absolutePath)
                        if (!visitedDirs.add(canonical)) return

                        val files = dir.listFiles() ?: return
                        for (file in files) {
                            if (file.isDirectory) {
                                scanDirectoryRecursive(file, depth + 1)
                            } else if (file.isFile && isVideoExtension(file.extension)) {
                                val uri = Uri.fromFile(file)
                                if (!allMap.containsKey(uri.toString()) && !seenPaths.contains(file.absolutePath)) {
                                    val item = extractVideoMetadata(
                                        uri = uri,
                                        customTitle = file.nameWithoutExtension,
                                        directFile = file,
                                        skipHeavyRetriever = true
                                    )
                                    if (!deletedIds.contains(item.id.toString())) {
                                        allMap[uri.toString()] = item
                                        seenPaths.add(file.absolutePath)
                                    }
                                }
                            }
                        }
                    } catch (e: Exception) {
                        Log.w("VideoRepository", "Direct folder scan notice for $dir: ${e.message}")
                    }
                }

                for (dir in directDirs) {
                    scanDirectoryRecursive(dir, 0)
                }

                purgeDemoVideos()

                val finalVideos = allMap.values
                    .filter { !isDemoVideo(it) }
                    .distinctBy { it.uri.toString() }
                    .distinctBy { it.id }
                    .sortedByDescending { it.dateAdded }

                _videos.value = finalVideos
                saveCachedDeviceVideos(finalVideos)
                lastSuccessfulScanTimeMs = System.currentTimeMillis()
            } finally {
                _isScanning.value = false
            }
        }
    }

    private fun isDemoVideo(item: VideoItem): Boolean {
        val titleLower = item.title.lowercase()
        val pathLower = item.path.lowercase()
        return titleLower.contains("sonance studio demo") ||
               titleLower.contains("synthwave neon soundstage") ||
               titleLower.contains("acoustic chill showcase") ||
               pathLower.contains("sonance_studio_demo") ||
               pathLower.contains("synthwave_neon_soundstage") ||
               pathLower.contains("acoustic_chill_showcase")
    }

    fun purgeDemoVideos() {
        try {
            val targetDir = context.getExternalFilesDir(Environment.DIRECTORY_MOVIES) ?: context.filesDir
            val demoFiles = listOf(
                File(targetDir, "Sonance_Studio_Demo.mp4"),
                File(targetDir, "Synthwave_Neon_Soundstage.mp4"),
                File(targetDir, "Acoustic_Chill_Showcase.mp4"),
                File(context.filesDir, "Sonance_Studio_Demo.mp4"),
                File(context.filesDir, "Synthwave_Neon_Soundstage.mp4"),
                File(context.filesDir, "Acoustic_Chill_Showcase.mp4"),
                File(context.filesDir, "videos/Sonance_Studio_Demo.mp4"),
                File(context.filesDir, "videos/Synthwave_Neon_Soundstage.mp4"),
                File(context.filesDir, "videos/Acoustic_Chill_Showcase.mp4")
            )
            demoFiles.forEach { file ->
                if (file.exists()) {
                    file.delete()
                }
            }
        } catch (_: Exception) {}
    }

    private fun isVideoExtension(ext: String): Boolean {
        val e = ext.lowercase()
        return e == "mp4" || e == "mkv" || e == "webm" || e == "3gp" ||
               e == "mov" || e == "m4v" || e == "ts" || e == "avi"
    }

    private fun restoreCachedAndCustomVideos() {
        val deletedIds = getDeletedVideoIds()
        val custom = loadVideoListFromPrefs(KEY_CUSTOM_VIDEOS)
        val cached = loadVideoListFromPrefs(KEY_CACHED_DEVICE_VIDEOS)
        val combined = (custom + cached)
            .filter { item ->
                !deletedIds.contains(item.id.toString()) &&
                    !isDemoVideo(item) &&
                    (item.uri.scheme != "file" || isVideoUriReadable(item.uri))
            }
            .distinctBy { it.uri.toString() }
            .distinctBy { it.id }
            .sortedByDescending { it.dateAdded }
        _videos.value = combined
    }

    private fun isVideoUriReadable(uri: Uri): Boolean {
        return try {
            when (uri.scheme) {
                "file" -> {
                    val p = uri.path ?: return false
                    File(p).exists()
                }
                "content" -> {
                    context.contentResolver.openAssetFileDescriptor(uri, "r")?.use { true } ?: false
                }
                else -> true
            }
        } catch (_: SecurityException) {
            false
        } catch (_: Throwable) {
            false
        }
    }

    private fun loadSavedCustomVideos(): List<VideoItem> = loadVideoListFromPrefs(KEY_CUSTOM_VIDEOS)

    private fun loadVideoListFromPrefs(key: String): List<VideoItem> {
        val raw = prefs.getString(key, null) ?: return emptyList()
        return decodeVideosJson(raw)
    }

    private fun saveCachedDeviceVideos(items: List<VideoItem>) {
        try {
            prefs.edit().putString(KEY_CACHED_DEVICE_VIDEOS, encodeVideosJson(items)).apply()
        } catch (e: Exception) {
            Log.e("VideoRepository", "Failed to cache device videos", e)
        }
    }

    private fun saveCustomVideos(items: List<VideoItem>) {
        try {
            prefs.edit().putString(KEY_CUSTOM_VIDEOS, encodeVideosJson(items)).apply()
        } catch (e: Exception) {
            Log.e("VideoRepository", "Failed to save custom videos", e)
        }
    }

    private fun removeCustomVideo(id: Long) {
        val list = loadSavedCustomVideos().filter { it.id != id }
        saveCustomVideos(list)
    }

    suspend fun addCustomVideo(uri: Uri, title: String = "") = withContext(Dispatchers.IO) {
        val newItem = extractVideoMetadata(uri, title)
        val updated = listOf(newItem) + loadSavedCustomVideos().filter { it.uri != uri }
        saveCustomVideos(updated)
        val merged = (updated + _videos.value)
            .distinctBy { it.uri.toString() }
            .distinctBy { it.id }
            .filter { !isDemoVideo(it) }
            .sortedByDescending { it.dateAdded }
        _videos.value = merged
    }

    suspend fun addCustomVideos(uris: List<Uri>) = withContext(Dispatchers.IO) {
        if (uris.isEmpty()) return@withContext
        val newItems = uris.map { extractVideoMetadata(it) }
        val existingCustom = loadSavedCustomVideos().filter { existing -> uris.none { it == existing.uri } }
        val updatedCustom = newItems + existingCustom
        saveCustomVideos(updatedCustom)
        val merged = (updatedCustom + _videos.value)
            .distinctBy { it.uri.toString() }
            .distinctBy { it.id }
            .filter { !isDemoVideo(it) }
            .sortedByDescending { it.dateAdded }
        _videos.value = merged
    }

    private fun getPersistedTreeUris(): Set<String> {
        return prefs.getStringSet(KEY_VIDEO_TREE_URIS, emptySet()) ?: emptySet()
    }

    fun hasPersistedVideoFolders(): Boolean = getPersistedTreeUris().isNotEmpty()

    suspend fun addVideoFolderTree(treeUri: Uri) = withContext(Dispatchers.IO) {
        val current = getPersistedTreeUris().toMutableSet()
        current.add(treeUri.toString())
        prefs.edit().putStringSet(KEY_VIDEO_TREE_URIS, current).apply()
        scanDeviceVideos()
    }

    private fun scanSafTreeVideos(
        treeUri: Uri,
        deletedIds: Set<String>,
        allMap: LinkedHashMap<String, VideoItem>
    ) {
        val rootDocId = DocumentsContract.getTreeDocumentId(treeUri)
        val visitedDocIds = mutableSetOf<String>()
        val folderDisplayPath = treeUri.lastPathSegment?.substringAfter(':', "")?.ifBlank { "Videos" } ?: "Videos"

        fun walkDocumentTree(parentDocId: String, currentFolderPath: String, depth: Int) {
            if (depth > 4 || !visitedDocIds.add(parentDocId)) return
            val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, parentDocId)
            val projection = arrayOf(
                DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                DocumentsContract.Document.COLUMN_MIME_TYPE,
                DocumentsContract.Document.COLUMN_SIZE,
                DocumentsContract.Document.COLUMN_LAST_MODIFIED
            )
            context.contentResolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
                val idCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
                val nameCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
                val mimeCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_MIME_TYPE)
                val sizeCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_SIZE)
                val modCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_LAST_MODIFIED)

                while (cursor.moveToNext()) {
                    val docId = if (idCol != -1) cursor.getString(idCol) else continue
                    val displayName = if (nameCol != -1) cursor.getString(nameCol) ?: "" else ""
                    if (displayName.startsWith(".")) continue
                    val mime = if (mimeCol != -1) cursor.getString(mimeCol) ?: "" else ""

                    if (mime == DocumentsContract.Document.MIME_TYPE_DIR) {
                        val subFolder = if (displayName.isNotBlank()) "$currentFolderPath/$displayName" else currentFolderPath
                        walkDocumentTree(docId, subFolder, depth + 1)
                    } else if (mime.startsWith("video/") || isVideoExtension(displayName.substringAfterLast('.', ""))) {
                        val docUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)
                        if (allMap.containsKey(docUri.toString())) continue

                        val stableId = kotlin.math.abs(docUri.toString().hashCode().toLong()) + SAF_URI_ID_OFFSET
                        if (deletedIds.contains(stableId.toString())) continue

                        val sizeBytes = if (sizeCol != -1) cursor.getLong(sizeCol).coerceAtLeast(0L) else 0L
                        val lastMod = if (modCol != -1) (cursor.getLong(modCol) / 1000L) else 0L
                        val title = displayName.substringBeforeLast('.').ifBlank { "Video" }

                        allMap[docUri.toString()] = VideoItem(
                            id = stableId,
                            title = title,
                            path = "$currentFolderPath/$displayName",
                            uri = docUri,
                            durationMs = 0L,
                            sizeBytes = sizeBytes,
                            width = 1280,
                            height = 720,
                            dateAdded = if (lastMod > 0L) lastMod else System.currentTimeMillis() / 1000L
                        )
                    }
                }
            }
        }

        walkDocumentTree(rootDocId, folderDisplayPath, 0)
    }

    companion object {
        private const val KEY_CUSTOM_VIDEOS = "custom_user_videos"
        private const val KEY_CACHED_DEVICE_VIDEOS = "cached_device_videos"
        private const val KEY_VIDEO_TREE_URIS = "saf_video_tree_uris"

        internal fun encodeVideosJson(items: List<VideoItem>): String {
            val array = JSONArray()
            items.forEach { v ->
                val obj = JSONObject().apply {
                    put("id", v.id)
                    put("title", v.title)
                    put("path", v.path)
                    put("uri", v.uri.toString())
                    put("durationMs", v.durationMs)
                    put("sizeBytes", v.sizeBytes)
                    put("width", v.width)
                    put("height", v.height)
                    put("dateAdded", v.dateAdded)
                }
                array.put(obj)
            }
            return array.toString()
        }

        internal fun decodeVideosJson(raw: String): List<VideoItem> {
            if (raw.isBlank()) return emptyList()
            val list = mutableListOf<VideoItem>()
            try {
                val array = JSONArray(raw)
                for (i in 0 until array.length()) {
                    val obj = array.getJSONObject(i)
                    val uriStr = obj.optString("uri", "")
                    if (uriStr.isBlank()) continue
                    list.add(
                        VideoItem(
                            id = obj.optLong("id", System.currentTimeMillis()),
                            title = obj.optString("title", "User Video"),
                            path = obj.optString("path", ""),
                            uri = Uri.parse(uriStr),
                            durationMs = obj.optLong("durationMs", 0L),
                            sizeBytes = obj.optLong("sizeBytes", 0L),
                            width = obj.optInt("width", 1920),
                            height = obj.optInt("height", 1080),
                            dateAdded = obj.optLong("dateAdded", System.currentTimeMillis() / 1000)
                        )
                    )
                }
            } catch (e: Exception) {
                Log.e("VideoRepository", "Failed to parse saved videos", e)
            }
            return list
        }
        const val DIRECT_FILE_ID_OFFSET = 1_000_000_000L
        const val CUSTOM_URI_ID_OFFSET = 2_000_000_000L
        const val SAF_URI_ID_OFFSET = 3_000_000_000L
        const val DOWNLOAD_ID_OFFSET = 10_000_000_000L
        const val FILES_ID_OFFSET = 20_000_000_000L
        const val VOLUME_ID_OFFSET = 30_000_000_000L

        @Volatile
        private var instance: VideoRepository? = null

        fun getInstance(context: Context): VideoRepository {
            return instance ?: synchronized(this) {
                instance ?: VideoRepository(context.applicationContext).also { instance = it }
            }
        }
    }
}
