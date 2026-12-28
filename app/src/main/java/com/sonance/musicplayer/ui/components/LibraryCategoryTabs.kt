package com.sonance.musicplayer.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Album
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.QueueMusic
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import coil.size.Precision
import com.sonance.musicplayer.model.Playlist
import com.sonance.musicplayer.model.ThemeConfig
import com.sonance.musicplayer.model.Track

enum class LibraryCategoryTab(val label: String) {
    SONGS("Songs"),
    PLAYLISTS("Playlists"),
    FOLDERS("Folders"),
    ARTISTS("Artists"),
    ALBUMS("Albums"),
    GENRES("Genres")
}

data class LibraryGroupItem(
    val key: String,
    val title: String,
    val subtitle: String,
    val coverArt: String = ""
)

@Composable
fun LibraryCategoryTabBar(
    selectedTab: LibraryCategoryTab,
    onSelectTab: (LibraryCategoryTab) -> Unit,
    theme: ThemeConfig,
    modifier: Modifier = Modifier
) {
    val tabs = LibraryCategoryTab.entries
    val rowState = rememberLazyListState()

    LaunchedEffect(selectedTab) {
        val idx = tabs.indexOf(selectedTab)
        if (idx >= 0) {
            rowState.animateScrollToItem(idx)
        }
    }

    LazyRow(
        state = rowState,
        modifier = modifier
            .fillMaxWidth()
            .testTag("library_category_tab_bar"),
        contentPadding = PaddingValues(horizontal = 14.dp),
        horizontalArrangement = Arrangement.spacedBy(22.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        itemsIndexed(tabs, key = { _, tab -> tab.name }) { _, tab ->
            val isSelected = tab == selectedTab
            Box(
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .clickable { onSelectTab(tab) }
                    .padding(horizontal = 4.dp)
                    .testTag("library_tab_${tab.name.lowercase()}"),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Text(
                        text = tab.label,
                        color = if (isSelected) theme.textPrimary else theme.textSecondary.copy(alpha = 0.72f),
                        fontSize = if (isSelected) 19.sp else 15.5.sp,
                        fontWeight = if (isSelected) FontWeight.ExtraBold else FontWeight.SemiBold,
                        maxLines = 1,
                        softWrap = false
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Box(
                        modifier = Modifier
                            .width(24.dp)
                            .height(3.dp)
                            .clip(RoundedCornerShape(50))
                            .background(if (isSelected) theme.accentColor else Color.Transparent)
                    )
                }
            }
        }
    }
}

@Composable
fun LibraryPlaylistsList(
    playlists: List<Playlist>,
    allTracks: List<Track>,
    listState: LazyListState,
    theme: ThemeConfig,
    onCreatePlaylist: () -> Unit,
    onSelectPlaylist: (Playlist) -> Unit
) {
    val trackMap = allTracks.associateBy { it.id }
    LazyColumn(
        state = listState,
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 14.dp),
        contentPadding = PaddingValues(top = 6.dp, bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        item(key = "create_playlist_action", contentType = "action") {
            Surface(
                onClick = onCreatePlaylist,
                shape = RoundedCornerShape(12.dp),
                color = theme.accentColor.copy(alpha = 0.14f),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 56.dp)
                    .testTag("btn_library_create_playlist")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(theme.accentColor.copy(alpha = 0.22f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Add,
                            contentDescription = "Create playlist",
                            tint = theme.accentColor,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "New Playlist",
                            color = theme.textPrimary,
                            fontSize = 14.5.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Create a custom song collection",
                            color = theme.textSecondary,
                            fontSize = 12.sp
                        )
                    }
                }
            }
        }

        if (playlists.isEmpty()) {
            item(key = "empty_playlists", contentType = "empty") {
                LibraryEmptyCategoryHint(
                    icon = Icons.Default.QueueMusic,
                    message = "No playlists yet",
                    subMessage = "Tap New Playlist above to start organizing your songs.",
                    theme = theme
                )
            }
        } else {
            items(playlists, key = { it.id }, contentType = { "playlist_row" }) { playlist ->
                val count = playlist.trackIds.count { trackMap.containsKey(it) }
                val coverArt = playlist.trackIds.firstNotNullOfOrNull { id ->
                    trackMap[id]?.coverArt?.takeIf { it.isNotBlank() }
                }.orEmpty()
                LibraryGroupRow(
                    title = playlist.name,
                    subtitle = "$count ${if (count == 1) "song" else "songs"}",
                    coverArt = coverArt,
                    fallbackIcon = Icons.Default.QueueMusic,
                    theme = theme,
                    testTag = "library_playlist_${playlist.id}",
                    onClick = { onSelectPlaylist(playlist) }
                )
            }
        }
    }
}

@Composable
fun LibraryGroupsList(
    groups: List<LibraryGroupItem>,
    listState: LazyListState,
    fallbackIcon: ImageVector,
    emptyMessage: String,
    emptySubMessage: String,
    theme: ThemeConfig,
    rowTagPrefix: String,
    onSelectGroup: (LibraryGroupItem) -> Unit
) {
    LazyColumn(
        state = listState,
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 14.dp),
        contentPadding = PaddingValues(top = 6.dp, bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        if (groups.isEmpty()) {
            item(key = "empty_groups", contentType = "empty") {
                LibraryEmptyCategoryHint(
                    icon = fallbackIcon,
                    message = emptyMessage,
                    subMessage = emptySubMessage,
                    theme = theme
                )
            }
        } else {
            itemsIndexed(
                groups,
                key = { index, item -> "${rowTagPrefix}_${item.key}_$index" },
                contentType = { _, _ -> "group_row" }
            ) { _, item ->
                LibraryGroupRow(
                    title = item.title,
                    subtitle = item.subtitle,
                    coverArt = item.coverArt,
                    fallbackIcon = fallbackIcon,
                    theme = theme,
                    testTag = "${rowTagPrefix}_${item.key}",
                    onClick = { onSelectGroup(item) }
                )
            }
        }
    }
}

@Composable
private fun LibraryGroupRow(
    title: String,
    subtitle: String,
    coverArt: String,
    fallbackIcon: ImageVector,
    theme: ThemeConfig,
    testTag: String,
    onClick: () -> Unit
) {
    val context = LocalContext.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(theme.headerBg.copy(alpha = 0.72f))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.weight(1f)
        ) {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color.White.copy(alpha = 0.08f)),
                contentAlignment = Alignment.Center
            ) {
                if (coverArt.isNotBlank()) {
                    AsyncImage(
                        model = ImageRequest.Builder(context)
                            .data(coverArt)
                            .size(96, 96)
                            .precision(Precision.INEXACT)
                            .crossfade(false)
                            .build(),
                        contentDescription = title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Icon(
                        imageVector = fallbackIcon,
                        contentDescription = null,
                        tint = theme.accentColor,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    color = theme.textPrimary,
                    fontSize = 14.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitle,
                    color = theme.textSecondary,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        Icon(
            imageVector = Icons.Default.ChevronRight,
            contentDescription = null,
            tint = theme.textSecondary,
            modifier = Modifier.size(20.dp)
        )
    }
}

@Composable
private fun LibraryEmptyCategoryHint(
    icon: ImageVector,
    message: String,
    subMessage: String,
    theme: ThemeConfig
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 48.dp, horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = theme.textSecondary.copy(alpha = 0.55f),
            modifier = Modifier.size(44.dp)
        )
        Text(
            text = message,
            color = theme.textPrimary,
            fontSize = 15.sp,
            fontWeight = FontWeight.SemiBold
        )
        Text(
            text = subMessage,
            color = theme.textSecondary,
            fontSize = 12.5.sp
        )
    }
}

fun libraryTabIcon(tab: LibraryCategoryTab): ImageVector = when (tab) {
    LibraryCategoryTab.SONGS -> Icons.Default.MusicNote
    LibraryCategoryTab.PLAYLISTS -> Icons.Default.QueueMusic
    LibraryCategoryTab.FOLDERS -> Icons.Default.Folder
    LibraryCategoryTab.ARTISTS -> Icons.Default.Person
    LibraryCategoryTab.ALBUMS -> Icons.Default.Album
    LibraryCategoryTab.GENRES -> Icons.Default.GraphicEq
}
