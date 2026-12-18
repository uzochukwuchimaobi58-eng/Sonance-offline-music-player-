package com.sonance.musicplayer.ui.screens

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.MusicOff
import androidx.compose.material.icons.filled.NoteAdd
import androidx.compose.material.icons.filled.Refresh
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun SongLyricsTopToggle(
    isLyricsSelected: Boolean,
    onSelectSong: () -> Unit,
    onSelectLyrics: () -> Unit,
    textColor: Color = Color.White,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        Box(
            modifier = Modifier
                .defaultMinSize(minWidth = 54.dp, minHeight = 48.dp)
                .clip(RoundedCornerShape(16.dp))
                .clickable(onClick = onSelectSong)
                .padding(horizontal = 10.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "Song",
                color = if (!isLyricsSelected) textColor else textColor.copy(alpha = 0.56f),
                fontSize = 15.sp,
                fontWeight = if (!isLyricsSelected) FontWeight.Bold else FontWeight.Medium,
                modifier = Modifier.testTag("btn_tab_song")
            )
        }

        Box(
            modifier = Modifier
                .width(1.2.dp)
                .height(14.dp)
                .background(textColor.copy(alpha = 0.36f))
        )

        Box(
            modifier = Modifier
                .defaultMinSize(minWidth = 54.dp, minHeight = 48.dp)
                .clip(RoundedCornerShape(16.dp))
                .clickable(onClick = onSelectLyrics)
                .padding(horizontal = 10.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "Lyrics",
                color = if (isLyricsSelected) textColor else textColor.copy(alpha = 0.56f),
                fontSize = 15.sp,
                fontWeight = if (isLyricsSelected) FontWeight.Bold else FontWeight.Medium,
                modifier = Modifier.testTag("btn_tab_lyrics")
            )
        }
    }
}

@Composable
fun LyricsEmptyAndUploadSection(
    isOffline: Boolean,
    accentColor: Color,
    primaryTextColor: Color = Color.White,
    secondaryTextColor: Color = Color.White.copy(alpha = 0.72f),
    onPasteClick: () -> Unit,
    onImportClick: () -> Unit,
    onRetryOnline: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(
            modifier = Modifier
                .size(72.dp)
                .clip(CircleShape)
                .background(primaryTextColor.copy(alpha = 0.08f))
                .border(1.dp, primaryTextColor.copy(alpha = 0.14f), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Default.MusicOff,
                contentDescription = null,
                tint = secondaryTextColor,
                modifier = Modifier.size(34.dp)
            )
        }

        Spacer(modifier = Modifier.height(18.dp))

        Text(
            text = "Lyrics not found",
            color = primaryTextColor,
            fontSize = 20.sp,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center
        )

        Spacer(modifier = Modifier.height(8.dp))

        Text(
            text = if (isOffline) {
                "Lyrics not found offline. Connect data or add lyrics below"
            } else {
                "Lyrics not found from the 3 websites. Choose how to add lyrics"
            },
            color = secondaryTextColor,
            fontSize = 14.sp,
            textAlign = TextAlign.Center
        )

        Spacer(modifier = Modifier.height(26.dp))

        // Button 1: Paste lyrics (prominent light rounded button matching Image 2)
        Surface(
            onClick = onPasteClick,
            shape = RoundedCornerShape(14.dp),
            color = Color.White.copy(alpha = 0.90f),
            modifier = Modifier
                .fillMaxWidth(0.84f)
                .height(50.dp)
                .testTag("btn_paste_lyrics")
        ) {
            Row(
                modifier = Modifier.fillMaxSize(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                Icon(
                    imageVector = Icons.Default.ContentPaste,
                    contentDescription = null,
                    tint = Color(0xFF1F2937),
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = "Paste lyrics",
                    color = Color(0xFF1F2937),
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        // Button 2: Import lyrics (.lrc / .txt file picker matching Image 2)
        Surface(
            onClick = onImportClick,
            shape = RoundedCornerShape(14.dp),
            color = primaryTextColor.copy(alpha = 0.14f),
            border = BorderStroke(1.dp, primaryTextColor.copy(alpha = 0.24f)),
            modifier = Modifier
                .fillMaxWidth(0.84f)
                .height(50.dp)
                .testTag("btn_import_lyrics")
        ) {
            Row(
                modifier = Modifier.fillMaxSize(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                Icon(
                    imageVector = Icons.Default.NoteAdd,
                    contentDescription = null,
                    tint = primaryTextColor,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = "Import lyrics",
                    color = primaryTextColor,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }

        if (!isOffline && onRetryOnline != null) {
            Spacer(modifier = Modifier.height(14.dp))
            TextButton(onClick = onRetryOnline) {
                Icon(
                    imageVector = Icons.Default.Refresh,
                    contentDescription = null,
                    tint = accentColor,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "Retry Online Search",
                    color = accentColor,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}

@Composable
fun PasteLyricsDialog(
    isOpen: Boolean,
    initialText: String = "",
    trackTitle: String,
    accentColor: Color,
    containerColor: Color,
    textColor: Color,
    onDismiss: () -> Unit,
    onSave: (String) -> Unit
) {
    if (!isOpen) return

    var lyricsInput by remember(isOpen, trackTitle) { mutableStateOf(initialText) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = containerColor,
        title = {
            Column {
                Text(
                    text = "Paste Lyrics",
                    color = textColor,
                    fontWeight = FontWeight.Bold,
                    fontSize = 18.sp
                )
                Text(
                    text = trackTitle,
                    color = textColor.copy(alpha = 0.7f),
                    fontSize = 12.sp,
                    maxLines = 1
                )
            }
        },
        text = {
            Column {
                Text(
                    text = "Supports plain lyrics or timed .lrc format (e.g. [00:15.20] Line)",
                    color = textColor.copy(alpha = 0.68f),
                    fontSize = 11.5.sp
                )
                Spacer(modifier = Modifier.height(10.dp))
                OutlinedTextField(
                    value = lyricsInput,
                    onValueChange = { lyricsInput = it },
                    placeholder = {
                        Text(
                            text = "Paste or type song lyrics here...",
                            color = textColor.copy(alpha = 0.45f)
                        )
                    },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = textColor,
                        unfocusedTextColor = textColor,
                        focusedBorderColor = accentColor,
                        unfocusedBorderColor = textColor.copy(alpha = 0.28f),
                        cursorColor = accentColor
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 180.dp, max = 300.dp)
                        .testTag("input_paste_lyrics")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val cleaned = lyricsInput.trim()
                    if (cleaned.isNotBlank()) {
                        onSave(cleaned)
                        onDismiss()
                    }
                },
                enabled = lyricsInput.isNotBlank(),
                colors = ButtonDefaults.buttonColors(containerColor = accentColor)
            ) {
                Text("Save Lyrics", color = Color.Black, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = textColor.copy(alpha = 0.75f))
            }
        }
    )
}

@Composable
fun rememberLyricsFileImportLauncher(
    onLyricsLoaded: (String) -> Unit
): () -> Unit {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val docLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                val content = readLyricsTextFromUri(context, uri)
                if (!content.isNullOrBlank()) {
                    onLyricsLoaded(content)
                } else {
                    Toast.makeText(
                        context,
                        "Selected file is empty or not readable text (.lrc / .txt)",
                        Toast.LENGTH_SHORT
                    ).show()
                }
            }
        }
    }
    return {
        try {
            docLauncher.launch(arrayOf("text/*", "application/octet-stream", "*/*"))
        } catch (_: Throwable) {
            Toast.makeText(context, "Unable to open file picker", Toast.LENGTH_SHORT).show()
        }
    }
}

private suspend fun readLyricsTextFromUri(context: Context, uri: Uri): String? =
    withContext(Dispatchers.IO) {
        try {
            context.contentResolver.takePersistableUriPermission(
                uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION
            )
        } catch (_: Throwable) {}
        try {
            var fileName = ""
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) {
                    val idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) fileName = c.getString(idx).orEmpty()
                }
            }
            val mime = (context.contentResolver.getType(uri) ?: "").lowercase()
            if (mime.startsWith("image/") || mime.startsWith("video/") || mime.startsWith("audio/")) {
                return@withContext null
            }
            if (fileName.isNotBlank()) {
                val lower = fileName.lowercase()
                val allowed = lower.endsWith(".lrc") || lower.endsWith(".txt") || lower.endsWith(".srt") ||
                    mime.startsWith("text/") || mime.isBlank()
                if (!allowed) return@withContext null
            }
            context.contentResolver.openInputStream(uri)?.use { stream ->
                val bytes = stream.readBytes()
                if (bytes.size > 2 * 1024 * 1024) return@withContext null
                String(bytes, Charsets.UTF_8).trim('\uFEFF', '\u0000', ' ', '\r', '\n')
            }
        } catch (_: Throwable) {
            null
        }
    }
