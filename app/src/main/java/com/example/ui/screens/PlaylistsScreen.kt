package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.PlaylistPlay
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.FileOpen
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Smartphone
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.audio.PlaybackUiState
import com.example.data.CuratedExternalPlaylist
import com.example.model.AudioPlaylist
import com.example.model.AudioTrack
import com.example.ui.components.FormatBadgePill
import com.example.ui.components.TrackRowCard
import com.example.ui.theme.LocalNeonAccents
import kotlinx.coroutines.flow.Flow

@Composable
fun PlaylistsScreen(
    playlists: List<AudioPlaylist>,
    curatedExternalPlaylists: List<CuratedExternalPlaylist>,
    playbackState: PlaybackUiState,
    isBusyImport: Boolean,
    observePlaylistTracks: (Long) -> Flow<List<AudioTrack>>,
    onCreateLocalPlaylist: (name: String, description: String) -> Unit,
    onImportExternalUrl: (url: String, customName: String) -> Unit,
    onImportLocalPlaylistFile: () -> Unit,
    onImportCuratedExternal: (CuratedExternalPlaylist) -> Unit,
    onPlayPlaylist: (Long) -> Unit,
    onPlayTrackList: (List<AudioTrack>, Int) -> Unit,
    onRefreshExternalPlaylist: (AudioPlaylist) -> Unit,
    onDeletePlaylist: (Long) -> Unit,
    onAddTrackToPlaylist: (AudioTrack) -> Unit,
    modifier: Modifier = Modifier
) {
    val accents = LocalNeonAccents.current
    var selectedPlaylist by remember { mutableStateOf<AudioPlaylist?>(null) }
    var showCreateLocalDialog by remember { mutableStateOf(false) }
    var showImportUrlDialog by remember { mutableStateOf(false) }

    val activeDetail = selectedPlaylist
    if (activeDetail != null) {
        BackHandler { selectedPlaylist = null }
        PlaylistDetailView(
            playlist = activeDetail,
            tracksFlow = remember(activeDetail.id) { observePlaylistTracks(activeDetail.id) },
            playbackState = playbackState,
            onBack = { selectedPlaylist = null },
            onPlayAll = { tracks -> if (tracks.isNotEmpty()) onPlayTrackList(tracks, 0) },
            onPlayTrack = { tracks, idx -> onPlayTrackList(tracks, idx) },
            onRefreshExternal = { onRefreshExternalPlaylist(activeDetail) },
            onAddToAnotherPlaylist = onAddTrackToPlaylist,
            modifier = modifier
        )
        return
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 124.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item(key = "header") {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "Playlists Locais & Externas",
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = "Organize coleções locais ou importe URLs M3U, M3U8, PLS e streams ao vivo.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // Action Buttons Row
        item(key = "actions") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = { showCreateLocalDialog = true },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = accents.glowPrimary,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        ),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("create_local_playlist_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Add,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Nova Local", maxLines = 1)
                    }

                    OutlinedButton(
                        onClick = { showImportUrlDialog = true },
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(1.dp, accents.glowPrimary),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("import_external_url_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Link,
                            contentDescription = null,
                            tint = accents.glowPrimary,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("URL Externa", color = accents.glowPrimary, maxLines = 1)
                    }
                }

                OutlinedButton(
                    onClick = onImportLocalPlaylistFile,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("import_m3u_file_button")
                ) {
                    if (isBusyImport) {
                        CircularProgressIndicator(
                            color = accents.glowPrimary,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(16.dp)
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Filled.FileOpen,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Importar Arquivo .M3U / .M3U8 / .PLS do Dispositivo")
                }
            }
        }

        // User Playlists Section
        if (playlists.isEmpty()) {
            item(key = "empty_playlists") {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.padding(22.dp)
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.PlaylistPlay,
                            contentDescription = null,
                            tint = accents.glowPrimary,
                            modifier = Modifier.size(40.dp)
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "Nenhuma playlist criada ainda",
                            style = MaterialTheme.typography.titleMedium
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Crie sua primeira playlist local ou adicione uma das coleções Hi-Fi externas abaixo.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        } else {
            item(key = "my_playlists_title") {
                Text(
                    text = "Minhas Playlists (${playlists.size})",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onBackground
                )
            }
            items(playlists, key = { it.id }) { playlist ->
                PlaylistCardItem(
                    playlist = playlist,
                    onClick = { selectedPlaylist = playlist },
                    onPlay = { onPlayPlaylist(playlist.id) },
                    onRefresh = if (playlist.isExternal && !playlist.sourceUrl.isNullOrBlank()) {
                        { onRefreshExternalPlaylist(playlist) }
                    } else null,
                    onDelete = { onDeletePlaylist(playlist.id) }
                )
            }
        }

        // Curated External Playlists Catalog
        item(key = "curated_header") {
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "Playlists Externas Recomendadas (Hi-Fi)",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onBackground
            )
        }

        items(curatedExternalPlaylists, key = { it.name }) { curated ->
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, accents.cardBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(14.dp)
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            FormatBadgePill(label = "EXTERNA")
                            FormatBadgePill(label = curated.qualityTag, isAccent = false)
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = curated.name,
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = curated.description,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    IconButton(
                        onClick = { onImportCuratedExternal(curated) },
                        modifier = Modifier.testTag("import_curated_${curated.name}")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.CloudDownload,
                            contentDescription = "Adicionar e tocar ${curated.name}",
                            tint = accents.glowPrimary,
                            modifier = Modifier.size(26.dp)
                        )
                    }
                }
            }
        }
    }

    if (showCreateLocalDialog) {
        var name by remember { mutableStateOf("") }
        var desc by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showCreateLocalDialog = false },
            title = { Text("Nova Playlist Local") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text("Nome da playlist") },
                        placeholder = { Text("Ex: Treino Neon, FLAC Favoritas") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("new_playlist_name_input")
                    )
                    OutlinedTextField(
                        value = desc,
                        onValueChange = { desc = it },
                        label = { Text("Descrição (opcional)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (name.isNotBlank()) {
                            onCreateLocalPlaylist(name, desc)
                            showCreateLocalDialog = false
                        }
                    },
                    modifier = Modifier.testTag("confirm_create_playlist_button")
                ) {
                    Text("Criar")
                }
            },
            dismissButton = {
                TextButton(onClick = { showCreateLocalDialog = false }) { Text("Cancelar") }
            }
        )
    }

    if (showImportUrlDialog) {
        var urlInput by remember { mutableStateOf("") }
        var nameInput by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showImportUrlDialog = false },
            title = { Text("Importar Playlist Externa") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Cole um link .M3U, .M3U8, .PLS ou URL direta de stream de áudio (MP3, FLAC, AAC, OGG, HLS).",
                        style = MaterialTheme.typography.bodySmall
                    )
                    OutlinedTextField(
                        value = urlInput,
                        onValueChange = { urlInput = it },
                        label = { Text("URL da Playlist ou Stream") },
                        placeholder = { Text("https://exemplo.com/playlist.m3u8") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("external_url_input")
                    )
                    OutlinedTextField(
                        value = nameInput,
                        onValueChange = { nameInput = it },
                        label = { Text("Nome personalizado (opcional)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (urlInput.isNotBlank()) {
                            onImportExternalUrl(urlInput, nameInput)
                            showImportUrlDialog = false
                        }
                    },
                    modifier = Modifier.testTag("confirm_import_url_button")
                ) {
                    Text("Importar")
                }
            },
            dismissButton = {
                TextButton(onClick = { showImportUrlDialog = false }) { Text("Cancelar") }
            }
        )
    }
}

@Composable
private fun PlaylistCardItem(
    playlist: AudioPlaylist,
    onClick: () -> Unit,
    onPlay: () -> Unit,
    onRefresh: (() -> Unit)?,
    onDelete: () -> Unit
) {
    val accents = LocalNeonAccents.current
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .clickable(onClick = onClick)
            .testTag("playlist_card_${playlist.id}")
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(start = 14.dp, end = 6.dp, top = 12.dp, bottom = 12.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = accents.glowPrimary.copy(alpha = 0.16f),
                modifier = Modifier.size(48.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = if (playlist.isExternal) Icons.Filled.Public else Icons.Filled.Smartphone,
                        contentDescription = null,
                        tint = accents.glowPrimary,
                        modifier = Modifier.size(24.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = playlist.name,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    FormatBadgePill(label = if (playlist.isExternal) "EXTERNA" else "LOCAL")
                    Text(
                        text = "${playlist.trackCount} faixas",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            IconButton(onClick = onPlay) {
                Icon(
                    imageVector = Icons.Filled.PlayArrow,
                    contentDescription = "Tocar playlist ${playlist.name}",
                    tint = accents.glowPrimary
                )
            }
            if (onRefresh != null) {
                IconButton(onClick = onRefresh) {
                    Icon(
                        imageVector = Icons.Filled.Refresh,
                        contentDescription = "Sincronizar playlist externa",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            IconButton(onClick = onDelete) {
                Icon(
                    imageVector = Icons.Filled.DeleteOutline,
                    contentDescription = "Excluir playlist ${playlist.name}",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun PlaylistDetailView(
    playlist: AudioPlaylist,
    tracksFlow: Flow<List<AudioTrack>>,
    playbackState: PlaybackUiState,
    onBack: () -> Unit,
    onPlayAll: (List<AudioTrack>) -> Unit,
    onPlayTrack: (List<AudioTrack>, Int) -> Unit,
    onRefreshExternal: () -> Unit,
    onAddToAnotherPlaylist: (AudioTrack) -> Unit,
    modifier: Modifier = Modifier
) {
    val tracks by tracksFlow.collectAsStateWithLifecycle(initialValue = emptyList())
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
                    contentDescription = "Voltar para playlists"
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = playlist.name,
                    style = MaterialTheme.typography.titleLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = if (playlist.isExternal) "Playlist Externa • ${tracks.size} faixas" else "Playlist Local • ${tracks.size} faixas",
                    style = MaterialTheme.typography.bodySmall,
                    color = accents.glowPrimary
                )
            }
            if (playlist.isExternal && !playlist.sourceUrl.isNullOrBlank()) {
                IconButton(onClick = onRefreshExternal) {
                    Icon(
                        imageVector = Icons.Filled.Refresh,
                        contentDescription = "Atualizar playlist externa"
                    )
                }
            }
            Button(
                onClick = { onPlayAll(tracks) },
                enabled = tracks.isNotEmpty(),
                colors = ButtonDefaults.buttonColors(
                    containerColor = accents.glowPrimary,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                ),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)
            ) {
                Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("Tocar")
            }
        }

        if (tracks.isEmpty()) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(32.dp)
            ) {
                Text(
                    text = "Esta playlist está vazia. Use o botão '+' em qualquer música da Biblioteca para adicioná-la aqui.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            LazyColumn(
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 124.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                itemsIndexed(tracks, key = { idx, t -> "${t.id}_$idx" }) { index, track ->
                    TrackRowCard(
                        track = track,
                        isCurrentTrack = playbackState.currentTrack?.id == track.id,
                        isPlaying = playbackState.isPlaying,
                        onClick = { onPlayTrack(tracks, index) },
                        onAddToPlaylist = { onAddToAnotherPlaylist(track) }
                    )
                }
            }
        }
    }
}
