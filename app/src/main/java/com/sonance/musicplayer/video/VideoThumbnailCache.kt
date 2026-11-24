package com.sonance.musicplayer.video

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.media.ThumbnailUtils
import android.os.Build
import android.provider.MediaStore
import android.util.LruCache
import android.util.Size
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

object VideoThumbnailCache {
    private val maxMemoryKb = (Runtime.getRuntime().maxMemory() / 1024).toInt()
    private val cacheSizeKb = (maxMemoryKb / 12).coerceIn(1024, 16384) // Cap at 16 MB max

    private val memoryCache: LruCache<Long, Bitmap> = object : LruCache<Long, Bitmap>(cacheSizeKb) {
        override fun sizeOf(key: Long, value: Bitmap): Int {
            return (value.byteCount / 1024).coerceAtLeast(1)
        }
    }

    fun get(id: Long): Bitmap? = memoryCache.get(id)

    fun put(id: Long, bitmap: Bitmap) {
        memoryCache.put(id, bitmap)
    }

    private fun downsampleIfNeeded(source: Bitmap, maxWidth: Int = 360, maxHeight: Int = 240): Bitmap {
        val w = source.width
        val h = source.height
        if (w <= maxWidth && h <= maxHeight) return source
        val scale = minOf(maxWidth.toFloat() / w, maxHeight.toFloat() / h)
        val targetW = (w * scale).toInt().coerceAtLeast(1)
        val targetH = (h * scale).toInt().coerceAtLeast(1)
        return try {
            val scaled = Bitmap.createScaledBitmap(source, targetW, targetH, true)
            if (scaled !== source && !source.isRecycled) {
                source.recycle()
            }
            scaled
        } catch (_: Throwable) {
            source
        }
    }

    suspend fun loadThumbnail(context: Context, video: VideoItem): Bitmap? = withContext(Dispatchers.IO) {
        get(video.id)?.let { return@withContext it }

        var bmp: Bitmap? = null

        // Strategy 1: Android Q+ ContentResolver loadThumbnail (uses Android OS pre-computed thumbnail cache)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            try {
                bmp = context.contentResolver.loadThumbnail(
                    video.uri,
                    Size(360, 240),
                    null
                )
            } catch (_: Throwable) {}
        }

        // Strategy 2: Pre-Q MediaStore query
        if (bmp == null) {
            try {
                @Suppress("DEPRECATION")
                bmp = MediaStore.Video.Thumbnails.getThumbnail(
                    context.contentResolver,
                    video.id,
                    MediaStore.Video.Thumbnails.MINI_KIND,
                    null
                )
            } catch (_: Throwable) {}
        }

        // Strategy 3: MediaMetadataRetriever
        if (bmp == null) {
            var retriever: MediaMetadataRetriever? = null
            try {
                retriever = MediaMetadataRetriever()
                if (video.path.startsWith("/") || video.path.startsWith("file://")) {
                    val cleanPath = video.path.removePrefix("file://")
                    retriever.setDataSource(cleanPath)
                    bmp = retriever.getFrameAtTime(1_000_000, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                } else if (video.uri.scheme == "content") {
                    retriever.setDataSource(context, video.uri)
                    bmp = retriever.getFrameAtTime(1_000_000, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                }
            } catch (_: Throwable) {
            } finally {
                try { retriever?.release() } catch (_: Throwable) {}
            }
        }

        // Strategy 4: Legacy ThumbnailUtils
        if (bmp == null && video.path.isNotBlank() && video.path.startsWith("/")) {
            try {
                @Suppress("DEPRECATION")
                bmp = ThumbnailUtils.createVideoThumbnail(
                    video.path,
                    MediaStore.Images.Thumbnails.MINI_KIND
                )
            } catch (_: Throwable) {}
        }

        val bounded = bmp?.let { downsampleIfNeeded(it) }
        if (bounded != null) {
            put(video.id, bounded)
        }

        bounded
    }
}
