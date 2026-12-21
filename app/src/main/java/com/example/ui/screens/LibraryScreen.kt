package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.VideoFile
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.SecondaryScrollableTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRowDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.audio.PlaybackUiState
import com.example.model.AudioTrack
import com.example.model.VideoItem
import com.example.ui.components.HighResAlbumArt
import com.example.ui.components.TrackRowCard
import com.example.ui.components.formatDurationMs
import com.example.ui.theme.LocalNeonAccents
import java.text.Collator
import java.text.Normalizer
import java.util.Locale

private enum class LibraryTab(val labelPt: String) {
    SONGS("Músicas"),
    ARTISTS("Artistas"),
    ALBUMS("Álbuns"),
    GENRES("Gêneros"),
    VIDEOS("Vídeos")
}

private data class ArtistGroup(
    val name: String,
    val artworkUri: String?,
    val albumCount: Int,
    val tracks: List<AudioTrack>
)

private data class AlbumGroup(
    val name: String,
    val artist: String,
    val artworkUri: String?,
    val tracks: List<AudioTrack>
)

private data class GenreGroup(
    val name: String,
    val tracks: List<AudioTrack>
)

private data class CollectionDetail(
    val title: String,
    val subtitle: String,
    val artworkUri: String?,
    val tracks: List<AudioTrack>
)

@Composable
fun LibraryScreen(
    localTracks: List<AudioTrack>,
    externalTracks: List<AudioTrack>,
    videos: List<VideoItem>,
    playbackState: PlaybackUiState,
    hasAudioPermission: Boolean,
    isScanning: Boolean,
    onRequestAudioPermission: () -> Unit,
    onRescanDevice: () -> Unit,
    onImportAudioFiles: () -> Unit,
    onImportVideoFiles: () -> Unit,
    onPlayTrack: (List<AudioTrack>, Int) -> Unit,
    onAddToPlaylist: (AudioTrack) -> Unit,
    onPlayVideo: (VideoItem) -> Unit,
    onDeleteVideo: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val accents = LocalNeonAccents.current
    val ptCollator = remember {
        Collator.getInstance(Locale("pt", "BR")).apply { strength = Collator.PRIMARY }
    }

    var selectedTabIndex by remember { mutableIntStateOf(0) }
    var searchExpanded by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var activeCollection by remember { mutableStateOf<CollectionDetail?>(null) }

    val allTracksSorted = remember(localTracks, externalTracks, searchQuery) {
        val combined = (localTracks + externalTracks).distinctBy { it.id }
        val q = searchQuery.trim()
        val filtered = if (q.isEmpty()) combined else combined.filter {
            it.title.contains(q, ignoreCase = true) ||
                it.artist.contains(q, ignoreCase = true) ||
                it.album.contains(q, ignoreCase = true) ||
                it.genre.contains(q, ignoreCase = true)
        }
        filtered.sortedWith { a, b -> ptCollator.compare(a.title, b.title) }
    }

    val filteredVideosSorted = remember(videos, searchQuery) {
        val q = searchQuery.trim()
        val filtered = if (q.isEmpty()) videos else videos.filter {
            it.title.contains(q, ignoreCase = true) ||
                it.formatLabel.contains(q, ignoreCase = true)
        }
        filtered.sortedWith { a, b -> ptCollator.compare(a.title, b.title) }
    }

    val artistGroups = remember(allTracksSorted) {
        allTracksSorted
            .groupBy { it.artist }
            .map { (artistName, list) ->
                ArtistGroup(
                    name = artistName,
                    artworkUri = list.firstOrNull { !it.artworkUri.isNullOrBlank() }?.artworkUri,
                    albumCount = list.map { it.album }.distinct().size,
                    tracks = list
                )
            }
            .sortedWith { a, b -> ptCollator.compare(a.name, b.name) }
    }

    val albumGroups = remember(allTracksSorted) {
        allTracksSorted
            .groupBy { "${it.album}||${it.artist}" }
            .map { (_, list) ->
                val first = list.first()
                AlbumGroup(
                    name = first.album,
                    artist = first.artist,
                    artworkUri = list.firstOrNull { !it.artworkUri.isNullOrBlank() }?.artworkUri,
                    tracks = list
                )
            }
            .sortedWith { a, b -> ptCollator.compare(a.name, b.name) }
    }

    val genreGroups = remember(allTracksSorted) {
        allTracksSorted
            .groupBy { it.genre.ifBlank { "Sem Gênero" } }
            .map { (genreName, list) ->
                GenreGroup(name = genreName, tracks = list)
            }
            .sortedWith { a, b ->
                when {
                    a.name == "Sem Gênero" && b.name != "Sem Gênero" -> 1
                    b.name == "Sem Gênero" && a.name != "Sem Gênero" -> -1
                    else -> ptCollator.compare(a.name, b.name)
                }
            }
    }

    // Focused sub-view for a selected Artist, Album, or Genre
    val detail = activeCollection
    if (detail != null) {
        BackHandler { activeCollection = null }
        CollectionDetailScreen(
            detail = detail,
            playbackState = playbackState,
            onBack = { activeCollection = null },
            onPlayTrack = onPlayTrack,
            onAddToPlaylist = onAddToPlaylist,
            modifier = modifier
        )
        return
    }

    Column(modifier = modifier.fillMaxSize()) {
        // Minimalist Header
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 20.dp, end = 8.dp, top = 12.dp, bottom = 4.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(accents.glowPrimary)
                )
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = "NeonFalls",
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onBackground
                )
            }

            IconButton(
                onClick = {
                    searchExpanded = !searchExpanded
                    if (!searchExpanded) searchQuery = ""
                },
                modifier = Modifier.testTag("toggle_search_button")
            ) {
                Icon(
                    imageVector = if (searchExpanded) Icons.Filled.Close else Icons.Filled.Search,
                    contentDescription = if (searchExpanded) "Fechar busca" else "Buscar músicas",
                    tint = if (searchExpanded) accents.glowPrimary else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            val isVideosTab = LibraryTab.entries[selectedTabIndex] == LibraryTab.VIDEOS

            if (!isVideosTab && allTracksSorted.isNotEmpty()) {
                IconButton(
                    onClick = { onPlayTrack(allTracksSorted.shuffled(), 0) },
                    modifier = Modifier.testTag("shuffle_all_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Shuffle,
                        contentDescription = "Tocar tudo no aleatório",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            IconButton(
                onClick = if (isVideosTab) onImportVideoFiles else onImportAudioFiles,
                modifier = Modifier.testTag(if (isVideosTab) "import_video_files_button" else "import_audio_files_button")
            ) {
                Icon(
                    imageVector = if (isVideosTab) Icons.Filled.VideoFile else Icons.Filled.AudioFile,
                    contentDescription = if (isVideosTab) "Adicionar vídeos MP4 ou MKV" else "Importar arquivos de música",
                    tint = if (isVideosTab) accents.glowPrimary else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (!isVideosTab) {
                IconButton(
                    onClick = onRescanDevice,
                    modifier = Modifier.testTag("rescan_library_button")
                ) {
                    if (isScanning) {
                        CircularProgressIndicator(
                            color = accents.glowPrimary,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(18.dp)
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Filled.Refresh,
                            contentDescription = "Atualizar biblioteca de músicas",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        // Expandable Minimalist Search Bar
        AnimatedVisibility(visible = searchExpanded) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("Buscar música, artista, álbum, gênero ou vídeo...") },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = accents.glowPrimary,
                    unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
                    focusedContainerColor = MaterialTheme.colorScheme.surface,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surface
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp)
                    .testTag("library_search_input")
            )
        }

        // Clean 5-Tab Bar: Músicas | Artistas | Álbuns | Gêneros | Vídeos
        val tabs = LibraryTab.entries
        SecondaryScrollableTabRow(
            selectedTabIndex = selectedTabIndex,
            edgePadding = 12.dp,
            containerColor = MaterialTheme.colorScheme.background,
            contentColor = accents.glowPrimary,
            indicator = {
                TabRowDefaults.SecondaryIndicator(
                    modifier = Modifier.tabIndicatorOffset(selectedTabIndex, matchContentSize = true),
                    height = 2.5.dp,
                    color = accents.glowPrimary
                )
            },
            divider = {
                HorizontalDivider(
                    thickness = 0.5.dp,
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
                )
            }
        ) {
            tabs.forEachIndexed { index, tab ->
                val selected = selectedTabIndex == index
                Tab(
                    selected = selected,
                    onClick = { selectedTabIndex = index },
                    text = {
                        Text(
                            text = tab.labelPt,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                            maxLines = 1
                        )
                    },
                    selectedContentColor = accents.glowPrimary,
                    unselectedContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.testTag("library_tab_${tab.name.lowercase()}")
                )
            }
        }

        val currentTab = tabs[selectedTabIndex]

        // Compact Permission Strip (only for audio tabs if permission isn't granted)
        if (!hasAudioPermission && currentTab != LibraryTab.VIDEOS) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(0.8.dp, accents.cardBorder),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                ) {
                    Text(
                        text = "Permita acesso às músicas locais (áudios do WhatsApp são ignorados).",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    OutlinedButton(
                        onClick = onRequestAudioPermission,
                        border = BorderStroke(1.dp, accents.glowPrimary),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        modifier = Modifier.testTag("grant_audio_permission_button")
                    ) {
                        Text("Permitir", color = accents.glowPrimary, style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
        }

        // Main Tab Content
        if (currentTab == LibraryTab.VIDEOS) {
            VideosTabContent(
                videos = filteredVideosSorted,
                hasSearch = searchQuery.isNotBlank(),
                onImportVideos = onImportVideoFiles,
                onPlayVideo = onPlayVideo,
                onDeleteVideo = onDeleteVideo,
                modifier = Modifier.weight(1f)
            )
        } else if (allTracksSorted.isEmpty()) {
            MinimalEmptyLibrary(
                hasSearch = searchQuery.isNotBlank(),
                hasPermission = hasAudioPermission,
                onImportAudioFiles = onImportAudioFiles,
                onRequestAudioPermission = onRequestAudioPermission,
                modifier = Modifier.weight(1f)
            )
        } else {
            when (currentTab) {
                LibraryTab.SONGS -> {
                    AlphabeticalSongsList(
                        tracks = allTracksSorted,
                        playbackState = playbackState,
                        onPlayTrack = onPlayTrack,
                        onAddToPlaylist = onAddToPlaylist,
                        modifier = Modifier.weight(1f)
                    )
                }

                LibraryTab.ARTISTS -> {
                    ArtistsTabList(
                        artists = artistGroups,
                        onSelectArtist = { artist ->
                            activeCollection = CollectionDetail(
                                title = artist.name,
                                subtitle = "${artist.albumCount} álbuns • ${artist.tracks.size} músicas",
                                artworkUri = artist.artworkUri,
                                tracks = artist.tracks
                            )
                        },
                        modifier = Modifier.weight(1f)
                    )
                }

                LibraryTab.ALBUMS -> {
                    AlbumsTabGrid(
                        albums = albumGroups,
                        onSelectAlbum = { album ->
                            activeCollection = CollectionDetail(
                                title = album.name,
                                subtitle = "${album.artist} • ${album.tracks.size} faixas",
                                artworkUri = album.artworkUri,
                                tracks = album.tracks
                            )
                        },
                        modifier = Modifier.weight(1f)
                    )
                }

                LibraryTab.GENRES -> {
                    GenresTabList(
                        genres = genreGroups,
                        onSelectGenre = { genre ->
                            activeCollection = CollectionDetail(
                                title = genre.name,
                                subtitle = "${genre.tracks.size} músicas",
                                artworkUri = genre.tracks.firstOrNull { !it.artworkUri.isNullOrBlank() }?.artworkUri,
                                tracks = genre.tracks
                            )
                        },
                        modifier = Modifier.weight(1f)
                    )
                }

                LibraryTab.VIDEOS -> Unit
            }
        }
    }
}

@Composable
private fun VideosTabContent(
    videos: List<VideoItem>,
    hasSearch: Boolean,
    onImportVideos: () -> Unit,
    onPlayVideo: (VideoItem) -> Unit,
    onDeleteVideo: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val accents = LocalNeonAccents.current

    if (videos.isEmpty()) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = modifier
                .fillMaxWidth()
                .padding(32.dp)
        ) {
            Icon(
                imageVector = Icons.Filled.Movie,
                contentDescription = null,
                tint = accents.glowPrimary.copy(alpha = 0.85f),
                modifier = Modifier.size(44.dp)
            )
            Spacer(modifier = Modifier.height(14.dp))
            Text(
                text = if (hasSearch) "Nenhum vídeo encontrado" else "Seus vídeos MP4 e MKV",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onBackground,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = if (hasSearch) {
                    "Tente buscar por outro nome de arquivo."
                } else {
                    "Adicione vídeos .MP4 ou .MKV do seu aparelho para assistir em tela cheia com controles neon."
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            if (!hasSearch) {
                Spacer(modifier = Modifier.height(18.dp))
                Button(
                    onClick = onImportVideos,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = accents.glowPrimary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    ),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.testTag("empty_add_videos_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.VideoFile,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Adicionar Vídeos (MP4 / MKV)")
                }
            }
        }
        return
    }

    LazyColumn(
        modifier = modifier.fillMaxWidth(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 120.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        items(videos, key = { it.id }) { video ->
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .clickable { onPlayVideo(video) }
                    .padding(vertical = 6.dp, horizontal = 4.dp)
                    .testTag("video_row_${video.id}")
            ) {
                // 16:9 Thumbnail Preview with Duration Overlay
                Box(
                    modifier = Modifier
                        .width(116.dp)
                        .height(66.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                ) {
                    if (!video.thumbnailUri.isNullOrBlank()) {
                        HighResAlbumArt(
                            artworkUri = video.thumbnailUri,
                            contentDescription = "Miniatura de ${video.title}",
                            cornerRadius = 12.dp,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier.fillMaxSize()
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Movie,
                                contentDescription = null,
                                tint = accents.glowPrimary.copy(alpha = 0.7f),
                                modifier = Modifier.size(28.dp)
                            )
                        }
                    }

                    // Subtle Play Indicator & Duration Pill
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .align(Alignment.Center)
                            .size(28.dp)
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.55f))
                    ) {
                        Icon(
                            imageVector = Icons.Filled.PlayArrow,
                            contentDescription = "Assistir",
                            tint = Color.White,
                            modifier = Modifier.size(18.dp)
                        )
                    }

                    if (video.durationMs > 0L) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = Color.Black.copy(alpha = 0.74f),
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .padding(4.dp)
                        ) {
                            Text(
                                text = formatDurationMs(video.durationMs),
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White,
                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.width(12.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = video.title,
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    val meta = buildString {
                        append(video.formatLabel)
                        video.resolutionLabel?.let { append(" • $it") }
                    }
                    Text(
                        text = meta,
                        style = MaterialTheme.typography.labelSmall,
                        color = accents.glowPrimary
                    )
                }

                IconButton(
                    onClick = { onDeleteVideo(video.id) },
                    modifier = Modifier.testTag("delete_video_${video.id}")
                ) {
                    Icon(
                        imageVector = Icons.Filled.DeleteOutline,
                        contentDescription = "Remover vídeo ${video.title}",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
            HorizontalDivider(
                thickness = 0.5.dp,
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)
            )
        }
    }
}

@Composable
private fun AlphabeticalSongsList(
    tracks: List<AudioTrack>,
    playbackState: PlaybackUiState,
    onPlayTrack: (List<AudioTrack>, Int) -> Unit,
    onAddToPlaylist: (AudioTrack) -> Unit,
    modifier: Modifier = Modifier
) {
    val accents = LocalNeonAccents.current
    val grouped = remember(tracks) {
        tracks.withIndex().groupBy { (_, track) -> initialLetterKey(track.title) }
    }

    LazyColumn(
        modifier = modifier.fillMaxWidth(),
        contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 120.dp)
    ) {
        grouped.forEach { (letter, indexedTracks) ->
            item(key = "header_$letter") {
                Text(
                    text = letter,
                    style = MaterialTheme.typography.labelMedium,
                    color = accents.glowPrimary,
                    modifier = Modifier.padding(start = 10.dp, top = 12.dp, bottom = 4.dp)
                )
            }
            items(
                items = indexedTracks,
                key = { it.value.id }
            ) { indexed ->
                TrackRowCard(
                    track = indexed.value,
                    isCurrentTrack = playbackState.currentTrack?.id == indexed.value.id,
                    isPlaying = playbackState.isPlaying,
                    onClick = { onPlayTrack(tracks, indexed.index) },
                    onAddToPlaylist = { onAddToPlaylist(indexed.value) }
                )
            }
        }
    }
}

@Composable
private fun ArtistsTabList(
    artists: List<ArtistGroup>,
    onSelectArtist: (ArtistGroup) -> Unit,
    modifier: Modifier = Modifier
) {
    val accents = LocalNeonAccents.current
    LazyColumn(
        modifier = modifier.fillMaxWidth(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 120.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        items(artists, key = { it.name }) { artist ->
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .clickable { onSelectArtist(artist) }
                    .padding(horizontal = 6.dp, vertical = 10.dp)
                    .testTag("artist_row_${artist.name}")
            ) {
                if (!artist.artworkUri.isNullOrBlank()) {
                    HighResAlbumArt(
                        artworkUri = artist.artworkUri,
                        contentDescription = "Foto de ${artist.name}",
                        cornerRadius = 50.dp,
                        modifier = Modifier.size(48.dp)
                    )
                } else {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(accents.glowPrimary.copy(alpha = 0.14f))
                    ) {
                        Text(
                            text = initialLetterKey(artist.name),
                            style = MaterialTheme.typography.titleMedium,
                            color = accents.glowPrimary
                        )
                    }
                }

                Spacer(modifier = Modifier.width(14.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = artist.name,
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${artist.albumCount} ${if (artist.albumCount == 1) "álbum" else "álbuns"} • ${artist.tracks.size} ${if (artist.tracks.size == 1) "música" else "músicas"}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Icon(
                    imageVector = Icons.Filled.ChevronRight,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f)
                )
            }
            HorizontalDivider(
                thickness = 0.5.dp,
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)
            )
        }
    }
}

@Composable
private fun AlbumsTabGrid(
    albums: List<AlbumGroup>,
    onSelectAlbum: (AlbumGroup) -> Unit,
    modifier: Modifier = Modifier
) {
    LazyVerticalGrid(
        columns = GridCells.Adaptive(minSize = 154.dp),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 120.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
        modifier = modifier.fillMaxWidth()
    ) {
        items(albums, key = { "${it.name}_${it.artist}" }) { album ->
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .clickable { onSelectAlbum(album) }
                    .testTag("album_tile_${album.name}")
            ) {
                HighResAlbumArt(
                    artworkUri = album.artworkUri,
                    contentDescription = "Capa do álbum ${album.name}",
                    cornerRadius = 16.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(1f)
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = album.name,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = album.artist,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun GenresTabList(
    genres: List<GenreGroup>,
    onSelectGenre: (GenreGroup) -> Unit,
    modifier: Modifier = Modifier
) {
    val accents = LocalNeonAccents.current
    LazyColumn(
        modifier = modifier.fillMaxWidth(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 120.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        items(genres, key = { it.name }) { genre ->
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(0.6.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .clickable { onSelectGenre(genre) }
                    .testTag("genre_row_${genre.name}")
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 14.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .width(4.dp)
                            .height(28.dp)
                            .clip(RoundedCornerShape(50))
                            .background(accents.glowPrimary)
                    )
                    Spacer(modifier = Modifier.width(14.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = genre.name,
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${genre.tracks.size} ${if (genre.tracks.size == 1) "música" else "músicas"}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Icon(
                        imageVector = Icons.Filled.ChevronRight,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
                    )
                }
            }
        }
    }
}

@Composable
private fun CollectionDetailScreen(
    detail: CollectionDetail,
    playbackState: PlaybackUiState,
    onBack: () -> Unit,
    onPlayTrack: (List<AudioTrack>, Int) -> Unit,
    onAddToPlaylist: (AudioTrack) -> Unit,
    modifier: Modifier = Modifier
) {
    val accents = LocalNeonAccents.current
    Column(modifier = modifier.fillMaxSize()) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 8.dp)
        ) {
            IconButton(onClick = onBack) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Voltar"
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = detail.title,
                    style = MaterialTheme.typography.titleLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = detail.subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = accents.glowPrimary,
                    maxLines = 1
                )
            }
            IconButton(onClick = { onPlayTrack(detail.tracks.shuffled(), 0) }) {
                Icon(
                    imageVector = Icons.Filled.Shuffle,
                    contentDescription = "Aleatório",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            IconButton(onClick = { onPlayTrack(detail.tracks, 0) }) {
                Icon(
                    imageVector = Icons.Filled.PlayArrow,
                    contentDescription = "Tocar tudo",
                    tint = accents.glowPrimary
                )
            }
        }

        LazyColumn(
            contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 120.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            if (!detail.artworkUri.isNullOrBlank()) {
                item(key = "detail_cover") {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 12.dp)
                    ) {
                        HighResAlbumArt(
                            artworkUri = detail.artworkUri,
                            contentDescription = detail.title,
                            cornerRadius = 20.dp,
                            modifier = Modifier.size(168.dp)
                        )
                    }
                }
            }
            itemsIndexed(detail.tracks, key = { _, t -> t.id }) { index, track ->
                TrackRowCard(
                    track = track,
                    isCurrentTrack = playbackState.currentTrack?.id == track.id,
                    isPlaying = playbackState.isPlaying,
                    onClick = { onPlayTrack(detail.tracks, index) },
                    onAddToPlaylist = { onAddToPlaylist(track) }
                )
            }
        }
    }
}

@Composable
private fun MinimalEmptyLibrary(
    hasSearch: Boolean,
    hasPermission: Boolean,
    onImportAudioFiles: () -> Unit,
    onRequestAudioPermission: () -> Unit,
    modifier: Modifier = Modifier
) {
    val accents = LocalNeonAccents.current
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
        modifier = modifier
            .fillMaxWidth()
            .padding(32.dp)
    ) {
        Icon(
            imageVector = if (hasSearch) Icons.Filled.Search else Icons.Filled.MusicNote,
            contentDescription = null,
            tint = accents.glowPrimary.copy(alpha = 0.85f),
            modifier = Modifier.size(44.dp)
        )
        Spacer(modifier = Modifier.height(14.dp))
        Text(
            text = if (hasSearch) "Nenhuma música encontrada" else "Sua biblioteca está limpa",
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onBackground,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = if (hasSearch) {
                "Tente buscar por outro título, artista, álbum ou gênero."
            } else {
                "Apenas músicas reais aparecem aqui (áudios do WhatsApp são filtrados automaticamente)."
            },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
        if (!hasSearch) {
            Spacer(modifier = Modifier.height(18.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(
                    onClick = onImportAudioFiles,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = accents.glowPrimary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    ),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Text("Importar Músicas")
                }
                if (!hasPermission) {
                    OutlinedButton(
                        onClick = onRequestAudioPermission,
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Text("Ler Aparelho")
                    }
                }
            }
        }
    }
}

private fun initialLetterKey(text: String): String {
    val first = text.trim().firstOrNull() ?: return "#"
    val normalized = Normalizer.normalize(first.toString(), Normalizer.Form.NFD)
        .replace(Regex("\\p{InCombiningDiacriticalMarks}+"), "")
        .uppercase(Locale.ROOT)
    val ch = normalized.firstOrNull() ?: return "#"
    return if (ch in 'A'..'Z') ch.toString() else "#"
}
