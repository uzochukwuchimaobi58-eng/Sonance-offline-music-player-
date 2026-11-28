package com.sonance.musicplayer.util

import android.content.Context
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import android.util.LruCache
import com.sonance.musicplayer.model.Track
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.ByteBuffer
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Generates and caches normalized waveform bar amplitudes on a background thread (Dispatchers.IO)
 * using bounded memory buffers so scrolling/dragging stays smooth even on low-end devices.
 */
object AudioWaveformCache {

    private const val DEFAULT_BAR_COUNT = 60
    private val cache = LruCache<String, FloatArray>(24)

    fun getCached(track: Track, barCount: Int = DEFAULT_BAR_COUNT): FloatArray? {
        val key = "${track.id}|${track.url}|$barCount"
        return synchronized(cache) { cache.get(key) }
    }

    suspend fun getOrGenerateWaveform(
        context: Context,
        track: Track,
        barCount: Int = DEFAULT_BAR_COUNT
    ): FloatArray {
        val key = "${track.id}|${track.url}|$barCount"
        synchronized(cache) {
            cache.get(key)?.let { return it }
        }

        val generated = withContext(Dispatchers.IO) {
            extractFromMediaExtractor(context.applicationContext, track, barCount)
                ?: extractFromRawStream(context.applicationContext, track, barCount)
                ?: buildFallbackWaveform(track, barCount)
        }

        synchronized(cache) {
            cache.put(key, generated)
        }
        return generated
    }

    private fun extractFromMediaExtractor(
        context: Context,
        track: Track,
        barCount: Int
    ): FloatArray? {
        val source = track.url.ifBlank { return null }
        if (source.startsWith("http", ignoreCase = true)) return null

        val extractor = MediaExtractor()
        return try {
            when {
                source.startsWith("content://") -> extractor.setDataSource(context, Uri.parse(source), null)
                source.startsWith("file://") -> extractor.setDataSource(Uri.parse(source).path ?: return null)
                else -> {
                    val file = File(source)
                    if (!file.exists() || !file.canRead()) return null
                    extractor.setDataSource(file.absolutePath)
                }
            }

            var audioTrackIndex = -1
            var durationUs = 0L
            for (i in 0 until extractor.trackCount) {
                val format = extractor.getTrackFormat(i)
                val mime = format.getString(MediaFormat.KEY_MIME) ?: ""
                if (mime.startsWith("audio/")) {
                    audioTrackIndex = i
                    durationUs = if (format.containsKey(MediaFormat.KEY_DURATION)) {
                        format.getLong(MediaFormat.KEY_DURATION)
                    } else {
                        track.duration.coerceAtLeast(1L) * 1_000_000L
                    }
                    break
                }
            }

            if (audioTrackIndex < 0 || durationUs <= 0L) return null
            extractor.selectTrack(audioTrackIndex)

            val rawPeaks = FloatArray(barCount)
            val buffer = ByteBuffer.allocate(24 * 1024)
            var nonZeroBuckets = 0

            for (i in 0 until barCount) {
                val targetUs = ((i + 0.5f) / barCount * durationUs).toLong().coerceIn(0L, durationUs)
                extractor.seekTo(targetUs, MediaExtractor.SEEK_TO_CLOSEST_SYNC)

                var bucketAccum = 0.0
                var framesRead = 0
                while (framesRead < 3) {
                    buffer.clear()
                    val sampleSize = extractor.readSampleData(buffer, 0)
                    if (sampleSize <= 0) break

                    // Measure byte-level energy variance inside the compressed frame (fast & bounded)
                    var energy = 0.0
                    val step = (sampleSize / 48).coerceAtLeast(1)
                    var sampleCount = 0
                    var idx = 0
                    while (idx < sampleSize) {
                        val b = (buffer.get(idx).toInt() and 0xFF) - 128
                        energy += b * b
                        sampleCount++
                        idx += step
                    }
                    val rms = if (sampleCount > 0) sqrt(energy / sampleCount) else 0.0
                    bucketAccum += (rms * 0.7) + (sampleSize.coerceAtMost(8192) / 8192.0) * 32.0
                    framesRead++
                    if (!extractor.advance()) break
                }

                if (framesRead > 0) {
                    rawPeaks[i] = (bucketAccum / framesRead).toFloat()
                    if (rawPeaks[i] > 0f) nonZeroBuckets++
                }
            }

            if (nonZeroBuckets < barCount / 4) null else normalizeBars(rawPeaks)
        } catch (_: Throwable) {
            null
        } finally {
            try {
                extractor.release()
            } catch (_: Throwable) {}
        }
    }

    private fun extractFromRawStream(
        context: Context,
        track: Track,
        barCount: Int
    ): FloatArray? {
        val source = track.url.ifBlank { return null }
        if (source.startsWith("http", ignoreCase = true)) return null

        return try {
            val stream = when {
                source.startsWith("content://") -> context.contentResolver.openInputStream(Uri.parse(source))
                source.startsWith("file://") -> {
                    val f = File(Uri.parse(source).path ?: return null)
                    if (f.exists() && f.canRead()) f.inputStream() else null
                }
                else -> {
                    val f = File(source)
                    if (f.exists() && f.canRead()) f.inputStream() else null
                }
            } ?: return null

            stream.use { input ->
                val rawPeaks = FloatArray(barCount)
                val buf = ByteArray(4096)
                val totalApprox = input.available().coerceAtLeast(barCount * 4096)
                val chunkBytes = (totalApprox / barCount).coerceAtLeast(1024)

                for (i in 0 until barCount) {
                    val read = input.read(buf, 0, minOf(buf.size, chunkBytes))
                    if (read <= 0) break
                    var sum = 0L
                    var idx = 0
                    val step = (read / 64).coerceAtLeast(1)
                    var count = 0
                    while (idx < read) {
                        sum += abs(buf[idx].toInt())
                        count++
                        idx += step
                    }
                    rawPeaks[i] = if (count > 0) sum.toFloat() / count else 0f
                    val toSkip = (chunkBytes - read).toLong()
                    if (toSkip > 0) {
                        input.skip(toSkip)
                    }
                }
                normalizeBars(rawPeaks)
            }
        } catch (_: Throwable) {
            null
        }
    }

    private fun normalizeBars(raw: FloatArray): FloatArray {
        var minVal = Float.MAX_VALUE
        var maxVal = 0f
        for (v in raw) {
            if (v > 0f && v < minVal) minVal = v
            if (v > maxVal) maxVal = v
        }
        if (maxVal <= 0f) return FloatArray(raw.size) { 0.45f }
        if (minVal == Float.MAX_VALUE) minVal = 0f

        val span = (maxVal - minVal).coerceAtLeast(maxVal * 0.25f).coerceAtLeast(0.001f)
        return FloatArray(raw.size) { i ->
            val norm = ((raw[i] - minVal) / span).coerceIn(0f, 1f)
            (0.16f + norm * 0.84f).coerceIn(0.16f, 1.0f)
        }
    }

    private fun buildFallbackWaveform(track: Track, barCount: Int): FloatArray {
        val seed = (track.id.hashCode() xor track.title.hashCode()).toFloat()
        return FloatArray(barCount) { i ->
            val t = i.toFloat() / barCount
            val wave1 = abs(sin((t * 5.2f + seed * 0.001f) * PI.toFloat()))
            val wave2 = abs(sin((t * 13.7f + seed * 0.003f) * PI.toFloat()))
            val introOutroEnvelope = when {
                t < 0.08f -> 0.45f + (t / 0.08f) * 0.55f
                t > 0.90f -> 0.45f + ((1f - t) / 0.10f) * 0.55f
                else -> 1f
            }
            ((0.20f + (wave1 * 0.48f + wave2 * 0.32f) * 0.78f) * introOutroEnvelope).coerceIn(0.16f, 1.0f)
        }
    }
}
