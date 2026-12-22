package com.example.viewmodel

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.MimeTypes
import com.example.NeonFallsApplication
import com.example.audio.PlaybackUiState
import com.example.data.AppSettings
import com.example.data.CuratedExternalPlaylist
import com.example.data.DownloadedSubtitle
import com.example.data.EqPresetEntity
import com.example.data.ExternalPlaylistParser
import com.example.data.ImportedTrackEntity
import com.example.data.LyricsLookupResult
import com.example.data.OnlineSubtitleOption
import com.example.data.PlaylistEntity
import com.example.data.PlaylistTrackEntity
import com.example.data.SubtitleSearchResult
import com.example.data.VideoItemEntity
import com.example.model.AudioPlaylist
import com.example.model.AudioTrack
import com.example.model.EqConstants
import com.example.model.EqPresetModel
import com.example.model.NeonThemePalette
import com.example.model.SpectrumFrame
import com.example.model.ThemeAppearanceMode
import com.example.model.VideoItem
import com.example.model.VisualizerStyle
import com.example.widget.NeonFallsWidgetProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class LyricsUiState(
    val trackId: String? = null,
    val isLoading: Boolean = false,
    val result: LyricsLookupResult = LyricsLookupResult(),
    val statusMessage: String? = null
)

class MusicPlayerViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as NeonFallsApplication
    private val dao = app.database.dao()
    private val settingsStore = app.settingsDataStore
    private val scanner = app.localMediaScanner
    private val externalParser = app.externalPlaylistParser
    private val lyricsRepo = app.lyricsRepository
    private val subtitleRepo = app.subtitleRepository
    private val playerEngine = app.playerEngine

    val settings: StateFlow<AppSettings> = settingsStore.settingsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), AppSettings())

    val playbackState: StateFlow<PlaybackUiState> = playerEngine.playbackState
    val spectrumFrame: StateFlow<SpectrumFrame> = playerEngine.spectrumFlow

    private val _mediaStoreTracks = MutableStateFlow<List<AudioTrack>>(emptyList())
    private val _isScanningLibrary = MutableStateFlow(false)
    val isScanningLibrary: StateFlow<Boolean> = _isScanningLibrary.asStateFlow()

    val importedTracks: StateFlow<List<AudioTrack>> = dao.observeImportedTracks()
        .map { list -> list.map { it.toDomain() } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val allLocalTracks: StateFlow<List<AudioTrack>> = combine(
        _mediaStoreTracks,
        importedTracks
    ) { deviceTracks, imported ->
        val seen = HashSet<String>()
        buildList {
            for (t in imported) {
                if (!t.isExternal && seen.add(t.uri)) add(t)
            }
            for (t in deviceTracks) {
                if (seen.add(t.uri)) add(t)
            }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val externalTracks: StateFlow<List<AudioTrack>> = importedTracks
        .map { list -> list.filter { it.isExternal } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val playlists: StateFlow<List<AudioPlaylist>> = dao.observePlaylistsWithCount()
        .map { rows ->
            rows.map {
                AudioPlaylist(
                    id = it.id,
                    name = it.name,
                    description = it.description,
                    isExternal = it.isExternal,
                    sourceUrl = it.sourceUrl,
                    coverUri = it.coverUri,
                    trackCount = it.trackCount,
                    createdAt = it.createdAt
                )
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val favoriteIds: StateFlow<Set<String>> = dao.observeFavoriteIds()
        .map { it.toSet() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptySet())

    val videos: StateFlow<List<VideoItem>> = dao.observeVideos()
        .map { rows -> rows.map { it.toDomain() } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val allEqPresets: StateFlow<List<EqPresetModel>> = dao.observeCustomEqPresets()
        .map { customEntities ->
            val customModels = customEntities.map { entity ->
                val gains = entity.gainsCsv.split(",").mapNotNull { it.toFloatOrNull() }
                    .let { if (it.size == 10) it else List(10) { 0f } }
                EqPresetModel(
                    id = entity.id,
                    name = entity.name,
                    gainsDb = gains,
                    preampDb = entity.preampDb,
                    bassBoost = entity.bassBoost,
                    stereoWidth = entity.stereoWidth,
                    isBuiltIn = false
                )
            }
            EqConstants.BUILT_IN_PRESETS + customModels
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), EqConstants.BUILT_IN_PRESETS)

    private val _lyricsState = MutableStateFlow(LyricsUiState())
    val lyricsState: StateFlow<LyricsUiState> = _lyricsState.asStateFlow()

    private val _uiMessage = MutableStateFlow<String?>(null)
    val uiMessage: StateFlow<String?> = _uiMessage.asStateFlow()

    private val _isBusyImport = MutableStateFlow(false)
    val isBusyImport: StateFlow<Boolean> = _isBusyImport.asStateFlow()

    val curatedExternalPlaylists: List<CuratedExternalPlaylist> =
        ExternalPlaylistParser.CURATED_HIFI_EXTERNAL_PLAYLISTS

    init {
        observeCurrentTrackEnrichment()
        observeThemeForWidget()
    }

    private fun observeThemeForWidget() {
        viewModelScope.launch {
            settings.collect { prefs ->
                NeonFallsWidgetProvider.updateThemePalette(app, prefs.themePalette)
            }
        }
    }

    private fun observeCurrentTrackEnrichment() {
        viewModelScope.launch {
            var lastEnrichedId: String? = null
            playbackState.collect { state ->
                val track = state.currentTrack ?: return@collect
                if (track.id != lastEnrichedId) {
                    lastEnrichedId = track.id
                    if (settings.value.autoFetchSyncedLyrics) {
                        loadLyricsForTrack(track)
                    }
                    if (settings.value.highResArtworkAutoFetch && track.artworkUri.isNullOrBlank()) {
                        fetchHighResArtworkForTrack(track)
                    }
                }
            }
        }
    }

    private fun fetchHighResArtworkForTrack(track: AudioTrack) {
        viewModelScope.launch(Dispatchers.IO) {
            val highResUrl = lyricsRepo.fetchHighResArtworkUrl(track.title, track.artist)
            if (!highResUrl.isNullOrBlank()) {
                playerEngine.updateTrackArtworkInQueue(track.id, highResUrl)
            }
        }
    }

    fun scanLocalMediaLibrary() {
        viewModelScope.launch {
            _isScanningLibrary.value = true
            val found = scanner.scanDeviceAudio()
            _mediaStoreTracks.value = found
            _isScanningLibrary.value = false
        }
    }

    fun importLocalAudioUris(uris: List<Uri>, autoPlayFirst: Boolean = false) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            _isBusyImport.value = true
            val imported = mutableListOf<AudioTrack>()
            for (uri in uris) {
                runCatching {
                    app.contentResolver.takePersistableUriPermission(
                        uri,
                        android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION
                    )
                }
                val track = scanner.extractMetadataFromUri(uri)
                dao.insertImportedTrack(track.toImportedEntity())
                imported.add(track)
            }
            _isBusyImport.value = false
            _uiMessage.value = if (imported.size == 1) {
                "Faixa \"${imported.first().title}\" importada com sucesso."
            } else {
                "${imported.size} arquivos de áudio importados."
            }
            if (autoPlayFirst && imported.isNotEmpty()) {
                playTrackList(imported, 0)
            }
        }
    }

    fun importVideoUris(uris: List<Uri>, onReadyToPlay: ((VideoItem) -> Unit)? = null) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            _isBusyImport.value = true
            val importedVideos = mutableListOf<VideoItem>()
            var skippedUnsupported = 0
            for (uri in uris) {
                runCatching {
                    app.contentResolver.takePersistableUriPermission(
                        uri,
                        android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION
                    )
                }
                val item = scanner.extractVideoMetadataFromUri(uri)
                if (item != null) {
                    dao.insertVideo(item.toEntity())
                    importedVideos.add(item)
                } else {
                    skippedUnsupported++
                }
            }
            _isBusyImport.value = false
            _uiMessage.value = when {
                importedVideos.isEmpty() -> "Selecione apenas arquivos de vídeo .MP4 ou .MKV."
                importedVideos.size == 1 && skippedUnsupported == 0 ->
                    "Vídeo \"${importedVideos.first().title}\" adicionado."
                skippedUnsupported > 0 ->
                    "${importedVideos.size} vídeo(s) adicionado(s) ($skippedUnsupported formato(s) ignorado(s))."
                else -> "${importedVideos.size} vídeos adicionados."
            }
            if (importedVideos.isNotEmpty()) {
                onReadyToPlay?.invoke(importedVideos.first())
            }
        }
    }

    fun deleteVideo(videoId: String) {
        viewModelScope.launch {
            dao.deleteVideo(videoId)
            _uiMessage.value = "Vídeo removido da lista."
        }
    }

    fun pauseAudioForVideo() {
        playerEngine.pauseIfPlaying()
    }

    fun playVideoQueueAsBackgroundAudio(
        videos: List<VideoItem>,
        startIndex: Int,
        startPositionMs: Long,
        shuffleEnabled: Boolean
    ) {
        if (videos.isEmpty()) return
        val audioTracks = videos.map { v ->
            AudioTrack(
                id = "video_bg_${v.id}",
                title = v.title,
                artist = "Áudio de Vídeo • ${v.formatLabel}",
                album = "Vídeos",
                genre = "Vídeo",
                durationMs = v.durationMs,
                uri = v.uri,
                artworkUri = v.thumbnailUri,
                mimeType = v.mimeType,
                isExternal = false
            )
        }
        playerEngine.playQueue(
            tracks = audioTracks,
            startIndex = startIndex.coerceIn(0, audioTracks.lastIndex),
            startPositionMs = startPositionMs.coerceAtLeast(0L),
            shuffleEnabled = shuffleEnabled
        )
        _uiMessage.value = "Reproduzindo áudio do vídeo em segundo plano."
    }

    suspend fun searchOnlineSubtitles(query: String, langFilter: String): SubtitleSearchResult {
        return subtitleRepo.searchOnlineSubtitles(query, langFilter)
    }

    suspend fun downloadOnlineSubtitle(option: OnlineSubtitleOption): Result<DownloadedSubtitle> {
        return subtitleRepo.downloadSubtitleToCache(option)
    }

    fun buildLocalSubtitleFromUri(uri: Uri): DownloadedSubtitle {
        runCatching {
            app.contentResolver.takePersistableUriPermission(
                uri,
                android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION
            )
        }
        val rawName = uri.lastPathSegment?.substringAfterLast('/') ?: "Legenda Local"
        val isVtt = rawName.endsWith(".vtt", ignoreCase = true)
        return DownloadedSubtitle(
            localUri = uri,
            mimeType = if (isVtt) MimeTypes.TEXT_VTT else MimeTypes.APPLICATION_SUBRIP,
            label = "Local • $rawName",
            languageCode = "pt"
        )
    }

    fun showUserMessage(message: String) {
        _uiMessage.value = message
    }

    fun importLocalPlaylistFile(uri: Uri) {
        viewModelScope.launch {
            _isBusyImport.value = true
            val text = scanner.readTextFromUri(uri)
            if (text.isNullOrBlank()) {
                _isBusyImport.value = false
                _uiMessage.value = "Não foi possível ler o arquivo de playlist selecionado."
                return@launch
            }
            val parsed = if (text.contains("[playlist]", ignoreCase = true)) {
                externalParser.parsePlsContent(text, uri.toString())
            } else {
                externalParser.parseM3uContent(text, uri.toString())
            }
            if (parsed.isEmpty()) {
                _isBusyImport.value = false
                _uiMessage.value = "Nenhuma faixa válida encontrada no arquivo de playlist."
                return@launch
            }
            val playlistName = uri.lastPathSegment?.substringAfterLast("/")?.substringBeforeLast(".")
                ?: "Playlist Importada"
            val playlistId = dao.insertPlaylist(
                PlaylistEntity(
                    name = playlistName,
                    description = "Importada de arquivo local (${parsed.size} faixas)",
                    isExternal = parsed.any { it.isExternal }
                )
            )
            dao.insertPlaylistTracks(
                parsed.mapIndexed { idx, track -> track.toPlaylistTrackEntity(playlistId, idx) }
            )
            _isBusyImport.value = false
            _uiMessage.value = "Playlist \"$playlistName\" importada (${parsed.size} faixas)."
        }
    }

    fun importExternalPlaylistUrl(url: String, customName: String) {
        viewModelScope.launch {
            _isBusyImport.value = true
            val res = externalParser.fetchAndParseExternalUrl(url, customName)
            res.onSuccess { parsed ->
                val playlistId = dao.insertPlaylist(
                    PlaylistEntity(
                        name = parsed.suggestedName,
                        description = "Playlist externa (${parsed.tracks.size} faixas)",
                        isExternal = true,
                        sourceUrl = parsed.sourceUrl
                    )
                )
                dao.insertPlaylistTracks(
                    parsed.tracks.mapIndexed { idx, track -> track.toPlaylistTrackEntity(playlistId, idx) }
                )
                parsed.tracks.forEach { dao.insertImportedTrack(it.toImportedEntity()) }
                _uiMessage.value = "Playlist externa \"${parsed.suggestedName}\" adicionada!"
            }.onFailure { err ->
                _uiMessage.value = err.message ?: "Falha ao importar playlist externa."
            }
            _isBusyImport.value = false
        }
    }

    fun importCuratedExternalPlaylist(curated: CuratedExternalPlaylist, playImmediately: Boolean = true) {
        viewModelScope.launch {
            val playlistId = dao.insertPlaylist(
                PlaylistEntity(
                    name = curated.name,
                    description = curated.description,
                    isExternal = true,
                    sourceUrl = curated.tracks.firstOrNull()?.uri
                )
            )
            dao.insertPlaylistTracks(
                curated.tracks.mapIndexed { idx, track -> track.toPlaylistTrackEntity(playlistId, idx) }
            )
            curated.tracks.forEach { dao.insertImportedTrack(it.toImportedEntity()) }
            _uiMessage.value = "Playlist \"${curated.name}\" pronta para tocar!"
            if (playImmediately && curated.tracks.isNotEmpty()) {
                playTrackList(curated.tracks, 0)
            }
        }
    }

    fun refreshExternalPlaylist(playlist: AudioPlaylist) {
        val url = playlist.sourceUrl ?: return
        viewModelScope.launch {
            _isBusyImport.value = true
            val res = externalParser.fetchAndParseExternalUrl(url, playlist.name)
            res.onSuccess { parsed ->
                dao.clearPlaylistTracks(playlist.id)
                dao.insertPlaylistTracks(
                    parsed.tracks.mapIndexed { idx, t -> t.toPlaylistTrackEntity(playlist.id, idx) }
                )
                _uiMessage.value = "Playlist \"${playlist.name}\" sincronizada (${parsed.tracks.size} faixas)."
            }.onFailure {
                _uiMessage.value = "Não foi possível atualizar a playlist externa."
            }
            _isBusyImport.value = false
        }
    }

    fun createLocalPlaylist(name: String, description: String) {
        val cleanName = name.trim()
        if (cleanName.isEmpty()) return
        viewModelScope.launch {
            dao.insertPlaylist(
                PlaylistEntity(
                    name = cleanName,
                    description = description.trim(),
                    isExternal = false
                )
            )
            _uiMessage.value = "Playlist local \"$cleanName\" criada!"
        }
    }

    fun deletePlaylist(playlistId: Long) {
        viewModelScope.launch {
            dao.deletePlaylist(playlistId)
            _uiMessage.value = "Playlist removida."
        }
    }

    fun observeTracksInPlaylist(playlistId: Long) =
        dao.observeTracksForPlaylist(playlistId).map { rows -> rows.map { it.toDomain() } }

    fun addTrackToPlaylist(playlistId: Long, track: AudioTrack) {
        viewModelScope.launch {
            val existing = dao.getTracksForPlaylistOnce(playlistId)
            dao.insertPlaylistTrack(track.toPlaylistTrackEntity(playlistId, existing.size))
            _uiMessage.value = "\"${track.title}\" adicionada à playlist."
        }
    }

    fun playPlaylist(playlistId: Long, startIndex: Int = 0) {
        viewModelScope.launch {
            val tracks = dao.getTracksForPlaylistOnce(playlistId).map { it.toDomain() }
            if (tracks.isNotEmpty()) {
                playTrackList(tracks, startIndex)
            } else {
                _uiMessage.value = "Esta playlist ainda está vazia."
            }
        }
    }

    // --- Playback Controls ---
    fun playTrackList(tracks: List<AudioTrack>, startIndex: Int = 0) {
        playerEngine.playQueue(tracks, startIndex)
    }

    fun togglePlayPause() = playerEngine.togglePlayPause()
    fun skipNext() = playerEngine.skipNext()
    fun skipPrevious() = playerEngine.skipPrevious()
    fun seekTo(positionMs: Long) = playerEngine.seekTo(positionMs)
    fun jumpToQueueIndex(index: Int) = playerEngine.jumpToQueueIndex(index)
    fun toggleShuffle() = playerEngine.toggleShuffle()
    fun cycleRepeatMode() = playerEngine.cycleRepeatMode()
    fun clearPlaybackError() = playerEngine.clearError()

    fun toggleFavorite(trackId: String) {
        viewModelScope.launch {
            if (favoriteIds.value.contains(trackId)) {
                dao.removeFavorite(trackId)
            } else {
                dao.addFavorite(com.example.data.FavoriteTrackEntity(trackId))
            }
        }
    }

    // --- Synced Lyrics ---
    fun loadLyricsForTrack(track: AudioTrack) {
        viewModelScope.launch {
            _lyricsState.value = LyricsUiState(trackId = track.id, isLoading = true)
            val result = lyricsRepo.fetchLyricsForTrack(track)
            _lyricsState.value = LyricsUiState(
                trackId = track.id,
                isLoading = false,
                result = result,
                statusMessage = if (result.syncedLines.isEmpty() && result.plainLyrics.isNullOrBlank()) {
                    "Nenhuma letra sincronizada encontrada automaticamente. Busque manualmente ou importe um arquivo .LRC."
                } else null
            )
        }
    }

    fun searchLyricsManually(query: String) {
        val trackId = playbackState.value.currentTrack?.id
        if (query.isBlank()) return
        viewModelScope.launch {
            _lyricsState.update { it.copy(isLoading = true, statusMessage = null) }
            val result = lyricsRepo.searchLyricsManual(query)
            _lyricsState.value = LyricsUiState(
                trackId = trackId,
                isLoading = false,
                result = result,
                statusMessage = if (result.syncedLines.isEmpty() && result.plainLyrics.isNullOrBlank()) {
                    "Nenhuma letra encontrada para \"$query\"."
                } else null
            )
        }
    }

    fun attachLocalLrcFile(uri: Uri) {
        val current = playbackState.value.currentTrack ?: return
        viewModelScope.launch {
            val lrcText = scanner.readTextFromUri(uri)
            if (lrcText.isNullOrBlank()) {
                _uiMessage.value = "Arquivo .LRC vazio ou ilegível."
                return@launch
            }
            val parsed = lyricsRepo.parseLrc(lrcText)
            dao.updateImportedTrackLyrics(current.id, lrcText)
            dao.updatePlaylistTrackLyrics(current.id, lrcText)
            _lyricsState.value = LyricsUiState(
                trackId = current.id,
                isLoading = false,
                result = LyricsLookupResult(
                    syncedLines = parsed,
                    plainLyrics = if (parsed.isEmpty()) lrcText else null,
                    sourceLabel = "Arquivo .LRC Local",
                    rawLrc = lrcText
                )
            )
            _uiMessage.value = "Letra sincronizada (.LRC) carregada!"
        }
    }

    // --- 10-Band Equalizer & Custom Presets ---
    fun toggleEqEnabled(enabled: Boolean) {
        viewModelScope.launch {
            val s = settings.value
            settingsStore.updateEqState(
                enabled = enabled,
                bandsDb = s.eqBandsDb,
                preampDb = s.eqPreampDb,
                bassBoost = s.bassBoost,
                stereoWidth = s.stereoWidth,
                presetName = s.activePresetName
            )
        }
    }

    fun updateEqBand(bandIndex: Int, gainDb: Float) {
        if (bandIndex !in 0..9) return
        viewModelScope.launch {
            val s = settings.value
            val updated = s.eqBandsDb.toMutableList()
            updated[bandIndex] = gainDb.coerceIn(EqConstants.MIN_GAIN_DB, EqConstants.MAX_GAIN_DB)
            settingsStore.updateEqState(
                enabled = s.eqEnabled,
                bandsDb = updated,
                preampDb = s.eqPreampDb,
                bassBoost = s.bassBoost,
                stereoWidth = s.stereoWidth,
                presetName = "Personalizado"
            )
        }
    }

    fun updateDspEnhancements(preampDb: Float, bassBoost: Float, stereoWidth: Float) {
        viewModelScope.launch {
            val s = settings.value
            settingsStore.updateEqState(
                enabled = s.eqEnabled,
                bandsDb = s.eqBandsDb,
                preampDb = preampDb.coerceIn(-12f, 12f),
                bassBoost = bassBoost.coerceIn(0f, 1f),
                stereoWidth = stereoWidth.coerceIn(0f, 1f),
                presetName = "Personalizado"
            )
        }
    }

    fun applyEqPreset(preset: EqPresetModel) {
        viewModelScope.launch {
            settingsStore.updateEqState(
                enabled = true,
                bandsDb = preset.gainsDb,
                preampDb = preset.preampDb,
                bassBoost = preset.bassBoost,
                stereoWidth = preset.stereoWidth,
                presetName = preset.name
            )
        }
    }

    fun saveCustomEqPreset(name: String) {
        val cleanName = name.trim()
        if (cleanName.isEmpty()) return
        viewModelScope.launch {
            val s = settings.value
            dao.insertEqPreset(
                EqPresetEntity(
                    name = cleanName,
                    gainsCsv = s.eqBandsDb.joinToString(","),
                    preampDb = s.eqPreampDb,
                    bassBoost = s.bassBoost,
                    stereoWidth = s.stereoWidth
                )
            )
            settingsStore.updateEqState(
                enabled = s.eqEnabled,
                bandsDb = s.eqBandsDb,
                preampDb = s.eqPreampDb,
                bassBoost = s.bassBoost,
                stereoWidth = s.stereoWidth,
                presetName = cleanName
            )
            _uiMessage.value = "Preset \"$cleanName\" salvo!"
        }
    }

    fun deleteCustomEqPreset(presetId: Long) {
        viewModelScope.launch {
            dao.deleteEqPreset(presetId)
            _uiMessage.value = "Preset personalizado excluído."
        }
    }

    // --- Theme, Visualizer & Audio Settings ---
    fun setThemePalette(palette: NeonThemePalette) {
        viewModelScope.launch { settingsStore.setThemePalette(palette) }
    }

    fun setAppearanceMode(mode: ThemeAppearanceMode) {
        viewModelScope.launch { settingsStore.setAppearanceMode(mode) }
    }

    fun cycleVisualizerStyle() {
        viewModelScope.launch {
            val all = VisualizerStyle.entries
            val nextIdx = (all.indexOf(settings.value.visualizerStyle) + 1) % all.size
            settingsStore.setVisualizerStyle(all[nextIdx])
        }
    }

    fun setGaplessPlayback(enabled: Boolean) {
        viewModelScope.launch { settingsStore.setGaplessPlayback(enabled) }
    }

    fun setHighResArtworkAutoFetch(enabled: Boolean) {
        viewModelScope.launch { settingsStore.setHighResArtworkAutoFetch(enabled) }
    }

    fun setAutoFetchLyrics(enabled: Boolean) {
        viewModelScope.launch { settingsStore.setAutoFetchLyrics(enabled) }
    }

    fun consumeUiMessage() {
        _uiMessage.value = null
    }

    // --- Entity Mappers ---
    private fun ImportedTrackEntity.toDomain() = AudioTrack(
        id = trackId,
        title = title,
        artist = artist,
        album = album,
        genre = genre,
        durationMs = durationMs,
        uri = uri,
        artworkUri = artworkUri,
        mimeType = mimeType,
        bitrateKbps = bitrateKbps,
        sampleRateHz = sampleRateHz,
        isExternal = isExternal,
        lrcContent = lrcContent,
        dateAddedSec = addedAt / 1000L
    )

    private fun PlaylistTrackEntity.toDomain() = AudioTrack(
        id = trackId,
        title = title,
        artist = artist,
        album = album,
        genre = genre,
        durationMs = durationMs,
        uri = uri,
        artworkUri = artworkUri,
        mimeType = mimeType,
        bitrateKbps = bitrateKbps,
        sampleRateHz = sampleRateHz,
        isExternal = isExternal,
        lrcContent = lrcContent
    )

    private fun AudioTrack.toImportedEntity() = ImportedTrackEntity(
        trackId = id,
        title = title,
        artist = artist,
        album = album,
        genre = genre,
        durationMs = durationMs,
        uri = uri,
        artworkUri = artworkUri,
        mimeType = mimeType,
        bitrateKbps = bitrateKbps,
        sampleRateHz = sampleRateHz,
        isExternal = isExternal,
        lrcContent = lrcContent
    )

    private fun AudioTrack.toPlaylistTrackEntity(playlistId: Long, position: Int) = PlaylistTrackEntity(
        playlistId = playlistId,
        trackId = id,
        title = title,
        artist = artist,
        album = album,
        genre = genre,
        durationMs = durationMs,
        uri = uri,
        artworkUri = artworkUri,
        mimeType = mimeType,
        bitrateKbps = bitrateKbps,
        sampleRateHz = sampleRateHz,
        isExternal = isExternal,
        lrcContent = lrcContent,
        position = position
    )

    private fun VideoItemEntity.toDomain() = VideoItem(
        id = videoId,
        title = title,
        uri = uri,
        thumbnailUri = thumbnailUri,
        durationMs = durationMs,
        width = width,
        height = height,
        mimeType = mimeType,
        addedAt = addedAt
    )

    private fun VideoItem.toEntity() = VideoItemEntity(
        videoId = id,
        title = title,
        uri = uri,
        thumbnailUri = thumbnailUri,
        durationMs = durationMs,
        width = width,
        height = height,
        mimeType = mimeType,
        addedAt = addedAt
    )
}
