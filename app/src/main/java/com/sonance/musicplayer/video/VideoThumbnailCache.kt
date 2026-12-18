package com.sonance.musicplayer.video

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.media.ThumbnailUtils
import android.os.Build
import android.provider.MediaStore
import android.util.LruCache
import android.util.Size
import com.sonance.musicplayer.util.SafeMediaRetriever
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.withContext
import java.util.Collections
import java.util.concurrent.ConcurrentHashMap

object VideoThumbnailCache {
    private val maxMemoryKb = (Runtime.getRuntime().maxMemory() / 1024).toInt()
    private val cacheSizeKb = (maxMemoryKb / 12).coerceIn(1024, 16384) // Cap at 16 MB max

    private val memoryCache: LruCache<Long, Bitmap> = object : LruCache<Long, Bitmap>(cacheSizeKb) {
        override fun sizeOf(key: Long, value: Bitmap): Int {
            return (value.byteCount / 1024).coerceAtLeast(1)
        }
    }

    private val failedIds: MutableSet<Long> = Collections.synchronizedSet(
        Collections.newSetFromMap(object : LinkedHashMap<Long, Boolean>(128, 0.75f, true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Long, Boolean>?): Boolean = size > 256
        })
    )

    private val inFlightRequests = ConcurrentHashMap<Long, CompletableDeferred<Bitmap?>>()

    fun get(id: Long): Bitmap? = memoryCache.get(id)

    fun put(id: Long, bitmap: Bitmap) {
        failedIds.remove(id)
        memoryCache.put(id, bitmap)
    }

    private fun downsampleIfNeeded(source: Bitmap, maxWidth: Int = 360, maxHeight: Int = 240): Bitmap? {
        if (source.isRecycled || source.width <= 0 || source.height <= 0) return null
        val safeSource = try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && source.config == Bitmap.Config.HARDWARE) {
                source.copy(Bitmap.Config.ARGB_8888, false) ?: source
            } else {
                source
            }
        } catch (_: Throwable) {
            source
        }
        val w = safeSource.width
        val h = safeSource.height
        if (w <= maxWidth && h <= maxHeight) return safeSource
        val scale = minOf(maxWidth.toFloat() / w, maxHeight.toFloat() / h)
        val targetW = (w * scale).toInt().coerceAtLeast(1)
        val targetH = (h * scale).toInt().coerceAtLeast(1)
        return try {
            val scaled = Bitmap.createScaledBitmap(safeSource, targetW, targetH, true)
            if (scaled !== safeSource && !safeSource.isRecycled) {
                safeSource.recycle()
            }
            if (safeSource !== source && !source.isRecycled) {
                source.recycle()
            }
            scaled
        } catch (_: Throwable) {
            safeSource
        }
    }

    suspend fun loadThumbnail(context: Context, video: VideoItem): Bitmap? = withContext(SafeMediaRetriever.boundedDispatcher) {
        get(video.id)?.let { return@withContext it }
        if (failedIds.contains(video.id)) return@withContext null

        val existingDeferred = inFlightRequests[video.id]
        if (existingDeferred != null) {
            return@withContext existingDeferred.await()
        }

        val deferred = CompletableDeferred<Bitmap?>()
        val raced = inFlightRequests.putIfAbsent(video.id, deferred)
        if (raced != null) {
            return@withContext raced.await()
        }

        try {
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

            // Strategy 3: Bounded SafeMediaRetriever (guaranteed close/release)
            if (bmp == null) {
                bmp = SafeMediaRetriever.useRetriever { retriever ->
                    val ok = if (video.path.startsWith("/") || video.path.startsWith("file://")) {
                        val cleanPath = video.path.removePrefix("file://")
                        SafeMediaRetriever.setDataSourceSafely(retriever, context, cleanPath)
                    } else if (video.uri.scheme == "content") {
                        SafeMediaRetriever.setDataSourceSafely(retriever, context, video.uri)
                    } else {
                        false
                    }
                    if (ok) {
                        retriever.getFrameAtTime(1_000_000, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                    } else null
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
            } else {
                failedIds.add(video.id)
            }
            deferred.complete(bounded)
            bounded
        } catch (t: Throwable) {
            deferred.complete(null)
            null
        } finally {
            inFlightRequests.remove(video.id, deferred)
        }
    }
}
