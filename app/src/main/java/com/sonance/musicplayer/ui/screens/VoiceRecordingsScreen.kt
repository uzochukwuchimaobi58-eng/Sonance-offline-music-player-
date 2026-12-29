package com.sonance.musicplayer.ui.screens

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.Equalizer
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.VoiceChat
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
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

private data class PendingConsentDelete(
    val requestedIds: Set<String>,
    val remainingQueue: List<VoiceRecordingItem>,
    val isSystemAutoDelete: Boolean
)

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun VoiceRecordingsScreen(
    theme: ThemeConfig,
    currentTrackId: String?,
    isPlaying: Boolean,
    hasAudioPermission: Boolean,
    onRequestAudioPermission: () -> Unit,
    onPlayRecording: (Track, List<Track>) -> Unit,
    onDeletedRecordingIds: (Set<String>) -> Unit = {},
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()

    var recordings by remember { mutableStateOf<List<VoiceRecordingItem>>(emptyList()) }
    var isLoading by remember { mutableStateOf(true) }
    var isDeleting by remember { mutableStateOf(false) }
    var selectedFilter by remember { mutableStateOf(RecordingFilterTab.ALL) }
    var isSearchOpen by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }

    // Long-press multi-selection state
    var selectedIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    val isSelectionMode = selectedIds.isNotEmpty()

    // In-app delete confirmation (used on API < 30; API 30+ uses native system delete dialog directly)
    var confirmDeleteItems by remember { mutableStateOf<List<VoiceRecordingItem>?>(null) }

    // Pending Scoped Storage consent flow (API 29 / API 30+)
    var pendingConsent by remember { mutableStateOf<PendingConsentDelete?>(null) }

    fun applyDeletedIds(ids: Set<String>, showToast: Boolean = true) {
        if (ids.isEmpty()) return
        recordings = recordings.filterNot { it.id in ids }
        selectedIds = selectedIds - ids
        onDeletedRecordingIds(ids)
        if (showToast) {
            val count = ids.size
            val msg = if (count == 1) "Recording deleted" else "Deleted $count recordings"
            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
        }
    }

    lateinit var runDeleteFlow: (List<VoiceRecordingItem>) -> Unit

    val deleteConsentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        val pending = pendingConsent
        pendingConsent = null
        if (pending == null) {
            isDeleting = false
            return@rememberLauncherForActivityResult
        }

        if (result.resultCode == Activity.RESULT_OK) {
            if (pending.isSystemAutoDelete) {
                // API 30+ MediaStore.createDeleteRequest already deleted the files natively
                applyDeletedIds(pending.requestedIds, showToast = true)
                isDeleting = false
            } else {
                // API 29 RecoverableSecurityException grants temporary permission; perform delete now
                scope.launch {
                    val itemMap = recordings.associateBy { it.id }
                    val deletedNow = linkedSetOf<String>()
                    for (id in pending.requestedIds) {
                        val item = itemMap[id] ?: continue
                        if (VoiceRecordingsRepository.deleteSingleDirectAfterConsent(context, item)) {
                            deletedNow.add(id)
                        }
                    }
                    if (deletedNow.isNotEmpty()) {
                        applyDeletedIds(deletedNow, showToast = pending.remainingQueue.isEmpty())
                    }
                    if (pending.remainingQueue.isNotEmpty()) {
                        runDeleteFlow(pending.remainingQueue)
                    } else {
                        isDeleting = false
                        if (deletedNow.isEmpty()) {
                            Toast.makeText(context, "Unable to delete this recording", Toast.LENGTH_SHORT).show()
                        }
                    }
                }
            }
        } else {
            isDeleting = false
            Toast.makeText(context, "Delete cancelled", Toast.LENGTH_SHORT).show()
        }
    }

    runDeleteFlow = { itemsToDelete ->
        if (itemsToDelete.isEmpty()) {
            isDeleting = false
        } else {
            isDeleting = true
            scope.launch {
                when (val outcome = VoiceRecordingsRepository.deleteRecordings(context, itemsToDelete)) {
                    is VoiceRecordingsRepository.DeleteRecordingsResult.Deleted -> {
                        applyDeletedIds(outcome.deletedIds, showToast = true)
                        isDeleting = false
                    }
                    is VoiceRecordingsRepository.DeleteRecordingsResult.NeedsConfirmation -> {
                        if (outcome.alreadyDeletedIds.isNotEmpty()) {
                            applyDeletedIds(outcome.alreadyDeletedIds, showToast = false)
                        }
                        val handled = outcome.alreadyDeletedIds + outcome.requestedIds
                        val remaining = if (outcome.isSystemAutoDelete) {
                            emptyList()
                        } else {
                            itemsToDelete.filterNot { it.id in handled }
                        }
                        pendingConsent = PendingConsentDelete(
                            requestedIds = outcome.requestedIds,
                            remainingQueue = remaining,
                            isSystemAutoDelete = outcome.isSystemAutoDelete
                        )
                        try {
                            deleteConsentLauncher.launch(
                                IntentSenderRequest.Builder(outcome.intentSender).build()
                            )
                        } catch (_: Throwable) {
                            pendingConsent = null
                            isDeleting = false
                            Toast.makeText(context, "Unable to open delete confirmation", Toast.LENGTH_SHORT).show()
                        }
                    }
                    is VoiceRecordingsRepository.DeleteRecordingsResult.Failed -> {
                        if (outcome.alreadyDeletedIds.isNotEmpty()) {
                            applyDeletedIds(outcome.alreadyDeletedIds, showToast = true)
                        } else {
                            Toast.makeText(context, outcome.message, Toast.LENGTH_SHORT).show()
                        }
                        isDeleting = false
                    }
                }
            }
        }
    }

    fun requestDelete(itemsToDelete: List<VoiceRecordingItem>) {
        if (itemsToDelete.isEmpty() || isDeleting) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            // Android 11+ shows the native system confirmation sheet directly — avoid double prompt
            runDeleteFlow(itemsToDelete)
        } else {
            confirmDeleteItems = itemsToDelete
        }
    }

    BackHandler {
        when {
            isSelectionMode -> selectedIds = emptySet()
            isSearchOpen -> {
                isSearchOpen = false
                searchQuery = ""
            }
            else -> onBack()
        }
    }

    fun loadRecordings() {
        if (!hasAudioPermission) {
            isLoading = false
            recordings = emptyList()
            selectedIds = emptySet()
            return
        }
        isLoading = true
        scope.launch {
            val scanned = VoiceRecordingsRepository.scanRecordings(context)
            recordings = scanned
            val validIds = scanned.mapTo(HashSet()) { it.id }
            selectedIds = selectedIds.intersect(validIds)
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

    val allVisibleSelected = filtered.isNotEmpty() && filtered.all { it.id in selectedIds }
    val selectedItems = remember(recordings, selectedIds) {
        recordings.filter { it.id in selectedIds }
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
            // Top bar (switches to multi-select header when user long-presses a recording)
            if (isSelectionMode) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(theme.headerBg)
                        .padding(horizontal = 6.dp, vertical = 6.dp)
                        .testTag("recordings_selection_topbar"),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = { selectedIds = emptySet() },
                        modifier = Modifier.testTag("btn_recordings_exit_select")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Exit selection",
                            tint = theme.textPrimary
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "${selectedIds.size} selected",
                            color = theme.textPrimary,
                            fontSize = 17.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "of ${filtered.size} shown",
                            color = theme.textSecondary,
                            fontSize = 11.5.sp
                        )
                    }
                    Surface(
                        onClick = {
                            selectedIds = if (allVisibleSelected) {
                                selectedIds - filtered.mapTo(HashSet()) { it.id }
                            } else {
                                selectedIds + filtered.mapTo(HashSet()) { it.id }
                            }
                        },
                        shape = RoundedCornerShape(18.dp),
                        color = theme.accentColor.copy(alpha = 0.2f),
                        border = BorderStroke(1.dp, theme.accentColor.copy(alpha = 0.6f)),
                        modifier = Modifier
                            .padding(end = 6.dp)
                            .heightIn(min = 48.dp)
                            .testTag("btn_recordings_mark_all")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(
                                imageVector = if (allVisibleSelected) Icons.Default.DoneAll else Icons.Default.SelectAll,
                                contentDescription = if (allVisibleSelected) "Unmark all" else "Mark all",
                                tint = theme.accentColor,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = if (allVisibleSelected) "Unmark" else "Mark All",
                                color = theme.textPrimary,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            } else {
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
                                text = "${recordings.size} ${if (recordings.size == 1) "recording" else "recordings"} only • Hold to select",
                                color = theme.textSecondary,
                                fontSize = 11.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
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
                            contentPadding = PaddingValues(bottom = if (isSelectionMode) 96.dp else 24.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            items(
                                items = filtered,
                                key = { it.id },
                                contentType = { "recording_row" }
                            ) { item ->
                                val isCurrent = item.id == currentTrackId
                                val isMarked = item.id in selectedIds
                                val accent = categoryAccentColor(item.category, theme.accentColor)
                                val icon = when (item.category) {
                                    MusicFilter.VoiceRecordCategory.WHATSAPP -> Icons.Default.Chat
                                    MusicFilter.VoiceRecordCategory.CALL -> Icons.Default.Call
                                    MusicFilter.VoiceRecordCategory.VOICE -> Icons.Default.Mic
                                    MusicFilter.VoiceRecordCategory.OTHER -> Icons.Default.VoiceChat
                                }
                                val borderColor = when {
                                    isMarked -> theme.accentColor
                                    isCurrent -> accent.copy(alpha = 0.7f)
                                    else -> Color.White.copy(alpha = 0.08f)
                                }
                                val bgColor = when {
                                    isMarked -> theme.accentColor.copy(alpha = 0.22f)
                                    isCurrent -> accent.copy(alpha = 0.16f)
                                    else -> theme.headerBg.copy(alpha = 0.72f)
                                }
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = bgColor,
                                    border = BorderStroke(if (isMarked) 1.5.dp else 1.dp, borderColor),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .combinedClickable(
                                            onClick = {
                                                if (isSelectionMode) {
                                                    selectedIds = if (isMarked) selectedIds - item.id else selectedIds + item.id
                                                } else {
                                                    onPlayRecording(item.toTrack(), tracksList)
                                                }
                                            },
                                            onLongClick = {
                                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                selectedIds = if (isMarked) selectedIds - item.id else selectedIds + item.id
                                            }
                                        )
                                        .testTag("recording_item_${item.id}")
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(start = 12.dp, end = if (isSelectionMode) 12.dp else 4.dp, top = 10.dp, bottom = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        if (isSelectionMode) {
                                            Box(
                                                modifier = Modifier
                                                    .size(42.dp)
                                                    .clip(CircleShape)
                                                    .background(
                                                        if (isMarked) theme.accentColor else Color.White.copy(alpha = 0.08f)
                                                    )
                                                    .border(
                                                        1.5.dp,
                                                        if (isMarked) theme.accentColor else Color.White.copy(alpha = 0.45f),
                                                        CircleShape
                                                    ),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                if (isMarked) {
                                                    Icon(
                                                        imageVector = Icons.Default.Check,
                                                        contentDescription = "Selected",
                                                        tint = Color.Black,
                                                        modifier = Modifier.size(22.dp)
                                                    )
                                                }
                                            }
                                        } else {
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

                                        if (!isSelectionMode) {
                                            IconButton(
                                                onClick = { shareRecordings(context, listOf(item)) }
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Default.Share,
                                                    contentDescription = "Share recording",
                                                    tint = theme.textSecondary,
                                                    modifier = Modifier.size(19.dp)
                                                )
                                            }

                                            IconButton(
                                                onClick = { requestDelete(listOf(item)) },
                                                enabled = !isDeleting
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

                // Bottom Multi-Select Action Bar
                androidx.compose.animation.AnimatedVisibility(
                    visible = isSelectionMode,
                    enter = slideInVertically { it } + fadeIn(),
                    exit = slideOutVertically { it } + fadeOut(),
                    modifier = Modifier.align(Alignment.BottomCenter)
                ) {
                    Surface(
                        color = theme.sidebarBg,
                        shape = RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp),
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.14f)),
                        shadowElevation = 10.dp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("recordings_selection_action_bar")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 8.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.SpaceEvenly,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            SelectionActionButton(
                                icon = Icons.Default.PlayArrow,
                                label = "Play",
                                tint = theme.accentColor,
                                textColor = theme.textPrimary,
                                tag = "btn_selected_play",
                                onClick = {
                                    val tracks = selectedItems.map { it.toTrack() }
                                    if (tracks.isNotEmpty()) {
                                        onPlayRecording(tracks.first(), tracks)
                                        selectedIds = emptySet()
                                    }
                                }
                            )
                            SelectionActionButton(
                                icon = Icons.Default.Share,
                                label = "Share",
                                tint = Color(0xFF38BDF8),
                                textColor = theme.textPrimary,
                                tag = "btn_selected_share",
                                onClick = {
                                    if (selectedItems.isNotEmpty()) {
                                        shareRecordings(context, selectedItems)
                                    }
                                }
                            )
                            SelectionActionButton(
                                icon = if (allVisibleSelected) Icons.Default.DoneAll else Icons.Default.SelectAll,
                                label = if (allVisibleSelected) "Clear" else "Mark All",
                                tint = Color(0xFFC084FC),
                                textColor = theme.textPrimary,
                                tag = "btn_selected_mark_all_bottom",
                                onClick = {
                                    selectedIds = if (allVisibleSelected) {
                                        selectedIds - filtered.mapTo(HashSet()) { it.id }
                                    } else {
                                        selectedIds + filtered.mapTo(HashSet()) { it.id }
                                    }
                                }
                            )
                            SelectionActionButton(
                                icon = Icons.Default.DeleteOutline,
                                label = "Delete",
                                tint = Color(0xFFF87171),
                                textColor = Color(0xFFF87171),
                                tag = "btn_selected_delete",
                                enabled = !isDeleting,
                                onClick = {
                                    if (selectedItems.isNotEmpty()) {
                                        requestDelete(selectedItems)
                                    }
                                }
                            )
                        }
                    }
                }

                // Lightweight busy overlay while resolving deletion URIs
                androidx.compose.animation.AnimatedVisibility(
                    visible = isDeleting && pendingConsent == null,
                    enter = fadeIn(),
                    exit = fadeOut(),
                    modifier = Modifier.align(Alignment.Center)
                ) {
                    Surface(
                        color = theme.sidebarBg.copy(alpha = 0.94f),
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.14f))
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 20.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            CircularProgressIndicator(
                                color = theme.accentColor,
                                strokeWidth = 2.5.dp,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = "Deleting...",
                                color = theme.textPrimary,
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }
        }

        // Fallback confirmation dialog for Android 7–10 (Android 11+ uses system delete dialog directly)
        confirmDeleteItems?.let { itemsToDelete ->
            val count = itemsToDelete.size
            AlertDialog(
                onDismissRequest = { confirmDeleteItems = null },
                containerColor = theme.sidebarBg,
                title = {
                    Text(
                        text = if (count == 1) "Delete recording?" else "Delete $count recordings?",
                        color = theme.textPrimary,
                        fontWeight = FontWeight.Bold
                    )
                },
                text = {
                    Text(
                        text = if (count == 1) {
                            "Remove \"${itemsToDelete.first().title}\" permanently from your device?"
                        } else {
                            "Remove $count selected recordings permanently from your device?"
                        },
                        color = theme.textSecondary
                    )
                },
                confirmButton = {
                    TextButton(
                        onClick = {
                            confirmDeleteItems = null
                            runDeleteFlow(itemsToDelete)
                        }
                    ) {
                        Text("Delete", color = Color(0xFFF87171), fontWeight = FontWeight.Bold)
                    }
                },
                dismissButton = {
                    TextButton(onClick = { confirmDeleteItems = null }) {
                        Text("Cancel", color = theme.textSecondary)
                    }
                }
            )
        }
    }
}

@Composable
private fun SelectionActionButton(
    icon: ImageVector,
    label: String,
    tint: Color,
    textColor: Color,
    tag: String,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(12.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 6.dp)
            .testTag(tag),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = if (enabled) tint else tint.copy(alpha = 0.4f),
            modifier = Modifier.size(22.dp)
        )
        Text(
            text = label,
            color = if (enabled) textColor else textColor.copy(alpha = 0.4f),
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1
        )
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

private fun resolveShareUri(context: Context, item: VoiceRecordingItem): Uri? {
    return try {
        when {
            item.uri.startsWith("content://") -> Uri.parse(item.uri)
            item.path.isNotBlank() -> {
                val f = File(item.path)
                if (f.exists()) FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", f)
                else null
            }
            else -> Uri.parse(item.uri)
        }
    } catch (_: Throwable) {
        null
    }
}

private fun shareRecordings(context: Context, items: List<VoiceRecordingItem>) {
    try {
        val uris = items.mapNotNull { resolveShareUri(context, it) }
        if (uris.isEmpty()) {
            Toast.makeText(context, "Unable to share recording", Toast.LENGTH_SHORT).show()
            return
        }
        val intent = if (uris.size == 1) {
            Intent(Intent.ACTION_SEND).apply {
                type = "audio/*"
                putExtra(Intent.EXTRA_STREAM, uris.first())
                putExtra(Intent.EXTRA_SUBJECT, items.first().title)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        } else {
            Intent(Intent.ACTION_SEND_MULTIPLE).apply {
                type = "audio/*"
                putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList(uris))
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        }
        context.startActivity(
            Intent.createChooser(
                intent,
                if (uris.size == 1) "Share recording" else "Share ${uris.size} recordings"
            )
        )
    } catch (_: Throwable) {
        Toast.makeText(context, "Unable to share recording", Toast.LENGTH_SHORT).show()
    }
}
