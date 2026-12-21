package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.CloudQueue
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Radio
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.audio.PlaybackUiState
import com.example.data.CuratedExternalPlaylist
import com.example.model.AudioTrack
import com.example.ui.components.FormatBadgePill
import com.example.ui.components.TrackRowCard
import com.example.ui.theme.LocalNeonAccents

@Composable
fun LibraryScreen(
    localTracks: List<AudioTrack>,
    externalTracks: List<AudioTrack>,
    favoriteIds: Set<String>,
    curatedExternalPlaylists: List<CuratedExternalPlaylist>,
    playbackState: PlaybackUiState,
    hasAudioPermission: Boolean,
    isScanning: Boolean,
    onRequestAudioPermission: () -> Unit,
    onRescanDevice: () -> Unit,
    onImportAudioFiles: () -> Unit,
    onPlayTrack: (List<AudioTrack>, Int) -> Unit,
    onAddToPlaylist: (AudioTrack) -> Unit,
    onPlayCuratedExternal: (CuratedExternalPlaylist) -> Unit,
    modifier: Modifier = Modifier
) {
    val accents = LocalNeonAccents.current
    var searchQuery by remember { mutableStateOf("") }
    var selectedTab by remember { mutableIntStateOf(0) } // 0=Todas, 1=Locais, 2=Externas, 3=Favoritas

    val allCombined = remember(localTracks, externalTracks) {
        (localTracks + externalTracks).distinctBy { it.id }
    }

    val filteredTracks = remember(selectedTab, searchQuery, allCombined, localTracks, externalTracks, favoriteIds) {
        val base = when (selectedTab) {
            1 -> localTracks
            2 -> externalTracks
            3 -> allCombined.filter { favoriteIds.contains(it.id) }
            else -> allCombined
        }
        val q = searchQuery.trim()
        if (q.isEmpty()) base
        else base.filter {
            it.title.contains(q, ignoreCase = true) ||
                it.artist.contains(q, ignoreCase = true) ||
                it.album.contains(q, ignoreCase = true)
        }
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 124.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Hero Studio Wave Banner
        item(key = "hero_banner") {
            Surface(
                shape = RoundedCornerShape(24.dp),
                border = BorderStroke(1.dp, accents.cardBorder),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(152.dp)
            ) {
                Box(modifier = Modifier.fillMaxSize()) {
                    Image(
                        painter = painterResource(id = R.drawable.img_hero_studio_wave_1797877084439),
                        contentDescription = "Banner estúdio NeonFalls Player",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    colors = listOf(
                                        Color.Black.copy(alpha = 0.25f),
                                        Color.Black.copy(alpha = 0.82f)
                                    )
                                )
                            )
                    )
                    Column(
                        verticalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(16.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            FormatBadgePill(label = "HI-RES AUDIO • 10-BAND DSP")
                            IconButton(
                                onClick = onRescanDevice,
                                modifier = Modifier.testTag("rescan_library_button")
                            ) {
                                if (isScanning) {
                                    CircularProgressIndicator(
                                        color = accents.glowPrimary,
                                        strokeWidth = 2.dp,
                                        modifier = Modifier.size(20.dp)
                                    )
                                } else {
                                    Icon(
                                        imageVector = Icons.Filled.Refresh,
                                        contentDescription = "Atualizar biblioteca local",
                                        tint = Color.White
                                    )
                                }
                            }
                        }

                        Column {
                            Text(
                                text = "NeonFalls Player",
                                style = MaterialTheme.typography.headlineMedium,
                                color = Color.White
                            )
                            Text(
                                text = "FLAC • MP3 • WAV • OPUS • OGG • AAC • Streams",
                                style = MaterialTheme.typography.labelSmall,
                                color = accents.glowPrimary
                            )
                        }
                    }
                }
            }
        }

        // Search Bar
        item(key = "search_bar") {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("Buscar músicas, artistas ou álbuns...") },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Filled.Search,
                        contentDescription = null,
                        tint = accents.glowPrimary
                    )
                },
                trailingIcon = if (searchQuery.isNotEmpty()) {
                    {
                        IconButton(onClick = { searchQuery = "" }) {
                            Icon(
                                imageVector = Icons.Filled.Clear,
                                contentDescription = "Limpar busca"
                            )
                        }
                    }
                } else null,
                singleLine = true,
                shape = RoundedCornerShape(18.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = accents.glowPrimary,
                    unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
                    focusedContainerColor = MaterialTheme.colorScheme.surface,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surface
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("library_search_input")
            )
        }

        // Quick Actions: Import Local Audio & Scan Permission Banner
        item(key = "quick_actions") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = onImportAudioFiles,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = accents.glowPrimary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    ),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("import_audio_files_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.AudioFile,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Importar Áudio", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }

                if (filteredTracks.isNotEmpty()) {
                    OutlinedButton(
                        onClick = {
                            val shuffled = filteredTracks.shuffled()
                            onPlayTrack(shuffled, 0)
                        },
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(1.dp, accents.glowPrimary),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("shuffle_all_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Shuffle,
                            contentDescription = null,
                            tint = accents.glowPrimary,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Aleatório", color = accents.glowPrimary)
                    }
                } else if (!hasAudioPermission) {
                    OutlinedButton(
                        onClick = onRequestAudioPermission,
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(1.dp, accents.glowPrimary),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("grant_audio_permission_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.FolderOpen,
                            contentDescription = null,
                            tint = accents.glowPrimary,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Ler Músicas", color = accents.glowPrimary)
                    }
                }
            }
        }

        // Permission callout if denied/not yet granted
        if (!hasAudioPermission) {
            item(key = "permission_banner") {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f),
                    border = BorderStroke(1.dp, accents.cardBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(14.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.LibraryMusic,
                            contentDescription = null,
                            tint = accents.glowPrimary,
                            modifier = Modifier.size(28.dp)
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Acesso à biblioteca local",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Permita ler seus arquivos FLAC, MP3, WAV e OGG automaticamente ou use 'Importar Áudio'.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        OutlinedButton(
                            onClick = onRequestAudioPermission,
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Text("Permitir")
                        }
                    }
                }
            }
        }

        // Curated External Hi-Fi Streams Strip (instant live audio playback + spectrum testing!)
        item(key = "hifi_external_strip") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Radio,
                        contentDescription = null,
                        tint = accents.glowPrimary,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "Estações Externas Hi-Fi (Ao Vivo)",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                }

                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    items(curatedExternalPlaylists) { curated ->
                        Surface(
                            onClick = { onPlayCuratedExternal(curated) },
                            shape = RoundedCornerShape(20.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, accents.cardBorder),
                            modifier = Modifier
                                .width(256.dp)
                                .testTag("curated_stream_${curated.name}")
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    FormatBadgePill(label = curated.qualityTag)
                                    Icon(
                                        imageVector = Icons.Filled.PlayArrow,
                                        contentDescription = "Tocar ${curated.name}",
                                        tint = accents.glowPrimary,
                                        modifier = Modifier.size(22.dp)
                                    )
                                }
                                Text(
                                    text = curated.name,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = curated.genreTag,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            }
        }

        // Source Filter Chips
        item(key = "filter_chips") {
            val tabs = listOf(
                0 to "Todas (${allCombined.size})",
                1 to "Locais (${localTracks.size})",
                2 to "Externas (${externalTracks.size})",
                3 to "Favoritas (${favoriteIds.size})"
            )
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(tabs) { (index, label) ->
                    val selected = selectedTab == index
                    FilterChip(
                        selected = selected,
                        onClick = { selectedTab = index },
                        label = { Text(label) },
                        leadingIcon = when (index) {
                            2 -> ({
                                Icon(
                                    imageVector = Icons.Filled.CloudQueue,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                            })
                            3 -> ({
                                Icon(
                                    imageVector = Icons.Filled.Favorite,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                            })
                            else -> null
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = accents.glowPrimary.copy(alpha = 0.2f),
                            selectedLabelColor = accents.glowPrimary,
                            selectedLeadingIconColor = accents.glowPrimary
                        ),
                        border = FilterChipDefaults.filterChipBorder(
                            enabled = true,
                            selected = selected,
                            selectedBorderColor = accents.glowPrimary
                        ),
                        modifier = Modifier.testTag("library_filter_tab_$index")
                    )
                }
            }
        }

        // Track List or Friendly Empty State
        if (filteredTracks.isEmpty()) {
            item(key = "empty_tracks") {
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.padding(24.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.LibraryMusic,
                            contentDescription = null,
                            tint = accents.glowPrimary,
                            modifier = Modifier.size(44.dp)
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = if (searchQuery.isNotBlank()) {
                                "Nenhuma música encontrada"
                            } else {
                                "Sua biblioteca está pronta"
                            },
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Toque em \"Importar Áudio\" para abrir arquivos FLAC, MP3, WAV, OPUS ou OGG, ou ouça uma das estações Hi-Fi acima.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        } else {
            itemsIndexed(
                items = filteredTracks,
                key = { _, track -> track.id }
            ) { index, track ->
                TrackRowCard(
                    track = track,
                    isCurrentTrack = playbackState.currentTrack?.id == track.id,
                    isPlaying = playbackState.isPlaying,
                    onClick = { onPlayTrack(filteredTracks, index) },
                    onAddToPlaylist = { onAddToPlaylist(track) }
                )
            }
        }
    }
}
