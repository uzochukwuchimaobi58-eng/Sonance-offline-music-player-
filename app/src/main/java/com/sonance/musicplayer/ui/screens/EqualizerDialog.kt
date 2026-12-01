package com.sonance.musicplayer.ui.screens

import android.content.Context
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.widget.Toast
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.sonance.musicplayer.model.EqPreset
import com.sonance.musicplayer.model.EqualizerSettings
import com.sonance.musicplayer.model.ThemeConfig
import com.sonance.musicplayer.model.Track
import com.sonance.musicplayer.ui.components.AdMobBanner
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

@Serializable
private data class SavedCustomEqPreset(
    val id: String,
    val name: String,
    val bands: Map<Int, Int>
)

private data class TrackAudioSpec(
    val formatLabel: String,
    val isLossless: Boolean,
    val headline: String,
    val detailBadge: String
)

private object AudioSpecCache {
    private val cache = ConcurrentHashMap<String, TrackAudioSpec>()

    suspend fun resolve(context: Context, track: Track?): TrackAudioSpec {
        if (track == null) {
            return TrackAudioSpec(
                formatLabel = "AUDIO",
                isLossless = false,
                headline = "STUDIO EQ",
                detailBadge = "10-Band DSP | Soft Limiter"
            )
        }

        val cacheKey = "${track.id}:${track.url}"
        cache[cacheKey]?.let { return it }

        val computed = withContext(Dispatchers.IO) {
            probeTrackAudioSpec(context, track)
        }
        cache[cacheKey] = computed
        return computed
    }

    private fun probeTrackAudioSpec(context: Context, track: Track): TrackAudioSpec {
        var detectedMime: String? = null
        var sampleRateHz: Int? = null
        var bitrateBps: Int? = null
        var bitDepth: Int? = null

        val url = track.url
        val uri = try {
            if (url.startsWith("/")) Uri.fromFile(File(url)) else Uri.parse(url)
        } catch (_: Throwable) {
            null
        }

        // 1. Probe with MediaExtractor (real audio container / codec properties)
        if (uri != null && url.isNotBlank()) {
            val extractor = MediaExtractor()
            try {
                if (uri.scheme == "file" && !uri.path.isNullOrBlank()) {
                    extractor.setDataSource(uri.path!!)
                } else {
                    extractor.setDataSource(context, uri, null)
                }
                for (i in 0 until extractor.trackCount) {
                    val format = extractor.getTrackFormat(i)
                    val mime = format.getString(MediaFormat.KEY_MIME)
                    if (mime != null && mime.startsWith("audio/")) {
                        detectedMime = mime
                        if (format.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                            sampleRateHz = format.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                        }
                        if (format.containsKey(MediaFormat.KEY_BIT_RATE)) {
                            bitrateBps = format.getInteger(MediaFormat.KEY_BIT_RATE)
                        }
                        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.N &&
                            format.containsKey(MediaFormat.KEY_PCM_ENCODING)
                        ) {
                            bitDepth = when (format.getInteger(MediaFormat.KEY_PCM_ENCODING)) {
                                android.media.AudioFormat.ENCODING_PCM_8BIT -> 8
                                android.media.AudioFormat.ENCODING_PCM_16BIT -> 16
                                android.media.AudioFormat.ENCODING_PCM_24BIT_PACKED -> 24
                                android.media.AudioFormat.ENCODING_PCM_32BIT -> 32
                                android.media.AudioFormat.ENCODING_PCM_FLOAT -> 32
                                else -> null
                            }
                        }
                        break
                    }
                }
            } catch (_: Throwable) {
            } finally {
                try {
                    extractor.release()
                } catch (_: Throwable) {}
            }
        }

        // 2. Fallback to MediaMetadataRetriever for bitrate/sample rate if MediaExtractor missed them
        if (uri != null && url.isNotBlank() && (bitrateBps == null || sampleRateHz == null)) {
            val retriever = MediaMetadataRetriever()
            try {
                if (uri.scheme == "file" && !uri.path.isNullOrBlank()) {
                    retriever.setDataSource(uri.path!!)
                } else {
                    retriever.setDataSource(context, uri)
                }
                if (bitrateBps == null) {
                    bitrateBps = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_BITRATE)?.toIntOrNull()
                }
                if (sampleRateHz == null && android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) {
                    sampleRateHz = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_SAMPLERATE)?.toIntOrNull()
                }
                if (detectedMime.isNullOrBlank()) {
                    detectedMime = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_MIMETYPE)
                }
            } catch (_: Throwable) {
            } finally {
                try {
                    retriever.release()
                } catch (_: Throwable) {}
            }
        }

        // 3. Determine container/codec format label
        val ext = url.substringAfterLast('.', "").substringBefore('?').lowercase()
        val mimeLower = (detectedMime ?: "").lowercase()
        val formatLabel = when {
            mimeLower.contains("flac") || ext == "flac" -> "FLAC"
            mimeLower.contains("alac") || ext == "alac" -> "ALAC"
            mimeLower.contains("wav") || mimeLower.contains("raw") || ext == "wav" -> "WAV"
            mimeLower.contains("aiff") || ext == "aiff" || ext == "aif" -> "AIFF"
            mimeLower.contains("dsd") || ext == "dsf" || ext == "dff" -> "DSD"
            mimeLower.contains("mpeg") || ext == "mp3" -> "MP3"
            mimeLower.contains("mp4a") || mimeLower.contains("aac") || ext == "m4a" || ext == "aac" -> "AAC"
            mimeLower.contains("opus") || ext == "opus" -> "OPUS"
            mimeLower.contains("vorbis") || mimeLower.contains("ogg") || ext == "ogg" -> "OGG"
            mimeLower.contains("wma") || ext == "wma" -> "WMA"
            ext.isNotBlank() && ext.length <= 5 -> ext.uppercase()
            else -> "AUDIO"
        }

        val isLossless = formatLabel in setOf("FLAC", "ALAC", "WAV", "AIFF", "DSD")

        val formattedSampleRate = sampleRateHz?.takeIf { it > 0 }?.let { sr ->
            if (sr % 1000 == 0) "${sr / 1000} kHz" else String.format("%.1f kHz", sr / 1000.0)
        } ?: track.sampleRate.takeIf { it.isNotBlank() && it != "44.1 kHz" }

        val kbps = bitrateBps?.takeIf { it > 0 }?.let { it / 1000 }
        val formattedBitrate = when {
            kbps != null -> "$kbps kbps"
            track.bitrate.isNotBlank() && !isLossless -> track.bitrate
            else -> null
        }

        val parts = mutableListOf(formatLabel)
        if (isLossless) {
            if (bitDepth != null && formattedSampleRate != null) {
                parts.add("$bitDepth-bit / $formattedSampleRate")
            } else if (formattedSampleRate != null) {
                parts.add(formattedSampleRate)
            }
            if (formattedBitrate != null) {
                parts.add(formattedBitrate)
            }
        } else {
            if (formattedBitrate != null) parts.add(formattedBitrate)
            if (formattedSampleRate != null) parts.add(formattedSampleRate)
        }

        val headline = when {
            isLossless -> "LOSSLESS"
            (kbps != null && kbps >= 256) || (sampleRateHz != null && sampleRateHz >= 48000) -> "HD AUDIO"
            else -> "STUDIO EQ"
        }

        return TrackAudioSpec(
            formatLabel = formatLabel,
            isLossless = isLossless,
            headline = headline,
            detailBadge = parts.joinToString(" | ")
        )
    }
}

private val eqJson = Json { ignoreUnknownKeys = true }

private fun loadSavedCustomPresets(context: Context): List<SavedCustomEqPreset> {
    return try {
        val raw = context.getSharedPreferences("sonance_eq_presets", Context.MODE_PRIVATE)
            .getString("custom_presets_json", null) ?: return emptyList()
        eqJson.decodeFromString(ListSerializer(SavedCustomEqPreset.serializer()), raw)
    } catch (_: Throwable) {
        emptyList()
    }
}

private fun persistCustomPresets(context: Context, list: List<SavedCustomEqPreset>) {
    try {
        val raw = eqJson.encodeToString(ListSerializer(SavedCustomEqPreset.serializer()), list)
        context.getSharedPreferences("sonance_eq_presets", Context.MODE_PRIVATE)
            .edit()
            .putString("custom_presets_json", raw)
            .apply()
    } catch (_: Throwable) {}
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EqualizerDialog(
    isOpen: Boolean,
    onClose: () -> Unit,
    settings: EqualizerSettings,
    onApplySettings: (EqualizerSettings) -> Unit,
    theme: ThemeConfig,
    track: Track? = null,
    isPro: Boolean = false,
    admobEnabled: Boolean = true,
    onOpenProUpgrade: () -> Unit = {}
) {
    if (!isOpen) return

    val context = LocalContext.current
    var lastEqOffToastMs by remember { mutableLongStateOf(0L) }
    val promptTurnOnEq: () -> Unit = {
        val now = System.currentTimeMillis()
        if (now - lastEqOffToastMs > 1500L) {
            lastEqOffToastMs = now
            Toast.makeText(context, "Turn on EQ first", Toast.LENGTH_SHORT).show()
        }
    }

    val freqBands = remember {
        listOf(
            60 to "32",
            170 to "64",
            310 to "125",
            600 to "250",
            1000 to "500",
            3000 to "1k",
            6000 to "2k",
            12000 to "4k",
            14000 to "8k",
            16000 to "16k"
        )
    }

    var currentSettings by remember(settings) { mutableStateOf(settings) }
    val bandGains = remember {
        mutableStateMapOf<Int, Int>().apply {
            freqBands.forEach { (freq, _) ->
                put(freq, settings.bands[freq] ?: 0)
            }
        }
    }

    val presetGains = remember {
        mapOf(
            EqPreset.FLAT to listOf(0, 0, 0, 0, 0, 0, 0, 0, 0, 0),
            EqPreset.BASS_BOOST to listOf(8, 7, 5, 3, 1, 0, 0, 0, 0, 0),
            EqPreset.VOCAL_BOOSTER to listOf(-2, -1, 1, 4, 6, 6, 4, 2, 0, -1),
            EqPreset.ROCK to listOf(6, 4, 2, 0, -1, 1, 3, 5, 6, 7),
            EqPreset.ELECTRONIC to listOf(7, 6, 3, 0, -2, 2, 4, 5, 7, 8),
            EqPreset.JAZZ to listOf(3, 2, 1, 2, -1, -1, 0, 2, 4, 5),
            EqPreset.ACOUSTIC to listOf(4, 3, 2, 1, 2, 3, 4, 4, 3, 2),
            EqPreset.HIFI_MASTER to listOf(5, 4, 2, 1, 1, 2, 3, 5, 6, 7)
        )
    }

    var customPresets by remember { mutableStateOf(loadSavedCustomPresets(context)) }
    var activeCustomPresetId by remember { mutableStateOf<String?>(null) }
    var showSavePresetDialog by remember { mutableStateOf(false) }
    var newPresetName by remember { mutableStateOf("") }

    var audioSpec by remember {
        mutableStateOf(
            TrackAudioSpec(
                formatLabel = "AUDIO",
                isLossless = false,
                headline = if (track != null) "STUDIO EQ" else "EQUALIZER",
                detailBadge = track?.let { "${it.bitrate} | ${it.sampleRate}" } ?: "10-Band DSP | Soft Limiter"
            )
        )
    }

    LaunchedEffect(track?.id, track?.url) {
        audioSpec = AudioSpecCache.resolve(context, track)
    }

    // Keep band gains synchronized with preset changes without resetting user drags
    LaunchedEffect(settings.preset) {
        val gains = presetGains[settings.preset]
        if (gains != null) {
            activeCustomPresetId = null
            freqBands.forEachIndexed { idx, (freq, _) ->
                bandGains[freq] = gains.getOrElse(idx) { 0 }
            }
        } else {
            settings.bands.forEach { (f, g) -> bandGains[f] = g }
        }
    }

    val neonCyan = Color(0xFF00E5FF)
    val neonOrange = Color(0xFFFF9100)
    val losslessGreen = Color(0xFF10B981)
    val surfaceDark = Color(0xFF0B0F17)
    val cardDark = Color(0xFF111827)

    val badgeAccent = if (audioSpec.isLossless) losslessGreen else neonCyan
    val badgeText = if (audioSpec.isLossless) Color(0xFF34D399) else neonCyan

    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onClose,
        sheetState = sheetState,
        containerColor = surfaceDark,
        dragHandle = null,
        contentWindowInsets = { WindowInsets(0) },
        modifier = Modifier.testTag("equalizer_dialog")
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            val isCompactWidth = maxWidth < 360.dp
            val isCompactHeight = maxHeight < 700.dp
            val faderHeight = if (isCompactHeight) 104.dp else 124.dp
            val knobSize = if (isCompactWidth) 82.dp else 96.dp

        Column(
            modifier = Modifier
                .widthIn(max = 620.dp)
                .align(Alignment.Center)
                .fillMaxWidth()
        ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f, fill = false)
                .verticalScroll(rememberScrollState())
                .padding(start = if (isCompactWidth) 12.dp else 16.dp, end = if (isCompactWidth) 12.dp else 16.dp, top = 10.dp, bottom = 10.dp)
        ) {
            // Drag handle pill
            Box(
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
                    .width(36.dp)
                    .height(4.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(Color.White.copy(alpha = 0.22f))
            )

            Spacer(modifier = Modifier.height(10.dp))

            // TOP AUDIO HEADER (Safely padded below status bar, reads real audio format & bitrate)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(
                        Brush.linearGradient(
                            listOf(
                                Color(0xFF131D2D).copy(alpha = 0.9f),
                                Color(0xFF0A0F19).copy(alpha = 0.96f)
                            )
                        )
                    )
                    .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(14.dp))
                    .padding(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Album Art Card
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color(0xFF1E293B))
                        .border(1.dp, Color.White.copy(alpha = 0.15f), RoundedCornerShape(10.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    if (!track?.coverArt.isNullOrBlank()) {
                        AsyncImage(
                            model = Uri.parse(track?.coverArt),
                            contentDescription = "Album Art",
                            modifier = Modifier.fillMaxSize(),
                            contentScale = ContentScale.Crop
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Default.MusicNote,
                            contentDescription = "Audio track",
                            tint = neonCyan,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.width(10.dp))

                // Artist, Track and Real Audio Format Badge
                Column(modifier = Modifier.weight(1f)) {
                    val artistLabel = track?.artist?.takeIf { it.isNotBlank() && it != "<unknown>" } ?: "Unknown Artist"
                    val titleLabel = track?.title?.takeIf { it.isNotBlank() } ?: "No Track Selected"
                    Text(
                        text = "ARTIST: ${artistLabel.uppercase()} | ${titleLabel.uppercase()}",
                        color = Color(0xFF94A3B8),
                        fontSize = 9.5.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.4.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )

                    Spacer(modifier = Modifier.height(2.dp))

                    Text(
                        text = audioSpec.headline,
                        color = Color.White,
                        fontSize = 15.5.sp,
                        fontWeight = FontWeight.Black,
                        letterSpacing = 1.4.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )

                    Spacer(modifier = Modifier.height(3.dp))

                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = badgeAccent.copy(alpha = 0.14f),
                        border = androidx.compose.foundation.BorderStroke(1.dp, badgeAccent.copy(alpha = 0.65f)),
                        modifier = Modifier.testTag("eq_audio_format_badge")
                    ) {
                        Text(
                            text = audioSpec.detailBadge,
                            color = badgeText,
                            fontSize = 9.5.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.4.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.width(6.dp))

                // Power Toggle Button with clear "EQ ON/OFF" label (48dp touch target)
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .clickable {
                            val updated = currentSettings.copy(enabled = !currentSettings.enabled)
                            currentSettings = updated
                            onApplySettings(updated)
                        }
                        .padding(horizontal = 6.dp, vertical = 4.dp)
                        .testTag("btn_eq_power_toggle")
                ) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(
                                if (currentSettings.enabled) neonCyan.copy(alpha = 0.20f)
                                else Color.White.copy(alpha = 0.06f)
                            )
                            .border(
                                1.2.dp,
                                if (currentSettings.enabled) neonCyan else Color.White.copy(alpha = 0.2f),
                                CircleShape
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.PowerSettingsNew,
                            contentDescription = "EQ ON/OFF",
                            tint = if (currentSettings.enabled) neonCyan else Color(0xFF64748B),
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "EQ ON/OFF",
                        color = if (currentSettings.enabled) neonCyan else Color(0xFF94A3B8),
                        fontSize = 8.5.sp,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = 0.3.sp,
                        maxLines = 1,
                        softWrap = false
                    )
                }

                IconButton(
                    onClick = onClose,
                    modifier = Modifier.size(36.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Close Equalizer",
                        tint = Color.White.copy(alpha = 0.65f),
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // PRESETS ROW WITH EDGE FADE + "Save preset" BUTTON
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
                        .drawWithContent {
                            drawContent()
                            drawRect(
                                brush = Brush.horizontalGradient(
                                    0.0f to Color.Transparent,
                                    0.04f to Color.Black,
                                    0.92f to Color.Black,
                                    1.0f to Color.Transparent
                                ),
                                blendMode = BlendMode.DstIn
                            )
                        }
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Built-in Presets
                    EqPreset.entries.forEach { preset ->
                        val isSelected = activeCustomPresetId == null && currentSettings.preset == preset
                        Box(
                            modifier = Modifier
                                .heightIn(min = 34.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(
                                    if (isSelected) neonCyan.copy(alpha = 0.20f)
                                    else Color.White.copy(alpha = 0.05f)
                                )
                                .border(
                                    1.dp,
                                    if (isSelected) neonCyan else Color.White.copy(alpha = 0.12f),
                                    RoundedCornerShape(14.dp)
                                )
                                .clickable {
                                    if (!currentSettings.enabled) {
                                        promptTurnOnEq()
                                        return@clickable
                                    }
                                    activeCustomPresetId = null
                                    val gains = presetGains[preset]
                                    val newBands = if (gains != null) {
                                        freqBands.mapIndexed { idx, (freq, _) -> freq to gains[idx] }.toMap()
                                    } else {
                                        currentSettings.bands
                                    }
                                    bandGains.clear()
                                    bandGains.putAll(newBands)
                                    val updated = currentSettings.copy(preset = preset, bands = newBands)
                                    currentSettings = updated
                                    onApplySettings(updated)
                                }
                                .padding(horizontal = 11.dp, vertical = 6.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = preset.displayName,
                                color = if (isSelected) neonCyan else Color(0xFFCBD5E1),
                                fontSize = 11.sp,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }

                    // User Saved Custom Presets
                    customPresets.forEach { saved ->
                        val isSelected = activeCustomPresetId == saved.id
                        Row(
                            modifier = Modifier
                                .heightIn(min = 34.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(
                                    if (isSelected) neonOrange.copy(alpha = 0.20f)
                                    else Color.White.copy(alpha = 0.06f)
                                )
                                .border(
                                    1.dp,
                                    if (isSelected) neonOrange else Color.White.copy(alpha = 0.15f),
                                    RoundedCornerShape(14.dp)
                                )
                                .clickable {
                                    if (!currentSettings.enabled) {
                                        promptTurnOnEq()
                                        return@clickable
                                    }
                                    activeCustomPresetId = saved.id
                                    bandGains.clear()
                                    freqBands.forEach { (freq, _) ->
                                        bandGains[freq] = saved.bands[freq] ?: 0
                                    }
                                    val updated = currentSettings.copy(
                                        preset = EqPreset.CUSTOM,
                                        bands = bandGains.toMap()
                                    )
                                    currentSettings = updated
                                    onApplySettings(updated)
                                }
                                .padding(start = 10.dp, end = 6.dp, top = 5.dp, bottom = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = saved.name,
                                color = if (isSelected) neonOrange else Color(0xFFE2E8F0),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1
                            )
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Delete preset ${saved.name}",
                                tint = Color(0xFF94A3B8),
                                modifier = Modifier
                                    .size(14.dp)
                                    .clickable {
                                        val updatedList = customPresets.filterNot { it.id == saved.id }
                                        customPresets = updatedList
                                        persistCustomPresets(context, updatedList)
                                        if (activeCustomPresetId == saved.id) {
                                            activeCustomPresetId = null
                                        }
                                    }
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.width(8.dp))

                // Save Preset Button
                Surface(
                    onClick = {
                        if (!currentSettings.enabled) {
                            promptTurnOnEq()
                            return@Surface
                        }
                        newPresetName = "My EQ ${customPresets.size + 1}"
                        showSavePresetDialog = true
                    },
                    shape = RoundedCornerShape(14.dp),
                    color = neonCyan.copy(alpha = 0.15f),
                    border = androidx.compose.foundation.BorderStroke(1.dp, neonCyan.copy(alpha = 0.55f)),
                    modifier = Modifier.testTag("btn_save_eq_preset")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.BookmarkAdd,
                            contentDescription = null,
                            tint = neonCyan,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = "Save preset",
                            color = neonCyan,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // 10-BAND GRAPHIC EQUALIZER HEADER
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "FREQUENCY RESPONSE (-12dB to +12dB)",
                    color = Color(0xFF94A3B8),
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.6.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 8.dp)
                )

                Text(
                    text = "RESET FLAT",
                    color = neonCyan,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .clickable {
                            if (!currentSettings.enabled) {
                                promptTurnOnEq()
                                return@clickable
                            }
                            activeCustomPresetId = null
                            val flatBands = freqBands.associate { it.first to 0 }
                            bandGains.clear()
                            bandGains.putAll(flatBands)
                            val updated = currentSettings.copy(
                                preset = EqPreset.FLAT,
                                bands = flatBands
                            )
                            currentSettings = updated
                            onApplySettings(updated)
                        }
                        .padding(horizontal = 6.dp, vertical = 3.dp)
                )
            }

            Spacer(modifier = Modifier.height(6.dp))

            // FADERS CARD CONTAINER WITH CYAN DEFAULT / ORANGE MODIFIED & SMOOTH FREQUENCY CURVE
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                color = cardDark.copy(alpha = 0.88f),
                border = androidx.compose.foundation.BorderStroke(1.dp, Color.White.copy(alpha = 0.08f))
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 10.dp, horizontal = 4.dp)
                ) {
                    // Row 1: dB readouts aligned per band
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        freqBands.forEach { (freq, _) ->
                            val gain = bandGains[freq] ?: 0
                            val bandColor = if (gain != 0) neonOrange else neonCyan
                            Text(
                                text = if (gain > 0) "+$gain" else "$gain",
                                color = if (gain != 0 && currentSettings.enabled) bandColor else Color(0xFF64748B),
                                fontSize = 9.5.sp,
                                fontWeight = FontWeight.Black,
                                maxLines = 1,
                                textAlign = TextAlign.Center,
                                modifier = Modifier
                                    .weight(1f)
                                    .clickable {
                                        if (!currentSettings.enabled) {
                                            promptTurnOnEq()
                                            return@clickable
                                        }
                                        activeCustomPresetId = null
                                        val targetGain = if (gain != 0) 0 else 6
                                        bandGains[freq] = targetGain
                                        val updated = currentSettings.copy(
                                            preset = EqPreset.CUSTOM,
                                            bands = bandGains.toMap()
                                        )
                                        currentSettings = updated
                                        onApplySettings(updated)
                                    }
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(4.dp))

                    // Row 2: 10 Sliders + Smooth Frequency Response Curve Canvas Overlay
                    val thumbHeight = 13.dp
                    val curvePath = remember { Path() }
                    val fillPath = remember { Path() }
                    val gainSnapshot = freqBands.map { (freq, _) -> bandGains[freq] ?: 0 }

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(faderHeight)
                    ) {
                        // Smooth Frequency Response Curve across all 10 slider positions (lightweight single-pass Path)
                        Canvas(modifier = Modifier.matchParentSize()) {
                            val w = size.width
                            val h = size.height
                            val thumbHPx = thumbHeight.toPx()
                            val travel = (h - thumbHPx).coerceAtLeast(1f)
                            val zeroY = thumbHPx / 2f + 0.5f * travel

                            val count = gainSnapshot.size
                            if (count > 1) {
                                val bandStep = w / count.toFloat()
                                val pts = Array(count) { i ->
                                    val frac = ((gainSnapshot[i] + 12f) / 24f).coerceIn(0f, 1f)
                                    val x = (i + 0.5f) * bandStep
                                    val y = thumbHPx / 2f + (1f - frac) * travel
                                    Offset(x, y)
                                }

                                // Soft 0dB baseline
                                drawLine(
                                    color = Color.White.copy(alpha = 0.08f),
                                    start = Offset(pts.first().x, zeroY),
                                    end = Offset(pts.last().x, zeroY),
                                    strokeWidth = 1.dp.toPx()
                                )

                                curvePath.reset()
                                curvePath.moveTo(pts[0].x, pts[0].y)
                                for (i in 0 until pts.size - 1) {
                                    val p0 = pts[i]
                                    val p1 = pts[i + 1]
                                    val midX = (p0.x + p1.x) * 0.5f
                                    curvePath.cubicTo(midX, p0.y, midX, p1.y, p1.x, p1.y)
                                }

                                fillPath.reset()
                                fillPath.addPath(curvePath)
                                fillPath.lineTo(pts.last().x, zeroY)
                                fillPath.lineTo(pts.first().x, zeroY)
                                fillPath.close()

                                val anyModified = gainSnapshot.any { it != 0 }
                                val curveColor = when {
                                    !currentSettings.enabled -> Color(0xFF64748B)
                                    anyModified -> neonOrange
                                    else -> neonCyan
                                }

                                drawPath(
                                    path = fillPath,
                                    brush = Brush.verticalGradient(
                                        colors = listOf(
                                            curveColor.copy(alpha = if (currentSettings.enabled) 0.16f else 0.06f),
                                            Color.Transparent
                                        )
                                    )
                                )

                                drawPath(
                                    path = curvePath,
                                    color = curveColor.copy(alpha = if (currentSettings.enabled) 0.85f else 0.35f),
                                    style = Stroke(
                                        width = 2.dp.toPx(),
                                        cap = StrokeCap.Round,
                                        join = StrokeJoin.Round
                                    )
                                )
                            }
                        }

                        // 10 Faders (Cyan at 0 dB, Orange ONLY when changed from 0)
                        Row(
                            modifier = Modifier.fillMaxSize(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            freqBands.forEach { (freq, _) ->
                                key(freq) {
                                    val gain = bandGains[freq] ?: 0
                                    val bandColor = if (gain != 0) neonOrange else neonCyan

                                    NeonGlowingEqFader(
                                        gain = gain,
                                        faderHeight = faderHeight,
                                        thumbHeight = thumbHeight,
                                        onGainChange = { newVal ->
                                            if (!currentSettings.enabled) {
                                                promptTurnOnEq()
                                                return@NeonGlowingEqFader
                                            }
                                            activeCustomPresetId = null
                                            bandGains[freq] = newVal
                                            val updated = currentSettings.copy(
                                                preset = EqPreset.CUSTOM,
                                                bands = bandGains.toMap()
                                            )
                                            currentSettings = updated
                                            onApplySettings(updated)
                                        },
                                        onDisabledInteraction = promptTurnOnEq,
                                        enabled = currentSettings.enabled,
                                        neonColor = bandColor,
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("eq_fader_$freq")
                                    )
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(4.dp))

                    // Row 3: Frequency Labels aligned per band
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        freqBands.forEach { (freq, label) ->
                            val gain = bandGains[freq] ?: 0
                            Text(
                                text = label,
                                color = if (gain != 0 && currentSettings.enabled) neonOrange else Color(0xFF94A3B8),
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold,
                                textAlign = TextAlign.Center,
                                maxLines = 1,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // 2 STUDIO ROTARY KNOBS
            Text(
                text = "STUDIO ROTARY ENHANCERS",
                color = Color(0xFF94A3B8),
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.8.sp
            )

            Spacer(modifier = Modifier.height(8.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                MetallicStudioKnob(
                    title = "BASS BOOST",
                    value = currentSettings.bassBoost,
                    onValueChange = { newVal ->
                        if (!currentSettings.enabled) {
                            promptTurnOnEq()
                            return@MetallicStudioKnob
                        }
                        val updated = currentSettings.copy(bassBoost = newVal)
                        currentSettings = updated
                        onApplySettings(updated)
                    },
                    onDisabledInteraction = promptTurnOnEq,
                    accentColor = neonCyan,
                    enabled = currentSettings.enabled,
                    knobSize = knobSize,
                    modifier = Modifier.testTag("knob_bass_boost")
                )

                MetallicStudioKnob(
                    title = "3D SURROUND",
                    value = currentSettings.spatialReverb,
                    onValueChange = { newVal ->
                        if (!currentSettings.enabled) {
                            promptTurnOnEq()
                            return@MetallicStudioKnob
                        }
                        val updated = currentSettings.copy(spatialReverb = newVal)
                        currentSettings = updated
                        onApplySettings(updated)
                    },
                    onDisabledInteraction = promptTurnOnEq,
                    accentColor = neonCyan,
                    enabled = currentSettings.enabled,
                    knobSize = knobSize,
                    modifier = Modifier.testTag("knob_3d_surround")
                )
            }

            Spacer(modifier = Modifier.height(14.dp))

            Button(
                onClick = onClose,
                colors = ButtonDefaults.buttonColors(containerColor = neonCyan),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp),
                shape = RoundedCornerShape(14.dp)
            ) {
                Text(
                    text = "Done",
                    color = Color.Black,
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp
                )
            }

            Spacer(modifier = Modifier.height(8.dp))
        }

        AdMobBanner(
            isPro = isPro,
            admobEnabled = admobEnabled,
            onOpenProUpgrade = onOpenProUpgrade,
            theme = theme
        )
        }
        }
    }

    if (showSavePresetDialog) {
        AlertDialog(
            onDismissRequest = { showSavePresetDialog = false },
            containerColor = Color(0xFF141B29),
            title = {
                Text(
                    text = "Save Equalizer Preset",
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    fontSize = 17.sp
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Name this custom 10-band curve so you can recall it anytime.",
                        color = Color(0xFF94A3B8),
                        fontSize = 12.5.sp
                    )
                    OutlinedTextField(
                        value = newPresetName,
                        onValueChange = { newPresetName = it.take(24) },
                        singleLine = true,
                        placeholder = { Text("Preset name", color = Color(0xFF64748B)) },
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = neonCyan,
                            unfocusedBorderColor = Color.White.copy(alpha = 0.2f),
                            focusedTextColor = Color.White,
                            unfocusedTextColor = Color.White
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val trimmed = newPresetName.trim().ifBlank { "Custom ${customPresets.size + 1}" }
                        val saved = SavedCustomEqPreset(
                            id = "eq_${System.currentTimeMillis()}",
                            name = trimmed,
                            bands = bandGains.toMap()
                        )
                        val updatedList = listOf(saved) + customPresets.filterNot { it.name.equals(trimmed, ignoreCase = true) }
                        customPresets = updatedList
                        persistCustomPresets(context, updatedList)
                        activeCustomPresetId = saved.id
                        showSavePresetDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = neonCyan)
                ) {
                    Text("Save", color = Color.Black, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showSavePresetDialog = false }) {
                    Text("Cancel", color = Color(0xFF94A3B8))
                }
            }
        )
    }
}

/**
 * Lightweight Neon Equalizer Fader optimized for low-end phones:
 * - Instant snap() during drag, brief 140ms tween on preset selection
 * - Cyan at 0 dB, Orange when altered from 0
 */
@Composable
private fun NeonGlowingEqFader(
    gain: Int,
    faderHeight: androidx.compose.ui.unit.Dp,
    thumbHeight: androidx.compose.ui.unit.Dp,
    onGainChange: (Int) -> Unit,
    onDisabledInteraction: (() -> Unit)? = null,
    enabled: Boolean,
    neonColor: Color,
    modifier: Modifier = Modifier
) {
    val thumbWidth = 22.dp

    var isDraggingThis by remember { mutableStateOf(false) }
    val currentOnGainChange by rememberUpdatedState(onGainChange)
    val currentOnDisabled by rememberUpdatedState(onDisabledInteraction)
    val currentEnabled by rememberUpdatedState(enabled)

    val animatedGain by animateFloatAsState(
        targetValue = gain.toFloat(),
        animationSpec = if (isDraggingThis) snap() else tween(durationMillis = 140, easing = FastOutSlowInEasing),
        label = "neon_fader_anim"
    )

    Box(
        modifier = modifier
            .height(faderHeight)
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(pass = PointerEventPass.Main, requireUnconsumed = true)
                    val activePointerId = down.id
                    down.consume()
                    if (!currentEnabled) {
                        currentOnDisabled?.invoke()
                        while (true) {
                            val event = awaitPointerEvent(pass = PointerEventPass.Main)
                            val change = event.changes.firstOrNull { it.id == activePointerId } ?: break
                            if (!change.pressed) break
                            change.consume()
                        }
                        return@awaitEachGesture
                    }
                    isDraggingThis = true

                    val hPx = size.height.toFloat()
                    val thumbHPx = thumbHeight.toPx()
                    val travel = (hPx - thumbHPx).coerceAtLeast(1f)

                    val update = { yPos: Float ->
                        val clampedY = (yPos - thumbHPx / 2f).coerceIn(0f, travel)
                        val fraction = 1f - (clampedY / travel)
                        val newGain = ((fraction * 24f) - 12f).roundToInt().coerceIn(-12, 12)
                        currentOnGainChange(newGain)
                    }

                    update(down.position.y)

                    try {
                        while (true) {
                            val event = awaitPointerEvent(pass = PointerEventPass.Main)
                            val change = event.changes.firstOrNull { it.id == activePointerId } ?: break
                            if (!change.pressed) break
                            change.consume()
                            update(change.position.y)
                        }
                    } finally {
                        isDraggingThis = false
                    }
                }
            },
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val centerX = w / 2f
            val thumbHPx = thumbHeight.toPx()
            val thumbWPx = minOf(thumbWidth.toPx(), (w * 0.78f).coerceAtLeast(12.dp.toPx()))
            val travel = (h - thumbHPx).coerceAtLeast(1f)

            val fraction = ((animatedGain + 12f) / 24f).coerceIn(0f, 1f)
            val thumbCenterY = thumbHPx / 2f + (1f - fraction) * travel
            val centerY = h / 2f

            // 1. Dark Recessed Slot Channel Track
            val trackWidth = 4.dp.toPx()
            val trackCorner = 2.dp.toPx()
            drawRoundRect(
                color = Color(0xFF030712),
                topLeft = Offset(centerX - trackWidth / 2f, thumbHPx / 2f),
                size = Size(trackWidth, travel),
                cornerRadius = CornerRadius(trackCorner, trackCorner)
            )

            // 2. Active Rail (from thumb down to bottom)
            if (enabled) {
                val glowTop = thumbCenterY
                val glowBottom = h - thumbHPx / 2f
                if (glowBottom > glowTop) {
                    drawRoundRect(
                        color = neonColor.copy(alpha = 0.22f),
                        topLeft = Offset(centerX - 4.dp.toPx(), glowTop),
                        size = Size(8.dp.toPx(), (glowBottom - glowTop).coerceAtLeast(1f)),
                        cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
                    )
                    drawRoundRect(
                        color = neonColor,
                        topLeft = Offset(centerX - 1.5.dp.toPx(), glowTop),
                        size = Size(3.dp.toPx(), (glowBottom - glowTop).coerceAtLeast(1f)),
                        cornerRadius = CornerRadius(1.5.dp.toPx(), 1.5.dp.toPx())
                    )
                }
            }

            // 3. 0dB Center Reference Line
            drawLine(
                color = Color.White.copy(alpha = 0.18f),
                start = Offset(centerX - 10.dp.toPx(), centerY),
                end = Offset(centerX + 10.dp.toPx(), centerY),
                strokeWidth = 1.dp.toPx()
            )

            // 4. Pill Fader Cap
            val thumbTop = thumbCenterY - thumbHPx / 2f
            val thumbLeft = centerX - thumbWPx / 2f
            val thumbRadius = 6.dp.toPx()

            drawRoundRect(
                color = Color(0xFF1E293B),
                topLeft = Offset(thumbLeft, thumbTop),
                size = Size(thumbWPx, thumbHPx),
                cornerRadius = CornerRadius(thumbRadius, thumbRadius)
            )

            drawRoundRect(
                color = if (enabled) neonColor.copy(alpha = 0.75f) else Color.White.copy(alpha = 0.25f),
                topLeft = Offset(thumbLeft, thumbTop),
                size = Size(thumbWPx, thumbHPx),
                cornerRadius = CornerRadius(thumbRadius, thumbRadius),
                style = Stroke(width = 1.1.dp.toPx())
            )

            val slitWidth = 14.dp.toPx()
            val slitHeight = 2.6.dp.toPx()
            drawRoundRect(
                color = if (enabled) neonColor else Color(0xFF94A3B8),
                topLeft = Offset(centerX - slitWidth / 2f, thumbCenterY - slitHeight / 2f),
                size = Size(slitWidth, slitHeight),
                cornerRadius = CornerRadius(1.3.dp.toPx(), 1.3.dp.toPx())
            )
        }
    }
}

/**
 * Lightweight Brushed Metallic Rotary Knob
 */
@Composable
private fun MetallicStudioKnob(
    title: String,
    value: Int,
    onValueChange: (Int) -> Unit,
    accentColor: Color,
    enabled: Boolean,
    knobSize: Dp = 96.dp,
    onDisabledInteraction: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val currentValue by rememberUpdatedState(value)
    val currentOnValueChange by rememberUpdatedState(onValueChange)
    val currentOnDisabled by rememberUpdatedState(onDisabledInteraction)
    val currentEnabled by rememberUpdatedState(enabled)

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
    ) {
        Box(
            modifier = Modifier
                .size(knobSize)
                .pointerInput(Unit) {
                    awaitEachGesture {
                        val down = awaitFirstDown(pass = PointerEventPass.Main, requireUnconsumed = true)
                        val activePointerId = down.id
                        down.consume()
                        if (!currentEnabled) {
                            currentOnDisabled?.invoke()
                            while (true) {
                                val event = awaitPointerEvent(pass = PointerEventPass.Main)
                                val change = event.changes.firstOrNull { it.id == activePointerId } ?: break
                                if (!change.pressed) break
                                change.consume()
                            }
                            return@awaitEachGesture
                        }

                        val centerX = size.width / 2f
                        val centerY = size.height / 2f
                        val knobRadiusPx = (size.width / 2f - 4.dp.toPx()) * 0.72f
                        var lastPos = down.position
                        var accum = currentValue.toFloat()

                        while (true) {
                            val event = awaitPointerEvent(pass = PointerEventPass.Main)
                            val change = event.changes.firstOrNull { it.id == activePointerId } ?: break
                            if (!change.pressed) break
                            change.consume()

                            val currPos = change.position
                            val dy = currPos.y - lastPos.y
                            val dx = currPos.x - lastPos.x

                            val rx = currPos.x - centerX
                            val ry = currPos.y - centerY
                            val dist = kotlin.math.hypot(rx, ry)

                            val tangentialDelta = if (dist > 6f) {
                                (dx * (-ry / dist) + dy * (rx / dist))
                            } else 0f
                            val circularDelta = (tangentialDelta / (2 * Math.PI.toFloat() * dist.coerceAtLeast(knobRadiusPx * 0.5f))) * (360f / 270f) * 100f * 1.5f
                            val verticalScrollDelta = (-dy / (size.height * 1.4f)) * 100f

                            val delta = if (kotlin.math.abs(dy) > kotlin.math.abs(dx) * 1.25f && kotlin.math.abs(dy) >= 1.5f) {
                                verticalScrollDelta
                            } else if (kotlin.math.abs(circularDelta) >= 0.15f) {
                                circularDelta
                            } else {
                                verticalScrollDelta
                            }

                            accum = (accum + delta).coerceIn(0f, 100f)
                            currentOnValueChange(accum.roundToInt())
                            lastPos = currPos
                        }
                    }
                },
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val center = Offset(size.width / 2f, size.height / 2f)
                val outerRadius = size.width / 2f - 4.dp.toPx()
                val knobRadius = outerRadius * 0.72f

                val startAngle = 135f
                val sweepAngle = 270f
                val currentFraction = (currentValue / 100f).coerceIn(0f, 1f)

                drawArc(
                    color = Color.White.copy(alpha = 0.10f),
                    startAngle = startAngle,
                    sweepAngle = sweepAngle,
                    useCenter = false,
                    topLeft = Offset(center.x - outerRadius, center.y - outerRadius),
                    size = Size(outerRadius * 2, outerRadius * 2),
                    style = Stroke(width = 4.dp.toPx(), cap = StrokeCap.Round)
                )

                if (currentFraction > 0.005f && enabled) {
                    drawArc(
                        color = accentColor.copy(alpha = 0.25f),
                        startAngle = startAngle,
                        sweepAngle = sweepAngle * currentFraction,
                        useCenter = false,
                        topLeft = Offset(center.x - outerRadius, center.y - outerRadius),
                        size = Size(outerRadius * 2, outerRadius * 2),
                        style = Stroke(width = 7.dp.toPx(), cap = StrokeCap.Round)
                    )
                    drawArc(
                        color = accentColor,
                        startAngle = startAngle,
                        sweepAngle = sweepAngle * currentFraction,
                        useCenter = false,
                        topLeft = Offset(center.x - outerRadius, center.y - outerRadius),
                        size = Size(outerRadius * 2, outerRadius * 2),
                        style = Stroke(width = 4.dp.toPx(), cap = StrokeCap.Round)
                    )
                }

                val tickCount = 18
                for (i in 0..tickCount) {
                    val tAngle = startAngle + (i.toFloat() / tickCount) * sweepAngle
                    val tRad = Math.toRadians(tAngle.toDouble())
                    val r1 = outerRadius + 1.dp.toPx()
                    val r2 = outerRadius + 4.dp.toPx()
                    val p1 = Offset((center.x + r1 * cos(tRad)).toFloat(), (center.y + r1 * sin(tRad)).toFloat())
                    val p2 = Offset((center.x + r2 * cos(tRad)).toFloat(), (center.y + r2 * sin(tRad)).toFloat())
                    val isPastActive = (i.toFloat() / tickCount) <= currentFraction && enabled
                    drawLine(
                        color = if (isPastActive) accentColor.copy(alpha = 0.8f) else Color.White.copy(alpha = 0.15f),
                        start = p1,
                        end = p2,
                        strokeWidth = 1.2.dp.toPx()
                    )
                }

                drawCircle(
                    color = Color.Black.copy(alpha = 0.55f),
                    radius = knobRadius + 2.dp.toPx(),
                    center = center
                )

                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            Color(0xFF64748B),
                            Color(0xFF1E293B),
                            Color(0xFF0F172A)
                        ),
                        center = center,
                        radius = knobRadius
                    ),
                    radius = knobRadius,
                    center = center
                )

                drawCircle(
                    color = Color(0xFF94A3B8).copy(alpha = 0.55f),
                    radius = knobRadius,
                    center = center,
                    style = Stroke(width = 1.5.dp.toPx())
                )

                val pointerAngleDeg = startAngle + sweepAngle * currentFraction
                val pointerRad = Math.toRadians(pointerAngleDeg.toDouble())
                val n1 = knobRadius * 0.32f
                val n2 = knobRadius * 0.88f
                val notchStart = Offset((center.x + n1 * cos(pointerRad)).toFloat(), (center.y + n1 * sin(pointerRad)).toFloat())
                val notchEnd = Offset((center.x + n2 * cos(pointerRad)).toFloat(), (center.y + n2 * sin(pointerRad)).toFloat())

                drawLine(
                    color = if (enabled) accentColor else Color.White,
                    start = notchStart,
                    end = notchEnd,
                    strokeWidth = 2.6.dp.toPx(),
                    cap = StrokeCap.Round
                )

                drawCircle(
                    color = Color(0xFF0F172A),
                    radius = knobRadius * 0.22f,
                    center = center
                )
                drawCircle(
                    color = if (enabled) accentColor.copy(alpha = 0.6f) else Color.White.copy(alpha = 0.2f),
                    radius = knobRadius * 0.22f,
                    center = center,
                    style = Stroke(width = 1.dp.toPx())
                )
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        Text(
            text = title,
            color = Color.White,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.Black,
            letterSpacing = 0.9.sp,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis
        )

        Text(
            text = if (value == 0) "OFF" else if (value >= 100) "MAX" else "$value%",
            color = if (value > 0 && enabled) accentColor else Color(0xFF94A3B8),
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            softWrap = false
        )
    }
}
