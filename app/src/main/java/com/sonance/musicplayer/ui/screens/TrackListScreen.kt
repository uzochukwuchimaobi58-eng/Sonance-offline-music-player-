package com.sonance.musicplayer.ui.screens

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.*
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import coil.compose.AsyncImage
import coil.request.ImageRequest
import coil.size.Precision
import com.sonance.musicplayer.model.ActiveView
import com.sonance.musicplayer.model.Playlist
import com.sonance.musicplayer.model.RepeatMode
import com.sonance.musicplayer.model.ThemeConfig
import com.sonance.musicplayer.model.Track
import com.sonance.musicplayer.ui.components.AlphabetFastScroller
import com.sonance.musicplayer.ui.components.LibraryCategoryTab
import com.sonance.musicplayer.ui.components.LibraryCategoryTabBar
import com.sonance.musicplayer.ui.components.LibraryGroupItem
import com.sonance.musicplayer.ui.components.LibraryGroupsList
import com.sonance.musicplayer.ui.components.LibraryPlaylistsList
import com.sonance.musicplayer.ui.components.libraryTabIcon
import com.sonance.musicplayer.util.MusicFilter
import com.sonance.musicplayer.util.TrackComparators
import kotlinx.coroutines.launch
import java.io.File
import kotlin.math.roundToInt

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun TrackListScreen(
    view: ActiveView,
    title: String,
    tracks: List<Track>,
    allPlaylists: List<Playlist>,
    currentTrackId: String?,
    isPlaying: Boolean,
    theme: ThemeConfig,
    showShuffleButton: Boolean = true,
    repeatMode: RepeatMode = RepeatMode.OFF,
    onToggleRepeat: () -> Unit = {},
    isShuffle: Boolean = false,
    onToggleShuffle: () -> Unit = {},
    isPro: Boolean = false,
    admobEnabled: Boolean = false,
    onOpenProUpgrade: () -> Unit = {},
    onPlayTrack: (Track, List<Track>) -> Unit,
    onToggleFavorite: (String) -> Unit,
    onAddToPlaylist: (String, String) -> Unit,
    onDeleteTrack: (String) -> Unit,
    onOpenMusicTrim: (Track) -> Unit,
    onOpenLyrics: (Track) -> Unit,
    onShuffleAll: (List<Track>) -> Unit,
    onSelectView: ((ActiveView) -> Unit)? = null,
    activeSortBy: String = "title",
    onPlayNext: ((Track) -> Unit)? = null,
    onPlayTracks: ((List<Track>) -> Unit)? = null,
    onAddTracksToPlaylist: ((trackIds: List<String>, playlistId: String) -> Unit)? = null,
    onDeleteTracks: ((trackIds: List<String>) -> Unit)? = null,
    onAddTracksToFavorites: ((trackIds: List<String>) -> Unit)? = null,
    onEnqueueTracks: ((List<Track>) -> Unit)? = null,
    onOpenScan: (() -> Unit)? = null,
    hasAudioPermission: Boolean = true,
    onRequestAudioPermission: (() -> Unit)? = null,
    onPickAudioFile: (() -> Unit)? = null,
    onOpenCreatePlaylist: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    var selectedLibraryTab by remember(view) { mutableStateOf(LibraryCategoryTab.SONGS) }
    var selectedFolder by remember(view) { mutableStateOf<String?>(null) }
    var selectedPlaylistId by remember(view) { mutableStateOf<String?>(null) }
    var selectedArtist by remember(view) { mutableStateOf<String?>(null) }
    var selectedAlbum by remember(view) { mutableStateOf<String?>(null) }
    var selectedGenre by remember(view) { mutableStateOf<String?>(null) }
    var tabBarOffsetPx by remember { mutableFloatStateOf(0f) }
    val tabBarHeightPx = with(density) { 48.dp.toPx() }
    var sortBy by remember(activeSortBy, view) {
        mutableStateOf(
            if (activeSortBy.isNotBlank() && activeSortBy != "default") {
                activeSortBy
            } else {
                when (view) {
                    ActiveView.MOST_PLAY -> "plays"
                    ActiveView.RECENT_PLAY -> "recent"
                    ActiveView.RECENT_ADD -> "date_added"
                    else -> "title"
                }
            }
        )
    } // title, artist, duration, plays
    var activeTrackForMenu by remember { mutableStateOf<Track?>(null) }
    var showPlaylistPickerForTrack by remember { mutableStateOf<Track?>(null) }
    var trackToDeletePermanently by remember { mutableStateOf<Track?>(null) }

    // Multi-Select state (Screenshot_20260921-102237.jpg)
    var isSelectionMode by remember { mutableStateOf(false) }
    var selectedTrackIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var selectionSearchQuery by remember { mutableStateOf("") }
    var showBatchPlaylistPicker by remember { mutableStateOf(false) }
    var showBatchDeleteConfirm by remember { mutableStateOf(false) }
    var showBatchMoreMenu by remember { mutableStateOf(false) }
    var showCreatePlaylistInBatch by remember { mutableStateOf(false) }
    var newPlaylistNameInput by remember { mutableStateOf("") }

    // Back button in selection mode exits selection mode
    BackHandler(enabled = isSelectionMode) {
        isSelectionMode = false
        selectedTrackIds = emptySet()
        selectionSearchQuery = ""
    }

    val hasLibraryDrillDown = view == ActiveView.LIBRARY && (
        (selectedLibraryTab == LibraryCategoryTab.PLAYLISTS && selectedPlaylistId != null) ||
        (selectedLibraryTab == LibraryCategoryTab.FOLDERS && selectedFolder != null) ||
        (selectedLibraryTab == LibraryCategoryTab.ARTISTS && selectedArtist != null) ||
        (selectedLibraryTab == LibraryCategoryTab.ALBUMS && selectedAlbum != null) ||
        (selectedLibraryTab == LibraryCategoryTab.GENRES && selectedGenre != null)
    )

    // Back button inside a specific folder returns to the folder list
    BackHandler(enabled = !isSelectionMode && (selectedFolder != null || hasLibraryDrillDown)) {
        when {
            view == ActiveView.LIBRARY && selectedLibraryTab == LibraryCategoryTab.PLAYLISTS && selectedPlaylistId != null -> selectedPlaylistId = null
            view == ActiveView.LIBRARY && selectedLibraryTab == LibraryCategoryTab.ARTISTS && selectedArtist != null -> selectedArtist = null
            view == ActiveView.LIBRARY && selectedLibraryTab == LibraryCategoryTab.ALBUMS && selectedAlbum != null -> selectedAlbum = null
            view == ActiveView.LIBRARY && selectedLibraryTab == LibraryCategoryTab.GENRES && selectedGenre != null -> selectedGenre = null
            else -> selectedFolder = null
        }
        tabBarOffsetPx = 0f
    }

    val musicTracksClean = remember(tracks) {
        tracks.filter { MusicFilter.isMusicTrack(it) }.distinctBy { it.id }
    }

    // Folder view logic (computed only when needed to avoid main-thread File allocations during search)
    val folderGroups = remember(musicTracksClean, view, selectedLibraryTab) {
        if (view != ActiveView.FOLDER && !(view == ActiveView.LIBRARY && selectedLibraryTab == LibraryCategoryTab.FOLDERS)) {
            emptyMap()
        } else {
            val map = linkedMapOf<String, MutableList<Track>>()
            musicTracksClean.forEach { t ->
                val f = if (t.folder.isNotBlank()) File(t.folder).name.ifEmpty { t.folder } else "Phone Storage"
                map.getOrPut(f) { mutableListOf() }.add(t)
            }
            map.toSortedMap(String.CASE_INSENSITIVE_ORDER)
        }
    }

    val artistGroups = remember(musicTracksClean, view, selectedLibraryTab) {
        if (view != ActiveView.LIBRARY || selectedLibraryTab != LibraryCategoryTab.ARTISTS) emptyList()
        else {
            musicTracksClean
                .groupBy { t -> t.artist.trim().takeIf { it.isNotEmpty() && it != "<unknown>" } ?: "Unknown Artist" }
                .entries
                .sortedBy { it.key.lowercase() }
                .map { (artistName, list) ->
                    val albumCount = list.map { it.album.trim().ifEmpty { "Unknown Album" } }.distinct().size
                    val cover = list.firstOrNull { it.coverArt.isNotBlank() }?.coverArt.orEmpty()
                    LibraryGroupItem(
                        key = artistName,
                        title = artistName,
                        subtitle = "${list.size} ${if (list.size == 1) "song" else "songs"} • $albumCount ${if (albumCount == 1) "album" else "albums"}",
                        coverArt = cover
                    )
                }
        }
    }

    val albumGroups = remember(musicTracksClean, view, selectedLibraryTab) {
        if (view != ActiveView.LIBRARY || selectedLibraryTab != LibraryCategoryTab.ALBUMS) emptyList()
        else {
            musicTracksClean
                .groupBy { t -> t.album.trim().takeIf { it.isNotEmpty() && it != "<unknown>" } ?: "Unknown Album" }
                .entries
                .sortedBy { it.key.lowercase() }
                .map { (albumName, list) ->
                    val firstArtist = list.firstOrNull { it.artist.isNotBlank() && it.artist != "<unknown>" }?.artist ?: "Unknown Artist"
                    val cover = list.firstOrNull { it.coverArt.isNotBlank() }?.coverArt.orEmpty()
                    LibraryGroupItem(
                        key = albumName,
                        title = albumName,
                        subtitle = "$firstArtist • ${list.size} ${if (list.size == 1) "song" else "songs"}",
                        coverArt = cover
                    )
                }
        }
    }

    val genreGroups = remember(musicTracksClean, view, selectedLibraryTab) {
        if (view != ActiveView.LIBRARY || selectedLibraryTab != LibraryCategoryTab.GENRES) emptyList()
        else {
            musicTracksClean
                .groupBy { t -> t.genre.trim().takeIf { it.isNotEmpty() && it != "<unknown>" } ?: "Unknown Genre" }
                .entries
                .sortedWith(compareBy<Map.Entry<String, List<Track>>> { it.key == "Unknown Genre" }.thenBy { it.key.lowercase() })
                .map { (genreName, list) ->
                    LibraryGroupItem(
                        key = genreName,
                        title = genreName,
                        subtitle = "${list.size} ${if (list.size == 1) "song" else "songs"}"
                    )
                }
        }
    }

    val displayTracks = remember(
        musicTracksClean,
        view,
        selectedLibraryTab,
        selectedFolder,
        selectedPlaylistId,
        selectedArtist,
        selectedAlbum,
        selectedGenre,
        allPlaylists,
        sortBy
    ) {
        val base = when {
            view == ActiveView.FOLDER && selectedFolder != null -> {
                musicTracksClean.filter {
                    val f = if (it.folder.isNotBlank()) File(it.folder).name.ifEmpty { it.folder } else "Phone Storage"
                    f == selectedFolder
                }
            }
            view == ActiveView.LIBRARY && selectedLibraryTab == LibraryCategoryTab.PLAYLISTS && selectedPlaylistId != null -> {
                val pl = allPlaylists.find { it.id == selectedPlaylistId }
                if (pl != null) {
                    val ids = pl.trackIds.toSet()
                    musicTracksClean.filter { it.id in ids }
                } else emptyList()
            }
            view == ActiveView.LIBRARY && selectedLibraryTab == LibraryCategoryTab.FOLDERS && selectedFolder != null -> {
                musicTracksClean.filter {
                    val f = if (it.folder.isNotBlank()) File(it.folder).name.ifEmpty { it.folder } else "Phone Storage"
                    f == selectedFolder
                }
            }
            view == ActiveView.LIBRARY && selectedLibraryTab == LibraryCategoryTab.ARTISTS && selectedArtist != null -> {
                musicTracksClean.filter { t ->
                    val a = t.artist.trim().takeIf { it.isNotEmpty() && it != "<unknown>" } ?: "Unknown Artist"
                    a == selectedArtist
                }
            }
            view == ActiveView.LIBRARY && selectedLibraryTab == LibraryCategoryTab.ALBUMS && selectedAlbum != null -> {
                musicTracksClean.filter { t ->
                    val al = t.album.trim().takeIf { it.isNotEmpty() && it != "<unknown>" } ?: "Unknown Album"
                    al == selectedAlbum
                }
            }
            view == ActiveView.LIBRARY && selectedLibraryTab == LibraryCategoryTab.GENRES && selectedGenre != null -> {
                musicTracksClean.filter { t ->
                    val g = t.genre.trim().takeIf { it.isNotEmpty() && it != "<unknown>" } ?: "Unknown Genre"
                    g == selectedGenre
                }
            }
            else -> musicTracksClean
        }

        if (view == ActiveView.MOST_PLAY) {
            // Unconditionally rank by top playing numbers music descending
            base.sortedWith(
                compareByDescending<Track> { it.playCount }
                    .thenByDescending { it.lastPlayed }
                    .thenBy { it.title.lowercase() }
            )
        } else if (view == ActiveView.RECENT_PLAY) {
            // Unconditionally rank according to new play music descending
            base.sortedWith(
                compareByDescending<Track> { it.lastPlayed }
                    .thenByDescending { it.playCount }
                    .thenBy { it.title.lowercase() }
            )
        } else if (view == ActiveView.RECENT_ADD) {
            when (sortBy) {
                "title" -> base.sortedWith(TrackComparators.TitleComparator)
                "artist" -> base.sortedWith(TrackComparators.ArtistComparator)
                "duration" -> base.sortedByDescending { it.duration }
                "plays" -> base.sortedByDescending { it.playCount }
                else -> base.sortedWith(
                    compareByDescending<Track> { it.dateAdded }
                        .thenByDescending { it.id.removePrefix("local-").removePrefix("download-").toLongOrNull() ?: 0L }
                )
            }
        } else {
            when (sortBy) {
                "title" -> base.sortedWith(TrackComparators.TitleComparator)
                "artist" -> base.sortedWith(TrackComparators.ArtistComparator)
                "duration" -> base.sortedByDescending { it.duration }
                "plays" -> base.sortedByDescending { it.playCount }
                "date_added" -> base.sortedWith(
                    compareByDescending<Track> { it.dateAdded }
                        .thenByDescending { it.id.removePrefix("local-").removePrefix("download-").toLongOrNull() ?: 0L }
                )
                else -> {
                    // In Library, Playlists, and Folders, default to A to Z organized by Title
                    if (view == ActiveView.LIBRARY || view == ActiveView.PLAYLIST_DETAIL || view == ActiveView.FOLDER) {
                        base.sortedWith(TrackComparators.TitleComparator)
                    } else {
                        base
                    }
                }
            }
        }
    }

    val finalTracks = remember(displayTracks, isSelectionMode, selectionSearchQuery) {
        if (isSelectionMode && selectionSearchQuery.isNotBlank()) {
            val q = selectionSearchQuery.trim().lowercase()
            displayTracks.filter { it.title.lowercase().contains(q) || it.artist.lowercase().contains(q) }
        } else {
            displayTracks
        }
    }

    // Collapse the 6-tab bar smoothly on scroll-down and reveal it IMMEDIATELY on any scroll-up
    val tabBarScrollConnection = remember(tabBarHeightPx, view, isSelectionMode) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (view != ActiveView.LIBRARY || isSelectionMode || tabBarHeightPx <= 0f) return Offset.Zero
                val dy = available.y
                if (dy < 0f && tabBarOffsetPx > -tabBarHeightPx) {
                    val prev = tabBarOffsetPx
                    val next = (prev + dy).coerceIn(-tabBarHeightPx, 0f)
                    tabBarOffsetPx = next
                    return Offset(0f, next - prev)
                }
                if (dy > 0f && tabBarOffsetPx < 0f) {
                    val prev = tabBarOffsetPx
                    val next = (prev + dy).coerceIn(-tabBarHeightPx, 0f)
                    tabBarOffsetPx = next
                    return Offset(0f, next - prev)
                }
                return Offset.Zero
            }
        }
    }

    val showLibraryCategoryTabs = view == ActiveView.LIBRARY && !isSelectionMode

    Box(
        modifier = Modifier
            .fillMaxSize()
            .then(if (showLibraryCategoryTabs) Modifier.nestedScroll(tabBarScrollConnection) else Modifier)
    ) {
        Column(
            modifier = Modifier.fillMaxSize()
        ) {
            if (showLibraryCategoryTabs) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clipToBounds()
                        .layout { measurable, constraints ->
                            val placeable = measurable.measure(constraints)
                            val offset = tabBarOffsetPx.roundToInt().coerceIn(-placeable.height, 0)
                            val visibleHeight = (placeable.height + offset).coerceIn(0, placeable.height)
                            layout(placeable.width, visibleHeight) {
                                placeable.placeRelative(0, offset)
                            }
                        }
                        .graphicsLayer {
                            val progress = if (tabBarHeightPx > 0f) (1f + tabBarOffsetPx / tabBarHeightPx).coerceIn(0f, 1f) else 1f
                            alpha = progress
                        }
                ) {
                    LibraryCategoryTabBar(
                        selectedTab = selectedLibraryTab,
                        onSelectTab = { newTab ->
                            selectedLibraryTab = newTab
                            selectedFolder = null
                            selectedPlaylistId = null
                            selectedArtist = null
                            selectedAlbum = null
                            selectedGenre = null
                            tabBarOffsetPx = 0f
                        },
                        theme = theme
                    )
                }
            }

            if (isSelectionMode) {
                // Multi-Selection Top Header & Search Bar (Screenshot_20260921-102237.jpg)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(theme.headerBg)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = {
                                isSelectionMode = false
                                selectedTrackIds = emptySet()
                                selectionSearchQuery = ""
                            },
                            modifier = Modifier.testTag("btn_back_selection")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "Exit Selection Mode",
                                tint = theme.textPrimary
                            )
                        }

                        Spacer(modifier = Modifier.width(4.dp))

                        Text(
                            text = "${selectedTrackIds.size} songs selected",
                            color = theme.textPrimary,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.weight(1f)
                        )

                        // Top right checklist / select all icon
                        IconButton(
                            onClick = {
                                if (selectedTrackIds.size == finalTracks.size && finalTracks.isNotEmpty()) {
                                    selectedTrackIds = emptySet()
                                } else {
                                    selectedTrackIds = finalTracks.map { it.id }.toSet()
                                }
                            },
                            modifier = Modifier.testTag("btn_select_all_header")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.PlaylistAddCheck,
                                contentDescription = "Select All",
                                tint = if (selectedTrackIds.isNotEmpty() && selectedTrackIds.size == finalTracks.size) theme.accentColor else theme.textPrimary
                            )
                        }
                    }

                    // Search library field
                    OutlinedTextField(
                        value = selectionSearchQuery,
                        onValueChange = { selectionSearchQuery = it },
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 14.dp, end = 14.dp, bottom = 8.dp)
                            .testTag("input_search_library"),
                        placeholder = {
                            Text("Search library", color = theme.textSecondary.copy(alpha = 0.7f), fontSize = 14.sp)
                        },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Default.Search,
                                contentDescription = "Search",
                                tint = theme.textSecondary,
                                modifier = Modifier.size(20.dp)
                            )
                        },
                        trailingIcon = {
                            if (selectionSearchQuery.isNotEmpty()) {
                                IconButton(onClick = { selectionSearchQuery = "" }) {
                                    Icon(
                                        imageVector = Icons.Default.Close,
                                        contentDescription = "Clear",
                                        tint = theme.textSecondary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(24.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = theme.sidebarBg.copy(alpha = 0.85f),
                            unfocusedContainerColor = theme.sidebarBg.copy(alpha = 0.65f),
                            focusedBorderColor = theme.accentColor,
                            unfocusedBorderColor = theme.headerBorder.copy(alpha = 0.4f),
                            focusedTextColor = theme.textPrimary,
                            unfocusedTextColor = theme.textPrimary
                        )
                    )
                }
            } else {
                // Drill-down breadcrumb when inside a specific folder, playlist, artist, album, or genre
                val breadcrumbPair: Pair<String, () -> Unit>? = when {
                    (view == ActiveView.FOLDER || (view == ActiveView.LIBRARY && selectedLibraryTab == LibraryCategoryTab.FOLDERS)) && selectedFolder != null ->
                        "All Folders" to { selectedFolder = null; tabBarOffsetPx = 0f }
                    view == ActiveView.LIBRARY && selectedLibraryTab == LibraryCategoryTab.PLAYLISTS && selectedPlaylistId != null ->
                        "All Playlists" to { selectedPlaylistId = null; tabBarOffsetPx = 0f }
                    view == ActiveView.LIBRARY && selectedLibraryTab == LibraryCategoryTab.ARTISTS && selectedArtist != null ->
                        "All Artists" to { selectedArtist = null; tabBarOffsetPx = 0f }
                    view == ActiveView.LIBRARY && selectedLibraryTab == LibraryCategoryTab.ALBUMS && selectedAlbum != null ->
                        "All Albums" to { selectedAlbum = null; tabBarOffsetPx = 0f }
                    view == ActiveView.LIBRARY && selectedLibraryTab == LibraryCategoryTab.GENRES && selectedGenre != null ->
                        "All Genres" to { selectedGenre = null; tabBarOffsetPx = 0f }
                    else -> null
                }
                val breadcrumbCurrentName: String? = when {
                    selectedFolder != null -> selectedFolder
                    selectedPlaylistId != null -> allPlaylists.find { it.id == selectedPlaylistId }?.name ?: "Playlist"
                    selectedArtist != null -> selectedArtist
                    selectedAlbum != null -> selectedAlbum
                    selectedGenre != null -> selectedGenre
                    else -> null
                }
                if (breadcrumbPair != null && breadcrumbCurrentName != null) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "‹ ${breadcrumbPair.first}",
                            color = theme.accentColor,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier
                                .heightIn(min = 36.dp)
                                .clickable(onClick = breadcrumbPair.second)
                                .padding(vertical = 6.dp, horizontal = 2.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "/ $breadcrumbCurrentName",
                            color = theme.textPrimary,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            Box(modifier = Modifier.weight(1f)) {
                val songsListState = rememberLazyListState()
                val playlistsListState = rememberLazyListState()
                val foldersListState = rememberLazyListState()
                val artistsListState = rememberLazyListState()
                val albumsListState = rememberLazyListState()
                val genresListState = rememberLazyListState()

                val isShowingPlaylistsTab = view == ActiveView.LIBRARY && selectedLibraryTab == LibraryCategoryTab.PLAYLISTS && selectedPlaylistId == null && !isSelectionMode
                val isShowingFoldersTab = ((view == ActiveView.FOLDER) || (view == ActiveView.LIBRARY && selectedLibraryTab == LibraryCategoryTab.FOLDERS)) && selectedFolder == null && !isSelectionMode
                val isShowingArtistsTab = view == ActiveView.LIBRARY && selectedLibraryTab == LibraryCategoryTab.ARTISTS && selectedArtist == null && !isSelectionMode
                val isShowingAlbumsTab = view == ActiveView.LIBRARY && selectedLibraryTab == LibraryCategoryTab.ALBUMS && selectedAlbum == null && !isSelectionMode
                val isShowingGenresTab = view == ActiveView.LIBRARY && selectedLibraryTab == LibraryCategoryTab.GENRES && selectedGenre == null && !isSelectionMode

                if (isShowingPlaylistsTab) {
                    LibraryPlaylistsList(
                        playlists = allPlaylists,
                        allTracks = musicTracksClean,
                        listState = playlistsListState,
                        theme = theme,
                        onCreatePlaylist = { onOpenCreatePlaylist?.invoke() },
                        onSelectPlaylist = { pl ->
                            selectedPlaylistId = pl.id
                            tabBarOffsetPx = 0f
                        }
                    )
                } else if (isShowingFoldersTab) {
                    val folderItems = remember(folderGroups) {
                        folderGroups.entries.map { (name, list) ->
                            LibraryGroupItem(
                                key = name,
                                title = name,
                                subtitle = "${list.size} ${if (list.size == 1) "song" else "songs"}"
                            )
                        }
                    }
                    LibraryGroupsList(
                        groups = folderItems,
                        listState = foldersListState,
                        fallbackIcon = libraryTabIcon(LibraryCategoryTab.FOLDERS),
                        emptyMessage = "No folders found",
                        emptySubMessage = "Music folders on your device will appear here.",
                        theme = theme,
                        rowTagPrefix = "library_folder",
                        onSelectGroup = { item ->
                            selectedFolder = item.key
                            tabBarOffsetPx = 0f
                        }
                    )
                } else if (isShowingArtistsTab) {
                    LibraryGroupsList(
                        groups = artistGroups,
                        listState = artistsListState,
                        fallbackIcon = libraryTabIcon(LibraryCategoryTab.ARTISTS),
                        emptyMessage = "No artists found",
                        emptySubMessage = "Artists from your music library will appear here.",
                        theme = theme,
                        rowTagPrefix = "library_artist",
                        onSelectGroup = { item ->
                            selectedArtist = item.key
                            tabBarOffsetPx = 0f
                        }
                    )
                } else if (isShowingAlbumsTab) {
                    LibraryGroupsList(
                        groups = albumGroups,
                        listState = albumsListState,
                        fallbackIcon = libraryTabIcon(LibraryCategoryTab.ALBUMS),
                        emptyMessage = "No albums found",
                        emptySubMessage = "Albums from your music library will appear here.",
                        theme = theme,
                        rowTagPrefix = "library_album",
                        onSelectGroup = { item ->
                            selectedAlbum = item.key
                            tabBarOffsetPx = 0f
                        }
                    )
                } else if (isShowingGenresTab) {
                    LibraryGroupsList(
                        groups = genreGroups,
                        listState = genresListState,
                        fallbackIcon = libraryTabIcon(LibraryCategoryTab.GENRES),
                        emptyMessage = "No genres found",
                        emptySubMessage = "Genres from your song tags will appear here.",
                        theme = theme,
                        rowTagPrefix = "library_genre",
                        onSelectGroup = { item ->
                            selectedGenre = item.key
                            tabBarOffsetPx = 0f
                        }
                    )
                } else {
                    // Song list
                    if (finalTracks.isEmpty()) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(32.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.MusicNote,
                                    contentDescription = null,
                                    tint = theme.textSecondary.copy(alpha = 0.5f),
                                    modifier = Modifier.size(52.dp)
                                )
                                Text(
                                    text = if (selectionSearchQuery.isNotEmpty()) {
                                        "No songs matching '$selectionSearchQuery'"
                                    } else when (view) {
                                        ActiveView.MOST_PLAY -> "Songs you play all the way to the end will be counted here."
                                        ActiveView.RECENT_PLAY -> "Songs you play will show up here."
                                        ActiveView.FAVORITE -> "Tap the heart on a song to add it here."
                                        else -> "No songs found in this category"
                                    },
                                    color = theme.textPrimary,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    textAlign = androidx.compose.ui.text.style.TextAlign.Center
                                )
                                Text(
                                    text = if (!hasAudioPermission) {
                                        "Allow audio permission to display songs saved on your phone."
                                    } else if (view == ActiveView.MOST_PLAY) {
                                        "Play tracks to the end to build your Most Played playlist."
                                    } else {
                                        "Tap Rescan Songs or open an MP3/FLAC file directly from your phone."
                                    },
                                    color = theme.textSecondary,
                                    fontSize = 12.sp,
                                    textAlign = androidx.compose.ui.text.style.TextAlign.Center
                                )

                                Spacer(modifier = Modifier.height(4.dp))

                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    if (!hasAudioPermission && onRequestAudioPermission != null) {
                                        Button(
                                            onClick = onRequestAudioPermission,
                                            colors = ButtonDefaults.buttonColors(
                                                containerColor = theme.accentColor,
                                                contentColor = Color.Black
                                            ),
                                            modifier = Modifier
                                                .heightIn(min = 48.dp)
                                                .testTag("btn_empty_grant_permission")
                                        ) {
                                            Text("Allow Music Access", fontWeight = FontWeight.Bold)
                                        }
                                    } else if (onOpenScan != null && (view == ActiveView.LIBRARY || view == ActiveView.RECENT_ADD || view == ActiveView.FOLDER)) {
                                        Button(
                                            onClick = onOpenScan,
                                            colors = ButtonDefaults.buttonColors(
                                                containerColor = theme.accentColor,
                                                contentColor = Color.Black
                                            ),
                                            modifier = Modifier
                                                .heightIn(min = 48.dp)
                                                .testTag("btn_empty_rescan")
                                        ) {
                                            Text("Rescan Songs", fontWeight = FontWeight.Bold)
                                        }
                                    }
                                    if (onPickAudioFile != null && (view == ActiveView.LIBRARY || view == ActiveView.RECENT_ADD || view == ActiveView.FOLDER)) {
                                        OutlinedButton(
                                            onClick = onPickAudioFile,
                                            modifier = Modifier
                                                .heightIn(min = 48.dp)
                                                .testTag("btn_empty_pick_file")
                                        ) {
                                            Text("Open File", color = theme.textPrimary)
                                        }
                                    }
                                }
                            }
                        }
                    } else {
                        val listState = songsListState
                        val coroutineScope = rememberCoroutineScope()
                        val showAlphabetScroller = finalTracks.size >= 4 &&
                            !isSelectionMode &&
                            view != ActiveView.MOST_PLAY &&
                            view != ActiveView.RECENT_PLAY &&
                            !(view == ActiveView.RECENT_ADD && sortBy == "date_added")
                        val currentTrackIndex = remember(finalTracks, currentTrackId) {
                            if (currentTrackId == null) -1 else finalTracks.indexOfFirst { it.id == currentTrackId }
                        }
                        val goldHighlight = Color(0xFFFFD700)

                        Box(modifier = Modifier.fillMaxSize()) {
                            LazyColumn(
                                state = listState,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(start = 8.dp, end = if (showAlphabetScroller) 26.dp else 8.dp)
                            ) {
                                itemsIndexed(
                                    finalTracks,
                                    key = { index, it -> "${it.id}_$index" },
                                    contentType = { _, _ -> "track_row" }
                                ) { index, track ->
                                    val isCurrent = track.id == currentTrackId
                                    val isSelected = selectedTrackIds.contains(track.id)

                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(6.dp))
                                            .background(
                                                if (isSelected) theme.accentColor.copy(alpha = 0.22f)
                                                else if (isCurrent) goldHighlight.copy(alpha = 0.18f)
                                                else Color.Transparent
                                            )
                                            .combinedClickable(
                                                onClick = {
                                                    if (isSelectionMode) {
                                                        selectedTrackIds = if (selectedTrackIds.contains(track.id)) {
                                                            selectedTrackIds - track.id
                                                        } else {
                                                            selectedTrackIds + track.id
                                                        }
                                                    } else {
                                                        onPlayTrack(track, finalTracks)
                                                    }
                                                },
                                                onLongClick = {
                                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                    if (!isSelectionMode) {
                                                        isSelectionMode = true
                                                        selectedTrackIds = setOf(track.id)
                                                    } else {
                                                        selectedTrackIds = if (selectedTrackIds.contains(track.id)) {
                                                            selectedTrackIds - track.id
                                                        } else {
                                                            selectedTrackIds + track.id
                                                        }
                                                    }
                                                }
                                            )
                                            .padding(horizontal = 6.dp, vertical = 4.dp)
                                            .testTag("track_item_${track.id}"),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            // Prominent Rank Index for Most Played (top playing numbers) and Recent Play (new play music)
                                            if (view == ActiveView.MOST_PLAY || view == ActiveView.RECENT_PLAY) {
                                                val rankNum = index + 1
                                                val rankColor = when {
                                                    view == ActiveView.MOST_PLAY && rankNum == 1 -> Color(0xFFF59E0B) // Shiny Gold #1
                                                    view == ActiveView.MOST_PLAY && rankNum == 2 -> Color(0xFFE2E8F0) // Silver #2
                                                    view == ActiveView.MOST_PLAY && rankNum == 3 -> Color(0xFFCD7F32) // Bronze #3
                                                    view == ActiveView.RECENT_PLAY && rankNum == 1 -> Color(0xFF22C55E) // Emerald Green for #1 New Play
                                                    else -> theme.textSecondary.copy(alpha = 0.85f)
                                                }
                                                Box(
                                                    modifier = Modifier
                                                        .width(34.dp)
                                                        .padding(end = 4.dp),
                                                    contentAlignment = Alignment.CenterStart
                                                ) {
                                                    Text(
                                                        text = "#$rankNum",
                                                        color = rankColor,
                                                        fontSize = if (rankNum <= 3) 13.sp else 12.sp,
                                                        fontWeight = if (rankNum <= 3) FontWeight.ExtraBold else FontWeight.SemiBold
                                                    )
                                                }
                                            }

                                            // Artwork (Compact 38dp thumbnail)
                                            Box(
                                                modifier = Modifier
                                                    .size(38.dp)
                                                    .clip(RoundedCornerShape(5.dp))
                                                    .background(Color(0xFF27272A)),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                if (track.coverArt.isNotEmpty()) {
                                                    val thumbReq = remember(track.coverArt, context) {
                                                        ImageRequest.Builder(context)
                                                            .data(track.coverArt)
                                                            .size(96, 96)
                                                            .precision(Precision.INEXACT)
                                                            .crossfade(false)
                                                            .build()
                                                    }
                                                    AsyncImage(
                                                        model = thumbReq,
                                                        contentDescription = track.title,
                                                        modifier = Modifier.fillMaxSize(),
                                                        contentScale = ContentScale.Crop
                                                    )
                                                } else {
                                                    Icon(
                                                        imageVector = Icons.Default.MusicNote,
                                                        contentDescription = null,
                                                        tint = Color.White.copy(alpha = 0.7f),
                                                        modifier = Modifier.size(20.dp)
                                                    )
                                                }

                                                if (isCurrent) {
                                                    Box(
                                                        modifier = Modifier
                                                            .fillMaxSize()
                                                            .background(Color.Black.copy(alpha = 0.45f)),
                                                        contentAlignment = Alignment.Center
                                                    ) {
                                                        Icon(
                                                            imageVector = Icons.Default.Equalizer,
                                                            contentDescription = "Playing",
                                                            tint = goldHighlight,
                                                            modifier = Modifier.size(18.dp)
                                                        )
                                                    }
                                                }
                                            }

                                            Spacer(modifier = Modifier.width(10.dp))

                                            Column(
                                                modifier = Modifier.weight(1f),
                                                verticalArrangement = Arrangement.Center
                                            ) {
                                                Text(
                                                    text = track.title,
                                                    color = if (isCurrent) goldHighlight else theme.textPrimary,
                                                    fontSize = 13.5.sp,
                                                    fontWeight = if (isCurrent || isSelected) FontWeight.Bold else FontWeight.Medium,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )

                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                                ) {
                                                    Text(
                                                        text = if (track.artist == "<unknown>") "Unknown Artist" else track.artist,
                                                        color = theme.textSecondary,
                                                        fontSize = 11.5.sp,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis,
                                                        modifier = Modifier.weight(1f, fill = false)
                                                    )

                                                    Text(
                                                        text = "• ${formatTrackDuration(track.duration)}",
                                                        color = theme.textSecondary.copy(alpha = 0.7f),
                                                        fontSize = 10.5.sp
                                                    )
                                                }
                                            }
                                        }

                                        // Right side: In selection mode, square checkbox matching Screenshot_20260921-102237.jpg
                                        if (isSelectionMode) {
                                            Box(
                                                modifier = Modifier
                                                    .padding(end = 6.dp)
                                                    .size(22.dp)
                                                    .clip(RoundedCornerShape(4.dp))
                                                    .border(
                                                        width = if (isSelected) 0.dp else 1.5.dp,
                                                        color = if (isSelected) Color.Transparent else Color.White.copy(alpha = 0.75f),
                                                        shape = RoundedCornerShape(4.dp)
                                                    )
                                                    .background(if (isSelected) theme.accentColor else Color.Transparent),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                if (isSelected) {
                                                    Icon(
                                                        imageVector = Icons.Default.Check,
                                                        contentDescription = "Selected",
                                                        tint = Color.White,
                                                        modifier = Modifier.size(16.dp)
                                                    )
                                                }
                                            }
                                        } else {
                                            // Actions (Play Count, Favorite & 3-dot More options)
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                // Headphone icon + number of times played / Recent relative timestamp
                                                if (view == ActiveView.MOST_PLAY || track.playCount > 0) {
                                                    Surface(
                                                        shape = RoundedCornerShape(12.dp),
                                                        color = if (view == ActiveView.MOST_PLAY) theme.accentColor.copy(alpha = 0.16f) else Color.White.copy(alpha = 0.08f),
                                                        border = BorderStroke(
                                                            1.dp,
                                                            if (view == ActiveView.MOST_PLAY) theme.accentColor.copy(alpha = 0.45f) else Color.White.copy(alpha = 0.12f)
                                                        ),
                                                        modifier = Modifier.padding(end = 6.dp)
                                                    ) {
                                                        Text(
                                                            text = "\uD83C\uDFA7 ${track.playCount}${if (view == ActiveView.MOST_PLAY) " plays" else ""}",
                                                            color = if (view == ActiveView.MOST_PLAY) theme.accentColor else theme.textSecondary,
                                                            fontWeight = FontWeight.Bold,
                                                            fontSize = 11.5.sp,
                                                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.5.dp)
                                                        )
                                                    }
                                                } else if (view == ActiveView.RECENT_PLAY && track.lastPlayed > 0L) {
                                                    Surface(
                                                        shape = RoundedCornerShape(12.dp),
                                                        color = Color(0xFF22C55E).copy(alpha = 0.14f),
                                                        border = BorderStroke(1.dp, Color(0xFF22C55E).copy(alpha = 0.35f)),
                                                        modifier = Modifier.padding(end = 6.dp)
                                                    ) {
                                                        Text(
                                                            text = formatRelativeTime(track.lastPlayed),
                                                            color = Color(0xFF22C55E),
                                                            fontWeight = FontWeight.Bold,
                                                            fontSize = 11.sp,
                                                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.5.dp)
                                                        )
                                                    }
                                                }

                                                IconButton(
                                                    onClick = { onToggleFavorite(track.id) }
                                                ) {
                                                    Icon(
                                                        imageVector = if (track.isFavorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                                                        contentDescription = "Favorite",
                                                        tint = if (track.isFavorite) Color(0xFFF43F5E) else theme.textSecondary,
                                                        modifier = Modifier.size(18.dp)
                                                    )
                                                }

                                                // Every music from the side of most play has its own three side dot
                                                IconButton(
                                                    onClick = { activeTrackForMenu = track },
                                                    modifier = Modifier.testTag("btn_more_${track.id}")
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Default.MoreVert,
                                                        contentDescription = "Track options",
                                                        tint = theme.textSecondary,
                                                        modifier = Modifier.size(18.dp)
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            if (showAlphabetScroller) {
                                AlphabetFastScroller(
                                    tracks = finalTracks,
                                    listState = listState,
                                    theme = theme,
                                    modifier = Modifier
                                        .align(Alignment.CenterEnd)
                                        .padding(vertical = 4.dp)
                                )
                            }

                            // Floating locate currently playing music button (bottom-right, left of fast scroller)
                            if (currentTrackIndex >= 0 && !isSelectionMode) {
                                Surface(
                                    onClick = {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        coroutineScope.launch {
                                            listState.animateScrollToItem(index = currentTrackIndex)
                                        }
                                    },
                                    shape = CircleShape,
                                    color = Color.Black.copy(alpha = 0.65f),
                                    border = BorderStroke(1.2.dp, goldHighlight.copy(alpha = 0.78f)),
                                    shadowElevation = 6.dp,
                                    modifier = Modifier
                                        .align(Alignment.BottomEnd)
                                        .padding(
                                            end = if (showAlphabetScroller) 34.dp else 16.dp,
                                            bottom = 18.dp
                                        )
                                        .size(48.dp)
                                        .testTag("btn_locate_playing_track")
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = Icons.Default.GpsFixed,
                                            contentDescription = "Locate currently playing track",
                                            tint = goldHighlight,
                                            modifier = Modifier.size(22.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Selection Mode Bottom Bar (Screenshot_20260921-102237.jpg: Play, Add to, Enqueue, Favorite, More)
            if (isSelectionMode) {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding(),
                    color = theme.headerBg.copy(alpha = 0.98f),
                    tonalElevation = 8.dp,
                    shadowElevation = 8.dp
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        // 1. Play
                        SelectionActionButton(
                            icon = Icons.Default.PlayCircleOutline,
                            label = "Play",
                            theme = theme,
                            onClick = {
                                if (selectedTrackIds.isEmpty()) {
                                    Toast.makeText(context, "Please select songs first", Toast.LENGTH_SHORT).show()
                                } else {
                                    val selTracks = displayTracks.filter { it.id in selectedTrackIds }
                                    if (selTracks.isNotEmpty()) {
                                        if (onPlayTracks != null) onPlayTracks(selTracks)
                                        else onPlayTrack(selTracks.first(), selTracks)
                                    }
                                    isSelectionMode = false
                                    selectedTrackIds = emptySet()
                                }
                            }
                        )

                        // 2. Add to
                        SelectionActionButton(
                            icon = Icons.Default.AddBox,
                            label = "Add to",
                            theme = theme,
                            onClick = {
                                if (selectedTrackIds.isEmpty()) {
                                    Toast.makeText(context, "Please select songs first", Toast.LENGTH_SHORT).show()
                                } else {
                                    showBatchPlaylistPicker = true
                                }
                            }
                        )

                        // 3. Enqueue
                        SelectionActionButton(
                            icon = Icons.AutoMirrored.Filled.QueueMusic,
                            label = "Enqueue",
                            theme = theme,
                            onClick = {
                                if (selectedTrackIds.isEmpty()) {
                                    Toast.makeText(context, "Please select songs first", Toast.LENGTH_SHORT).show()
                                } else {
                                    val selTracks = displayTracks.filter { it.id in selectedTrackIds }
                                    if (onEnqueueTracks != null) {
                                        onEnqueueTracks(selTracks)
                                    } else {
                                        Toast.makeText(context, "Added ${selTracks.size} songs to queue", Toast.LENGTH_SHORT).show()
                                    }
                                    isSelectionMode = false
                                    selectedTrackIds = emptySet()
                                }
                            }
                        )

                        // 4. Favorite
                        SelectionActionButton(
                            icon = Icons.Default.FavoriteBorder,
                            label = "Favorite",
                            theme = theme,
                            onClick = {
                                if (selectedTrackIds.isEmpty()) {
                                    Toast.makeText(context, "Please select songs first", Toast.LENGTH_SHORT).show()
                                } else {
                                    if (onAddTracksToFavorites != null) {
                                        onAddTracksToFavorites(selectedTrackIds.toList())
                                    } else {
                                        selectedTrackIds.forEach { onToggleFavorite(it) }
                                        Toast.makeText(context, "Added ${selectedTrackIds.size} songs to Favorites", Toast.LENGTH_SHORT).show()
                                    }
                                    isSelectionMode = false
                                    selectedTrackIds = emptySet()
                                }
                            }
                        )

                        // 5. Delete (Direct action for marked songs)
                        SelectionActionButton(
                            icon = Icons.Default.DeleteForever,
                            label = "Delete",
                            theme = theme,
                            iconTint = Color(0xFFF43F5E),
                            textColor = Color(0xFFF43F5E),
                            onClick = {
                                if (selectedTrackIds.isEmpty()) {
                                    Toast.makeText(context, "Please select songs first", Toast.LENGTH_SHORT).show()
                                } else {
                                    showBatchDeleteConfirm = true
                                }
                            }
                        )

                        // 6. More (3 vertical dots)
                        Box {
                            SelectionActionButton(
                                icon = Icons.Default.MoreVert,
                                label = "More",
                                theme = theme,
                                onClick = { showBatchMoreMenu = true }
                            )

                            DropdownMenu(
                                expanded = showBatchMoreMenu,
                                onDismissRequest = { showBatchMoreMenu = false },
                                modifier = Modifier.background(theme.sidebarBg)
                            ) {
                                DropdownMenuItem(
                                    text = { Text("Share", color = theme.textPrimary) },
                                    leadingIcon = {
                                        Icon(Icons.Default.Share, contentDescription = null, tint = theme.accentColor)
                                    },
                                    onClick = {
                                        showBatchMoreMenu = false
                                        if (selectedTrackIds.isEmpty()) {
                                            Toast.makeText(context, "Please select songs first", Toast.LENGTH_SHORT).show()
                                        } else {
                                            val selTracks = displayTracks.filter { it.id in selectedTrackIds }
                                            shareSelectedTracks(context, selTracks)
                                            isSelectionMode = false
                                            selectedTrackIds = emptySet()
                                        }
                                    }
                                )

                                DropdownMenuItem(
                                    text = { Text("Delete from device", color = Color(0xFFF43F5E)) },
                                    leadingIcon = {
                                        Icon(Icons.Default.DeleteForever, contentDescription = null, tint = Color(0xFFF43F5E))
                                    },
                                    onClick = {
                                        showBatchMoreMenu = false
                                        if (selectedTrackIds.isEmpty()) {
                                            Toast.makeText(context, "Please select songs first", Toast.LENGTH_SHORT).show()
                                        } else {
                                            showBatchDeleteConfirm = true
                                        }
                                    }
                                )

                                HorizontalDivider(color = theme.headerBorder.copy(alpha = 0.3f))

                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            if (selectedTrackIds.size == finalTracks.size) "Deselect all" else "Select all",
                                            color = theme.textPrimary
                                        )
                                    },
                                    leadingIcon = {
                                        Icon(Icons.AutoMirrored.Filled.PlaylistAddCheck, contentDescription = null, tint = theme.accentColor)
                                    },
                                    onClick = {
                                        showBatchMoreMenu = false
                                        if (selectedTrackIds.size == finalTracks.size) {
                                            selectedTrackIds = emptySet()
                                        } else {
                                            selectedTrackIds = finalTracks.map { it.id }.toSet()
                                        }
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }
    }

        // Track Options Bottom Sheet / Dialog
        activeTrackForMenu?.let { tr ->
            AlertDialog(
                onDismissRequest = { activeTrackForMenu = null },
                containerColor = theme.sidebarBg,
                title = {
                    Text(
                        text = tr.title,
                        color = theme.textPrimary,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                text = {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        TrackActionRow(
                            icon = Icons.AutoMirrored.Filled.QueueMusic,
                            title = "Play Next",
                            onClick = {
                                activeTrackForMenu = null
                                onPlayNext?.invoke(tr)
                                Toast.makeText(context, "\"${tr.title}\" will play next", Toast.LENGTH_SHORT).show()
                            },
                            theme = theme
                        )

                        TrackActionRow(
                            icon = Icons.Default.QueueMusic,
                            title = "Add to Playlist",
                            onClick = {
                                activeTrackForMenu = null
                                showPlaylistPickerForTrack = tr
                            },
                            theme = theme
                        )

                        TrackActionRow(
                            icon = Icons.Default.NotificationsActive,
                            title = "Set as Ringtone",
                            onClick = {
                                activeTrackForMenu = null
                                com.sonance.musicplayer.util.RingtoneHelper.setAsRingtoneImmediately(context, tr)
                            },
                            theme = theme
                        )

                        TrackActionRow(
                            icon = Icons.Default.ContentCut,
                            title = "Music Cutter & Trimmer",
                            onClick = {
                                activeTrackForMenu = null
                                onOpenMusicTrim(tr)
                            },
                            theme = theme
                        )

                        TrackActionRow(
                            icon = Icons.Default.RepeatOne,
                            title = "Loop This Song",
                            onClick = {
                                activeTrackForMenu = null
                                Toast.makeText(context, "Looping: ${tr.title}", Toast.LENGTH_SHORT).show()
                                onPlayTrack(tr, listOf(tr))
                            },
                            theme = theme
                        )

                        TrackActionRow(
                            icon = Icons.Default.Subtitles,
                            title = "View / Edit Lyrics",
                            onClick = {
                                activeTrackForMenu = null
                                onOpenLyrics(tr)
                            },
                            theme = theme
                        )

                        TrackActionRow(
                            icon = Icons.Default.Delete,
                            title = "Delete Music",
                            onClick = {
                                activeTrackForMenu = null
                                trackToDeletePermanently = tr
                            },
                            theme = theme,
                            tint = Color(0xFFF43F5E)
                        )
                    }
                },
                confirmButton = {
                    TextButton(onClick = { activeTrackForMenu = null }) {
                        Text("Close", color = theme.accentColor)
                    }
                }
            )
        }

        // Permanent Delete Confirmation Dialog
        trackToDeletePermanently?.let { tr ->
            AlertDialog(
                onDismissRequest = { trackToDeletePermanently = null },
                containerColor = theme.sidebarBg,
                icon = {
                    Icon(
                        imageVector = Icons.Default.DeleteForever,
                        contentDescription = null,
                        tint = Color(0xFFF43F5E),
                        modifier = Modifier.size(32.dp)
                    )
                },
                title = {
                    Text(
                        text = "Delete Music Permanently?",
                        color = theme.textPrimary,
                        fontWeight = FontWeight.Bold,
                        fontSize = 18.sp
                    )
                },
                text = {
                    Text(
                        text = "Do you want to delete '${tr.title}' permanently from your device? This file will be removed permanently and cannot be recovered.",
                        color = theme.textSecondary,
                        fontSize = 14.sp
                    )
                },
                confirmButton = {
                    Button(
                        onClick = {
                            trackToDeletePermanently = null
                            onDeleteTrack(tr.id)
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFF43F5E))
                    ) {
                        Text("Yes, Delete Permanently", color = Color.White, fontWeight = FontWeight.Bold)
                    }
                },
                dismissButton = {
                    TextButton(onClick = { trackToDeletePermanently = null }) {
                        Text("Cancel", color = theme.textSecondary)
                    }
                }
            )
        }

        // Add to Playlist Picker
        showPlaylistPickerForTrack?.let { tr ->
            AlertDialog(
                onDismissRequest = { showPlaylistPickerForTrack = null },
                containerColor = theme.sidebarBg,
                title = {
                    Text("Add to Playlist", color = theme.textPrimary, fontWeight = FontWeight.Bold)
                },
                text = {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        allPlaylists.forEach { pl ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable {
                                        onAddToPlaylist(tr.id, pl.id)
                                        showPlaylistPickerForTrack = null
                                    }
                                    .padding(vertical = 10.dp, horizontal = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Default.QueueMusic,
                                    contentDescription = null,
                                    tint = theme.accentColor,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                                Text(
                                    text = pl.name,
                                    color = theme.textPrimary,
                                    fontSize = 14.sp
                                )
                            }
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = { showPlaylistPickerForTrack = null }) {
                        Text("Cancel", color = theme.accentColor)
                    }
                }
            )
        }

        // Multi-Select Batch Delete Confirmation Dialog
        if (showBatchDeleteConfirm) {
            AlertDialog(
                onDismissRequest = { showBatchDeleteConfirm = false },
                containerColor = theme.sidebarBg,
                icon = {
                    Icon(
                        imageVector = Icons.Default.DeleteForever,
                        contentDescription = null,
                        tint = Color(0xFFF43F5E),
                        modifier = Modifier.size(32.dp)
                    )
                },
                title = {
                    Text(
                        text = "Delete ${selectedTrackIds.size} Songs Permanently?",
                        color = theme.textPrimary,
                        fontWeight = FontWeight.Bold,
                        fontSize = 18.sp
                    )
                },
                text = {
                    Text(
                        text = "Do you want to delete ${selectedTrackIds.size} selected songs permanently from your device? This will permanently delete the audio files from storage and cannot be undone.",
                        color = theme.textSecondary,
                        fontSize = 14.sp
                    )
                },
                confirmButton = {
                    Button(
                        onClick = {
                            val ids = selectedTrackIds.toList()
                            showBatchDeleteConfirm = false
                            isSelectionMode = false
                            selectedTrackIds = emptySet()
                            if (onDeleteTracks != null) {
                                onDeleteTracks(ids)
                            } else {
                                ids.forEach { onDeleteTrack(it) }
                                Toast.makeText(context, "Deleted ${ids.size} songs permanently", Toast.LENGTH_SHORT).show()
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFF43F5E))
                    ) {
                        Text("Delete Permanently", color = Color.White, fontWeight = FontWeight.Bold)
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showBatchDeleteConfirm = false }) {
                        Text("Cancel", color = theme.textSecondary)
                    }
                }
            )
        }

        // Multi-Select Batch Add to Playlist Dialog
        if (showBatchPlaylistPicker) {
            AlertDialog(
                onDismissRequest = { showBatchPlaylistPicker = false },
                containerColor = theme.sidebarBg,
                title = {
                    Text("Add ${selectedTrackIds.size} Songs to Playlist", color = theme.textPrimary, fontWeight = FontWeight.Bold)
                },
                text = {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        if (allPlaylists.isEmpty()) {
                            Text(
                                text = "No playlists found. Create one from the Playlists tab.",
                                color = theme.textSecondary,
                                fontSize = 13.sp,
                                modifier = Modifier.padding(vertical = 8.dp)
                            )
                        } else {
                            allPlaylists.forEach { pl ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(8.dp))
                                        .clickable {
                                            val ids = selectedTrackIds.toList()
                                            if (onAddTracksToPlaylist != null) {
                                                onAddTracksToPlaylist(ids, pl.id)
                                            } else {
                                                ids.forEach { onAddToPlaylist(it, pl.id) }
                                            }
                                            Toast.makeText(context, "Added ${ids.size} songs to ${pl.name}", Toast.LENGTH_SHORT).show()
                                            showBatchPlaylistPicker = false
                                            isSelectionMode = false
                                            selectedTrackIds = emptySet()
                                        }
                                        .padding(vertical = 10.dp, horizontal = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.QueueMusic,
                                        contentDescription = null,
                                        tint = theme.accentColor,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Text(
                                        text = pl.name,
                                        color = theme.textPrimary,
                                        fontSize = 14.sp
                                    )
                                }
                            }
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = { showBatchPlaylistPicker = false }) {
                        Text("Cancel", color = theme.accentColor)
                    }
                }
            )
        }
    }

@Composable
private fun SelectionActionButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    theme: ThemeConfig,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    iconTint: Color = theme.textPrimary,
    textColor: Color = theme.textSecondary
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = iconTint,
            modifier = Modifier.size(22.dp)
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = label,
            color = textColor,
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium
        )
    }
}

private fun shareSelectedTracks(context: Context, tracksToShare: List<Track>) {
    try {
        if (tracksToShare.isEmpty()) return
        if (tracksToShare.size == 1) {
            val track = tracksToShare.first()
            val uri: Uri = try {
                if (track.contentUri.startsWith("content://")) {
                    Uri.parse(track.contentUri)
                } else if (track.contentUri.isNotBlank()) {
                    val file = File(track.contentUri)
                    if (file.exists()) {
                        FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
                    } else Uri.parse(track.url)
                } else Uri.parse(track.url)
            } catch (_: Exception) {
                Uri.parse(track.url)
            }

            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                type = "audio/*"
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_SUBJECT, track.title)
                putExtra(Intent.EXTRA_TEXT, "${track.title} - ${track.artist}")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(Intent.createChooser(shareIntent, "Share music"))
        } else {
            val uris = ArrayList<Uri>()
            tracksToShare.forEach { track ->
                try {
                    val uri: Uri = if (track.contentUri.startsWith("content://")) {
                        Uri.parse(track.contentUri)
                    } else if (track.contentUri.isNotBlank()) {
                        val file = File(track.contentUri)
                        if (file.exists()) {
                            FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
                        } else Uri.parse(track.url)
                    } else Uri.parse(track.url)
                    uris.add(uri)
                } catch (_: Exception) {
                    uris.add(Uri.parse(track.url))
                }
            }
            val shareIntent = Intent(Intent.ACTION_SEND_MULTIPLE).apply {
                type = "audio/*"
                putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(Intent.createChooser(shareIntent, "Share ${tracksToShare.size} songs"))
        }
    } catch (e: Exception) {
        Toast.makeText(context, "Could not share audio: ${e.message}", Toast.LENGTH_SHORT).show()
    }
}

@Composable
private fun TrackActionRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    onClick: () -> Unit,
    theme: ThemeConfig,
    tint: Color? = null
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 10.dp, horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint ?: theme.textPrimary,
            modifier = Modifier.size(20.dp)
        )
        Spacer(modifier = Modifier.width(12.dp))
        Text(
            text = title,
            color = tint ?: theme.textPrimary,
            fontSize = 14.sp
        )
    }
}

internal fun formatTrackDuration(totalSeconds: Long): String {
    val safeSec = totalSeconds.coerceAtLeast(0L)
    val mins = safeSec / 60L
    val secs = safeSec % 60L
    return buildString(6) {
        append(mins)
        append(':')
        if (secs < 10L) append('0')
        append(secs)
    }
}

private fun formatRelativeTime(timestamp: Long): String {
    if (timestamp <= 0L) return "Recent"
    val diff = (System.currentTimeMillis() - timestamp).coerceAtLeast(0L)
    val seconds = diff / 1000
    val minutes = seconds / 60
    val hours = minutes / 60
    val days = hours / 24
    return when {
        seconds < 60 -> "Just now"
        minutes < 60 -> "${minutes}m ago"
        hours < 24 -> "${hours}h ago"
        days < 7 -> "${days}d ago"
        else -> "Recent"
    }
}
