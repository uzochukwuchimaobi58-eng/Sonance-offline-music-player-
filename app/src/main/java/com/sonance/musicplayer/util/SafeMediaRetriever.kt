package com.sonance.musicplayer.util

import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.withContext

/**
 * Safe, bounded wrapper around [MediaMetadataRetriever] to ensure native Stagefright resources
 * are always released synchronously in a `finally` block (preventing FinalizerWatchdogDaemon
 * TimeoutException crashes) and never overwhelm native decoder pools under fast scrolling.
 */
object SafeMediaRetriever {

    @OptIn(ExperimentalCoroutinesApi::class)
    val boundedDispatcher = Dispatchers.IO.limitedParallelism(2)

    inline fun <T> useRetriever(block: (MediaMetadataRetriever) -> T): T? {
        var retriever: MediaMetadataRetriever? = null
        return try {
            retriever = MediaMetadataRetriever()
            block(retriever)
        } catch (_: Throwable) {
            null
        } finally {
            closeQuietly(retriever)
        }
    }

    suspend fun <T> withBoundedRetriever(block: (MediaMetadataRetriever) -> T): T? =
        withContext(boundedDispatcher) {
            useRetriever(block)
        }

    fun setDataSourceSafely(
        retriever: MediaMetadataRetriever,
        context: Context,
        uri: Uri
    ): Boolean {
        return try {
            if (uri.scheme == "file") {
                val path = uri.path
                if (!path.isNullOrBlank()) {
                    retriever.setDataSource(path)
                    true
                } else {
                    false
                }
            } else {
                retriever.setDataSource(context, uri)
                true
            }
        } catch (_: Throwable) {
            false
        }
    }

    fun setDataSourceSafely(
        retriever: MediaMetadataRetriever,
        context: Context,
        source: String
    ): Boolean {
        if (source.isBlank()) return false
        return try {
            when {
                source.startsWith("content://") -> {
                    retriever.setDataSource(context, Uri.parse(source))
                    true
                }
                source.startsWith("file://") -> {
                    val path = Uri.parse(source).path ?: source.removePrefix("file://")
                    if (path.isNotBlank()) {
                        retriever.setDataSource(path)
                        true
                    } else false
                }
                source.startsWith("/") -> {
                    retriever.setDataSource(source)
                    true
                }
                else -> false
            }
        } catch (_: Throwable) {
            false
        }
    }

    fun closeQuietly(retriever: MediaMetadataRetriever?) {
        if (retriever == null) return
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                retriever.close()
            } else {
                retriever.release()
            }
        } catch (_: Throwable) {
            try {
                retriever.release()
            } catch (_: Throwable) {}
        }
    }
}
