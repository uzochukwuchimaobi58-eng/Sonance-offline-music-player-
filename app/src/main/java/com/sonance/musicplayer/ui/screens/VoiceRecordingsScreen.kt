package com.sonance.musicplayer.ui.screens

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Chat
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Equalizer
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.VoiceChat
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import com.sonance.musicplayer.data.VoiceRecordingItem
import com.sonance.musicplayer.data.VoiceRecordingsRepository
import com.sonance.musicplayer.model.ThemeConfig
import com.sonance.musicplayer.model.Track
import com.sonance.musicplayer.util.MusicFilter
import kotlinx.coroutines.launch
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class RecordingFilterTab(val label: String, val category: MusicFilter.VoiceRecordCategory?) {
    ALL("All", null),
    WHATSAPP("WhatsApp", MusicFilter.VoiceRecordCategory.WHATSAPP),
    CALL("Call Record", MusicFilter.VoiceRecordCategory.CALL),
    VOICE("Voice Record", MusicFilter.VoiceRecordCategory.VOICE),
    OTHER("Other", MusicFilter.VoiceRecordCategory.OTHER)
}

@Composable
fun VoiceRecordingsScreen(
    theme: ThemeConfig,
    currentTrackId: String?,
    isPlaying: Boolean,
    hasAudioPermission: Boolean,
    onRequestAudioPermission: () -> Unit,
    onPlayRecording: (Track, List<Track>) -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var recordings by remember { mutableStateOf<List<VoiceRecordingItem>>(emptyList()) }
    var isLoading by remember { mutableStateOf(true) }
    var selectedFilter by remember { mutableStateOf(RecordingFilterTab.ALL) }
    var isSearchOpen by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var pendingDelete by remember { mutableStateOf<VoiceRecordingItem?>(null) }

    BackHandler {
        if (isSearchOpen) {
            isSearchOpen = false
            searchQuery = ""
        } else {
            onBack()
        }
    }

    fun loadRecordings() {
        if (!hasAudioPermission) {
            isLoading = false
            recordings = emptyList()
            return
        }
        isLoading = true
        scope.launch {
            recordings = VoiceRecordingsRepository.scanRecordings(context)
            isLoading = false
        }
    }

    LaunchedEffect(hasAudioPermission) {
        loadRecordings()
    }

    val counts = remember(recordings) {
        mapOf(
            RecordingFilterTab.ALL to recordings.size,
            RecordingFilterTab.WHATSAPP to recordings.count { it.category == MusicFilter.VoiceRecordCategory.WHATSAPP },
            RecordingFilterTab.CALL to recordings.count { it.category == MusicFilter.VoiceRecordCategory.CALL },
            RecordingFilterTab.VOICE to recordings.count { it.category == MusicFilter.VoiceRecordCategory.VOICE },
            RecordingFilterTab.OTHER to recordings.count { it.category == MusicFilter.VoiceRecordCategory.OTHER }
        )
    }

    val filtered = remember(recordings, selectedFilter, searchQuery) {
        val byCat = if (selectedFilter.category == null) recordings
        else recordings.filter { it.category == selectedFilter.category }
        val q = searchQuery.trim().lowercase(Locale.ROOT)
        if (q.isEmpty()) byCat
        else byCat.filter {
            it.title.lowercase(Locale.ROOT).contains(q) ||
                it.folderName.lowercase(Locale.ROOT).contains(q) ||
                it.category.label.lowercase(Locale.ROOT).contains(q)
        }
    }

    val dateFormatter = remember { SimpleDateFormat("MMM d, yyyy • h:mm a", Locale.getDefault()) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(theme.bgCanvas)
            .statusBarsPadding()
            .navigationBarsPadding()
            .testTag("voice_recordings_screen")
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Top bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(theme.headerBg)
                    .padding(horizontal = 6.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = {
                        if (isSearchOpen) {
                            isSearchOpen = false
                            searchQuery = ""
                        } else {
                            onBack()
                        }
                    },
                    modifier = Modifier.testTag("btn_recordings_back")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Back",
                        tint = theme.textPrimary
                    )
                }

                if (isSearchOpen) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = { Text("Search recordings", color = theme.textSecondary, fontSize = 14.sp) },
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("input_search_recordings"),
                        trailingIcon = {
                            if (searchQuery.isNotEmpty()) {
                                IconButton(onClick = { searchQuery = "" }) {
                                    Icon(Icons.Default.Close, contentDescription = "Clear", tint = theme.textSecondary)
                                }
                            }
                        },
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = theme.textPrimary,
                            unfocusedTextColor = theme.textPrimary,
                            focusedBorderColor = theme.accentColor,
                            unfocusedBorderColor = theme.headerBorder
                        )
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(Color(0xFFEF4444).copy(alpha = 0.2f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Mic,
                            contentDescription = null,
                            tint = Color(0xFFF87171),
                            modifier = Modifier.size(19.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Voice Record",
                            color = theme.textPrimary,
                            fontSize = 17.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${recordings.size} ${if (recordings.size == 1) "recording" else "recordings"} only",
                            color = theme.textSecondary,
                            fontSize = 11.5.sp
                        )
                    }
                    IconButton(
                        onClick = { isSearchOpen = true },
                        modifier = Modifier.testTag("btn_recordings_search")
                    ) {
                        Icon(Icons.Default.Search, contentDescription = "Search recordings", tint = theme.textPrimary)
                    }
                    IconButton(
                        onClick = { loadRecordings() },
                        modifier = Modifier.testTag("btn_recordings_refresh")
                    ) {
                        Icon(Icons.Default.Refresh, contentDescription = "Rescan recordings", tint = theme.textPrimary)
                    }
                }
            }

            // Category Filter Chips
            LazyRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 10.dp),
                contentPadding = PaddingValues(horizontal = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(RecordingFilterTab.entries, key = { it.name }) { tab ->
                    val isSelected = selectedFilter == tab
                    val count = counts[tab] ?: 0
                    val accent = categoryAccentColor(tab.category, theme.accentColor)
                    Surface(
                        onClick = { selectedFilter = tab },
                        shape = RoundedCornerShape(20.dp),
                        color = if (isSelected) accent.copy(alpha = 0.24f) else Color.White.copy(alpha = 0.06f),
                        border = BorderStroke(
                            1.dp,
                            if (isSelected) accent else Color.White.copy(alpha = 0.14f)
                        ),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("rec_filter_${tab.name.lowercase()}")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = tab.label,
                                color = if (isSelected) theme.textPrimary else theme.textSecondary,
                                fontSize = 13.sp,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                            )
                            Text(
                                text = "$count",
                                color = if (isSelected) accent else theme.textSecondary.copy(alpha = 0.7f),
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }

            // Body
            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                when {
                    !hasAudioPermission -> {
                        RecordingsStatePanel(
                            title = "Allow Audio Access",
                            subtitle = "Grant audio permission so you can view your WhatsApp voice notes, call recordings, and voice memos here.",
                            theme = theme,
                            actionLabel = "Allow Access",
                            onAction = onRequestAudioPermission
                        )
                    }
                    isLoading -> {
                        Column(
                            modifier = Modifier.align(Alignment.Center),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            CircularProgressIndicator(color = theme.accentColor)
                            Text("Scanning recordings...", color = theme.textSecondary, fontSize = 13.sp)
                        }
                    }
                    filtered.isEmpty() -> {
                        RecordingsStatePanel(
                            title = "No recordings found",
                            subtitle = if (searchQuery.isNotBlank()) {
                                "No recordings matched \"$searchQuery\"."
                            } else {
                                "WhatsApp voice notes, phone call recordings, and voice recorder files will appear only here."
                            },
                            theme = theme,
                            actionLabel = "Rescan",
                            onAction = { loadRecordings() }
                        )
                    }
                    else -> {
                        val tracksList = remember(filtered) { filtered.map { it.toTrack() } }
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 12.dp),
                            contentPadding = PaddingValues(bottom = 24.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            items(
                                items = filtered,
                                key = { it.id },
                                contentType = { "recording_row" }
                            ) { item ->
                                val isCurrent = item.id == currentTrackId
                                val accent = categoryAccentColor(item.category, theme.accentColor)
                                val icon = when (item.category) {
                                    MusicFilter.VoiceRecordCategory.WHATSAPP -> Icons.Default.Chat
                                    MusicFilter.VoiceRecordCategory.CALL -> Icons.Default.Call
                                    MusicFilter.VoiceRecordCategory.VOICE -> Icons.Default.Mic
                                    MusicFilter.VoiceRecordCategory.OTHER -> Icons.Default.VoiceChat
                                }
                                Surface(
                                    onClick = {
                                        onPlayRecording(item.toTrack(), tracksList)
                                    },
                                    shape = RoundedCornerShape(12.dp),
                                    color = if (isCurrent) accent.copy(alpha = 0.16f) else theme.headerBg.copy(alpha = 0.72f),
                                    border = BorderStroke(
                                        1.dp,
                                        if (isCurrent) accent.copy(alpha = 0.7f) else Color.White.copy(alpha = 0.08f)
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("recording_item_${item.id}")
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(start = 12.dp, end = 4.dp, top = 10.dp, bottom = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(42.dp)
                                                .clip(CircleShape)
                                                .background(accent.copy(alpha = 0.2f)),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                imageVector = if (isCurrent && isPlaying) Icons.Default.Equalizer else icon,
                                                contentDescription = item.category.label,
                                                tint = accent,
                                                modifier = Modifier.size(21.dp)
                                            )
                                        }

                                        Spacer(modifier = Modifier.width(12.dp))

                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = item.title,
                                                color = if (isCurrent) accent else theme.textPrimary,
                                                fontSize = 14.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Spacer(modifier = Modifier.height(2.dp))
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                Text(
                                                    text = item.category.label,
                                                    color = accent,
                                                    fontSize = 11.sp,
                                                    fontWeight = FontWeight.Bold
                                                )
                                                if (item.durationSec > 0L) {
                                                    Text(
                                                        text = "• ${formatRecordingDuration(item.durationSec)}",
                                                        color = theme.textSecondary,
                                                        fontSize = 11.sp
                                                    )
                                                }
                                                val sz = VoiceRecordingItem.formatSize(item.sizeBytes)
                                                if (sz.isNotBlank()) {
                                                    Text(
                                                        text = "• $sz",
                                                        color = theme.textSecondary,
                                                        fontSize = 11.sp
                                                    )
                                                }
                                            }
                                            Text(
                                                text = "${item.folderName} • ${dateFormatter.format(Date(item.dateModifiedMs))}",
                                                color = theme.textSecondary.copy(alpha = 0.72f),
                                                fontSize = 10.5.sp,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }

                                        IconButton(
                                            onClick = { shareRecording(context, item) }
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Share,
                                                contentDescription = "Share recording",
                                                tint = theme.textSecondary,
                                                modifier = Modifier.size(19.dp)
                                            )
                                        }

                                        IconButton(
                                            onClick = { pendingDelete = item }
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.DeleteOutline,
                                                contentDescription = "Delete recording",
                                                tint = Color(0xFFF87171),
                                                modifier = Modifier.size(19.dp)
                                            )
                                        }

                                        Icon(
                                            imageVector = if (isCurrent && isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                                            contentDescription = null,
                                            tint = if (isCurrent) accent else theme.textSecondary,
                                            modifier = Modifier
                                                .padding(end = 6.dp)
                                                .size(20.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        pendingDelete?.let { item ->
            AlertDialog(
                onDismissRequest = { pendingDelete = null },
                containerColor = theme.sidebarBg,
                title = { Text("Delete recording?", color = theme.textPrimary, fontWeight = FontWeight.Bold) },
                text = {
                    Text(
                        "Remove \"${item.title}\" permanently from your device?",
                        color = theme.textSecondary
                    )
                },
                confirmButton = {
                    TextButton(
                        onClick = {
                            val ok = VoiceRecordingsRepository.deleteRecording(context, item)
                            if (ok) {
                                recordings = recordings.filterNot { it.id == item.id }
                                Toast.makeText(context, "Recording deleted", Toast.LENGTH_SHORT).show()
                            } else {
                                Toast.makeText(context, "Unable to delete this recording", Toast.LENGTH_SHORT).show()
                            }
                            pendingDelete = null
                        }
                    ) {
                        Text("Delete", color = Color(0xFFF87171), fontWeight = FontWeight.Bold)
                    }
                },
                dismissButton = {
                    TextButton(onClick = { pendingDelete = null }) {
                        Text("Cancel", color = theme.textSecondary)
                    }
                }
            )
        }
    }
}

@Composable
private fun RecordingsStatePanel(
    title: String,
    subtitle: String,
    theme: ThemeConfig,
    actionLabel: String,
    onAction: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = Icons.Default.Mic,
            contentDescription = null,
            tint = Color(0xFFF87171).copy(alpha = 0.65f),
            modifier = Modifier.size(52.dp)
        )
        Spacer(modifier = Modifier.height(12.dp))
        Text(
            text = title,
            color = theme.textPrimary,
            fontSize = 16.sp,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = subtitle,
            color = theme.textSecondary,
            fontSize = 13.sp,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(16.dp))
        Button(
            onClick = onAction,
            colors = ButtonDefaults.buttonColors(containerColor = theme.accentColor),
            modifier = Modifier.heightIn(min = 48.dp)
        ) {
            Text(actionLabel, color = Color.Black, fontWeight = FontWeight.Bold)
        }
    }
}

private fun categoryAccentColor(category: MusicFilter.VoiceRecordCategory?, defaultAccent: Color): Color {
    return when (category) {
        null -> defaultAccent
        MusicFilter.VoiceRecordCategory.WHATSAPP -> Color(0xFF22C55E)
        MusicFilter.VoiceRecordCategory.CALL -> Color(0xFF38BDF8)
        MusicFilter.VoiceRecordCategory.VOICE -> Color(0xFFF87171)
        MusicFilter.VoiceRecordCategory.OTHER -> Color(0xFFC084FC)
    }
}

private fun formatRecordingDuration(seconds: Long): String {
    val hrs = seconds / 3600
    val mins = (seconds % 3600) / 60
    val secs = seconds % 60
    return if (hrs > 0) {
        String.format(Locale.ROOT, "%d:%02d:%02d", hrs, mins, secs)
    } else {
        String.format(Locale.ROOT, "%d:%02d", mins, secs)
    }
}

private fun shareRecording(context: Context, item: VoiceRecordingItem) {
    try {
        val shareUri: Uri = when {
            item.uri.startsWith("content://") -> Uri.parse(item.uri)
            item.path.isNotBlank() -> {
                val f = File(item.path)
                if (f.exists()) FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", f)
                else Uri.parse(item.uri)
            }
            else -> Uri.parse(item.uri)
        }
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "audio/*"
            putExtra(Intent.EXTRA_STREAM, shareUri)
            putExtra(Intent.EXTRA_SUBJECT, item.title)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, "Share recording"))
    } catch (_: Throwable) {
        Toast.makeText(context, "Unable to share recording", Toast.LENGTH_SHORT).show()
    }
}
